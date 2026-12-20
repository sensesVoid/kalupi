package id.kalupi.data

import androidx.room.withTransaction
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.dao.MerchantRuleDao
import id.kalupi.database.dao.QuarantineDao
import id.kalupi.database.entity.MerchantRuleEntity
import id.kalupi.database.entity.QuarantineEntity
import id.kalupi.model.Money
import id.kalupi.model.QuarantineCandidate
import id.kalupi.model.QuarantineStatus
import id.kalupi.model.Transaction
import id.kalupi.model.TransactionKind
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * The quarantine queue: parsed notifications wait here until the user confirms or ignores them.
 * Nothing reaches the ledger except through [confirm], which goes through the normal
 * [TransactionRepository] path.
 */
class QuarantineRepository(
    private val quarantineDao: QuarantineDao,
    private val merchantRuleDao: MerchantRuleDao,
    private val transactionRepository: TransactionRepository,
    private val database: KalupiDatabase,
) {

    fun observePending(): Flow<List<QuarantineCandidate>> =
        quarantineDao.observePending().map { rows -> rows.map { it.toCandidate() } }

    /** False when the same notification is already queued (package, text and time).
     * Uses the unique dedupe index: insert is ignored if (packageName, rawText, postedAt) already exists. */
    suspend fun enqueue(candidate: QuarantineCandidate): Boolean {
        val entity = candidate.toEntity()
        val rowId = quarantineDao.insert(entity)
        // With OnConflictStrategy.IGNORE, rowId is -1 when the unique dedupe index fires.
        return rowId != -1L
    }

    /**
     * Turns one candidate into a real transaction, learns the payee -> category rule when a
     * category is given, and marks it CONFIRMED. All in one transaction: a failure changes nothing.
     * Requires the candidate to be in PENDING status; otherwise returns false (no duplicate).
     */
    suspend fun confirm(id: String, categoryId: String?, accountId: String): Boolean =
        database.withTransaction {
            val candidate = quarantineDao.byId(id)?.toCandidate() ?: return@withTransaction false
            if (candidate.status != QuarantineStatus.PENDING) return@withTransaction false
            transactionRepository.add(candidate.toTransaction(accountId, categoryId))
            if (categoryId != null) {
                merchantRuleDao.upsert(MerchantRuleEntity(payee = candidate.merchant, categoryId = categoryId))
            }
            quarantineDao.setStatus(id, QuarantineStatus.CONFIRMED.name)
            true
        }

    suspend fun ignore(id: String) {
        quarantineDao.setStatus(id, QuarantineStatus.IGNORED.name)
    }

    suspend fun learnedCategoryFor(payee: String): String? =
        merchantRuleDao.byPayee(payee)?.categoryId
}

private fun QuarantineCandidate.toTransaction(accountId: String, categoryId: String?): Transaction =
    Transaction(
        id = UUID.randomUUID().toString(),
        accountId = accountId,
        kind = TransactionKind.EXPENSE,
        amount = amount,
        date = postedAt.atZone(ZoneId.systemDefault()).toLocalDate(),
        categoryId = categoryId,
        transferGroupId = null,
        payee = merchant,
        note = null,
        createdAt = Instant.now(),
    )

private fun QuarantineEntity.toCandidate(): QuarantineCandidate = QuarantineCandidate(
    id = id,
    packageName = packageName,
    rawText = rawText,
    amount = Money.ofCentavos(amountCentavos),
    merchant = merchant,
    postedAt = Instant.ofEpochMilli(postedAt),
    status = QuarantineStatus.valueOf(status),
)

private fun QuarantineCandidate.toEntity(): QuarantineEntity = QuarantineEntity(
    id = id,
    packageName = packageName,
    rawText = rawText,
    amountCentavos = amount.centavos,
    merchant = merchant,
    postedAt = postedAt.toEpochMilli(),
    status = status.name,
)
