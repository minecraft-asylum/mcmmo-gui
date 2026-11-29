package de.devsylum.mcmmogui.text

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.`object`.ObjectContents

/** Before 1.21.11 item textures are in the block atlas. */
data class Sprite(val atlas: String, val path: String) {
    fun component(itemAtlas: Boolean = true): Component {
        val shown = if (!itemAtlas && atlas == ITEMS) BLOCKS else atlas
        return Component.`object`(ObjectContents.sprite(Key.key(shown), Key.key(path)))
    }

    companion object {
        const val ITEMS = "items"
        const val BLOCKS = "blocks"
    }
}

/**
 * A dialog can show only an atlas sprite, not an item, and many items aren't drawn from a sprite of their name
 * (compass_00, a block's side). The table is made from the 26.3 client's assets.
 */
object Sprites {

    private const val RESOURCE = "item-sprites.txt"

    private val table: Map<String, Sprite> by lazy {
        val lines = checkNotNull(Sprites::class.java.getResourceAsStream(RESOURCE)) { "$RESOURCE is missing from the jar" }
            .bufferedReader().use { it.readLines() }
        parse(lines)
    }

    fun of(item: String): Sprite? = table[item]

    internal fun parse(lines: List<String>): Map<String, Sprite> = lines
        .filterNot { it.isBlank() || it.startsWith("#") }
        .associate { line ->
            val (item, atlas, path) = line.trim().split(' ')
            item to Sprite(atlas, path)
        }
}
