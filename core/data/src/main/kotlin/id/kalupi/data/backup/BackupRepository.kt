package id.kalupi.data.backup

import androidx.room.withTransaction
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
import kotlinx.coroutines.CancellationException
import org.json.JSONException
import org.json.JSONObject

/**
 * Exports the whole database as a plaintext JSON payload and restores it atomically (Spec §14).
 * Encryption at rest is the caller's job through [BackupCodec].
 *
 * The export is deterministic for equal data at a fixed clock: every table query has a total
 * order, so two exports of the same rows serialize identically.
 */
class BackupRepository(
    private val db: KalupiDatabase,
    private val clock: Clock,
) {

    suspend fun export(): ByteArray {
        val tables = mapOf(
            BackupPayload.ACCOUNT to db.accountDao().all().map { it.toBackupRow() },
            BackupPayload.CATEGORY to db.categoryDao().all().map { it.toBackupRow() },
            BackupPayload.PAY_SCHEDULE to db.payScheduleDao().all().map { it.toBackupRow() },
            BackupPayload.BUDGET_PERIOD to db.budgetPeriodDao().all().map { it.toBackupRow() },
            BackupPayload.ALLOCATION to db.allocationDao().all().map { it.toBackupRow() },
            BackupPayload.TXN to db.transactionDao().all().map { it.toBackupRow() },
            BackupPayload.DEBT to db.debtDao().all().map { it.toBackupRow() },
            BackupPayload.DEBT_PAYMENT to db.debtPaymentDao().all().map { it.toBackupRow() },
            BackupPayload.MARKET_PRODUCT to db.marketProductDao().all().map { it.toBackupRow() },
            BackupPayload.MARKET_PRICE to db.marketPriceDao().all().map { it.toBackupRow() },
            BackupPayload.QUARANTINE to db.quarantineDao().all().map { it.toBackupRow() },
            BackupPayload.MERCHANT_RULE to db.merchantRuleDao().all().map { it.toBackupRow() },
        )
        return BackupPayload.encode(
            schemaVersion = db.openHelper.readableDatabase.version,
            exportedAt = clock.millis(),
            tables = tables,
        )
    }

    /**
     * Replaces everything on this device with the payload's data. The payload is parsed and
     * checked in full before the database is touched, and the delete-then-insert runs in one
     * transaction, so a failed restore leaves the current data exactly as it was.
     */
    suspend fun restore(payload: ByteArray) {
        val document = BackupPayload.decode(payload)
        val runningVersion = db.openHelper.readableDatabase.version
        if (document.schemaVersion != runningVersion) {
            throw BackupException(
                "This backup uses schema version ${document.schemaVersion}; " +
                    "this app expects schema version $runningVersion.",
            )
        }
        val data = try {
            parse(document.tables)
        } catch (e: JSONException) {
            throw BackupException("The backup file is damaged.", e)
        } catch (e: IllegalArgumentException) {
            throw BackupException("The backup file contains invalid data.", e)
        }
        validateReferences(data)
        try {
            db.withTransaction {
                clearAll()
                writeAll(data)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            throw BackupException("The backup could not be restored. Nothing on this device was changed.", e)
        }
    }

    private data class BackupData(
        val accounts: List<AccountEntity>,
        val categories: List<CategoryEntity>,
        val paySchedules: List<PayScheduleEntity>,
        val periods: List<BudgetPeriodEntity>,
        val allocations: List<AllocationEntity>,
        val transactions: List<TransactionEntity>,
        val debts: List<DebtEntity>,
        val debtPayments: List<DebtPaymentEntity>,
        val marketProducts: List<MarketProductEntity>,
        val marketPrices: List<MarketPriceEntity>,
        val quarantine: List<QuarantineEntity>,
        val merchantRules: List<MerchantRuleEntity>,
    )

    private fun parse(tables: Map<String, List<JSONObject>>): BackupData = BackupData(
        accounts = tables.getValue(BackupPayload.ACCOUNT).map { it.toAccountEntity() },
        categories = tables.getValue(BackupPayload.CATEGORY).map { it.toCategoryEntity() },
        paySchedules = tables.getValue(BackupPayload.PAY_SCHEDULE).map { it.toPayScheduleEntity() },
        periods = tables.getValue(BackupPayload.BUDGET_PERIOD).map { it.toBudgetPeriodEntity() },
        allocations = tables.getValue(BackupPayload.ALLOCATION).map { it.toAllocationEntity() },
        transactions = tables.getValue(BackupPayload.TXN).map { it.toTransactionEntity() },
        debts = tables.getValue(BackupPayload.DEBT).map { it.toDebtEntity() },
        debtPayments = tables.getValue(BackupPayload.DEBT_PAYMENT).map { it.toDebtPaymentEntity() },
        marketProducts = tables.getValue(BackupPayload.MARKET_PRODUCT).map { it.toMarketProductEntity() },
        marketPrices = tables.getValue(BackupPayload.MARKET_PRICE).map { it.toMarketPriceEntity() },
        quarantine = tables.getValue(BackupPayload.QUARANTINE).map { it.toQuarantineEntity() },
        merchantRules = tables.getValue(BackupPayload.MERCHANT_RULE).map { it.toMerchantRuleEntity() },
    )

    // Room only declares two foreign keys (market_price.productId and merchant_rule.categoryId),
    // so the logical references of the ledger tables are checked here before any write.
    private fun validateReferences(data: BackupData) {
        val accountIds = data.accounts.mapTo(mutableSetOf()) { it.id }
        val categoryIds = data.categories.mapTo(mutableSetOf()) { it.id }
        val periodIds = data.periods.mapTo(mutableSetOf()) { it.id }
        val debtIds = data.debts.mapTo(mutableSetOf()) { it.id }
        val productIds = data.marketProducts.mapTo(mutableSetOf()) { it.id }
        if (data.transactions.any { it.accountId !in accountIds }) {
            throw BackupException("The backup refers to an account that is missing.")
        }
        if (data.transactions.any { it.categoryId != null && it.categoryId !in categoryIds }) {
            throw BackupException("The backup refers to a category that is missing.")
        }
        if (data.allocations.any { it.categoryId !in categoryIds || it.periodId !in periodIds }) {
            throw BackupException("The backup refers to a category or budget period that is missing.")
        }
        if (data.debtPayments.any { it.debtId !in debtIds }) {
            throw BackupException("The backup refers to a debt that is missing.")
        }
        if (data.marketPrices.any { it.productId !in productIds }) {
            throw BackupException("The backup refers to a market product that is missing.")
        }
        if (data.merchantRules.any { it.categoryId !in categoryIds }) {
            throw BackupException("The backup refers to a category that is missing.")
        }
    }

    // Children before parents so the two Room foreign keys never block the delete.
    private suspend fun clearAll() {
        db.marketPriceDao().deleteAll()
        db.merchantRuleDao().deleteAll()
        db.allocationDao().deleteAll()
        db.debtPaymentDao().deleteAll()
        db.transactionDao().deleteAll()
        db.accountDao().deleteAll()
        db.categoryDao().deleteAll()
        db.payScheduleDao().deleteAll()
        db.budgetPeriodDao().deleteAll()
        db.debtDao().deleteAll()
        db.marketProductDao().deleteAll()
        db.quarantineDao().deleteAll()
    }

    // Parents before children: categories before merchant rules, products before prices.
    private suspend fun writeAll(data: BackupData) {
        data.accounts.forEach { db.accountDao().insert(it) }
        data.categories.forEach { db.categoryDao().insert(it) }
        data.paySchedules.forEach { db.payScheduleDao().insert(it) }
        data.periods.forEach { db.budgetPeriodDao().insert(it) }
        data.allocations.forEach { db.allocationDao().upsert(it) }
        data.transactions.forEach { db.transactionDao().insert(it) }
        data.debts.forEach { db.debtDao().insert(it) }
        data.debtPayments.forEach { db.debtPaymentDao().insert(it) }
        data.marketProducts.forEach { db.marketProductDao().upsert(it) }
        data.marketPrices.forEach { db.marketPriceDao().insert(it) }
        data.quarantine.forEach { db.quarantineDao().insert(it) }
        data.merchantRules.forEach { db.merchantRuleDao().upsert(it) }
    }
}
