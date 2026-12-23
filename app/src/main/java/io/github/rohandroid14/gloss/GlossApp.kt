package io.github.rohandroid14.gloss

import android.app.Application
import androidx.room.Room
import io.github.rohandroid14.gloss.data.WordRepository
import io.github.rohandroid14.gloss.data.db.GlossDatabase
import io.github.rohandroid14.gloss.data.dictionary.OfflineDictionary

class GlossApp : Application() {
    val dictionary by lazy { OfflineDictionary(this) }
    val words by lazy {
        val db = Room.databaseBuilder(this, GlossDatabase::class.java, "gloss.db").build()
        WordRepository(db.words())
    }
}
