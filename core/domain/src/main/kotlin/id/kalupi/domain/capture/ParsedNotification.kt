package id.kalupi.domain.capture

import id.kalupi.model.Money

data class ParsedNotification(
    val amount: Money,
    val merchant: String
)
