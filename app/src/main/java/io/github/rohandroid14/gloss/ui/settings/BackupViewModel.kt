package io.github.rohandroid14.gloss.ui.settings

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rohandroid14.gloss.GlossApp
import io.github.rohandroid14.gloss.data.backup.Backup
import io.github.rohandroid14.gloss.data.backup.BackupFile
import io.github.rohandroid14.gloss.data.backup.BackupProblem
import io.github.rohandroid14.gloss.data.backup.ImportSummary
import java.io.FileNotFoundException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface BackupState {
    data object Idle : BackupState
    data class Working(val text: String) : BackupState

    /** A checked file, waiting for the reader to confirm. */
    data class Ready(val file: BackupFile, val summary: ImportSummary) : BackupState
    data class Done(val text: String) : BackupState
    data class Failed(val text: String) : BackupState
}

/** [added] counts the words that are in the library now but were added after the last export. */
data class LastExport(val at: Long?, val added: Int, val total: Int)

class BackupViewModel(private val app: GlossApp) : ViewModel() {
    private val backup = Backup(app.database, app.words.now)
    private val prefs = app.getSharedPreferences("backup", Context.MODE_PRIVATE)
    private val exportedAt = MutableStateFlow(prefs.getLong(LAST, 0).takeIf { it > 0 })
    private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
    val state: StateFlow<BackupState> = _state.asStateFlow()

    /** Null while loading. */
    val lastExport: StateFlow<LastExport?> = combine(exportedAt, app.words.all) { at, words ->
        LastExport(at, words.count { at == null || it.addedAt > at }, words.size)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun export(target: Uri) = run("Exporting") {
        val time = app.words.now()
        var started = false
        val count = try {
            backup.export {
                (app.contentResolver.openOutputStream(target, "wt") ?: throw FileNotFoundException()).also { started = true }
            }
        } catch (e: Exception) {
            // An incomplete file must not be mistaken for a backup. Before writing starts, it may still be an older, good one.
            if (started) runCatching { DocumentsContract.deleteDocument(app.contentResolver, target) }
            if (e is CancellationException) throw e
            return@run BackupState.Failed("The file could not be saved. Choose another place and try again.")
        }
        prefs.edit { putLong(LAST, time) }
        exportedAt.value = time
        BackupState.Done("Exported ${count(count)}.")
    }

    fun open(source: Uri) = run("Checking the file") {
        val file = backup.read { app.contentResolver.openInputStream(source) ?: throw FileNotFoundException() }
        BackupState.Ready(file, backup.preview(file))
    }

    fun import() {
        val ready = _state.value as? BackupState.Ready ?: return
        run("Importing") { withContext(NonCancellable) { BackupState.Done(importedText(backup.import(ready.file))) } }
    }

    fun cancelImport() {
        if (_state.value is BackupState.Ready) _state.value = BackupState.Idle
    }

    private fun run(text: String, action: suspend () -> BackupState) {
        if (_state.value is BackupState.Working) return
        _state.value = BackupState.Working(text)
        viewModelScope.launch {
            _state.value = try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupProblem) {
                BackupState.Failed(e.message)
            } catch (_: Exception) {
                BackupState.Failed("The file could not be read. Try again, or choose another copy. Nothing was changed.")
            }
        }
    }

    private companion object {
        const val LAST = "lastExport"
    }
}

internal fun count(words: Int) = if (words == 1) "1 word" else "$words words"

internal fun previewText(summary: ImportSummary): String = when {
    summary.added + summary.alreadyHere == 0 -> "This backup is empty."
    summary.added + summary.updated == 0 -> "Everything in this backup is already here."
    else -> listOfNotNull(
        "${count(summary.added)} will be added.",
        alreadyHereText(summary, "will get missing notes or newer progress from the backup"),
    ).joinToString(" ")
}

internal fun importedText(summary: ImportSummary): String = listOfNotNull(
    "${count(summary.added)} added.",
    alreadyHereText(summary, "got missing notes or newer progress"),
).joinToString(" ")

private fun alreadyHereText(summary: ImportSummary, gained: String): String? = when {
    summary.alreadyHere == 0 -> null
    summary.updated == 0 -> "${summary.alreadyHere} already here, left as they are."
    else -> "${summary.alreadyHere} already here, ${summary.updated} of them $gained."
}
