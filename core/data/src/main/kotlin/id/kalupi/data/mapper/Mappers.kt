package id.kalupi.data.mapper

import id.kalupi.database.entity.AccountEntity
import id.kalupi.database.entity.AllocationEntity
import id.kalupi.database.entity.BudgetPeriodEntity
import id.kalupi.database.entity.CategoryEntity
import id.kalupi.database.entity.DebtEntity
import id.kalupi.database.entity.DebtPaymentEntity
import id.kalupi.database.entity.MarketPriceEntity
import id.kalupi.database.entity.MarketProductEntity
import id.kalupi.database.entity.PayScheduleEntity
import id.kalupi.database.entity.TransactionEntity
import id.kalupi.model.Account
import id.kalupi.model.AccountType
import id.kalupi.model.Allocation
import id.kalupi.model.BudgetPeriod
import id.kalupi.model.Category
import id.kalupi.model.Debt
import id.kalupi.model.DebtPayment
import id.kalupi.model.EnvelopeType
import id.kalupi.model.MarketPrice
import id.kalupi.model.MarketProduct
import id.kalupi.model.Money
import id.kalupi.model.PayFrequency
import id.kalupi.model.PaySchedule
import id.kalupi.model.Transaction
import id.kalupi.model.TransactionKind
import java.time.Instant
import java.time.LocalDate

// The only place Room entities and core:model types meet. Decoding is strict — an unknown
// enum or malformed ISO date throws — so a corrupted row cannot quietly change a balance.

private fun <T : Enum<T>> decode(entries: List<T>, stored: String, label: String): T =
    entries.firstOrNull { it.name == stored }
        ?: throw IllegalArgumentException("unknown $label: '$stored'")

fun Account.toEntity(): AccountEntity = AccountEntity(
    id = id,
    name = name,
    type = type.name,
    openingBalanceCentavos = openingBalance.centavos,
    debtId = debtId,
    archived = archived,
)

fun AccountEntity.toAccount(): Account = Account(
    id = id,
    name = name,
    type = decode(AccountType.entries, type, "account type"),
    openingBalance = Money.ofCentavos(openingBalanceCentavos),
    debtId = debtId,
    archived = archived,
)

fun Transaction.toEntity(): TransactionEntity = TransactionEntity(
    id = id,
    accountId = accountId,
    kind = kind.name,
    amountCentavos = amount.centavos,
    date = date.toString(),
    categoryId = categoryId,
    transferGroupId = transferGroupId,
    payee = payee,
    note = note,
    createdAt = createdAt.toString(),
)

fun TransactionEntity.toTransaction(): Transaction = Transaction(
    id = id,
    accountId = accountId,
    kind = decode(TransactionKind.entries, kind, "transaction kind"),
    amount = Money.ofCentavos(amountCentavos),
    date = LocalDate.parse(date),
    categoryId = categoryId,
    transferGroupId = transferGroupId,
    payee = payee,
    note = note,
    createdAt = Instant.parse(createdAt),
)

fun Category.toEntity(): CategoryEntity = CategoryEntity(
    id = id,
    name = name,
    envelopeType = envelopeType.name,
    group = group,
    rolloverEnabled = rolloverEnabled,
    archived = archived,
    goalTargetCentavos = goalTarget?.centavos,
    goalDate = goalDate?.toString(),
)

fun CategoryEntity.toCategory(): Category = Category(
    id = id,
    name = name,
    envelopeType = decode(EnvelopeType.entries, envelopeType, "envelope type"),
    group = group,
    rolloverEnabled = rolloverEnabled,
    archived = archived,
    goalTarget = goalTargetCentavos?.let { Money.ofCentavos(it) },
    goalDate = goalDate?.let { LocalDate.parse(it) },
)

fun PaySchedule.toEntity(): PayScheduleEntity = PayScheduleEntity(
    id = id,
    frequency = frequency.name,
    anchorDay1 = anchorDay1,
    anchorDay2 = anchorDay2,
    effectiveFrom = effectiveFrom.toString(),
)

