package id.kalupi.domain.capture

import id.kalupi.model.Money

private const val PREFIX_LENGTH = 3

object NotificationParsers {
    private val parsers = listOf(
        GcashParser,
        MayaParser,
        BankParser
    )

    fun forPackage(packageName: String): NotificationParser? {
        return parsers.find { it.packages.contains(packageName) }
    }

    /** Extract a Money amount from notification text.
     *  Handles: ₱1,248.50, PHP 1,248.50, P248, 1,248.50 PHP
     *  Returns centavos as Long (no Double). */
    private fun extractAmount(text: String): Money? {
        val normalized = text
            .replace("PHP", "")
            .replace("php", "")
            .replace("₱", "")
            .replace(",", "")
            .trim()

        val digitToken = normalized.split(" ").firstOrNull { it.any { it.isDigit() } }
        return when (digitToken) {
            null -> null
            else -> {
                val parts = digitToken.split(".")
                when (parts.size) {
                    1 -> Money((parts[0].filter { it.isDigit() } + "00").toLong())
                    2 -> {
                        val whole = parts[0].filter { it.isDigit() }
                        val fraction = parts[1].take(2).padEnd(2, '0')
                        Money((whole + fraction).toLong())
                    }
                    else -> null
                }
            }
        }
    }

    /** Extract merchant text after the last "to " or "at " in the text.
     *  Returns trimmed merchant string, or empty if not found. */
    private fun extractMerchant(text: String): String {
        val lower = text.lowercase()
        val toIndex = lastIndexOfSafe(lower, "to ")
        val atIndex = lastIndexOfSafe(lower, "at ")

        var merchantStart = -1
        if (toIndex >= 0 && (atIndex < 0 || toIndex >= atIndex)) {
            merchantStart = toIndex + PREFIX_LENGTH
        } else if (atIndex >= 0) {
            merchantStart = atIndex + PREFIX_LENGTH
        }

        return if (merchantStart >= 0 && merchantStart <= text.length) {
            text.substring(merchantStart).trim()
        } else {
            ""
        }
    }

    private fun lastIndexOfSafe(text: String, substr: String): Int {
        return text.lastIndexOf(substr)
    }

    /** Check if the notification text is a received‑money message that should be ignored. */
    private fun isReceivedMoney(text: String): Boolean {
        val lower = text.lowercase()
        return lower.contains("you received") ||
            lower.contains("received from") ||
            lower.contains("cash in") ||
            lower.contains("credited")
    }

    /** GCash parser for com.globe.gcash.android package. */
    object GcashParser : NotificationParser {
        override val packages: Set<String> = setOf("com.globe.gcash.android")

        override fun parse(title: String, text: String): ParsedNotification? {
            val combined = "$title $text".lowercase()
            var result: ParsedNotification? = null

            if (!isReceivedMoney(combined)) {
                val amount = extractAmount(combined)
                if (amount != null) {
                    val merchant = extractMerchant(combined)
                    if (merchant.isNotEmpty()) {
                        result = ParsedNotification(amount, merchant)
                    }
                }
            }

            return result
        }
    }

    /** Maya parser for com.paymaya package. */
    object MayaParser : NotificationParser {
        override val packages: Set<String> = setOf("com.paymaya")

        override fun parse(title: String, text: String): ParsedNotification? {
            val combined = "$title $text".lowercase()
            var result: ParsedNotification? = null

            if (!isReceivedMoney(combined)) {
                val amount = extractAmount(combined)
                if (amount != null) {
                    val merchant = extractMerchant(combined)
                    if (merchant.isNotEmpty()) {
                        result = ParsedNotification(amount, merchant)
                    }
                }
            }

            return result
        }
    }

    /** Shared bank parser for major Philippine bank packages. */
    object BankParser : NotificationParser {
        override val packages: Set<String> =
            setOf(
                "com.bpi.ng.app",
                "com.bdo.mobilebanking",
                "com.metrobank.mobile",
                "com.unionbankph.online",
                "com.securitybank.mobile"
            )

        override fun parse(title: String, text: String): ParsedNotification? {
            val combined = "$title $text".lowercase()
            var result: ParsedNotification? = null

            if (!isReceivedMoney(combined)) {
                val amount = extractAmount(combined)
                if (amount != null) {
                    val merchant = extractMerchant(combined)
                    if (merchant.isNotEmpty()) {
                        result = ParsedNotification(amount, merchant)
                    }
                }
            }

            return result
        }
    }
}
