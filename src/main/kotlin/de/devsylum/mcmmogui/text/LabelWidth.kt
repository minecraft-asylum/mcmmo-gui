package de.devsylum.mcmmogui.text

/**
 * A button label's width in GUI pixels, from the 26.3 client's default font (each glyph plus its pixel of spacing).
 * Characters not listed count as 6 px, which may be a pixel or two short for rare ones. No-break spaces come from
 * the unifont, a blank half-width glyph: 5 px.
 */
internal object LabelWidth {

    /** 8 px sprite, 4 px space. */
    const val ICON = 12

    /** AbstractButton.TEXT_MARGIN on either side; a longer label scrolls. */
    private const val MARGIN = 2

    private val ADVANCES: Map<Char, Int> = buildMap {
        for ((width, chars) in listOf(
            2 to "!',.:;i|·",
            3 to "`l’",
            4 to " \"()*I[]t{}",
            5 to "<>fk°²³“”„\u00A0\u202F",
            7 to "@~»«€–",
            8 to "★…",
            9 to "—",
        )) for (c in chars) put(c, width)
    }

    fun of(text: String): Int = text.sumOf { ADVANCES[it] ?: 6 }

    fun fits(label: Int, buttonWidth: Int): Boolean = label <= buttonWidth - 2 * MARGIN
}
