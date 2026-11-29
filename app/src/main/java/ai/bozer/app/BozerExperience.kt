package ai.bozer.app

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

private val BozerInk = Color(0xFF1C3035)
private val BozerMuted = Color(0xFF71858A)
private val BozerPearl = Color(0xFFF4F7F4)
private val BozerSilver = Color(0xFFE1EEE9)
private val BozerLine = Color(0xFFD8E5E0)
private val BozerAccent = Color(0xFF4E9186)
private val BozerWhite = Color(0xFFFFFEFA)

/**
 * BOZER's Living Core experience: a prismatic, atmospheric conversation space
 * with a single fluid visual signature, clear controls and restrained motion.
 * The interface only presents actions that are connected to real app behavior.
 */
@Composable
internal fun BozerChatExperience(
    activity: MainActivity,
    repository: ChatRepository,
    modelManager: LocalModelManager,
    engine: LocalLlamaEngine,
    voiceOutput: BozerVoiceOutput
) {
    val messages = remember {
        mutableStateListOf<ChatMessage>().apply { addAll(repository.history()) }
    }
    var draft by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var modelReady by remember { mutableStateOf(false) }
    var modelBusy by remember { mutableStateOf(false) }
    var modelStatus by remember { mutableStateOf("Préparation du cerveau intégré…") }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var settingsOpen by remember { mutableStateOf(false) }
    var terminalOpen by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    var historyQuery by remember { mutableStateOf("") }
    var conversationRecords by remember { mutableStateOf(repository.conversations()) }
    var secretaryOpen by remember { mutableStateOf(false) }
    var documentsOpen by remember { mutableStateOf(false) }
    var businessOpen by remember { mutableStateOf(false) }
    var developerOpen by remember { mutableStateOf(false) }
    var agentOpen by remember { mutableStateOf(false) }
    var secretaryTasks by remember { mutableStateOf(repository.secretaryTasks()) }
    var memoryOpen by remember { mutableStateOf(false) }
    var memoryFacts by remember { mutableStateOf(repository.rememberedFacts()) }
    var actionRecords by remember { mutableStateOf(repository.actionHistory()) }
    var scheduledAlarms by remember { mutableStateOf(BozerAlarmStore.all(activity)) }
    var editingFact by remember { mutableStateOf<String?>(null) }
    var editedFact by remember { mutableStateOf("") }
    var confirmClearHistory by remember { mutableStateOf(false) }
    var confirmClearMemory by remember { mutableStateOf(false) }
    var pendingPhoneAction by remember { mutableStateOf<PhoneAction?>(null) }
    var plusMenuOpen by remember { mutableStateOf(false) }
    val preferences = remember { activity.getPreferences(Context.MODE_PRIVATE) }
    var voiceEnabled by remember { mutableStateOf(preferences.getBoolean("voice_enabled", true)) }
    var voiceStatus by remember { mutableStateOf(voiceOutput.statusDescription) }
    var voiceLicenseAccepted by remember {
        mutableStateOf(preferences.getBoolean("bozer_voice_license_accepted", false))
    }
    var voiceLicenseDialogOpen by remember { mutableStateOf(false) }
    var voiceLicenseFullOpen by remember { mutableStateOf(false) }
    var voiceLicenseText by remember { mutableStateOf("La licence complète sera fournie dans le paquet vocal BOZER.") }
    var pendingVoicePlayback by remember { mutableStateOf<Pair<String, Long?>?>(null) }
    var speakingMessageCreatedAt by remember { mutableStateOf<Long?>(null) }
    var speechStart by remember { mutableIntStateOf(0) }
    var speechLength by remember { mutableIntStateOf(0) }
    var floatingBubbleEnabled by remember {
        mutableStateOf(
            preferences.getBoolean("floating_bubble_enabled", false) &&
                activity.hasFloatingBubblePermission()
        )
    }
    var brainMode by remember {
        mutableStateOf(BrainMode.from(preferences.getString("brain_mode_v2", repository.brainMode.name)))
    }

    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val orchestrator = remember(repository, activity) {
        BozerOrchestrator(repository, reminderContext = activity.applicationContext)
    }
    val agentEngine = remember(activity) {
        BozerAgentEngine(activity.applicationContext)
    }
    var activeTaskPlan by remember { mutableStateOf<BozerTaskPlan?>(null) }

    DisposableEffect(voiceOutput) {
        voiceOutput.onStatusChanged = { status -> voiceStatus = status }
        voiceStatus = voiceOutput.statusDescription
        onDispose { voiceOutput.onStatusChanged = null }
    }

    DisposableEffect(agentEngine) {
        onDispose { agentEngine.close() }
    }

    LaunchedEffect(brainMode) {
        repository.brainMode = brainMode
        preferences.edit().putString("brain_mode_v2", brainMode.name).apply()
    }

    LaunchedEffect(settingsOpen) {
        if (settingsOpen) scheduledAlarms = BozerAlarmStore.all(activity)
    }

    fun prepareCommand(command: String) {
        draft = if (draft.isBlank()) command else draft.trimEnd() + " " + command
    }

    fun installAndLoad() {
        if (modelBusy || modelReady) return
        modelBusy = true
        modelStatus = "Préparation du cerveau intégré à l'APK…"
        scope.launch {
            try {
                var lastReportedPercent = -1
                val file = modelManager.installBundled { copied, total ->
                    val percent = if (total > 0L) ((copied * 100L) / total).toInt() else 0
                    if (percent != lastReportedPercent || copied == total) {
                        lastReportedPercent = percent
                        withContext(Dispatchers.Main) {
                            downloadProgress = if (total > 0L) copied.toFloat() / total else 0f
                            val currentMb = copied / (1024L * 1024L)
                            val totalMb = total / (1024L * 1024L)
                            modelStatus = "Préparation locale : " + currentMb + " / " + totalMb + " Mo"
                        }
                    }
                }
                modelStatus = "Cerveau intégré copié. Démarrage du moteur…"
                withContext(Dispatchers.IO) { engine.load(file.absolutePath) }
                modelReady = true
                modelStatus = "Cerveau BOZER prêt — fonctionnement local."
            } catch (error: Exception) {
                modelStatus = "Le cerveau intégré n'a pas démarré : " +
                    (error.message ?: "erreur inconnue")
            } finally {
                modelBusy = false
            }
        }
    }

    LaunchedEffect(Unit) {
        installAndLoad()
    }

    fun playVoiceNow(text: String, messageId: Long?) {
        speechStart = 0
        speechLength = 0
        val accepted = voiceOutput.speak(
            text,
            onStart = { speakingMessageCreatedAt = messageId },
            onRange = { start, length ->
                if (messageId != null && speakingMessageCreatedAt == messageId) {
                    speechStart = start
                    speechLength = length
                }
            },
            onDone = {
                if (speakingMessageCreatedAt == messageId) {
                    speakingMessageCreatedAt = null
                    speechStart = 0
                    speechLength = 0
                }
            },
            onError = {
                if (speakingMessageCreatedAt == messageId) {
                    speakingMessageCreatedAt = null
                    speechStart = 0
                    speechLength = 0
                }
            }
        )
        if (!accepted) speakingMessageCreatedAt = null
    }

    fun requestVoicePlayback(text: String, messageId: Long?) {
        if (!voiceLicenseAccepted) {
            pendingVoicePlayback = text to messageId
            voiceLicenseFullOpen = false
            voiceLicenseDialogOpen = true
        } else {
            playVoiceNow(text, messageId)
        }
    }

    fun loadVoiceLicenseText() {
        voiceLicenseText = try {
            activity.assets.open("bozer-voice/OPENRAIL-M-LICENSE.txt")
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            "Le texte intégral sera inclus lors de la préparation du paquet de voix hors ligne. " +
                "Le modèle vocal Supertonic 3 est soumis à la licence BigScience OpenRAIL-M."
        }
    }

    fun send() {
        val text = draft.trim()
        if (text.isEmpty() || sending) return
        draft = ""
        val conversationIdSnapshot = repository.currentConversationId()
        val userMessage = ChatMessage(role = "user", content = text)
        messages.add(userMessage)
        repository.save(userMessage, conversationIdSnapshot)

        // Snapshot both the conversation and its messages on the UI thread.
        // A later thread switch must never receive this request's reply.
        val historySnapshot = messages.toList()
        val intent = orchestrator.classify(text)
        activeTaskPlan = orchestrator.taskPlanner.plan(intent)
        if (intent is BozerIntent.AndroidAction) {
            pendingPhoneAction = intent.action
            return
        }

        sending = true
        scope.launch {
            try {
                val answer = withContext(Dispatchers.IO) {
                    if (intent is BozerIntent.RealityMission) {
                        // Mode Réalité stays free: ask only the selected local brain.
                        // The ONLINE mode deliberately skips remote inference for this feature.
                        val localPlan = if (repository.brainMode != BrainMode.ONLINE) {
                            runCatching {
                                repository.reply(
                                    listOf(
                                        ChatMessage(
                                            role = "user",
                                            content = buildString {
                                                appendLine("Tu es le planificateur local de BOZER.")
                                                appendLine("Propose un plan d'action concret en français, en 5 à 7 étapes courtes.")
                                                appendLine("Ne prétends pas avoir recherché sur Internet ni avoir exécuté une action.")
                                                appendLine("Réponds uniquement avec les étapes du plan.")
                                                appendLine("Objectif à organiser :")
                                                appendLine(intent.goal)
                                            }
                                        )
                                    )
                                )
                            }.getOrNull()?.takeIf {
                                it.isNotBlank() &&
                                    !it.startsWith("Le cerveau local n'est pas encore", ignoreCase = true) &&
                                    !it.startsWith("Le moteur n'a produit", ignoreCase = true)
                            }?.take(6_000)
                        } else null
                        val missionId = agentEngine.createRealityMission(intent.goal, localPlan)
                        val result = agentEngine.runUntilPause(missionId)
                        buildString {
                            append("J'ai préparé ta mission Mode Réalité n°")
                            append(missionId)
                            append(".\n")
                            append(result.message)
                            if (result.waitingForApproval) {
                                append("\n\nLe plan est prêt à être enregistré dans l'espace BOZER. Je n'ai encore rien écrit : confirme cette étape dans l'écran AGENT.")
                            } else if (result.status == BozerAgentStore.STATUS_FAILED) {
                                append("\nLa mission est conservée dans le journal pour diagnostic et reprise.")
                            }
                        }
                    } else {
                        agentEngine.plugins.replyFor(text) ?: orchestrator.respond(historySnapshot, intent)
                    }
                }
                if (intent is BozerIntent.RealityMission) {
                    agentOpen = true
                }
                val assistantMessage = ChatMessage(role = "assistant", content = answer)
                val saved = repository.save(assistantMessage, conversationIdSnapshot)
                val stillShowingOriginalThread =
                    repository.currentConversationId() == conversationIdSnapshot
                if (stillShowingOriginalThread) {
                    messages.add(assistantMessage)
                    if (!saved) {
                        // The answer remains visible; history diagnostics can report
                        // that it could not be persisted.
                    }
                    if (voiceEnabled) {
                        requestVoicePlayback(answer, assistantMessage.createdAt)
                    }
                } else {
                    conversationRecords = repository.conversations(historyQuery)
                }
                activeTaskPlan = null
            } catch (error: Exception) {
                activeTaskPlan = null
                val failure = ChatMessage(
                    role = "assistant",
                    content = "Je n'ai pas pu terminer cette réponse : " +
                        (error.message ?: "une erreur inattendue est survenue") +
                        ". Tu peux réessayer."
                )
                if (repository.currentConversationId() == conversationIdSnapshot) {
                    messages.add(failure)
                }
                try {
                    repository.save(failure, conversationIdSnapshot)
                } catch (_: Exception) {
                    // The original conversation may have been deleted while processing.
                }
            } finally {
                sending = false
                if (messages.isNotEmpty() &&
                    repository.currentConversationId() == conversationIdSnapshot
                ) {
                    listState.animateScrollToItem(messages.lastIndex)
                }
            }
        }
    }

    fun cancelPendingPhoneAction() {
        if (pendingPhoneAction != null) {
            val cancelled = pendingPhoneAction!!
            repository.recordAction(
                ActionLogEntry(
                    actionType = PhoneActionExecutor.actionType(cancelled),
                    summary = PhoneActionExecutor.actionSummary(cancelled),
                    status = "ANNULÉE",
                    detail = "Confirmation refusée. Aucune action Android n'a été lancée."
                )
            )
            actionRecords = repository.actionHistory()
            val status = ChatMessage(role = "assistant", content = "Action annulée. Rien n'a été lancé.")
            messages.add(status)
            repository.save(status)
            pendingPhoneAction = null
            activeTaskPlan = null
        }
    }

    MaterialTheme(
        colorScheme = androidx.compose.material3.lightColorScheme(
            primary = BozerAccent,
            onPrimary = Color.White,
            background = BozerPearl,
            surface = BozerWhite,
            onSurface = BozerInk
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = BozerPearl) {
            Box(Modifier.fillMaxSize()) {
                BozerLivingBackdrop(Modifier.matchParentSize())
                Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
                    BozerTopBar(
                        showBrand = messages.isEmpty(),
                        voiceEnabled = voiceEnabled,
                        onSettings = { settingsOpen = true },
                        onTerminal = { terminalOpen = true },
                        onHistory = {
                            historyQuery = ""
                            conversationRecords = repository.conversations()
                            historyOpen = true
                        },
                        onNewConversation = {
                            repository.createConversation()
                            messages.clear()
                            draft = ""
                            historyOpen = false
                            speakingMessageCreatedAt = null
                            voiceOutput.stop()
                        },
                        onVoiceToggle = {
                            voiceEnabled = !voiceEnabled
                            preferences.edit().putBoolean("voice_enabled", voiceEnabled).apply()
                            if (!voiceEnabled) voiceOutput.stop()
                        }
                    )

                    if (modelBusy || !modelReady) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                modelStatus,
                                color = BozerMuted,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (modelBusy) {
                                LinearProgressIndicator(
                                    progress = { downloadProgress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(2.dp),
                                    color = BozerAccent,
                                    trackColor = BozerSilver
                                )
                            }
                        }
                    }

                    if (messages.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            BozerWelcome()
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            state = listState,
                            contentPadding = PaddingValues(top = 18.dp, bottom = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            items(messages) { message ->
                                val isCurrentSpeech = message.role == "assistant" &&
                                    message.createdAt == speakingMessageCreatedAt
                                BozerMessage(
                                    message,
                                    highlightedStart = if (isCurrentSpeech) speechStart else null,
                                    highlightedLength = if (isCurrentSpeech) speechLength else 0,
                                    speaking = isCurrentSpeech
                                )
                            }
                            if (sending) {
                                item {
                                    Row(
                                        modifier = Modifier.padding(start = 4.dp, top = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        BozerOrb(size = 28.dp, active = true)
                                        Spacer(Modifier.width(10.dp))
                                        Text("BOZER réfléchit…", color = BozerMuted, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    // A small independent gesture handle keeps the double-tap
                    // target at the bottom without intercepting text-field or mic taps.
                    Box(
                        modifier = Modifier.fillMaxWidth().height(15.dp).pointerInput(Unit) {
                            detectTapGestures(onDoubleTap = { terminalOpen = true })
                        },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier.width(30.dp).height(3.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFD7E0E3))
                        )
                    }
                    BozerComposer(
                        draft = draft,
                        sending = sending,
                        onDraftChange = { draft = it },
                        onSend = { send() },
                        onMic = {
                            activity.startVoiceInput { spoken ->
                                draft = if (draft.isBlank()) spoken else draft.trimEnd() + " " + spoken
                            }
                        },
                        onPlus = { terminalOpen = true },
                        plusMenuOpen = false,
                        onDismissPlus = { terminalOpen = false },
                        onNewConversation = {
                            terminalOpen = false
                            confirmClearHistory = true
                        },
                        onMemory = {
                            terminalOpen = false
                            memoryFacts = repository.rememberedFacts()
                            memoryOpen = true
                        },
                        onSearch = {
                            terminalOpen = false
                            prepareCommand("Recherche sur Internet : ")
                        },
                        onPhone = {
                            terminalOpen = false
                            prepareCommand("Aide-moi à contrôler mon téléphone : ")
                        },
                        onAlarm = {
                            terminalOpen = false
                            prepareCommand("Crée un réveil à ")
                        }
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = terminalOpen,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(240)) +
                androidx.compose.animation.scaleIn(initialScale = 0.985f, animationSpec = androidx.compose.animation.core.tween(240)) +
                slideInVertically(initialOffsetY = { it / 28 }, animationSpec = androidx.compose.animation.core.tween(260)),
            exit = androidx.compose.animation.fadeOut(animationSpec = androidx.compose.animation.core.tween(150)) +
                androidx.compose.animation.scaleOut(targetScale = 0.99f, animationSpec = androidx.compose.animation.core.tween(150))
        ) {
            BozerTerminalSheet(
                onDismiss = { terminalOpen = false },
                onCommand = { command ->
                    draft = command
                    terminalOpen = false
                },
                onSecretary = {
                    terminalOpen = false
                    secretaryTasks = repository.secretaryTasks()
                    secretaryOpen = true
                },
                onDocuments = {
                    terminalOpen = false
                    documentsOpen = true
                },
                onBusiness = {
                    terminalOpen = false
                    businessOpen = true
                },
                onDeveloper = {
                    terminalOpen = false
                    developerOpen = true
                },
                onAgent = {
                    terminalOpen = false
                    agentOpen = true
                },
                onMemory = {
                    terminalOpen = false
                    memoryFacts = repository.rememberedFacts()
                    memoryOpen = true
                }
            )
        }

        AnimatedVisibility(
            visible = documentsOpen,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(240)) +
                androidx.compose.animation.scaleIn(initialScale = 0.985f, animationSpec = androidx.compose.animation.core.tween(240)) +
                slideInVertically(initialOffsetY = { it / 28 }, animationSpec = androidx.compose.animation.core.tween(260)),
            exit = androidx.compose.animation.fadeOut(animationSpec = androidx.compose.animation.core.tween(150)) +
                androidx.compose.animation.scaleOut(targetScale = 0.99f, animationSpec = androidx.compose.animation.core.tween(150))
        ) {
            BozerDocumentsScreen(onClose = { documentsOpen = false })
        }

        AnimatedVisibility(
            visible = businessOpen,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(240)) +
                androidx.compose.animation.scaleIn(initialScale = 0.985f, animationSpec = androidx.compose.animation.core.tween(240)) +
                slideInVertically(initialOffsetY = { it / 28 }, animationSpec = androidx.compose.animation.core.tween(260)),
            exit = androidx.compose.animation.fadeOut(animationSpec = androidx.compose.animation.core.tween(150)) +
                androidx.compose.animation.scaleOut(targetScale = 0.99f, animationSpec = androidx.compose.animation.core.tween(150))
        ) {
            BozerBusinessScreen(onClose = { businessOpen = false })
        }

        AnimatedVisibility(
            visible = developerOpen,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(240)) +
                androidx.compose.animation.scaleIn(initialScale = 0.985f, animationSpec = androidx.compose.animation.core.tween(240)) +
                slideInVertically(initialOffsetY = { it / 28 }, animationSpec = androidx.compose.animation.core.tween(260)),
            exit = androidx.compose.animation.fadeOut(animationSpec = androidx.compose.animation.core.tween(150)) +
                androidx.compose.animation.scaleOut(targetScale = 0.99f, animationSpec = androidx.compose.animation.core.tween(150))
        ) {
            BozerDeveloperScreen(onClose = { developerOpen = false })
        }

        AnimatedVisibility(
            visible = agentOpen,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(240)) +
                androidx.compose.animation.scaleIn(initialScale = 0.985f, animationSpec = androidx.compose.animation.core.tween(240)) +
                slideInVertically(initialOffsetY = { it / 28 }, animationSpec = androidx.compose.animation.core.tween(260)),
            exit = androidx.compose.animation.fadeOut(animationSpec = androidx.compose.animation.core.tween(150)) +
                androidx.compose.animation.scaleOut(targetScale = 0.99f, animationSpec = androidx.compose.animation.core.tween(150))
        ) {
            BozerAgentScreen(engine = agentEngine, onClose = { agentOpen = false })
        }

        AnimatedVisibility(
            visible = historyOpen,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(240)) +
                androidx.compose.animation.scaleIn(initialScale = 0.985f, animationSpec = androidx.compose.animation.core.tween(240)) +
                slideInVertically(initialOffsetY = { it / 28 }, animationSpec = androidx.compose.animation.core.tween(260)),
            exit = androidx.compose.animation.fadeOut(animationSpec = androidx.compose.animation.core.tween(150)) +
                androidx.compose.animation.scaleOut(targetScale = 0.99f, animationSpec = androidx.compose.animation.core.tween(150))
        ) {
            BozerConversationHistoryScreen(
                conversations = conversationRecords,
                onSearch = { query ->
                    historyQuery = query
                    conversationRecords = repository.conversations(query)
                },
                onOpen = { conversation ->
                    if (repository.switchConversation(conversation.id)) {
                        messages.clear()
                        messages.addAll(repository.history())
                        draft = ""
                        historyOpen = false
                        speakingMessageCreatedAt = null
                        voiceOutput.stop()
                        if (messages.isNotEmpty()) {
                            scope.launch { listState.animateScrollToItem(messages.lastIndex) }
                        }
                    }
                },
                onDelete = { conversation ->
                    val wasActive = repository.currentConversationId() == conversation.id
                    if (repository.deleteConversation(conversation.id)) {
                        conversationRecords = repository.conversations(historyQuery)
                        if (wasActive) {
                            messages.clear()
                            messages.addAll(repository.history())
                            draft = ""
                            speakingMessageCreatedAt = null
                            voiceOutput.stop()
                        }
                    }
                },
                onNewConversation = {
                    repository.createConversation()
                    messages.clear()
                    draft = ""
                    historyOpen = false
                    speakingMessageCreatedAt = null
                    voiceOutput.stop()
                },
                onClose = { historyOpen = false }
            )
        }

        AnimatedVisibility(
            visible = secretaryOpen,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(240)) +
                androidx.compose.animation.scaleIn(initialScale = 0.985f, animationSpec = androidx.compose.animation.core.tween(240)) +
                slideInVertically(initialOffsetY = { it / 28 }, animationSpec = androidx.compose.animation.core.tween(260)),
            exit = androidx.compose.animation.fadeOut(animationSpec = androidx.compose.animation.core.tween(150)) +
                androidx.compose.animation.scaleOut(targetScale = 0.99f, animationSpec = androidx.compose.animation.core.tween(150))
        ) {
            BozerSecretaryScreen(
                tasks = secretaryTasks,
                onAdd = { title ->
                    val id = repository.addSecretaryTask(title)
                    if (id > 0L) secretaryTasks = repository.secretaryTasks()
                },
                onToggle = { task, completed ->
                    val updated = repository.setSecretaryTaskCompleted(task.id, completed)
                    if (updated && completed) {
                        BozerAlarmScheduler.cancelSecretaryReminder(activity, task.id)
                        repository.updateSecretaryTaskDueAt(task.id, null)
                    }
                    secretaryTasks = repository.secretaryTasks()
                },
                onDelete = { task ->
                    BozerAlarmScheduler.cancelSecretaryReminder(activity, task.id)
                    repository.deleteSecretaryTask(task.id)
                    secretaryTasks = repository.secretaryTasks()
                },
                onSetReminder = { task, triggerAtMillis ->
                    val result = BozerAlarmScheduler.scheduleSecretaryReminder(
                        activity, task, triggerAtMillis
                    )
                    when (result.state) {
                        AlarmScheduleState.SCHEDULED -> {
                            if (repository.updateSecretaryTaskDueAt(task.id, triggerAtMillis)) {
                                secretaryTasks = repository.secretaryTasks()
                                repository.recordAction(
                                    ActionLogEntry(
                                        actionType = "SECRETARY_RAPPEL",
                                        summary = "Rappel programmé pour une tâche SECRETARY",
                                        status = "PROGRAMMÉ",
                                        detail = result.message,
                                        createdAt = System.currentTimeMillis()
                                    )
                                )
                                actionRecords = repository.actionHistory()
                                android.widget.Toast.makeText(
                                    activity, result.message, android.widget.Toast.LENGTH_LONG
                                ).show()
                            } else {
                                BozerAlarmScheduler.cancelSecretaryReminder(activity, task.id)
                                android.widget.Toast.makeText(
                                    activity,
                                    "Le rappel Android a été annulé car l'échéance n'a pas pu être enregistrée.",
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                        AlarmScheduleState.NEED_EXACT_ALARM_PERMISSION -> {
                            BozerAlarmScheduler.openExactAlarmSettings(activity)
                            android.widget.Toast.makeText(activity, result.message, android.widget.Toast.LENGTH_LONG).show()
                        }
                        AlarmScheduleState.NEED_NOTIFICATION_PERMISSION -> {
                            BozerAlarmScheduler.openNotificationSettings(activity)
                            android.widget.Toast.makeText(activity, result.message, android.widget.Toast.LENGTH_LONG).show()
                        }
                        AlarmScheduleState.FAILED -> {
                            android.widget.Toast.makeText(activity, result.message, android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                },
                onCancelReminder = { task ->
                    BozerAlarmScheduler.cancelSecretaryReminder(activity, task.id)
                    repository.updateSecretaryTaskDueAt(task.id, null)
                    secretaryTasks = repository.secretaryTasks()
                },
                onClose = { secretaryOpen = false }
            )
        }

        AnimatedVisibility(
            visible = settingsOpen,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(240)) +
                androidx.compose.animation.scaleIn(initialScale = 0.985f, animationSpec = androidx.compose.animation.core.tween(240)) +
                slideInVertically(initialOffsetY = { it / 28 }, animationSpec = androidx.compose.animation.core.tween(260)),
            exit = androidx.compose.animation.fadeOut(animationSpec = androidx.compose.animation.core.tween(150)) +
                androidx.compose.animation.scaleOut(targetScale = 0.99f, animationSpec = androidx.compose.animation.core.tween(150))
        ) {
            BozerSettingsScreen(
                brainMode = brainMode,
                onBrainModeChange = { brainMode = it },
                remoteConfigured = repository.remoteConfigured,
                modelStatus = modelStatus,
                modelBusy = modelBusy,
                modelReady = modelReady,
                modelProgress = downloadProgress,
                onRetryModel = { installAndLoad() },
                voiceEnabled = voiceEnabled,
                onVoiceEnabledChange = { enabled ->
                    voiceEnabled = enabled
                    preferences.edit().putBoolean("voice_enabled", enabled).apply()
                    if (!enabled) voiceOutput.stop()
                },
                ttsAvailable = voiceOutput.isReady(),
                voiceStatus = voiceStatus,
                offlineSpeechStatus = activity.offlineSpeechStatus(),
                onPreviewVoice = {
                    requestVoicePlayback(
                        "Bonjour. Je suis BOZER. Je suis prêt à t'aider, même sans connexion Internet.",
                        null
                    )
                },
                voiceLicenseAccepted = voiceLicenseAccepted,
                onShowVoiceLicense = {
                    voiceLicenseFullOpen = false
                    voiceLicenseDialogOpen = true
                    loadVoiceLicenseText()
                },
                microphoneGranted = activity.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED,
                exactAlarmsAllowed = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S ||
                    activity.getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms(),
                notificationsAllowed = activity.getSystemService(android.app.NotificationManager::class.java)
                    .areNotificationsEnabled(),
                floatingBubbleEnabled = floatingBubbleEnabled,
                overlayPermissionGranted = activity.hasFloatingBubblePermission(),
                onFloatingBubbleChange = { enabled ->
                    activity.setFloatingBubbleEnabled(enabled) { active ->
                        floatingBubbleEnabled = active
                    }
                },
                rememberedCount = repository.rememberedFacts().size,
                actionRecords = actionRecords,
                scheduledAlarms = scheduledAlarms,
                onCancelAlarm = { alarm ->
                    BozerAlarmScheduler.secretaryTaskIdForAlarm(alarm)?.let { taskId ->
                        repository.updateSecretaryTaskDueAt(taskId, null)
                    }
                    BozerAlarmScheduler.cancel(activity, alarm)
                    scheduledAlarms = BozerAlarmStore.all(activity)
                    secretaryTasks = repository.secretaryTasks()
                },
                onManageMemory = {
                    memoryFacts = repository.rememberedFacts()
                    settingsOpen = false
                    memoryOpen = true
                },
                onClearHistory = {
                    settingsOpen = false
                    confirmClearHistory = true
                },
                onClearMemory = {
                    settingsOpen = false
                    confirmClearMemory = true
                },
                onClearActionHistory = {
                    repository.clearActionHistory()
                    actionRecords = emptyList()
                },
                onClose = { settingsOpen = false }
            )
        }

        if (voiceLicenseDialogOpen) {
            AlertDialog(
                onDismissRequest = {
                    voiceLicenseDialogOpen = false
                    voiceLicenseFullOpen = false
                },
                containerColor = BozerWhite,
                title = {
                    Text(
                        if (voiceLicenseFullOpen) "Licence OpenRAIL-M"
                        else "Conditions de la voix BOZER",
                        color = BozerInk,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                text = {
                    if (voiceLicenseFullOpen) {
                        Column(
                            Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(voiceLicenseText, color = BozerMuted, fontSize = 11.sp, lineHeight = 15.sp)
                        }
                    } else {
                        Column(
                            Modifier.heightIn(max = 370.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            Text(
                                "La voix masculine BOZER utilise le modèle neuronal Supertonic 3. La synthèse est exécutée sur le téléphone, sans envoyer ton texte à un service vocal.",
                                color = BozerInk,
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            )
                            Text(
                                "Les poids du modèle sont soumis à la licence BigScience OpenRAIL-M. Elle interdit notamment les usages illégaux, le harcèlement ou la diffamation, l'usurpation d'identité sans consentement, la diffusion de fausses informations destinées à nuire, la discrimination et certaines décisions automatisées nuisibles.",
                                color = BozerMuted,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                            Text(
                                "La voix est générée par une intelligence artificielle. Ne la présente pas comme l'enregistrement réel d'une personne. Le texte intégral de la licence est fourni avec le modèle.",
                                color = BozerMuted,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                            Text(
                                "En appuyant sur « Accepter et activer », tu confirmes accepter l'intégralité de la licence OpenRAIL-M, y compris son annexe A et ses restrictions d'utilisation.",
                                color = BozerInk,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.Medium
                            )
                            TextButton(onClick = {
                                loadVoiceLicenseText()
                                voiceLicenseFullOpen = true
                            }) {
                                Text("Lire la licence complète", color = BozerAccent)
                            }
                        }
                    }
                },
                confirmButton = {
                    if (voiceLicenseFullOpen) {
                        TextButton(onClick = { voiceLicenseFullOpen = false }) {
                            Text("Retour", color = BozerInk)
                        }
                    } else if (voiceLicenseAccepted) {
                        TextButton(onClick = { voiceLicenseDialogOpen = false }) {
                            Text("Fermer", color = BozerInk)
                        }
                    } else {
                        TextButton(onClick = {
                            voiceLicenseAccepted = true
                            preferences.edit().putBoolean("bozer_voice_license_accepted", true).apply()
                            voiceOutput.acceptLicenseAndInitialize()
                            voiceLicenseDialogOpen = false
                            val pending = pendingVoicePlayback
                            pendingVoicePlayback = null
                            if (pending != null) playVoiceNow(pending.first, pending.second)
                        }) {
                            Text("Accepter et activer", color = BozerInk)
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        if (voiceLicenseFullOpen) {
                            voiceLicenseFullOpen = false
                        } else {
                            voiceLicenseDialogOpen = false
                            pendingVoicePlayback = null
                        }
                    }) {
                        Text(if (voiceLicenseFullOpen) "Fermer" else "Refuser", color = BozerMuted)
                    }
                }
            )
        }

        AnimatedVisibility(
            visible = memoryOpen,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(240)) +
                androidx.compose.animation.scaleIn(initialScale = 0.985f, animationSpec = androidx.compose.animation.core.tween(240)) +
                slideInVertically(initialOffsetY = { it / 28 }, animationSpec = androidx.compose.animation.core.tween(260)),
            exit = androidx.compose.animation.fadeOut(animationSpec = androidx.compose.animation.core.tween(150)) +
                androidx.compose.animation.scaleOut(targetScale = 0.99f, animationSpec = androidx.compose.animation.core.tween(150))
        ) {
            AlertDialog(
                onDismissRequest = { memoryOpen = false },
                containerColor = BozerWhite,
                title = { Text("Mémoire de BOZER", color = BozerInk, fontWeight = FontWeight.SemiBold) },
                text = {
                    if (memoryFacts.isEmpty()) {
                        Text("Aucun souvenir enregistré pour le moment.", color = BozerMuted)
                    } else {
                        Column(
                            Modifier.heightIn(max = 330.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            memoryFacts.forEach { fact ->
                                Column {
                                    Text(fact, color = BozerInk, fontSize = 13.sp, lineHeight = 18.sp)
                                    Row {
                                        TextButton(onClick = {
                                            editingFact = fact
                                            editedFact = fact
                                            memoryOpen = false
                                        }) { Text("Modifier", color = BozerAccent) }
                                        TextButton(onClick = {
                                            repository.forgetRememberedFact(fact)
                                            memoryFacts = repository.rememberedFacts()
                                        }) { Text("Oublier", color = Color(0xFF8A5555)) }
                                    }
                                }
                                Divider(color = BozerLine)
                            }
                        }
                    }
                },
                confirmButton = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            clipboard.setPrimaryClip(
                                android.content.ClipData.newPlainText(
                                    "Export mémoire BOZER",
                                    repository.exportMemoryJson()
                                )
                            )
                            android.widget.Toast.makeText(
                                activity,
                                "Export JSON copié dans le presse-papiers.",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }) { Text("Exporter JSON", color = BozerAccent) }
                        TextButton(onClick = { memoryOpen = false }) { Text("Fermer", color = BozerInk) }
                    }
                }
            )
        }

        if (editingFact != null) {
            AlertDialog(
                onDismissRequest = { editingFact = null },
                containerColor = BozerWhite,
                title = { Text("Modifier un souvenir", color = BozerInk, fontWeight = FontWeight.SemiBold) },
                text = {
                    OutlinedTextField(
                        value = editedFact,
                        onValueChange = { editedFact = it },
                        label = { Text("Information corrigée") },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 4
                    )
                },
                confirmButton = {
                    TextButton(
                        enabled = editedFact.isNotBlank(),
                        onClick = {
                            val oldFact = editingFact
                            if (oldFact != null && repository.updateRememberedFact(oldFact, editedFact)) {
                                memoryFacts = repository.rememberedFacts()
                            }
                            editingFact = null
                            memoryOpen = true
                        }
                    ) { Text("Enregistrer", color = BozerInk) }
                },
                dismissButton = {
                    TextButton(onClick = {
                        editingFact = null
                        memoryOpen = true
                    }) { Text("Annuler", color = BozerMuted) }
                }
            )
        }

        if (confirmClearHistory) {
            AlertDialog(
                onDismissRequest = { confirmClearHistory = false },
                containerColor = BozerWhite,
                title = { Text("Effacer l'historique ?", color = BozerInk) },
                text = {
                    Text(
                        "Les messages de cette conversation seront supprimés. Les souvenirs explicites seront conservés.",
                        color = BozerMuted
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        repository.clearHistory()
                        messages.clear()
                        confirmClearHistory = false
                    }) { Text("Effacer", color = Color(0xFF8A5555)) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmClearHistory = false }) { Text("Annuler", color = BozerInk) }
                }
            )
        }

        if (confirmClearMemory) {
            AlertDialog(
                onDismissRequest = { confirmClearMemory = false },
                containerColor = BozerWhite,
                title = { Text("Effacer la mémoire ?", color = BozerInk) },
                text = {
                    Text(
                        "Tous les souvenirs explicitement enregistrés sur ce téléphone seront supprimés. L'historique restera intact.",
                        color = BozerMuted
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        repository.clearMemory()
                        memoryFacts = emptyList()
                        confirmClearMemory = false
                    }) { Text("Effacer", color = Color(0xFF8A5555)) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmClearMemory = false }) { Text("Annuler", color = BozerInk) }
                }
            )
        }

        pendingPhoneAction?.let { action ->
            AlertDialog(
                onDismissRequest = { cancelPendingPhoneAction() },
                containerColor = BozerWhite,
                title = { Text(PhoneActionPlanner.confirmationTitle(action), color = BozerInk) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(PhoneActionPlanner.confirmationDescription(action), color = BozerMuted)
                        activeTaskPlan?.steps?.forEach { step ->
                            Text(
                                "${step.order}. ${step.label}",
                                color = BozerMuted,
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val result = PhoneActionExecutor.execute(activity, action, confirmed = true)
                        repository.recordAction(
                            ActionLogEntry(
                                actionType = PhoneActionExecutor.actionType(action),
                                summary = PhoneActionExecutor.actionSummary(action),
                                status = PhoneActionExecutor.resultStatus(action, result),
                                detail = result.message
                            )
                        )
                        actionRecords = repository.actionHistory()
                        if (action is PhoneAction.SetAlarm && result.launched) {
                            scheduledAlarms = BozerAlarmStore.all(activity)
                        }
                        val status = ChatMessage(role = "assistant", content = result.message)
                        messages.add(status)
                        repository.save(status)
                        if (!result.retryable) {
                            pendingPhoneAction = null
                            activeTaskPlan = null
                        }
                    }) { Text("Confirmer / réessayer", color = BozerInk) }
                },
                dismissButton = {
                    TextButton(onClick = { cancelPendingPhoneAction() }) { Text("Annuler", color = BozerMuted) }
                }
            )
        }
    }
}

@Composable
private fun BozerTopBar(
    showBrand: Boolean,
    voiceEnabled: Boolean,
    onSettings: () -> Unit,
    onTerminal: () -> Unit,
    onHistory: () -> Unit,
    onNewConversation: () -> Unit,
    onVoiceToggle: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            BozerRoundButton(
                kind = "menu",
                onClick = { menuOpen = true },
                modifier = Modifier.testTag("bozer_settings"),
                contentLabel = "Ouvrir le menu BOZER"
            )
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("Historique des conversations") },
                    onClick = { menuOpen = false; onHistory() }
                )
                DropdownMenuItem(
                    text = { Text("Terminal BOZER") },
                    onClick = { menuOpen = false; onTerminal() }
                )
                DropdownMenuItem(
                    text = { Text("Nouvelle conversation") },
                    onClick = { menuOpen = false; onNewConversation() }
                )
                DropdownMenuItem(
                    text = { Text("Réglages") },
                    onClick = { menuOpen = false; onSettings() }
                )
            }
        }
        Spacer(Modifier.weight(1f))
        androidx.compose.animation.AnimatedContent(
            targetState = showBrand,
            label = "bozer-brand-transition"
        ) { brand ->
            if (brand) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BozerOrb(size = 30.dp, active = false)
                    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                        Text(
                            "BOZER",
                            color = BozerInk,
                            fontSize = 16.sp,
                            letterSpacing = 3.2.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "INTELLIGENCE EN MOUVEMENT",
                            color = BozerMuted,
                            fontSize = 7.sp,
                            letterSpacing = 1.15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Conversation", color = BozerInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("ESPACE VIVANT", color = BozerMuted, fontSize = 7.sp, letterSpacing = 1.4.sp)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        BozerRoundButton(
            kind = if (voiceEnabled) "sound" else "mute",
            active = voiceEnabled,
            onClick = onVoiceToggle,
            modifier = Modifier.testTag("bozer_voice_toggle"),
            contentLabel = if (voiceEnabled) "Désactiver la voix" else "Activer la voix"
        )
    }
}