fun PayScheduleEntity.toPaySchedule(): PaySchedule = PaySchedule(
    id = id,
    frequency = decode(PayFrequency.entries, frequency, "pay frequency"),
    anchorDay1 = anchorDay1,
    anchorDay2 = anchorDay2,
    effectiveFrom = LocalDate.parse(effectiveFrom),
)

fun BudgetPeriod.toEntity(): BudgetPeriodEntity = BudgetPeriodEntity(
    id = id,
    start = start.toString(),
    end = end.toString(),
    index = index,
    closedAt = closedAt?.toString(),
)

fun BudgetPeriodEntity.toBudgetPeriod(): BudgetPeriod {
    require(id == start) { "budget period id '$id' does not match its start '$start'" }
    return BudgetPeriod(
        start = LocalDate.parse(start),
        end = LocalDate.parse(end),
        index = index,
        closedAt = closedAt?.let { Instant.parse(it) },
    )
}

fun Allocation.toEntity(): AllocationEntity = AllocationEntity(
    categoryId = categoryId,
    periodId = periodId,
    assignedCentavos = assigned.centavos,
)

fun AllocationEntity.toAllocation(): Allocation = Allocation(
    categoryId = categoryId,
    periodId = periodId,
    assigned = Money.ofCentavos(assignedCentavos),
)

fun Debt.toEntity(): DebtEntity = DebtEntity(
    id = id,
    name = name,
    isCreditLine = isCreditLine,
    openingBalanceCentavos = openingBalance?.centavos,
    annualRate = annualRate,
    termPeriods = termPeriods,
    fixedPaymentCentavos = fixedPayment?.centavos,
    minimumPaymentCentavos = minimumPayment?.centavos,
    dueDay = dueDay,
)

fun DebtEntity.toDebt(): Debt = Debt(
    id = id,
    name = name,
    isCreditLine = isCreditLine,
    openingBalance = openingBalanceCentavos?.let { Money.ofCentavos(it) },
    annualRate = annualRate,
    termPeriods = termPeriods,
    fixedPayment = fixedPaymentCentavos?.let { Money.ofCentavos(it) },
    minimumPayment = minimumPaymentCentavos?.let { Money.ofCentavos(it) },
    dueDay = dueDay,
)

fun DebtPayment.toEntity(): DebtPaymentEntity = DebtPaymentEntity(
    id = id,
    debtId = debtId,
    amountCentavos = amount.centavos,
    principalCentavos = principal.centavos,
    interestCentavos = interest.centavos,
    date = date.toString(),
    transactionId = transactionId,
)

fun DebtPaymentEntity.toDebtPayment(): DebtPayment = DebtPayment(
    id = id,
    debtId = debtId,
    amount = Money.ofCentavos(amountCentavos),
    principal = Money.ofCentavos(principalCentavos),
    interest = Money.ofCentavos(interestCentavos),
    date = LocalDate.parse(date),
    transactionId = transactionId,
)

fun MarketProduct.toEntity(): MarketProductEntity = MarketProductEntity(
    id = id,
    name = name,
    category = category,
    unit = unit,
)

fun MarketProductEntity.toMarketProduct(): MarketProduct = MarketProduct(
    id = id,
    name = name,
    category = category,
    unit = unit,
)

// The model's price carries no row id; the entity's auto-generated id is storage only.
fun MarketPrice.toEntity(): MarketPriceEntity = MarketPriceEntity(
    productId = productId,
    centavos = centavos.centavos,
    source = source,
    observedAt = observedAt.toEpochMilli(),
)

fun MarketPriceEntity.toMarketPrice(): MarketPrice = MarketPrice(
    productId = productId,
    centavos = Money.ofCentavos(centavos),
    source = source,
    observedAt = Instant.ofEpochMilli(observedAt),
)
