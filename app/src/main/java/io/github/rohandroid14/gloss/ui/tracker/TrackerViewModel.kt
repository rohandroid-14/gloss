package io.github.rohandroid14.gloss.ui.tracker

import android.icu.util.Calendar
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rohandroid14.gloss.data.WordRepository
import io.github.rohandroid14.gloss.domain.Stats
import io.github.rohandroid14.gloss.domain.localDate
import io.github.rohandroid14.gloss.domain.stats
import java.time.DayOfWeek
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

class TrackerViewModel(words: WordRepository) : ViewModel() {
    /** Checked every half minute while the tracker is visible, so it follows midnight and a changed time zone. */
    private val today = flow {
        while (true) {
            val zone = ZoneId.systemDefault()
            emit(localDate(words.now(), zone) to zone)
            delay(30_000)
        }
    }.distinctUntilChanged()

    /** Null while loading. */
    val stats: StateFlow<Stats?> = combine(words.all, words.reviews, today) { all, reviews, (_, zone) ->
        stats(all, reviews, words.now(), zone, firstDayOfWeek())
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** ICU also respects a first day chosen in the phone's regional settings. */
private fun firstDayOfWeek(): DayOfWeek = when (Calendar.getInstance(Locale.getDefault()).firstDayOfWeek) {
    Calendar.SUNDAY -> DayOfWeek.SUNDAY
    Calendar.SATURDAY -> DayOfWeek.SATURDAY
    Calendar.FRIDAY -> DayOfWeek.FRIDAY
    else -> DayOfWeek.MONDAY
}