@Composable
private fun BozerWelcome() {
    Column(
        modifier = Modifier.fillMaxSize().padding(top = 8.dp, bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            "UN NOUVEAU TYPE DE PRÉSENCE",
            color = Color(0xFF698F87),
            fontSize = 9.sp,
            letterSpacing = 2.15.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(18.dp))
        BozerOrb(size = 184.dp, active = false)
        Spacer(Modifier.height(20.dp))
        Text(
            "L'intention\nprend vie.",
            modifier = Modifier.testTag("bozer_welcome"),
            color = BozerInk,
            fontSize = 34.sp,
            lineHeight = 39.sp,
            fontWeight = FontWeight.Medium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(Modifier.height(9.dp))
        Text(
            "Une idée, une question, une mission.\nCommence simplement.",
            color = BozerMuted,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(Modifier.height(22.dp))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.64f))
                .border(1.dp, Color.White.copy(alpha = 0.92f), RoundedCornerShape(50))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(Modifier.size(5.dp).clip(CircleShape).background(Color(0xFF62A99A)))
            Text(
                "COMPRENDRE  ·  CRÉER  ·  AGIR",
                color = Color(0xFF637D7A),
                fontSize = 8.sp,
                letterSpacing = 1.15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun BozerMessage(
    message: ChatMessage,
    highlightedStart: Int? = null,
    highlightedLength: Int = 0,
    speaking: Boolean = false
) {
    val isUser = message.role == "user"
    val styledMessage = remember(message.content, highlightedStart, highlightedLength) {
        androidx.compose.ui.text.buildAnnotatedString {
            append(message.content)
            val start = highlightedStart ?: return@buildAnnotatedString
            val end = (start + highlightedLength).coerceAtMost(message.content.length)
            if (start >= 0 && end > start) {
                addStyle(
                    androidx.compose.ui.text.SpanStyle(
                        background = Color(0xFFBFE6D8),
                        color = Color(0xFF183B38),
                        fontWeight = FontWeight.SemiBold
                    ),
                    start,
                    end
                )
            }
        }
    }
    AnimatedVisibility(
        visible = true,
        enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(360)) +
            slideInVertically(
                initialOffsetY = { it / 14 },
                animationSpec = androidx.compose.animation.core.spring(
                    dampingRatio = 0.78f,
                    stiffness = 360f
                )
            ) +
            androidx.compose.animation.scaleIn(
                initialScale = 0.985f,
                animationSpec = androidx.compose.animation.core.tween(300)
            )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Bottom
        ) {
            if (!isUser) {
                BozerOrb(size = 29.dp, active = speaking)
                Spacer(Modifier.width(10.dp))
            }
            Box(
                modifier = Modifier.widthIn(max = 318.dp)
                    .then(
                        if (isUser) {
                            Modifier
                                .shadow(8.dp, RoundedCornerShape(23.dp, 23.dp, 7.dp, 23.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF234A4A), Color(0xFF315F5A), Color(0xFF3A6565))
                                    ),
                                    RoundedCornerShape(23.dp, 23.dp, 7.dp, 23.dp)
                                )
                                .border(
                                    1.dp,
                                    Color.White.copy(alpha = 0.30f),
                                    RoundedCornerShape(23.dp, 23.dp, 7.dp, 23.dp)
                                )
                        } else {
                            Modifier
                                .background(
                                    if (speaking) Color.White.copy(alpha = 0.78f)
                                    else Color.White.copy(alpha = 0.42f),
                                    RoundedCornerShape(8.dp, 22.dp, 22.dp, 22.dp)
                                )
                                .border(
                                    1.dp,
                                    Color.White.copy(alpha = if (speaking) 0.98f else 0.64f),
                                    RoundedCornerShape(8.dp, 22.dp, 22.dp, 22.dp)
                                )
                        }
                    )
                    .padding(horizontal = 16.dp, vertical = 13.dp)
            ) {
                Text(
                    styledMessage,
                    color = if (isUser) Color.White else BozerInk,
                    fontSize = 15.sp,
                    lineHeight = 23.sp
                )
            }
        }
    }
}

