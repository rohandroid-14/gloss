package io.github.rohandroid14.gloss.ui.flashcards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.ui.components.BarButton
import io.github.rohandroid14.gloss.ui.components.FittedWord
import io.github.rohandroid14.gloss.ui.components.GlossIcons
import io.github.rohandroid14.gloss.ui.components.PrimaryButton
import io.github.rohandroid14.gloss.ui.components.Rule
import io.github.rohandroid14.gloss.ui.components.SectionHeader
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType

// Shared by the flashcards and quiz screens.

/** Keeps content clear of side bars and cut-outs; blocks still run under the top and bottom bars. */
@Composable
fun SessionScreen(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Gloss.colors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        content = content,
    )
}

@Composable
fun SessionHeader(progress: String, onClose: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    SectionHeader(Modifier.statusBarsPadding().padding(bottom = 10.dp)) {
        actions()
        Text(progress, Modifier.weight(1f), style = GlossType.Small, textAlign = TextAlign.End)
        BarButton(GlossIcons.Close, "Close", onClose, Modifier.offset(x = 11.dp))
    }
}

/** The full-width button at the very bottom, in the place where the ratings and Next appear. */
@Composable
fun SessionBar(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Gloss.colors.ink,
    textColor: Color = Gloss.colors.onInk,
) {
    Box(
        modifier
            .fillMaxWidth()
            .background(color)
            .clickable(role = Role.Button, onClick = onClick)
            .navigationBarsPadding()
            .heightIn(min = BarHeight)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = textColor, style = GlossType.Body.copy(fontSize = 18.sp), textAlign = TextAlign.Center)
    }
}

val BarHeight = 84.dp

/** A tab's first page: a title, one large block with the main action low in it, and [below]. */
@Composable
fun TabPage(
    title: String,
    color: Color,
    contentPadding: PaddingValues,
    heading: String,
    text: String,
    action: String,
    onAction: () -> Unit,
    large: Boolean = false,
    belowHeight: Dp = 64.dp,
    below: @Composable ColumnScope.() -> Unit = {},
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val block = maxHeight - contentPadding.calculateTopPadding() - contentPadding.calculateBottomPadding() - 166.dp - belowHeight
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding)) {
            SectionHeader()
            FittedWord(
                title,
                Modifier.padding(start = 26.dp, end = 26.dp, top = 20.dp, bottom = 18.dp).semantics { heading() },
                GlossType.Title,
            )
            MessageBlock(color, heading, text, large, minHeight = maxOf(block, 240.dp)) {
                PrimaryButton(action, onAction, Modifier.fillMaxWidth())
            }
            below()
        }
    }
}

@Composable
fun MessageBlock(
    color: Color,
    heading: String,
    text: String,
    large: Boolean = false,
    minHeight: Dp = 240.dp,
    action: @Composable () -> Unit = {},
) {
    Column(
        Modifier.fillMaxWidth().background(color).heightIn(min = minHeight).padding(26.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(heading, style = if (large) GlossType.Hero else GlossType.Heading)
            Text(text, Modifier.padding(top = 8.dp, bottom = 26.dp), style = GlossType.Large)
        }
        action()
    }
}

/** End of a review or a quiz: the result, the words that need another look, and a way out. */
@Composable
fun ColumnScope.SessionSummary(
    color: Color,
    heading: String,
    text: String,
    missedTitle: String,
    missed: List<Word>,
    onDone: () -> Unit,
) {
    Column(Modifier.weight(1f).background(Gloss.colors.background).verticalScroll(rememberScrollState())) {
        MessageBlock(color, heading, text)
        if (missed.isNotEmpty()) {
            Text(
                missedTitle,
                Modifier.padding(start = 26.dp, end = 26.dp, top = 22.dp, bottom = 4.dp).semantics { heading() },
                style = GlossType.Label,
            )
            missed.forEachIndexed { index, word ->
                if (index > 0) Rule()
                Column(Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 13.dp)) {
                    FittedWord(word.term, style = GlossType.Word)
                    Text(word.meaning)
                }
            }
        }
        Spacer(Modifier.padding(bottom = 26.dp))
    }
    SessionBar("Done", onDone)
}
