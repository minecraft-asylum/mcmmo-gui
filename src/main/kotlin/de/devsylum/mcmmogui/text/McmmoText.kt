package de.devsylum.mcmmogui.text

/**
 * The mcMMO texts the party screens read: the party features' names, and the refusals /skills already took from mcMMO
 * before there were party screens. Everything else the menus say is ours (Texts). Read through McmmoLocale, so they
 * follow the server's locale and override file, with our pull requests' texts where mcMMO still shows its stock one
 * (UpstreamTexts); colour codes are stripped. Every key is in mcMMO 2.2.040, 2.2.054 and 2.3.002, with at most [args] placeholders in any
 * language (McmmoTextTest); /skills check says if one is missing.
 */
enum class McmmoText(val key: String, val args: Int = 0) {
    NO_PERMISSION("mcMMO.NoPermission"),
    DOES_NOT_EXIST("Commands.DoesNotExist"),
    INSPECT_OFFLINE("Inspect.Offline"),
    INSPECT_TOO_FAR("Inspect.TooFar"),

    /** The party features' names, as on the party ladder (PartySource.featureName). */
    PARTY_CHAT("Party.Feature.Chat"),
    PARTY_TELEPORT("Party.Feature.Teleport"),
    ALLIANCES("Party.Feature.Alliance"),
    XP_SHARING("Party.Feature.XpShare"),
    ;

    /** Numbers come as strings, already in the locale's format. */
    fun get(vararg args: Any): String = Legacy.strip(lookup(key, args)).trim()

    /** LocaleLoader's "!Key!": a later mcMMO dropped it. */
    fun missing(): Boolean = Legacy.missing(lookup(key, emptyArray()))

    companion object {
        private val SENTENCE_END = charArrayOf('.', '!', '。', '．', '！')

        /**
         * A name of mcMMO's inside a sentence of ours: without the full stop some locales end it with (es: "Alianzas."),
         * which would double the sentence's own. Where the name stands alone it keeps it.
         */
        fun inSentence(name: String): String = name.trimEnd().trimEnd(*SENTENCE_END)

        /** McmmoLocale.text, set on enable. */
        @Volatile
        var lookup: (String, Array<out Any>) -> String = { key, _ -> "!$key!" }
    }
}
