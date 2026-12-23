package io.github.rohandroid14.gloss.ui.flashcards

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.ui.Routes
import io.github.rohandroid14.gloss.ui.components.GlossIcons
import io.github.rohandroid14.gloss.ui.components.Rule
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType

@Composable
fun FlashcardsScreen(app: GlossApp, go: (String) -> Unit, contentPadding: PaddingValues) {
    val loaded by remember { app.words.overview() }.collectAsStateWithLifecycle<Overview?>(null)
    val overview = loaded ?: return // nothing while loading, so the empty message never flashes
    when {
        overview.words == 0 -> TabPage(
            title = "Flashcards",
            color = Gloss.colors.lilac,
            contentPadding = contentPadding,
            heading = "No words yet",
            text = "Words you add come here for review, spaced out so that they stay with you.",
            action = "Add a word",
            onAction = { go(Routes.ADD) },
        )
        overview.ready == 0 -> TabPage(
            title = "Flashcards",
            color = Gloss.colors.lilac,
            contentPadding = contentPadding,
            heading = "Waiting for definitions",
            text = pendingText(overview.pending) + " Review starts once they are found.",
            action = "Browse words",
            onAction = { go(Routes.BROWSE) },
        )
        overview.due == 0 -> TabPage(
            title = "Flashcards",
            color = Gloss.colors.green,
            contentPadding = contentPadding,
            heading = "Nothing due",
            text = "Next review ${overview.nextReview}.",
            action = "Browse words",
            onAction = { go(Routes.BROWSE) },
        ) { Pending(overview.pending) }
        else -> TabPage(
            title = "Flashcards",
            color = Gloss.colors.lilac,
            contentPadding = contentPadding,
            heading = "${overview.due}",
            text = if (overview.due == 1) "word due" else "words due",
            action = "Start review",
            onAction = { go(Routes.REVIEW) },
            large = true,
            belowHeight = if (overview.pending > 0) 120.dp else 64.dp,
        ) {
            BrowseRow(overview.words) { go(Routes.BROWSE) }
            Pending(overview.pending)
        }
    }
}

@Composable
private fun BrowseRow(words: Int, onClick: () -> Unit) {
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 64.dp)
                .padding(horizontal = 26.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (words == 1) "Browse 1 word" else "Browse all $words words", Modifier.weight(1f))
            Icon(GlossIcons.Forward, null, Modifier.size(22.dp))
        }
        Rule()
    }
}

@Composable
private fun Pending(pending: Int) {
    if (pending > 0) {
        Text(
            pendingText(pending),
            Modifier.padding(horizontal = 26.dp, vertical = 16.dp),
            color = Gloss.colors.muted,
            style = GlossType.Small,
        )
    }
}

fun pendingText(pending: Int): String =
    if (pending == 1) "1 word gets its definition when you are online."
    else "$pending words get their definitions when you are online."