@Composable
private fun BozerComposer(
    draft: String,
    sending: Boolean,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onMic: () -> Unit,
    onPlus: () -> Unit,
    plusMenuOpen: Boolean,
    onDismissPlus: () -> Unit,
    onNewConversation: () -> Unit,
    onMemory: () -> Unit,
    onSearch: () -> Unit,
    onPhone: () -> Unit,
    onAlarm: () -> Unit
) {
    val motion = rememberInfiniteTransition(label = "composer-light")
    val glow by motion.animateFloat(
        initialValue = 0.12f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "composer-glow"
    )
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 9.dp, bottom = 14.dp)
            .shadow(15.dp, RoundedCornerShape(30.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.97f),
                        Color(0xFFF8FCF9),
                        Color(0xFFEDF5F1).copy(alpha = 0.96f)
                    )
                ),
                RoundedCornerShape(30.dp)
            )
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(Color.White, Color(0xFFBFDCD3).copy(alpha = 0.82f + glow), Color.White)
                ),
                RoundedCornerShape(30.dp)
            )
            .padding(horizontal = 7.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            BozerRoundButton(
                kind = "plus",
                onClick = onPlus,
                compact = true,
                contentLabel = "Ouvrir le Terminal et les outils"
            )
            DropdownMenu(expanded = plusMenuOpen, onDismissRequest = onDismissPlus) {
                DropdownMenuItem(text = { Text("Nouvelle conversation") }, onClick = onNewConversation)
                DropdownMenuItem(text = { Text("Mémoire") }, onClick = onMemory)
                DropdownMenuItem(text = { Text("Recherche Internet") }, onClick = onSearch)
                DropdownMenuItem(text = { Text("Contrôler le téléphone") }, onClick = onPhone)
                DropdownMenuItem(text = { Text("Créer un réveil") }, onClick = onAlarm)
            }
        }
        BasicTextField(
            value = draft,
            onValueChange = onDraftChange,
            modifier = Modifier.weight(1f).padding(horizontal = 9.dp, vertical = 9.dp)
                .testTag("bozer_input"),
            textStyle = TextStyle(color = BozerInk, fontSize = 15.sp, lineHeight = 21.sp),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(BozerAccent),
            decorationBox = { inner ->
                if (draft.isEmpty()) {
                    Text("Une idée ? Dépose-la ici…", color = Color(0xFF90A29D), fontSize = 13.sp)
                }
                inner()
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { if (!sending) onSend() }),
            maxLines = 4
        )
        BozerRoundButton(
            kind = "mic",
            onClick = onMic,
            compact = true,
            modifier = Modifier.testTag("bozer_mic"),
            contentLabel = "Dicter un message"
        )
        Spacer(Modifier.width(5.dp))
        Box(
            modifier = Modifier.size(44.dp)
                .shadow(if (draft.isNotBlank() && !sending) 8.dp else 0.dp, CircleShape)
                .background(
                    if (draft.isNotBlank() && !sending) {
                        Brush.linearGradient(listOf(Color(0xFF4D9184), Color(0xFF244D4C)))
                    } else {
                        Brush.linearGradient(listOf(Color(0xFFE7EFEB), Color(0xFFDDE8E2)))
                    },
                    CircleShape
                )
                .border(1.dp, Color.White.copy(alpha = 0.88f), CircleShape)
                .clickable(enabled = draft.isNotBlank() && !sending, onClick = onSend)
                .testTag("bozer_send"),
            contentAlignment = Alignment.Center
        ) {
            QuickActionGlyph(
                "send",
                if (draft.isNotBlank() && !sending) Color.White else Color(0xFF91A49D)
            )
        }
    }
}

