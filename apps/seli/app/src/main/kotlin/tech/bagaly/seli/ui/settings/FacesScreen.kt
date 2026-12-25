package tech.bagaly.seli.ui.settings

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import tech.bagaly.seli.R
import tech.bagaly.seli.core.faces.OurFace
import tech.bagaly.seli.surfaces.FaceLink
import tech.bagaly.seli.ui.ListScreen
import tech.bagaly.seli.ui.Note

/** Côté de l'aperçu rond d'un cadran, devant son nom. */
private val PREVIEW_SIZE = 40.dp

/**
 * Nos cadrans pour cette montre (décision du 25/12/2026). Une page de Réglages, jamais une bannière, une fenêtre ni une
 * notification : on ne la voit que si on l'ouvre. Aucun prix ici, seul le Play Store connaît celui du pays.
 */
@Composable
fun FacesScreen(watchSdk: Int = Build.VERSION.SDK_INT) {
    val context = LocalContext.current
    val faces = remember(watchSdk) { OurFace.installableOn(watchSdk) }
    var installedPackages by remember { mutableStateOf(emptySet<String>()) }
    var playStoreMissing by remember { mutableStateOf(false) }
    // Relu à chaque retour sur l'écran : un cadran vient peut-être d'être installé depuis le Play Store.
    LifecycleResumeEffect(Unit) {
        installedPackages = FaceLink.installedPackages(context)
        onPauseOrDispose {}
    }
    ListScreen {
        item { ListHeader { Text(stringResource(R.string.faces_title)) } }
        item { Note(stringResource(R.string.faces_intro)) }
        // L'échec, dit en haut de la liste ; TalkBack l'annonce.
        if (playStoreMissing) {
            item { Note(stringResource(R.string.faces_no_play_store), Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        }
        faces.forEach { face ->
            item(key = face.name) {
                val installed = face.packageName in installedPackages
                FaceRow(face, installed) {
                    // Déjà installé : la liste des cadrans de la montre, pour le poser. Sinon, sa fiche Play.
                    if (installed && FaceLink.canOpenPicker(context)) FaceLink.openPicker(context)
                    else playStoreMissing = !openPlayPage(context, face)
                }
            }
        }
        item { Note(stringResource(R.string.faces_paid_note)) }
    }
}

@Composable
private fun FaceRow(face: OurFace, installed: Boolean, onClick: () -> Unit) {
    val status = when {
        installed -> R.string.face_installed
        face.isPaid -> R.string.face_paid
        else -> R.string.face_free
    }
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        icon = { Image(painterResource(face.preview), contentDescription = null, modifier = Modifier.size(PREVIEW_SIZE)) },
        label = { Text(stringResource(face.title), maxLines = Int.MAX_VALUE) },
        secondaryLabel = { Text(stringResource(status), color = MaterialTheme.colorScheme.primary) },
    )
}

/** Ouvre la fiche du cadran dans le Play Store de la montre ; false si la montre n'a pas de Play Store. */
private fun openPlayPage(context: Context, face: OurFace): Boolean {
    val page = Intent(Intent.ACTION_VIEW, face.playPage.toUri())
        .setPackage(OurFace.PLAY_STORE)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return runCatching { context.startActivity(page) }.isSuccess
}

/** Le nom du cadran, celui que la montre affiche dans sa liste. */
@get:StringRes
private val OurFace.title: Int
    get() = when (this) {
        OurFace.SELI -> R.string.face_name_seli
        OurFace.HANDS -> R.string.face_name_hands
        OurFace.PEBBLE -> R.string.face_name_pebble
        OurFace.SNOW -> R.string.face_name_snow
        OurFace.PRISTINE_SNOW -> R.string.face_name_pristine_snow
        OurFace.SNOW_ON_ICE -> R.string.face_name_snow_on_ice
        OurFace.DIGITAL_SNOW -> R.string.face_name_digital_snow
        OurFace.SAND -> R.string.face_name_sand
        OurFace.FINE_SAND -> R.string.face_name_fine_sand
        OurFace.SCULPTED_SAND -> R.string.face_name_sculpted_sand
        OurFace.DIGITAL_SAND -> R.string.face_name_digital_sand
        OurFace.WATER -> R.string.face_name_water
        OurFace.DIGITAL_WATER -> R.string.face_name_digital_water
        OurFace.MOSAIC -> R.string.face_name_mosaic
        OurFace.BIG_DATE -> R.string.face_name_big_date
        OurFace.CHRONO -> R.string.face_name_chrono
    }

@get:DrawableRes
private val OurFace.preview: Int
    get() = when (this) {
        OurFace.SELI -> R.drawable.face_seli
        OurFace.HANDS -> R.drawable.face_aiguilles
        OurFace.PEBBLE -> R.drawable.face_galet
        OurFace.SNOW -> R.drawable.face_neige
        OurFace.PRISTINE_SNOW -> R.drawable.face_neigepure
        OurFace.SNOW_ON_ICE -> R.drawable.face_neigeglace
        OurFace.DIGITAL_SNOW -> R.drawable.face_neigechiffres
        OurFace.SAND -> R.drawable.face_sable
        OurFace.FINE_SAND -> R.drawable.face_sablefin
        OurFace.SCULPTED_SAND -> R.drawable.face_sablesculpte
        OurFace.DIGITAL_SAND -> R.drawable.face_sablechiffres
        OurFace.WATER -> R.drawable.face_eau
        OurFace.DIGITAL_WATER -> R.drawable.face_eauchiffres
        OurFace.MOSAIC -> R.drawable.face_mosaique
        OurFace.BIG_DATE -> R.drawable.face_grandedate
        OurFace.CHRONO -> R.drawable.face_chrono
    }
