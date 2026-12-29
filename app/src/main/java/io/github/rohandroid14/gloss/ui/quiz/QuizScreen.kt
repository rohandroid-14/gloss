package io.github.rohandroid14.gloss.ui.quiz

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.domain.QuizBuilder
import io.github.rohandroid14.gloss.ui.Routes
import io.github.rohandroid14.gloss.ui.flashcards.Overview
import io.github.rohandroid14.gloss.ui.flashcards.TabPage
import io.github.rohandroid14.gloss.ui.flashcards.overview
import io.github.rohandroid14.gloss.ui.flashcards.pendingText
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType

@Composable
fun QuizScreen(app: GlossApp, go: (String) -> Unit, contentPadding: PaddingValues) {
    val loaded by remember { app.words.overview() }.collectAsStateWithLifecycle<Overview?>(null)
    val overview = loaded ?: return
    when {
        overview.words == 0 -> TabPage(
            title = "Quiz",
            color = Gloss.colors.green,
            contentPadding = contentPadding,
            heading = "No words yet",
            text = "The quiz asks about words you have added. One word is enough to start.",
            action = "Add a word",
            onAction = { go(Routes.ADD) },
        )
        overview.ready == 0 -> TabPage(
            title = "Quiz",
            color = Gloss.colors.green,
            contentPadding = contentPadding,
            heading = "Waiting for definitions",
            text = pendingText(overview.pending) + " The quiz starts once Gloss has found one.",
            action = "Browse words",
            onAction = { go(Routes.BROWSE) },
        )
        else -> TabPage(
            title = "Quiz",
            color = Gloss.colors.green,
            contentPadding = contentPadding,
            heading = minOf(QuizBuilder.QUESTIONS, overview.ready).let { if (it == 1) "1 question" else "$it questions" },
            text = "Match words with meanings, and fill the blanks in your own sentences.",
            action = "Start quiz",
            onAction = { go(Routes.QUIZ_SESSION) },
            belowHeight = if (overview.due > 0) 64.dp else 0.dp,
        ) {
            if (overview.due > 0) {
                val order = if (overview.due == 1) {
                    "1 word is due and comes first."
                } else {
                    "${overview.due} words are due and come first."
                }
                Text(
                    order,
                    Modifier.padding(horizontal = 26.dp, vertical = 16.dp),
                    color = Gloss.colors.muted,
                    style = GlossType.Small,
                )
            }
        }
    }
}
