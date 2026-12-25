package tech.bagaly.seli.surfaces

import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import tech.bagaly.seli.core.faces.OurFace

/** Un cadran posé sur la montre qui n'affiche aucune information de Seli. */
data class FaceToLink(
    /** Le nom que l'utilisateur voit dans la liste des cadrans de sa montre. */
    val name: String,
    /** Installé avant l'appli : ses emplacements ont reçu les fournisseurs de repli, il faut l'ajouter de nouveau. */
    val addedBeforeApp: Boolean,
)

/**
 * Nos cadrans affichent-ils les prières ?
 *
 * Si l'appli est installée APRÈS le cadran, Wear OS a déjà donné aux emplacements du cadran leurs
 * fournisseurs de repli (lever du soleil, vide) et ne les change plus (essayé au jalon J3). L'appli ne peut
 * pas reconfigurer un cadran ; elle repère la situation (cadran installé, aucune complication Seli active)
 * et explique quoi faire. Le système prévient chaque complication quand elle est activée ou retirée.
 */
object FaceLink {
    private const val PREFS = "seli_complications"
    private const val ACTIVE = "active_ids"

    /**
     * Le cadran à relier à l'appli, ou null s'il n'y a rien à faire.
     *
     * L'appli ne peut pas lire quel cadran est affiché (elle ne voit que le moteur commun des cadrans, essai du 16/12) :
     * les dates d'installation et l'absence de complication Seli active suffisent. S'il y en a plusieurs, elle nomme le
     * dernier installé, d'abord parmi ceux d'avant l'appli.
     */
    fun faceToLink(context: Context): FaceToLink? {
        if (anyActive(context)) return null
        val packages = context.packageManager
        val faces = installedFaces(packages)
        val appInstalledAt = packages.getPackageInfo(context.packageName, 0).firstInstallTime
        val beforeApp = faces.filter { it.firstInstallTime < appInstalledAt }
        val face = beforeApp.ifEmpty { faces }.maxByOrNull { it.firstInstallTime } ?: return null
        return FaceToLink(name = face.label(packages), addedBeforeApp = beforeApp.isNotEmpty())
    }

    /**
     * Nos cadrans présents sur la montre. Android ne montre à l'appli que les paquets déclarés dans `<queries>`, dans le
     * manifeste : c'est là, et seulement là, que se trouve la liste de nos cadrans.
     */
    @SuppressLint("QueryPermissionsNeeded") // La réponse limitée aux paquets déclarés est justement celle voulue.
    private fun installedFaces(packages: PackageManager): List<PackageInfo> =
        packages.getInstalledPackages(0).filter { it.packageName.startsWith(OurFace.PACKAGE_PREFIX) }

    /** Les paquets de nos cadrans installés, pour l'écran « Cadrans ». */
    fun installedPackages(context: Context): Set<String> = installedFaces(context.packageManager).map { it.packageName }.toSet()

    private fun PackageInfo.label(packages: PackageManager): String =
        applicationInfo?.loadLabel(packages)?.toString() ?: packageName

    fun activated(context: Context, id: Int) = edit(context) { it + id.toString() }

    fun deactivated(context: Context, id: Int) = edit(context) { it - id.toString() }

    private fun anyActive(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(ACTIVE, emptySet()).orEmpty().isNotEmpty()

    /** La liste « Ajouter » des cadrans de la montre (action publique d'Android, essayée sur Wear OS 4 le 16/12). */
    private val picker get() = Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)

    fun canOpenPicker(context: Context): Boolean = picker.resolveActivity(context.packageManager) != null

    /** Y toucher le cadran l'ajoute de nouveau, relié à l'appli, sans retirer l'ancien. */
    fun openPicker(context: Context) {
        runCatching { context.startActivity(picker.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun edit(context: Context, change: (Set<String>) -> Set<String>) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = prefs.getStringSet(ACTIVE, emptySet()).orEmpty()
        val next = change(current)
        // Chaque requête de complication passe ici : n'écrire que si l'ensemble change.
        if (next != current) prefs.edit().putStringSet(ACTIVE, next).apply()
    }
}
