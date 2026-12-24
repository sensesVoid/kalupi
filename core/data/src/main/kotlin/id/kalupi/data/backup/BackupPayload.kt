package id.kalupi.data.backup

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
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * The plaintext backup document (Spec §14): the Room schema version, the export time in epoch
 * millis, and one JSON array of row objects per table. Columns are written by hand so the
 * format never depends on reflection; money and times keep their stored Long values.
 */
data class BackupDocument(
    val schemaVersion: Int,
    val exportedAt: Long,
    val tables: Map<String, List<JSONObject>>,
)

object BackupPayload {

    const val ACCOUNT = "account"
    const val CATEGORY = "category"
    const val PAY_SCHEDULE = "pay_schedule"
    const val BUDGET_PERIOD = "budget_period"
    const val ALLOCATION = "allocation"
    const val TXN = "txn"
    const val DEBT = "debt"
    const val DEBT_PAYMENT = "debt_payment"
    const val MARKET_PRODUCT = "market_product"
    const val MARKET_PRICE = "market_price"
    const val QUARANTINE = "quarantine"
    const val MERCHANT_RULE = "merchant_rule"

    /** Every table in the database, in a fixed order so an export is deterministic. */
    val TABLE_NAMES: List<String> = listOf(
        ACCOUNT,
        CATEGORY,
        PAY_SCHEDULE,
        BUDGET_PERIOD,
        ALLOCATION,
        TXN,
        DEBT,
        DEBT_PAYMENT,
        MARKET_PRODUCT,
        MARKET_PRICE,
        QUARANTINE,
        MERCHANT_RULE,
    )

    fun encode(schemaVersion: Int, exportedAt: Long, tables: Map<String, List<JSONObject>>): ByteArray {
        val tableObject = JSONObject()
        for (name in TABLE_NAMES) {
            val array = JSONArray()
            tables[name].orEmpty().forEach { array.put(it) }
            tableObject.put(name, array)
        }
        val root = JSONObject()
        root.put("schemaVersion", schemaVersion)
        root.put("exportedAt", exportedAt)
        root.put("tables", tableObject)
        return root.toString().toByteArray(Charsets.UTF_8)
    }

    /** Parses the document envelope. Row entities are decoded by [BackupRepository] after the
     *  schema version has been checked. */
    fun decode(payload: ByteArray): BackupDocument = try {
        val root = JSONObject(String(payload, Charsets.UTF_8))
        val tableObject = root.getJSONObject("tables")
        val tables = TABLE_NAMES.associateWith { name ->
            if (!tableObject.has(name)) {
                throw BackupException("The backup is missing the $name table.")
            }
            val array = tableObject.getJSONArray(name)
            List(array.length()) { index -> array.getJSONObject(index) }
        }
        BackupDocument(
            schemaVersion = root.getInt("schemaVersion"),
            exportedAt = root.getLong("exportedAt"),
            tables = tables,
        )
    } catch (e: JSONException) {
        throw BackupException("The backup file is damaged or not a Kalupi backup.", e)
    }
}

private fun row(vararg columns: Pair<String, Any?>): JSONObject {
    val json = JSONObject()
    for ((name, value) in columns) {
        json.put(name, if (value == null) JSONObject.NULL else value)
    }
    return json
}

private fun JSONObject.stringOrNull(name: String): String? = if (isNull(name)) null else getString(name)

private fun JSONObject.longOrNull(name: String): Long? = if (isNull(name)) null else getLong(name)

private fun JSONObject.intOrNull(name: String): Int? = if (isNull(name)) null else getInt(name)

internal fun AccountEntity.toBackupRow(): JSONObject = row(
    "id" to id,
    "name" to name,
    "type" to type,
    "openingBalanceCentavos" to openingBalanceCentavos,
    "debtId" to debtId,
    "archived" to archived,
)

internal fun JSONObject.toAccountEntity(): AccountEntity = AccountEntity(
    id = getString("id"),
    name = getString("name"),
    type = getString("type"),
    openingBalanceCentavos = getLong("openingBalanceCentavos"),
    debtId = stringOrNull("debtId"),
    archived = getBoolean("archived"),
)

internal fun CategoryEntity.toBackupRow(): JSONObject = row(
    "id" to id,
    "name" to name,
    "envelopeType" to envelopeType,
    "group" to group,
    "rolloverEnabled" to rolloverEnabled,
    "archived" to archived,
    "goalTargetCentavos" to goalTargetCentavos,
    "goalDate" to goalDate,
)

internal fun JSONObject.toCategoryEntity(): CategoryEntity = CategoryEntity(
    id = getString("id"),
    name = getString("name"),
    envelopeType = getString("envelopeType"),
    group = getString("group"),
    rolloverEnabled = getBoolean("rolloverEnabled"),
    archived = getBoolean("archived"),
    goalTargetCentavos = longOrNull("goalTargetCentavos"),
    goalDate = stringOrNull("goalDate"),
)

internal fun PayScheduleEntity.toBackupRow(): JSONObject = row(
    "id" to id,
    "frequency" to frequency,
    "anchorDay1" to anchorDay1,
    "anchorDay2" to anchorDay2,
    "effectiveFrom" to effectiveFrom,
)

internal fun JSONObject.toPayScheduleEntity(): PayScheduleEntity = PayScheduleEntity(
    id = getString("id"),
    frequency = getString("frequency"),
    anchorDay1 = getInt("anchorDay1"),
    anchorDay2 = intOrNull("anchorDay2"),
    effectiveFrom = getString("effectiveFrom"),
)

