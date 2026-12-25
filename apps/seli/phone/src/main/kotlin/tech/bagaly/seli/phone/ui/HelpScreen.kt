package tech.bagaly.seli.phone.ui

import tech.bagaly.seli.phone.PhoneLabels
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.bagaly.seli.phone.R
import tech.bagaly.seli.phone.ui.theme.SeliColors

/** Aide (maquette « Aide ») : cadran, tuile, complications, Qibla ; puis « À propos ». */
@Composable
fun HelpScreen(canInstall: Boolean, openFaces: () -> Unit = {}, installFace: () -> Unit) {
    val context = LocalContext.current
    val res = LocalResources.current
    var licences by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle(stringResource(R.string.help_title))
        HelpCard(R.drawable.ic_watch, R.string.help_face_title, listOf(R.string.help_face_1, R.string.help_face_2)) {
            if (canInstall) SecondaryButton(stringResource(R.string.help_face_install), onClick = installFace)
            TextButton(onClick = openFaces) { Text(stringResource(R.string.faces_see_all), color = SeliColors.GoldLight) }
        }
        HelpCard(R.drawable.ic_tile, R.string.help_tile_title, listOf(R.string.help_tile_1, R.string.help_tile_2))
        HelpCard(R.drawable.ic_slot, R.string.help_slot_title, listOf(R.string.help_slot_1, R.string.help_slot_2))
        HelpCard(R.drawable.ic_compass, R.string.help_qibla_title, listOf(R.string.qibla_calibrate_how, R.string.phone_qibla_calibrate_how, R.string.qibla_disturbed_how))
        Note(stringResource(R.string.help_standalone))

        Text(stringResource(R.string.set_about), modifier = Modifier.padding(top = 8.dp).semantics { heading() }, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
        Note(stringResource(R.string.about_version, version))
        Note(stringResource(R.string.label_value, stringResource(R.string.about_privacy), stringResource(R.string.phone_privacy_text)))
        val url = stringResource(R.string.about_privacy_url)
        Link(url) { open(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://$url"))) }
        val email = stringResource(R.string.about_contact_email)
        Link(stringResource(R.string.label_value, stringResource(R.string.about_contact), email)) {
            open(context, Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email")))
        }
        Note(stringResource(R.string.about_adhan))
        Note(stringResource(R.string.about_geonames))
        Note(stringResource(R.string.about_mlkit))
        TextButton(onClick = { licences = true }) { Text(stringResource(R.string.about_license_texts), color = SeliColors.GoldLight) }
    }
    if (licences) {
        val text = remember {
            runCatching { context.assets.open(res.getString(R.string.licences_file)).bufferedReader().use { it.readText() } }.getOrDefault("")
        }
        AlertDialog(
            onDismissRequest = { licences = false },
            title = { Text(stringResource(R.string.about_license_texts)) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(text, fontSize = 12.sp) } },
            confirmButton = { TextButton(onClick = { licences = false }) { Text(stringResource(R.string.close)) } },
            containerColor = SeliColors.NightHigh,
        )
    }
}

/** Lien touchable (navigateur, messagerie), 48 dp de haut. */
@Composable
private fun Link(text: String, onClick: () -> Unit) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically),
        fontSize = 14.sp,
        color = SeliColors.GoldLight,
        textDecoration = TextDecoration.Underline,
    )
}

private fun open(context: android.content.Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Ni navigateur ni messagerie : le texte reste lisible.
    }
}

@Composable
private fun HelpCard(icon: Int, title: Int, steps: List<Int>, extra: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SeliColors.NightHigh).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = SeliColors.Gold, modifier = Modifier.size(40.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(title), modifier = Modifier.semantics { heading() }, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            steps.forEachIndexed { i, s -> Note(PhoneLabels(LocalContext.current).number(i + 1) + ". " + stringResource(s)) }
            extra()
        }
    }
}
