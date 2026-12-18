package id.kalupi.settings

import androidx.room.Room
import id.kalupi.data.AccountRepository
import id.kalupi.data.BudgetRepository
import id.kalupi.data.ImportRepository
import id.kalupi.data.TransactionRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
import id.kalupi.database.entity.CategoryEntity
import id.kalupi.database.entity.TransactionEntity
import id.kalupi.model.TransactionKind
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// Robolectric ships a JUnit 4 runner bridged to the JUnit Platform by the vintage engine; assertions are Jupiter per controller rule 3.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ImportViewModelTest {

    private lateinit var db: KalupiDatabase
    private lateinit var importRepository: ImportRepository
    private lateinit var accountRepository: AccountRepository
    private lateinit var budgetRepository: BudgetRepository
    private val viewModels = mutableListOf<ImportViewModel>()

    private val now: Instant = Instant.parse("2026-12-18T10:00:00Z")

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        importRepository = ImportRepository(db)
        accountRepository = AccountRepository(db.accountDao())
        budgetRepository = BudgetRepository(
            accountDao = db.accountDao(),
            transactionDao = db.transactionDao(),
            categoryDao = db.categoryDao(),
            allocationDao = db.allocationDao(),
            payScheduleDao = db.payScheduleDao(),
        )
        runBlocking {
            db.accountDao().insert(AccountEntity("bank", "Bank", "BANK", 0, null, archived = false))
            db.categoryDao().insert(
                CategoryEntity(
                    id = "food", name = "Food", envelopeType = "SPENDABLE", group = "Essentials",
                    rolloverEnabled = false, archived = false, goalTargetCentavos = null, goalDate = null,
                ),
            )
        }
    }

    @After fun tearDown() {
        viewModels.forEach { it.close() }
        db.close()
    }

    private suspend fun viewModel(): ImportViewModel {
        val vm = ImportViewModel(
            importRepository = importRepository,
            accountRepository = accountRepository,
            budgetRepository = budgetRepository,
            now = { now },
        )
        viewModels += vm
        withTimeout(15_000) { vm.state.first { it.accounts.isNotEmpty() } }
        return vm
    }

    @Test fun `loadCsv sets headers and rows and defaults the mapping`() = runBlocking {
        val vm = viewModel()
        vm.loadCsv("date,amount,description\n2026-12-15,-500.00,Grocery\n2026-12-16,-300.00,Dining")
        val state = vm.state.value
        assertEquals(listOf("date", "amount", "description"), state.headers)
        assertEquals(
            listOf(listOf("2026-12-15", "-500.00", "Grocery"), listOf("2026-12-16", "-300.00", "Dining")),
            state.rows,
        )
        assertEquals(0, state.dateColumn)
        assertEquals(1, state.amountColumn)
        assertEquals(2, state.descriptionColumn)
    }

    @Test fun `refreshPreview marks a duplicate and leaves the other row`() = runBlocking {
        db.transactionDao().insert(
            TransactionEntity(
                id = "t1", accountId = "bank", kind = TransactionKind.EXPENSE.name,
                amountCentavos = 50_000, date = "2026-12-15", categoryId = "food",
                transferGroupId = null, payee = "Grocery", note = null,
                createdAt = Instant.parse("2026-12-10T00:00:00Z").toString(),
            ),
        )
        val vm = viewModel()
        vm.loadCsv("date,amount,description\n2026-12-15,-500.00,Grocery\n2026-12-16,-300.00,Dining")
        vm.refreshPreview()
        val candidates = withTimeout(15_000) { vm.state.first { it.candidates.size == 2 } }.candidates
        assertTrue(candidates[0].isDuplicate)
        assertFalse(candidates[1].isDuplicate)
        assertEquals(1, vm.state.value.importable.size)
    }

    @Test fun `commit imports the non-duplicates and reverseLast removes them`() = runBlocking {
        val vm = viewModel()
        vm.loadCsv("date,amount,description\n2026-12-15,-500.00,Grocery\n2026-12-16,-300.00,Dining")
        vm.setCategory("food")
        vm.refreshPreview()
        withTimeout(15_000) { vm.state.first { it.candidates.size == 2 } }

        vm.commit()
        val committed = withTimeout(15_000) { vm.state.first { it.lastBatchId != null && !it.isBusy } }
        val batchId = committed.lastBatchId!!
        assertEquals("2 transactions imported", committed.message)
        assertEquals(2, db.transactionDao().byImportBatch(batchId).size)

        vm.reverseLast()
        val reversed = withTimeout(15_000) { vm.state.first { it.lastBatchId == null && !it.isBusy && it.message == "2 transactions undone" } }
        assertEquals(0, db.transactionDao().byImportBatch(batchId).size)
        assertNull(reversed.lastBatchId)
    }

    @Test fun `a junk row is skipped without throwing`() = runBlocking {
        val vm = viewModel()
        vm.loadCsv("date,amount,description\nnope,garbage,X\n2026-12-15,-500.00,Fine")
        vm.refreshPreview()
        val candidates = withTimeout(15_000) { vm.state.first { it.candidates.isNotEmpty() } }.candidates
        assertEquals(listOf("Fine"), candidates.map { it.payee })
    }
}
