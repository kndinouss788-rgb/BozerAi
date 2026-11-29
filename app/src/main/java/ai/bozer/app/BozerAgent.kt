package ai.bozer.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

internal data class BozerAgentMission(
    val id: Long, val title: String, val kind: String, val status: String,
    val createdAt: Long, val updatedAt: Long, val lastError: String
)
internal data class BozerAgentStep(
    val id: Long, val missionId: Long, val position: Int, val label: String,
    val toolId: String, val inputJson: String, val requiresApproval: Boolean,
    val status: String, val result: String
)
internal data class BozerAgentStepSpec(
    val label: String, val toolId: String, val inputJson: String,
    val requiresApproval: Boolean = false
)
internal data class BozerAgentRunResult(
    val missionId: Long, val status: String, val message: String,
    val waitingForApproval: Boolean = false
)
internal data class BozerPlugin(
    val id: String, val name: String, val version: String, val description: String,
    val triggers: List<String>, val responseTemplate: String
)

/** Persistent journal separated from the existing conversation database. */
internal class BozerAgentStore(
    context: Context,
    databaseName: String = "bozer_agent.db"
) : SQLiteOpenHelper(context.applicationContext, databaseName, null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE agent_missions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL, kind TEXT NOT NULL, status TEXT NOT NULL,
                created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL,
                last_error TEXT NOT NULL DEFAULT ''
            )"""
        )
        db.execSQL(
            """CREATE TABLE agent_steps (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                mission_id INTEGER NOT NULL, position INTEGER NOT NULL,
                label TEXT NOT NULL, tool_id TEXT NOT NULL, input_json TEXT NOT NULL,
                requires_approval INTEGER NOT NULL DEFAULT 0, status TEXT NOT NULL,
                result TEXT NOT NULL DEFAULT '', UNIQUE(mission_id, position)
            )"""
        )
        db.execSQL("CREATE INDEX agent_steps_mission_idx ON agent_steps(mission_id, position)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun createMission(title: String, kind: String, specs: List<BozerAgentStepSpec>): Long {
        require(title.trim().length in 2..100) { "Le titre doit contenir de 2 à 100 caractères." }
        require(kind.length in 2..40) { "Type de mission invalide." }
        require(specs.isNotEmpty() && specs.size <= 8) { "Une mission doit contenir de 1 à 8 étapes." }
        specs.forEach {
            require(it.label.isNotBlank() && it.label.length <= 140)
            require(it.toolId.isNotBlank() && it.toolId.length <= 80)
            require(it.inputJson.length <= 1_100_000) { "Les données dépassent la limite autorisée." }
        }
        val db = writableDatabase
        db.beginTransaction()
        try {
            val now = System.currentTimeMillis()
            val values = ContentValues().apply {
                put("title", title.trim()); put("kind", kind); put("status", STATUS_READY)
                put("created_at", now); put("updated_at", now); put("last_error", "")
            }
            val id = db.insertOrThrow("agent_missions", null, values)
            specs.forEachIndexed { index, spec ->
                val stepValues = ContentValues().apply {
                    put("mission_id", id); put("position", index + 1); put("label", spec.label)
                    put("tool_id", spec.toolId); put("input_json", spec.inputJson)
                    put("requires_approval", if (spec.requiresApproval) 1 else 0)
                    put("status", STEP_PENDING); put("result", "")
                }
                db.insertOrThrow("agent_steps", null, stepValues)
            }
            db.setTransactionSuccessful()
            return id
        } finally { db.endTransaction() }
    }

    fun mission(id: Long): BozerAgentMission? {
        if (id <= 0L) return null
        return readableDatabase.query(
            "agent_missions",
            arrayOf("id", "title", "kind", "status", "created_at", "updated_at", "last_error"),
            "id = ?", arrayOf(id.toString()), null, null, null, "1"
        ).use { cursor -> if (cursor.moveToFirst()) cursor.toMission() else null }
    }

    fun recentMissions(limit: Int = 20): List<BozerAgentMission> {
        val result = mutableListOf<BozerAgentMission>()
        readableDatabase.query(
            "agent_missions",
            arrayOf("id", "title", "kind", "status", "created_at", "updated_at", "last_error"),
            null, null, null, null, "updated_at DESC, id DESC",
            limit.coerceIn(1, 100).toString()
        ).use { cursor -> while (cursor.moveToNext()) result += cursor.toMission() }
        return result
    }

    fun steps(missionId: Long): List<BozerAgentStep> {
        val result = mutableListOf<BozerAgentStep>()
        readableDatabase.query(
            "agent_steps",
            arrayOf("id", "mission_id", "position", "label", "tool_id", "input_json",
                "requires_approval", "status", "result"),
            "mission_id = ?", arrayOf(missionId.toString()), null, null, "position ASC"
        ).use { cursor -> while (cursor.moveToNext()) result += cursor.toStep() }
        return result
    }

    fun updateMissionStatus(id: Long, status: String, error: String = "") {
        val values = ContentValues().apply {
            put("status", status); put("updated_at", System.currentTimeMillis()); put("last_error", error.take(500))
        }
        writableDatabase.update("agent_missions", values, "id = ?", arrayOf(id.toString()))
    }

    fun updateStep(stepId: Long, status: String, result: String = "") {
        val values = ContentValues().apply { put("status", status); put("result", result.take(900)) }
        writableDatabase.update("agent_steps", values, "id = ?", arrayOf(stepId.toString()))
    }

    /** Interrupted steps return to pending; file/plugin tools are idempotent. */
    fun recoverInterruptedMissions() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.update("agent_steps", ContentValues().apply { put("status", STEP_PENDING) },
                "status = ?", arrayOf(STEP_RUNNING))
            db.update("agent_missions", ContentValues().apply {
                put("status", STATUS_PAUSED); put("updated_at", System.currentTimeMillis())
            }, "status = ?", arrayOf(STATUS_RUNNING))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun retryFailedSteps(missionId: Long): Boolean {
        val values = ContentValues().apply { put("status", STEP_PENDING); put("result", "") }
        val changed = writableDatabase.update(
            "agent_steps", values, "mission_id = ? AND status = ?",
            arrayOf(missionId.toString(), STEP_FAILED)
        )
        if (changed > 0) updateMissionStatus(missionId, STATUS_READY)
        return changed > 0
    }

    private fun android.database.Cursor.toMission() = BozerAgentMission(
        getLong(0), getString(1), getString(2), getString(3),
        getLong(4), getLong(5), getString(6)
    )
    private fun android.database.Cursor.toStep() = BozerAgentStep(
        getLong(0), getLong(1), getInt(2), getString(3), getString(4),
        getString(5), getInt(6) != 0, getString(7), getString(8)
    )

    companion object {
        const val STATUS_READY = "READY"
        const val STATUS_RUNNING = "RUNNING"
        const val STATUS_WAITING_APPROVAL = "WAITING_APPROVAL"
        const val STATUS_PAUSED = "PAUSED"
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_FAILED = "FAILED"
        const val STATUS_CANCELLED = "CANCELLED"
        const val STEP_PENDING = "PENDING"
        const val STEP_RUNNING = "RUNNING"
        const val STEP_WAITING_APPROVAL = "WAITING_APPROVAL"
        const val STEP_COMPLETED = "COMPLETED"
        const val STEP_FAILED = "FAILED"
    }
}

internal class BozerPluginManager(private val pluginDirectory: File) {
    fun installed(): List<BozerPlugin> {
        if (!pluginDirectory.exists()) return emptyList()
        return pluginDirectory.listFiles().orEmpty()
            .filter { it.isFile && it.extension.equals("json", true) }
            .sortedBy { it.name.lowercase(Locale.ROOT) }
            .mapNotNull { file -> runCatching { parseManifest(file.readText(Charsets.UTF_8)) }.getOrNull() }
    }

    fun replyFor(userText: String): String? {
        val normalized = normalize(userText)
        if (normalized.isBlank()) return null
        val plugin = installed().firstOrNull { candidate ->
            candidate.triggers.any { normalize(it) == normalized }
        } ?: return null
        return plugin.responseTemplate.replace("{message}", userText.trim().take(300)).take(1_200)
    }

    fun find(id: String): BozerPlugin? = installed().firstOrNull { it.id == id }
    fun validateManifest(text: String): BozerPlugin = parseManifest(text)

    fun installManifest(text: String): BozerPlugin {
        val plugin = parseManifest(text)
        if (!pluginDirectory.exists() && !pluginDirectory.mkdirs()) {
            throw IllegalStateException("Impossible de créer le dossier privé des plugins.")
        }
        val target = File(pluginDirectory, plugin.id + ".json").canonicalFile
        require(target.parentFile == pluginDirectory.canonicalFile) { "Chemin de plugin non autorisé." }
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (target.exists()) {
            if (target.readBytes().contentEquals(bytes)) return plugin
            throw IllegalStateException("Cet identifiant existe déjà avec un autre contenu.")
        }
        writeAtomically(target, bytes)
        return plugin
    }

    private fun writeAtomically(target: File, bytes: ByteArray) {
        val parent = target.parentFile ?: throw IllegalArgumentException("Dossier de plugin invalide.")
        val temporary = File(parent, "." + target.name + ".installing")
        try {
            temporary.outputStream().use { stream -> stream.write(bytes); stream.flush() }
            if (!temporary.renameTo(target)) {
                if (target.exists() && target.readBytes().contentEquals(bytes)) return
                throw IllegalStateException("Impossible de finaliser l'installation du plugin.")
            }
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    private fun parseManifest(text: String): BozerPlugin {
        require(text.toByteArray(Charsets.UTF_8).size <= MAX_MANIFEST_BYTES) { "Manifeste limité à 32 Ko." }
        val json = JSONObject(text)
        require(json.optInt("schema_version", -1) == 1) { "Version de manifeste non prise en charge." }
        val id = json.optString("id").trim()
        require(PLUGIN_ID.matches(id)) { "Identifiant invalide : 3 à 40 caractères minuscules, chiffres ou underscores." }
        val name = json.optString("name").trim()
        val version = json.optString("version").trim()
        val description = json.optString("description").trim()
        require(name.length in 2..60) { "Nom du plugin invalide." }
        require(version.length in 1..24) { "Version du plugin invalide." }
        require(description.length in 2..240) { "Description du plugin invalide." }
        require(json.optString("adapter").trim() == SUPPORTED_ADAPTER) {
            "Adaptateur non autorisé. Le seul adaptateur actif est template_reply."
        }
        val array = json.optJSONArray("triggers")
            ?: throw IllegalArgumentException("Le manifeste doit déclarer triggers.")
        require(array.length() in 1..5) { "Déclare entre 1 et 5 déclencheurs." }
        val triggers = (0 until array.length()).map { array.optString(it).trim() }
        require(triggers.all { it.length in 2..80 }) { "Chaque déclencheur doit faire de 2 à 80 caractères." }
        val response = json.optString("response_template").trim()
        require(response.length in 1..1_000) { "Réponse du plugin limitée à 1 000 caractères." }
        return BozerPlugin(id, name, version, description, triggers, response)
    }

    private fun normalize(value: String) =
        value.trim().trimEnd('.', '!', '?', ',').lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")

    companion object {
        const val SUPPORTED_ADAPTER = "template_reply"
        private const val MAX_MANIFEST_BYTES = 32 * 1024
        private val PLUGIN_ID = Regex("[a-z][a-z0-9_]{2,39}")
    }
}

internal class BozerAgentEngine(
    context: Context,
    databaseName: String = "bozer_agent.db",
    workspaceName: String = "bozer-workspace"
) {
    private val appContext = context.applicationContext
    private val workspace = File(appContext.filesDir, workspaceName).canonicalFile
    private val pluginDirectory = File(workspace, "plugins")
    private val store = BozerAgentStore(appContext, databaseName)
    val plugins = BozerPluginManager(pluginDirectory)

    init {
        store.recoverInterruptedMissions()
        if (!workspace.exists()) workspace.mkdirs()
    }

    fun availableTools(): List<Pair<String, Boolean>> = listOf(
        "workspace.validate_text_file" to false,
        "workspace.create_text_file" to true,
        "workspace.verify_text_file" to false,
        "plugin.validate_manifest" to false,
        "plugin.install_manifest" to true,
        "plugin.verify_manifest" to false,
        "reality.validate_goal" to false
    )
    fun recentMissions() = store.recentMissions()
    fun mission(id: Long) = store.mission(id)
    fun steps(id: Long) = store.steps(id)
    fun installedPlugins() = plugins.installed()

    fun pendingApprovalSummary(missionId: Long): String? {
        val step = store.steps(missionId).firstOrNull {
            it.status == BozerAgentStore.STEP_WAITING_APPROVAL
        } ?: return null
        val input = runCatching { JSONObject(step.inputJson) }.getOrNull() ?: return step.label
        return when (step.toolId) {
            TOOL_CREATE_FILE -> {
                val path = runCatching { normalizeWorkspacePath(input.getString("path")) }.getOrNull()
                    ?: return "Créer un fichier dans l'espace privé BOZER."
                val content = input.optString("content")
                "Action : créer un fichier texte dans le stockage privé de BOZER.\n" +
                    "Destination : $path\n" +
                    "Taille : ${content.toByteArray(Charsets.UTF_8).size} octets.\n" +
                    "Aucun fichier existant avec un contenu différent ne sera écrasé. Le contenu restera dans l'espace privé de l'application."
            }
            TOOL_INSTALL_PLUGIN -> {
                val manifest = runCatching { JSONObject(input.getString("manifest")) }.getOrNull()
                    ?: return "Installer un plugin local BOZER."
                "Action : installer le plugin local « ${manifest.optString("name")} ».\n" +
                    "Identifiant : ${manifest.optString("id")}.\n" +
                    "Seul l'adaptateur local déclaré template_reply sera activé ; aucun script ni accès réseau ne sera exécuté."
            }
            else -> step.label
        }
    }

    fun createFileMission(title: String, relativePath: String, content: String): Long {
        val path = normalizeWorkspacePath(relativePath)
        require(content.toByteArray(Charsets.UTF_8).size <= MAX_WORKSPACE_FILE_BYTES) {
            "Un fichier de mission est limité à 1 Mo."
        }
        require(!content.contains('\u0000')) { "Le contenu binaire n'est pas autorisé." }
        val input = JSONObject().put("path", path).put("content", content).toString()
        return store.createMission(title, "WORKSPACE_FILE", listOf(
            BozerAgentStepSpec("Vérifier le chemin et les limites du fichier", TOOL_VALIDATE_FILE, input),
            BozerAgentStepSpec("Créer le fichier dans l'espace privé BOZER", TOOL_CREATE_FILE, input, true),
            BozerAgentStepSpec("Relire le fichier et vérifier son empreinte SHA-256", TOOL_VERIFY_FILE, input)
        ))
    }

    fun createPluginMission(
        title: String, pluginId: String, pluginName: String, trigger: String, response: String
    ): Long {
        val manifest = JSONObject()
            .put("schema_version", 1)
            .put("id", pluginId.trim())
            .put("name", pluginName.trim())
            .put("version", "1.0.0")
            .put("description", "Plugin local BOZER à réponse déclarative.")
            .put("adapter", BozerPluginManager.SUPPORTED_ADAPTER)
            .put("triggers", JSONArray().put(trigger.trim()))
            .put("response_template", response.trim())
            .toString()
        val input = JSONObject().put("manifest", manifest).toString()
        return store.createMission(title, "PLUGIN_INSTALL", listOf(
            BozerAgentStepSpec("Valider le manifeste et l'adaptateur du plugin", TOOL_VALIDATE_PLUGIN, input),
            BozerAgentStepSpec("Installer le plugin dans le stockage privé BOZER", TOOL_INSTALL_PLUGIN, input, true),
            BozerAgentStepSpec("Relire le plugin et vérifier son déclencheur", TOOL_VERIFY_PLUGIN, input)
        ))
    }

    /**
     * Turns a natural-language objective into a persistent, auditable mission.
     * V1 executes the local planning artifact workflow only; it never claims that
     * external research, messages, purchases or other unavailable actions occurred.
     */
    fun createRealityMission(goal: String, generatedPlan: String? = null): Long {
        val cleanGoal = goal.trim()
        require(cleanGoal.length in 8..1_200) {
            "Décris ton objectif en 8 à 1 200 caractères."
        }
        require(cleanGoal.none { it == 0.toChar() }) { "L'objectif contient un caractère interdit." }
        val safeGeneratedPlan = generatedPlan?.trim()
            ?.filterNot { it == 0.toChar() }
            ?.take(6_000)
            ?.takeIf { it.isNotBlank() }

        val content = buildRealityBrief(cleanGoal, safeGeneratedPlan)
        val path = "missions/reality-" + System.currentTimeMillis() + "-" +
            UUID.randomUUID().toString().take(8) + ".md"
        val fileInput = JSONObject().put("path", path).put("content", content).toString()
        val validationInput = JSONObject()
            .put("goal", cleanGoal)
            .put("path", path)
            .put("content", content)
            .toString()

        return store.createMission(
            title = ("Mode Réalité : " + cleanGoal).take(100),
            kind = "REALITY_GOAL",
            specs = listOf(
                BozerAgentStepSpec(
                    "Comprendre l'objectif et construire le plan d'action",
                    TOOL_VALIDATE_REALITY_GOAL,
                    validationInput
                ),
                BozerAgentStepSpec(
                    "Vérifier le chemin et le contenu du livrable",
                    TOOL_VALIDATE_FILE,
                    fileInput
                ),
                BozerAgentStepSpec(
                    "Enregistrer le plan dans l'espace privé BOZER",
                    TOOL_CREATE_FILE,
                    fileInput,
                    requiresApproval = true
                ),
                BozerAgentStepSpec(
                    "Relire le plan et vérifier son intégrité SHA-256",
                    TOOL_VERIFY_FILE,
                    fileInput
                )
            )
        )
    }

    private fun buildRealityBrief(goal: String, generatedPlan: String?): String {
        val normalized = goal.lowercase(Locale.ROOT)
        val category: String
        val actions: List<String>
        when {
            listOf("entreprise", "commerce", "business", "boutique", "vente", "activité", "activite")
                .any(normalized::contains) -> {
                category = "Projet commercial"
                actions = listOf(
                    "Préciser le client cible, le besoin auquel l'offre répond et la zone concernée.",
                    "Définir l'offre, les produits ou services, les avantages et les limites.",
                    "Établir un budget de départ, les coûts récurrents et les hypothèses de revenus.",
                    "Lister les fournisseurs, moyens opérationnels et ressources à réunir.",
                    "Préparer une stratégie de visibilité, d'acquisition et de fidélisation.",
                    "Construire une liste de contrôle de lancement avec responsables et échéances."
                )
            }
            listOf("anniversaire", "mariage", "événement", "evenement", "fête", "fete", "cérémonie", "ceremonie")
                .any(normalized::contains) -> {
                category = "Organisation d'événement"
                actions = listOf(
                    "Définir la date, le lieu, le nombre de participants et le résultat attendu.",
                    "Établir un budget avec une réserve pour les imprévus.",
                    "Lister les prestataires, fournitures, autorisations et réservations nécessaires.",
                    "Construire un calendrier de préparation et un déroulé le jour J.",
                    "Préparer une liste de contrôle et un plan de secours."
                )
            }
            listOf("application", "site web", "site internet", "logiciel", "plateforme", "développement", "developpement")
                .any(normalized::contains) -> {
                category = "Projet numérique"
                actions = listOf(
                    "Définir les utilisateurs, le problème à résoudre et la proposition de valeur.",
                    "Distinguer les fonctions indispensables de celles qui peuvent attendre.",
                    "Décrire les écrans, les parcours et les données nécessaires.",
                    "Lister l'architecture, les dépendances, les risques et les critères d'acceptation.",
                    "Construire un ordre de réalisation et une stratégie de validation."
                )
            }
            listOf("formation", "apprendre", "étudier", "etudier", "examen", "cours")
                .any(normalized::contains) -> {
                category = "Projet d'apprentissage"
                actions = listOf(
                    "Définir le niveau actuel, l'objectif mesurable et la date cible.",
                    "Découper le sujet en compétences et leçons progressives.",
                    "Prévoir des exercices pratiques et des rappels espacés.",
                    "Définir des points de contrôle pour mesurer les progrès.",
                    "Adapter le programme selon les résultats obtenus."
                )
            }
            else -> {
                category = "Mission générale"
                actions = listOf(
                    "Définir précisément le résultat final et les critères qui permettront de le vérifier.",
                    "Lister les contraintes : temps, budget, ressources, lieu et préférences.",
                    "Découper l'objectif en étapes ordonnées et réalisables.",
                    "Identifier les informations et ressources manquantes.",
                    "Préparer les livrables et les décisions qui nécessitent ton accord.",
                    "Vérifier chaque résultat avant de déclarer la mission terminée."
                )
            }
        }

        return buildString {
            appendLine("# BOZER — MODE RÉALITÉ")
            appendLine()
            appendLine("## Objectif")
            appendLine(goal)
            appendLine()
            appendLine("## Type de mission")
            appendLine(category)
            appendLine()
            appendLine("## Plan d'action proposé")
            actions.forEachIndexed { index, action ->
                appendLine("${index + 1}. $action")
            }
            appendLine()
            appendLine("## Proposition du cerveau local BOZER")
            if (generatedPlan != null) {
                appendLine(generatedPlan)
                appendLine()
                appendLine("Cette proposition est un plan suggéré. Les étapes ne sont pas déclarées exécutées sur cette seule base.")
            } else {
                appendLine("Le cerveau local n'a pas fourni de plan exploitable pour cette demande. Le plan de secours par règles locales ci-dessus est utilisé.")
            }
            appendLine()
            appendLine("## Règles d'exécution")
            appendLine("- BOZER ne marque une étape comme terminée qu'après un résultat vérifié.")
            appendLine("- Les actions locales disponibles peuvent être réalisées par les outils déclarés.")
            appendLine("- Toute communication externe, publication, dépense, achat, suppression irréversible ou modification sensible exige une confirmation distincte.")
            appendLine("- En l'absence de connexion, seuls les outils locaux sont utilisables.")
            appendLine("- Une information non vérifiée doit rester identifiée comme telle.")
            appendLine()
            appendLine("## Première action réellement exécutée par cette version")
            appendLine("- Préparer ce plan, l'enregistrer dans l'espace privé BOZER après ton accord, puis relire le fichier et comparer son empreinte SHA-256.")
            appendLine()
            appendLine("## Limites honnêtes de cette version")
            appendLine("- Ce document est un plan initial généré à partir de règles locales, pas une recherche web ni une étude de marché vérifiée.")
            appendLine("- Les outils disponibles aujourd'hui dans le moteur de mission couvrent la validation, la création et la vérification de fichiers texte, ainsi que les plugins déclaratifs locaux.")
            appendLine("- Les recherches web et les modules métier peuvent être utilisés dans leurs écrans/flux existants, mais ne sont pas encore orchestrés automatiquement comme étapes génériques de cette mission.")
            appendLine("- BOZER ne travaille pas en tâche de fond invisible et ne lance pas de code arbitraire.")
        }
    }

    /** Runs safe steps until completion, failure, or the next one-time approval gate. */
    fun runUntilPause(missionId: Long, approveCurrent: Boolean = false): BozerAgentRunResult {
        val mission = store.mission(missionId)
            ?: return BozerAgentRunResult(missionId, BozerAgentStore.STATUS_FAILED, "Mission introuvable.")
        if (mission.status == BozerAgentStore.STATUS_COMPLETED) {
            return BozerAgentRunResult(missionId, mission.status, "Cette mission est déjà terminée.")
        }
        if (mission.status == BozerAgentStore.STATUS_CANCELLED) {
            return BozerAgentRunResult(missionId, mission.status, "Cette mission a été annulée.")
        }
        var approvalAvailable = approveCurrent
        while (true) {
            val currentSteps = store.steps(missionId)
            val failed = currentSteps.firstOrNull { it.status == BozerAgentStore.STEP_FAILED }
            if (failed != null) {
                store.updateMissionStatus(missionId, BozerAgentStore.STATUS_FAILED, failed.result)
                return BozerAgentRunResult(missionId, BozerAgentStore.STATUS_FAILED,
                    failed.result.ifBlank { "Une étape a échoué." })
            }
            val step = currentSteps.firstOrNull {
                it.status == BozerAgentStore.STEP_PENDING ||
                    it.status == BozerAgentStore.STEP_WAITING_APPROVAL
            }
            if (step == null) {
                if (currentSteps.isNotEmpty() && currentSteps.all {
                    it.status == BozerAgentStore.STEP_COMPLETED
                }) {
                    store.updateMissionStatus(missionId, BozerAgentStore.STATUS_COMPLETED)
                    return BozerAgentRunResult(missionId, BozerAgentStore.STATUS_COMPLETED,
                        "Mission terminée. Toutes les étapes ont fourni leur preuve de réussite.")
                }
                store.updateMissionStatus(missionId, BozerAgentStore.STATUS_FAILED,
                    "La mission ne contient aucune étape exécutable.")
                return BozerAgentRunResult(missionId, BozerAgentStore.STATUS_FAILED,
                    "La mission ne contient aucune étape exécutable.")
            }
            if (step.requiresApproval && !approvalAvailable) {
                store.updateStep(step.id, BozerAgentStore.STEP_WAITING_APPROVAL,
                    "En attente de ton accord. Aucune écriture n'a été effectuée.")
                store.updateMissionStatus(missionId, BozerAgentStore.STATUS_WAITING_APPROVAL)
                return BozerAgentRunResult(missionId, BozerAgentStore.STATUS_WAITING_APPROVAL,
                    "L'étape « " + step.label + " » attend ta confirmation.", true)
            }
            approvalAvailable = false
            store.updateMissionStatus(missionId, BozerAgentStore.STATUS_RUNNING)
            store.updateStep(step.id, BozerAgentStore.STEP_RUNNING, "Exécution en cours.")
            try {
                val evidence = execute(step.toolId, JSONObject(step.inputJson))
                store.updateStep(step.id, BozerAgentStore.STEP_COMPLETED, evidence)
            } catch (error: Exception) {
                val message = (error.message ?: "Erreur d'exécution inconnue").take(450)
                store.updateStep(step.id, BozerAgentStore.STEP_FAILED, message)
                store.updateMissionStatus(missionId, BozerAgentStore.STATUS_FAILED, message)
                return BozerAgentRunResult(missionId, BozerAgentStore.STATUS_FAILED, message)
            }
        }
    }

    fun retryFailedMission(id: Long) = store.retryFailedSteps(id)
    fun cancelMission(id: Long): Boolean {
        val mission = store.mission(id) ?: return false
        if (mission.status == BozerAgentStore.STATUS_RUNNING ||
            mission.status == BozerAgentStore.STATUS_COMPLETED) return false
        store.updateMissionStatus(id, BozerAgentStore.STATUS_CANCELLED)
        return true
    }

    fun workspaceFiles(): List<String> {
        if (!workspace.exists()) return emptyList()
        return workspace.walkTopDown()
            .filter { it.isFile }
            .mapNotNull { file ->
                val canonical = runCatching { file.canonicalFile }.getOrNull() ?: return@mapNotNull null
                if (!canonical.path.startsWith(workspace.path + File.separator)) return@mapNotNull null
                canonical.relativeTo(workspace).invariantSeparatorsPath
            }
            .filter { !it.startsWith("plugins/") }
            .take(100)
            .toList()
    }

    fun readWorkspaceText(relativePath: String): String {
        val target = workspaceFile(relativePath)
        require(target.isFile) { "Fichier introuvable dans l'espace de travail." }
        require(target.length() <= MAX_WORKSPACE_FILE_BYTES) { "Fichier trop volumineux pour l'aperçu." }
        val text = target.readText(Charsets.UTF_8)
        require(!text.contains('\u0000')) { "Ce fichier n'est pas un fichier texte." }
        return text
    }

    fun close() = store.close()

    private fun execute(toolId: String, input: JSONObject): String = when (toolId) {
        TOOL_VALIDATE_REALITY_GOAL -> {
            val goal = input.getString("goal").trim()
            val path = normalizeWorkspacePath(input.getString("path"))
            val content = input.getString("content")
            require(goal.length in 8..1_200) { "Objectif de mission invalide." }
            require(content.length in 100..20_000 && content.contains(goal)) {
                "Le plan ne contient pas l'objectif ou sa taille est invalide."
            }
            require(path.startsWith("missions/") && path.endsWith(".md")) {
                "Le plan Mode Réalité doit rester dans le dossier missions."
            }
            "Objectif compris et plan préparé : " + goal.take(120) + ". " +
                "Le plan contient " + content.lineSequence().count() + " lignes."
        }
        TOOL_VALIDATE_FILE -> {
            val path = normalizeWorkspacePath(input.getString("path"))
            val content = input.getString("content")
            require(content.toByteArray(Charsets.UTF_8).size <= MAX_WORKSPACE_FILE_BYTES)
            require(!content.contains('\u0000'))
            val target = workspaceFile(path)
            require(!target.exists() || (target.isFile && target.length() <= MAX_WORKSPACE_FILE_BYTES &&
                target.readText(Charsets.UTF_8) == content)) {
                "Le fichier existe déjà avec un contenu différent. BOZER ne l'écrasera pas."
            }
            "Chemin privé validé ; taille=" + content.toByteArray(Charsets.UTF_8).size + " octets."
        }
        TOOL_CREATE_FILE -> {
            val path = normalizeWorkspacePath(input.getString("path"))
            createWorkspaceFile(path, input.getString("content"))
            "Fichier créé ou déjà présent à l'identique : " + path + "."
        }
        TOOL_VERIFY_FILE -> {
            val path = normalizeWorkspacePath(input.getString("path"))
            val expected = sha256(input.getString("content").toByteArray(Charsets.UTF_8))
            val actual = sha256(readWorkspaceText(path).toByteArray(Charsets.UTF_8))
            check(expected == actual) { "L'empreinte du fichier relu ne correspond pas au contenu prévu." }
            "Vérification réussie : " + path + " · SHA-256=" + actual + "."
        }
        TOOL_VALIDATE_PLUGIN -> {
            val plugin = plugins.validateManifest(input.getString("manifest"))
            "Manifeste valide : " + plugin.name + " (" + plugin.id + "), adaptateur template_reply."
        }
        TOOL_INSTALL_PLUGIN -> {
            val plugin = plugins.installManifest(input.getString("manifest"))
            "Plugin installé dans le stockage privé : " + plugin.name + " (" + plugin.id + ")."
        }
        TOOL_VERIFY_PLUGIN -> {
            val expected = plugins.validateManifest(input.getString("manifest"))
            val actual = plugins.find(expected.id)
            check(actual == expected) { "Le plugin installé ne correspond pas au manifeste prévu." }
            "Plugin relu et activable : " + actual.name + " · déclencheur " +
                actual.triggers.first() + "."
        }
        else -> throw IllegalArgumentException("Outil non autorisé : " + toolId)
    }

    private fun normalizeWorkspacePath(raw: String): String {
        val path = raw.trim().replace('\\', '/')
        require(path.isNotBlank() && path.length <= 160) { "Chemin vide ou trop long." }
        require(!path.startsWith("/") && !path.contains(':')) { "Les chemins absolus sont interdits." }
        val segments = path.split('/')
        require(segments.all { it.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")) }) {
            "Segment invalide. Utilise lettres, chiffres, point, tiret ou underscore."
        }
        return segments.joinToString("/")
    }

    private fun workspaceFile(relativePath: String): File {
        val target = File(workspace, normalizeWorkspacePath(relativePath)).canonicalFile
        require(target.path.startsWith(workspace.path + File.separator)) {
            "Le chemin sort de l'espace de travail BOZER."
        }
        return target
    }

    private fun createWorkspaceFile(relativePath: String, content: String) {
        val bytes = content.toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_WORKSPACE_FILE_BYTES) { "Un fichier de mission est limité à 1 Mo." }
        require(!content.contains('\u0000')) { "Le contenu binaire n'est pas autorisé." }
        val target = workspaceFile(relativePath)
        if (target.exists()) {
            check(target.isFile && target.length() <= MAX_WORKSPACE_FILE_BYTES &&
                target.readBytes().contentEquals(bytes)) {
                "Le fichier existe déjà avec un contenu différent. Aucun écrasement n'a eu lieu."
            }
            return
        }
        val parent = target.parentFile ?: throw IllegalArgumentException("Dossier de destination invalide.")
        if (!parent.exists() && !parent.mkdirs()) {
            throw IllegalStateException("Impossible de créer le dossier de destination.")
        }
        val temp = File(parent, ".bozer-" + target.name + ".tmp")
        try {
            temp.outputStream().use { stream -> stream.write(bytes); stream.flush() }
            if (!temp.renameTo(target)) {
                if (target.exists() && target.readBytes().contentEquals(bytes)) return
                throw IllegalStateException("Impossible de finaliser l'écriture du fichier.")
            }
        } finally { if (temp.exists()) temp.delete() }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    companion object {
        private const val MAX_WORKSPACE_FILE_BYTES = 1_000_000
        private const val TOOL_VALIDATE_REALITY_GOAL = "reality.validate_goal"
        private const val TOOL_VALIDATE_FILE = "workspace.validate_text_file"
        private const val TOOL_CREATE_FILE = "workspace.create_text_file"
        private const val TOOL_VERIFY_FILE = "workspace.verify_text_file"
        private const val TOOL_VALIDATE_PLUGIN = "plugin.validate_manifest"
        private const val TOOL_INSTALL_PLUGIN = "plugin.install_manifest"
        private const val TOOL_VERIFY_PLUGIN = "plugin.verify_manifest"
    }
}
