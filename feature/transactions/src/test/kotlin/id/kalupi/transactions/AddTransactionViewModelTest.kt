package id.kalupi.transactions

import androidx.room.Room
import id.kalupi.data.AccountRepository
import id.kalupi.data.BudgetRepository
import id.kalupi.data.TransactionRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.dao.TransactionDao
import id.kalupi.database.entity.AccountEntity
import id.kalupi.database.entity.CategoryEntity
import id.kalupi.database.entity.TransactionEntity
import id.kalupi.model.Money
import id.kalupi.model.Transaction
import id.kalupi.model.TransactionKind
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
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
class AddTransactionViewModelTest {

    private lateinit var db: KalupiDatabase
    private lateinit var accountRepository: AccountRepository
    private lateinit var budgetRepository: BudgetRepository
    private lateinit var transactionRepository: TransactionRepository
    private val viewModels = mutableListOf<AddTransactionViewModel>()

    private val cash = AccountEntity("cash", "Cash", "CASH", 0, null, archived = false)
    private val wallet = AccountEntity("wallet", "Wallet", "EWALLET", 0, null, archived = false)
    private val card = AccountEntity("card", "Card", "CREDIT_LINE", 0, "debt-1", archived = false)
    private val food = CategoryEntity(
        id = "food",
        name = "Food",
        envelopeType = "SPENDABLE",
        group = "Essentials",
        rolloverEnabled = true,
        archived = false,
        goalTargetCentavos = null,
        goalDate = null,
    )

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        accountRepository = AccountRepository(db.accountDao())
        budgetRepository = BudgetRepository(
            db.accountDao(), db.transactionDao(), db.categoryDao(), db.allocationDao(), db.payScheduleDao(),
        )
        transactionRepository = TransactionRepository(db.transactionDao(), db.accountDao(), db.categoryDao())
    }

    @After fun tearDown() {
        viewModels.forEach { it.close() }
        db.close()
    }

    private suspend fun seed(accounts: List<AccountEntity>) {
        val existingAccounts = db.accountDao().all().mapTo(mutableSetOf()) { it.id }
        accounts.filter { it.id !in existingAccounts }.forEach { db.accountDao().insert(it) }
        if (db.categoryDao().all().none { it.id == food.id }) {
            db.categoryDao().insert(food)
        }
    }

    private suspend fun viewModel(accounts: List<AccountEntity> = listOf(cash)): AddTransactionViewModel {
        seed(accounts)
        val vm = AddTransactionViewModel(
            accountRepository = accountRepository,
            budgetRepository = budgetRepository,
            transactionRepository = transactionRepository,
            today = { LocalDate.of(2026, 12, 16) },
            now = { Instant.parse("2026-12-16T10:00:00Z") },
        )
        viewModels += vm
        withTimeout(15_000) { vm.state.first { it.accounts.isNotEmpty() } }
        return vm
    }

    private suspend fun envelopeAvailable(categoryId: String): Money =
        budgetRepository.observeEnvelopes().first().single { it.category.id == categoryId }.available

    private fun anExpense(accountId: String) = Transaction(
        id = "seed-txn-1",
        accountId = accountId,
        kind = TransactionKind.EXPENSE,
        amount = Money.ofPesos(10),
        date = LocalDate.of(2026, 12, 15),
        categoryId = "food",
        transferGroupId = null,
        payee = "",
        note = null,
        createdAt = Instant.parse("2026-12-15T10:00:00Z"),
    )

    @Test fun `an expense saves with its category and leaves ready to assign untouched`() = runBlocking {
        val vm = viewModel() // one account, one spendable category
        vm.setAmount("40")
        vm.setCategory("food")
        assertTrue(vm.save().isSuccess)
        assertEquals(1, db.transactionDao().count())
        assertEquals(Money.ofPesos(-40), envelopeAvailable("food"))
        // netCashable − ₱40 and available − ₱40 cancel: nothing was assigned or left over.
        assertEquals(Money.ZERO, budgetRepository.observeHome().first().readyToAssign)
    }

    @Test fun `a credit line income cannot be saved`() {
        runBlocking {
            val vm = viewModel(accounts = listOf(cash, card)) // card is CREDIT_LINE
            vm.setAction(AddAction.INCOME)
            vm.setAccount("card")
            vm.setAmount("100")
            // canSave is true (INCOME needs no category), so the rejection must come from SignRules.
            assertTrue(vm.state.value.canSave)
            assertThrows(IllegalArgumentException::class.java) { runBlocking { vm.save() } }
        }
    }

    @Test fun `a transfer saves two legs and refuses the same account twice`() = runBlocking {
        val vm = viewModel(accounts = listOf(cash, wallet))
        vm.setAction(AddAction.TRANSFER)
        vm.setAccount("cash")
        vm.setToAccount("cash")
        assertFalse(vm.state.value.canSave)
        vm.setToAccount("wallet")
        vm.setAmount("200")
        assertTrue(vm.save().isSuccess)
        assertEquals(2, db.transactionDao().count())
        val rows = db.transactionDao().all()
        val out = rows.single { it.kind == TransactionKind.TRANSFER_OUT.name }
        val into = rows.single { it.kind == TransactionKind.TRANSFER_IN.name }
        assertEquals("cash", out.accountId)
        assertEquals("wallet", into.accountId)
        assertEquals(20_000L, out.amountCentavos)
        assertEquals(out.amountCentavos, into.amountCentavos)
        assertEquals("2026-12-16", out.date)
        assertEquals(out.date, into.date)
        assertTrue(out.transferGroupId != null)
        assertEquals(out.transferGroupId, into.transferGroupId)
        assertNull(out.categoryId)
        assertNull(into.categoryId)
    }

    @Test fun `an expense without a category cannot be saved`() = runBlocking {
        val vm = viewModel()
        vm.setAmount("40")
        assertFalse(vm.state.value.canSave)
    }

    @Test fun `the default account is the one the last transaction used`() = runBlocking {
        seed(listOf(cash, wallet))
        transactionRepository.add(anExpense(accountId = "wallet"))
        val vm = viewModel(accounts = listOf(cash, wallet))
        assertEquals("wallet", vm.state.value.accountId)
    }

    @Test fun `the note stays hidden until revealed`() = runBlocking {
        val vm = viewModel()
        assertFalse(vm.state.value.noteVisible)
        vm.revealNote()
        assertTrue(vm.state.value.noteVisible)
    }

    @Test fun `income saves with no category`() = runBlocking {
        val vm = viewModel()
        vm.setAction(AddAction.INCOME)
        vm.setAmount("100")
        assertTrue(vm.state.value.canSave)
        assertTrue(vm.save().isSuccess)
        val row = db.transactionDao().all().single()
        assertEquals(TransactionKind.INCOME.name, row.kind)
        assertNull(row.categoryId)
    }

    @Test fun `switching to income clears the chosen category`() = runBlocking {
        val vm = viewModel()
        vm.setCategory("food")
        vm.setAction(AddAction.INCOME)
        assertNull(vm.state.value.categoryId)
    }

    @Test fun `amount edges are rejected or parsed`() = runBlocking {
        val vm = viewModel()
        vm.setCategory("food")
        for (bad in listOf("0", "-5", "1.234")) {
            vm.setAmount(bad)
            assertFalse(vm.state.value.canSave, "amount $bad should not be savable")
        }
        vm.setAmount("₱1,000.00")
        assertEquals(Money.ofPesos(1000), vm.state.value.amount)
        assertTrue(vm.state.value.canSave)
    }

    @Test fun `a blank note is stored as null and a real note is kept`() = runBlocking {
        val vm = viewModel()
        vm.setAmount("40")
        vm.setCategory("food")
        vm.revealNote()
        vm.setNote("   ")
        assertTrue(vm.save().isSuccess)
        assertNull(db.transactionDao().all().single().note)
        vm.setAmount("41")
        vm.setNote("Lunch")
        assertTrue(vm.save().isSuccess)
        assertEquals("Lunch", db.transactionDao().all().single { it.amountCentavos == 4_100L }.note)
    }

    @Test fun `a double tap on save inserts once`() = runBlocking {
        seed(listOf(cash))
        val slowRepository = TransactionRepository(
            SlowInsertDao(db.transactionDao()), db.accountDao(), db.categoryDao(),
        )
        val vm = AddTransactionViewModel(
            accountRepository = accountRepository,
            budgetRepository = budgetRepository,
            transactionRepository = slowRepository,
            today = { LocalDate.of(2026, 12, 16) },
            now = { Instant.parse("2026-12-16T10:00:00Z") },
        )
        viewModels += vm
        withTimeout(15_000) { vm.state.first { it.accounts.isNotEmpty() } }
        vm.setAmount("40")
        vm.setCategory("food")
        val first = async(start = CoroutineStart.UNDISPATCHED) { vm.save() }
        // The first save claimed the sheet and is suspended in the write; the second tap must not insert.
        assertFalse(vm.state.value.canSave)
        val second = vm.save()
        assertTrue(second.isFailure)
        assertTrue(first.await().isSuccess)
        assertEquals(1, db.transactionDao().count())
    }

    private class SlowInsertDao(private val delegate: TransactionDao) : TransactionDao by delegate {
        override suspend fun insert(transaction: TransactionEntity) {
            delay(200)
            delegate.insert(transaction)
        }
    }
}
