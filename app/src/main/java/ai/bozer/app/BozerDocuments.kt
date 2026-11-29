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
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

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

/**
 * Minimal standards-compliant DOCX package built from Open XML parts.
 * It supports plain paragraphs and line breaks without a cloud converter.
 */
object BozerDocxExporter {
    private const val MAX_DOCUMENT_CHARS = 40_000

    fun write(context: Context, uri: Uri, title: String, body: String) {
        val cleanTitle = title.trim().take(120)
        val cleanBody = body.trim().take(MAX_DOCUMENT_CHARS)
        require(cleanTitle.isNotBlank()) { "Indique un titre." }
        require(cleanBody.isNotBlank()) { "Le document est vide." }

        val titleParagraph = """<w:p><w:pPr><w:keepNext/></w:pPr><w:r><w:rPr><w:b/><w:sz w:val="32"/></w:rPr><w:t xml:space="preserve">${escapeXml(cleanTitle)}</w:t></w:r></w:p>"""
        val paragraphs = cleanBody.split(Regex("\\r?\\n")).joinToString("") { line ->
            """<w:p><w:r><w:t xml:space="preserve">${escapeXml(line)}</w:t></w:r></w:p>"""
        }
        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>
    $titleParagraph
    $paragraphs
    <w:sectPr>
      <w:pgSz w:w="11906" w:h="16838"/>
      <w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1134" w:header="708" w:footer="708" w:gutter="0"/>
    </w:sectPr>
  </w:body>
</w:document>"""
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""
        val rootRelationships = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        val output = context.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Android n'a pas ouvert le fichier choisi.")
        output.use { stream ->
            ZipOutputStream(stream).use { zip ->
                zip.putNextEntry(ZipEntry("[Content_Types].xml"))
                zip.write(contentTypes.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("_rels/.rels"))
                zip.write(rootRelationships.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("word/document.xml"))
                zip.write(documentXml.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
    }

    private fun escapeXml(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}

/** Extracts selectable PDF text locally. Scanned/image-only PDFs may return no text. */
object BozerPdfTextImporter {
    private const val MAX_PDF_BYTES = 20 * 1024 * 1024
    private const val MAX_TEXT_CHARS = 40_000
    private const val MAX_PAGES = 200

    fun read(context: Context, uri: Uri): String {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Android n'a pas ouvert le PDF choisi.")
        input.use { stream ->
            val bytes = stream.readBytes()
            require(bytes.size <= MAX_PDF_BYTES) { "Le PDF dépasse la limite de 20 Mo." }
            com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(context)
            com.tom_roush.pdfbox.pdmodel.PDDocument.load(bytes).use { document ->
                require(document.numberOfPages <= MAX_PAGES) { "Le PDF dépasse 200 pages." }
                val stripper = com.tom_roush.pdfbox.text.PDFTextStripper()
                val text = stripper.getText(document).take(MAX_TEXT_CHARS).trim()
                require(text.isNotBlank()) {
                    "Aucun texte extractible. Ce PDF est peut-être un scan ou une image."
                }
                return text
            }
        }
    }
}

/** Reads plain text from the main Word document part, without uploading it. */
object BozerDocxImporter {
    private const val MAX_XML_BYTES = 2 * 1024 * 1024
    private const val MAX_TEXT_CHARS = 40_000

    fun read(context: Context, uri: Uri): String {
        val source = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Android n'a pas ouvert le document choisi.")
        source.use { input ->
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.name == "word/document.xml") {
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(4096)
                        var total = 0
                        while (true) {
                            val count = zip.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= MAX_XML_BYTES) { "Le document Word est trop volumineux." }
                            output.write(buffer, 0, count)
                        }
                        val parser = android.util.Xml.newPullParser()
                        parser.setInput(ByteArrayInputStream(output.toByteArray()), "UTF-8")
                        val text = StringBuilder()
                        var insideText = false
                        var event = parser.eventType
                        while (event != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                            when (event) {
                                org.xmlpull.v1.XmlPullParser.START_TAG -> when (parser.name) {
                                    "t" -> insideText = true
                                    "tab" -> text.append('\\t')
                                    "br" -> text.append('\\n')
                                }
                                org.xmlpull.v1.XmlPullParser.TEXT -> if (insideText) {
                                    text.append(parser.text)
                                }
                                org.xmlpull.v1.XmlPullParser.END_TAG -> when (parser.name) {
                                    "t" -> insideText = false
                                    "p" -> text.append('\\n')
                                }
                            }
                            require(text.length <= MAX_TEXT_CHARS) { "Le texte Word dépasse la limite autorisée." }
                            event = parser.next()
                        }
                        return text.toString().trim()
                    }
                    zip.closeEntry()
                }
            }
        }
        throw IllegalArgumentException("Ce fichier ne contient pas de document Word standard.")
    }
}

@Composable
internal fun BozerDocumentsScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("Mon document") }
    var body by remember { mutableStateOf("") }
    var pendingTitle by remember { mutableStateOf("") }
    var pendingBody by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Importe un fichier Word ou rédige un document à exporter.") }

    val openDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val type = context.contentResolver.getType(uri).orEmpty()
                if (type.contains("pdf", ignoreCase = true)) BozerPdfTextImporter.read(context, uri)
                else BozerDocxImporter.read(context, uri)
            }.onSuccess { imported ->
                body = imported
                status = "Texte extrait. Tu peux le corriger avant export."
            }.onFailure { error ->
                status = "Le document n'a pas pu être lu : " + (error.message ?: "erreur inconnue")
            }
        }
    }

    val createDocx = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        )
    ) { uri: Uri? ->
        if (uri == null) {
            status = "Export Word annulé. Aucun fichier n'a été créé."
        } else {
            runCatching { BozerDocxExporter.write(context, uri, pendingTitle, pendingBody) }
                .onSuccess {
                    status = "Fichier Word créé à l'emplacement que tu as choisi."
                    android.widget.Toast.makeText(context, "Document Word enregistré.", android.widget.Toast.LENGTH_LONG).show()
                }
                .onFailure { error ->
                    status = "Le fichier Word n'a pas pu être créé : " + (error.message ?: "erreur inconnue")
                }
        }
    }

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

    Surface(modifier = Modifier.fillMaxSize(), color = Color.Transparent) {
        Column(
            modifier = Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 19.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BozerLivingOrb(size = 27.dp, active = false)
                Text(
                    "‹  DOCUMENTS",
                    modifier = Modifier
                        .background(Color.White.copy(alpha = 0.82f), RoundedCornerShape(15.dp))
                        .padding(horizontal = 13.dp, vertical = 9.dp),
                    color = Color(0xFF4E9186),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                "Créer un document",
                color = Color(0xFF1C3035),
                fontSize = 23.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                "Importe un PDF ou Word, extrait son texte, corrige-le puis exporte en PDF ou DOCX. Tout reste sur le téléphone.",
                color = Color(0xFF71858A),
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
            Button(
                onClick = {
                    openDocument.launch(
                        arrayOf("application/pdf", "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFDDEBE5),
                    contentColor = Color(0xFF202A2F)
                )
            ) {
                Text("Importer un PDF ou Word")
            }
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
            Button(
                onClick = {
                    pendingTitle = title.trim()
                    pendingBody = body.trim()
                    val filename = title.trim()
                        .replace(Regex("[^\\\\p{L}\\\\p{N}-]+"), "_")
                        .trim('_')
                        .take(50)
                        .ifBlank { "Document" } + ".docx"
                    createDocx.launch(filename)
                },
                enabled = title.isNotBlank() && body.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF71858D))
            ) {
                Text("Exporter en Word (.docx)", color = Color.White)
            }
            Text(
                "Les PDF contenant du texte sélectionnable et les DOCX simples sont lus localement. Les PDF scannés sans texte ne sont pas OCR. L'accès est limité aux fichiers choisis.",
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