@Composable
private fun BozerRoundButton(
    kind: String,
    active: Boolean = false,
    compact: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentLabel: String? = null
) {
    val buttonDescription = contentLabel ?: when (kind) {
        "plus" -> "Ouvrir les outils BOZER"
        "mic" -> "Dicter un message"
        "sound" -> "Voix activée"
        "mute" -> "Voix désactivée"
        "menu" -> "Ouvrir le menu"
        else -> "Action BOZER"
    }
    val buttonSize = if (compact) 40.dp else 44.dp
    Box(
        modifier = modifier.size(buttonSize)
            .shadow(if (active) 5.dp else 3.dp, CircleShape)
            .background(
                Brush.linearGradient(
                    if (active) listOf(Color.White, Color(0xFFE1F1EA))
                    else listOf(Color.White, Color(0xFFF0F5F1))
                ),
                CircleShape
            )
            .border(1.dp, Color.White.copy(alpha = 0.96f), CircleShape)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = buttonDescription },
        contentAlignment = Alignment.Center
    ) {
        QuickActionGlyph(kind, if (active) Color(0xFF397D70) else Color(0xFF718982))
    }
}

@Composable
private fun BozerOrb(size: androidx.compose.ui.unit.Dp, active: Boolean) {
    BozerLivingOrb(size = size, active = active)
}

