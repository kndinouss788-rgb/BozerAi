package ai.bozer.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * BOZER signature speech profile.
 *
 * Only installed French voices that do not require a network connection are
 * eligible. A male-labelled voice is preferred when the TTS engine exposes
 * that information; otherwise a restrained lower-pitch profile is applied.
 * Android does not expose a standard voice-gender field, so an unlabelled
 * voice is never presented as confirmed male.
 */
class BozerVoiceOutput(context: Context) : TextToSpeech.OnInitListener {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ids = AtomicLong(0L)
    private val engine = TextToSpeech(context.applicationContext, this)

    @Volatile private var initialized = false
    @Volatile private var ready = false
    @Volatile private var closed = false
    @Volatile private var pending: PendingUtterance? = null
    @Volatile private var active: PendingUtterance? = null
    @Volatile private var activeId: String? = null

    @Volatile var statusDescription: String = "Préparation de la voix locale BOZER…"
        private set

    @Volatile var onStatusChanged: ((String) -> Unit)? = null

    init {
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                val callbacks = activeFor(utteranceId) ?: return
                mainHandler.post { callbacks.onStart() }
            }

            override fun onDone(utteranceId: String?) {
                val callbacks = activeFor(utteranceId) ?: return
                clearActive(utteranceId)
                mainHandler.post { callbacks.onDone() }
            }

            @Deprecated("Deprecated by Android; retained for platform compatibility.")
            override fun onError(utteranceId: String?) {
                val callbacks = activeFor(utteranceId) ?: return
                clearActive(utteranceId)
                mainHandler.post { callbacks.onError() }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                val callbacks = activeFor(utteranceId) ?: return
                clearActive(utteranceId)
                mainHandler.post { callbacks.onError() }
            }

            override fun onRangeStart(
                utteranceId: String?,
                start: Int,
                end: Int,
                frame: Int
            ) {
                val callbacks = activeFor(utteranceId) ?: return
                mainHandler.post { callbacks.onRange(start, (end - start).coerceAtLeast(0)) }
            }
        })
    }

    override fun onInit(status: Int) {
        if (closed) return
        initialized = true

        if (status != TextToSpeech.SUCCESS) {
            ready = false
            updateStatus("Le moteur vocal Android n'a pas pu démarrer.")
            failPending()
            return
        }

        val candidates = try {
            engine.voices.orEmpty()
                .filter { voice ->
                    voice.locale.language.equals("fr", ignoreCase = true) &&
                        !voice.isNetworkConnectionRequired &&
                        !voice.features.contains(FEATURE_NOT_INSTALLED)
                }
                .sortedWith(
                    compareByDescending<Voice> { isLikelyMasculineVoice(it.name) }
                        .thenByDescending { it.locale.country.equals("FR", ignoreCase = true) }
                        .thenByDescending { it.quality }
                        .thenBy { it.latency }
                )
        } catch (_: Exception) {
            emptyList()
        }

        val selected = candidates.firstOrNull { voice ->
            try {
                engine.setVoice(voice) == TextToSpeech.SUCCESS
            } catch (_: Exception) {
                false
            }
        }

        if (selected == null) {
            ready = false
            updateStatus(
                "Aucune voix française hors ligne installée. BOZER n'utilisera pas de voix réseau."
            )
            failPending()
            return
        }

        val maleVoiceLabel = isLikelyMasculineVoice(selected.name)
        // Keep a labelled masculine voice close to its native timbre. When the
        // engine does not publish a gender hint, use a subtle lower register.
        engine.setPitch(if (maleVoiceLabel) 0.96f else 0.88f)
        engine.setSpeechRate(0.96f)
        ready = true

        updateStatus(
            if (maleVoiceLabel) {
                "Voix masculine française locale sélectionnée · profil BOZER posé."
            } else {
                "Voix française locale sélectionnée · profil BOZER grave et posé. " +
                    "Le moteur Android ne précise pas le genre de cette voix."
            }
        )

        val queued = pending
        pending = null
        if (queued != null) start(queued)
    }

    private fun updateStatus(value: String) {
        statusDescription = value
        mainHandler.post { onStatusChanged?.invoke(value) }
    }

    private fun failPending() {
        val queued = pending
        pending = null
        if (queued != null) mainHandler.post { queued.onError() }
    }

    private fun isLikelyMasculineVoice(name: String): Boolean {
        val normalized = name.lowercase(Locale.ROOT).replace('_', '-')
        return MASCULINE_NAME_HINTS.any { hint ->
            Regex("(^|[^a-z])" + Regex.escape(hint) + "([^a-z]|$)")
                .containsMatchIn(normalized)
        }
    }

    /**
     * Returns true only when a local French voice is ready or the request was
     * safely queued while Android initializes its local TTS engine.
     */
    fun speak(
        text: String,
        onStart: () -> Unit = {},
        onRange: (start: Int, length: Int) -> Unit = { _, _ -> },
        onDone: () -> Unit = {},
        onError: () -> Unit = {}
    ): Boolean {
        if (closed) return false
        val clean = text.trim().take(MAX_SPOKEN_CHARS)
        if (clean.isBlank()) return false

        val request = PendingUtterance(
            id = "bozer_reply_" + ids.incrementAndGet(),
            text = clean,
            onStart = onStart,
            onRange = onRange,
            onDone = onDone,
            onError = onError
        )

        if (!initialized) {
            val replaced = pending
            pending = request
            if (replaced != null) mainHandler.post { replaced.onDone() }
            return true
        }

        if (!ready) {
            mainHandler.post { request.onError() }
            return false
        }
        return start(request)
    }

    private fun start(request: PendingUtterance): Boolean {
        if (closed || !ready) {
            mainHandler.post { request.onError() }
            return false
        }

        active = request
        activeId = request.id
        val accepted = try {
            engine.speak(
                request.text,
                TextToSpeech.QUEUE_FLUSH,
                null,
                request.id
            ) == TextToSpeech.SUCCESS
        } catch (_: Exception) {
            false
        }

        if (!accepted) {
            clearActive(request.id)
            mainHandler.post { request.onError() }
        }
        return accepted
    }

    private fun activeFor(id: String?): PendingUtterance? =
        if (id != null && id == activeId) active else null

    private fun clearActive(id: String?) {
        if (id != null && id == activeId) {
            active = null
            activeId = null
        }
    }

    fun isReady(): Boolean = ready && !closed

    fun isSpeaking(): Boolean = ready && !closed && engine.isSpeaking

    fun stop() {
        val queued = pending
        pending = null
        val previous = active
        active = null
        activeId = null
        if (ready && !closed) engine.stop()
        if (queued != null) mainHandler.post { queued.onDone() }
        if (previous != null) mainHandler.post { previous.onDone() }
    }

    fun shutdown() {
        if (closed) return
        closed = true
        ready = false
        initialized = true
        pending = null
        active = null
        activeId = null
        engine.stop()
        engine.shutdown()
        updateStatus("Voix BOZER arrêtée.")
    }

    private data class PendingUtterance(
        val id: String,
        val text: String,
        val onStart: () -> Unit,
        val onRange: (Int, Int) -> Unit,
        val onDone: () -> Unit,
        val onError: () -> Unit
    )

    companion object {
        private const val MAX_SPOKEN_CHARS = 1800
        private const val FEATURE_NOT_INSTALLED = "notInstalled"
        private val MASCULINE_NAME_HINTS = listOf(
            "male", "masculin", "homme", "tom", "gilles", "miro"
        )
    }
}
