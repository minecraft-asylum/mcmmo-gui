package de.devsylum.mcmmogui.text

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.format.NamedTextColor
import java.util.Locale

object Format {

    private val locale: Locale get() = Texts.current.locale

    fun number(n: Int): String = String.format(locale, "%,d", n)

    /** "3.5 %", "0.01 %": a chance in percent, up to two decimals; never 0 % for one above nothing. */
    fun chance(percent: Double): String {
        val shown = if (percent > 0.0 && percent < MIN_CHANCE) MIN_CHANCE else percent
        return decimals(shown, 2) + " %"
    }

    /**
     * "1 in 12,000": the chance [percent] as odds, to two significant figures. One unit: its spaces don't break (the
     * client wraps a dialog's text only at a plain space, and draws a no-break space a pixel wider).
     */
    fun oneIn(percent: Double): String = unbroken(Texts.current.get("menu.one-in", number(odds(percent))))

    const val NO_BREAK = '\u00A0'

    /** [text] with its spaces as no-break spaces: kept on one line. */
    fun unbroken(text: String): String = text.replace(' ', NO_BREAK)

    /** Two significant figures of 100 / [percent]; 1 for a sure thing. */
    fun odds(percent: Double): Int {
        if (percent <= 0.0) return 0
        val n = 100.0 / percent
        if (n < 1.5) return 1
        val step = Math.pow(10.0, maxOf(0.0, Math.floor(Math.log10(n)) - 1))
        return (Math.round(n / step) * step).toInt()
    }

    /** "×1.5", "×2": an XP rate, up to two decimals, in the plugin's locale (mcMMO's own broadcast writes "1.5x"). */
    fun rate(x: Double): String = "×" + decimals(x, 2)

    /** "1 h 20 min", "5 min", "2 d 3 h": how long something has been running, to the minute, in the locale's units. */
    fun duration(millis: Long): String {
        val minutes = maxOf(0L, millis / 60_000)
        val days = (minutes / (24 * 60)).toInt()
        val hours = (minutes / 60 % 24).toInt()
        val mins = (minutes % 60).toInt()
        val texts = Texts.current
        return when {
            days > 0 -> if (hours > 0) texts.get("menu.duration.days-hours", number(days), number(hours)) else texts.get("menu.duration.days", number(days))
            hours > 0 -> if (mins > 0) texts.get("menu.duration.hours-minutes", number(hours), number(mins)) else texts.get("menu.duration.hours", number(hours))
            else -> texts.get("menu.duration.minutes", number(mins))
        }
    }

    /** "50 %": a whole percentage, as [chance] writes one. */
    fun wholePercent(n: Int): String = number(n) + " %"

    private fun decimals(x: Double, places: Int): String {
        val format = java.text.NumberFormat.getNumberInstance(locale)
        format.maximumFractionDigits = places
        format.minimumFractionDigits = 0
        format.roundingMode = java.math.RoundingMode.HALF_UP
        return format.format(x)
    }

    private const val MIN_CHANCE = 0.01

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
