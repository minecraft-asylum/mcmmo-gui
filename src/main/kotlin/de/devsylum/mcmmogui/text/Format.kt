package de.devsylum.mcmmogui.text

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.format.NamedTextColor
import java.util.Locale

object Format {

    private val locale: Locale get() = Texts.current.locale

    fun number(n: Int): String = String.format(locale, "%,d", n)

    fun fraction(xp: Int, needed: Int): Double = if (needed <= 0) 0.0 else (xp.toDouble() / needed).coerceIn(0.0, 1.0)

    /** Never 100 % before the level is reached, never 0 % once there is some. */
    fun percent(fraction: Double): String {
        val p = (fraction * 100).toInt()
        val shown = when {
            fraction > 0.0 && p == 0 -> 1
            fraction < 1.0 && p == 100 -> 99
            else -> p
        }
        return "$shown %"
    }

    const val BAR_SEGMENTS = 40
    private const val BAR = '|'

    fun bar(fraction: Double, segments: Int = BAR_SEGMENTS): Component {
        val filled = (fraction * segments).toInt().coerceIn(0, segments)
        return Component.textOfChildren(
            text(BAR.toString().repeat(filled), NamedTextColor.GREEN),
            text(BAR.toString().repeat(segments - filled), NamedTextColor.DARK_GRAY),
        )
    }

    /** The bar's empty part: on a light background it takes the paler grey, so that the green reads as the filled part. */
    fun isEmptyPart(c: Component): Boolean =
        c is TextComponent && c.color() == NamedTextColor.DARK_GRAY && c.content().isNotEmpty() && c.content().all { it == BAR }
}
