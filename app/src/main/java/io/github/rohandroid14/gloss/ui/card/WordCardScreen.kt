package io.github.rohandroid14.gloss.ui.card

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.activity.compose.LocalActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.data.dictionary.UnknownWords
import io.github.rohandroid14.gloss.domain.addedText
import io.github.rohandroid14.gloss.domain.ipaToRespelling
import io.github.rohandroid14.gloss.domain.nextReviewText
import io.github.rohandroid14.gloss.domain.pickSimpleExample
import io.github.rohandroid14.gloss.ui.Routes
import io.github.rohandroid14.gloss.ui.components.BarButton
import io.github.rohandroid14.gloss.ui.components.FittedWord
import io.github.rohandroid14.gloss.ui.components.GlossIcons
import io.github.rohandroid14.gloss.ui.components.LinkButton
import io.github.rohandroid14.gloss.ui.components.RoundButton
import io.github.rohandroid14.gloss.ui.components.Rule
import io.github.rohandroid14.gloss.ui.components.StatusBarCover
import io.github.rohandroid14.gloss.ui.edit.Heading
import io.github.rohandroid14.gloss.ui.edit.Usage
import io.github.rohandroid14.gloss.ui.edit.meaningsOf
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType
import io.github.rohandroid14.gloss.ui.theme.PastelColors
import io.github.rohandroid14.gloss.ui.theme.PastelSurface
import kotlinx.coroutines.flow.map

/** Tells "still loading" from "no longer there". */
private class Loaded(val word: Word?)

@Composable
fun WordCardScreen(app: GlossApp, id: Long, go: (String) -> Unit, onBack: () -> Unit) {
    val loaded by remember(id) { app.words.observe(id).map(::Loaded) }.collectAsStateWithLifecycle(null)
    var deleted by remember { mutableStateOf<Word?>(null) } // still shown while the screen slides away
    val word = deleted ?: loaded?.word
    when {
        word != null -> Card(
            word = word,
            now = remember(word) { app.words.now() },
            onBack = onBack,
            onEdit = { go(Routes.editWord(id)) },
            onSpeak = { app.speaker.speak(word.term) },
            onDelete = {
                if (deleted == null) {
                    deleted = word
                    app.trash.delete(id)
                    onBack()
                }
            },
        )
        loaded != null -> Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            BarButton(GlossIcons.Back, "Back", onBack, Modifier.padding(start = 14.dp, top = 4.dp))
            Text("This word is no longer in your library.", Modifier.padding(26.dp), style = GlossType.Large)
        }
    }
}

@Composable
private fun Card(word: Word, now: Long, onBack: () -> Unit, onEdit: () -> Unit, onSpeak: () -> Unit, onDelete: () -> Unit) {
    // Lilac and Pink stay light pastels even in dark mode, so keep system bar icons dark while this card is shown.
    val activity = LocalActivity.current
    val view = LocalView.current
    DisposableEffect(activity, view) {
        val window = activity?.window ?: return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, view)
        val prevStatus = controller.isAppearanceLightStatusBars
        val prevNav = controller.isAppearanceLightNavigationBars
        controller.isAppearanceLightStatusBars = true
        controller.isAppearanceLightNavigationBars = true
        onDispose {
            controller.isAppearanceLightStatusBars = prevStatus
            controller.isAppearanceLightNavigationBars = prevNav
        }
    }
    // Pink behind everything, so the last block reaches the bottom of the screen as in the design.
    Column(Modifier.fillMaxSize().background(PastelColors.Pink).verticalScroll(rememberScrollState())) {
        Top(word, onBack, onEdit, onSpeak)
        Column(Modifier.fillMaxWidth().background(Gloss.colors.background).sideInsets().padding(horizontal = 26.dp)) {
            if (word.definitionPending || word.entries.isEmpty()) Pending(word) else Meanings(word)
            if (word.examples.isNotEmpty()) {
                Section("Your own sentences") { word.examples.forEach { Text(it, Modifier.padding(top = 4.dp)) } }
            }
        }
        PastelSurface(PastelColors.Pink, Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().sideInsets().padding(horizontal = 26.dp, vertical = 22.dp)) {
                WhereMet(word, onEdit)
                Spacer(Modifier.height(30.dp))
                Rule(Modifier.padding(bottom = 14.dp))
                Text("${word.state.label}. ${nextReviewText(word, now)}", style = GlossType.Small)
                Text(addedText(word, now), Modifier.padding(top = 4.dp), style = GlossType.Small)
                LinkButton("Delete ${word.term}", onDelete, Modifier.align(Alignment.End))
            }
        }
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
    StatusBarCover(PastelColors.Lilac)
}

/** Keeps text clear of a camera cutout when the phone is turned; the colours still run to the edge. */
@Composable
private fun Modifier.sideInsets() = windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))

