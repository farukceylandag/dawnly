package app.dawnly.core

/** Hides what must not be readable on a home screen. */
object Redactor {
    private val code = Regex("""(?<![\d.,])\d{4,8}(?!\d|[.,]\d)""")
    private val digit = Regex("""\d""")

    /** Masks standalone 4 to 8 digit runs, which covers one-time codes. */
    fun hideCodes(text: String): String = code.replace(text, "••••")

    /** Masks every digit, used for money until the card is tapped. */
    fun hideAmounts(text: String): String = digit.replace(text, "•")
}