@Composable
private fun QuickActionGlyph(kind: String, color: Color) {
    Canvas(Modifier.size(18.dp)) {
        val w = size.width
        val h = size.height
        val line = 1.65.dp.toPx()
        when (kind) {
            "menu" -> {
                drawLine(color, Offset(w * 0.14f, h * 0.28f), Offset(w * 0.86f, h * 0.28f), line)
                drawLine(color, Offset(w * 0.14f, h * 0.50f), Offset(w * 0.86f, h * 0.50f), line)
                drawLine(color, Offset(w * 0.14f, h * 0.72f), Offset(w * 0.86f, h * 0.72f), line)
            }
            "settings" -> {
                drawLine(color, Offset(w * 0.18f, h * 0.27f), Offset(w * 0.82f, h * 0.27f), line)
                drawLine(color, Offset(w * 0.18f, h * 0.50f), Offset(w * 0.72f, h * 0.50f), line)
                drawLine(color, Offset(w * 0.18f, h * 0.73f), Offset(w * 0.82f, h * 0.73f), line)
                drawCircle(color, w * 0.07f, Offset(w * 0.40f, h * 0.27f))
                drawCircle(color, w * 0.07f, Offset(w * 0.63f, h * 0.50f))
                drawCircle(color, w * 0.07f, Offset(w * 0.34f, h * 0.73f))
            }
            "plus" -> {
                drawLine(color, Offset(w * 0.50f, h * 0.16f), Offset(w * 0.50f, h * 0.84f), line)
                drawLine(color, Offset(w * 0.16f, h * 0.50f), Offset(w * 0.84f, h * 0.50f), line)
            }
            "mic" -> {
                drawRoundRect(color, Offset(w * 0.37f, h * 0.10f), Size(w * 0.26f, h * 0.48f), CornerRadius(w * 0.13f, h * 0.13f))
                drawArc(color, 0f, 180f, false, Offset(w * 0.21f, h * 0.30f), Size(w * 0.58f, h * 0.52f), style = Stroke(line))
                drawLine(color, Offset(w * 0.50f, h * 0.80f), Offset(w * 0.50f, h * 0.93f), line)
                drawLine(color, Offset(w * 0.34f, h * 0.93f), Offset(w * 0.66f, h * 0.93f), line)
            }
            "sound", "mute" -> {
                val path = Path().apply {
                    moveTo(w * 0.14f, h * 0.40f)
                    lineTo(w * 0.32f, h * 0.40f)
                    lineTo(w * 0.57f, h * 0.20f)
                    lineTo(w * 0.57f, h * 0.80f)
                    lineTo(w * 0.32f, h * 0.60f)
                    lineTo(w * 0.14f, h * 0.60f)
                    close()
                }
                drawPath(path, color)
                if (kind == "sound") {
                    drawArc(color, -55f, 110f, false, Offset(w * 0.42f, h * 0.23f), Size(w * 0.46f, h * 0.54f), style = Stroke(line))
                } else {
                    drawLine(color, Offset(w * 0.66f, h * 0.36f), Offset(w * 0.88f, h * 0.64f), line)
                    drawLine(color, Offset(w * 0.88f, h * 0.36f), Offset(w * 0.66f, h * 0.64f), line)
                }
            }
            "phone", "call" -> {
                val path = Path().apply {
                    moveTo(w * 0.25f, h * 0.12f)
                    quadraticTo(w * 0.12f, h * 0.17f, w * 0.16f, h * 0.37f)
                    quadraticTo(w * 0.27f, h * 0.72f, w * 0.64f, h * 0.84f)
                    quadraticTo(w * 0.84f, h * 0.88f, w * 0.88f, h * 0.72f)
                    lineTo(w * 0.70f, h * 0.57f)
                    lineTo(w * 0.57f, h * 0.67f)
                    quadraticTo(w * 0.39f, h * 0.57f, w * 0.32f, h * 0.40f)
                    lineTo(w * 0.42f, h * 0.27f)
                    close()
                }
                drawPath(path, color)
            }
            "apps" -> {
                val cell = w * 0.28f
                listOf(Offset(w * 0.15f, h * 0.15f), Offset(w * 0.57f, h * 0.15f), Offset(w * 0.15f, h * 0.57f), Offset(w * 0.57f, h * 0.57f)).forEach {
                    drawRoundRect(color, it, Size(cell, cell), CornerRadius(w * 0.06f, w * 0.06f), style = Stroke(line))
                }
            }
            "message" -> {
                drawRoundRect(color, Offset(w * 0.10f, h * 0.14f), Size(w * 0.80f, h * 0.62f), CornerRadius(w * 0.12f, h * 0.12f), style = Stroke(line))
                drawLine(color, Offset(w * 0.28f, h * 0.38f), Offset(w * 0.72f, h * 0.38f), line)
                drawLine(color, Offset(w * 0.28f, h * 0.54f), Offset(w * 0.58f, h * 0.54f), line)
            }
            "alarm" -> {
                drawCircle(color, w * 0.34f, Offset(w * 0.50f, h * 0.54f), style = Stroke(line))
                drawLine(color, Offset(w * 0.50f, h * 0.54f), Offset(w * 0.50f, h * 0.31f), line)
                drawLine(color, Offset(w * 0.50f, h * 0.54f), Offset(w * 0.67f, h * 0.62f), line)
                drawLine(color, Offset(w * 0.22f, h * 0.17f), Offset(w * 0.10f, h * 0.29f), line)
                drawLine(color, Offset(w * 0.78f, h * 0.17f), Offset(w * 0.90f, h * 0.29f), line)
            }
            "search" -> {
                drawCircle(color, w * 0.25f, Offset(w * 0.42f, h * 0.40f), style = Stroke(line))
                drawLine(color, Offset(w * 0.60f, h * 0.61f), Offset(w * 0.87f, h * 0.88f), line)
            }
            "send" -> {
                drawLine(color, Offset(w * 0.50f, h * 0.84f), Offset(w * 0.50f, h * 0.18f), line)
                drawLine(color, Offset(w * 0.22f, h * 0.46f), Offset(w * 0.50f, h * 0.18f), line)
                drawLine(color, Offset(w * 0.78f, h * 0.46f), Offset(w * 0.50f, h * 0.18f), line)
            }
        }
    }
}
