package ai.bozer.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class BozerAgentInstrumentedTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun fileMissionWaitsForApprovalThenCreatesAndVerifiesFile() {
        val databaseName = "bozer_agent_file_test.db"
        val workspaceName = "bozer-agent-file-test"
        context.deleteDatabase(databaseName)
        File(context.filesDir, workspaceName).deleteRecursively()
        val engine = BozerAgentEngine(context, databaseName, workspaceName)

        try {
            val content = "package sample\n\nfun greeting() = \"Hello BOZER\""
            val missionId = engine.createFileMission(
                "Créer un fichier Kotlin",
                "src/Greeting.kt",
                content
            )

            val waiting = engine.runUntilPause(missionId)
            assertEquals(BozerAgentStore.STATUS_WAITING_APPROVAL, waiting.status)
            assertTrue(waiting.waitingForApproval)
            assertEquals(BozerAgentStore.STEP_COMPLETED, engine.steps(missionId)[0].status)
            assertEquals(BozerAgentStore.STEP_WAITING_APPROVAL, engine.steps(missionId)[1].status)
            assertFalse(File(context.filesDir, "$workspaceName/src/Greeting.kt").exists())

            val completed = engine.runUntilPause(missionId, approveCurrent = true)
            assertEquals(BozerAgentStore.STATUS_COMPLETED, completed.status)
            assertEquals(content, File(context.filesDir, "$workspaceName/src/Greeting.kt").readText())
            assertTrue(engine.steps(missionId).all {
                it.status == BozerAgentStore.STEP_COMPLETED
            })
            assertTrue(engine.steps(missionId).last().result.contains("SHA-256"))
        } finally {
            engine.close()
            context.deleteDatabase(databaseName)
            File(context.filesDir, workspaceName).deleteRecursively()
        }
    }

    @Test
    fun realityMissionBuildsLocalPlanWaitsForApprovalThenVerifiesIt() {
        val databaseName = "bozer_agent_reality_test.db"
        val workspaceName = "bozer-agent-reality-test"
        context.deleteDatabase(databaseName)
        File(context.filesDir, workspaceName).deleteRecursively()
        val engine = BozerAgentEngine(context, databaseName, workspaceName)

        try {
            val missionId = engine.createRealityMission(
                "Préparer le lancement d'une petite entreprise de vente de téléphones",
                "1. Définir le client cible.\\n2. Préparer le budget.\\n3. Vérifier les fournisseurs."
            )

            val waiting = engine.runUntilPause(missionId)
            assertEquals(BozerAgentStore.STATUS_WAITING_APPROVAL, waiting.status)
            assertTrue(waiting.waitingForApproval)
            val preparedSteps = engine.steps(missionId)
            assertEquals(4, preparedSteps.size)
            assertEquals(BozerAgentStore.STEP_COMPLETED, preparedSteps[0].status)
            assertEquals(BozerAgentStore.STEP_COMPLETED, preparedSteps[1].status)
            assertEquals(BozerAgentStore.STEP_WAITING_APPROVAL, preparedSteps[2].status)
            assertTrue(engine.pendingApprovalSummary(missionId)?.contains("Destination : missions/reality-") == true)
            assertTrue(engine.workspaceFiles().isEmpty())

            val completed = engine.runUntilPause(missionId, approveCurrent = true)
            assertEquals(BozerAgentStore.STATUS_COMPLETED, completed.status)
            val planPath = engine.workspaceFiles().single()
            assertTrue(planPath.startsWith("missions/reality-"))
            val plan = engine.readWorkspaceText(planPath)
            assertTrue(plan.contains("BOZER — MODE RÉALITÉ"))
            assertTrue(plan.contains("Projet commercial"))
            assertTrue(plan.contains("vente de téléphones"))
            assertTrue(plan.contains("Définir le client cible"))
            assertTrue(plan.contains("Proposition du cerveau local BOZER"))
            assertTrue(engine.steps(missionId).all {
                it.status == BozerAgentStore.STEP_COMPLETED
            })
            assertTrue(engine.steps(missionId).last().result.contains("SHA-256"))
        } finally {
            engine.close()
            context.deleteDatabase(databaseName)
            File(context.filesDir, workspaceName).deleteRecursively()
        }
    }

    @Test
    fun realityMissionRejectsAnEmptyOrVagueObjective() {
        val databaseName = "bozer_agent_reality_validation_test.db"
        val workspaceName = "bozer-agent-reality-validation-test"
        context.deleteDatabase(databaseName)
        File(context.filesDir, workspaceName).deleteRecursively()
        val engine = BozerAgentEngine(context, databaseName, workspaceName)

        try {
            val rejected = runCatching { engine.createRealityMission("Trop court") }.isFailure
            assertTrue("Un objectif trop court doit être refusé", rejected)
            assertTrue(engine.recentMissions().isEmpty())
        } finally {
            engine.close()
            context.deleteDatabase(databaseName)
            File(context.filesDir, workspaceName).deleteRecursively()
        }
    }

    @Test
    fun installedDeclarativePluginRespondsOnlyToItsExactTrigger() {
        val databaseName = "bozer_agent_plugin_test.db"
        val workspaceName = "bozer-agent-plugin-test"
        context.deleteDatabase(databaseName)
        File(context.filesDir, workspaceName).deleteRecursively()
        val engine = BozerAgentEngine(context, databaseName, workspaceName)

        try {
            val missionId = engine.createPluginMission(
                "Installer le plugin de salutation",
                "test_greeting",
                "Test greeting",
                "salut bozer",
                "Salut ! Ce message vient du plugin installé."
            )

            val waiting = engine.runUntilPause(missionId)
            assertEquals(BozerAgentStore.STATUS_WAITING_APPROVAL, waiting.status)
            assertNull(engine.plugins.replyFor("salut bozer"))

            val completed = engine.runUntilPause(missionId, approveCurrent = true)
            assertEquals(BozerAgentStore.STATUS_COMPLETED, completed.status)
            assertNotNull(engine.plugins.find("test_greeting"))
            assertEquals(
                "Salut ! Ce message vient du plugin installé.",
                engine.plugins.replyFor("salut bozer")
            )
            assertEquals(
                "Salut ! Ce message vient du plugin installé.",
                engine.plugins.replyFor("Salut BOZER !")
            )
            assertNull(engine.plugins.replyFor("salut bozer merci"))
        } finally {
            engine.close()
            context.deleteDatabase(databaseName)
            File(context.filesDir, workspaceName).deleteRecursively()
        }
    }


    @Test
    fun workspaceRejectsTraversalAndDoesNotOverwriteDifferentContent() {
        val databaseName = "bozer_agent_workspace_safety_test.db"
        val workspaceName = "bozer-agent-workspace-safety-test"
        context.deleteDatabase(databaseName)
        File(context.filesDir, workspaceName).deleteRecursively()
        val engine = BozerAgentEngine(context, databaseName, workspaceName)

        try {
            val traversalRejected = runCatching {
                engine.createFileMission("Chemin interdit", "../outside.txt", "ne pas écrire")
            }.isFailure
            assertTrue("Un chemin sortant de l'espace de travail a été accepté", traversalRejected)

            val firstMission = engine.createFileMission("Créer le fichier", "notes/readme.txt", "Contenu initial")
            val firstRun = engine.runUntilPause(firstMission)
            assertEquals(BozerAgentStore.STATUS_WAITING_APPROVAL, firstRun.status)
            val firstCompletion = engine.runUntilPause(firstMission, approveCurrent = true)
            assertEquals(BozerAgentStore.STATUS_COMPLETED, firstCompletion.status)

            val secondMission = engine.createFileMission("Ne pas écraser", "notes/readme.txt", "Contenu modifié")
            val secondRun = engine.runUntilPause(secondMission)
            assertEquals(BozerAgentStore.STATUS_FAILED, secondRun.status)
            assertEquals(
                "Contenu initial",
                File(context.filesDir, "$workspaceName/notes/readme.txt").readText()
            )
        } finally {
            engine.close()
            context.deleteDatabase(databaseName)
            File(context.filesDir, workspaceName).deleteRecursively()
        }
    }

    @Test
    fun interruptedRunningStepIsRecoveredAsPausedAndPending() {
        val databaseName = "bozer_agent_recovery_test.db"
        val workspaceName = "bozer-agent-recovery-test"
        context.deleteDatabase(databaseName)
        File(context.filesDir, workspaceName).deleteRecursively()

        val store = BozerAgentStore(context, databaseName)
        val missionId = store.createMission(
            "Mission interrompue",
            "RECOVERY_TEST",
            listOf(BozerAgentStepSpec("Étape de reprise", "workspace.verify_text_file", "{}"))
        )
        val step = store.steps(missionId).single()
        store.updateMissionStatus(missionId, BozerAgentStore.STATUS_RUNNING)
        store.updateStep(step.id, BozerAgentStore.STEP_RUNNING, "Processus arrêté.")
        store.close()

        val engine = BozerAgentEngine(context, databaseName, workspaceName)
        try {
            assertEquals(BozerAgentStore.STATUS_PAUSED, engine.mission(missionId)?.status)
            assertEquals(BozerAgentStore.STEP_PENDING, engine.steps(missionId).single().status)
        } finally {
            engine.close()
            context.deleteDatabase(databaseName)
            File(context.filesDir, workspaceName).deleteRecursively()
        }
    }
}
