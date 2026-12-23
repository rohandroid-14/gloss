package io.github.rohandroid14.gloss.widget

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.domain.LearningState
import io.github.rohandroid14.gloss.domain.nextMidnight
import java.time.Duration
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Keeps the home-screen widget in step with the library and the date.
 *
 * An alarm just after midnight changes the word. It does not wake a sleeping phone, but arrives as
 * soon as the phone wakes up. A check twice a day repairs the alarm in case it was lost.
 */
object WidgetRefresh {
    private const val CHECK = "widget-check"
    private val _changes = MutableStateFlow(0)

    /** Goes up when a widget that is already being drawn has to read its word again. */
    val changes: StateFlow<Int> = _changes.asStateFlow()

    /** Called once when the app process starts. */
    fun start(app: GlossApp) {
        followTextSize(app)
        app.scope.launch {
            app.words.all
                .map { words ->
                    words.map { listOf(it.id, it.term, it.meaning, it.definitionPending, it.state == LearningState.MEMORIZED) }
                }
                .distinctUntilChanged()
                .collectLatest {
                    delay(300) // Several quick changes need only one update.
                    refresh(app)
                }
        }
    }

    /** The home screen enlarges the text by itself, but only the app can make the rest fit again. */
    private fun followTextSize(app: GlossApp) = app.registerComponentCallbacks(object : ComponentCallbacks {
        private var last = app.resources.configuration.run { fontScale to densityDpi }

        override fun onConfigurationChanged(configuration: Configuration) {
            val current = configuration.fontScale to configuration.densityDpi
            if (current != last) app.scope.launch { refresh(app) }
            last = current
        }

        @Deprecated("Never called by current Android versions")
        override fun onLowMemory() = Unit
    })

    fun changed() = _changes.update { it + 1 }

    suspend fun refresh(context: Context) {
        if (!hasWidgets(context)) return
        schedule(context)
        changed()
        DailyWordWidget().updateAll(context)
    }

    fun schedule(context: Context) {
        context.getSystemService(AlarmManager::class.java).setWindow(
            AlarmManager.RTC,
            nextMidnight(System.currentTimeMillis(), ZoneId.systemDefault()),
            Duration.ofMinutes(10).toMillis(),
            midnightAlarm(context),
        )
        // Pending work also keeps WorkManager's restart receiver switched on. Glance draws with WorkManager, and
        // each time that receiver is switched on or off, Android updates the widgets again, in an endless loop.
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            CHECK,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WidgetCheck>(Duration.ofHours(12)).setInitialDelay(Duration.ofHours(12)).build(),
        )
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(midnightAlarm(context))
        WorkManager.getInstance(context).cancelUniqueWork(CHECK)
    }

    private fun hasWidgets(context: Context) = AppWidgetManager.getInstance(context)
        .getAppWidgetIds(ComponentName(context, DailyWordWidgetReceiver::class.java)).isNotEmpty()

    private fun midnightAlarm(context: Context) = PendingIntent.getBroadcast(
        context, 0, Intent(context, DateChangeReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** Runs at midnight, and when the clock or the time zone is changed. */
@SuppressLint("UnsafeProtectedBroadcastReceiver") // Not exported, and an extra run does no harm.
class DateChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? GlossApp ?: return
        val pending = goAsync()
        app.scope.launch {
            try {
                WidgetRefresh.refresh(app)
            } finally {
                pending.finish()
            }
        }
    }
}

class WidgetCheck(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        WidgetRefresh.refresh(applicationContext)
        return Result.success()
    }
}
