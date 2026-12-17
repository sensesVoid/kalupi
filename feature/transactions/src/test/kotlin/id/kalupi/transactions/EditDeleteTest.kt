package id.kalupi.transactions

import androidx.room.Room
import id.kalupi.data.AccountRepository
import id.kalupi.data.BudgetRepository
import id.kalupi.data.TransactionRepository
import id.kalupi.data.mapper.toTransaction
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
import id.kalupi.database.entity.CategoryEntity
import id.kalupi.model.Money
import id.kalupi.model.Transaction
import id.kalupi.model.TransactionKind
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EditDeleteTest {

    private lateinit var db: KalupiDatabase
    private lateinit var transactionRepository: TransactionRepository
    private val viewModels = mutableListOf<ActivityViewModel>()
    private val addViewModels = mutableListOf<AddTransactionViewModel>()

    private val cash = AccountEntity("cash", "Cash", "CASH", 0, null, archived = false)
    private val wallet = AccountEntity("wallet", "Wallet", "EWALLET", 0, null, archived = false)
    private val food = CategoryEntity(
        id = "food", name = "Food", envelopeType = "SPENDABLE", group = "Essentials",
        rolloverEnabled = true, archived = false, goalTargetCentavos = null, goalDate = null,
    )

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        transactionRepository = TransactionRepository(db.transactionDao(), db.accountDao(), db.categoryDao())
    }

    @After fun tearDown() {
        viewModels.forEach { it.close() }
        addViewModels.forEach { it.close() }
        db.close()
    }

    private suspend fun seed() {
        db.accountDao().insert(cash)
        db.accountDao().insert(wallet)
        db.categoryDao().insert(food)
    }

    private fun anExpense(
        accountId: String = "cash",
        id: String = "t1",
        amount: Money = Money.ofPesos(40),
        date: LocalDate = LocalDate.of(2026, 12, 15),
        note: String? = null,
    ) = Transaction(
        id = id,
        accountId = accountId,
        kind = TransactionKind.EXPENSE,
        amount = amount,
        date = date,
        categoryId = "food",
        transferGroupId = null,
        payee = "",
        note = note,
        createdAt = Instant.parse("2026-12-15T10:00:00Z"),
    )

    private fun activityViewModel(): ActivityViewModel =
        ActivityViewModel(transactionRepository).also { viewModels += it }

    private suspend fun addViewModel(initial: Transaction? = null): AddTransactionViewModel {
        val vm = AddTransactionViewModel(
            accountRepository = AccountRepository(db.accountDao()),
            budgetRepository = BudgetRepository(
                db.accountDao(), db.transactionDao(), db.categoryDao(), db.allocationDao(), db.payScheduleDao(),
            ),
            transactionRepository = transactionRepository,
            today = { LocalDate.of(2026, 12, 16) },
            now = { Instant.parse("2026-12-16T10:00:00Z") },
            initial = initial,
        )
        addViewModels += vm
        withTimeout(15_000) { vm.state.first { it.accounts.isNotEmpty() } }
        return vm
    }

    @Test fun `deleting removes the row and undo restores it exactly`() = runBlocking {
        seed()
        transactionRepository.add(anExpense(accountId = "cash", id = "t1", note = "kept"))
        val original = db.transactionDao().all().single()
        val vm = activityViewModel()
        vm.refresh()
        val state = withTimeout(15_000) { vm.state.first { !it.isLoading } }
        assertNull(state.error)
        val row = state.groups.single().rows.single()
        vm.delete(row.transaction)
        assertEquals(0, db.transactionDao().count())
        vm.undoDelete(row.transaction)
        val restored = db.transactionDao().all().single()
        assertEquals(original, restored)
    }

    @Test fun `editing an amount persists it`() = runBlocking {
        seed()
        transactionRepository.add(anExpense(accountId = "cash", id = "t1", amount = Money.ofPesos(40)))
        val original = db.transactionDao().all().single().toTransaction()
        val vm = addViewModel(initial = original)
        vm.setAmount("55")
        assertTrue(vm.save().isSuccess)
        val edited = db.transactionDao().all().single()
        assertEquals(Money.ofPesos(55), edited.amountCentavos.let(Money::ofCentavos))
        assertEquals("t1", edited.id)
        assertEquals(original.createdAt.toString(), edited.createdAt)
    }

    @Test fun `a transfer row cannot be edited, only re-added`() = runBlocking {
        seed()
        val group = "grp-1"
        val date = LocalDate.of(2026, 12, 15)
        val createdAt = Instant.parse("2026-12-15T10:00:00Z")
        val out = Transaction(
            id = "out", accountId = "cash", kind = TransactionKind.TRANSFER_OUT,
            amount = Money.ofPesos(60), date = date, categoryId = null,
            transferGroupId = group, payee = "", note = null, createdAt = createdAt,
        )
        val into = out.copy(id = "in", accountId = "wallet", kind = TransactionKind.TRANSFER_IN)
        transactionRepository.addTransfer(out, into)
        val vm = addViewModel(initial = out)
        assertTrue(vm.state.value.isTransferLocked)
        assertFalse(vm.state.value.canSave)
        assertThrows(IllegalArgumentException::class.java) { runBlocking { vm.save() } }
        assertEquals(2, db.transactionDao().count())
        assertEquals(60_00L, db.transactionDao().all().sumOf { it.amountCentavos } / 2)
    }

    @Test fun `an edit persists the other fields too`() = runBlocking {
        seed()
        transactionRepository.add(anExpense(accountId = "cash", id = "t1", note = null))
        val original = db.transactionDao().all().single().toTransaction()
        val vm = addViewModel(initial = original)
        vm.setNote("Lunch")
        vm.setDate(LocalDate.of(2026, 12, 14))
        assertTrue(vm.save().isSuccess)
        val edited = db.transactionDao().all().single()
        assertEquals("Lunch", edited.note)
        assertEquals("2026-12-14", edited.date)
        assertEquals("t1", edited.id)
        assertEquals(original.createdAt.toString(), edited.createdAt)
        assertEquals("food", edited.categoryId)
    }
}
