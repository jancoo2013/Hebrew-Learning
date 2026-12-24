package com.jancoo.hebrewlearning

import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.jancoo.hebrewlearning.data.VocabularyEntry
import java.util.Locale

/** Do not request a network voice, a missing voice download, or another language. */
internal fun isInstalledOfflineHebrewVoice(voice: Voice): Boolean =
    voice.locale.language.lowercase(Locale.ROOT) in setOf("he", "iw") &&
        !voice.isNetworkConnectionRequired &&
        TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in voice.features.orEmpty()

internal fun orderedOfflineHebrewVoices(voices: Set<Voice>): List<Voice> =
    voices.filter(::isInstalledOfflineHebrewVoice)
        .sortedWith(compareByDescending<Voice> { it.locale.country == "IL" }
            .thenByDescending { it.quality }.thenBy { it.latency }.thenBy { it.name })

/** TTS is initialized on the first explicit tap, not on every card or app startup.
 * Only installed on-device Hebrew voices are accepted. No network/download fallback.
 * The engine belongs to the study screen and is stopped when a word or screen changes. */
internal class OfflineHebrewSpeaker(context: Context) {
    enum class State { IDLE, PREPARING, READY, SPEAKING, UNAVAILABLE, FAILED }
    var state by mutableStateOf(State.IDLE)
        private set
    private val context = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var pending: String? = null
    private var epoch = 0
    private var serial = 0
    private var active: String? = null
    private var closed = false
    private var alternatives = ArrayDeque<String>()

    fun speak(text: String) {
        if (closed || text.isBlank()) return
        pending = text
        if (state == State.PREPARING) return
        if (state == State.UNAVAILABLE || engine == null ||
            !runCatching { engine?.voice?.let(::isInstalledOfflineHebrewVoice) == true }.getOrDefault(false)) {
            releaseEngine()
            alternatives.clear()
            state = State.PREPARING
            connect(null)
        } else {
            playPending()
        }
    }

    private fun connect(name: String?) {
        val token = ++epoch
        val listener = TextToSpeech.OnInitListener { status ->
            // Post even if an engine initializes synchronously: the constructor must have returned.
            handler.post { if (!closed && token == epoch) initialized(status, name) }
        }
        engine = runCatching {
            if (name == null) TextToSpeech(context, listener) else TextToSpeech(context, listener, name)
        }.getOrNull()
        if (engine == null) tryAlternative()
        else handler.postDelayed({
            if (!closed && token == epoch && state == State.PREPARING) tryAlternative()
        }, 8000L)
    }

