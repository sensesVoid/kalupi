package id.kalupi.model

object MoneyFormatter {
    private const val FRACTION_DIGITS = 2
    private const val GROUP_DIGITS = 3

    fun format(money: Money): String {
        val digits = money.centavos.toString().removePrefix("-").padStart(FRACTION_DIGITS + 1, '0')
        val whole = digits.dropLast(FRACTION_DIGITS)
        val fraction = digits.takeLast(FRACTION_DIGITS)
        val grouped = whole.reversed().chunked(GROUP_DIGITS).joinToString(",").reversed()
        val sign = if (money.isNegative()) "-" else ""
        return sign + "₱" + grouped + "." + fraction
    }
}
