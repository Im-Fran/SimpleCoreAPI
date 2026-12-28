package cl.franciscosolis.simplecoreapi.paper.modules.hologram

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.paper.hostPlugin
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.world.EntitiesLoadEvent
import org.bukkit.event.world.EntitiesUnloadEvent
import org.bukkit.event.world.WorldUnloadEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin

/**
 * Floating texts and items made of display entities.
 *
 * ```kotlin
 * val holograms = requireModule<HologramModule>()
 * val sign = holograms.text(plugin, location, Component.text("Shop"))
 * sign.text = Component.text("Closed")
 * ```
 *
 * They are removed when their plugin is disabled or their world is unloaded.
 */
public class HologramModule : Module {

    private val holograms = LinkedHashSet<Hologram>()
    private val listener = HologramListener()

    override fun onEnable() {
        Bukkit.getPluginManager().registerEvents(listener, hostPlugin())
    }

    public fun text(plugin: Plugin, location: Location, text: Component): TextHologram =
        add(location) { TextHologram(plugin, location, text, holograms::remove) }

    public fun item(plugin: Plugin, location: Location, item: ItemStack): ItemHologram =
        add(location) { ItemHologram(plugin, location, item, holograms::remove) }

    override fun onOwnerDisable(owner: Any) {
        removeAll { it.plugin === owner }
    }

    override fun onDisable() {
        removeAll { true }
        HandlerList.unregisterAll(listener)
    }

    private fun <T : Hologram> add(location: Location, create: () -> T): T {
        requireNotNull(location.world) { "The location has no world" }
        val hologram = create()
        // Spawning first: if it throws, the caller gets no handle, so none must stay registered.
        hologram.spawnIfLoaded()
        holograms += hologram
        return hologram
    }

    private fun removeAll(matches: (Hologram) -> Boolean) {
        holograms.filter(matches).forEach(Hologram::remove)
    }

    private inner class HologramListener : Listener {

        @EventHandler
        fun onLoad(event: EntitiesLoadEvent) {
            val chunk = event.chunk
            holograms.filter { it.isAt(chunk.world.uid, chunk.x, chunk.z) }.forEach(Hologram::spawnIfLoaded)
        }

        @EventHandler
        fun onUnload(event: EntitiesUnloadEvent) {
            val chunk = event.chunk
            holograms.filter { it.isAt(chunk.world.uid, chunk.x, chunk.z) }.forEach(Hologram::despawn)
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        fun onWorldUnload(event: WorldUnloadEvent) {
            removeAll { it.isIn(event.world.uid) }
        }

        @EventHandler
        fun onQuit(event: PlayerQuitEvent) {
            holograms.forEach { it.forget(event.player.uniqueId) }
        }
    }
}
