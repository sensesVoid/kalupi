package id.kalupi.model

import kotlin.math.abs

@JvmInline
value class Money(val centavos: Long) : Comparable<Money> {

    // shortcut: Long overflow wraps silently, upgrade to checked arithmetic only if amounts approach the Long bound.
    operator fun plus(other: Money): Money = Money(centavos + other.centavos)

    operator fun minus(other: Money): Money = Money(centavos - other.centavos)

    operator fun unaryMinus(): Money = Money(-centavos)

    operator fun times(factor: Int): Money = Money(centavos * factor)

    operator fun div(divisor: Int): Money {
        val divisorLong = divisor.toLong()
        var quotient = centavos / divisorLong
        val remainder = centavos % divisorLong
        // Rounding on the remainder keeps HALF_UP exact without leaving Long arithmetic.
        if (remainder != 0L && abs(remainder) * 2 >= abs(divisorLong)) {
            quotient += if ((centavos < 0) xor (divisorLong < 0)) -1 else 1
        }
        return Money(quotient)
    }

    override fun compareTo(other: Money): Int = centavos.compareTo(other.centavos)

    fun isNegative(): Boolean = centavos < 0

    fun isZero(): Boolean = centavos == 0L

    companion object {
        private const val CENTAVOS_PER_PESO = 100L

        val ZERO: Money = Money(0)

        fun ofCentavos(centavos: Long): Money = Money(centavos)

        fun ofPesos(pesos: Long): Money = Money(pesos * CENTAVOS_PER_PESO)

        fun parse(text: String): Money {
            val cleaned = text.filterNot { it == '₱' || it == ' ' || it == ',' }
            val parts = cleaned.split('.')
            require(parts.size <= 2) { "Invalid money amount" }
            val fraction = parts.getOrNull(1).orEmpty()
            require(fraction.length <= 2) { "Invalid money amount" }
            require(!parts[0].startsWith("+-") && !parts[0].startsWith("-+")) { "Invalid money amount" }
            val negative = parts[0].startsWith('-')
            val whole = parts[0].removePrefix("+").removePrefix("-")
            require(whole.all { it.isDigit() } && fraction.all { it.isDigit() }) { "Invalid money amount" }
            require(whole.isNotEmpty() || fraction.isNotEmpty()) { "Invalid money amount" }
            val centavos = (whole.ifEmpty { "0" } + fraction.padEnd(2, '0')).toLong()
            return Money(if (negative) -centavos else centavos)
        }
    }
}
