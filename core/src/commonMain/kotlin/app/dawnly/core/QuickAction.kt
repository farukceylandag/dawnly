package app.dawnly.core

/** A ready-made request. Prompts are English, `%s` is the phone's language. */
enum class QuickAction(
    private val prompt: String,
) {
    REPLY("Write a short, polite reply to this message. Reply in the language of the message."),
    TRANSLATE("Translate this into %s. If it is already %s, translate it into English."),
    SUMMARIZE("Summarize this in short bullet points, in %s."),
    CHECK("Check this for factual and writing mistakes and list them, in %s."),
    DECLINE("Write a polite reply that says no. Reply in the language of the message."),
    EXPLAIN_ERROR("What is the error in this image and how do I fix it? Answer in %s."),
    EXPLAIN_BILL("Explain the amounts and the due date in this document, in %s."),
    DESCRIBE_IMAGE("Describe briefly what is in this image, in %s."),
    TRANSLATE_IMAGE("Translate the text in this image into %s."),
    ;

    fun prompt(language: String): String = prompt.replace("%s", language)

    companion object {
        val FOR_TEXT = listOf(REPLY, TRANSLATE, SUMMARIZE, CHECK, DECLINE)
        val FOR_IMAGE = listOf(EXPLAIN_ERROR, EXPLAIN_BILL, DESCRIBE_IMAGE, TRANSLATE_IMAGE)

        /** Asks one AI to check another's answer. The answer follows the returned text. */
        fun secondOpinion(
            question: String,
            language: String,
        ): String =
            "I asked another AI the question below and got the answer that follows. " +
                "Check the answer and say what is wrong or missing, in $language.\n\n" +
                "QUESTION:\n$question\n\nANSWER:"
    }
}
