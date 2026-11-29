package ai.bozer.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import java.text.BreakIterator
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * BOZER's offline neural speech output.
 *
 * Supertonic 3 is loaded from APK assets and synthesizes French audio locally.
 * Speaker 6 is the M2 masculine preset. Sherpa-ONNX receives no network client,
 * URL or remote model location.
 */
class BozerVoiceOutput(context: Context, licenseAlreadyAccepted: Boolean = false) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val sequence = AtomicLong(0L)
    private val stateLock = Any()

    @Volatile private var synthesizer: OfflineTts? = null
    @Volatile private var ready = false
    @Volatile private var started = false
    @Volatile private var failed = false
    @Volatile private var closed = false
    @Volatile private var activeTrack: AudioTrack? = null
    @Volatile private var activeRequest: PendingUtterance? = null
    @Volatile private var pendingRequest: PendingUtterance? = null
    @Volatile private var speaking = false

    @Volatile var statusDescription: String = "Préparation de la voix neurale BOZER…"
        private set

    @Volatile var onStatusChanged: ((String) -> Unit)? = null

    init {
        if (licenseAlreadyAccepted) {
            acceptLicenseAndInitialize()
        } else {
            updateStatus("La voix BOZER attend l'acceptation de sa licence d'utilisation.")
        }
    }

    fun acceptLicenseAndInitialize() {
        if (closed || started) return
        synchronized(stateLock) {
            if (closed || started) return
            started = true
        }
        updateStatus("Chargement du timbre neural masculin BOZER…")
        worker.execute {
            try {
                val modelConfig = OfflineTtsModelConfig(
                    supertonic = OfflineTtsSupertonicModelConfig(
                        durationPredictor = "$MODEL_DIRECTORY/duration_predictor.int8.onnx",
                        textEncoder = "$MODEL_DIRECTORY/text_encoder.int8.onnx",
                        vectorEstimator = "$MODEL_DIRECTORY/vector_estimator.int8.onnx",
                        vocoder = "$MODEL_DIRECTORY/vocoder.int8.onnx",
                        ttsJson = "$MODEL_DIRECTORY/tts.json",
                        unicodeIndexer = "$MODEL_DIRECTORY/unicode_indexer.bin",
                        voiceStyle = "$MODEL_DIRECTORY/voice.bin"
                    ),
                    numThreads = INFERENCE_THREADS,
                    debug = false,
                    provider = "cpu"
                )
                val loaded = OfflineTts(
                    assetManager = appContext.assets,
                    config = OfflineTtsConfig(
                        model = modelConfig,
                        maxNumSentences = 1
                    )
                )
                check(loaded.numSpeakers() > MASCULINE_SPEAKER_ID) {
                    "Le modèle vocal ne contient pas le profil masculin M2 attendu."
                }
                check(loaded.sampleRate() > 0) {
                    "La fréquence audio du modèle vocal est invalide."
                }
                synthesizer = loaded
                ready = true
                updateStatus("Voix neurale BOZER prête · français · masculine M2 · entièrement hors ligne.")

                val queued = synchronized(stateLock) {
                    val request = pendingRequest
                    pendingRequest = null
                    request
                }
                if (queued != null) render(queued, sequence.get())
            } catch (error: Exception) {
                failed = true
                ready = false
                updateStatus(
                    "La voix neurale BOZER n'a pas pu être chargée : " +
                        (error.message ?: "modèle absent ou incompatible") +
                        ". Aucun service vocal en ligne ne sera utilisé."
                )
                val queued = synchronized(stateLock) {
                    val request = pendingRequest
                    pendingRequest = null
                    request
                }
                if (queued != null) mainHandler.post { queued.onError() }
            }
        }
    }

    private fun updateStatus(value: String) {
        statusDescription = value
        mainHandler.post { onStatusChanged?.invoke(value) }
    }

    /**
     * Queue the latest reply while the model loads, otherwise synthesize it
     * on a single worker. A newer utterance replaces the older one.
     */
    fun speak(
        text: String,
        onStart: () -> Unit = {},
        onRange: (start: Int, length: Int) -> Unit = { _, _ -> },
        onDone: () -> Unit = {},
        onError: () -> Unit = {}
    ): Boolean {
        if (closed || !started) return false
        val clean = text.trim().take(MAX_SPOKEN_CHARS)
        if (clean.isBlank()) return false

        val request = PendingUtterance(
            id = "bozer_reply_" + sequence.incrementAndGet(),
            text = clean,
            onStart = onStart,
            onRange = onRange,
            onDone = onDone,
            onError = onError
        )

        cancelCurrent(notifyDone = true)
        if (failed) {
            mainHandler.post { request.onError() }
            return false
        }

        if (!ready) {
            val replaced = synchronized(stateLock) {
                val previous = pendingRequest
                pendingRequest = request
                previous
            }
            if (replaced != null) mainHandler.post { replaced.onDone() }
            return true
        }

        val token = sequence.get()
        return try {
            worker.execute { render(request, token) }
            true
        } catch (_: Exception) {
            mainHandler.post { request.onError() }
            false
        }
    }

    private fun render(request: PendingUtterance, token: Long) {
        val tts = synthesizer ?: run {
            if (isCurrent(token)) mainHandler.post { request.onError() }
            return
        }
        var track: AudioTrack? = null
        var completed = false

        try {
            val sampleRate = tts.sampleRate()
            val minimumBuffer = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            check(minimumBuffer > 0) { "Android refuse le format audio du moteur BOZER." }

            val audio = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minimumBuffer * 4, sampleRate))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            track = audio
            activeTrack = audio
            activeRequest = request
            speaking = true
            audio.play()
            mainHandler.post {
                if (isCurrent(token)) request.onStart()
            }

            val segments = sentenceRanges(request.text)
            var totalFramesQueued = 0L
            for (segment in segments) {
                if (!isCurrent(token)) break
                mainHandler.post {
                    if (isCurrent(token)) request.onRange(segment.start, segment.length)
                }

                var writtenFrames = 0L
                var audioWriteError: Int? = null
                val generation = GenerationConfig(
                    sid = MASCULINE_SPEAKER_ID,
                    speed = SPEECH_SPEED,
                    numSteps = INFERENCE_STEPS,
                    extra = mapOf("lang" to "fr")
                )

                tts.generateWithConfigAndCallback(
                    text = segment.text,
                    config = generation
                ) { samples ->
                    if (!isCurrent(token)) {
                        0
                    } else {
                        val pcm = ShortArray(samples.size) { index ->
                            (samples[index].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                        }
                        var offset = 0
                        var keepGoing = true
                        while (offset < pcm.size && keepGoing && isCurrent(token)) {
                            val count = audio.write(
                                pcm,
                                offset,
                                pcm.size - offset,
                                AudioTrack.WRITE_BLOCKING
                            )
                            if (count <= 0) {
                                audioWriteError = count
                                keepGoing = false
                            } else {
                                offset += count
                                writtenFrames += count
                            }
                        }
                        if (keepGoing && isCurrent(token)) 1 else 0
                    }
                }

                if (!isCurrent(token)) break
                audioWriteError?.let { errorCode ->
                    throw IllegalStateException("AudioTrack.write a échoué ($errorCode).")
                }
                totalFramesQueued += writtenFrames
                waitUntilPlayed(audio, totalFramesQueued, token)
            }

            if (isCurrent(token)) {
                completed = true
                mainHandler.post { request.onDone() }
            }
        } catch (error: Exception) {
            if (isCurrent(token)) {
                updateStatus(
                    "La synthèse vocale BOZER a rencontré une erreur : " +
                        (error.message ?: "erreur audio locale") + "."
                )
                mainHandler.post { request.onError() }
            }
        } finally {
            speaking = false
            if (activeRequest === request) activeRequest = null
            if (activeTrack === track) activeTrack = null
            try {
                track?.let { audio ->
                    if (audio.playState == AudioTrack.PLAYSTATE_PLAYING) audio.stop()
                    audio.release()
                }
            } catch (_: Exception) {
                // AudioTrack may already be stopped after cancellation.
            }
            if (!completed && !isCurrent(token)) {
                // stop() or a newer message already notified the old request.
            }
        }
    }

    private fun waitUntilPlayed(track: AudioTrack, expectedFrames: Long, token: Long) {
        while (isCurrent(token)) {
            if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                throw IllegalStateException("La sortie audio locale s'est arrêtée prématurément.")
            }
            val playedFrames = track.playbackHeadPosition.toLong() and 0xffffffffL
            if (playedFrames >= expectedFrames) return
            try {
                Thread.sleep(12)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return
            }
        }
    }

    private fun sentenceRanges(text: String): List<TextSegment> {
        val iterator = BreakIterator.getSentenceInstance(Locale.FRANCE)
        iterator.setText(text)
        val result = mutableListOf<TextSegment>()
        var start = iterator.first()
        var end = iterator.next()

        while (end != BreakIterator.DONE) {
            val raw = text.substring(start, end)
            val firstContent = raw.indexOfFirst { !it.isWhitespace() }
            if (firstContent >= 0) {
                val segment = raw.trim()
                result.add(TextSegment(start + firstContent, segment.length, segment))
            }
            start = end
            end = iterator.next()
        }

        if (result.isEmpty()) result.add(TextSegment(0, text.length, text))
        return result
    }

    private fun isCurrent(token: Long): Boolean =
        !closed && token == sequence.get()

    private fun cancelCurrent(notifyDone: Boolean) {
        sequence.incrementAndGet()
        val queued = synchronized(stateLock) {
            val old = pendingRequest
            pendingRequest = null
            old
        }
        val active = activeRequest
        try {
            activeTrack?.let { audio ->
                if (audio.playState == AudioTrack.PLAYSTATE_PLAYING) audio.pause()
                audio.flush()
                audio.stop()
            }
        } catch (_: Exception) {
            // The worker will release its own AudioTrack in its finally block.
        }
        if (notifyDone && queued != null) mainHandler.post { queued.onDone() }
        if (notifyDone && active != null) mainHandler.post { active.onDone() }
    }

    fun isReady(): Boolean = ready && !closed

    fun isSpeaking(): Boolean = speaking && !closed

    fun stop() {
        cancelCurrent(notifyDone = true)
    }

    fun shutdown() {
        if (closed) return
        cancelCurrent(notifyDone = false)
        closed = true
        ready = false
        worker.execute {
            try {
                synthesizer?.release()
            } catch (_: Exception) {
                // Native resources may already have been released.
            } finally {
                synthesizer = null
            }
        }
        worker.shutdown()
        updateStatus("Voix BOZER arrêtée.")
    }

    private data class TextSegment(
        val start: Int,
        val length: Int,
        val text: String
    )

    private data class PendingUtterance(
        val id: String,
        val text: String,
        val onStart: () -> Unit,
        val onRange: (Int, Int) -> Unit,
        val onDone: () -> Unit,
        val onError: () -> Unit
    )

    companion object {
        private const val MODEL_DIRECTORY = "bozer-voice"
        private const val MASCULINE_SPEAKER_ID = 6 // Supertonic M2 preset
        private const val INFERENCE_THREADS = 2
        private const val INFERENCE_STEPS = 6
        private const val SPEECH_SPEED = 0.96f
        private const val MAX_SPOKEN_CHARS = 1800
    }
}
