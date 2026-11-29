package de.devsylum.mcmmogui.text

/**
 * mcMMO breaks its guides by hand into lines short enough for chat. A dialog wraps text itself, so a paragraph's
 * lines are joined again; an empty line or a heading (`&3`, the text is `&e`) starts a new one.
 */
object Guide {

    data class Block(val heading: Boolean, val text: String)

    private const val HEADING = "§3"
    private const val TEXT = "§e"

    fun blocks(section: String): List<Block> {
        val blocks = mutableListOf<Block>()
        val paragraph = StringBuilder()
        fun flush() {
            if (paragraph.isNotBlank()) blocks += Block(false, paragraph.toString().replace(SPACES, " ").trim())
            paragraph.clear()
        }
        for (line in section.split('\n')) {
            val codes = Legacy.leadingCodes(line)
            val text = Legacy.strip(line).trim()
            when {
                text.isEmpty() -> flush()
                codes.contains(HEADING) -> {
                    flush()
                    blocks += Block(true, text)
                }
                // Another colour than the text's (a red warning line) is a paragraph of its own
                codes.isNotEmpty() && !codes.contains(TEXT) -> {
                    flush()
                    paragraph.append(text)
                    flush()
                }
                else -> {
                    if (paragraph.isNotEmpty()) paragraph.append(' ')
                    paragraph.append(text)
                }
            }
        }
        flush()
        return blocks
    }

    private val SPACES = Regex("\\s{2,}")
}
