package id.kalupi.transactions

import id.kalupi.model.Money
import id.kalupi.model.TransactionKind
import java.time.LocalDate

data class ActivityFilter(
    val dateFrom: LocalDate? = null,
    val dateTo: LocalDate? = null,
    val minAmount: Money? = null,
    val maxAmount: Money? = null,
    val categoryId: String? = null,
    val accountId: String? = null,
    val kind: TransactionKind? = null,
) {
    val isActive: Boolean
        get() = dateFrom != null || dateTo != null || minAmount != null || maxAmount != null ||
            categoryId != null || accountId != null || kind != null
}
