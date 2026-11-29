package ai.bozer.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val BusinessInk = Color(0xFF1C3035)
private val BusinessMuted = Color(0xFF71858A)
private val BusinessPearl = Color(0xEDFFFEFA)
private val BusinessLine = Color(0xFFD8E5E0)
private val BusinessAccent = Color(0xFF4E9186)

data class BozerBusinessEntry(
    val id: Long,
    val kind: String,
    val title: String,
    val counterparty: String,
    val amount: Long,
    val paymentMethod: String,
    val createdAt: Long
)

data class BozerBusinessTotals(
    val income: Long,
    val expenses: Long,
    val count: Int
) {
    val balance: Long get() = income - expenses
}

/**
 * Separate, local-only ledger. It does not share or alter BOZER chat data.
 * Amounts are stored as whole XOF/FCFA units.
 */
class BozerBusinessStore(
    context: Context,
    databaseName: String = "bozer_business.db"
) : SQLiteOpenHelper(context.applicationContext, databaseName, null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE business_entries (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                kind TEXT NOT NULL CHECK(kind IN ('SALE','EXPENSE')),
                title TEXT NOT NULL,
                counterparty TEXT NOT NULL DEFAULT '',
                amount INTEGER NOT NULL CHECK(amount > 0),
                payment_method TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )"""
        )
        db.execSQL("CREATE INDEX business_entries_created_idx ON business_entries(created_at DESC)")
        db.execSQL("CREATE INDEX business_entries_kind_idx ON business_entries(kind)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun add(
        kind: String,
        title: String,
        counterparty: String,
        amount: Long,
        paymentMethod: String
    ): Long {
        require(kind == "SALE" || kind == "EXPENSE") { "Type d'opération invalide." }
        val cleanTitle = title.trim().take(100)
        require(cleanTitle.isNotBlank()) { "Indique un libellé." }
        require(amount in 1L..1_000_000_000_000L) { "Le montant doit être positif et valide." }
        val cleanCounterparty = counterparty.trim().take(100)
        val cleanMethod = paymentMethod.trim().take(40)
        val values = ContentValues().apply {
            put("kind", kind)
            put("title", cleanTitle)
            put("counterparty", cleanCounterparty)
            put("amount", amount)
            put("payment_method", cleanMethod)
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insertOrThrow("business_entries", null, values)
    }

    fun entries(limit: Int = 100): List<BozerBusinessEntry> {
        val result = mutableListOf<BozerBusinessEntry>()
        readableDatabase.query(
            "business_entries",
            arrayOf("id", "kind", "title", "counterparty", "amount", "payment_method", "created_at"),
            null, null, null, null, "created_at DESC, id DESC",
            limit.coerceIn(1, 10_000).toString()
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += BozerBusinessEntry(
                    id = cursor.getLong(0),
                    kind = cursor.getString(1),
                    title = cursor.getString(2),
                    counterparty = cursor.getString(3),
                    amount = cursor.getLong(4),
                    paymentMethod = cursor.getString(5),
                    createdAt = cursor.getLong(6)
                )
            }
        }
        return result
    }

    fun totals(startInclusive: Long, endExclusive: Long): BozerBusinessTotals {
        readableDatabase.rawQuery(
            """SELECT
                COALESCE(SUM(CASE WHEN kind = 'SALE' THEN amount ELSE 0 END), 0),
                COALESCE(SUM(CASE WHEN kind = 'EXPENSE' THEN amount ELSE 0 END), 0),
                COUNT(*)
                FROM business_entries WHERE created_at >= ? AND created_at < ?""",
            arrayOf(startInclusive.toString(), endExclusive.toString())
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return BozerBusinessTotals(cursor.getLong(0), cursor.getLong(1), cursor.getInt(2))
            }
        }
        return BozerBusinessTotals(0L, 0L, 0)
    }

    fun delete(id: Long): Boolean =
        id > 0L && writableDatabase.delete("business_entries", "id = ?", arrayOf(id.toString())) > 0
}

private fun businessDayRange(): Pair<Long, Long> {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    return today.atStartOfDay(zone).toInstant().toEpochMilli() to
        today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
}

private fun businessMonthRange(): Pair<Long, Long> {
    val zone = ZoneId.systemDefault()
    val month = LocalDate.now(zone).withDayOfMonth(1)
    return month.atStartOfDay(zone).toInstant().toEpochMilli() to
        month.plusMonths(1).atStartOfDay(zone).toInstant().toEpochMilli()
}

private fun formatBusinessAmount(amount: Long): String =
    NumberFormat.getIntegerInstance(Locale.FRANCE).format(amount) + " FCFA"

private fun formatBusinessDate(time: Long): String =
    Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm", Locale.FRANCE))

private object BozerBusinessExport {
    fun writeCsv(context: Context, uri: Uri, entries: List<BozerBusinessEntry>) {
        val output = context.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Android n'a pas ouvert le fichier choisi.")
        output.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write("\uFEFF")
            writer.write("reference;type;libelle;client_ou_fournisseur;montant_fcfa;moyen;date")
            writer.newLine()
            entries.asReversed().forEach { entry ->
                val values = listOf(
                    entry.id.toString(),
                    if (entry.kind == "SALE") "RECETTE" else "DEPENSE",
                    entry.title,
                    entry.counterparty,
                    entry.amount.toString(),
                    entry.paymentMethod,
                    formatBusinessDate(entry.createdAt)
                )
                writer.write(values.joinToString(";") { csvField(it) })
                writer.newLine()
            }
        }
    }

    private fun csvField(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""

    fun writeReceipt(context: Context, uri: Uri, entry: BozerBusinessEntry) {
        require(entry.kind == "SALE") { "Un reçu ne peut être créé que pour une recette." }
        val document = PdfDocument()
        val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(32, 42, 47)
            textSize = 25f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(70, 88, 96)
            textSize = 15f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(48, 59, 64)
            textSize = 14f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(112, 128, 135)
            textSize = 10f
        }
        val canvas = page.canvas
        canvas.drawText("BOZER BUSINESS", 54f, 76f, titlePaint)
        canvas.drawText("REÇU DE VENTE — SUIVI INTERNE", 54f, 125f, headingPaint)
        canvas.drawLine(54f, 145f, 541f, 145f, mutedPaint)
        canvas.drawText("Référence : BZ-" + entry.id, 54f, 185f, bodyPaint)
        canvas.drawText("Date : " + formatBusinessDate(entry.createdAt), 54f, 220f, bodyPaint)
        canvas.drawText("Client : " + entry.counterparty.ifBlank { "Non renseigné" }.take(65), 54f, 275f, bodyPaint)
        canvas.drawText("Désignation : " + entry.title.take(65), 54f, 315f, bodyPaint)
        canvas.drawLine(54f, 355f, 541f, 355f, mutedPaint)
        canvas.drawText("Montant enregistré", 54f, 395f, headingPaint)
        canvas.drawText(formatBusinessAmount(entry.amount), 54f, 435f, titlePaint)
        canvas.drawText("Moyen indiqué : " + entry.paymentMethod.ifBlank { "Non renseigné" }, 54f, 480f, bodyPaint)
        canvas.drawLine(54f, 530f, 541f, 530f, mutedPaint)
        canvas.drawText("Document de suivi interne généré localement par BOZER.", 54f, 565f, mutedPaint)
        canvas.drawText("Ce reçu ne constitue pas une facture fiscale certifiée.", 54f, 585f, mutedPaint)
        document.finishPage(page)
        try {
            val output = context.contentResolver.openOutputStream(uri)
                ?: throw IllegalStateException("Android n'a pas ouvert le fichier choisi.")
            output.use { document.writeTo(it) }
        } finally {
            document.close()
        }
    }
}

@Composable
internal fun BozerBusinessScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { BozerBusinessStore(context) }
    DisposableEffect(store) {
        onDispose { store.close() }
    }

    val todayRange = remember { businessDayRange() }
    val monthRange = remember { businessMonthRange() }
    var entries by remember { mutableStateOf(store.entries()) }
    var todayTotals by remember { mutableStateOf(store.totals(todayRange.first, todayRange.second)) }
    var monthTotals by remember { mutableStateOf(store.totals(monthRange.first, monthRange.second)) }
    var filter by remember { mutableStateOf("ALL") }
    var dialogKind by remember { mutableStateOf("SALE") }
    var entryDialogOpen by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var counterparty by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf("Espèces") }
    var formError by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<BozerBusinessEntry?>(null) }
    var receiptEntry by remember { mutableStateOf<BozerBusinessEntry?>(null) }
    var exportStatus by remember { mutableStateOf("") }

    fun refresh() {
        entries = store.entries()
        todayTotals = store.totals(todayRange.first, todayRange.second)
        monthTotals = store.totals(monthRange.first, monthRange.second)
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri == null) {
            exportStatus = "Export CSV annulé."
        } else {
            runCatching { BozerBusinessExport.writeCsv(context, uri, store.entries(10_000)) }
                .onSuccess { exportStatus = "Registre exporté en CSV." }
                .onFailure { error ->
                    exportStatus = "Export impossible : " + (error.message ?: "erreur inconnue")
                }
        }
    }

    val receiptLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        val selected = receiptEntry
        receiptEntry = null
        if (uri == null || selected == null) {
            exportStatus = "Création du reçu annulée."
        } else {
            runCatching { BozerBusinessExport.writeReceipt(context, uri, selected) }
                .onSuccess { exportStatus = "Reçu PDF créé à l'emplacement choisi." }
                .onFailure { error ->
                    exportStatus = "Reçu impossible : " + (error.message ?: "erreur inconnue")
                }
        }
    }

    val visibleEntries = entries.filter {
        filter == "ALL" || (filter == "SALE" && it.kind == "SALE") ||
            (filter == "EXPENSE" && it.kind == "EXPENSE")
    }

    Surface(modifier = Modifier.fillMaxSize(), color = BusinessPearl) {
        Column(
            modifier = Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 15.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                BozerLivingOrb(size = 27.dp, active = false)
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text("BOZER BUSINESS", color = BusinessInk, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.1.sp)
                    Text("Gestion simple de ton activité", color = BusinessMuted, fontSize = 12.sp)
                }
                TextButton(onClick = onClose) { Text("Fermer", color = BusinessAccent) }
            }

            Text("Aujourd'hui", color = BusinessInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                BusinessMetric("Recettes", todayTotals.income, Modifier.weight(1f))
                BusinessMetric("Dépenses", todayTotals.expenses, Modifier.weight(1f))
                BusinessMetric("Solde", todayTotals.balance, Modifier.weight(1f))
            }
            Text(
                "Ce mois : " + formatBusinessAmount(monthTotals.income) + " de recettes · " +
                    formatBusinessAmount(monthTotals.expenses) + " de dépenses",
                color = BusinessMuted, fontSize = 11.sp
            )

            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Button(
                    onClick = {
                        dialogKind = "SALE"
                        title = ""; counterparty = ""; amountText = ""; paymentMethod = "Espèces"
                        formError = ""; entryDialogOpen = true
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BusinessInk)
                ) { Text("＋ Recette", color = Color.White) }
                Button(
                    onClick = {
                        dialogKind = "EXPENSE"
                        title = ""; counterparty = ""; amountText = ""; paymentMethod = "Espèces"
                        formError = ""; entryDialogOpen = true
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE4EAEC), contentColor = BusinessInk)
                ) { Text("＋ Dépense") }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Historique", color = BusinessInk, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Text("Dernières " + entries.size + " opérations", color = BusinessMuted, fontSize = 10.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = filter == "ALL", onClick = { filter = "ALL" }, label = { Text("Tout") })
                FilterChip(selected = filter == "SALE", onClick = { filter = "SALE" }, label = { Text("Recettes") })
                FilterChip(selected = filter == "EXPENSE", onClick = { filter = "EXPENSE" }, label = { Text("Dépenses") })
            }

            if (visibleEntries.isEmpty()) {
                Text("Aucune opération enregistrée. Ajoute ta première recette ou dépense.", color = BusinessMuted, fontSize = 12.sp)
            } else {
                visibleEntries.forEach { entry ->
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .background(Color.White, RoundedCornerShape(15.dp))
                            .border(1.dp, BusinessLine, RoundedCornerShape(15.dp))
                            .padding(horizontal = 13.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (entry.kind == "SALE") "RECETTE" else "DÉPENSE",
                                color = if (entry.kind == "SALE") Color(0xFF267A61) else Color(0xFF9A6648),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                (if (entry.kind == "SALE") "+" else "−") + formatBusinessAmount(entry.amount),
                                color = BusinessInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(entry.title, color = BusinessInk, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        val party = entry.counterparty.takeIf { it.isNotBlank() }?.let { " · " + it }.orEmpty()
                        Text(
                            formatBusinessDate(entry.createdAt) + party +
                                if (entry.paymentMethod.isNotBlank()) " · " + entry.paymentMethod else "",
                            color = BusinessMuted, fontSize = 10.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (entry.kind == "SALE") {
                                TextButton(onClick = {
                                    receiptEntry = entry
                                    receiptLauncher.launch("Recu-BOZER-" + entry.id + ".pdf")
                                }) { Text("Reçu PDF", color = BusinessAccent, fontSize = 11.sp) }
                            }
                            TextButton(onClick = { pendingDelete = entry }) {
                                Text("Supprimer", color = Color(0xFF9B6257), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            Button(
                onClick = { exportCsvLauncher.launch("Registre-BOZER-Business.csv") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(13.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE4EAEC), contentColor = BusinessInk)
            ) { Text("Exporter le registre en CSV") }
            if (exportStatus.isNotBlank()) {
                Text(exportStatus, color = BusinessMuted, fontSize = 11.sp)
            }
            Text(
                "Données conservées sur ce téléphone. BOZER enregistre les opérations que tu déclares ; il ne reçoit ni ne transfère aucun paiement.",
                color = BusinessMuted, fontSize = 10.sp
            )
            Spacer(Modifier.height(12.dp))
        }
    }

    if (entryDialogOpen) {
        AlertDialog(
            onDismissRequest = { entryDialogOpen = false },
            title = { Text(if (dialogKind == "SALE") "Enregistrer une recette" else "Enregistrer une dépense") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title, onValueChange = { title = it.take(100) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(if (dialogKind == "SALE") "Vente / produit / service" else "Motif de la dépense") }
                    )
                    OutlinedTextField(
                        value = counterparty, onValueChange = { counterparty = it.take(100) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("Client ou fournisseur (facultatif)") }
                    )
                    OutlinedTextField(
                        value = amountText, onValueChange = { amountText = it.filter(Char::isDigit).take(13) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Text("Montant total en FCFA") }
                    )
                    Text("Moyen indiqué", color = BusinessMuted, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf("Espèces", "Mobile Money", "Autre").forEach { method ->
                            FilterChip(
                                selected = paymentMethod == method,
                                onClick = { paymentMethod = method },
                                label = { Text(method, fontSize = 10.sp) }
                            )
                        }
                    }
                    if (formError.isNotBlank()) Text(formError, color = Color(0xFF9B5148), fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val amount = amountText.toLongOrNull()
                    if (title.isBlank()) {
                        formError = "Indique un libellé."
                    } else if (amount == null || amount <= 0L) {
                        formError = "Indique un montant positif en FCFA."
                    } else {
                        runCatching {
                            store.add(dialogKind, title, counterparty, amount, paymentMethod)
                        }.onSuccess {
                            refresh()
                            entryDialogOpen = false
                        }.onFailure { error ->
                            formError = error.message ?: "L'opération n'a pas été enregistrée."
                        }
                    }
                }) { Text("Enregistrer") }
            },
            dismissButton = {
                TextButton(onClick = { entryDialogOpen = false }) { Text("Annuler") }
            }
        )
    }

    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Supprimer cette opération ?") },
            text = { Text("Cette opération sera retirée du registre local. Cette action ne peut pas être annulée.") },
            confirmButton = {
                TextButton(onClick = {
                    if (store.delete(entry.id)) refresh()
                    pendingDelete = null
                }) { Text("Supprimer") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Annuler") }
            }
        )
    }
}

@Composable
private fun BusinessMetric(label: String, value: Long, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(Color.White, RoundedCornerShape(13.dp))
            .border(1.dp, BusinessLine, RoundedCornerShape(13.dp))
            .padding(horizontal = 9.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(label, color = BusinessMuted, fontSize = 10.sp)
        Text(
            formatBusinessAmount(value),
            color = BusinessInk,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2
        )
    }
}
