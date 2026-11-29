package ai.bozer.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class BozerBusinessInstrumentedTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val databaseName = "bozer-business-test-" + UUID.randomUUID() + ".db"
    private lateinit var store: BozerBusinessStore

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
        store = BozerBusinessStore(context, databaseName)
    }

    @After
    fun tearDown() {
        store.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun recordsAndSeparatesIncomeFromExpenses() {
        val start = System.currentTimeMillis() - 5_000L
        val saleId = store.add("SALE", "Réparation écran", "Client A", 12_500L, "Espèces")
        store.add("EXPENSE", "Achat pièce", "Fournisseur B", 4_000L, "Mobile Money")
        val end = System.currentTimeMillis() + 5_000L

        val totals = store.totals(start, end)
        assertTrue(saleId > 0L)
        assertEquals(12_500L, totals.income)
        assertEquals(4_000L, totals.expenses)
        assertEquals(8_500L, totals.balance)
        assertEquals(2, totals.count)
        assertEquals(2, store.entries().size)
    }

    @Test
    fun invalidLedgerEntriesAreRejectedAndDeletionIsExplicit() {
        try {
            store.add("SALE", " ", "", 100L, "Espèces")
            throw AssertionError("Un libellé vide aurait dû être refusé.")
        } catch (_: IllegalArgumentException) {
            // Expected validation.
        }

        try {
            store.add("EXPENSE", "Transport", "", 0L, "Espèces")
            throw AssertionError("Un montant nul aurait dû être refusé.")
        } catch (_: IllegalArgumentException) {
            // Expected validation.
        }

        val id = store.add("SALE", "Accessoire", "", 500L, "Espèces")
        assertTrue(store.delete(id))
        assertFalse(store.entries().any { it.id == id })
    }
}
