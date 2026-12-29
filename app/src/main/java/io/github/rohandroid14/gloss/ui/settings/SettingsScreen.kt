package io.github.rohandroid14.gloss.ui.settings

import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.domain.localDate
import io.github.rohandroid14.gloss.ui.components.BarButton
import io.github.rohandroid14.gloss.ui.components.GlossIcons
import io.github.rohandroid14.gloss.ui.components.PrimaryButton
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType
import io.github.rohandroid14.gloss.ui.theme.ThemePreference
import io.github.rohandroid14.gloss.widget.DailyWordWidgetReceiver
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun SettingsScreen(app: GlossApp, onBack: () -> Unit) {
    val model = viewModel { BackupViewModel(app) }
    var licence by rememberSaveable { mutableStateOf<Licence?>(null) }
    val shown = licence
    if (shown != null) {
        BackHandler { licence = null }
        LicenceText(shown) { licence = null }
        return
    }
    Page("Settings", onBack) {
        AppearanceBlock(app.theme)
        BackupBlock(app, model)
        WidgetBlock()
        AboutBlock(app.dictionary) { licence = it }
    }
}

/** A scrolling page with a back button and a large title, clear of the system bars. */
@Composable
internal fun Page(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val insets = WindowInsets.safeDrawing
    Column(
        Modifier
            .fillMaxSize()
            .background(Gloss.colors.background)
            .windowInsetsPadding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        BarButton(GlossIcons.Back, "Back", onBack, Modifier.padding(start = 15.dp, top = 4.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(
                title,
                Modifier.padding(start = 26.dp, end = 26.dp, top = 12.dp, bottom = 18.dp).semantics { heading() },
                style = GlossType.Title,
            )
            content()
            Spacer(Modifier.height(insets.asPaddingValues().calculateBottomPadding()))
        }
    }
}

@Composable
internal fun Block(title: String, color: Color? = null, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier
        .fillMaxWidth()
        .then(if (color != null) Modifier.background(color) else Modifier)
        .padding(horizontal = 26.dp, vertical = 22.dp),
) {
    Text(title, Modifier.padding(bottom = 6.dp).semantics { heading() }, style = GlossType.Word)
    content()
}

@Composable
private fun AppearanceBlock(theme: ThemePreference) = Block("Appearance", Gloss.colors.lilac) {
    val dark by theme.darkMode.collectAsStateWithLifecycle()
    Text("Choose dark or light mode.")
    Row(Modifier.padding(top = 14.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ThemeOption("Dark", selected = dark, onClick = { theme.setDarkMode(true) })
        ThemeOption("Light", selected = !dark, onClick = { theme.setDarkMode(false) })
    }
}

@Composable
private fun ThemeOption(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .widthIn(min = 116.dp)
            .heightIn(min = 48.dp)
            .clip(ThemeOptionShape)
            .background(if (selected) Gloss.colors.ink else Gloss.colors.surface)
            .border(1.5.dp, Gloss.colors.ink, ThemeOptionShape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (selected) Gloss.colors.onInk else Gloss.colors.ink,
            style = GlossType.Small,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private val ThemeOptionShape = RoundedCornerShape(12.dp)
private val SecondaryButtonStyle = GlossType.Body.copy(fontSize = 18.sp)
private val ExportDateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy")

@Composable
private fun SecondaryButton(text: String, onClick: () -> Unit, enabled: Boolean = true) = OutlinedButton(
    onClick,
    Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 64.dp),
    enabled,
    colors = ButtonDefaults.outlinedButtonColors(contentColor = Gloss.colors.ink),
    border = BorderStroke(1.5.dp, Gloss.colors.ink),
) { Text(text, style = SecondaryButtonStyle, maxLines = 1, overflow = TextOverflow.Ellipsis) }

@Composable
private fun BackupBlock(app: GlossApp, model: BackupViewModel) = Block("Backup", Gloss.colors.pink) {
    val state by model.state.collectAsStateWithLifecycle()
    val lastExport by model.lastExport.collectAsStateWithLifecycle()
    var pickerMissing by remember { mutableStateOf(false) }
    val create = rememberLauncherForActivityResult(CreateDocument("application/json")) { it?.let(model::export) }
    val open = rememberLauncherForActivityResult(OpenDocument()) { it?.let(model::open) }
    fun <T> ManagedActivityResultLauncher<T, Uri?>.start(input: T) {
        pickerMissing = try {
            launch(input)
            false
        } catch (_: ActivityNotFoundException) {
            true
        }
    }

    Text("One file with all your words, notes and progress. Keep it somewhere other than this phone.")
    lastExport?.let { Text(exportHint(it), Modifier.padding(top = 8.dp), style = GlossType.Small) }

    val message = when (val current = state) {
        BackupState.Idle -> null
        is BackupState.Working -> current.text
        is BackupState.Ready -> "Backup from ${date(current.file.exportedAt)}. ${previewText(current.summary)}"
        is BackupState.Done -> current.text
        is BackupState.Failed -> current.text
    }
    Text(
        if (pickerMissing) "This phone has no app for choosing files. Install a file manager, then try again." else message.orEmpty(),
        Modifier.padding(top = if (message == null && !pickerMissing) 0.dp else 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
        style = GlossType.Label,
    )
    Spacer(Modifier.height(18.dp))
    val ready = state as? BackupState.Ready
    if (ready != null) {
        if (ready.summary.added + ready.summary.updated > 0) {
            PrimaryButton("Import", model::import, Modifier.fillMaxWidth())
            SecondaryButton("Cancel", model::cancelImport)
        } else {
            PrimaryButton("OK", model::cancelImport, Modifier.fillMaxWidth())
        }
    } else {
        val idle = state !is BackupState.Working
        PrimaryButton(
            "Export all words",
            { create.start("gloss-${localDate(app.words.now(), ZoneId.systemDefault())}.json") },
            Modifier.fillMaxWidth(),
            enabled = idle && (lastExport?.total ?: 0) > 0,
        )
        // Some file providers do not label JSON files, so every file can be chosen and is checked afterwards.
        SecondaryButton("Import a backup", { open.start(arrayOf("*/*")) }, enabled = idle)
    }
}

private fun date(time: Long): String =
    localDate(time, ZoneId.systemDefault()).format(ExportDateFormat)

private fun exportHint(last: LastExport): String = when {
    last.total == 0 -> "There are no words to export yet."
    last.at == null -> "You have not exported your words yet."
    last.added == 0 -> "Last export: ${date(last.at)}."
    else -> "Last export: ${date(last.at)}. ${count(last.added)} added since."
}

@Composable
private fun WidgetBlock() = Block("Word of the day", Gloss.colors.sky) {
    val context = LocalContext.current
    val manager = remember { AppWidgetManager.getInstance(context) }
    var refused by rememberSaveable { mutableStateOf(!manager.isRequestPinAppWidgetSupported) }
    Text("A widget for your home screen that shows one of your words, new every day.")
    if (refused) {
        Text(
            "To add it, touch and hold an empty spot on your home screen, choose Widgets, then Gloss.",
            Modifier.padding(top = 8.dp),
        )
    } else {
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Add the widget", { refused = !manager.requestPin(context) }, Modifier.fillMaxWidth())
    }
}

/** Asks the home screen to place the widget. Returns false when it cannot. */
private fun AppWidgetManager.requestPin(context: Context): Boolean =
    requestPinAppWidget(ComponentName(context, DailyWordWidgetReceiver::class.java), null, null)
