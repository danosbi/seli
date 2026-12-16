package tech.bagaly.seli.surfaces

import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/**
 * Le cadran Seli affiche-t-il les prières ?
 *
 * Si l'appli est installée APRÈS le cadran, Wear OS a déjà donné aux emplacements du cadran leurs
 * fournisseurs de repli (lever du soleil, vide) et ne les change plus (essayé au jalon J3). L'appli ne peut
 * pas reconfigurer un cadran ; elle repère la situation (cadran installé, aucune complication Seli active)
 * et explique quoi faire. Le système prévient chaque complication quand elle est activée ou retirée.
 */
object FaceLink {
    const val FACE_PACKAGE = "tech.bagaly.watchface.seli"
    private const val PREFS = "seli_complications"
    private const val ACTIVE = "active_ids"

    fun faceInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(FACE_PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    fun activated(context: Context, id: Int) = edit(context) { it + id.toString() }

    fun deactivated(context: Context, id: Int) = edit(context) { it - id.toString() }

    fun anyActive(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(ACTIVE, emptySet()).orEmpty().isNotEmpty()

    /** Vrai quand il faut aider l'utilisateur à relier le cadran Seli à l'appli. */
    fun needsHelp(context: Context): Boolean = faceInstalled(context) && !anyActive(context)

    /**
     * Cadran installé avant l'appli : ses emplacements ont reçu les fournisseurs de repli. L'appli ne peut pas lire quel
     * cadran est affiché (elle ne voit que le moteur commun des cadrans, essai du 16/12) : les dates d'installation et
     * l'absence de complication Seli active suffisent.
     */
    fun faceBeforeApp(context: Context): Boolean = needsHelp(context) && runCatching {
        val pm = context.packageManager
        pm.getPackageInfo(FACE_PACKAGE, 0).firstInstallTime < pm.getPackageInfo(context.packageName, 0).firstInstallTime
    }.getOrDefault(false)

    /** La liste « Ajouter » des cadrans de la montre (action publique d'Android, essayée sur Wear OS 4 le 16/12). */
    private val picker get() = Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)

    fun canOpenPicker(context: Context): Boolean = picker.resolveActivity(context.packageManager) != null

    /** Y toucher Seli ajoute un cadran relié à l'appli, sans retirer l'ancien. */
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
