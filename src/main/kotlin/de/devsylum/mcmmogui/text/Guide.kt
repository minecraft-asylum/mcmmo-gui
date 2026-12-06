package de.devsylum.mcmmogui.text

/**
 * mcMMO breaks its guides by hand into lines short enough for chat. A dialog wraps text itself, so a paragraph's
 * lines are joined again; an empty line or a heading (`&3`, the text is `&e`) starts a new one.
 *
 * Chinese and Japanese put no space between words, so a line break there joins without one: when the line before
 * ends in a Han or kana character or in punctuation after one, and the next line starts with one. A space after
 * full-width punctuation (。，：) goes too, since the mark carries its own. Korean writes spaces and is left alone.
 */
object Guide {

    data class Block(val heading: Boolean, val text: String)

    private const val HEADING = "§3"
    private const val TEXT = "§e"

    fun blocks(section: String): List<Block> {
        val blocks = mutableListOf<Block>()
        val paragraph = StringBuilder()
        fun flush() {
            if (paragraph.isNotBlank()) {
                blocks += Block(false, paragraph.toString().replace(SPACES, " ").replace(AFTER_FULL_WIDTH, "").trim())
            }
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
                    if (paragraph.isNotEmpty() && !joinsTight(paragraph, text)) paragraph.append(' ')
                    paragraph.append(text)
                }
            }
        }
        flush()
        return blocks
    }

    private val SPACES = Regex("\\s{2,}")

    /** Full-width marks that close or separate; the space a line break or a translator put after one goes. */
    private val AFTER_FULL_WIDTH = Regex("(?<=[。，、：；！？）」』】〉》])\\s+")

    /** Half-width punctuation that Chinese texts (mcMMO's zh_CN) use in place of the full-width marks */
    private const val HALF_WIDTH = ".,:;!?)"

    private fun joinsTight(before: CharSequence, next: String): Boolean {
        if (!unspaced(next.first())) return false
        val last = before.last()
        if (unspaced(last)) return true
        if (last !in HALF_WIDTH) return false
        val word = before.trimEnd { it in HALF_WIDTH }
        return word.isNotEmpty() && unspaced(word.last())
    }

    /** Han, kana and CJK or full-width punctuation: characters written without spaces between them */
    private fun unspaced(c: Char): Boolean = when (c.code) {
        in 0x3000..0x30FF, in 0x31F0..0x31FF, in 0x3400..0x4DBF, in 0x4E00..0x9FFF, in 0xF900..0xFAFF -> true
        in 0xFF00..0xFF9F -> true // full-width forms and half-width kana; half-width Hangul from 0xFFA0 is not
        else -> false
    }
}
