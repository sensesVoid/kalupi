package id.kalupi.domain.capture

import id.kalupi.model.Money

private const val PREFIX_LENGTH = 3

private const val CENTAVOS_PER_PESO = 100L

// Where a learned payee ends: a sentence, a middle-dot separator, " - " or a reference marker.
private val MERCHANT_TAIL = Regex("""(?i)\s*(?:[.·]|\s-\s|\bref\b)""")

object NotificationParsers {
    private val parsers = listOf(
        GcashParser,
        MayaParser,
        BankParser
    )

    fun forPackage(packageName: String): NotificationParser? {
        return parsers.find { it.packages.contains(packageName) }
    }

    /** Extract a currency-anchored Money amount from notification text.
     *  Anchors: ₱, PHP, or standalone P followed by digits/commas with optional .dd.
     *  Rejects fractions that are not exactly 2 decimal digits (0 digits OK as whole pesos).
     *  Returns centavos as Long (no Double). */
    private fun extractAmount(text: String): Money? {
        val lowered = text.lowercase()

        // Helper: parse a normalized amount string (no currency, no commas) into Money
        fun parseAmountStr(amountStr: String): Money? {
            val normalized = amountStr.replace(",", "").trim()
            val parts = normalized.split(".")
            return when (parts.size) {
                1 -> {
                    val whole = parts[0].filter { it.isDigit() }.toLongOrNull() ?: return null
                    // Reject an amount whose centavos would overflow Long.
                    if (whole <= 0L || whole > Long.MAX_VALUE / CENTAVOS_PER_PESO) null
                    else Money(whole * CENTAVOS_PER_PESO)
                }
                2 -> {
                    val whole = parts[0].filter { it.isDigit() }
                    val fraction = parts[1]
                    // Reject if fraction is not exactly 2 digits
                    if (fraction.length != 2) null
                    else (whole + fraction).toLongOrNull()?.let { Money(it) }
                }
                else -> null
            }
        }

        // Try all currency anchors in order: ₱, PHP, standalone P
        val anchorPatterns = listOf(
            Regex("₱\\s*[\\d,]+(\\.\\d+)?"),
            Regex("php\\s+[\\d,]+(\\.\\d+)?"),
            Regex("p\\s*[\\d,]+(\\.\\d+)?")
        )

        for (pattern in anchorPatterns) {
            val matcher = pattern.find(lowered)
            if (matcher != null) return parseAmountStr(matcher.value)
        }

        return null
    }

    /** Extract merchant text after the last "to " or "at ", keeping the original case.
     *  The payee stops at a sentence, reference or separator so "GRAB. Ref 88231" learns
     *  "GRAB". Returns an empty string if there is no merchant. */
    private fun extractMerchant(text: String): String {
        val lower = text.lowercase()
        val toIndex = lower.lastIndexOf("to ")
        val atIndex = lower.lastIndexOf("at ")

        val merchantStart = when {
            toIndex >= 0 && (atIndex < 0 || toIndex >= atIndex) -> toIndex + PREFIX_LENGTH
            atIndex >= 0 -> atIndex + PREFIX_LENGTH
            else -> -1
        }

        if (merchantStart !in 0..text.length) return ""
        val tail = text.substring(merchantStart)
        val end = MERCHANT_TAIL.find(tail)?.range?.first ?: tail.length
        return tail.substring(0, end).trim()
    }

    /** Check if the notification text is a received‑money message that should be ignored. */
    private fun isReceivedMoney(text: String): Boolean {
        val lower = text.lowercase()
        return lower.contains("you received") ||
            lower.contains("have received") ||
            lower.contains("received from") ||
            lower.contains("cash in") ||
            lower.contains("credited")
    }

    /** GCash parser for com.globe.gcash.android package. */
    object GcashParser : NotificationParser {
        override val packages: Set<String> = setOf("com.globe.gcash.android")

        override fun parse(title: String, text: String): ParsedNotification? {
            val raw = "$title $text"
            val combined = raw.lowercase()
            var result: ParsedNotification? = null

            if (!isReceivedMoney(combined)) {
                val amount = extractAmount(combined)
                if (amount != null) {
                    val merchant = extractMerchant(raw)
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
            val raw = "$title $text"
            val combined = raw.lowercase()
            var result: ParsedNotification? = null

            if (!isReceivedMoney(combined)) {
                val amount = extractAmount(combined)
                if (amount != null) {
                    val merchant = extractMerchant(raw)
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
            val raw = "$title $text"
            val combined = raw.lowercase()
            var result: ParsedNotification? = null

            if (!isReceivedMoney(combined)) {
                val amount = extractAmount(combined)
                if (amount != null) {
                    val merchant = extractMerchant(raw)
                    if (merchant.isNotEmpty()) {
                        result = ParsedNotification(amount, merchant)
                    }
                }
            }

            return result
        }
    }
}
