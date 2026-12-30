package app.dawnly.core

/** Hides what must not be readable on a home screen. */
object Redactor {
    private const val CURRENCY = "(?:[Tt][Ll]|TRY|USD|EUR|GBP|RUB|₺|\\$|€|£|₽|₹|¥)"
    private val amount = Regex("(?:$CURRENCY\\s?\\d|\\d\\s?$CURRENCY(?![A-Za-z]))")

    /** True when the text states a sum of money. */
    fun hasAmount(text: String): Boolean = amount.containsMatchIn(text)

    private val code = Regex("""(?<![\d.,])(?:\d{3}[ -]\d{3}|\d{4,8})(?!\d|[.,]\d)""")
    private val currencyBefore = Regex("(?<!\\d)(?<!\\d\\s)$CURRENCY\\s?$")
    private val currencyAfter = Regex("^\\s?$CURRENCY(?![A-Za-z])(?!\\s?\\d)")
    private val digit = Regex("""\d""")

    /** Masks one-time codes: 4 to 8 digits, or 3 and 3. Sums of money are left for [hideAmounts]. */
    fun hideCodes(text: String): String =
        code.replace(text) { match ->
            val money =
                currencyBefore.containsMatchIn(text.substring(0, match.range.first)) ||
                    currencyAfter.containsMatchIn(text.substring(match.range.last + 1))
            if (money) match.value else "••••"
        }

    /** Masks every digit, used for money until the card is tapped. */
    fun hideAmounts(text: String): String = digit.replace(text, "•")
}
