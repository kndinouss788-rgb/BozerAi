package ai.bozer.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val AgentInk = Color(0xFF1C3035)
private val AgentMuted = Color(0xFF71858A)
private val AgentPearl = Color(0xEDFFFEFA)
private val AgentLine = Color(0xFFD8E5E0)
private val AgentWhite = Color(0xFFFFFFFF)

@Composable
internal fun BozerAgentScreen(
    engine: BozerAgentEngine,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var missionTitle by remember { mutableStateOf("Mission BOZER") }
    var realityGoal by remember { mutableStateOf("") }
    var filePath by remember { mutableStateOf("exemples/bonjour.kt") }
    var fileContent by remember {
        mutableStateOf("package exemple\n\nfun bonjour(): String = \"Bonjour depuis BOZER\"")
    }
    var pluginId by remember { mutableStateOf("accueil_bozer") }
    var pluginName by remember { mutableStateOf("Accueil BOZER") }
    var pluginTrigger by remember { mutableStateOf("bonjour bozer") }
    var pluginResponse by remember { mutableStateOf("Bonjour ! Je suis ton plugin BOZER.") }
    var pluginTestInput by remember { mutableStateOf("bonjour bozer") }
    var pluginTestResult by remember { mutableStateOf("") }
    var missions by remember { mutableStateOf(emptyList<BozerAgentMission>()) }
    var selectedMissionId by remember { mutableStateOf<Long?>(null) }
    var selectedMission by remember { mutableStateOf<BozerAgentMission?>(null) }
    var approvalSummary by remember { mutableStateOf("") }
    var steps by remember { mutableStateOf(emptyList<BozerAgentStep>()) }
    var installedPlugins by remember { mutableStateOf(emptyList<BozerPlugin>()) }
    var workspaceFiles by remember { mutableStateOf(emptyList<String>()) }
    var previewPath by remember { mutableStateOf<String?>(null) }
    var previewText by remember { mutableStateOf("") }
    var exportText by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("L'agent est prêt. Prépare une mission pour commencer.") }
    var working by remember { mutableStateOf(false) }
    var approvalDialog by remember { mutableStateOf(false) }

    suspend fun refresh(preferredId: Long? = selectedMissionId) {
        val missionSnapshot = withContext(Dispatchers.IO) { engine.recentMissions() }
        missions = missionSnapshot
        val selected = withContext(Dispatchers.IO) {
            preferredId?.let { engine.mission(it) } ?: missionSnapshot.firstOrNull()
        }
        selectedMission = selected
        selectedMissionId = selected?.id
        steps = if (selected == null) emptyList()
            else withContext(Dispatchers.IO) { engine.steps(selected.id) }
        approvalSummary = if (selected == null) ""
            else withContext(Dispatchers.IO) { engine.pendingApprovalSummary(selected.id).orEmpty() }
        installedPlugins = withContext(Dispatchers.IO) { engine.installedPlugins() }
        workspaceFiles = withContext(Dispatchers.IO) { engine.workspaceFiles() }
    }

    LaunchedEffect(engine) { refresh() }

    fun runMission(id: Long, approve: Boolean = false, retry: Boolean = false) {
        if (working) return
        scope.launch {
            working = true
            try {
                if (retry) withContext(Dispatchers.IO) { engine.retryFailedMission(id) }
                val result = withContext(Dispatchers.IO) { engine.runUntilPause(id, approve) }
                feedback = result.message
                refresh(id)
            } catch (error: Exception) {
                feedback = error.message ?: "La mission n'a pas pu démarrer."
            } finally {
                working = false
            }
        }
    }

    fun prepareRealityMission() {
        if (working) return
        val goal = realityGoal.trim()
        if (goal.length !in 12..1_200) {
            feedback = "Décris ton objectif en au moins 12 caractères."
            return
        }
        scope.launch {
            working = true
            try {
                val outcome = withContext(Dispatchers.IO) {
                    val id = engine.createRealityMission(goal)
                    id to engine.runUntilPause(id)
                }
                selectedMissionId = outcome.first
                realityGoal = ""
                feedback = outcome.second.message
                refresh(outcome.first)
            } catch (error: Exception) {
                feedback = error.message ?: "Impossible de préparer cette mission Mode Réalité."
            } finally {
                working = false
            }
        }
    }

    fun prepareFileMission() {
        if (working) return
        scope.launch {
            working = true
            try {
                val outcome = withContext(Dispatchers.IO) {
                    val id = engine.createFileMission(missionTitle, filePath, fileContent)
                    id to engine.runUntilPause(id)
                }
                selectedMissionId = outcome.first
                feedback = outcome.second.message
                refresh(outcome.first)
            } catch (error: Exception) {
                feedback = error.message ?: "Impossible de préparer la mission fichier."
            } finally {
                working = false
            }
        }
    }

    fun preparePluginMission() {
        if (working) return
        scope.launch {
            working = true
            try {
                val outcome = withContext(Dispatchers.IO) {
                    val id = engine.createPluginMission(
                        missionTitle, pluginId, pluginName, pluginTrigger, pluginResponse
                    )
                    id to engine.runUntilPause(id)
                }
                selectedMissionId = outcome.first
                feedback = outcome.second.message
                refresh(outcome.first)
            } catch (error: Exception) {
                feedback = error.message ?: "Impossible de préparer le plugin."
            } finally {
                working = false
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use {
                    it.write(exportText)
                } ?: throw IllegalStateException("Impossible d'écrire le fichier exporté.")
            }.onSuccess { feedback = "Fichier exporté vers l'emplacement choisi." }
                .onFailure { feedback = "Export impossible : " + (it.message ?: "erreur inconnue") }
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = AgentPearl) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.weight(1f), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    BozerLivingOrb(size = 27.dp, active = false)
                    Spacer(Modifier.width(9.dp))
                    Column {
                    Text("BOZER AGENT", color = AgentInk, fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                    Text("Missions, outils et plugins locaux", color = AgentMuted, fontSize = 12.sp)
                    }
                }
                TextButton(onClick = onClose) { Text("Fermer", color = AgentMuted) }
            }

            Surface(color = AgentWhite, shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, AgentLine, RoundedCornerShape(18.dp))) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Ce que l'agent sait faire maintenant", color = AgentInk, fontWeight = FontWeight.SemiBold)
                    Text(
                        "BOZER prépare une mission en étapes, vérifie les entrées, demande ton accord avant une écriture, exécute l'outil autorisé et contrôle le résultat. L'historique est conservé pour reprendre une mission interrompue.",
                        color = AgentMuted, fontSize = 12.sp, lineHeight = 17.sp
                    )
                    Text(
                        "Pas de terminal système, de script arbitraire, d'accès réseau de plugin ni d'installation silencieuse. Les plugins disponibles sont déclaratifs et utilisent l'adaptateur local template_reply.",
                        color = AgentMuted, fontSize = 11.sp, lineHeight = 16.sp
                    )
                }
            }

            Text("MODE RÉALITÉ · DONNE UN OBJECTIF", color = AgentInk, fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
            Text(
                "Décris le résultat que tu veux obtenir. BOZER prépare une mission persistante, vérifie son plan, puis te demande ton accord avant d'enregistrer le dossier local.",
                color = AgentMuted, fontSize = 12.sp, lineHeight = 17.sp
            )
            Text(
                "Accès gratuit : le plan et les opérations locales de cette version ne nécessitent ni abonnement ni API payante.",
                color = Color(0xFF285854), fontSize = 11.sp, lineHeight = 15.sp
            )
            OutlinedTextField(
                value = realityGoal,
                onValueChange = { realityGoal = it.take(1_200) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                label = { Text("Quel objectif veux-tu réaliser ?") },
                placeholder = { Text("Ex. Préparer le lancement de mon activité de vente de téléphones…") }
            )
            Button(
                onClick = ::prepareRealityMission,
                enabled = !working && realityGoal.trim().length >= 12,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF285854))
            ) { Text(if (working) "Préparation de la mission…" else "Lancer Mode Réalité", color = AgentWhite) }

            Text("1 · CRÉER UN FICHIER DE PROJET", color = AgentInk, fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
            OutlinedTextField(
                value = missionTitle, onValueChange = { missionTitle = it.take(100) },
                modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Nom de la mission") }
            )
            OutlinedTextField(
                value = filePath, onValueChange = { filePath = it.take(160) },
                modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Chemin dans l'espace BOZER") }
            )
            OutlinedTextField(
                value = fileContent, onValueChange = { fileContent = it },
                modifier = Modifier.fillMaxWidth(), minLines = 5,
                label = { Text("Contenu du fichier") }
            )
            Button(
                onClick = ::prepareFileMission,
                enabled = !working && filePath.isNotBlank() && fileContent.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF285854))
            ) { Text(if (working) "Mission en cours…" else "Préparer la mission fichier", color = AgentWhite) }

            Text("2 · CRÉER UN PLUGIN BOZER", color = AgentInk, fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
            OutlinedTextField(
                value = pluginId, onValueChange = { pluginId = it.take(40) },
                modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Identifiant (ex. accueil_bozer)") }
            )
            OutlinedTextField(
                value = pluginName, onValueChange = { pluginName = it.take(60) },
                modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Nom du plugin") }
            )
            OutlinedTextField(
                value = pluginTrigger, onValueChange = { pluginTrigger = it.take(80); pluginTestInput = it.take(80) },
                modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Phrase déclencheuse exacte") }
            )
            OutlinedTextField(
                value = pluginResponse, onValueChange = { pluginResponse = it.take(1000) },
                modifier = Modifier.fillMaxWidth(), minLines = 2, label = { Text("Réponse du plugin") }
            )
            Button(
                onClick = ::preparePluginMission,
                enabled = !working && pluginId.isNotBlank() && pluginName.isNotBlank() &&
                    pluginTrigger.isNotBlank() && pluginResponse.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE4EAEC), contentColor = AgentInk)
            ) { Text("Préparer l'installation du plugin") }

            Surface(color = AgentWhite, shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, AgentLine, RoundedCornerShape(18.dp))) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("3 · JOURNAL DES MISSIONS", color = AgentInk, fontWeight = FontWeight.SemiBold)
                    if (missions.isEmpty()) {
                        Text("Aucune mission enregistrée.", color = AgentMuted, fontSize = 12.sp)
                    } else {
                        missions.forEach { mission ->
                            TextButton(
                                onClick = {
                                    scope.launch { refresh(mission.id) }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text(mission.title, color = AgentInk, fontWeight = FontWeight.Medium)
                                    Text(statusLabel(mission.status) + " · " + mission.kind,
                                        color = AgentMuted, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                    selectedMission?.let { mission ->
                        Spacer(Modifier.height(4.dp))
                        Text("Mission sélectionnée : " + mission.title,
                            color = AgentInk, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(statusLabel(mission.status), color = AgentMuted, fontSize = 11.sp)
                        if (mission.lastError.isNotBlank()) {
                            Text(mission.lastError, color = Color(0xFF9B4B42), fontSize = 11.sp)
                        }
                        steps.forEach { step ->
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                    .background(AgentPearl, RoundedCornerShape(12.dp)).padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(step.position.toString() + ". " + step.label,
                                    color = AgentInk, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                Text(stepStatusLabel(step.status) +
                                    if (step.requiresApproval) " · confirmation requise" else "",
                                    color = AgentMuted, fontSize = 10.sp)
                                if (step.result.isNotBlank()) {
                                    Text(step.result, color = AgentMuted, fontSize = 10.sp, lineHeight = 14.sp)
                                }
                            }
                        }
                        when (mission.status) {
                            BozerAgentStore.STATUS_WAITING_APPROVAL -> Button(
                                onClick = { approvalDialog = true },
                                enabled = !working,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = AgentInk)
                            ) { Text("Approuver cette étape", color = AgentWhite) }
                            BozerAgentStore.STATUS_FAILED -> Button(
                                onClick = { runMission(mission.id, retry = true) },
                                enabled = !working,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = AgentInk)
                            ) { Text("Réessayer l'étape échouée", color = AgentWhite) }
                            BozerAgentStore.STATUS_READY, BozerAgentStore.STATUS_PAUSED -> Button(
                                onClick = { runMission(mission.id) },
                                enabled = !working,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = AgentInk)
                            ) { Text("Reprendre la mission", color = AgentWhite) }
                        }
                        if (mission.status == BozerAgentStore.STATUS_READY ||
                            mission.status == BozerAgentStore.STATUS_PAUSED ||
                            mission.status == BozerAgentStore.STATUS_WAITING_APPROVAL ||
                            mission.status == BozerAgentStore.STATUS_FAILED
                        ) {
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        val cancelled = withContext(Dispatchers.IO) {
                                            engine.cancelMission(mission.id)
                                        }
                                        feedback = if (cancelled) "Mission annulée. Aucune nouvelle étape ne sera exécutée."
                                            else "Cette mission ne peut plus être annulée."
                                        refresh(mission.id)
                                    }
                                },
                                enabled = !working,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Annuler la mission", color = AgentMuted) }
                        }
                    }
                    Text(feedback, color = AgentMuted, fontSize = 11.sp, lineHeight = 15.sp)
                }
            }

            Text("4 · ESPACE DE TRAVAIL PRIVÉ", color = AgentInk, fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
            if (workspaceFiles.isEmpty()) {
                Text("Les fichiers créés par l'agent apparaîtront ici.", color = AgentMuted, fontSize = 11.sp)
            } else {
                workspaceFiles.forEach { path ->
                    TextButton(
                        onClick = {
                            scope.launch {
                                runCatching {
                                    withContext(Dispatchers.IO) { engine.readWorkspaceText(path) }
                                }.onSuccess {
                                    previewPath = path
                                    previewText = it
                                }.onFailure {
                                    feedback = it.message ?: "Lecture impossible."
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(path, color = AgentInk) }
                }
            }
            if (previewPath != null) {
                Surface(color = AgentWhite, shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, AgentLine, RoundedCornerShape(16.dp))) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(previewPath.orEmpty(), color = AgentInk, fontWeight = FontWeight.SemiBold)
                        Text(previewText.take(6_000), color = AgentMuted, fontSize = 11.sp, lineHeight = 15.sp)
                        Button(onClick = {
                            exportText = previewText
                            exportLauncher.launch(previewPath!!.substringAfterLast('/'))
                        }, colors = ButtonDefaults.buttonColors(containerColor = AgentInk)) {
                            Text("Exporter ce fichier", color = AgentWhite)
                        }
                    }
                }
            }

            Text("5 · PLUGINS INSTALLÉS", color = AgentInk, fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
            if (installedPlugins.isEmpty()) {
                Text("Aucun plugin installé pour le moment.", color = AgentMuted, fontSize = 11.sp)
            } else {
                installedPlugins.forEach { plugin ->
                    Surface(color = AgentWhite, shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, AgentLine, RoundedCornerShape(14.dp))) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(plugin.name + " · v" + plugin.version, color = AgentInk, fontWeight = FontWeight.SemiBold)
                            Text(plugin.description, color = AgentMuted, fontSize = 11.sp)
                            Text("Déclencheur : " + plugin.triggers.joinToString(", "),
                                color = AgentMuted, fontSize = 10.sp)
                        }
                    }
                }
            }
            OutlinedTextField(
                value = pluginTestInput, onValueChange = { pluginTestInput = it.take(100) },
                modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Tester une phrase de plugin") }
            )
            Button(onClick = {
                scope.launch {
                    pluginTestResult = withContext(Dispatchers.IO) {
                        engine.plugins.replyFor(pluginTestInput)
                    } ?: "Aucun plugin ne correspond exactement à cette phrase."
                }
            }, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE4EAEC), contentColor = AgentInk)
            ) { Text("Tester les plugins installés") }
            if (pluginTestResult.isNotBlank()) {
                Text(pluginTestResult, color = AgentInk, fontSize = 12.sp)
            }

            Text(
                "Les missions s'exécutent quand BOZER est ouvert. Si Android arrête le processus, l'étape interrompue est remise en attente et peut être reprise manuellement. L'agent ne lance pas de travail nocturne invisible en arrière-plan.",
                color = AgentMuted, fontSize = 10.sp, lineHeight = 14.sp
            )
        }
    }

    if (approvalDialog) {
        AlertDialog(
            onDismissRequest = { approvalDialog = false },
            title = { Text("Autoriser cette action ?") },
            text = { Text(
                approvalSummary.ifBlank {
                    "BOZER effectuera uniquement l'écriture affichée dans l'étape sélectionnée. Les autres étapes sensibles demanderont leur propre confirmation."
                }
            ) },
            confirmButton = {
                TextButton(onClick = {
                    approvalDialog = false
                    selectedMissionId?.let { runMission(it, approve = true) }
                }) { Text("Autoriser", color = AgentInk) }
            },
            dismissButton = {
                TextButton(onClick = { approvalDialog = false }) { Text("Pas maintenant") }
            }
        )
    }
}

private fun statusLabel(status: String): String = when (status) {
    BozerAgentStore.STATUS_READY -> "Prête"
    BozerAgentStore.STATUS_RUNNING -> "En cours"
    BozerAgentStore.STATUS_WAITING_APPROVAL -> "En attente de confirmation"
    BozerAgentStore.STATUS_PAUSED -> "En pause · reprise possible"
    BozerAgentStore.STATUS_COMPLETED -> "Terminée"
    BozerAgentStore.STATUS_FAILED -> "Échec · réessai possible"
    BozerAgentStore.STATUS_CANCELLED -> "Annulée"
    else -> status
}

private fun stepStatusLabel(status: String): String = when (status) {
    BozerAgentStore.STEP_PENDING -> "En attente"
    BozerAgentStore.STEP_RUNNING -> "En cours"
    BozerAgentStore.STEP_WAITING_APPROVAL -> "Attente de ton accord"
    BozerAgentStore.STEP_COMPLETED -> "Terminée et vérifiée"
    BozerAgentStore.STEP_FAILED -> "Échec"
    else -> status
}
