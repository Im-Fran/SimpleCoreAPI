package cl.franciscosolis.simplecoreapi.paper

import cl.franciscosolis.simplecoreapi.modules.item.MaterialCategory
import org.bukkit.Material
import kotlin.test.Test
import kotlin.test.assertEquals

class MaterialCategoryListTest {

    @Test
    fun `the list only names materials of the API`() {
        val names = MaterialCategory.entries.flatMap { it.materials + it.icon }
        assertEquals(emptyList(), names.filter { Material.matchMaterial(it) == null })
    }
}
