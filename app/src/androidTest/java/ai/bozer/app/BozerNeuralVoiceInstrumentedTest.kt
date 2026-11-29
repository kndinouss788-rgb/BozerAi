package ai.bozer.app

import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class BozerNeuralVoiceInstrumentedTest {
    @Test
    fun embeddedNeuralVoiceLoadsAndSynthesizesFrenchLocally() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val output = BozerVoiceOutput(context, licenseAlreadyAccepted = true)
        try {
            val deadline = SystemClock.elapsedRealtime() + 60_000
            while (!output.isReady() && SystemClock.elapsedRealtime() < deadline &&
                !output.statusDescription.contains("n'a pas pu", ignoreCase = true)) {
                SystemClock.sleep(100)
            }
            assertTrue("La voix neurale locale n'est pas prête : ${output.statusDescription}", output.isReady())

            val finished = CountDownLatch(1)
            val started = AtomicBoolean(false)
            val ranges = AtomicInteger(0)
            val error = AtomicReference<String?>(null)
            val accepted = output.speak(
                "Bonjour, je suis BOZER. Je parle en français.",
                onStart = { started.set(true) },
                onRange = { _, _ -> ranges.incrementAndGet() },
                onDone = { finished.countDown() },
                onError = { error.set(output.statusDescription); finished.countDown() }
            )
            assertTrue("Le moteur vocal a refusé la génération.", accepted)
            assertTrue("La synthèse neurale n'a pas terminé en 60 secondes.", finished.await(60, TimeUnit.SECONDS))
            assertNull("Erreur de synthèse : ${error.get()}", error.get())
            assertTrue("Le début de lecture n'a pas été confirmé.", started.get())
            assertTrue("Aucun segment vocal n'a été produit.", ranges.get() > 0)
            Log.i("BOZER_VOICE", "neural_voice_synthesis_verified=true; offline=true; speaker=M2")
        } finally {
            output.shutdown()
        }
    }
}
