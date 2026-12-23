package io.github.rohandroid14.gloss.ui.flashcards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.domain.Rating
import io.github.rohandroid14.gloss.ui.components.BarButton
import io.github.rohandroid14.gloss.ui.components.GlossIcons
import io.github.rohandroid14.gloss.ui.components.Rule
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType

@Composable
fun ReviewScreen(app: GlossApp, onClose: () -> Unit) {
    val model = viewModel { ReviewViewModel(app.words, app.scope) }
    val state by model.state.collectAsStateWithLifecycle()
    val word = state.word
    SessionScreen {
        SessionHeader(if (word == null) "" else state.progress, onClose) {
            if (state.canUndo) BarButton(GlossIcons.Undo, "Undo last rating", model::undo)
        }
        when {
            state.loading -> Unit
            word != null -> {
                // A new turn starts as a new card, so the next answer never shows while the card turns back.
                key(state.turn) {
                    FlipCard(word, state.flipped, model::flip, { app.speaker.speak(word.term) }, Modifier.weight(1f))
                }
                if (state.flipped) Ratings(state.gaps) { model.rate(state.turn, it) }
                else SessionBar("Show meaning", model::flip)
            }
            state.total == 0 -> SessionSummary(
                color = Gloss.colors.green,
                heading = "Nothing due",
                text = "Every word is resting until its next review.",
                missedTitle = "",
                missed = emptyList(),
                onDone = onClose,
            )
            else -> SessionSummary(
                color = Gloss.colors.green,
                heading = "Review done",
                text = summary(state.total, state.missed.size),
                missedTitle = "Rated Again",
                missed = state.missed,
                onDone = onClose,
            )
        }
    }
}

private fun summary(total: Int, missed: Int): String {
    val words = if (total == 1) "1 word" else "$total words"
    return if (missed == 0) "You remembered ${if (total == 1) "it" else "all $words"}."
    else "You remembered ${total - missed} of $words the first time."
}

@Composable
private fun Ratings(gaps: Map<Rating, String>, onRate: (Rating) -> Unit) {
    val colors = listOf(Gloss.colors.background, Gloss.colors.pink, Gloss.colors.lilac, Gloss.colors.green)
    // Four columns are too narrow for large text.
    val perRow = if (LocalDensity.current.fontScale > 1.3f) 2 else 4
    Column {
        Rule()
        val rows = Rating.entries.chunked(perRow)
        rows.forEachIndexed { index, ratings ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                ratings.forEach { rating ->
                    RatingButton(
                        rating,
                        gaps[rating].orEmpty(),
                        colors[rating.ordinal],
                        atBottom = index == rows.lastIndex,
                        modifier = Modifier.weight(1f),
                    ) { onRate(rating) }
                }
            }
        }
    }
}

@Composable
private fun RatingButton(
    rating: Rating,
    gap: String,
    color: Color,
    atBottom: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .fillMaxHeight()
            .background(color)
            .clickable(role = Role.Button, onClick = onClick)
            .then(if (atBottom) Modifier.navigationBarsPadding() else Modifier)
            .heightIn(min = BarHeight)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            rating.name.lowercase().replaceFirstChar(Char::uppercaseChar),
            style = GlossType.Body.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
        )
        Text(gap, style = GlossType.Small, textAlign = TextAlign.Center)
    }
}
