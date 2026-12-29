package io.github.rohandroid14.gloss.ui.quiz

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.domain.BLANK
import io.github.rohandroid14.gloss.domain.QuestionKind
import io.github.rohandroid14.gloss.domain.QuizQuestion
import io.github.rohandroid14.gloss.ui.components.BarButton
import io.github.rohandroid14.gloss.ui.components.FittedWord
import io.github.rohandroid14.gloss.ui.components.GlossIcons
import io.github.rohandroid14.gloss.ui.components.Rule
import io.github.rohandroid14.gloss.ui.flashcards.BarHeight
import io.github.rohandroid14.gloss.ui.flashcards.SessionHeader
import io.github.rohandroid14.gloss.ui.flashcards.SessionScreen
import io.github.rohandroid14.gloss.ui.flashcards.SessionSummary
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType
import io.github.rohandroid14.gloss.ui.theme.inPalette
import io.github.rohandroid14.gloss.ui.theme.quizBandColors

@Composable
fun QuizSessionScreen(app: GlossApp, onClose: () -> Unit) {
    val model = viewModel { QuizViewModel(app.dictionary, app.words, app.scope) }
    val state by model.state.collectAsStateWithLifecycle()
    val question = state.question
    SessionScreen {
        SessionHeader(if (question == null) "" else state.progress, onClose)
        when {
            state.loading -> Unit
            question != null -> {
                key(state.turn) {
                    BoxWithConstraints(Modifier.weight(1f)) {
                        // The options take the lower part, within reach of the thumb.
                        val band = (maxHeight * 0.62f / question.options.size).coerceIn(72.dp, 118.dp)
                        Column(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Prompt(question, answered = state.chosen != null) { app.speaker.speak(question.prompt) }
                            Options(question, state.turn, state.chosen, state.pending, band) { model.tap(state.turn, it) }
                        }
                    }
                }
                if (state.chosen == null) Hint(pending = state.pending != null) else Result(state, model::next)
            }
            state.total == 0 -> SessionSummary(
                color = Gloss.colors.pink,
                heading = "Not enough words",
                text = "There are too few words to choose from. Add another word, then try again.",
                missedTitle = "",
                missed = emptyList(),
                onDone = onClose,
            )
            else -> SessionSummary(
                color = Gloss.colors.green,
                heading = "${state.right} of ${state.total}",
                text = if (state.missed.isEmpty()) "All right the first time." else "right the first time",
                missedTitle = "Look at these again",
                missed = state.missed,
                onDone = onClose,
            )
        }
    }
}

@Composable
private fun Prompt(question: QuizQuestion, answered: Boolean, onSpeak: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 26.dp, end = 26.dp, top = 16.dp, bottom = 26.dp)) {
        val flowsOn = question.kind == QuestionKind.WORD_FOR_MEANING && readsOn(question.prompt)
        val lead = when (question.kind) {
            QuestionKind.MEANING_OF_WORD -> "What does this word mean?"
            QuestionKind.WORD_FOR_MEANING -> if (flowsOn) "Which word means" else "Which word has this meaning?"
            QuestionKind.FILL_THE_BLANK -> "Which word is missing?"
        }
        Text(lead, Modifier.padding(bottom = 10.dp))
        if (question.kind == QuestionKind.MEANING_OF_WORD) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FittedWord(question.prompt, Modifier.weight(1f), GlossType.Title)
                BarButton(GlossIcons.Sound, "Say the word", onSpeak)
            }
        } else {
            val shown = when {
                flowsOn -> question.prompt.replaceFirstChar(Char::lowercaseChar) + "?"
                answered -> question.solved
                else -> question.prompt
            }
            Text(
                shown,
                // Screen readers would otherwise read four underscores.
                Modifier.semantics { contentDescription = shown.replace(BLANK, "blank") },
                style = promptStyle(shown),
            )
        }
    }
}

/** Meanings and sentences can be long, so longer ones are set smaller. */
private fun promptStyle(text: String): TextStyle = when {
    text.length <= 60 -> GlossType.Heading
    text.length <= 140 -> GlossType.Word
    else -> GlossType.Large
}

private val smallWords = setOf("a", "an", "the", "to", "of", "in", "with", "having", "not", "using", "being", "very")

/**
 * "A whispering sound" can follow "Which word means" as "a whispering sound?". Other first words keep their
 * capital, because it may belong to a name.
 */
private fun readsOn(meaning: String) = meaning.substringBefore(' ').lowercase() in smallWords

