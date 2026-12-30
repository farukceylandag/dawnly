package app.dawnly.core

/** A link to a shared chat, which opens that very chat again. */
data class ChatLink(
    val app: String,
    val url: String,
) {
    companion object {
        private val STARTS =
            mapOf(
                "https://claude.ai/share/" to "com.anthropic.claude",
                "https://chatgpt.com/share/" to "com.openai.chatgpt",
                "https://chat.openai.com/share/" to "com.openai.chatgpt",
                "https://g.co/gemini/share/" to "com.google.android.apps.bard",
                "https://gemini.google.com/share/" to "com.google.android.apps.bard",
                "https://grok.com/share/" to "ai.x.grok",
                "https://www.perplexity.ai/search/" to "ai.perplexity.app.android",
            )

        /** An address ends at a space or at the bracket or quote around it. */
        private val LINK = Regex("""https://[^\s()<>\[\]"]+""")

        /** The first such link among the words, or null. */
        fun find(text: String): ChatLink? =
            LINK.findAll(text).firstNotNullOfOrNull { match ->
                val word = match.value.trimEnd('.', ',', ';', ':', '!', '?', '\'')
                STARTS.entries
                    .firstOrNull { word.startsWith(it.key) && word.length > it.key.length }
                    ?.let { ChatLink(it.value, word) }
            }
    }
}
