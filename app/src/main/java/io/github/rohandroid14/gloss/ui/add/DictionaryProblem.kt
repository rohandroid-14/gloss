package io.github.rohandroid14.gloss.ui.add

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.rohandroid14.gloss.data.dictionary.DictionaryUnavailableException
import io.github.rohandroid14.gloss.ui.components.LinkButton

/** Shown when the dictionary could not be unpacked, usually because the phone is full. */
@Composable
fun DictionaryProblem(problem: DictionaryUnavailableException, onRetry: () -> Unit) {
    Column(Modifier.padding(top = 18.dp)) {
        Text(problem.help(), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        LinkButton("Try again", onRetry)
    }
}

internal fun DictionaryUnavailableException.help(): String {
    val fix = if (storageFull) {
        val megabytes = (neededBytes + 999_999) / 1_000_000
        "The phone is too full for the dictionary. Free up $megabytes MB, then try again."
    } else {
        "Gloss couldn’t open its dictionary. Try again, or restart the phone."
    }
    return "$fix You can also save the word now and Gloss will add the meaning later."
}