    private fun initialized(status: Int, requestedName: String?) {
        val tts = engine ?: return
        if (requestedName == null) {
            val default = runCatching { tts.defaultEngine }.getOrNull()
            alternatives = ArrayDeque(runCatching { tts.engines.map { it.name }.distinct().filter { it != default } }
                .getOrDefault(emptyList()))
        }
        if (status != TextToSpeech.SUCCESS) { tryAlternative(); return }
        val candidates = runCatching { orderedOfflineHebrewVoices(tts.voices.orEmpty()) }.getOrDefault(emptyList())
        val selected = candidates.any { voice ->
            runCatching { tts.setVoice(voice) == TextToSpeech.SUCCESS &&
                tts.voice?.let(::isInstalledOfflineHebrewVoice) == true }.getOrDefault(false)
        }
        if (!selected) { tryAlternative(); return }
        tts.setSpeechRate(.85f)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) = finish(utteranceId, false)
            @Deprecated("Platform callback")
            override fun onError(utteranceId: String?) = finish(utteranceId, true)
            override fun onError(utteranceId: String?, errorCode: Int) = finish(utteranceId, true,
                errorCode == TextToSpeech.ERROR_NOT_INSTALLED_YET)
        })
        state = State.READY
        playPending()
    }

    private fun tryAlternative() {
        releaseEngine()
        val next = alternatives.removeFirstOrNull()
        if (next == null) {
            pending = null
            state = State.UNAVAILABLE
        } else {
            state = State.PREPARING
            connect(next)
        }
    }

    private fun playPending() {
        val text = pending ?: return
        pending = null
        val tts = engine ?: return
        // Re-check after initialization and on each utterance. Never call speak on the default voice.
        if (!runCatching { tts.voice?.let(::isInstalledOfflineHebrewVoice) == true }.getOrDefault(false)) {
            state = State.UNAVAILABLE
            return
        }
        val id = "heb-local-" + (++serial)
        active = id
        state = State.SPEAKING
        val result = runCatching { tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) }
            .getOrDefault(TextToSpeech.ERROR)
        if (result != TextToSpeech.SUCCESS) {
            active = null
            state = State.FAILED
        }
    }

    private fun finish(id: String?, failed: Boolean, notInstalled: Boolean = false) {
        handler.post {
            if (!closed && id != null && active == id) {
                active = null
                state = if (notInstalled) State.UNAVAILABLE else if (failed) State.FAILED else State.READY
            }
        }
    }

    fun stop() {
        pending = null
        active = null
        runCatching { engine?.stop() }
        if (state == State.SPEAKING || state == State.FAILED)
            state = if (engine == null) State.IDLE else State.READY
    }

    private fun releaseEngine() {
        ++epoch
        active = null
        runCatching { engine?.stop() }
        runCatching { engine?.shutdown() }
        engine = null
    }

    fun close() {
        closed = true
        pending = null
        releaseEngine()
    }
}

private fun lifecycleOwner(context: Context): LifecycleOwner? {
    var current = context
    while (true) {
        if (current is LifecycleOwner) return current
        if (current !is ContextWrapper || current.baseContext === current) return null
        current = current.baseContext
    }
}

@Composable
internal fun rememberOfflineHebrewSpeaker(): OfflineHebrewSpeaker {
    val context = LocalContext.current
    val speaker = remember(context.applicationContext) { OfflineHebrewSpeaker(context.applicationContext) }
    val owner = remember(context) { lifecycleOwner(context) }
    DisposableEffect(speaker, owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) speaker.stop()
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose {
            owner?.lifecycle?.removeObserver(observer)
            speaker.close()
        }
    }
    return speaker
}

internal fun spokenHebrew(entry: VocabularyEntry): String =
    entry.hebrewWithNiqqud?.takeIf { it.isNotBlank() } ?: entry.hebrew

@Composable
internal fun PronunciationButton(entry: VocabularyEntry, speaker: OfflineHebrewSpeaker,
                                 label: String = "Озвучить", tag: String = "study-pronounce",
                                 beforePlay: () -> Unit = {}) {
    val state = speaker.state
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        ReferenceButton(onClick = {
            if (state == OfflineHebrewSpeaker.State.SPEAKING) speaker.stop() else {
                beforePlay()
                speaker.speak(spokenHebrew(entry))
            }
        }, enabled = state != OfflineHebrewSpeaker.State.PREPARING, lightPanel = true,
            modifier = Modifier.width(if (tag == "recall-listen") 144.dp else 180.dp).testTag(tag)) {
            if (tag != "recall-listen") {
                Icon(painterResource(R.drawable.ic_layered_speaker), null, tint = layerGold, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            UiText(if (state == OfflineHebrewSpeaker.State.SPEAKING) "Стоп" else label)
        }
    }
    when (state) {
        OfflineHebrewSpeaker.State.PREPARING -> UiText("Подготовка озвучки…", style = MaterialTheme.typography.bodySmall)
        OfflineHebrewSpeaker.State.UNAVAILABLE -> UiText(
            "На телефоне нет установленного офлайн-голоса иврита. Проверь настройки синтеза речи Android.",
            style = MaterialTheme.typography.bodySmall)
        OfflineHebrewSpeaker.State.FAILED -> UiText("Не удалось озвучить слово. Попробуй ещё раз.",
            style = MaterialTheme.typography.bodySmall)
        else -> Unit
    }
}
