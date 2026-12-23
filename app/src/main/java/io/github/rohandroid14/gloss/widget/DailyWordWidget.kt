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
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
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
import androidx.glance.layout.width
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.MainActivity
import io.github.rohandroid14.gloss.R
import io.github.rohandroid14.gloss.data.db.Word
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
internal data class CardLayout(val padding: Int, val header: Boolean, val label: Boolean, val addButton: Boolean, val wordSp: Float) {
    companion object {
        fun of(size: DpSize, fontScale: Float): CardLayout {
            val width = size.width.value
            val height = size.height.value
            val padding = if (width < 200 || height < 150) 16 else 22
            val header = height >= 140 * fontScale
            val left = height - 2 * padding - if (header) MARK_HEIGHT else 0
            return CardLayout(
                padding = padding,
                header = header,
                label = header && width >= 120 + 100 * fontScale,
                addButton = width >= 240 && height >= 170,
                // The word gets at most about half of the room, the rest is for its meaning.
                wordSp = (left * 0.42f / fontScale).coerceIn(14f, 58f),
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
    val layout = CardLayout.of(size, scale)
    val inner = size.width.value - 2 * layout.padding
    val route = if (word == null) Routes.ADD else Routes.word(word.id)
    val heading = word?.term ?: "Met a new word?"
    val text = if (word == null) "Tap to add it. A word from your library appears here every day." else word.meaning

    val room = size.height.value - 2 * layout.padding - if (layout.header) MARK_HEIGHT else 0
    val image = remember(heading, size, scale, density) {
        wordImage(context, heading, (inner * density).roundToInt(), (room * 0.62f * density).roundToInt(), layout.wordSp)
    }
    val lines = ((room - image.height / density - 4) / (LINE_SP * scale)).toInt().coerceIn(0, 4)

    Column(
        GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(themed { lilac })
            .cornerRadius(android.R.dimen.system_app_widget_background_radius)
            .clickable(actionStartActivity(MainActivity.intent(context, route)))
            .padding(layout.padding.dp),
    ) {
        if (layout.header) {
            Row(GlanceModifier.fillMaxWidth().height(MARK_HEIGHT.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(ImageProvider(R.drawable.widget_mark), null, GlanceModifier.size(35.dp, MARK_HEIGHT.dp))
                if (layout.label) {
                    Text(
                        context.getString(R.string.widget_name),
                        GlanceModifier.defaultWeight(),
                        TextStyle(themed { ink }, 14.sp, textAlign = TextAlign.End),
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        Image(
            ImageProvider(image),
            heading,
            GlanceModifier.size((image.width / density).dp, (image.height / density).dp),
            colorFilter = ColorFilter.tint(themed { ink }),
        )
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            if (lines > 0) {
                Text(
                    text,
                    GlanceModifier.defaultWeight().padding(top = 4.dp),
                    TextStyle(themed { ink }, 16.sp),
                    maxLines = lines,
                )
            } else {
                Spacer(GlanceModifier.defaultWeight())
            }
            if (layout.addButton) {
                Spacer(GlanceModifier.width(12.dp))
                Box(
                    GlanceModifier
                        .size(48.dp)
                        .cornerRadius(24.dp)
                        .background(themed { ink })
                        .clickable(actionStartActivity(MainActivity.intent(context, Routes.ADD))),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(ImageProvider(R.drawable.ic_mic), "Add a word", GlanceModifier.size(22.dp))
                }
            }
        }
    }
}

private const val MARK_HEIGHT = 42
private const val LINE_SP = 22f

@SuppressLint("RestrictedApi")
private fun themed(color: Palette.() -> Color) = ColorProvider(day = LightPalette.color(), night = DarkPalette.color())
