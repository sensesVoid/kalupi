package id.kalupi.model

import java.time.Instant

/** Where a parsed notification candidate stands in the quarantine queue. */
enum class QuarantineStatus { PENDING, CONFIRMED, IGNORED }

/**
 * A parsed notification waiting for the user's review. It is never a transaction
 * by itself: only an explicit confirm turns it into one.
 */
data class QuarantineCandidate(
    val id: String,
    val packageName: String,
    val rawText: String,
    val amount: Money,
    val merchant: String,
    val postedAt: Instant,
    val status: QuarantineStatus = QuarantineStatus.PENDING,
) {
    init {
        require(id.isNotBlank()) { "candidate id must not be blank" }
        require(packageName.isNotBlank()) { "package name must not be blank" }
        require(rawText.isNotBlank()) { "raw text must not be blank" }
        require(amount > Money.ZERO) { "candidate amount must be positive" }
        require(merchant.isNotBlank()) { "merchant must not be blank" }
    }
}

/** A learned payee -> category mapping, applied to the next occurrence of the payee. */
data class MerchantRule(val payee: String, val categoryId: String) {
    init {
        require(payee.isNotBlank()) { "payee must not be blank" }
        require(categoryId.isNotBlank()) { "category id must not be blank" }
    }
}
