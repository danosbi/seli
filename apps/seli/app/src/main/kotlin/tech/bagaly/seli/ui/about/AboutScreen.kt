package tech.bagaly.seli.ui.about

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.Text
import tech.bagaly.seli.R
import tech.bagaly.seli.ui.ListScreen
import tech.bagaly.seli.ui.Note

/** À propos (cahier 10, écran 6) : version, licences (Adhan MIT, GeoNames CC BY), confidentialité, contact. */
@Composable
fun AboutScreen() {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    ListScreen {
        item { ListHeader { Text(stringResource(R.string.app_name)) } }
        item { Note(stringResource(R.string.about_version, version)) }
        item { ListHeader { Text(stringResource(R.string.about_privacy)) } }
        item { Note(stringResource(R.string.about_privacy_text)) }
        item { Note(stringResource(R.string.about_privacy_url)) }
        item { ListHeader { Text(stringResource(R.string.about_licenses)) } }
        item { Note(stringResource(R.string.about_adhan)) }
        item { Note(stringResource(R.string.about_geonames)) }
        item { ListHeader { Text(stringResource(R.string.about_contact)) } }
        item { Note(stringResource(R.string.about_contact_email)) }
    }
}
