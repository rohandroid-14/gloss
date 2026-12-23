package io.github.rohandroid14.gloss.speech

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Answer to the microphone permission question. */
enum class MicAnswer { GRANTED, DENIED, DENIED_FOR_GOOD }

/** Shares one microphone between several fields and remembers which one ([T]) is being filled. */
class Dictation<T : Any>(
    private val input: SpeechInput,
    private val isSlow: (T) -> Boolean = { false },
    private val onHeard: (T, List<String>) -> Unit,
) {
    /** [target] stays set after a failure, so the message appears beside the right field. */
    data class State<T>(val target: T? = null, val hearing: Hearing = Hearing.Off, val openSettings: Boolean = false)

    private val _state = MutableStateFlow(State<T>())
    val state: StateFlow<State<T>> = _state.asStateFlow()
    private var waiting: T? = null

    fun listen(target: T) {
        input.listen(isSlow(target)) { hearing ->
            if (hearing is Hearing.Heard) {
                _state.value = State()
                onHeard(target, hearing.alternatives)
            } else {
                _state.value = State(target, hearing)
            }
        }
    }

    /** Remembers what to listen for while Android asks for the permission. */
    fun awaitPermission(target: T) {
        cancel()
        waiting = target
    }

    fun answer(answer: MicAnswer) {
        val target = waiting ?: return
        waiting = null
        if (answer == MicAnswer.GRANTED) listen(target)
        else _state.value =
            State(target, Hearing.Failed(SpeechProblem.NO_PERMISSION), openSettings = answer == MicAnswer.DENIED_FOR_GOOD)
    }

    fun finish() = input.finish()

    /** Stops listening and clears any message. */
    fun cancel() {
        input.cancel()
        _state.value = State()
    }

    fun release() = input.release()
}
