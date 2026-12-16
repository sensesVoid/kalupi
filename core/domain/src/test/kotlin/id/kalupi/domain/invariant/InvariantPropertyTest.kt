package id.kalupi.domain.invariant

import id.kalupi.domain.envelope.EnvelopeEngine
import id.kalupi.domain.ledger.Ledger
import id.kalupi.model.Account
import id.kalupi.model.AccountType
import id.kalupi.model.Allocation
import id.kalupi.model.BudgetPeriod
import id.kalupi.model.Category
import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import id.kalupi.model.SignRules
import id.kalupi.model.Transaction
import id.kalupi.model.TransactionKind
import java.time.Instant
import java.time.LocalDate
import kotlin.random.Random
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// Independent event-table expectations, duplicated from the spec gate table on purpose:
// the property must not reuse Ledger's tables, or a flipped sign there cancels out.
private fun expectedAccountDelta(kind: TransactionKind, amount: Money): Money = when (kind) {
    TransactionKind.EXPENSE, TransactionKind.TRANSFER_OUT,
    TransactionKind.DEBT_PAYMENT, TransactionKind.ADJUSTMENT_DECREASE -> -amount
    TransactionKind.INCOME, TransactionKind.REFUND, TransactionKind.TRANSFER_IN,
    TransactionKind.LOAN_PROCEEDS, TransactionKind.ADJUSTMENT_INCREASE -> amount
}

private fun expectedEnvelopeDelta(tx: Transaction): Money? = when (tx.kind) {
    TransactionKind.INCOME, TransactionKind.LOAN_PROCEEDS,
    TransactionKind.TRANSFER_OUT, TransactionKind.TRANSFER_IN -> null
    TransactionKind.EXPENSE, TransactionKind.DEBT_PAYMENT,
    TransactionKind.ADJUSTMENT_DECREASE -> -tx.amount
    TransactionKind.REFUND, TransactionKind.ADJUSTMENT_INCREASE -> tx.amount
}

private fun expectedAffectsReadyToAssign(tx: Transaction): Money = when (tx.kind) {
    TransactionKind.INCOME, TransactionKind.LOAN_PROCEEDS -> tx.amount
    TransactionKind.EXPENSE, TransactionKind.REFUND, TransactionKind.TRANSFER_OUT,
    TransactionKind.TRANSFER_IN, TransactionKind.DEBT_PAYMENT,
    TransactionKind.ADJUSTMENT_INCREASE, TransactionKind.ADJUSTMENT_DECREASE -> Money.ZERO
}

private fun predictedSweepsAtClose(category: Category): Boolean = when (category.envelopeType) {
    EnvelopeType.SPENDABLE -> !category.rolloverEnabled
    EnvelopeType.ADJUSTMENT -> true
    EnvelopeType.RESERVED, EnvelopeType.GOAL, EnvelopeType.DEBT_SERVICE -> false
}

private fun isEnvelopeKind(kind: TransactionKind): Boolean = when (kind) {
    TransactionKind.EXPENSE, TransactionKind.REFUND, TransactionKind.DEBT_PAYMENT,
    TransactionKind.ADJUSTMENT_INCREASE, TransactionKind.ADJUSTMENT_DECREASE -> true
    TransactionKind.INCOME, TransactionKind.LOAN_PROCEEDS,
    TransactionKind.TRANSFER_OUT, TransactionKind.TRANSFER_IN -> false
}

private class SequenceState(
    val accounts: List<Account>,
    val categories: List<Category>,
    val periods: List<BudgetPeriod>,
    val periodIds: List<String>,
) {
    var allocations: List<Allocation> = emptyList()
    val transactions: MutableList<Transaction> = mutableListOf()
    var openIndex: Int = 0
    var netAccumulated: Money = accounts.fold(Money.ZERO) { acc, account -> acc + account.openingBalance }
    var readyAccumulated: Money = netAccumulated
}

class InvariantPropertyTest {