@Composable
private fun Top(word: Word, onBack: () -> Unit, onEdit: () -> Unit, onSpeak: () -> Unit) =
    PastelSurface(PastelColors.Lilac, Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().statusBarsPadding().sideInsets()) {
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 26.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                BarButton(GlossIcons.Back, "Back", onBack)
                Spacer(Modifier.weight(1f))
                LinkButton("Edit", onEdit, alignment = Alignment.CenterEnd)
            }
            Column(Modifier.padding(start = 26.dp, end = 26.dp, top = 56.dp, bottom = 22.dp)) {
                FittedWord(word.term)
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val ipa = word.entry?.ipa?.firstOrNull() ?: word.entries.firstNotNullOfOrNull { it.ipa.firstOrNull() }
                    val respelling = remember(ipa) { ipa?.let(::ipaToRespelling) }
                    val meta = remember(word.entry?.partOfSpeech, ipa) { listOfNotNull(word.entry?.partOfSpeech, ipa).joinToString("   ") }
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        if (meta.isNotEmpty()) Text(meta)
                        if (respelling != null) {
                            Text(respelling, Modifier.padding(top = 2.dp), style = GlossType.Label)
                        }
                    }
                    RoundButton(GlossIcons.Sound, "Hear ${word.term}", onSpeak, filled = true)
                }
            }
        }
    }

@Composable
private fun Pending(word: Word) {
    val context = LocalContext.current
    val searched = remember(word) { word.key in UnknownWords(context).all() }
    Text("No meaning yet", Modifier.padding(top = 20.dp), style = GlossType.Large)
    Text(
        if (searched) "Gloss looked in its dictionary and online, and didn’t find this word. If the spelling is wrong, tap Edit."
        else "Gloss hasn’t found this word yet. It will look for the meaning when you’re online.",
        Modifier.padding(top = 6.dp, bottom = 20.dp),
    )
}

private const val SHORT_LIST = 3

@Composable
private fun Meanings(word: Word) {
    val sense = word.sense ?: return
    Usage(sense, Modifier.padding(top = 18.dp))
    Text(sense.gloss, Modifier.padding(top = if (sense.tags.isEmpty()) 20.dp else 4.dp, bottom = 20.dp), style = GlossType.Large)
    val example = remember(sense.examples, word.term) { pickSimpleExample(sense.examples, word.term) }
    if (example != null) Section("Example") { Text(example, Modifier.padding(top = 4.dp)) }
    val origin = remember(word.entry, word.entries) {
        word.entry?.etymology.orEmpty().ifEmpty { word.entries.firstNotNullOfOrNull { e -> e.etymology.ifEmpty { null } }.orEmpty() }
    }
    if (origin.isNotEmpty()) Section("Origin") { Text(origin, Modifier.padding(top = 4.dp)) }
    val synonyms = remember(word.entry, sense, word.term) {
        word.entry?.synonymsOf(sense).orEmpty().filter { !it.equals(word.term, ignoreCase = true) }
    }
    if (synonyms.isNotEmpty()) Section("Similar words") { Text(synonyms.joinToString(", "), Modifier.padding(top = 4.dp)) }

    val others = remember(word.entries, sense) { meaningsOf(word.entries).filter { it.text !== sense } }
    if (others.isEmpty()) return
    var showAll by rememberSaveable { mutableStateOf(false) }
    val shown = if (showAll || others.size <= SHORT_LIST + 1) others else others.take(SHORT_LIST)
    Section("Other meanings") {
        shown.forEachIndexed { index, meaning ->
            if (index == 0 || shown[index - 1].entry != meaning.entry) {
                Text(meaning.partOfSpeech, Modifier.padding(top = 8.dp), color = Gloss.colors.muted, style = GlossType.Small)
            }
            Usage(meaning.text, Modifier.padding(top = 6.dp))
            Text(meaning.text.gloss, Modifier.padding(top = 2.dp, bottom = 6.dp))
        }
        if (shown.size < others.size) LinkButton("Show all ${others.size}", { showAll = true })
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Rule()
    Heading(title, Modifier.padding(top = 16.dp))
    content()
    Spacer(Modifier.height(18.dp))
}

@Composable
private fun WhereMet(word: Word, onEdit: () -> Unit) {
    val source = word.sourceTitle.ifEmpty { word.sourceType.label }
    Row {
        Heading("Where I met it", Modifier.alignByBaseline())
        Text(source, Modifier.weight(1f).padding(start = 16.dp).alignByBaseline(), style = GlossType.Small, textAlign = TextAlign.End)
    }
    if (word.note.isNotEmpty()) Text(word.note, Modifier.padding(top = 10.dp), style = GlossType.Word)
    else if (word.sourceTitle.isEmpty()) LinkButton("Add a title or a note", onEdit)
}
