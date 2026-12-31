package fr.tramreims.ui

import androidx.annotation.RawRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import fr.tramreims.R

/** Qui publie l'application, d'où viennent les horaires et ce que deviennent les données. */
@Composable
fun AboutScreen(actions: MainActions, onBack: () -> Unit, open: (Screen) -> Unit) = SubScreen(onBack, joined = true) {
    Page(
        waves = false,
        header = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 4.dp),
            ) {
                AppIcon(76.dp)
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(stringResource(R.string.about_version, version()), style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
    ) {
        Group {
            item {
                Item(
                    title = stringResource(R.string.about_independent),
                    text = stringResource(R.string.about_independent_text),
                    icon = R.drawable.ic_info,
                )
            }
            item {
                Item(
                    title = stringResource(R.string.privacy),
                    text = stringResource(R.string.privacy_summary),
                    icon = R.drawable.ic_privacy,
                    onClick = { open(Screen.Privacy) },
                    trailing = { Chevron() },
                )
            }
        }
        Group(stringResource(R.string.about_sources)) {
            item { WebItem(R.string.about_data, R.string.about_data_text, DATA_PAGE, actions) }
            item { WebItem(R.string.about_data_license, R.string.about_data_license_text, DATA_LICENSE_PAGE, actions) }
            item {
                Item(
                    title = stringResource(R.string.licenses),
                    text = stringResource(R.string.licenses_summary),
                    onClick = { open(Screen.Licenses) },
                    trailing = { Chevron() },
                )
            }
        }
        val contact = stringResource(R.string.contact_address)
        if (contact.isNotEmpty()) {
            Group("") {
                item {
                    Item(
                        title = stringResource(R.string.contact),
                        text = contact,
                        icon = R.drawable.ic_mail,
                        onClick = { actions.openWeb("mailto:$contact") },
                    )
                }
            }
        }
    }
}

@Composable
private fun version(): String {
    val context = LocalContext.current
    return remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
}

@Composable
private fun WebItem(title: Int, text: Int, address: String, actions: MainActions) = Item(
    title = stringResource(title),
    text = stringResource(text),
    onClick = { actions.openWeb(address) },
    trailing = {
        Icon(painterResource(R.drawable.ic_open), null, tint = Brand.textSecondary)
    },
)

/** Politique de confidentialité, la même que dans docs/confidentialite.md. */
@Composable
fun PrivacyScreen(onBack: () -> Unit) = SubScreen(onBack, stringResource(R.string.privacy)) {
    Page {
        rawText(R.raw.privacy).removePrefix("# ").split("\n# ").forEach { section ->
            val lines = section.trim().lines()
            Group(lines.first()) {
                item { Text(lines.drop(1).joinToString("\n\n"), Modifier.fillMaxWidth().padding(16.dp)) }
            }
        }
    }
}

/** Licences des composants embarqués, dont le texte doit accompagner l'application. */
@Composable
fun LicensesScreen(onBack: () -> Unit) = SubScreen(onBack, stringResource(R.string.licenses)) {
    Page {
        License(R.string.license_font, R.raw.licence_ofl)
        License(R.string.license_code, R.raw.licence_apache)
    }
}

@Composable
private fun License(title: Int, @RawRes text: Int) {
    GroupTitle(stringResource(title))
    Group {
        item {
            Text(
                text = rawText(text),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Default,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Composable
private fun rawText(@RawRes id: Int): String {
    val resources = LocalResources.current
    return remember(resources) { resources.openRawResource(id).bufferedReader().use { it.readText() } }
}

private const val DATA_PAGE =
    "https://transport.data.gouv.fr/datasets/offre-de-transport-du-reseau-grand-reims-mobilites-communaute-urbaine-du-grand-reims"
private const val DATA_LICENSE_PAGE = "https://www.etalab.gouv.fr/licence-ouverte-open-licence"
