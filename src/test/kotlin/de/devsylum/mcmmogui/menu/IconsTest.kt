package de.devsylum.mcmmogui.menu

import com.gmail.nossr50.datatypes.skills.PrimarySkillType
import de.devsylum.mcmmogui.text.Sprites
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull

class IconsTest {

    @Test
    fun `Repair and Salvage show the blocks mcMMO makes their anvils of`() {
        // Skills.Repair.Anvil_Material IRON_BLOCK, Skills.Salvage.Anvil_Material GOLD_BLOCK: mcMMO's defaults
        val icons = Icons(repairAnvil = "iron_block", salvageAnvil = "gold_block")
        assertEquals("iron_block", icons.of(PrimarySkillType.REPAIR))
        assertEquals("gold_block", icons.of(PrimarySkillType.SALVAGE))
        assertEquals("diamond_block", Icons(repairAnvil = "DIAMOND_BLOCK").of(PrimarySkillType.REPAIR))
    }

    @Test
    fun `unset or not drawable - mcMMO's defaults`() {
        assertEquals("iron_block", Icons().of(PrimarySkillType.REPAIR))
        assertEquals("gold_block", Icons().of(PrimarySkillType.SALVAGE))
        assertEquals("iron_block", Icons(repairAnvil = "no_such_block").of(PrimarySkillType.REPAIR))
    }

    @Test
    fun `woodcutting and axes look different`() {
        assertEquals("copper_axe", Icons().of(PrimarySkillType.WOODCUTTING))
        assertNotEquals(Icons().of(PrimarySkillType.AXES), Icons().of(PrimarySkillType.WOODCUTTING))
    }

    @Test
    fun `herbalism is wheat`() {
        assertEquals("wheat", Icons().of(PrimarySkillType.HERBALISM))
    }

    @Test
    fun `every skill's icon can be drawn in a dialog`() {
        for (skill in PrimarySkillType.entries) assertNotNull(Sprites.of(Icons().of(skill)), skill.name)
    }
}

class IconsDefaultTest {
    @Test
    fun `a skill a later mcMMO adds gets the default icon`() {
        assertEquals(Icons.DEFAULT, Icons().of("SOME_NEW_SKILL"))
        assertNotNull(Sprites.of(Icons.DEFAULT))
    }
}
