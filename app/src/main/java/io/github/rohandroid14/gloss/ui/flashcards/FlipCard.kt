package io.github.rohandroid14.gloss.ui.flashcards

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.domain.LearningState
import io.github.rohandroid14.gloss.ui.components.BarButton
import io.github.rohandroid14.gloss.ui.components.FittedWord
import io.github.rohandroid14.gloss.ui.components.GlossIcons
import io.github.rohandroid14.gloss.ui.components.Rule
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType
import kotlin.math.roundToInt

/** The word on one side, its meaning on the other. Compose skips the turn when animations are off. */
@Composable
fun FlipCard(word: Word, flipped: Boolean, onFlip: () -> Unit, onSpeak: () -> Unit, modifier: Modifier = Modifier) {
    val angle by animateFloatAsState(if (flipped) 180f else 0f, tween(380), label = "flip")
    val answer = angle > 90f
    val scroll = rememberScrollState()
    var wordTop by remember { mutableIntStateOf(0) }
    // Where the answer does not fit, start at the word instead of the space above it.
    LaunchedEffect(answer) {
        if (!answer) return@LaunchedEffect
        withFrameNanos { } // the answer has to be laid out before there is anything to scroll
        scroll.scrollTo(wordTop)
    }
    Column(
        modifier
            .graphicsLayer {
                rotationY = if (angle > 90f) angle - 180f else angle
                cameraDistance = 24f * density
            }
            .fillMaxSize()
            .background(stateColor(word.state))
            .then(if (flipped) Modifier else Modifier.clickable(onClickLabel = "Show meaning", onClick = onFlip))
            .verticalScroll(scroll)
            .padding(26.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                word.state.label,
                Modifier.clip(CircleShape).background(Gloss.colors.surface).padding(horizontal = 14.dp, vertical = 6.dp),
                style = GlossType.Small,
            )
            Spacer(Modifier.weight(1f))
            BarButton(GlossIcons.Sound, "Say the word", onSpeak, Modifier.offset(x = 11.dp))
        }
        Column(Modifier.padding(top = 26.dp).onPlaced { wordTop = it.positionInParent().y.roundToInt() }) {
            FittedWord(word.term)
            if (answer) Answer(word)
        }
    }
}

@Composable
private fun Answer(word: Word) {
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        val entry = word.entry
        val sound = listOfNotNull(entry?.partOfSpeech, entry?.ipa?.firstOrNull()).filter { it.isNotEmpty() }
        if (sound.isNotEmpty()) Text(sound.joinToString("   "), Modifier.padding(top = 4.dp))
        Text(
            word.meaning.ifEmpty { "Waiting for a definition" },
            Modifier.padding(top = 16.dp),
            style = GlossType.Large,
        )
        word.examples.forEach { Text("“$it”", Modifier.padding(top = 10.dp)) }
        if (word.sourceTitle.isNotEmpty() || word.note.isNotEmpty()) {
            Rule(Modifier.padding(vertical = 18.dp))
            Text(word.sourceTitle.ifEmpty { "Where I met it" }, style = GlossType.Label)
            if (word.note.isNotEmpty()) Text(word.note, Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun stateColor(state: LearningState): Color = when (state) {
    LearningState.NEW -> Gloss.colors.lilac
    LearningState.LEARNING -> Gloss.colors.pink
    LearningState.MEMORIZED -> Gloss.colors.green
}
