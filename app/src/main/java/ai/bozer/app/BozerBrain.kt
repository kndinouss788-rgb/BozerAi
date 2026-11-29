package ai.bozer.app

import android.content.Context
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The first decision layer between natural-language input and BOZER's
 * conversation or Android tools. It only routes capabilities that exist.
 */
sealed interface BozerIntent {
    data class AndroidAction(val action: PhoneAction) : BozerIntent
    data class PublicResearch(val query: String) : BozerIntent
    data class Translation(val targetLanguage: String, val sourceText: String) : BozerIntent
    data class SecretaryAddTask(val title: String, val dueAtMillis: Long? = null) : BozerIntent
    data class SecretaryCompleteTask(val query: String) : BozerIntent
    data class SecretaryEditTask(val oldTitle: String, val newTitle: String) : BozerIntent
    data object SecretaryListTasks : BozerIntent
    data class RealityMission(val goal: String) : BozerIntent
    data class Conversation(val text: String) : BozerIntent
    data class Clarification(val message: String) : BozerIntent
}

enum class BozerToolState { AVAILABLE, IN_DEVELOPMENT, PLANNED }

data class BozerToolDefinition(
    val id: String,
    val label: String,
    val state: BozerToolState,
    val confirmationRequired: Boolean
)

/**
 * Capability registry. A tool is marked AVAILABLE only when an actual
 * implementation exists in this Android application.
 */
class BozerToolRegistry {
    private val registered = listOf(
        BozerToolDefinition("local_chat", "Conversation locale", BozerToolState.AVAILABLE, false),
        BozerToolDefinition("memory", "Souvenirs explicites", BozerToolState.AVAILABLE, false),
        BozerToolDefinition("public_search", "Recherche publique multi-sources", BozerToolState.AVAILABLE, false),
        BozerToolDefinition("android_action", "Actions Android de base", BozerToolState.AVAILABLE, true),
        BozerToolDefinition("secretary", "Tâches et rappels locaux", BozerToolState.AVAILABLE, false),
        BozerToolDefinition("agent_workflows", "Missions multi-étapes persistantes avec outils contrôlés", BozerToolState.AVAILABLE, true),
        BozerToolDefinition("reality_mode", "Mode Réalité : plan persistant, création locale et vérification", BozerToolState.AVAILABLE, true),
        BozerToolDefinition("plugin_runtime", "Plugins déclaratifs locaux à adaptateur autorisé", BozerToolState.AVAILABLE, true),
        BozerToolDefinition("documents", "Extraction de texte PDF/Word et création PDF/DOCX en local", BozerToolState.AVAILABLE, false),
        BozerToolDefinition("business", "Suivi local des recettes, dépenses, bilans et reçus", BozerToolState.AVAILABLE, false),
        BozerToolDefinition("translation", "Traduction spécialisée", BozerToolState.AVAILABLE, false),
        BozerToolDefinition("developer", "Atelier local de création et édition de fichiers de code", BozerToolState.AVAILABLE, false)
    )

    fun all(): List<BozerToolDefinition> = registered.toList()
    fun available(): List<BozerToolDefinition> = registered.filter { it.state == BozerToolState.AVAILABLE }
    fun find(id: String): BozerToolDefinition? = registered.firstOrNull { it.id == id }
}

data class BozerTaskStep(
    val order: Int,
    val label: String,
    val requiresConfirmation: Boolean,
    val successEvidence: String
)

data class BozerTaskPlan(
    val intent: BozerIntent,
    val steps: List<BozerTaskStep>
)

/**
 * Converts a classified intention into a small, auditable execution plan.
 * The plan describes required checks; it never marks a step successful by itself.
 */
