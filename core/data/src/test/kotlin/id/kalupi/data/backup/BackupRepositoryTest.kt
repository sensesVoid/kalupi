package id.kalupi.data.backup

import androidx.room.Room
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
import id.kalupi.database.entity.AllocationEntity
import id.kalupi.database.entity.BudgetPeriodEntity
import id.kalupi.database.entity.CategoryEntity
import id.kalupi.database.entity.DebtEntity
import id.kalupi.database.entity.DebtPaymentEntity
import id.kalupi.database.entity.MarketPriceEntity
import id.kalupi.database.entity.MarketProductEntity
import id.kalupi.database.entity.MerchantRuleEntity
import id.kalupi.database.entity.PayScheduleEntity
import id.kalupi.database.entity.QuarantineEntity
import id.kalupi.database.entity.TransactionEntity
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupRepositoryTest {

    private val clock = Clock.fixed(Instant.parse("2026-12-20T08:00:00Z"), ZoneOffset.UTC)
    private val opened = mutableListOf<KalupiDatabase>()
    private lateinit var db: KalupiDatabase
    private lateinit var repository: BackupRepository

    @Before
    fun setUp() {
        db = newDatabase()
        repository = BackupRepository(db, clock)
    }

    @After
    fun tearDown() {
        opened.forEach { it.close() }
    }

    private fun newDatabase(): KalupiDatabase =
        Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
            .also { opened += it }

    private suspend fun seed(target: KalupiDatabase) {
        target.accountDao().insert(AccountEntity("bank", "Bank", "BANK", 100_000, "debt-1", false))
        target.categoryDao().insert(
            CategoryEntity("food", "Food", "SPENDABLE", "Needs", false, false, null, null),
        )
        target.payScheduleDao().insert(
            PayScheduleEntity("schedule-1", "SEMI_MONTHLY", 15, 30, "2026-01-01"),
        )
        target.budgetPeriodDao().insert(
            BudgetPeriodEntity("2026-12-01", "2026-12-01", "2026-12-15", 1, null),
        )
        target.allocationDao().upsert(AllocationEntity("food", "2026-12-01", 50_000))
        target.transactionDao().insert(
            TransactionEntity(
                id = "txn-1",
                accountId = "bank",
                kind = "EXPENSE",
                amountCentavos = 24_800,
                date = "2026-12-19",
                categoryId = "food",
                transferGroupId = null,
                payee = "GRAB",
                note = "Dinner",
                createdAt = "2026-12-19T10:00:00Z",
                importBatchId = null,
            ),
        )
        target.debtDao().insert(
            DebtEntity("debt-1", "Card", true, null, 2999, null, null, 10_000, 1),
        )
        target.debtPaymentDao().insert(
            DebtPaymentEntity("payment-1", "debt-1", 5_000, 3_000, 2_000, "2026-12-19", "txn-1"),
        )
        target.marketProductDao().upsert(MarketProductEntity("milk", "Milk", "Dairy", "liter"))
        target.marketPriceDao().insert(MarketPriceEntity(7, "milk", 9_500, "TALA", 1_766_000_000_000))
        target.quarantineDao().insert(
            QuarantineEntity(
                id = "q-1",
                packageName = "com.globe.gcash.android",
                rawText = "You paid P248.00 to GRAB",
                amountCentavos = 24_800,
                merchant = "GRAB",
                postedAt = 1_766_000_000_000,
                status = "PENDING",
            ),
        )
        target.merchantRuleDao().upsert(MerchantRuleEntity("GRAB", "food"))
    }

    private fun editPayload(payload: ByteArray, edit: (JSONObject) -> Unit): ByteArray {
        val root = JSONObject(String(payload, Charsets.UTF_8))
        edit(root)
        return root.toString().toByteArray(Charsets.UTF_8)
    }

    @Test
    fun `export then restore into a fresh database round-trips every table and sampled rows`() = runBlocking {
        seed(db)
        val payload = repository.export()

        val target = newDatabase()
        BackupRepository(target, clock).restore(payload)

        assertEquals(1, target.accountDao().all().size)
        assertEquals(1, target.categoryDao().all().size)
        assertEquals(1, target.payScheduleDao().all().size)
        assertEquals(1, target.budgetPeriodDao().all().size)
        assertEquals(1, target.allocationDao().all().size)
        assertEquals(1, target.transactionDao().all().size)
        assertEquals(1, target.debtDao().all().size)
        assertEquals(1, target.debtPaymentDao().all().size)
        assertEquals(1, target.marketProductDao().all().size)
        assertEquals(1, target.marketPriceDao().all().size)
        assertEquals(1, target.quarantineDao().all().size)
        assertEquals(1, target.merchantRuleDao().all().size)

        val account = target.accountDao().all().single()
        assertEquals("bank", account.id)
        assertEquals(100_000L, account.openingBalanceCentavos)
        assertEquals("debt-1", account.debtId)

        val txn = target.transactionDao().all().single()
        assertEquals("txn-1", txn.id)
        assertEquals(24_800L, txn.amountCentavos)
        assertEquals("GRAB", txn.payee)
        assertEquals("Dinner", txn.note)
        assertNull(txn.importBatchId)

        val allocation = target.allocationDao().all().single()
        assertEquals(50_000L, allocation.assignedCentavos)

        val schedule = target.payScheduleDao().all().single()
        assertEquals(30, schedule.anchorDay2)

        val period = target.budgetPeriodDao().all().single()
        assertNull(period.closedAt)

        val debt = target.debtDao().all().single()
        assertEquals(2999, debt.annualRate)
        assertTrue(debt.isCreditLine)

        val payment = target.debtPaymentDao().all().single()
        assertEquals(3_000L, payment.principalCentavos)
        assertEquals(2_000L, payment.interestCentavos)

        val price = target.marketPriceDao().all().single()
        assertEquals(7L, price.id)
        assertEquals(9_500L, price.centavos)
        assertEquals(1_766_000_000_000L, price.observedAt)

        val quarantine = target.quarantineDao().all().single()
        assertEquals("You paid P248.00 to GRAB", quarantine.rawText)
        assertEquals(24_800L, quarantine.amountCentavos)
        assertEquals("PENDING", quarantine.status)

        val rule = target.merchantRuleDao().all().single()
        assertEquals("GRAB", rule.payee)
        assertEquals("food", rule.categoryId)
    }

    @Test
    fun `restore of a different schema version fails and leaves the data unchanged`() = runBlocking {
        seed(db)
        val payload = editPayload(repository.export()) { root ->
            root.put("schemaVersion", 999)
        }

        val error = assertThrows(BackupException::class.java) {
            runBlocking { repository.restore(payload) }
        }

        assertTrue(error.message!!.contains("schema version"))
        assertEquals(1, db.accountDao().all().size)
        assertEquals("bank", db.accountDao().all().single().id)
        assertEquals(1, db.transactionDao().all().size)
    }

    @Test
    fun `restore of a payload referencing a missing account fails and leaves the data unchanged`() = runBlocking {
        seed(db)
        // A row that is not in the payload must survive the failed restore too.
        db.accountDao().insert(AccountEntity("extra", "Extra", "CASH", 0, null, false))
        val payload = editPayload(repository.export()) { root ->
            root.getJSONObject("tables").getJSONArray("txn").getJSONObject(0).put("accountId", "ghost")
        }

        val error = assertThrows(BackupException::class.java) {
            runBlocking { repository.restore(payload) }
        }

        assertTrue(error.message!!.contains("account"))
        assertEquals(setOf("bank", "extra"), db.accountDao().all().map { it.id }.toSet())
        val txn = db.transactionDao().all().single()
        assertEquals("bank", txn.accountId)
        assertEquals(1, db.categoryDao().all().size)
        assertEquals(1, db.quarantineDao().all().size)
    }

    @Test
    fun `restore replaces rather than merges`() = runBlocking {
        seed(db)
        val payload = repository.export()
        db.accountDao().insert(AccountEntity("extra", "Extra", "CASH", 0, null, false))
        db.categoryDao().insert(
            CategoryEntity("extra-cat", "Extra", "SPENDABLE", "Fun", false, false, null, null),
        )

        repository.restore(payload)

        assertEquals(listOf("bank"), db.accountDao().all().map { it.id })
        assertEquals(listOf("food"), db.categoryDao().all().map { it.id })
    }

    @Test
    fun `an empty database round-trips`() = runBlocking {
        val payload = repository.export()
        assertTrue(payload.isNotEmpty())

        val target = newDatabase()
        BackupRepository(target, clock).restore(payload)

        assertTrue(target.accountDao().all().isEmpty())
        assertTrue(target.categoryDao().all().isEmpty())
        assertTrue(target.payScheduleDao().all().isEmpty())
        assertTrue(target.budgetPeriodDao().all().isEmpty())
        assertTrue(target.allocationDao().all().isEmpty())
        assertTrue(target.transactionDao().all().isEmpty())
        assertTrue(target.debtDao().all().isEmpty())
        assertTrue(target.debtPaymentDao().all().isEmpty())
        assertTrue(target.marketProductDao().all().isEmpty())
        assertTrue(target.marketPriceDao().all().isEmpty())
        assertTrue(target.quarantineDao().all().isEmpty())
        assertTrue(target.merchantRuleDao().all().isEmpty())
    }

    @Test
    fun `export is deterministic for equal data`() = runBlocking {
        seed(db)

        val first = repository.export()
        val second = repository.export()

        assertArrayEquals(first, second)
    }

    @Test
    fun `a malformed payload fails with a readable error and changes nothing`() = runBlocking {
        seed(db)

        val error = assertThrows(BackupException::class.java) {
            runBlocking { repository.restore("not a backup at all".toByteArray()) }
        }

        assertNotNull(error.message)
        assertTrue(error.message!!.isNotBlank())
        assertEquals(1, db.accountDao().all().size)
    }

    @Test
    fun `a payload missing a table fails`() = runBlocking {
        seed(db)
        val payload = editPayload(repository.export()) { root ->
            root.getJSONObject("tables").remove("quarantine")
        }

        val error = assertThrows(BackupException::class.java) {
            runBlocking { repository.restore(payload) }
        }

        assertTrue(error.message!!.contains("quarantine"))
        assertEquals(1, db.quarantineDao().all().size)
    }

    @Test
    fun `a payload row with a non-positive amount is rejected`() = runBlocking {
        seed(db)
        val payload = editPayload(repository.export()) { root ->
            root.getJSONObject("tables").getJSONArray("txn").getJSONObject(0).put("amountCentavos", 0)
        }

        assertThrows(BackupException::class.java) {
            runBlocking { repository.restore(payload) }
        }
        assertEquals(24_800L, db.transactionDao().all().single().amountCentavos)
    }

    @Test
    fun `a payload with an unknown transaction kind is rejected before writing`() = runBlocking {
        seed(db)
        val payload = editPayload(repository.export()) { root ->
            root.getJSONObject("tables").getJSONArray("txn").getJSONObject(0).put("kind", "BOGUS")
        }

        assertThrows(BackupException::class.java) {
            runBlocking { repository.restore(payload) }
        }
        assertEquals("EXPENSE", db.transactionDao().all().single().kind)
    }

    @Test
    fun `a payload with an invalid enum or date is rejected before writing`() = runBlocking {
        seed(db)
        val badFrequency = editPayload(repository.export()) { root ->
            root.getJSONObject("tables").getJSONArray("pay_schedule").getJSONObject(0)
                .put("frequency", "HOURLY")
        }
        val badDate = editPayload(repository.export()) { root ->
            root.getJSONObject("tables").getJSONArray("txn").getJSONObject(0)
                .put("date", "2026-02-30")
        }
        val badTimestamp = editPayload(repository.export()) { root ->
            root.getJSONObject("tables").getJSONArray("txn").getJSONObject(0)
                .put("createdAt", "yesterday")
        }

        listOf(badFrequency, badDate, badTimestamp).forEach { payload ->
            assertThrows(BackupException::class.java) {
                runBlocking { repository.restore(payload) }
            }
        }
        assertEquals("SEMI_MONTHLY", db.payScheduleDao().all().single().frequency)
        assertEquals("2026-12-19", db.transactionDao().all().single().date)
    }

    @Test
    fun `a payload with duplicate keys for upserted tables is rejected before writing`() = runBlocking {
        seed(db)
        val payload = editPayload(repository.export()) { root ->
            val tables = root.getJSONObject("tables")
            val allocations = tables.getJSONArray("allocation")
            allocations.put(JSONObject(allocations.getJSONObject(0).toString()))
            val rules = tables.getJSONArray("merchant_rule")
            rules.put(JSONObject(rules.getJSONObject(0).toString()))
        }

        assertThrows(BackupException::class.java) {
            runBlocking { repository.restore(payload) }
        }
        assertEquals(1, db.allocationDao().all().size)
        assertEquals(1, db.merchantRuleDao().all().size)
    }

    @Test
    fun `an export carries the running schema version and export time`() = runBlocking {
        seed(db)

        val document = BackupPayload.decode(repository.export())

        assertEquals(db.openHelper.readableDatabase.version, document.schemaVersion)
        assertEquals(clock.millis(), document.exportedAt)
        assertEquals(BackupPayload.TABLE_NAMES.sorted(), document.tables.keys.sorted())
        assertFalse(document.tables.isEmpty())
    }
}
