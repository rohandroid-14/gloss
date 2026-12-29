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
    private val isContinuous: (T) -> Boolean = { false },
    private val onHeard: (T, List<String>) -> Unit,
) {
    /** [target] stays set after a failure, so the message appears beside the right field. */
    data class State<T>(val target: T? = null, val hearing: Hearing = Hearing.Off, val openSettings: Boolean = false)

    private val _state = MutableStateFlow(State<T>())
    val state: StateFlow<State<T>> = _state.asStateFlow()
    private var waiting: T? = null
    private var activeTarget: T? = null
    private var finishing = false
    private var heardAny = false
    private var idleRounds = 0
    private var session = 0

    fun listen(target: T) {
        activeTarget = target
        finishing = false
        heardAny = false
        idleRounds = 0
        startListening(target, silentRestart = false)
    }

    private fun startListening(target: T, silentRestart: Boolean) {
        val id = ++session
        if (silentRestart) _state.value = State(target, Hearing.Listening())
        input.listen(isSlow(target)) { hearing ->
            if (id != session || target != activeTarget) return@listen
            when (hearing) {
                is Hearing.Heard -> {
                    onHeard(target, hearing.alternatives)
                    if (id != session || target != activeTarget) return@listen
                    heardAny = true
                    idleRounds = 0
                    if (finishing || !isContinuous(target)) {
                        resetSession()
                        _state.value = State()
                    } else {
                        startListening(target, silentRestart = true)
                    }
                }
                is Hearing.Failed -> handleFailure(target, hearing)
                Hearing.Starting -> if (!silentRestart) _state.value = State(target, hearing)
                else -> _state.value = State(target, hearing)
            }
        }
    }

    private fun handleFailure(target: T, hearing: Hearing.Failed) {
        val quietProblem = hearing.problem == SpeechProblem.NO_SPEECH || hearing.problem == SpeechProblem.NO_MATCH
        when {
            finishing -> {
                val hadSpeech = heardAny
                resetSession()
                _state.value = if (hadSpeech || quietProblem) State() else State(target, hearing)
            }
            isContinuous(target) && quietProblem && idleRounds < MAX_IDLE_ROUNDS -> {
                idleRounds++
                startListening(target, silentRestart = true)
            }
            else -> {
                val finishQuietly = isContinuous(target) && heardAny && quietProblem
                resetSession()
                _state.value = if (finishQuietly) State() else State(target, hearing)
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

    fun finish() {
        if (activeTarget != null) finishing = true
        input.finish()
    }

    /** Stops listening and clears any message. */
    fun cancel() {
        resetSession()
        input.cancel()
        _state.value = State()
    }

    fun release() {
        resetSession()
        input.release()
    }

    private fun resetSession() {
        session++
        activeTarget = null
        finishing = false
        heardAny = false
        idleRounds = 0
    }

    companion object {
        const val MAX_IDLE_ROUNDS = 4
    }
}
