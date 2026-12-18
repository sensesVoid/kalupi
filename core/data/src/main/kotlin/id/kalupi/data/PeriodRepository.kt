package id.kalupi.data

import androidx.room.withTransaction
import id.kalupi.data.mapper.toAllocation
import id.kalupi.data.mapper.toBudgetPeriod
import id.kalupi.data.mapper.toCategory
import id.kalupi.data.mapper.toEntity
import id.kalupi.data.mapper.toTransaction
import id.kalupi.database.KalupiDatabase
import id.kalupi.domain.envelope.EnvelopeEngine
import id.kalupi.domain.schedule.DefaultPayScheduleCalculator
import id.kalupi.model.BudgetPeriod
import id.kalupi.model.PaySchedule
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PeriodRepository(private val database: KalupiDatabase) {

    private val periodDao = database.budgetPeriodDao()

    fun observeOpenPeriod(): Flow<BudgetPeriod?> =
        periodDao.observeLatest().map { entity -> entity?.toBudgetPeriod() }

    suspend fun ensureOpenPeriod(schedule: PaySchedule, today: LocalDate): BudgetPeriod {
        periodDao.latest()?.let { return it.toBudgetPeriod() }
        val calculator = DefaultPayScheduleCalculator(schedule)
        // The first period the app opens is index 0; indexes count from the user's first period.
        val period = calculator.periodContaining(today).copy(index = 0)
        periodDao.insert(period.toEntity())
        return period
    }

    suspend fun closeOpenPeriod(schedule: PaySchedule, closedAt: Instant): BudgetPeriod {
        val calculator = DefaultPayScheduleCalculator(schedule)
        return database.withTransaction {
            // Read inside the transaction: a racing close's insert is seen, never duplicated.
            val open = periodDao.latest()
                ?: throw IllegalStateException("no open period: call ensureOpenPeriod first")
            check(open.closedAt == null) { "period ${open.id} is already closed" }
            val next = calculator.periodContaining(LocalDate.parse(open.end).plusDays(1))
                .copy(index = open.index + 1)
            periodDao.markClosed(open.id, closedAt.toString())
            periodDao.insert(next.toEntity())

            val categories = database.categoryDao().all().map { it.toCategory() }
            val allocations = database.allocationDao().allocationsUpTo(open.id).map { it.toAllocation() }
            val transactions = database.transactionDao().all().map { it.toTransaction() }
            // closePeriod returns the whole list with sweeps upserted; only the new rows go in,
            // so @Upsert never overwrites an existing assignment with a stale copy.
            val swept = EnvelopeEngine.closePeriod(categories, allocations, transactions, next.id)
            val existing = allocations.map { it.categoryId to it.periodId }.toSet()
            swept
                .filter { it.periodId == next.id && (it.categoryId to it.periodId) !in existing }
                .forEach { database.allocationDao().upsert(it.toEntity()) }
            next
        }
    }
}
