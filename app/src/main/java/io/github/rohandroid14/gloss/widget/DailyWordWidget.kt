package io.github.rohandroid14.gloss.widget

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.MainActivity
import io.github.rohandroid14.gloss.R
import io.github.rohandroid14.gloss.data.db.Word
import io.github.rohandroid14.gloss.domain.ipaToRespelling
import io.github.rohandroid14.gloss.ui.Routes
import io.github.rohandroid14.gloss.ui.theme.DarkPalette
import io.github.rohandroid14.gloss.ui.theme.LightPalette
import io.github.rohandroid14.gloss.ui.theme.Palette
import kotlin.math.ceil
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
    val markWidth: Int,
    val markHeight: Int,
    val micSize: Int,
    val micIconSize: Int,
    val headerHeight: Int,
    val headerGap: Int,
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
            val markWidth: Int
            val markHeight: Int
            val micSize: Int
            val micIconSize: Int
            when {
                width >= 260 && height >= 180 -> {
                    markWidth = 28; markHeight = 34; micSize = 40; micIconSize = 19
                }
                width >= 190 && height >= 140 -> {
                    markWidth = 24; markHeight = 30; micSize = 34; micIconSize = 16
                }
                else -> {
                    markWidth = 20; markHeight = 25; micSize = 28; micIconSize = 14
                }
            }
            val header = true
            val headerHeight = maxOf(if (compact) 32 else 42, micSize)
            val headerGap = if (compact) 4 else HEADER_GAP
            val left = (height - 2 * padding - headerHeight - headerGap).coerceAtLeast(24f)
            // The word gets at most about half of the room, the rest is for its meaning.
            val wordSp = (left * 0.42f / fontScale).coerceIn(14f, 58f)
            val titleSp = (wordSp * 0.72f)
                .coerceIn(18f, 33f)
                .coerceAtMost(maxOf(10f, wordSp - 2f))
                .coerceAtLeast(10f)
            return CardLayout(
                padding = padding,
                compact = compact,
                header = header,
                label = header && width >= 150,
                markWidth = markWidth,
                markHeight = markHeight,
                micSize = micSize,
                micIconSize = micIconSize,
                headerHeight = headerHeight,
                headerGap = headerGap,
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
    val inner = (size.width.value - 2 * layout.padding).coerceAtLeast(1f)
    val route = if (word == null) Routes.ADD else Routes.word(word.id)
    val openWord = actionStartActivity(MainActivity.intent(context, route))
    val heading = word?.term ?: "Met a new word?"
    val text = if (word == null) "Tap to add it. A word from your library appears here every day." else word.meaning
    val ipa = remember(word) { word?.entry?.ipa?.firstOrNull() ?: word?.entries?.firstNotNullOfOrNull { it.ipa.firstOrNull() } }
    val respelling = remember(ipa) { ipa?.let(::ipaToRespelling) }
    val scrollRespelling = size.height.value < 140 * scale
    val respellingSp = if (layout.compact) 12f else 13f
    val meaningSp = if (layout.compact) 14f else 16f

    val room = (size.height.value - 2 * layout.padding - if (layout.header) layout.headerHeight + layout.headerGap else 0)
        .coerceAtLeast(24f)
    val reservedBottom = if (respelling != null && !scrollRespelling) 18f * scale else 0f
    val wordMaxHeight = (room * 0.46f).coerceAtMost((room - reservedBottom).coerceAtLeast(room * 0.30f))
    // Keep RemoteViews bitmap IPC payload lean on high-DPI and tablet screens while preserving dp sizing.
    val bitmapDensity = minOf(
        density,
        MAX_BITMAP_DENSITY,
        MAX_BITMAP_WIDTH / inner,
        MAX_BITMAP_HEIGHT / wordMaxHeight.coerceAtLeast(1f),
    ).coerceAtLeast(0.5f)
    val image = remember(heading, size, scale, bitmapDensity, respelling != null) {
        wordImage(
            context,
            heading,
            (inner * bitmapDensity).toInt().coerceAtLeast(1),
            (wordMaxHeight * bitmapDensity).toInt().coerceAtLeast(1),
            layout.wordSp,
            renderDensity = bitmapDensity,
        )
    }

    val title = context.getString(R.string.widget_name)
    val titleImage = if (layout.label) {
        val titleAvailWidth = (inner - layout.markWidth - layout.micSize - 12).coerceAtLeast(1f)
        val titleMaxWidth = (titleAvailWidth * bitmapDensity).toInt().coerceAtLeast(1)
        val titleMaxHeight = minOf(
            (layout.headerHeight * bitmapDensity).toInt().coerceAtLeast(1),
            (image.height * 0.85f).roundToInt().coerceAtLeast(1),
        )
        remember(title, size, scale, bitmapDensity, image.height) {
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

    val respellingDensity = respelling?.let {
        bodyDensityFor(it, inner, respellingSp, scale, bitmapDensity)
    } ?: bitmapDensity
    val respellingImage = remember(respelling, size, scale, respellingDensity) {
        respelling?.let {
            figtreeTextImage(
                context,
                it,
                (inner * respellingDensity).toInt().coerceAtLeast(1),
                sp = respellingSp,
                italic = true,
                renderDensity = respellingDensity,
            )
        }
    }

    val meaningDensity = bodyDensityFor(text, inner, meaningSp, scale, minOf(bitmapDensity, MAX_BODY_DENSITY))
    val meaningImage = remember(text, size, scale, meaningDensity) {
        figtreeTextImage(
            context,
            text,
            (inner * meaningDensity).toInt().coerceAtLeast(1),
            sp = meaningSp,
            italic = false,
            renderDensity = meaningDensity,
        )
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
            Row(
                GlanceModifier.fillMaxWidth().height(layout.headerHeight.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    ImageProvider(R.drawable.widget_mark),
                    null,
                    GlanceModifier.size(layout.markWidth.dp, layout.markHeight.dp),
                )
                if (titleImage != null) {
                    Box(
                        GlanceModifier.defaultWeight().padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            ImageProvider(titleImage),
                            title,
                            GlanceModifier.size((titleImage.width / bitmapDensity).dp, (titleImage.height / bitmapDensity).dp),
                            colorFilter = ColorFilter.tint(themed { ink }),
                        )
                    }
                } else {
                    Spacer(GlanceModifier.defaultWeight())
                }
                ActionCircle(
                    icon = R.drawable.ic_mic,
                    description = "Add a word",
                    size = layout.micSize.dp,
                    iconSize = layout.micIconSize.dp,
                    action = actionStartActivity(MainActivity.intent(context, Routes.ADD)),
                )
            }
            Spacer(GlanceModifier.height(layout.headerGap.dp))
        }

        Image(
            ImageProvider(image),
            heading,
            GlanceModifier.size((image.width / bitmapDensity).dp, (image.height / bitmapDensity).dp),
            colorFilter = ColorFilter.tint(themed { ink }),
        )

        if (respellingImage != null && respelling != null && !scrollRespelling) {
            Spacer(GlanceModifier.height(2.dp))
            Image(
                ImageProvider(respellingImage),
                respelling,
                GlanceModifier.size(
                    (respellingImage.width / respellingDensity).dp,
                    (respellingImage.height / respellingDensity).dp,
                ),
                colorFilter = ColorFilter.tint(themed { ink }),
            )
        }

        ScrollableMeaning(
            modifier = GlanceModifier.fillMaxWidth().defaultWeight().padding(top = 4.dp),
            respelling = if (scrollRespelling) respelling else null,
            respellingImage = if (scrollRespelling) respellingImage else null,
            respellingDensity = respellingDensity,
            meaning = text,
            meaningImage = meaningImage,
            meaningDensity = meaningDensity,
            onClick = openWord,
        )
    }
}

