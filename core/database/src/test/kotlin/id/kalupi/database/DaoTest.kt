package id.kalupi.database

import androidx.room.Room
import id.kalupi.database.entity.AccountEntity
import id.kalupi.database.entity.AllocationEntity
import id.kalupi.database.entity.TransactionEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// R3: DAO tests run on the JVM under Robolectric, not on a device. The runner is JUnit 4
// (that is what Robolectric ships), bridged to the JUnit Platform by the vintage engine;
// assertions are Jupiter per controller rule 10.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DaoTest {

    private lateinit var db: KalupiDatabase
    private var nextTxnId = 0

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            KalupiDatabase::class.java,
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `balance query sums signed deltas onto the opening balance`() = runBlocking {
        db.accountDao().insert(accountEntity("gcash", opening = 0))
        db.transactionDao().insertAll(
            listOf(txn("gcash", "INCOME", 500000), txn("gcash", "EXPENSE", 120000)),
        )
        assertEquals(380000L, db.accountDao().balances().single().centavos)
    }

    @Test
    fun `a credit line balance reads negative when money is owed`() = runBlocking {
        db.accountDao().insert(accountEntity("card", type = "CREDIT_LINE", opening = 0))
        db.transactionDao().insert(txn("card", "EXPENSE", 100000))
        assertEquals(-100000L, db.accountDao().balances().single().centavos)
    }

    @Test
    fun `an account with no transactions reads its opening balance`() = runBlocking {
        db.accountDao().insert(accountEntity("bank", opening = 250000))
        assertEquals(250000L, db.accountDao().balances().single().centavos)
    }

    @Test
    fun `every kind moves the balance in its signed direction`() = runBlocking {
        db.accountDao().insert(accountEntity("bank", opening = 1000000))
        db.transactionDao().insertAll(
            listOf(
                txn("bank", "INCOME", 100000),
                txn("bank", "REFUND", 10000),
                txn("bank", "TRANSFER_IN", 20000),
                txn("bank", "LOAN_PROCEEDS", 30000),
                txn("bank", "ADJUSTMENT_INCREASE", 4000),
                txn("bank", "EXPENSE", 50000),
                txn("bank", "TRANSFER_OUT", 6000),
                txn("bank", "DEBT_PAYMENT", 7000),
                txn("bank", "ADJUSTMENT_DECREASE", 800),
            ),
        )
        // 1000000 + (100000+10000+20000+30000+4000) - (50000+6000+7000+800)
        assertEquals(1100200L, db.accountDao().balances().single().centavos)
    }

    @Test
    fun `transactionsFor returns only the category inside the date range`() = runBlocking {
        db.accountDao().insert(accountEntity("gcash"))
        val inRange = listOf(
            txn("gcash", "EXPENSE", 1000, categoryId = "food", date = "2026-12-01"),
            txn("gcash", "EXPENSE", 2000, categoryId = "food", date = "2026-12-15"),
            txn("gcash", "EXPENSE", 4000, categoryId = "food", date = "2026-12-31"),
        )
        db.transactionDao().insertAll(
            inRange + listOf(
                txn("gcash", "EXPENSE", 8000, categoryId = "food", date = "2026-11-30"),
                txn("gcash", "EXPENSE", 16000, categoryId = "rent", date = "2026-12-15"),
                txn("gcash", "EXPENSE", 32000, categoryId = "food", date = "2027-01-01"),
            ),
        )
        val found = db.transactionDao().transactionsFor("food", "2026-12-01", "2026-12-31")
        assertEquals(inRange.map { it.id }.toSet(), found.map { it.id }.toSet())
        assertEquals(7000L, found.sumOf { it.amountCentavos })
    }

    @Test
    fun `allocationsUpTo returns only periods up to the given period`() = runBlocking {
        db.allocationDao().insertAll(
            listOf(
                AllocationEntity("food", "2026-11-16", 500000),
                AllocationEntity("food", "2026-12-01", 250000),
                AllocationEntity("rent", "2026-12-16", 900000),
                AllocationEntity("food", "2027-01-01", 123456),
            ),
        )
        val found = db.allocationDao().allocationsUpTo("2026-12-16")
        assertEquals(3, found.size)
        assertEquals(1650000L, found.sumOf { it.assignedCentavos })
    }

    @Test
    fun `balance query plan uses the account index`() = runBlocking {
        db.accountDao().insert(accountEntity("gcash"))
        db.transactionDao().insert(txn("gcash", "INCOME", 1000))
        // Same join/group shape as AccountDao.balances(); the CASE expression cannot change the plan.
        val plan = StringBuilder()
        db.openHelper.writableDatabase.query(
            "EXPLAIN QUERY PLAN SELECT a.id AS accountId, " +
                "a.openingBalanceCentavos + COALESCE(SUM(t.amountCentavos), 0) AS centavos " +
                "FROM account AS a LEFT JOIN txn AS t ON t.accountId = a.id " +
                "GROUP BY a.id, a.openingBalanceCentavos",
        ).use { cursor ->
            val detail = cursor.getColumnIndex("detail")
            while (cursor.moveToNext()) {
                plan.append(cursor.getString(detail)).append('\n')
            }
        }
        assertTrue(plan.contains("idx_txn_accountId")) {
            "query plan does not use idx_txn_accountId:\n$plan"
        }
    }

    @Test
    fun `a transaction amount must be positive`() {
        // Room 2.6.1 cannot emit a CHECK constraint, so the entity refuses non-positive amounts
        // at the only write boundary (see task-9 report).
        assertThrows(IllegalArgumentException::class.java) {
            txn("gcash", "EXPENSE", 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            txn("gcash", "EXPENSE", -100)
        }
    }

    private fun accountEntity(id: String, type: String = "CASH", opening: Long = 0): AccountEntity =
        AccountEntity(
            id = id,
            name = id,
            type = type,
            openingBalanceCentavos = opening,
            debtId = if (type == "CREDIT_LINE") "debt-$id" else null,
            archived = false,
        )

    private fun txn(
        accountId: String,
        kind: String,
        amountCentavos: Long,
        categoryId: String? = null,
        date: String = "2026-12-16",
    ): TransactionEntity {
        nextTxnId += 1
        val isTransfer = kind == "TRANSFER_IN" || kind == "TRANSFER_OUT"
        return TransactionEntity(
            id = "txn-$nextTxnId",
            accountId = accountId,
            kind = kind,
            amountCentavos = amountCentavos,
            date = date,
            categoryId = categoryId,
            transferGroupId = if (isTransfer) "group-$nextTxnId" else null,
            payee = "Payee",
            note = null,
            createdAt = "2026-12-16T00:00:00Z",
        )
    }
}
