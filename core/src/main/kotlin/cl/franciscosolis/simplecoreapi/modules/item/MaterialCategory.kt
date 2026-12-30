package cl.franciscosolis.simplecoreapi.modules.item

import java.util.Properties

private const val RESOURCE = "simplecoreapi/creative-tabs.properties"

private val tabs: Properties by lazy {
    val stream = MaterialCategory::class.java.classLoader.getResourceAsStream(RESOURCE)
        ?: error("Missing resource: $RESOURCE")
    stream.use { input -> Properties().apply { load(input) } }
}

/**
 * The tabs of the creative inventory, in its order and without the operator one. [label] is the
 * English name and [icon] the key of the material that stands for the tab.
 */
public enum class MaterialCategory(public val label: String, public val icon: String) {
    BUILDING_BLOCKS("Building Blocks", "bricks"),
    COLORED_BLOCKS("Colored Blocks", "cyan_wool"),
    NATURAL_BLOCKS("Natural Blocks", "grass_block"),
    FUNCTIONAL_BLOCKS("Functional Blocks", "oak_sign"),
    REDSTONE_BLOCKS("Redstone Blocks", "redstone"),
    TOOLS_AND_UTILITIES("Tools & Utilities", "diamond_pickaxe"),
    COMBAT("Combat", "netherite_sword"),
    FOOD_AND_DRINKS("Food & Drinks", "golden_apple"),
    INGREDIENTS("Ingredients", "iron_ingot"),
    SPAWN_EGGS("Spawn Eggs", "pig_spawn_egg"),
    ;

    /** Material keys without namespace, in the order of the creative tab. */
    public val materials: Set<String> by lazy {
        requireNotNull(tabs.getProperty(name)) { "No $name in $RESOURCE" }.split(',').toSet()
    }
}