@Composable
private fun ScrollableMeaning(
    modifier: GlanceModifier,
    respelling: String?,
    respellingImage: Bitmap?,
    respellingDensity: Float,
    meaning: String,
    meaningImage: Bitmap,
    meaningDensity: Float,
    onClick: Action,
) {
    LazyColumn(modifier) {
        item {
            Column(GlanceModifier.fillMaxWidth().clickable(onClick)) {
                if (respellingImage != null && respelling != null) {
                    Image(
                        ImageProvider(respellingImage),
                        respelling,
                        GlanceModifier.size(
                            (respellingImage.width / respellingDensity).dp,
                            (respellingImage.height / respellingDensity).dp,
                        ),
                        colorFilter = ColorFilter.tint(themed { ink }),
                    )
                    Spacer(GlanceModifier.height(2.dp))
                }
                Image(
                    ImageProvider(meaningImage),
                    meaning,
                    GlanceModifier.size(
                        (meaningImage.width / meaningDensity).dp,
                        (meaningImage.height / meaningDensity).dp,
                    ),
                    colorFilter = ColorFilter.tint(themed { ink }),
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

private fun bodyDensityFor(
    text: String,
    innerWidthDp: Float,
    sp: Float,
    fontScale: Float,
    maxDensity: Float,
): Float {
    val effectiveSp = (sp * fontScale).coerceAtLeast(1f)
    val charsPerLine = (innerWidthDp / (effectiveSp * 0.50f)).coerceAtLeast(1f)
    val estimatedLines = ceil(text.length / charsPerLine) + text.count { it == '\n' } + 2f
    val estimatedHeightDp = estimatedLines * (effectiveSp * 1.35f + 2f)
    return minOf(
        maxDensity,
        MAX_BITMAP_WIDTH / innerWidthDp.coerceAtLeast(1f),
        MAX_BODY_BITMAP_HEIGHT / estimatedHeightDp.coerceAtLeast(1f),
    ).coerceAtLeast(0.5f)
}

private const val HEADER_GAP = 6
private const val MAX_BITMAP_DENSITY = 2.5f
private const val MAX_BODY_DENSITY = 2.0f

@SuppressLint("RestrictedApi")
private fun themed(color: Palette.() -> Color) = ColorProvider(day = LightPalette.color(), night = DarkPalette.color())