class BozerTaskPlanner {
    fun plan(intent: BozerIntent): BozerTaskPlan = when (intent) {
        is BozerIntent.AndroidAction -> BozerTaskPlan(
            intent,
            listOf(
                BozerTaskStep(1, "Vérifier les paramètres et l'application cible", false, "Intent Android résolu"),
                BozerTaskStep(2, "Présenter l'action à l'utilisateur", true, "Confirmation explicite reçue"),
                BozerTaskStep(3, "Exécuter l'action autorisée", false, "startActivity accepté par Android"),
                BozerTaskStep(4, "Présenter le résultat réel", false, "Résultat Android enregistré")
            )
        )
        is BozerIntent.PublicResearch -> BozerTaskPlan(
            intent,
            listOf(
                BozerTaskStep(1, "Interroger la source publique", false, "Résultats réellement reçus"),
                BozerTaskStep(2, "Traiter les extraits comme des données non fiables", false, "Sources limitées et nettoyées"),
                BozerTaskStep(3, "Rédiger une réponse", false, "Synthèse produite avec le contexte"),
                BozerTaskStep(4, "Afficher les liens consultés", false, "URLs présentes dans la réponse")
            )
        )
        is BozerIntent.Translation -> BozerTaskPlan(
            intent,
            listOf(
                BozerTaskStep(1, "Identifier la langue cible et le texte source", false, "Langue et texte non vides"),
                BozerTaskStep(2, "Exécuter le traducteur avec le cerveau choisi", false, "Texte traduit reçu"),
                BozerTaskStep(3, "Conserver le sens et le ton sans ajouter de commentaire", false, "Traduction non vide affichée")
            )
        )
        is BozerIntent.SecretaryAddTask -> {
            val steps = if (intent.dueAtMillis == null) {
                listOf(
                    BozerTaskStep(1, "Valider le titre de la tâche", false, "Titre entre 2 et 180 caractères"),
                    BozerTaskStep(2, "Enregistrer la tâche dans SQLite", false, "Identifiant de tâche retourné"),
                    BozerTaskStep(3, "Relire la tâche enregistrée", false, "Tâche retrouvée depuis SQLite")
                )
            } else {
                listOf(
                    BozerTaskStep(1, "Valider le titre et l'échéance future", false, "Titre valide et échéance postérieure à maintenant"),
                    BozerTaskStep(2, "Enregistrer la tâche dans SQLite", false, "Identifiant de tâche retourné"),
                    BozerTaskStep(3, "Vérifier les permissions Android puis programmer l'alarme", false, "AlarmManager confirme la programmation"),
                    BozerTaskStep(4, "Enregistrer et relire l'échéance", false, "Échéance relue depuis SQLite ; alarme annulée si la persistance échoue")
                )
            }
            BozerTaskPlan(intent, steps)
        }
        is BozerIntent.SecretaryEditTask -> BozerTaskPlan(
            intent,
            listOf(
                BozerTaskStep(1, "Identifier une tâche existante sans ambiguïté", false, "Une seule tâche correspond au titre"),
                BozerTaskStep(2, "Mettre à jour son titre dans SQLite", false, "L'écriture SQLite est acceptée"),
                BozerTaskStep(3, "Relire le titre enregistré", false, "Le nouveau titre est confirmé depuis SQLite")
            )
        )
        is BozerIntent.SecretaryCompleteTask -> BozerTaskPlan(
            intent,
            listOf(
                BozerTaskStep(1, "Identifier la tâche dans la liste locale", false, "Tâche unique retrouvée"),
                BozerTaskStep(2, "Enregistrer son état comme terminé", false, "Mise à jour SQLite confirmée"),
                BozerTaskStep(3, "Relire l'état de la tâche", false, "Tâche marquée terminée dans la liste")
            )
        )
        is BozerIntent.SecretaryListTasks -> BozerTaskPlan(
            intent,
            listOf(
                BozerTaskStep(1, "Lire la liste locale", false, "Résultats retournés par SQLite"),
                BozerTaskStep(2, "Présenter les états réels", false, "Tâches actives et terminées affichées")
            )
        )
        is BozerIntent.Conversation -> BozerTaskPlan(
            intent,
            listOf(
                BozerTaskStep(1, "Comprendre le message et le contexte récent", false, "Derniers tours et souvenirs pertinents sélectionnés"),
                BozerTaskStep(2, "Produire une réponse avec le cerveau choisi", false, "Texte non vide reçu du moteur"),
                BozerTaskStep(3, "Enregistrer le tour dans l'historique local", false, "Insertion SQLite effectuée")
            )
        )
        is BozerIntent.RealityMission -> BozerTaskPlan(
            intent,
            listOf(
                BozerTaskStep(1, "Comprendre l'objectif et construire un plan concret", false, "Objectif validé et plan préparé"),
                BozerTaskStep(2, "Vérifier le livrable local avant écriture", false, "Chemin et contenu validés"),
                BozerTaskStep(3, "Enregistrer le plan après accord explicite", true, "Fichier créé dans l'espace BOZER"),
                BozerTaskStep(4, "Relire le livrable et contrôler son intégrité", false, "Contenu relu et SHA-256 concordant")
            )
        )
        is BozerIntent.Clarification -> BozerTaskPlan(
            intent,
            listOf(
                BozerTaskStep(1, "Demander la précision manquante", false, "Aucune action n'est exécutée tant que la demande reste ambiguë")
            )
        )
    }
}

