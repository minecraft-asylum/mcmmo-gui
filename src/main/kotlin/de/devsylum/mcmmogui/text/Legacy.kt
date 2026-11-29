package de.devsylum.mcmmogui.text

/** `LocaleLoader.getString` returns legacy `§` codes, made from the file's `&a`, `&#RRGGBB` and `[[GREEN]]`. */
object Legacy {

    private val HEX = Regex("§x(§[0-9a-fA-F]){6}")
    private val CODE = Regex("§[0-9a-fk-orA-FK-OR]")
    // The guides start a heading with §3, text with §e
    private val LEADING = Regex("^(§[0-9a-fk-orA-FK-OR])+")

    fun strip(text: String): String = text.replace(HEX, "").replace(CODE, "")

    fun leadingCodes(line: String): String = LEADING.find(line)?.value ?: ""

    /** `LocaleLoader` returns `!Key.Name!` for a missing key. */
    fun missing(text: String?): Boolean = text == null || text.isBlank() || (text.startsWith("!") && text.endsWith("!"))

    /** "&3{0}: &a{1}" (`Ability.Generic.Template`); null value without ": " (`Ability.Generic.Template.Custom`). */
    fun labelValue(line: String): Pair<String, String?> {
        val plain = strip(line).trim()
        val at = plain.indexOf(": ")
        return if (at <= 0) plain to null else plain.substring(0, at) to plain.substring(at + 2).trim()
    }

    /** "-=Bergbau Anleitung=-" → "Bergbau Anleitung" */
    fun headerTitle(text: String): String = strip(text).trim().trim('-', '=', '[', ']', ' ').trim()
}