private val OptionAnimSpec = tween<Float>(220)
private val NextLabelStyle = GlossType.Body.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun Options(question: QuizQuestion, turn: Int, chosen: Int?, pending: Int?, band: Dp, onChoose: (Int) -> Unit) {
    // Green is kept for the right answer.
    val palette = Gloss.colors
    val colors = remember(turn, question.options.size, palette) {
        quizBandColors(turn, question.options.size).map { it.inPalette(palette) }
    }
    val answerView = remember { BringIntoViewRequester() }
    LaunchedEffect(chosen) { if (chosen != null) answerView.bringIntoView() }
    val style = if (question.kind == QuestionKind.MEANING_OF_WORD) GlossType.Body else GlossType.Word
    Column {
        question.options.forEachIndexed { index, option ->
            val right = chosen != null && index == question.answer
            val wrong = chosen == index && index != question.answer
            OptionRow(
                option = option,
                style = style,
                band = band,
                bg = when {
                    right -> palette.green
                    wrong -> palette.red
                    else -> colors[index % colors.size]
                },
                right = right,
                wrong = wrong,
                dimmed = chosen != null && !right && !wrong,
                isPending = chosen == null && pending == index,
                enabled = chosen == null,
                answerView = if (index == question.answer) answerView else null,
                onClick = { onChoose(index) },
            )
        }
    }
}

@Composable
private fun OptionRow(
    option: String,
    style: TextStyle,
    band: Dp,
    bg: Color,
    right: Boolean,
    wrong: Boolean,
    dimmed: Boolean,
    isPending: Boolean,
    enabled: Boolean,
    answerView: BringIntoViewRequester?,
    onClick: () -> Unit,
) {
    val highlighted = right || wrong
    val highlightProgress = animateFloatAsState(if (highlighted) 1f else 0f, OptionAnimSpec, label = "highlight")
    val dimProgress = animateFloatAsState(if (dimmed) 1f else 0f, OptionAnimSpec, label = "dim")
    Row(
        Modifier
            .fillMaxWidth()
            .zIndex(if (highlighted) 2f else 0f)
            .graphicsLayer {
                val highlight = highlightProgress.value
                val dim = dimProgress.value
                val scale = 1f + 0.025f * highlight
                scaleX = scale
                scaleY = scale
                translationY = (-4.dp * highlight).toPx()
                shadowElevation = (14.dp * highlight).toPx()
                alpha = 1f - 0.45f * dim
                val blurPx = (6.dp * dim).toPx()
                renderEffect = if (blurPx > 0.5f) BlurEffect(blurPx, blurPx, TileMode.Clamp) else null
                clip = blurPx > 0.5f
            }
            .then(if (answerView != null) Modifier.bringIntoViewRequester(answerView) else Modifier)
            .background(bg)
            .then(if (isPending) Modifier.border(3.dp, Gloss.colors.ink) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = band)
            .padding(horizontal = 26.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(option, Modifier.weight(1f), style = style)
        if (isPending) {
            Text(
                "Confirm",
                Modifier
                    .padding(start = 12.dp)
                    .background(Gloss.colors.ink, CircleShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                color = Gloss.colors.confirmGreen,
                style = GlossType.Label,
            )
        }
        if (right) Mark(GlossIcons.Check, "Right answer", filled = true)
        if (wrong) Mark(GlossIcons.Close, "Your answer, wrong", filled = false)
    }
}

@Composable
private fun Mark(icon: ImageVector, label: String, filled: Boolean) {
    Box(
        Modifier
            .padding(start = 12.dp)
            .size(44.dp)
            .background(if (filled) Gloss.colors.ink else Color.Transparent, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, Modifier.size(22.dp), tint = if (filled) Gloss.colors.onInk else Gloss.colors.ink)
    }
}

/** Keeps the place of the result, so nothing moves when it appears. */
@Composable
private fun Hint(pending: Boolean) {
    Column {
        Rule()
        Box(
            Modifier.fillMaxWidth().navigationBarsPadding().heightIn(min = BarHeight - 1.5.dp)
                .padding(horizontal = 26.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (pending) {
                Text(
                    "Tap again to confirm",
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = Gloss.colors.ink,
                )
            } else {
                Text("Choose an answer", color = Gloss.colors.muted)
            }
        }
    }
}

@Composable
private fun Result(state: QuizState, onNext: () -> Unit) {
    val question = state.question ?: return
    val text = buildString {
        append(if (state.correct) "Correct." else "Not quite.")
        if (!state.correct && question.kind != QuestionKind.MEANING_OF_WORD) {
            append(" It is ${question.options[question.answer]}.")
        }
        if (state.back.isNotEmpty()) append(" Back ${state.back.replace(' ', '\u00A0')}")
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(Gloss.colors.ink)
            .clickable(role = Role.Button, onClick = onNext)
            .navigationBarsPadding()
            .heightIn(min = BarHeight)
            .padding(horizontal = 26.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text,
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = Gloss.colors.onInk,
            style = GlossType.Small,
            textAlign = TextAlign.Center,
        )
        Row(
            Modifier.padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Next",
                color = Gloss.colors.onInk,
                style = NextLabelStyle,
            )
            Icon(
                GlossIcons.Forward,
                null,
                Modifier.padding(start = 8.dp).size(20.dp),
                tint = Gloss.colors.onInk,
            )
        }
    }
}
