package tech.bagaly.seli.phone.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.bagaly.seli.core.faces.OurFace
import tech.bagaly.seli.phone.R
import tech.bagaly.seli.phone.ui.theme.SeliColors

/**
 * Nos cadrans (décision du 25/12/2026), ouverts depuis Réglages ou l'Aide : jamais une bannière, une fenêtre ni une
 * notification. Aucun prix ici, seul le Play Store connaît celui du pays. Le téléphone ne sait pas quels cadrans la montre
 * a déjà : c'est la fiche Play qui le dit.
 *
 * [onNoPlayStore] : le téléphone n'a pas de Play Store, à dire à l'utilisateur.
 */
@Composable
fun FacesScreen(onNoPlayStore: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onClose)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        ScreenTitle(stringResource(R.string.faces_title))
        Note(stringResource(R.string.faces_intro))
        FaceSection(R.string.face_free, OurFace.entries.filterNot { it.isPaid }) { if (!openPlayPage(context, it)) onNoPlayStore() }
        FaceSection(R.string.faces_paid_section, OurFace.entries.filter { it.isPaid }) { if (!openPlayPage(context, it)) onNoPlayStore() }
        Note(stringResource(R.string.faces_paid_note))
        TextButton(onClick = onClose) { Text(stringResource(R.string.close), color = SeliColors.GoldLight) }
    }
}

@Composable
private fun FaceSection(@StringRes title: Int, faces: List<OurFace>, onOpen: (OurFace) -> Unit) {
    Section(stringResource(title)) {
        faces.forEachIndexed { index, face ->
            if (index > 0) RowDivider()
            FaceRow(face) { onOpen(face) }
        }
    }
}

@Composable
private fun FaceRow(face: OurFace, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(face.preview), contentDescription = null, modifier = Modifier.size(56.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(face.title), fontSize = 15.sp, color = SeliColors.Sand)
            if (face.needsWearOs5) Text(stringResource(R.string.face_needs_wear_os_5), fontSize = 13.sp, color = SeliColors.Gray)
        }
        Icon(painterResource(R.drawable.ic_chevron), contentDescription = null, tint = SeliColors.Gray, modifier = Modifier.size(18.dp))
    }
}

/** Ouvre la fiche du cadran dans le Play Store du téléphone ; false s'il n'y en a pas. */
private fun openPlayPage(context: Context, face: OurFace): Boolean {
    val page = Intent(Intent.ACTION_VIEW, Uri.parse(face.playPage)).setPackage(OurFace.PLAY_STORE)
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
