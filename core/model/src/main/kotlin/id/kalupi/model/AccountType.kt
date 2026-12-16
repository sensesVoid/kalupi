package id.kalupi.model

enum class AccountType {
    CASH, EWALLET, BANK, CREDIT_LINE;

    val isCreditLine: Boolean get() = this == CREDIT_LINE
}
