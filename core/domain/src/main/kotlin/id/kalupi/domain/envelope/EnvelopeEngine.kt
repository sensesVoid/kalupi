package id.kalupi.domain.envelope

import id.kalupi.domain.ledger.Ledger
import id.kalupi.model.Allocation
import id.kalupi.model.Category
import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import id.kalupi.model.Transaction

// Pure functions over lists: no state, so availability is recomputed from history on every read.
object EnvelopeEngine {

    fun available(category: Category, allocations: List<Allocation>, transactions: List<Transaction>): Money {
        val assigned = allocations
            .filter { it.categoryId == category.id }
            .fold(Money.ZERO) { acc, row -> acc + row.assigned }
        val activity = transactions
            .filter { it.categoryId == category.id }
            .fold(Money.ZERO) { acc, tx -> acc + (Ledger.envelopeDelta(tx) ?: Money.ZERO) }
        return assigned + activity
    }

    fun totalAvailable(
        categories: List<Category>,
        allocations: List<Allocation>,
        transactions: List<Transaction>,
    ): Money = categories.fold(Money.ZERO) { acc, category -> acc + available(category, allocations, transactions) }

    fun safeToSpend(
        categories: List<Category>,
        allocations: List<Allocation>,
        transactions: List<Transaction>,
    ): Money = categories
        .filter { it.envelopeType == EnvelopeType.SPENDABLE }
        .fold(Money.ZERO) { acc, category -> acc + available(category, allocations, transactions) }

    // Six parameters mirror allocate/transfer semantics and the brief's public signature.
    @Suppress("LongParameterList")
    fun move(
        current: List<Allocation>,
        fromCategoryId: String,
        toCategoryId: String,
        amount: Money,
        periodId: String,
        openPeriod: String,
    ): List<Allocation> {
        require(fromCategoryId != toCategoryId) { "cannot move to the same envelope" }
        require(amount > Money.ZERO) { "move amount must be positive" }
        val debited = assign(current, fromCategoryId, -amount, periodId, openPeriod)
        return assign(debited, toCategoryId, amount, periodId, openPeriod)
    }

    // Over-assignment is allowed on purpose: the remainder goes negative instead of clamping.
    fun assign(
        current: List<Allocation>,
        categoryId: String,
        amount: Money,
        periodId: String,
        openPeriod: String,
    ): List<Allocation> {
        require(periodId == openPeriod) { "period $periodId is not the open period $openPeriod" }
        return upsert(current, Allocation(categoryId = categoryId, periodId = periodId, assigned = amount))
    }

    // nextPeriodId is the period being opened; sweep rows land there as negative assignments, so
    // derived ready-to-assign (netCashable - totalAvailable) rises with no stored update.
    fun closePeriod(
        categories: List<Category>,
        allocations: List<Allocation>,
        transactions: List<Transaction>,
        nextPeriodId: String,
    ): List<Allocation> = categories.fold(allocations) { result, category ->
        val balance = available(category, allocations, transactions)
        if (balance > Money.ZERO && sweepsAtClose(category)) {
            upsert(result, Allocation(categoryId = category.id, periodId = nextPeriodId, assigned = -balance))
        } else {
            result
        }
    }

    private fun sweepsAtClose(category: Category): Boolean = when (category.envelopeType) {
        EnvelopeType.SPENDABLE -> !category.rolloverEnabled
        EnvelopeType.ADJUSTMENT -> true
        EnvelopeType.RESERVED, EnvelopeType.GOAL, EnvelopeType.DEBT_SERVICE -> false
    }

    private fun upsert(current: List<Allocation>, row: Allocation): List<Allocation> {
        val index = current.indexOfFirst { it.categoryId == row.categoryId && it.periodId == row.periodId }
        return if (index < 0) {
            current + row
        } else {
            current.mapIndexed { i, existing ->
                if (i == index) existing.copy(assigned = existing.assigned + row.assigned) else existing
            }
        }
    }
}