    private val engine = EnvelopeEngine
    private val firstPeriodStart: LocalDate = LocalDate.of(2026, 1, 1)
    private val periodLengthDays: Long = 14
    private val periodCount: Int = 6
    private val createdAt: Instant = Instant.parse("2026-01-01T00:00:00Z")
    private val reach = mutableMapOf<String, Int>()

    private fun hit(name: String) {
        reach[name] = (reach[name] ?: 0) + 1
    }

    @Test fun `invariant holds across ten thousand random event sequences`() {
        val master = Random(20261216)
        repeat(10_000) { sequenceIndex ->
            val seed = master.nextLong()
            runSequence(seed, sequenceIndex)
        }
        // Reach assertions: skips and caps could silently make the generator shallow, and a
        // gate that never reaches sweeps or credit debt would pass while proving nothing.
        val unreached = REQUIRED_REACH.filter { (reach[it] ?: 0) == 0 }
        assertEquals(emptyList<String>(), unreached, "generator never produced: $unreached (reached=$reach)")
    }

    @Test fun `a transaction dated inside a closed period updates later availability`() {
        val food = aCategory("food", EnvelopeType.SPENDABLE)
        val account = anAccount("bank", AccountType.BANK, Money.ZERO)
        val p1 = BudgetPeriod(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 15), 0)
        val p2 = BudgetPeriod(LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 31), 1)
        val income = aTransaction(
            id = "income", accountId = "bank", kind = TransactionKind.INCOME,
            amount = Money.ofPesos(5_000), date = LocalDate.of(2026, 12, 2), categoryId = null,
        )
        val allocs = engine.assign(emptyList(), "food", Money.ofPesos(1_000), p1.id, openPeriod = p1.id)
        val closedAllocs = engine.closePeriod(listOf(food), allocs, listOf(income), nextPeriodId = p2.id)
        val txsBefore = listOf(income)
        val before = engine.available(food, closedAllocs, txsBefore)
        val backdated = aTransaction(
            id = "backdated-expense", accountId = "bank", kind = TransactionKind.EXPENSE,
            amount = Money.ofPesos(100), date = p1.start.plusDays(1), categoryId = "food",
        )
        val txsAfter = txsBefore + backdated
        assertEquals(before.minus(Money.ofPesos(100)), engine.available(food, closedAllocs, txsAfter))
        val result = Invariant.check(listOf(account), listOf(food), closedAllocs, txsAfter)
        assertTrue(result is InvariantResult.Holds, "violated by $result")
    }

    @Test fun `over assignment keeps the invariant and reports a negative remainder`() {
        val food = aCategory("food", EnvelopeType.SPENDABLE)
        val account = anAccount("bank", AccountType.BANK, Money.ofPesos(5_000))
        val p1 = "2026-12-01"
        val allocs = engine.assign(emptyList(), "food", Money.ofPesos(9_000), p1, openPeriod = p1)
        val result = Invariant.check(listOf(account), listOf(food), allocs, emptyList())
        assertTrue(result is InvariantResult.Holds, "violated by $result")
        val readyToAssign = Invariant.readyToAssign(listOf(account), listOf(food), allocs, emptyList())
        assertTrue(readyToAssign.isNegative())
        assertEquals(Money.ofPesos(-4_000), readyToAssign)
    }

    private fun runSequence(seed: Long, sequenceIndex: Int) {
        val random = Random(seed)
        val periods = (0 until periodCount).map { index ->
            val start = firstPeriodStart.plusDays(periodLengthDays * index)
            BudgetPeriod(start = start, end = start.plusDays(periodLengthDays - 1), index = index)
        }
        val world = SequenceState(
            accounts = randomAccounts(random),
            categories = randomCategories(random),
            periods = periods,
            periodIds = periods.map { it.id },
        )
        checkStep(world, seed, sequenceIndex, "step=-1 initial")
        val steps = random.nextInt(1, 40)
        for (step in 0 until steps) {
            val event = applyNextEvent(world, random, seed, step) ?: continue
            checkStep(world, seed, sequenceIndex, "step=$step $event")
        }
        val finalResult = Invariant.check(world.accounts, world.categories, world.allocations, world.transactions)
        assertEquals(
            InvariantResult.Holds(world.netAccumulated, world.netAccumulated),
            finalResult,
            "Invariant.check violated | seed=$seed sequence=$sequenceIndex step=final actual=$finalResult",
        )
    }

    private fun checkStep(world: SequenceState, seed: Long, sequenceIndex: Int, description: String) {
        val context = "seed=$seed sequence=$sequenceIndex $description"
        val ledgerSum = world.accounts.fold(Money.ZERO) { acc, account ->
            acc + Ledger.balance(account, world.transactions)
        }
        assertEquals(world.netAccumulated, ledgerSum, "(b) sum of Ledger.balance != independent net | $context")
        val netCashable = Invariant.netCashable(world.accounts, world.transactions)
        assertEquals(world.netAccumulated, netCashable, "(b) Invariant.netCashable != independent net | $context")
        val walk = walkAvailables(world)
        val engineAvailables = world.categories.map { engine.available(it, world.allocations, world.transactions) }
        for ((index, category) in world.categories.withIndex()) {
            assertEquals(
                walk[category.id],
                engineAvailables[index],
                "(c) per-period walk != cumulative available for ${category.id} | $context",
            )
        }
        val totalAvailable = engineAvailables.fold(Money.ZERO) { acc, amount -> acc + amount }
        val derivedReady = netCashable - totalAvailable
        if (world.accounts.any { Ledger.balance(it, world.transactions) < Money.ZERO }) hit("credit-owed")
        if (derivedReady < Money.ZERO) hit("over-assigned")
        assertEquals(
            world.readyAccumulated,
            derivedReady,
            "(a) accumulated readyToAssign != derived | $context " +
                "accumulated=${world.readyAccumulated} derived=$derivedReady",
        )
        assertEquals(
            world.netAccumulated,
            totalAvailable + world.readyAccumulated,
            "invariant: independent net != totalAvailable + accumulated readyToAssign " +
                "| $context totalAvailable=$totalAvailable",
        )
    }

    private fun applyNextEvent(world: SequenceState, random: Random, seed: Long, step: Int): String? {
        val roll = random.nextInt(100)
        return when {
            roll < 45 -> applySingleTx(world, random, seed, step)
            roll < 60 -> applyTransfer(world, random, seed, step)
            roll < 80 -> applyAssign(world, random)
            else -> applyClose(world)
        }
    }

    private fun applySingleTx(world: SequenceState, random: Random, seed: Long, step: Int): String? {
        val account = world.accounts.random(random)
        val kind = TransactionKind.entries.random(random)
        val skipped = kind == TransactionKind.TRANSFER_OUT || kind == TransactionKind.TRANSFER_IN ||
            SignRules.validate(account.type, kind).isFailure
        if (skipped) return null
        // Envelope kinds carry the picked category; the rest carry none (Transaction.init enforces both).
        val categoryId = if (isEnvelopeKind(kind)) {
            checkNotNull(categoryFor(kind, world.categories, random)) { "no category pool for $kind" }.id
        } else {
            null
        }
        val amount = randomAmount(random)
        val date = randomDate(random, world.periods, world.openIndex)
        if (date.isBefore(world.periods[world.openIndex].start)) hit("backdated")
        val tx = aTransaction(
            id = "tx-$seed-$step", accountId = account.id, kind = kind, amount = amount,
            date = date, categoryId = categoryId,
        )
        world.transactions += tx
        world.netAccumulated += expectedAccountDelta(kind, amount)
        world.readyAccumulated += expectedAffectsReadyToAssign(tx)
        return "tx kind=$kind account=${account.id} amount=$amount " + "category=$categoryId date=${tx.date}"
    }

    private fun applyTransfer(world: SequenceState, random: Random, seed: Long, step: Int): String? {
        val source = world.accounts.random(random)
        val destination = world.accounts.random(random)
        val validPairing = source.id != destination.id &&
            SignRules.validate(source.type, TransactionKind.TRANSFER_OUT).isSuccess &&
            SignRules.validate(destination.type, TransactionKind.TRANSFER_IN).isSuccess
        if (!validPairing) return null
        val amount = randomAmount(random)
        val date = randomDate(random, world.periods, world.openIndex)
        val groupId = "transfer-$seed-$step"
        val out = aTransaction(
            id = "tx-$seed-$step-out", accountId = source.id, kind = TransactionKind.TRANSFER_OUT,
            amount = amount, date = date, categoryId = null, transferGroupId = groupId,
        )
        val into = aTransaction(
            id = "tx-$seed-$step-in", accountId = destination.id, kind = TransactionKind.TRANSFER_IN,
            amount = amount, date = date, categoryId = null, transferGroupId = groupId,
        )
        world.transactions += out
        world.transactions += into
        hit("transfer")
        world.netAccumulated += expectedAccountDelta(out.kind, amount) + expectedAccountDelta(into.kind, amount)
        world.readyAccumulated += expectedAffectsReadyToAssign(out) + expectedAffectsReadyToAssign(into)
        return "transfer amount=$amount from=${source.id} to=${destination.id} " + "date=$date group=$groupId"
    }

    private fun applyAssign(world: SequenceState, random: Random): String {
        val category = world.categories.random(random)
        val amount = Money.ofCentavos(random.nextLong(-500_000, 500_001))
        val periodId = world.periodIds[world.openIndex]
        world.allocations = engine.assign(world.allocations, category.id, amount, periodId, openPeriod = periodId)
        world.readyAccumulated -= amount
        hit("assign")
        return "assign category=${category.id} amount=$amount period=$periodId"
    }

    private fun applyClose(world: SequenceState): String? {
        if (world.openIndex >= world.periods.lastIndex) return null
        val nextPeriod = world.periods[world.openIndex + 1]
        // Predict sweeps from the independent walk BEFORE the engine mutates allocations,
        // and close at the transition before any assignment in the receiving period.
        val walkBefore = walkAvailables(world)
        val predicted = world.categories.mapNotNull { category ->
            val balance = walkBefore[category.id] ?: Money.ZERO
            if (balance > Money.ZERO && predictedSweepsAtClose(category)) category.id to balance else null
        }
        for ((_, balance) in predicted) world.readyAccumulated += balance
        if (predicted.isNotEmpty()) hit("sweep")
        world.allocations = engine.closePeriod(
            world.categories, world.allocations, world.transactions, nextPeriodId = nextPeriod.id,
        )
        world.openIndex++
        return "closePeriod to=${nextPeriod.id} predictedSweeps=$predicted"
    }

    private fun walkAvailables(world: SequenceState): Map<String, Money> {
        val perCategoryPeriod = mutableMapOf<Pair<String, String>, Money>()
        fun add(categoryId: String?, periodId: String, delta: Money) {
            if (categoryId == null) return
            val key = categoryId to periodId
            perCategoryPeriod[key] = (perCategoryPeriod[key] ?: Money.ZERO) + delta
        }
        for (allocation in world.allocations) add(allocation.categoryId, allocation.periodId, allocation.assigned)
        for (tx in world.transactions) {
            val delta = expectedEnvelopeDelta(tx)
            val periodIndex = world.periods.indexOfFirst { period ->
                !tx.date.isBefore(period.start) && !tx.date.isAfter(period.end)
            }
            if (delta != null && periodIndex >= 0) add(tx.categoryId, world.periodIds[periodIndex], delta)
        }
        val carried = world.categories.associate { it.id to Money.ZERO }.toMutableMap()
        for (periodId in world.periodIds) {
            for (category in world.categories) {
                carried[category.id] = (carried[category.id] ?: Money.ZERO) +
                    (perCategoryPeriod[category.id to periodId] ?: Money.ZERO)
            }
        }
        return carried
    }

    private fun categoryFor(kind: TransactionKind, categories: List<Category>, random: Random): Category? {
        val pool = when (kind) {
            TransactionKind.EXPENSE, TransactionKind.REFUND -> categories.filter {
                it.envelopeType == EnvelopeType.SPENDABLE || it.envelopeType == EnvelopeType.RESERVED
            }
            TransactionKind.DEBT_PAYMENT -> categories.filter { it.envelopeType == EnvelopeType.DEBT_SERVICE }
            TransactionKind.ADJUSTMENT_INCREASE, TransactionKind.ADJUSTMENT_DECREASE ->
                categories.filter { it.envelopeType == EnvelopeType.ADJUSTMENT }
            TransactionKind.INCOME, TransactionKind.LOAN_PROCEEDS,
            TransactionKind.TRANSFER_OUT, TransactionKind.TRANSFER_IN -> emptyList()
        }
        return if (pool.isEmpty()) null else pool.random(random)
    }

    private fun randomDate(random: Random, periods: List<BudgetPeriod>, openIndex: Int): LocalDate {
        val period = periods[random.nextInt(0, openIndex + 1)]
        return period.start.plusDays(random.nextLong(0, periodLengthDays))
    }

    private fun randomAmount(random: Random): Money = Money.ofCentavos(random.nextLong(1, 500_001))

    private fun randomAccounts(random: Random): List<Account> = listOf(
        anAccount("cash", AccountType.CASH, Money.ofCentavos(random.nextLong(0, 2_000_001))),
        anAccount("wallet", AccountType.EWALLET, Money.ofCentavos(random.nextLong(0, 2_000_001))),
        anAccount("bank", AccountType.BANK, Money.ofCentavos(random.nextLong(0, 2_000_001))),
        anAccount("card", AccountType.CREDIT_LINE, -Money.ofCentavos(random.nextLong(1, 2_000_001))),
    )

    private fun randomCategories(random: Random): List<Category> = listOf(
        aCategory("spend-a", EnvelopeType.SPENDABLE, rolloverEnabled = random.nextBoolean()),
        aCategory("spend-b", EnvelopeType.SPENDABLE, rolloverEnabled = random.nextBoolean()),
        aCategory("reserved", EnvelopeType.RESERVED, rolloverEnabled = random.nextBoolean()),
        aCategory("goal", EnvelopeType.GOAL, rolloverEnabled = random.nextBoolean()),
        aCategory("debt-service", EnvelopeType.DEBT_SERVICE, rolloverEnabled = random.nextBoolean()),
        aCategory("adjustment", EnvelopeType.ADJUSTMENT, rolloverEnabled = random.nextBoolean()),
    )

    private fun anAccount(id: String, type: AccountType, openingBalance: Money): Account = Account(
        id = id,
        name = id,
        type = type,
        openingBalance = openingBalance,
        debtId = if (type.isCreditLine) "debt-$id" else null,
        archived = false,
    )

    private fun aCategory(
        id: String,
        type: EnvelopeType,
        rolloverEnabled: Boolean = false,
    ): Category = Category(
        id = id,
        name = id,
        envelopeType = type,
        group = "test",
        rolloverEnabled = rolloverEnabled,
        archived = false,
        goalTarget = if (type == EnvelopeType.GOAL) Money.ofPesos(100_000) else null,
        goalDate = if (type == EnvelopeType.GOAL) LocalDate.of(2027, 1, 1) else null,
    )

    // Factory mirrors the Transaction constructor's fields, so the parameter list stays long.
    @Suppress("LongParameterList")
    private fun aTransaction(
        id: String,
        accountId: String,
        kind: TransactionKind,
        amount: Money,
        date: LocalDate,
        categoryId: String?,
        transferGroupId: String? = null,
    ): Transaction = Transaction(
        id = id,
        accountId = accountId,
        kind = kind,
        amount = amount,
        date = date,
        categoryId = categoryId,
        transferGroupId = transferGroupId,
        payee = "Payee",
        note = null,
        createdAt = createdAt,
    )

    private companion object {
        val REQUIRED_REACH = listOf("transfer", "assign", "sweep", "backdated", "credit-owed", "over-assigned")
    }
}
