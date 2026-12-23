package io.github.rohandroid14.gloss.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rohandroid14.gloss.data.DeletedWord
import io.github.rohandroid14.gloss.data.WordRepository
import io.github.rohandroid14.gloss.ui.theme.Gloss
import io.github.rohandroid14.gloss.ui.theme.GlossType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Deletes words and keeps the last one for a moment, so it can be brought back from any screen. */
class DeletedWords(private val words: WordRepository, private val scope: CoroutineScope) {
    private val _last = MutableStateFlow<DeletedWord?>(null)
    val last: StateFlow<DeletedWord?> = _last.asStateFlow()

    fun delete(id: Long) {
        scope.launch { words.delete(id)?.let { _last.value = it } }
    }

    fun undo() {
        val deleted = _last.value ?: return
        _last.value = null
        scope.launch { words.restore(deleted) }
    }

    fun forget(deleted: DeletedWord) {
        _last.compareAndSet(deleted, null)
    }
}

/** "Deleted laconic. Undo", shown for a few seconds. */
@Composable
fun UndoDelete(trash: DeletedWords, modifier: Modifier = Modifier) {
    val deleted = trash.last.collectAsStateWithLifecycle().value ?: return
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(deleted) {
        // People who use a screen reader or switches get the longer time they set in Android.
        delay(accessibility?.calculateRecommendedTimeoutMillis(SHOWN_MILLIS, containsText = true, containsControls = true) ?: SHOWN_MILLIS)
        trash.forget(deleted)
    }
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 26.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Gloss.colors.ink)
            .heightIn(min = 56.dp)
            .padding(start = 20.dp, end = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Deleted ${deleted.word.term}", Modifier.weight(1f).padding(vertical = 8.dp), color = Gloss.colors.onInk)
        TextButton(trash::undo, Modifier.heightIn(min = 48.dp)) {
            Text("Undo", color = Gloss.colors.onInk, style = GlossType.Label.copy(fontSize = GlossType.Body.fontSize))
        }
    }
}

private const val SHOWN_MILLIS = 7_000L
