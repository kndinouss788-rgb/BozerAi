package ai.bozer.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import java.util.UUID

/**
 * Android host for the actual BOZER Compose experience.
 * Conversation UI and interaction state live in BozerExperience.kt.
 */
class MainActivity : ComponentActivity() {
    private lateinit var engine: LocalLlamaEngine
    private lateinit var voiceOutput: BozerVoiceOutput
    private var voiceResultHandler: ((String) -> Unit)? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var floatingBubbleResultHandler: ((Boolean) -> Unit)? = null

    private val overlaySettingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val granted = Settings.canDrawOverlays(this)
        val active = granted && startFloatingBubbleService()
        getPreferences(MODE_PRIVATE).edit()
            .putBoolean("floating_bubble_enabled", active)
            .apply()
        floatingBubbleResultHandler?.invoke(active)
        floatingBubbleResultHandler = null
        if (!granted) {
            Toast.makeText(
                this,
                "Autorise l'affichage par-dessus les autres applications pour activer la bulle.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private val speechPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchSpeechRecognition()
        } else {
            voiceResultHandler = null
            Toast.makeText(this, "Autorise le micro pour parler à BOZER.", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        engine = LocalLlamaEngine()
        voiceOutput = BozerVoiceOutput(applicationContext)

        val remoteBrain = RemoteBrainClient(
            BuildConfig.BOZER_GATEWAY_URL,
            installationClientId()
        )
        val repository = ChatRepository(
            ChatDatabase(applicationContext),
            engine,
            remoteBrain = remoteBrain
        ).apply {
            internetAvailable = { hasValidatedInternet() }
        }
        val modelManager = LocalModelManager(applicationContext)

        if (
            getPreferences(MODE_PRIVATE).getBoolean("floating_bubble_enabled", false) &&
            Settings.canDrawOverlays(this)
        ) {
            startFloatingBubbleService()
        }

        setContent {
            BozerChatExperience(
                this@MainActivity,
                repository,
                modelManager,
                engine,
                voiceOutput
            )
        }
    }

    private fun installationClientId(): String {
        val preferences = getPreferences(MODE_PRIVATE)
        val existing = preferences.getString("bozer_client_id", null)
        if (!existing.isNullOrBlank()) return existing
        val generated = UUID.randomUUID().toString()
        preferences.edit().putString("bozer_client_id", generated).apply()
        return generated
    }

    fun hasFloatingBubblePermission(): Boolean = Settings.canDrawOverlays(this)

    fun openTextToSpeechSettings() {
        try {
            startActivity(Intent(Settings.ACTION_TEXT_TO_SPEECH_SETTINGS))
        } catch (_: Exception) {
            Toast.makeText(
                this,
                "Les réglages de synthèse vocale Android ne sont pas accessibles.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun setFloatingBubbleEnabled(enabled: Boolean, onResult: (Boolean) -> Unit) {
        val preferences = getPreferences(MODE_PRIVATE)
        if (!enabled) {
            stopService(Intent(this, BozerFloatingService::class.java))
            preferences.edit().putBoolean("floating_bubble_enabled", false).apply()
            onResult(false)
            return
        }

        if (Settings.canDrawOverlays(this)) {
            val active = startFloatingBubbleService()
            preferences.edit().putBoolean("floating_bubble_enabled", active).apply()
            onResult(active)
            return
        }

        floatingBubbleResultHandler = onResult
        val permissionIntent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        overlaySettingsLauncher.launch(permissionIntent)
    }

    private fun startFloatingBubbleService(): Boolean = try {
        val serviceIntent = Intent(this, BozerFloatingService::class.java)
            .setAction(BozerFloatingService.ACTION_START)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
        true
    } catch (error: Exception) {
        Toast.makeText(
            this,
            "Impossible d'activer la bulle BOZER : " + (error.message ?: "erreur Android"),
            Toast.LENGTH_LONG
        ).show()
        false
    }

    fun startVoiceInput(onResult: (String) -> Unit) {
        voiceResultHandler = onResult
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            launchSpeechRecognition()
        } else {
            speechPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun offlineSpeechStatus(): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return "La dictée locale native demande Android 12 ou plus."
        }
        return if (SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
            "Moteur de dictée sur l'appareil détecté · français à confirmer au premier essai."
        } else {
            "Aucun moteur de dictée hors ligne détecté. BOZER ne basculera pas vers le réseau."
        }
    }

    private fun launchSpeechRecognition() {
        if (
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            !SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
        ) {
            voiceResultHandler = null
            Toast.makeText(
                this,
                "La dictée française hors ligne n'est pas disponible. Installe un moteur et un pack français hors ligne dans Android.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        stopSpeechRecognition()
        val recognizer = try {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
        } catch (_: Exception) {
            voiceResultHandler = null
            Toast.makeText(this, "Impossible de démarrer la dictée locale.", Toast.LENGTH_LONG).show()
            return
        }
        speechRecognizer = recognizer

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit

            override fun onResults(results: Bundle?) {
                if (speechRecognizer !== recognizer) return
                val spokenText = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                val handler = voiceResultHandler
                voiceResultHandler = null
                releaseSpeechRecognizer(recognizer)
                if (!spokenText.isNullOrBlank()) {
                    handler?.invoke(spokenText)
                } else {
                    Toast.makeText(this@MainActivity, "Je n'ai pas reconnu de parole.", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onError(error: Int) {
                if (speechRecognizer !== recognizer) return
                voiceResultHandler = null
                releaseSpeechRecognizer(recognizer)
                val message = when (error) {
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                        "Le pack français de reconnaissance hors ligne n'est pas disponible."
                    SpeechRecognizer.ERROR_NO_MATCH ->
                        "Je n'ai pas compris. Réessaie en parlant un peu plus près du micro."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        "Je n'ai rien entendu. Réessaie."
                    else ->
                        "La dictée hors ligne a échoué. Vérifie le moteur vocal local d'Android."
                }
                Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
            }
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }

        try {
            recognizer.startListening(intent)
        } catch (_: Exception) {
            voiceResultHandler = null
            releaseSpeechRecognizer(recognizer)
            Toast.makeText(this, "La dictée hors ligne n'a pas pu démarrer.", Toast.LENGTH_LONG).show()
        }
    }

    private fun releaseSpeechRecognizer(recognizer: SpeechRecognizer) {
        if (speechRecognizer === recognizer) speechRecognizer = null
        try {
            recognizer.destroy()
        } catch (_: Exception) {
            // Recognition service may already have released its native resources.
        }
    }

    private fun stopSpeechRecognition() {
        val current = speechRecognizer ?: return
        speechRecognizer = null
        try {
            current.cancel()
        } catch (_: Exception) {
            // Best-effort cancellation before releasing the on-device recognizer.
        }
        try {
            current.destroy()
        } catch (_: Exception) {
            // Best-effort release.
        }
    }

    private fun hasValidatedInternet(): Boolean {
        val manager = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    override fun onDestroy() {
        stopSpeechRecognition()
        voiceResultHandler = null
        if (::voiceOutput.isInitialized) voiceOutput.shutdown()
        if (::engine.isInitialized) engine.close()
        super.onDestroy()
    }
}
