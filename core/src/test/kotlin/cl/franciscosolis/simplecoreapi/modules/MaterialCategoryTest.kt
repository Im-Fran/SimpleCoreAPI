package cl.franciscosolis.simplecoreapi.modules

import cl.franciscosolis.simplecoreapi.modules.item.MaterialCategory
import kotlin.test.Test
import kotlin.test.assertTrue

class MaterialCategoryTest {

    @Test
    fun `every category lists its materials`() {
        MaterialCategory.entries.forEach { assertTrue(it.materials.isNotEmpty(), it.name) }
        assertTrue("apple" in MaterialCategory.FOOD_AND_DRINKS.materials)
        assertTrue("goat_horn" in MaterialCategory.TOOLS_AND_UTILITIES.materials)
    }
}
