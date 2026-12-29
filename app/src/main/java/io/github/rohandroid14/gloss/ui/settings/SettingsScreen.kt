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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
import io.github.rohandroid14.gloss.ui.theme.DarkPalette
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType
import io.github.rohandroid14.gloss.ui.theme.LightPalette
import io.github.rohandroid14.gloss.ui.theme.ThemePreference
import io.github.rohandroid14.gloss.widget.DailyWordWidgetReceiver
import io.github.rohandroid14.gloss.widget.WidgetColorOption
import io.github.rohandroid14.gloss.widget.WidgetPalette
import io.github.rohandroid14.gloss.widget.WidgetRefresh
import io.github.rohandroid14.gloss.widget.WidgetTextColor
import io.github.rohandroid14.gloss.widget.newWordOfTheDay
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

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
        WidgetBlock(app)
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

private val ThemeOptionShape = CircleShape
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
private fun WidgetBlock(app: GlossApp) = Block("Word of the day", Gloss.colors.sky) {
    val context = LocalContext.current
    val manager = remember { AppWidgetManager.getInstance(context) }
    var refused by rememberSaveable { mutableStateOf(!manager.isRequestPinAppWidgetSupported) }
    val style by app.widgetPrefs.style.collectAsStateWithLifecycle()
    val dark by app.theme.darkMode.collectAsStateWithLifecycle()
    val selectedBg = style.backgroundArgb ?: if (dark) DarkPalette.lilac.toArgb() else LightPalette.lilac.toArgb()
    val selectedText = style.textColor
        ?: style.backgroundArgb?.let { if (WidgetPalette.isDarkBackground(it)) WidgetTextColor.WHITE else WidgetTextColor.BLACK }
        ?: if (dark) WidgetTextColor.WHITE else WidgetTextColor.BLACK
    val uiScope = rememberCoroutineScope()
    var status by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    var customizeExpanded by rememberSaveable { mutableStateOf(false) }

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

    Spacer(Modifier.height(12.dp))
    val chevronRotation by animateFloatAsState(if (customizeExpanded) 180f else 0f, label = "widgetChevron")
    Row(
        Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .border(1.5.dp, Gloss.colors.ink, CircleShape)
            .clickable(role = Role.Button) { customizeExpanded = !customizeExpanded }
            .semantics { stateDescription = if (customizeExpanded) "Expanded" else "Collapsed" }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "Customize widget",
            Modifier.weight(1f, fill = false),
            style = GlossType.Label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            GlossIcons.ChevronDown,
            contentDescription = null,
            modifier = Modifier.size(18.dp).rotate(chevronRotation),
            tint = Gloss.colors.ink,
        )
    }

    AnimatedVisibility(visible = customizeExpanded) {
        Column {
            Text("Background color", Modifier.padding(top = 20.dp, bottom = 8.dp), style = GlossType.Label)
            Column(Modifier.selectableGroup()) {
                SwatchRow("Dark", WidgetPalette.darkColors, selectedBg) { argb ->
                    if (style.backgroundArgb == argb) return@SwatchRow
                    app.widgetPrefs.setBackgroundColor(argb)
                    app.scope.launch { WidgetRefresh.refresh(app) }
                }
                Spacer(Modifier.height(10.dp))
                SwatchRow("Light", WidgetPalette.lightColors, selectedBg) { argb ->
                    if (style.backgroundArgb == argb) return@SwatchRow
                    app.widgetPrefs.setBackgroundColor(argb)
                    app.scope.launch { WidgetRefresh.refresh(app) }
                }
            }

            Text("Text color", Modifier.padding(top = 18.dp, bottom = 8.dp), style = GlossType.Label)
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextColorOption("Black", selected = selectedText == WidgetTextColor.BLACK) {
                    if (style.textColor == WidgetTextColor.BLACK) return@TextColorOption
                    app.widgetPrefs.setTextColor(WidgetTextColor.BLACK)
                    app.scope.launch { WidgetRefresh.refresh(app) }
                }
                TextColorOption("White", selected = selectedText == WidgetTextColor.WHITE) {
                    if (style.textColor == WidgetTextColor.WHITE) return@TextColorOption
                    app.widgetPrefs.setTextColor(WidgetTextColor.WHITE)
                    app.scope.launch { WidgetRefresh.refresh(app) }
                }
            }

            Spacer(Modifier.height(18.dp))
            OutlinedButton(
                onClick = {
                    if (picking) return@OutlinedButton
                    picking = true
                    uiScope.launch {
                        try {
                            val picked = app.scope.async { app.newWordOfTheDay() }.await()
                            status = if (picked != null) "Now showing: ${picked.term}" else "Add a word first to pick a daily word."
                        } finally {
                            picking = false
                        }
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp),
                enabled = !picking,
                shape = CircleShape,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Gloss.colors.ink),
                border = BorderStroke(1.5.dp, Gloss.colors.ink),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            ) {
                Text("New daily word", style = GlossType.Label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            status?.let {
                Text(
                    it,
                    Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = GlossType.Small,
                )
            }
        }
    }
}

@Composable
private fun SwatchRow(
    label: String,
    options: List<WidgetColorOption>,
    selectedArgb: Int,
    onSelect: (Int) -> Unit,
) {
    Text(label, Modifier.padding(bottom = 6.dp), style = GlossType.Small)
    Row(Modifier.fillMaxWidth()) {
        options.forEach { option ->
            ColorSwatch(option, selected = option.argb == selectedArgb, modifier = Modifier.weight(1f)) {
                onSelect(option.argb)
            }
        }
    }
}

@Composable
private fun ColorSwatch(
    option: WidgetColorOption,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .height(48.dp)
            .clip(CircleShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = option.name },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(38.dp)
                .then(if (selected) Modifier.border(2.dp, Gloss.colors.ink, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(option.argb))
                    .border(1.dp, Gloss.colors.ink.copy(alpha = 0.45f), CircleShape),
            )
        }
    }
}

@Composable
private fun TextColorOption(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .widthIn(min = 88.dp)
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(if (selected) Gloss.colors.ink else Gloss.colors.surface)
            .border(1.5.dp, Gloss.colors.ink, CircleShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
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

/** Asks the home screen to place the widget. Returns false when it cannot. */
private fun AppWidgetManager.requestPin(context: Context): Boolean =
    requestPinAppWidget(ComponentName(context, DailyWordWidgetReceiver::class.java), null, null)
