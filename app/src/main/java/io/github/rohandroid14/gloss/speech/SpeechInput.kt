package io.github.rohandroid14.gloss.speech

enum class SpeechProblem {
    NO_SPEECH, NO_MATCH, NO_PERMISSION, NO_RECOGNIZER,

    /** The phone has a recognizer but no English for it. */
    NO_ENGLISH,
    NETWORK, BUSY, OTHER,
}

sealed interface Hearing {
    data object Off : Hearing

    /** Not listening yet; anything said now would be missed. */
    data object Starting : Hearing

    /** [level] is the loudness, from 0 to 1. */
    data class Listening(val partial: String = "", val level: Float = 0f) : Hearing

    /** What was said, the likeliest first; never empty. */
    data class Heard(val alternatives: List<String>) : Hearing
    data class Failed(val problem: SpeechProblem) : Hearing

    val active: Boolean get() = this is Starting || this is Listening
}

/** Listens to one word or sentence at a time. Main thread only. */
interface SpeechInput {
    /** Starts over if it is already listening. [slowly] waits through pauses, for spelling. */
    fun listen(slowly: Boolean = false, onChange: (Hearing) -> Unit)

    /** Ends listening and reports what was said so far. */
    fun finish()

    /** Ends listening without a result. */
    fun cancel()

    /** Must be called when the owner goes away. */
    fun release()
}
