package io.github.rohandroid14.gloss.widget

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.MainActivity
import io.github.rohandroid14.gloss.R
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.domain.ipaToRespelling
import io.github.rohandroid14.gloss.ui.Routes
import io.github.rohandroid14.gloss.ui.theme.DarkPalette
import io.github.rohandroid14.gloss.ui.theme.LightPalette
import io.github.rohandroid14.gloss.ui.theme.Palette
import kotlin.math.roundToInt

/** Home-screen card with one word a day from the reader's library. */
class DailyWordWidget : GlanceAppWidget() {
    /** The word is drawn to fit, so the real size matters. */
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as GlossApp
        val first = app.wordOfTheDay()
        provideContent {
            val changes by WidgetRefresh.changes.collectAsState()
            val word by produceState(first, changes) { value = app.wordOfTheDay() }
            // Drawn again even when the word is the same, because the text size may have changed.
            key(changes) { DailyWordCard(word) }
        }
    }
}

class NextWordAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as GlossApp
        app.nextWidgetWord()
        WidgetRefresh.changed()
        DailyWordWidget().updateAll(context)
    }
}

class DailyWordWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = DailyWordWidget()

    /** Runs when a widget is added, after a restart and after an app update. */
    override fun onUpdate(context: Context, manager: android.appwidget.AppWidgetManager, ids: IntArray) {
        WidgetRefresh.schedule(context)
        WidgetRefresh.changed()
        super.onUpdate(context, manager, ids)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetRefresh.cancel(context)
    }
}

/** What fits in a widget of a given size. */
internal data class CardLayout(
    val padding: Int,
    val compact: Boolean,
    val header: Boolean,
    val label: Boolean,
    val addButton: Boolean,
    val inlineNextButton: Boolean,
    val wordSp: Float,
    val titleSp: Float,
) {
    companion object {
        fun of(size: DpSize, fontScale: Float): CardLayout {
            val width = size.width.value
            val height = size.height.value
            val compact = width < 200 || height < 150
            val padding = when {
                width < 140 || height < 120 -> 12
                width < 260 || height < 180 -> 16
                else -> 22
            }
            val header = height >= 140 * fontScale
            val addButton = width >= 240 && height >= 170
            val left = height - 2 * padding - if (header) MARK_HEIGHT + HEADER_GAP else 0
            // The word gets at most about half of the room, the rest is for its meaning.
            val wordSp = (left * 0.42f / fontScale).coerceIn(14f, 58f)
            val titleSp = (wordSp * 0.50f).coerceIn(13f, 22f).coerceAtMost(wordSp - 1.5f)
            return CardLayout(
                padding = padding,
                compact = compact,
                header = header,
                label = header && width >= 150,
                addButton = addButton,
                inlineNextButton = !header && !addButton && width >= 180,
                wordSp = wordSp,
                titleSp = titleSp,
            )
        }
    }
}

