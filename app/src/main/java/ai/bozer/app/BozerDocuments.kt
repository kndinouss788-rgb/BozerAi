package ai.bozer.app

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * Local multi-page PDF writer. Files are created only after the user picks
 * a destination through Android's Storage Access Framework.
 */
object BozerPdfExporter {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val LEFT = 48f
    private const val RIGHT = 48f
    private const val BOTTOM = 54f

    fun write(context: Context, uri: Uri, title: String, body: String) {
        val cleanTitle = title.trim().take(120)
        val cleanBody = body.trim().take(40_000)
        require(cleanTitle.isNotBlank()) { "Indique un titre." }
        require(cleanBody.isNotBlank()) { "Le document est vide." }

        val document = PdfDocument()
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(32, 42, 47)
            textSize = 23f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(48, 59, 64)
            textSize = 12.5f
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(112, 128, 135)
            textSize = 9.5f
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(132, 150, 158)
            textSize = 9f
        }
        val maxWidth = PAGE_WIDTH - LEFT - RIGHT
        var pageNumber = 1
        var page = document.startPage(
            PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
        )
        var y = 0f

        fun drawFooter() {
            page.canvas.drawText(
                "BOZER DOCUMENTS  •  $pageNumber",
                LEFT,
                PAGE_HEIGHT - 26f,
                footerPaint
            )
        }

        fun startNextPage() {
            drawFooter()
            document.finishPage(page)
            pageNumber += 1
            page = document.startPage(
                PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            )
            y = 76f
            page.canvas.drawText("BOZER  /  $cleanTitle", LEFT, 47f, metaPaint)
            page.canvas.drawLine(LEFT, 59f, PAGE_WIDTH - RIGHT, 59f, metaPaint)
        }

        fun wrapLine(source: String, paint: Paint): List<String> {
            if (source.isEmpty()) return listOf("")
            val words = source.split(Regex("\\s+")).filter(String::isNotEmpty)
            val output = mutableListOf<String>()
            var current = ""
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = candidate
                } else {
                    if (current.isNotEmpty()) output += current
                    if (paint.measureText(word) <= maxWidth) {
                        current = word
                    } else {
                        var part = ""
                        for (character in word) {
                            val extended = part + character
                            if (part.isNotEmpty() && paint.measureText(extended) > maxWidth) {
                                output += part
                                part = character.toString()
                            } else {
                                part = extended
                            }
                        }
                        current = part
                    }
                }
            }
            if (current.isNotEmpty()) output += current
            return output.ifEmpty { listOf("") }
        }

        try {
            page.canvas.drawText(cleanTitle, LEFT, 70f, titlePaint)
            y = 98f
            page.canvas.drawText(
                "Créé avec BOZER  •  " + DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.FRANCE).format(Date()),
                LEFT,
                y,
                metaPaint
            )
            y += 30f
            page.canvas.drawLine(LEFT, y, PAGE_WIDTH - RIGHT, y, metaPaint)
            y += 26f

            cleanBody.split(Regex("\\r?\\n")).forEach { paragraph ->
                if (paragraph.isBlank()) {
                    y += 9f
                } else {
                    wrapLine(paragraph, bodyPaint).forEach { line ->
                        val lineHeight = 18f
                        if (y + lineHeight > PAGE_HEIGHT - BOTTOM) startNextPage()
                        page.canvas.drawText(line, LEFT, y, bodyPaint)
                        y += lineHeight
                    }
                    y += 7f
                }
            }

            drawFooter()
            document.finishPage(page)
            val output = context.contentResolver.openOutputStream(uri)
                ?: throw IllegalStateException("Android n'a pas ouvert le fichier choisi.")
            output.use { document.writeTo(it) }
        } finally {
            document.close()
        }
    }
}

@Composable
internal fun BozerDocumentsScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("Mon document") }
    var body by remember { mutableStateOf("") }
    var pendingTitle by remember { mutableStateOf("") }
    var pendingBody by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Le document sera créé localement en PDF.") }

    val createPdf = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        if (uri == null) {
            status = "Export annulé. Aucun fichier n'a été créé."
        } else {
            runCatching {
                BozerPdfExporter.write(context, uri, pendingTitle, pendingBody)
            }.onSuccess {
                status = "PDF créé à l'emplacement que tu as choisi."
                android.widget.Toast.makeText(
                    context,
                    "Document PDF enregistré.",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }.onFailure { error ->
                status = "Le PDF n'a pas pu être créé : " + (error.message ?: "erreur inconnue")
            }
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFFF6F8F9)) {
        Column(
            modifier = Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 19.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "‹  DOCUMENTS",
                modifier = Modifier
                    .background(Color.White, RoundedCornerShape(15.dp))
                    .padding(horizontal = 13.dp, vertical = 9.dp),
                color = Color(0xFF71858D),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                "Créer un document",
                color = Color(0xFF202A2F),
                fontSize = 23.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                "Rédige ton contenu puis exporte-le en PDF. La génération se fait sur le téléphone.",
                color = Color(0xFF7B898F),
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(120) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Titre du document") },
                singleLine = true,
                shape = RoundedCornerShape(15.dp)
            )
            OutlinedTextField(
                value = body,
                onValueChange = { body = it.take(40_000) },
                modifier = Modifier.fillMaxWidth().height(340.dp),
                label = { Text("Contenu") },
                placeholder = { Text("Écris ton document ici…") },
                shape = RoundedCornerShape(15.dp)
            )
            Button(
                onClick = {
                    pendingTitle = title.trim()
                    pendingBody = body.trim()
                    val filename = title.trim()
                        .replace(Regex("[^\\p{L}\\p{N}-]+"), "_")
                        .trim('_')
                        .take(50)
                        .ifBlank { "Document" } + ".pdf"
                    createPdf.launch(filename)
                },
                enabled = title.isNotBlank() && body.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF202A2F))
            ) {
                Text("Exporter en PDF", color = Color.White)
            }
            Text(
                status,
                color = Color(0xFF71858D),
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
            Text(
                "L'accès aux fichiers est limité à l'emplacement que tu sélectionnes. La lecture de PDF et la prise en charge DOCX seront ajoutées séparément.",
                color = Color(0xFF7B898F),
                fontSize = 10.sp,
                lineHeight = 15.sp
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onClose,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFE8EEF0),
                    contentColor = Color(0xFF202A2F)
                )
            ) {
                Text("Fermer")
            }
        }
    }
}
