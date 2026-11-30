package de.devsylum.mcmmogui.menu

/**
 * Potions as Minecraft names and colours them (PotionContents), apart from Bukkit's types so that it can be tested.
 * mcMMO keeps a treasure potion as an ItemStack whose PotionMeta has the base type its config names
 * (TreasureEntryLoader.buildPotionItem in 2.3, FishingTreasureConfig in 2.2): McmmoExtras reads it from there.
 */
internal object Potions {

    /** The items whose name and colour come from their potion. */
    val ITEMS = setOf("potion", "splash_potion", "lingering_potion", "tipped_arrow")

    /** PotionContents.BASE_POTION_COLOR: water, and any potion without a visible effect. */
    const val BASE_COLOR = 0x385DC6

    /** One effect as PotionContents.getColorOptional counts it. */
    data class Effect(val rgb: Int, val amplifier: Int, val visible: Boolean = true)

    /**
     * "item.minecraft.splash_potion.effect.healing": the item's own key, then `.effect.` and the potion's name.
     * Minecraft names a long or strong potion as its base ("strong_healing" is a Splash Potion of Healing), and one
     * without a potion "empty" (Uncraftable Potion). [potion]: the registry key's path.
     */
    fun translationKey(itemKey: String, potion: String?): String = "$itemKey.effect." + (potion?.let(::baseName) ?: "empty")

    fun baseName(potion: String): String = potion.removePrefix("long_").removePrefix("strong_")

    /**
     * PotionContents.getColor: the custom colour where one is set, else the visible effects' colours averaged,
     * each counted amplifier + 1 times; [BASE_COLOR] without any.
     */
    fun color(custom: Int?, effects: List<Effect>): Int {
        if (custom != null) return custom and 0xFFFFFF
        var r = 0
        var g = 0
        var b = 0
        var total = 0
        for (effect in effects) {
            if (!effect.visible) continue
            val weight = effect.amplifier + 1
            r += weight * (effect.rgb shr 16 and 0xFF)
            g += weight * (effect.rgb shr 8 and 0xFF)
            b += weight * (effect.rgb and 0xFF)
            total += weight
        }
        if (total == 0) return BASE_COLOR
        return (r / total shl 16) or (g / total shl 8) or (b / total)
    }
}
