package io.github.rohandroid14.gloss.capture

import io.github.rohandroid14.gloss.ui.edit.TypedText
import org.junit.Assert.assertEquals
import org.junit.Test

class TypedTextTest {
    @Test
    fun textThatComesBackLateLosesNoLetters() {
        val field = TypedText("")
        field.type("c")
        field.type("co")
        field.receive("c")
        field.type("cou")
        assertEquals("cou", field.shown)
        field.receive("cou")
        assertEquals("cou", field.shown)
        field.type("co")
        field.receive("co")
        assertEquals("co", field.shown)
    }

    @Test
    fun textFromElsewhereReplacesWhatWasTyped() {
        val field = TypedText("co")
        field.type("cou")
        field.receive("Emma") // a suggestion or dictation
        assertEquals("Emma", field.shown)
        field.type("Emma ")
        field.receive("Emma ")
        field.receive("")
        assertEquals("", field.shown)
    }

    @Test
    fun aRefusedChangeDoesNotBlockLaterText() {
        val field = TypedText("a")
        field.type("ab") // the screen keeps "a", so nothing comes back
        field.receive("a")
        field.receive("spoken")
        assertEquals("spoken", field.shown)
    }
}
