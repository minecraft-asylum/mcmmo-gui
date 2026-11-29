package de.devsylum.mcmmogui.platform

import de.devsylum.mcmmogui.text.Sprite
import net.kyori.adventure.text.ObjectComponent
import net.kyori.adventure.text.`object`.SpriteObjectContents
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FeaturesTest {

    @Test
    fun `server versions as Bukkit reports them`() {
        assertEquals(listOf(1, 21, 8), Features.parse("1.21.8-R0.1-SNAPSHOT"))
        assertEquals(listOf(26, 3, 0), Features.parse("26.3-R0.1-SNAPSHOT"))
        assertEquals(listOf(26, 1, 2), Features.parse("26.1.2.build.12-stable"))
    }

    @Test
    fun `sprites and heads from 1_21_9, the item atlas from 1_21_11`() {
        assertEquals(Features(objects = false, itemAtlas = false), Features.of("1.21.6-R0.1-SNAPSHOT", adventureHasObjects = true))
        assertEquals(Features(objects = false, itemAtlas = false), Features.of("1.21.8-R0.1-SNAPSHOT", adventureHasObjects = true))
        assertEquals(Features(objects = true, itemAtlas = false), Features.of("1.21.10-R0.1-SNAPSHOT", adventureHasObjects = true))
        assertEquals(Features(objects = true, itemAtlas = true), Features.of("1.21.11-R0.1-SNAPSHOT", adventureHasObjects = true))
        assertEquals(Features(objects = true, itemAtlas = true), Features.of("26.3-R0.1-SNAPSHOT", adventureHasObjects = true))
    }

    @Test
    fun `an Adventure without object components gets none, whatever the version`() {
        assertFalse(Features.of("26.3-R0.1-SNAPSHOT", adventureHasObjects = false).objects)
    }

    @Test
    fun `before the item atlas, item sprites are read from the block atlas`() {
        val sprite = Sprite("items", "item/iron_pickaxe")
        fun atlas(itemAtlas: Boolean) = ((sprite.component(itemAtlas) as ObjectComponent).contents() as SpriteObjectContents).atlas().value()
        assertEquals("items", atlas(true))
        assertEquals("blocks", atlas(false))
        // A block's sprite is in the block atlas either way
        assertTrue(((Sprite("blocks", "block/iron_block").component(true) as ObjectComponent).contents() as SpriteObjectContents).atlas().value() == "blocks")
    }
}