internal fun BudgetPeriodEntity.toBackupRow(): JSONObject = row(
    "id" to id,
    "start" to start,
    "end" to end,
    "index" to index,
    "closedAt" to closedAt,
)

internal fun JSONObject.toBudgetPeriodEntity(): BudgetPeriodEntity = BudgetPeriodEntity(
    id = getString("id"),
    start = getString("start"),
    end = getString("end"),
    index = getInt("index"),
    closedAt = stringOrNull("closedAt"),
)

internal fun AllocationEntity.toBackupRow(): JSONObject = row(
    "categoryId" to categoryId,
    "periodId" to periodId,
    "assignedCentavos" to assignedCentavos,
)

internal fun JSONObject.toAllocationEntity(): AllocationEntity = AllocationEntity(
    categoryId = getString("categoryId"),
    periodId = getString("periodId"),
    assignedCentavos = getLong("assignedCentavos"),
)

internal fun TransactionEntity.toBackupRow(): JSONObject = row(
    "id" to id,
    "accountId" to accountId,
    "kind" to kind,
    "amountCentavos" to amountCentavos,
    "date" to date,
    "categoryId" to categoryId,
    "transferGroupId" to transferGroupId,
    "payee" to payee,
    "note" to note,
    "createdAt" to createdAt,
    "importBatchId" to importBatchId,
)

internal fun JSONObject.toTransactionEntity(): TransactionEntity = TransactionEntity(
    id = getString("id"),
    accountId = getString("accountId"),
    kind = getString("kind"),
    amountCentavos = getLong("amountCentavos"),
    date = getString("date"),
    categoryId = stringOrNull("categoryId"),
    transferGroupId = stringOrNull("transferGroupId"),
    payee = getString("payee"),
    note = stringOrNull("note"),
    createdAt = getString("createdAt"),
    importBatchId = stringOrNull("importBatchId"),
)

internal fun DebtEntity.toBackupRow(): JSONObject = row(
    "id" to id,
    "name" to name,
    "isCreditLine" to isCreditLine,
    "openingBalanceCentavos" to openingBalanceCentavos,
    "annualRate" to annualRate,
    "termPeriods" to termPeriods,
    "fixedPaymentCentavos" to fixedPaymentCentavos,
    "minimumPaymentCentavos" to minimumPaymentCentavos,
    "dueDay" to dueDay,
)

internal fun JSONObject.toDebtEntity(): DebtEntity = DebtEntity(
    id = getString("id"),
    name = getString("name"),
    isCreditLine = getBoolean("isCreditLine"),
    openingBalanceCentavos = longOrNull("openingBalanceCentavos"),
    annualRate = intOrNull("annualRate"),
    termPeriods = intOrNull("termPeriods"),
    fixedPaymentCentavos = longOrNull("fixedPaymentCentavos"),
    minimumPaymentCentavos = longOrNull("minimumPaymentCentavos"),
    dueDay = intOrNull("dueDay"),
)

internal fun DebtPaymentEntity.toBackupRow(): JSONObject = row(
    "id" to id,
    "debtId" to debtId,
    "amountCentavos" to amountCentavos,
    "principalCentavos" to principalCentavos,
    "interestCentavos" to interestCentavos,
    "date" to date,
    "transactionId" to transactionId,
)

internal fun JSONObject.toDebtPaymentEntity(): DebtPaymentEntity = DebtPaymentEntity(
    id = getString("id"),
    debtId = getString("debtId"),
    amountCentavos = getLong("amountCentavos"),
    principalCentavos = getLong("principalCentavos"),
    interestCentavos = getLong("interestCentavos"),
    date = getString("date"),
    transactionId = getString("transactionId"),
)

internal fun MarketProductEntity.toBackupRow(): JSONObject = row(
    "id" to id,
    "name" to name,
    "category" to category,
    "unit" to unit,
)

internal fun JSONObject.toMarketProductEntity(): MarketProductEntity = MarketProductEntity(
    id = getString("id"),
    name = getString("name"),
    category = getString("category"),
    unit = getString("unit"),
)

internal fun MarketPriceEntity.toBackupRow(): JSONObject = row(
    "id" to id,
    "productId" to productId,
    "centavos" to centavos,
    "source" to source,
    "observedAt" to observedAt,
)

internal fun JSONObject.toMarketPriceEntity(): MarketPriceEntity = MarketPriceEntity(
    id = getLong("id"),
    productId = getString("productId"),
    centavos = getLong("centavos"),
    source = getString("source"),
    observedAt = getLong("observedAt"),
)

internal fun QuarantineEntity.toBackupRow(): JSONObject = row(
    "id" to id,
    "packageName" to packageName,
    "rawText" to rawText,
    "amountCentavos" to amountCentavos,
    "merchant" to merchant,
    "postedAt" to postedAt,
    "status" to status,
)

internal fun JSONObject.toQuarantineEntity(): QuarantineEntity = QuarantineEntity(
    id = getString("id"),
    packageName = getString("packageName"),
    rawText = getString("rawText"),
    amountCentavos = getLong("amountCentavos"),
    merchant = getString("merchant"),
    postedAt = getLong("postedAt"),
    status = getString("status"),
)

internal fun MerchantRuleEntity.toBackupRow(): JSONObject = row(
    "payee" to payee,
    "categoryId" to categoryId,
)

internal fun JSONObject.toMerchantRuleEntity(): MerchantRuleEntity = MerchantRuleEntity(
    payee = getString("payee"),
    categoryId = getString("categoryId"),
)
