package io.github.rohandroid14.gloss

import android.app.Application
import androidx.room.Room
import io.github.rohandroid14.gloss.data.WordRepository
import io.github.rohandroid14.gloss.data.db.GlossDatabase
import io.github.rohandroid14.gloss.data.dictionary.Dictionary
import io.github.rohandroid14.gloss.data.dictionary.FallbackOnlineDictionary
import io.github.rohandroid14.gloss.data.dictionary.OfflineDictionary
import io.github.rohandroid14.gloss.data.dictionary.OnlineDictionary
import io.github.rohandroid14.gloss.data.dictionary.PendingDefinitions
import io.github.rohandroid14.gloss.data.dictionary.WikipediaApi
import io.github.rohandroid14.gloss.data.dictionary.WiktionaryApi
import io.github.rohandroid14.gloss.speech.Speaker
import io.github.rohandroid14.gloss.ui.library.DeletedWords
import io.github.rohandroid14.gloss.ui.theme.ThemePreference
import io.github.rohandroid14.gloss.widget.WidgetPreferences
import io.github.rohandroid14.gloss.widget.WidgetRefresh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Holds the objects shared by the whole app. */
class GlossApp : Application() {
    /** For work that must finish even if the screen that started it closes. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val database by lazy { Room.databaseBuilder(this, GlossDatabase::class.java, "gloss.db").build() }
    val words by lazy { WordRepository(database.words()) }
    val dictionary: Dictionary by lazy { OfflineDictionary(this) }
    val online: OnlineDictionary by lazy { FallbackOnlineDictionary(WiktionaryApi(), WikipediaApi()) }
    val speaker by lazy { Speaker(this) }
    val trash by lazy { DeletedWords(words, scope) }
    val theme by lazy { ThemePreference(this) }
    val widgetPrefs by lazy { WidgetPreferences(this) }

    override fun onCreate() {
        super.onCreate()
        PendingDefinitions.start(this)
        WidgetRefresh.start(this)
    }
}
