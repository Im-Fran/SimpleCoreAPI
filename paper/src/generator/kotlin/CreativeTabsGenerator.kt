import net.minecraft.SharedConstants
import net.minecraft.core.registries.BuiltInRegistries
import io.papermc.paper.plugin.lifecycle.event.registrar.ReloadableRegistrarEvent
import net.minecraft.core.RegistryAccess
import net.minecraft.resources.Identifier
import net.minecraft.resources.RegistryDataLoader
import net.minecraft.server.RegistryLayer
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.repository.ServerPacksSource
import net.minecraft.server.packs.resources.MultiPackResourceManager
import net.minecraft.tags.TagLoader
import net.minecraft.server.Bootstrap
import net.minecraft.world.flag.FeatureFlags
import net.minecraft.world.item.CreativeModeTabs
import java.io.File

/**
 * Writes the items of each vanilla creative tab to the resource `MaterialCategory` reads. Run it with
 * `./gradlew :paper:generateCreativeTabs` when the Minecraft version changes.
 */
fun main(args: Array<String>) {
    SharedConstants.tryDetectVersion()
    Bootstrap.bootStrap()
    val lookup = vanillaRegistries()
    // Outside a server nothing gives the items their components, which the tabs read.
    BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup).forEach { it.apply() }
    CreativeModeTabs.tryRebuildTabContents(FeatureFlags.DEFAULT_FLAGS, false, lookup)

    // Without the operator tab, and without the hotbar, search and inventory ones.
    val tabs = listOf(
        "building_blocks", "colored_blocks", "natural_blocks", "functional_blocks", "redstone_blocks",
        "tools_and_utilities", "combat", "food_and_drinks", "ingredients", "spawn_eggs",
    )
    File(args.single()).writeText(
        tabs.joinToString("") { name ->
            val items = BuiltInRegistries.CREATIVE_MODE_TAB.getValue(Identifier.withDefaultNamespace(name))!!.displayItems
                .map { BuiltInRegistries.ITEM.getKey(it.item).path }
                .distinct()
            check(items.isNotEmpty()) { "The $name tab is empty" }
            "${name.uppercase()}=${items.joinToString(",")}\n"
        },
    )
}

/** The registries of the vanilla data pack with their tags, which a few tabs are built from. */
private fun vanillaRegistries(): RegistryAccess {
    val vanilla = ServerPacksSource.createVanillaPackSource().fullResources()
    val resources = MultiPackResourceManager(PackType.SERVER_DATA, listOf(vanilla))
    val layers = RegistryLayer.createRegistryAccess()
    val builtIn = layers.getAccessForLoading(RegistryLayer.WORLD)
    val tags = TagLoader.loadTagsForExistingRegistries(resources, builtIn)
    val world = RegistryDataLoader.load(
        resources,
        TagLoader.buildUpdatedLookups(builtIn, tags),
        RegistryDataLoader.WORLD_REGISTRIES,
        Runnable::run,
        ReloadableRegistrarEvent.Cause.INITIAL,
    ).join()
    tags.forEach { it.apply() }
    return layers.replaceFrom(RegistryLayer.WORLD, world).compositeAccess()
}
