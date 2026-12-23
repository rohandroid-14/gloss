package io.github.rohandroid14.gloss.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.annotation.RawRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.rohandroid14.gloss.R
import io.github.rohandroid14.gloss.data.dictionary.Dictionary
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class Licence(val title: String, @param:RawRes val text: Int) {
    CASLON("Libre Caslon Display", R.raw.licence_caslon),
    FIGTREE("Figtree", R.raw.licence_figtree),
    APACHE("Apache License 2.0", R.raw.licence_apache),
    PROTOBUF("Protocol Buffers", R.raw.licence_protobuf),
}

@Composable
internal fun AboutBlock(dictionary: Dictionary, onLicence: (Licence) -> Unit) = Block("About Gloss", Gloss.colors.background) {
    val collected by produceState<String?>(null) { value = dictionary.collectedOn() }
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    Text("Version $version")

    Heading("Privacy")
    Text(
        "Your words stay on this phone. Gloss has no account, no ads and no tracking. If you use Android’s own backup, " +
            "it keeps a copy in your Google account.",
    )
    Text(
        "When the offline dictionary doesn’t have a word, Gloss sends that word, and nothing else, to " +
            "freedictionaryapi.com to look it up.",
        Modifier.padding(top = 8.dp),
    )
    Text(
        "What you say is handled by your phone’s speech service, which may use the internet.",
        Modifier.padding(top = 8.dp),
    )

    Heading("Definitions")
    Text(
        "From Wiktionary, by way of kaikki.org, under the Creative Commons licence CC BY-SA 4.0. " +
            "Gloss shortens entries and leaves some out." +
            collected?.let { " Collected on $it." }.orEmpty(),
    )
    Link("Wiktionary", "https://en.wiktionary.org")
    Link("kaikki.org", "https://kaikki.org")
    Link("CC BY-SA 4.0", "https://creativecommons.org/licenses/by-sa/4.0/")

    Heading("Fonts")
    Text("Libre Caslon Display and Figtree, under the SIL Open Font License.")
    TextLink("Libre Caslon Display licence") { onLicence(Licence.CASLON) }
    TextLink("Figtree licence") { onLicence(Licence.FIGTREE) }

    Heading("Software")
    Text(
        "Built with Kotlin, kotlinx.coroutines and kotlinx.serialization by JetBrains, and AndroidX libraries by " +
            "The Android Open Source Project (Compose, Room, Glance, WorkManager, Navigation, Lifecycle), " +
            "under the Apache License 2.0.",
    )
    TextLink("Apache License 2.0") { onLicence(Licence.APACHE) }
    Text("AndroidX contains Protocol Buffers by Google, under the BSD 3-Clause License.")
    TextLink("Protocol Buffers licence") { onLicence(Licence.PROTOBUF) }
}

/** For example "1 October 2026"; null when it is not known. */
private suspend fun Dictionary.collectedOn(): String? = try {
    sourceDate()?.let { LocalDate.parse(it).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)) }
} catch (_: IOException) {
    null
}

@Composable
private fun Heading(text: String) =
    Text(text, Modifier.padding(top = 22.dp, bottom = 4.dp).semantics { heading() }, style = GlossType.Label)

@Composable
private fun Link(text: String, address: String) {
    val context = LocalContext.current
    TextLink(text) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, address.toUri()))
        } catch (_: ActivityNotFoundException) {
            // Without a browser there is nothing to open.
        }
    }
}

@Composable
private fun TextLink(text: String, onClick: () -> Unit) = Box(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.CenterStart,
) { Text(text, textDecoration = TextDecoration.Underline) }

@Composable
internal fun LicenceText(licence: Licence, onBack: () -> Unit) = Page(licence.title, onBack) {
    val resources = LocalResources.current
    val text by produceState("", licence) {
        value = withContext(Dispatchers.IO) { resources.openRawResource(licence.text).bufferedReader().use { it.readText() } }
    }
    Text(text, Modifier.padding(horizontal = 26.dp), style = GlossType.Small)
}
