package de.devsylum.mcmmogui.text

/**
 * A button label's width in GUI pixels, from the 26.3 client's default font (each glyph plus its pixel of spacing).
 * Listed: every character of the bundled texts and mcMMO's names whose advance isn't 6 px, from the font's bitmaps
 * (font/include/default.json). Chinese, Japanese and Korean come from the unifont, whose size overrides give them a
 * full-width box (font/include/unifont.json): 9 px, Hangul syllables 8 px, except the few the bitmaps draw (〒 ＋). No-break spaces are a blank half-width
 * unifont glyph: 5 px. Other characters count as 6 px, which may be a pixel or two off for rare ones; Thai is narrower.
 */
internal object LabelWidth {

    /** 8 px sprite, 4 px space. */
    const val ICON = 12

    /** AbstractButton.TEXT_MARGIN on either side; a longer label scrolls. */
    private const val MARGIN = 2

    private val ADVANCES: Map<Char, Int> = buildMap {
        for ((width, chars) in listOf(
            2 to "!',.:;i|·¡",
            3 to "`l’ìíį",
            4 to " \"()*I[]t{}ÍîïĮ",
            5 to "<>fk°²³“”„\u00A0\u202Fłťгк",
            // Bitmap glyphs inside the unifont's full-width ranges: the bitmap font comes first
            6 to "〒＋",
            7 to "@~»«€–✔ŁДЦдщы",
            8 to "★…ďЖФШЫю",
            9 to "—Щ",
            10 to "æ",
        )) for (c in chars) put(c, width)
    }

    /** The unifont's full-width ranges (size overrides left 0, right 15): CJK, kana, Hangul jamo, full-width forms. */
    private val FULL_WIDTH = listOf(
        '\u1100'..'\u11FF', '\u3001'..'\u30FF', '\u3130'..'\u318F', '\u3200'..'\u9FFF', '\uA960'..'\uA97F',
        '\uD7B0'..'\uD7FF', '\uF900'..'\uFAFF', '\uFF01'..'\uFF5E',
    )

    private fun advance(c: Char): Int = ADVANCES[c] ?: when {
        // Hangul syllables: left 1, right 15
        c in '\uAC00'..'\uD7AF' -> 8
        FULL_WIDTH.any { c in it } -> 9
        else -> 6
    }

    fun of(text: String): Int = text.sumOf(::advance)

    fun fits(label: Int, buttonWidth: Int): Boolean = label <= buttonWidth - 2 * MARGIN
}