@Composable
internal fun DailyWordCard(word: Word?) {
    val context = LocalContext.current
    val size = LocalSize.current
    val resources = context.resources
    val scale = resources.configuration.fontScale
    val density = resources.displayMetrics.density
    val layout = remember(size, scale) { CardLayout.of(size, scale) }
    val inner = size.width.value - 2 * layout.padding
    val route = if (word == null) Routes.ADD else Routes.word(word.id)
    val openWord = actionStartActivity(MainActivity.intent(context, route))
    val heading = word?.term ?: "Met a new word?"
    val text = if (word == null) "Tap to add it. A word from your library appears here every day." else word.meaning
    val ipa = remember(word) { word?.entry?.ipa?.firstOrNull() ?: word?.entries?.firstNotNullOfOrNull { it.ipa.firstOrNull() } }
    val respelling = remember(ipa) { ipa?.let(::ipaToRespelling) }
    val scrollRespelling = size.height.value < 140 * scale
    val respellingSp = if (layout.compact) 12.sp else 13.sp
    val meaningSp = if (layout.compact) 14.sp else 16.sp

    val room = size.height.value - 2 * layout.padding - if (layout.header) MARK_HEIGHT + HEADER_GAP else 0
    val reservedBottom = (if (layout.addButton) 48f else 0f) + (if (respelling != null && !scrollRespelling) 18f * scale else 0f)
    val wordMaxHeight = (room * 0.46f).coerceAtMost((room - reservedBottom).coerceAtLeast(room * 0.30f))
    // Keep RemoteViews bitmap IPC payload lean on high-DPI and tablet screens while preserving dp sizing.
    val bitmapDensity = minOf(
        density,
        MAX_BITMAP_DENSITY,
        MAX_BITMAP_WIDTH / inner.coerceAtLeast(1f),
        MAX_BITMAP_HEIGHT / wordMaxHeight.coerceAtLeast(1f),
    ).coerceAtLeast(0.5f)
    val image = remember(heading, size, scale, bitmapDensity, respelling != null) {
        wordImage(
            context,
            heading,
            (inner * bitmapDensity).roundToInt(),
            (wordMaxHeight * bitmapDensity).roundToInt(),
            layout.wordSp,
            renderDensity = bitmapDensity,
        )
    }

    val headerNextButton = layout.header && !layout.addButton && word != null
    val title = context.getString(R.string.widget_name)
    val titleImage = if (layout.label) {
        val rightSlot = if (headerNextButton) COMPACT_BUTTON else MARK_WIDTH
        val titleMaxWidth = ((inner - MARK_WIDTH - rightSlot - 8) * bitmapDensity).roundToInt()
        val titleMaxHeight = minOf((MARK_HEIGHT * bitmapDensity).roundToInt(), (image.height * 0.85f).roundToInt().coerceAtLeast(1))
        remember(title, size, scale, bitmapDensity, headerNextButton, image.height) {
            wordImage(
                context,
                title,
                titleMaxWidth,
                titleMaxHeight,
                layout.titleSp,
                singleLineOnly = true,
                renderDensity = bitmapDensity,
            )
        }
    } else {
        null
    }

    Column(
        GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(themed { lilac })
            .cornerRadius(android.R.dimen.system_app_widget_background_radius)
            .clickable(openWord)
            .padding(layout.padding.dp),
    ) {
        if (layout.header) {
            Row(GlanceModifier.fillMaxWidth().height(MARK_HEIGHT.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(ImageProvider(R.drawable.widget_mark), null, GlanceModifier.size(MARK_WIDTH.dp, MARK_HEIGHT.dp))
                if (titleImage != null) {
                    Box(
                        GlanceModifier.defaultWeight().padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            ImageProvider(titleImage),
                            title,
                            GlanceModifier.size((titleImage.width / bitmapDensity).dp, (titleImage.height / bitmapDensity).dp),
                            colorFilter = ColorFilter.tint(themed { ink }),
                        )
                    }
                } else if (headerNextButton) {
                    Spacer(GlanceModifier.defaultWeight())
                }
                if (headerNextButton) {
                    ActionCircle(
                        icon = R.drawable.ic_next,
                        description = "Next word",
                        size = COMPACT_BUTTON.dp,
                        iconSize = 16.dp,
                        action = actionRunCallback<NextWordAction>(),
                    )
                } else if (titleImage != null) {
                    Spacer(GlanceModifier.size(MARK_WIDTH.dp))
                }
            }
            Spacer(GlanceModifier.height(HEADER_GAP.dp))
        }

        Image(
            ImageProvider(image),
            heading,
            GlanceModifier.size((image.width / bitmapDensity).dp, (image.height / bitmapDensity).dp),
            colorFilter = ColorFilter.tint(themed { ink }),
        )

        if (respelling != null && !scrollRespelling) {
            Text(
                respelling,
                GlanceModifier.fillMaxWidth().padding(top = 2.dp),
                TextStyle(themed { ink }, respellingSp, FontWeight.Medium),
            )
        }

        val showBottomButtons = layout.addButton || (layout.inlineNextButton && word != null)
        if (showBottomButtons) {
            val buttonSize = if (size.width.value >= 300 && size.height.value >= 220) 44.dp else 40.dp
            val buttonIconSize = if (size.width.value >= 300 && size.height.value >= 220) 20.dp else 18.dp
            Row(
                GlanceModifier.fillMaxWidth().defaultWeight().padding(top = 4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                ScrollableMeaning(
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                    respelling = if (scrollRespelling) respelling else null,
                    respellingSp = respellingSp,
                    meaning = text,
                    meaningSp = meaningSp,
                    onClick = openWord,
                )
                Spacer(GlanceModifier.width(if (layout.addButton) 10.dp else 8.dp))
                if (layout.addButton) {
                    if (word != null) {
                        ActionCircle(
                            icon = R.drawable.ic_next,
                            description = "Next word",
                            size = buttonSize,
                            iconSize = buttonIconSize,
                            action = actionRunCallback<NextWordAction>(),
                        )
                        Spacer(GlanceModifier.width(8.dp))
                    }
                    ActionCircle(
                        icon = R.drawable.ic_mic,
                        description = "Add a word",
                        size = buttonSize,
                        iconSize = buttonIconSize,
                        action = actionStartActivity(MainActivity.intent(context, Routes.ADD)),
                    )
                } else {
                    ActionCircle(
                        icon = R.drawable.ic_next,
                        description = "Next word",
                        size = COMPACT_BUTTON.dp,
                        iconSize = 16.dp,
                        action = actionRunCallback<NextWordAction>(),
                    )
                }
            }
        } else {
            ScrollableMeaning(
                modifier = GlanceModifier.fillMaxWidth().defaultWeight().padding(top = 4.dp),
                respelling = if (scrollRespelling) respelling else null,
                respellingSp = respellingSp,
                meaning = text,
                meaningSp = meaningSp,
                onClick = openWord,
            )
        }
    }
}

@Composable
private fun ScrollableMeaning(
    modifier: GlanceModifier,
    respelling: String?,
    respellingSp: TextUnit,
    meaning: String,
    meaningSp: TextUnit,
    onClick: Action,
) {
    LazyColumn(modifier) {
        item {
            Column(GlanceModifier.fillMaxWidth().clickable(onClick)) {
                if (respelling != null) {
                    Text(
                        respelling,
                        GlanceModifier.fillMaxWidth().padding(bottom = 2.dp),
                        TextStyle(themed { ink }, respellingSp, FontWeight.Medium),
                    )
                }
                Text(
                    meaning,
                    GlanceModifier.fillMaxWidth(),
                    TextStyle(themed { ink }, meaningSp),
                )
            }
        }
    }
}

@Composable
private fun ActionCircle(
    icon: Int,
    description: String,
    size: Dp,
    iconSize: Dp,
    action: Action,
) {
    Box(
        GlanceModifier
            .size(size)
            .cornerRadius(size / 2)
            .background(themed { ink })
            .clickable(action),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            ImageProvider(icon),
            description,
            GlanceModifier.size(iconSize),
            colorFilter = ColorFilter.tint(themed { onInk }),
        )
    }
}

private const val MARK_WIDTH = 28
private const val MARK_HEIGHT = 34
private const val HEADER_GAP = 6
private const val COMPACT_BUTTON = 32
private const val MAX_BITMAP_DENSITY = 2.5f

@SuppressLint("RestrictedApi")
private fun themed(color: Palette.() -> Color) = ColorProvider(day = LightPalette.color(), night = DarkPalette.color())
