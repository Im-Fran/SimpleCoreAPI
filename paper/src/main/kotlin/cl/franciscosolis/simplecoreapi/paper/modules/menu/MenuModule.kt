package cl.franciscosolis.simplecoreapi.paper.modules.menu

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.paper.hostPlugin
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.inventory.InventoryOpenEvent
import org.bukkit.event.inventory.InventoryType
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.Plugin
import java.util.logging.Level

/**
 * Inventory menus on Paper.
 *
 * ```kotlin
 * val menu = requireModule<MenuModule>().create(plugin, Component.text("Kits"), rows = 3)
 * menu.set(13, item(Material.BREAD)) { click -> menu.close(click.player) }
 * menu.open(player)
 * ```
 *
 * Menus are closed when their plugin is disabled. The module keeps no list of them: an open menu is
 * recognised by the holder of its inventory.
 */
public class MenuModule : Module {

    private val listener = MenuListener()

    override fun onEnable() {
        Bukkit.getPluginManager().registerEvents(listener, hostPlugin())
    }

    /** A new menu of [rows] rows, from 1 to 6, owned by [plugin]. */
    public fun create(plugin: Plugin, title: Component, rows: Int): Menu {
        require(rows in 1..6) { "A menu has 1 to 6 rows, not $rows" }
        return Menu(plugin, title, rows)
    }

    /** A new menu shaped as [layout], owned by [plugin]. */
    public fun create(plugin: Plugin, title: Component, layout: MenuLayout): Menu = when (layout) {
        MenuLayout.CHEST -> create(plugin, title, CHEST_ROWS)
        MenuLayout.WORKBENCH -> Menu(plugin, title, 0, InventoryType.WORKBENCH)
        MenuLayout.FURNACE -> Menu(plugin, title, 0, InventoryType.FURNACE)
    }

    override fun onOwnerDisable(owner: Any) {
        closeMenus { it.plugin === owner }
    }

    override fun onDisable() {
        closeMenus { true }
        HandlerList.unregisterAll(listener)
    }

    private fun closeMenus(matches: (Menu) -> Boolean) {
        Bukkit.getOnlinePlayers().forEach { player ->
            // On Folia a player may only be looked at from its own region.
            if (Bukkit.isOwnedByCurrentRegion(player)) {
                close(player, matches)
            } else {
                player.scheduler.run(hostPlugin(), { close(player, matches) }, null)
            }
        }
    }

    private fun close(player: Player, matches: (Menu) -> Boolean) {
        val menu = player.openInventory.topInventory.holder as? Menu ?: return
        if (matches(menu)) player.closeInventory()
    }

    private companion object {
        const val CHEST_ROWS = 3
    }

    private inner class MenuListener : Listener {

        // HIGHEST, so that nobody un-cancels the click afterwards.
        @EventHandler(priority = EventPriority.HIGHEST)
        fun onClick(event: InventoryClickEvent) {
            val menu = event.view.topInventory.holder as? Menu ?: return
            // Every click, on either inventory: shift-click, number keys and double click move items across.
            event.isCancelled = true

            val slot = event.rawSlot
            // A double click arrives after the two clicks that already ran the button.
            if (slot !in 0 until menu.size || event.click == ClickType.DOUBLE_CLICK) return
            val action = menu.buttonAt(slot)?.action ?: return
            val player = event.whoClicked as? Player ?: return
            if (!menu.plugin.isEnabled) return

            runCatching { action(MenuClick(player, menu, slot, event.click)) }.onFailure {
                menu.plugin.logger.log(Level.SEVERE, "Menu button in slot $slot failed", it)
            }
        }

        @EventHandler(priority = EventPriority.HIGHEST)
        fun onDrag(event: InventoryDragEvent) {
            if (event.view.topInventory.holder is Menu) event.isCancelled = true
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        fun onOpen(event: InventoryOpenEvent) {
            val menu = event.view.topInventory.holder as? Menu ?: return
            menu.animateFor(event.player as? Player ?: return)
        }

        @EventHandler
        fun onQuit(event: PlayerQuitEvent) {
            close(event.player) { true }
        }
    }
}