class BozerOrchestrator(
    private val repository: ChatRepository,
    val tools: BozerToolRegistry = BozerToolRegistry(),
    val taskPlanner: BozerTaskPlanner = BozerTaskPlanner(),
    private val reminderContext: Context? = null
) {
    fun classify(text: String): BozerIntent {
        val normalizedInput = text.trim().trimEnd('.', '!', '?')
        if (normalizedInput.isBlank()) {
            return BozerIntent.Clarification("Dis-moi ce que tu souhaites faire.")
        }
        PhoneActionPlanner.parse(normalizedInput)?.let { return BozerIntent.AndroidAction(it) }
        extractSecretaryTask(normalizedInput)?.let { return it }
        extractSecretaryEdit(normalizedInput)?.let { return it }
        extractSecretaryCompletion(normalizedInput)?.let { return it }
        extractTranslation(text)?.let { return it }
        if (isSecretaryListRequest(normalizedInput)) return BozerIntent.SecretaryListTasks
        extractResearchQuery(normalizedInput)?.let { return BozerIntent.PublicResearch(it) }
        extractRealityGoal(normalizedInput)?.let { return it }
        return BozerIntent.Conversation(text)
    }

    fun plan(text: String): BozerTaskPlan = taskPlanner.plan(classify(text))

    suspend fun respond(history: List<ChatMessage>, intent: BozerIntent): String {
        return when (intent) {
            is BozerIntent.Translation ->
                repository.translate(intent.sourceText, intent.targetLanguage)
            is BozerIntent.Clarification -> intent.message
            is BozerIntent.SecretaryAddTask -> {
                val cleanTitle = intent.title.trim()
                when {
                    cleanTitle.length !in 2..180 ->
                        "Indique un titre de tâche compris entre 2 et 180 caractères."
                    intent.dueAtMillis != null && intent.dueAtMillis <= System.currentTimeMillis() ->
                        "Cette échéance est déjà passée. Je n'ai rien ajouté ; indique une date future."
                    else -> {
                        val id = repository.addSecretaryTask(cleanTitle)
                        if (id <= 0L) {
                            "Je n'ai pas pu enregistrer cette tâche. Le stockage a refusé l'écriture."
                        } else {
                            val saved = repository.secretaryTasks().firstOrNull { it.id == id }
                            when {
                                saved == null ->
                                    "La tâche a été enregistrée, mais je n'ai pas pu la relire."
                                intent.dueAtMillis == null ->
                                    "C'est noté. J'ai ajouté « ${saved.title} » à ta liste SECRETARY."
                                reminderContext == null ->
                                    "J'ai ajouté « ${saved.title} » à SECRETARY, mais le rappel Android n'a pas été programmé car le service de rappel n'est pas disponible."
                                else -> {
                                    val outcome = BozerAlarmScheduler.scheduleSecretaryReminder(
                                        reminderContext, saved, intent.dueAtMillis
                                    )
                                    when (outcome.state) {
                                        AlarmScheduleState.SCHEDULED -> {
                                            val persisted = repository.updateSecretaryTaskDueAt(
                                                saved.id, intent.dueAtMillis
                                            )
                                            if (persisted) {
                                                val whenText = Instant.ofEpochMilli(intent.dueAtMillis)
                                                    .atZone(ZoneId.systemDefault())
                                                    .toLocalDateTime()
                                                    .format(DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm", Locale.FRANCE))
                                                repository.recordAction(
                                                    ActionLogEntry(
                                                        actionType = "SECRETARY_RAPPEL",
                                                        summary = "Rappel programmé pour une tâche SECRETARY",
                                                        status = "PROGRAMMÉ",
                                                        detail = "Rappel SECRETARY programmé pour le $whenText.",
                                                        createdAt = System.currentTimeMillis()
                                                    )
                                                )
                                                "C'est noté. J'ai ajouté « ${saved.title} » et programmé son rappel pour le $whenText."
                                            } else {
                                                BozerAlarmScheduler.cancelSecretaryReminder(reminderContext, saved.id)
                                                "La tâche est ajoutée, mais je n'ai pas pu enregistrer son échéance. Le rappel a été annulé."
                                            }
                                        }
                                        AlarmScheduleState.NEED_EXACT_ALARM_PERMISSION -> {
                                            try {
                                                BozerAlarmScheduler.openExactAlarmSettings(reminderContext)
                                            } catch (_: Exception) {
                                                // The task remains saved; the reminder is not reported as scheduled.
                                            }
                                            "La tâche est ajoutée, mais Android doit autoriser les alarmes exactes avant de programmer le rappel."
                                        }
                                        AlarmScheduleState.NEED_NOTIFICATION_PERMISSION -> {
                                            try {
                                                BozerAlarmScheduler.openNotificationSettings(reminderContext)
                                            } catch (_: Exception) {
                                                // The task remains saved; the reminder is not reported as scheduled.
                                            }
                                            "La tâche est ajoutée, mais Android doit autoriser les notifications BOZER avant le rappel."
                                        }
                                        AlarmScheduleState.FAILED ->
                                            "La tâche est ajoutée, mais le rappel n'a pas été programmé : ${outcome.message}"
                                    }
                                }
                            }
                        }
                    }
                }
            }
            is BozerIntent.SecretaryCompleteTask -> {
                val allTasks = repository.secretaryTasks()
                val numericIndex = secretaryTaskIndex(intent.query)
                val numberedTask = numericIndex?.takeIf { it in 1..allTasks.size }
                    ?.let { allTasks[it - 1] }
                if (numericIndex != null) {
                    when {
                        numberedTask == null ->
                            "Je n'ai pas trouvé de tâche portant le numéro $numericIndex."
                        numberedTask.isCompleted ->
                            "Cette tâche est déjà marquée comme terminée."
                        else -> completeSecretaryTask(numberedTask)
                    }
                } else {
                    val exactCompleted = allTasks.filter {
                        it.isCompleted && normalizeSecretaryText(it.title) == normalizeSecretaryText(intent.query)
                    }
                    if (exactCompleted.size == 1) {
                        "Cette tâche est déjà marquée comme terminée."
                    } else {
                        val activeTasks = allTasks.filterNot { it.isCompleted }
                        val matches = matchingSecretaryTasks(intent.query, activeTasks)
                        when {
                            activeTasks.isEmpty() ->
                                "Tu n'as aucune tâche active à terminer."
                            matches.isEmpty() ->
                                "Je n'ai pas trouvé de tâche active correspondant à « ${intent.query} »."
                            matches.size > 1 -> buildString {
                                append("Plusieurs tâches correspondent. Précise le titre exact de celle que tu veux terminer :\n")
                                matches.take(5).forEachIndexed { index, task ->
                                    append(index + 1).append(". ").append(task.title).append('\n')
                                }
                            }.trim()
                            else -> completeSecretaryTask(matches.single())
                        }
                    }
                }
            }
            is BozerIntent.SecretaryEditTask -> {
                val allTasks = repository.secretaryTasks()
                val matches = matchingSecretaryTasks(intent.oldTitle, allTasks)
                when {
                    intent.newTitle.isBlank() ->
                        "Indique le nouveau titre de la tâche."
                    intent.newTitle.trim().length > 180 ->
                        "Le nouveau titre est trop long. Utilise 180 caractères maximum."
                    matches.isEmpty() ->
                        "Je n'ai pas trouvé de tâche correspondant à « ${intent.oldTitle} »."
                    matches.size > 1 -> buildString {
                        append("Plusieurs tâches correspondent. Précise le titre exact de celle que tu veux renommer :\n")
                        matches.take(5).forEachIndexed { index, task ->
                            append(index + 1).append(". ").append(task.title).append('\n')
                        }
                    }.trim()
                    else -> {
                        val task = matches.single()
                        val written = repository.updateSecretaryTaskTitle(task.id, intent.newTitle)
                        val verified = if (written) {
                            repository.secretaryTasks().firstOrNull { it.id == task.id }
                        } else null
                        if (verified?.title == intent.newTitle.trim()) {
                            "C'est noté. « ${task.title} » s'appelle maintenant « ${verified.title} »."
                        } else {
                            "Je n'ai pas pu confirmer le nouveau titre dans la liste SECRETARY."
                        }
                    }
                }
            }
            BozerIntent.SecretaryListTasks -> {
                val tasks = repository.secretaryTasks()
                if (tasks.isEmpty()) {
                    "Ta liste SECRETARY est vide. Tu peux dire : « Ajoute à ma liste : … »."
                } else {
                    buildString {
                        append("Voici ta liste SECRETARY :\n")
                        tasks.forEachIndexed { index, task ->
                            append(index + 1).append(". ")
                                .append(if (task.isCompleted) "✓ " else "• ")
                                .append(task.title)
                                .append(if (task.isCompleted) " — terminée" else " — à faire")
                                .append('\n')
                        }
                    }.trim()
                }
            }
            is BozerIntent.AndroidAction -> "Cette action doit passer par le parcours de confirmation Android."
            is BozerIntent.RealityMission ->
                "J'ai identifié un objectif pour le Mode Réalité. Je vais préparer une mission locale avec un plan vérifiable."
            is BozerIntent.PublicResearch, is BozerIntent.Conversation ->
                // Search retrieval, untrusted-content handling and brain routing
                // remain centralized in ChatRepository.
                repository.reply(history)
        }
    }

    private fun extractRealityGoal(text: String): BozerIntent.RealityMission? {
        val value = text.trim()
        if (value.length !in 12..1_200) return null
        val lower = value.lowercase(Locale.ROOT)
        val explicitMode = Regex("""^(?:bozer[,: ]+)?mode\s+r[ée]alit[ée]\b""", RegexOption.IGNORE_CASE)
        val goal = if (explicitMode.containsMatchIn(value)) {
            value.replaceFirst(explicitMode, "").trimStart(' ', ':', '-', ',')
        } else {
            val match = Regex(
                """^(?:prépare-moi|prepare-moi|fais|fait|prépare|prepare|organise|construis|crée|cree|lance|planifie|mets\s+en\s+place)\b[\s,:-]*(.+)$""",
                RegexOption.IGNORE_CASE
            ).find(value) ?: return null
            val candidate = match.groupValues[1].trim()
            val avoid = listOf(
                "un sms", "un message", "un email", "un e-mail", "un mail",
                "un rappel", "un réveil", "un reveil", "un appel", "une traduction",
                "la traduction", "une tâche", "une tache"
            )
            val candidateLower = candidate.lowercase(Locale.ROOT)
            if (avoid.any { candidateLower.startsWith(it) }) return null
            if (candidate.length < 12) return null
            candidate
        }
        if (goal.length !in 8..1_200) return null
        if (lower.startsWith("cherche ") || lower.startsWith("recherche ")) return null
        return BozerIntent.RealityMission(goal)
    }

    private fun extractSecretaryTask(text: String): BozerIntent? {
        val normalized = text.trim().trimEnd('.', '!', '?')
        val dayPattern = """(demain|aujourd'hui|aujourd hui|ce soir|ce matin)"""
        val timePattern = """(\d{1,2})(?:\s*(?:h|:)\s*(\d{1,2})?)?"""

        // Natural reminder order: "rappelle-moi demain à 18 h de faire X".
        val dayBeforeTask = Regex(
            """^(?:rappelle[- ]moi|n'oublie pas|ne pas oublier)\s+(?:de\s+)?$dayPattern\s+(?:à|a)\s*$timePattern\s+(?:de\s+)?(.+)$""",
            RegexOption.IGNORE_CASE
        ).find(normalized)
        if (dayBeforeTask != null) {
            val title = dayBeforeTask.groupValues[4].trim()
            val dueAt = resolveSecretaryDeadline(
                dayBeforeTask.groupValues[1],
                dayBeforeTask.groupValues[2],
                dayBeforeTask.groupValues[3]
            )
            return buildScheduledSecretaryTask(title, dueAt)
        }

        // Natural reminder order: "rappelle-moi de faire X demain à 18 h".
        val dayAfterTaskPatterns = listOf(
            Regex(
                """^(?:rappelle[- ]moi\s+de|n'oublie pas\s+de|ne pas oublier\s+de|je dois)\s+(.+?)\s+(?:pour\s+)?$dayPattern\s+(?:à|a)\s*$timePattern$""",
                RegexOption.IGNORE_CASE
            ),
            Regex(
                """^(?:ajoute|ajouter|note|inscris)\s+(?:à\s+ma\s+liste|une\s+tâche|une\s+tache|comme\s+tâche)\s*[:,-]?\s*(.+?)\s+(?:pour\s+)?$dayPattern\s+(?:à|a)\s*$timePattern$""",
                RegexOption.IGNORE_CASE
            )
        )
        for (pattern in dayAfterTaskPatterns) {
            val match = pattern.find(normalized) ?: continue
            val title = match.groupValues[1].trim()
            val dueAt = resolveSecretaryDeadline(
                match.groupValues[2],
                match.groupValues[3],
                match.groupValues[4]
            )
            return buildScheduledSecretaryTask(title, dueAt)
        }

        val patterns = listOf(
            Regex(
                """^(?:ajoute|ajouter|note|inscris)\s+(?:à\s+ma\s+liste|une\s+tâche|une\s+tache|comme\s+tâche)\s*[:,-]?\s*(.+)$""",
                RegexOption.IGNORE_CASE
            ),
            Regex(
                """^(?:rappelle[- ]moi\s+de|n'oublie pas\s+de|ne pas oublier\s+de|je dois)\s+(.+)$""",
                RegexOption.IGNORE_CASE
            )
        )
        val match = patterns.firstNotNullOfOrNull { it.find(normalized) } ?: return null
        return buildSecretaryTask(match.groupValues[1].trim(), null)
    }

    private fun resolveSecretaryDeadline(day: String, hourText: String, minuteText: String): Long? {
        val hour = hourText.toIntOrNull() ?: return null
        val minute = minuteText.takeIf(String::isNotBlank)?.toIntOrNull() ?: 0
        if (hour !in 0..23 || minute !in 0..59) return null
        return try {
            AlarmTimeParser.resolve(day, hour, minute)
        } catch (_: RuntimeException) {
            null
        }
    }

    private fun buildScheduledSecretaryTask(title: String, dueAtMillis: Long?): BozerIntent {
        val cleanTitle = title.trim().trimEnd('.', '!', '?')
        if (cleanTitle.length !in 2..180) {
            return BozerIntent.Clarification("Quel est le titre exact de la tâche à ajouter ?")
        }
        if (dueAtMillis == null || dueAtMillis <= System.currentTimeMillis()) {
            return BozerIntent.Clarification(
                "L'heure demandée est invalide ou déjà passée. Donne-moi une heure future, par exemple : « demain à 18 h »."
            )
        }
        return BozerIntent.SecretaryAddTask(cleanTitle, dueAtMillis)
    }

    private fun buildSecretaryTask(title: String, dueAtMillis: Long?): BozerIntent.SecretaryAddTask? {
        val cleanTitle = title.trim().trimEnd('.', '!', '?')
        return cleanTitle.takeIf { it.length in 2..180 }
            ?.let { BozerIntent.SecretaryAddTask(it, dueAtMillis) }
    }

    private fun extractSecretaryEdit(text: String): BozerIntent.SecretaryEditTask? {
        val match = Regex(
            """^(?:renomme|renommer|modifie|modifier|change)\s+(?:la\s+)?(?:tâche|tache)\s+(.+?)\s+(?:en|par)\s+(.+)$""",
            RegexOption.IGNORE_CASE
        ).find(text.trim()) ?: return null
        val oldTitle = match.groupValues[1].trim().trim('"', '«', '»', ':')
        val newTitle = match.groupValues[2].trim().trim('"', '«', '»').trimEnd('.', '!', '?')
        if (oldTitle.length !in 2..180 || newTitle.length !in 2..180) return null
        return BozerIntent.SecretaryEditTask(oldTitle, newTitle)
    }

    private fun normalizeSecretaryText(value: String): String =
        java.text.Normalizer.normalize(value.lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()

    /**
     * Exact title matches win. Fuzzy matches are limited to titles containing
     * the phrase or all meaningful query words; callers must stop on ambiguity.
     */
    private fun secretaryTaskIndex(query: String): Int? {
        val normalized = normalizeSecretaryText(query)
        val numericPart = when {
            normalized.startsWith("numero ") -> normalized.removePrefix("numero ")
            normalized.startsWith("no ") -> normalized.removePrefix("no ")
            normalized.startsWith("n ") -> normalized.removePrefix("n ")
            else -> normalized
        }
        return numericPart.toIntOrNull()
    }

    private fun matchingSecretaryTasks(
        query: String,
        tasks: List<SecretaryTask>
    ): List<SecretaryTask> {
        val normalizedQuery = normalizeSecretaryText(query)
        if (normalizedQuery.isBlank()) return emptyList()
        val numericIndex = secretaryTaskIndex(query)
        if (numericIndex != null) {
            return if (numericIndex in 1..tasks.size) listOf(tasks[numericIndex - 1]) else emptyList()
        }
        val exact = tasks.filter { normalizeSecretaryText(it.title) == normalizedQuery }
        if (exact.isNotEmpty()) return exact
        val words = normalizedQuery.split(' ').filter { it.length >= 3 }
        return tasks.filter { task ->
            val title = normalizeSecretaryText(task.title)
            val titleWords = title.split(' ').toSet()
            (" $title ").contains(" $normalizedQuery ") ||
                (words.isNotEmpty() && words.all { word -> word in titleWords })
        }
    }

    private fun completeSecretaryTask(task: SecretaryTask): String {
        if (task.isCompleted) return "Cette tâche est déjà marquée comme terminée."
        val written = repository.setSecretaryTaskCompleted(task.id, true)
        val verified = if (written) {
            repository.secretaryTasks().firstOrNull { it.id == task.id }
        } else null
        return if (verified?.isCompleted == true) {
            "C'est fait. « ${verified.title} » est marquée comme terminée."
        } else {
            "Je n'ai pas pu confirmer la mise à jour de « ${task.title} ». La tâche n'est pas annoncée comme terminée."
        }
    }

    private fun extractSecretaryCompletion(text: String): BozerIntent.SecretaryCompleteTask? {
        val patterns = listOf(
            Regex(
                """^(?:termine|terminer|coche|marque\s+comme\s+terminée?|marque\s+comme\s+terminee)\s+(?:la\s+)?(?:tâche|tache)\s*[:#]?\s*(.+)$""",
                RegexOption.IGNORE_CASE
            ),
            Regex(
                """^(?:j'ai\s+terminé|j'ai\s+termine)\s+(?:la\s+)?(?:tâche|tache)\s*[:#]?\s*(.+)$""",
                RegexOption.IGNORE_CASE
            )
        )
        val cleanInput = text.trim().trimEnd('.', '!', '?')
        val query = patterns.firstNotNullOfOrNull { pattern ->
            pattern.find(cleanInput)?.groupValues?.getOrNull(1)?.trim()
        } ?: return null
        return query.takeIf { it.length in 1..180 }?.let(BozerIntent::SecretaryCompleteTask)
    }

    private fun isSecretaryListRequest(text: String): Boolean =
        Regex(
            """^(?:montre|affiche|liste|quelles\s+sont)(?:[-\s]+moi)?\s+(?:mes\s+)?(?:tâches|taches|choses\s+à\s+faire|ma\s+liste)\??$""",
            RegexOption.IGNORE_CASE
        ).matches(text.trim())

    private fun extractTranslation(text: String): BozerIntent.Translation? {
        val normalized = text.trim()
        val targetFirst = Regex(
            """^(?:traduis|traduire|translate)(?:[- ]moi)?(?:\s+ce\s+texte)?\s+(?:en|vers)\s+([\p{L}][\p{L}-]{1,39})\s*[:,-]\s*(.+)$""",
            RegexOption.IGNORE_CASE
        ).find(normalized)
        if (targetFirst != null) {
            val target = targetFirst.groupValues[1].trim()
            val source = targetFirst.groupValues[2].trim()
            return if (target.isNotBlank() && source.isNotBlank()) {
                BozerIntent.Translation(target, source)
            } else null
        }

        val targetLast = Regex(
            """^(?:traduis|traduire|translate)(?:[- ]moi)?\s+(.+?)\s+(?:en|vers)\s+([\p{L}][\p{L}-]{1,39})[.!?]*$""",
            RegexOption.IGNORE_CASE
        ).find(normalized) ?: return null
        val source = targetLast.groupValues[1].trim()
        val target = targetLast.groupValues[2].trim()
        return if (target.isNotBlank() && source.isNotBlank()) {
            BozerIntent.Translation(target, source)
        } else null
    }


    private fun extractResearchQuery(text: String): String? {
        val normalized = text.trim()
        val patterns = listOf(
            Regex("""^(?:fais\s+une\s+)?(?:recherche|cherche)(?:\s+sur\s+(?:internet|le\s+web))?\s*[:,-]?\s*(.+)$""", RegexOption.IGNORE_CASE),
            Regex("""^(?:trouve|vérifie|verifie)\s+(?:sur\s+internet|sur\s+le\s+web)\s*[:,-]?\s*(.+)$""", RegexOption.IGNORE_CASE)
        )
        return patterns.firstNotNullOfOrNull { pattern ->
            pattern.find(normalized)?.groupValues?.getOrNull(1)?.trim()
                ?.takeIf { it.length >= 2 }
        }
    }
}
