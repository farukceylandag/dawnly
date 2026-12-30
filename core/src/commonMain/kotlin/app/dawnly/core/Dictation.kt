package app.dawnly.core

/**
 * What has been said so far. The phone's recognizer ends at every pause, so it is started again until
 * the speaker stops it or has been quiet for several turns.
 */
class Dictation {
    var said = ""
        private set
    private var quiet = 0

    /** [said] with what is being heard now. */
    fun with(heard: String) = listOf(said, heard).filter { it.isNotEmpty() }.joinToString(" ")

    /** Takes what one turn heard, empty for silence. True while another turn is worth starting. */
    fun take(heard: String): Boolean {
        quiet = if (heard.isEmpty()) quiet + 1 else 0
        said = with(heard)
        return quiet < MOST_QUIET
    }

    private companion object {
        const val MOST_QUIET = 3
    }
}
