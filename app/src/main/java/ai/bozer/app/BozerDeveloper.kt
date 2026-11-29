package ai.bozer.app

import android.content.Context
import android.net.Uri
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.BufferedReader
import java.io.InputStreamReader

private val DevInk = Color(0xFF1C3035)
private val DevMuted = Color(0xFF71858A)
private val DevLine = Color(0xFFD8E5E0)
private val DevPearl = Color.Transparent

internal data class BozerDevDraft(val name: String, val content: String)

internal object BozerDevFiles {
    fun read(context: Context, uri: Uri): BozerDevDraft {
        val name = uri.lastPathSegment?.substringAfterLast('/')?.take(120) ?: "fichier.txt"
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Impossible d'ouvrir le fichier.")
        stream.use { input ->
            val bytes = input.readBytes()
            require(bytes.size <= 1_000_000) { "Fichier trop volumineux (limite 1 Mo pour l'édition)." }
            val content = bytes.toString(Charsets.UTF_8)
            require(!content.contains('\u0000')) { "Ce fichier semble binaire, pas du texte." }
            return BozerDevDraft(name, content)
        }
    }

    fun write(context: Context, uri: Uri, draft: BozerDevDraft) {
        val output = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IllegalStateException("Impossible d'écrire dans ce fichier.")
        output.bufferedWriter(Charsets.UTF_8).use { it.write(draft.content) }
    }
}

/**
 * Local developer workbench. The app deliberately does not execute arbitrary
 * code, shell commands, build scripts, or install plugin payloads here.
 */
@Composable
internal fun BozerDeveloperScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    var fileName by remember { mutableStateOf("main.py") }
    var code by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Crée un fichier ou importe un fichier texte pour commencer.") }
    var importDialog by remember { mutableStateOf(false) }
    var aboutOpen by remember { mutableStateOf(false) }

    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { BozerDevFiles.read(context, uri) }
            .onSuccess { draft -> fileName = draft.name; code = draft.content; status = "Fichier importé et prêt à modifier." }
            .onFailure { status = "Import impossible : " + (it.message ?: "erreur inconnue") }
    }
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) runCatching { BozerDevFiles.write(context, uri, BozerDevDraft(fileName, code)) }
            .onSuccess { status = "Fichier exporté à l'emplacement choisi." }
            .onFailure { status = "Export impossible : " + (it.message ?: "erreur inconnue") }
        else status = "Export annulé."
    }

    Surface(modifier = Modifier.fillMaxSize(), color = DevPearl) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BozerLivingOrb(size = 27.dp, active = false)
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text("BOZER DEVELOPER", color = DevInk, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                    Text("Atelier local de code", color = DevMuted, fontSize = 12.sp)
                }
                TextButton(onClick = onClose) { Text("Fermer", color = DevMuted) }
            }
            Column(
                Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(16.dp))
                    .border(1.dp, DevLine, RoundedCornerShape(16.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Mission de développement", color = DevInk, fontWeight = FontWeight.SemiBold)
                Text("Cet atelier édite les fichiers de projet. L'espace AGENT prépare des missions multi-étapes, crée des fichiers dans l'espace privé BOZER et installe des plugins déclaratifs après confirmation.", color = DevMuted, fontSize = 12.sp)
                Button(onClick = { aboutOpen = true }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF285854))) {
                    Text("Comment construire un plugin ?", color = Color.White)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { openFile.launch(arrayOf("text/*", "application/json", "application/xml")) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = DevInk)) { Text("Importer", color = Color.White) }
                Button(onClick = { saveFile.launch(fileName.ifBlank { "code.txt" }) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE4EAEC), contentColor = DevInk)) { Text("Exporter") }
            }
            OutlinedTextField(
                value = fileName, onValueChange = { fileName = it.take(120) },
                modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Nom du fichier") }
            )
            OutlinedTextField(
                value = code, onValueChange = { code = it },
                modifier = Modifier.fillMaxWidth().height(390.dp),
                label = { Text("Code / texte") },
                minLines = 18
            )
            Button(
                onClick = { code = ""; status = "Nouveau fichier vide prêt." },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE4EAEC), contentColor = DevInk)
            ) { Text("Nouveau fichier") }
            Text(status, color = DevMuted, fontSize = 11.sp)
            Text("Fichiers textuels seulement · limite d'import 1 Mo · aucune exécution de code · aucune commande système.", color = DevMuted, fontSize = 10.sp)
        }
    }

    if (aboutOpen) AlertDialog(
        onDismissRequest = { aboutOpen = false },
        title = { Text("Plugins BOZER : architecture") },
        text = { Text("Un plugin BOZER déclare un identifiant, un nom, une version, des déclencheurs et un adaptateur autorisé. Le moteur actuel prend en charge template_reply : une réponse locale déclenchée par une phrase exacte, intégrée au chat après installation confirmée. Les plugins ne peuvent pas exécuter de code, accéder au réseau ou demander des permissions Android. L'agent sait aussi créer et vérifier des fichiers texte/code dans son espace privé. L'exécution de scripts et l'accès au terminal système restent volontairement désactivés.") },
        confirmButton = { TextButton(onClick = { aboutOpen = false }) { Text("Compris") } }
    )
}
