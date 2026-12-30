package cl.franciscosolis.simplecoreapi.paper.modules.views

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.paper.hostPlugin
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.menu.ViewLabels
import cl.franciscosolis.simplecoreapi.modules.item.MaterialCategory
import cl.franciscosolis.simplecoreapi.modules.item.Heads
import cl.franciscosolis.simplecoreapi.modules.menu.stepped
import cl.franciscosolis.simplecoreapi.modules.menu.titleSuffix
import cl.franciscosolis.simplecoreapi.paper.modules.item.item
import cl.franciscosolis.simplecoreapi.paper.modules.menu.Menu
import cl.franciscosolis.simplecoreapi.paper.modules.menu.MenuButton
import cl.franciscosolis.simplecoreapi.paper.modules.menu.MenuClick
import cl.franciscosolis.simplecoreapi.paper.modules.menu.MenuModule
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Material
import org.bukkit.entity.EntityType
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import java.util.logging.Level
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Ready made menus that ask a player for something.
 *
 * ```kotlin
 * requireModule<ViewsModule>().pickTime(plugin, player, Component.text("Ban for")) { duration -> }
 * ```
 *
 * Each call opens a menu for that player and returns it. The callback runs once, on a click: closing
 * the menu calls nothing. Call them from the server thread.
 */
// Each view takes its optional arguments by name, which is what makes the lists long.
@Suppress("LongParameterList")
public class ViewsModule : Module {

    /** A yes or no question. */
    public fun confirm(
        plugin: Plugin,
        player: Player,
        title: Component,
        labels: ViewLabels = ViewLabels(),
        callback: (Boolean) -> Unit,
    ): Menu {
        val menu = menu(plugin, title, 3)
        val answer = once(player, callback)
        menu.set(YES_SLOT, named(Material.EMERALD_BLOCK, labels.yes)) { answer(it, true) }
        menu.set(NO_SLOT, named(Material.REDSTONE_BLOCK, labels.no)) { answer(it, false) }
        menu.open(player)
        return menu
    }

    /** Every material that exists as an item and passes [filter], with every category. */
    public fun pickMaterial(
        plugin: Plugin,
        player: Player,
        title: Component,
        filter: (Material) -> Boolean = { true },
        labels: ViewLabels = ViewLabels(),
        callback: (Material) -> Unit,
    ): Menu = pickMaterial(
        plugin, player, title, MaterialCategory.entries.toSet(), filter, labels, callback = callback,
    )

    /**
     * The materials of [categories] that pass [filter], with a search button. With several
     * categories, another button named [categoryButton] opens a menu to see only one of them, named
     * by [categoryName], or all of them again, named [allName]; [backName] leaves that menu without
     * choosing. Asking for every category also offers the materials that are in none.
     */
    public fun pickMaterial(
        plugin: Plugin,
        player: Player,
        title: Component,
        categories: Set<MaterialCategory>,
        filter: (Material) -> Boolean = { true },
        labels: ViewLabels = ViewLabels(),
        categoryName: (MaterialCategory) -> String = { it.label },
        allName: String = "All",
        categoryButton: String = "Category",
        backName: String = "Back",
        callback: (Material) -> Unit,
    ): Menu {
        require(categories.isNotEmpty()) { "There is at least one category" }
        val items = Material.entries.filter {
            !it.name.startsWith("LEGACY_") && !it.isAir && it.isItem && filter(it)
        }
        val byKey = items.associateBy { it.key.key }
        val listed = categories.sorted().map { it to it.materials.mapNotNull(byKey::get) }
        val all = if (categories.size == MaterialCategory.entries.size) {
            items
        } else {
            val keys = categories.flatMapTo(HashSet()) { it.materials }
            items.filter { it.key.key in keys }
        }
        return pick(plugin, player, title, labels, callback) { menu, button, previous, next ->
            fun show(materials: List<Material>) {
                menu.paginate(materials.map { button(it, ItemStack(it)) }, previous, next)
                menu.page = 0
            }
            if (categories.size == 1) {
                show(listed.single().second)
                return@pick
            }
            show(all)
            val choices = listOf(Choice(Material.CHEST, allName, all)) +
                listed.filter { it.second.isNotEmpty() }.map { (category, materials) ->
                    val icon = checkNotNull(Material.matchMaterial(category.icon)) { category.icon }
                    Choice(icon, categoryName(category), materials)
                }
            fun offer(selected: Choice) {
                val icon = named(selected.icon, "$categoryButton: ${selected.name}", labels.categoryHint)
                menu.set(CATEGORY_SLOT, icon) { click ->
                    chooser(plugin, click.player, categoryButton, backName, choices, selected) { chosen ->
                        if (chosen != null) {
                            show(chosen.materials)
                            offer(chosen)
                        }
                        menu.open(click.player)
                    }
                }
            }
            if (all.isNotEmpty()) offer(choices.first())
        }
    }

    /** A category the material picker can be limited to, or all of them. */
    private class Choice(val icon: Material, val name: String, val materials: List<Material>)

    /** The menu of the categories: all of them on top, the others below. [chosen] gets `null` on back. */
    private fun chooser(
        plugin: Plugin,
        player: Player,
        title: String,
        backName: String,
        choices: List<Choice>,
        selected: Choice,
        chosen: (Choice?) -> Unit,
    ) {
        val menu = menu(plugin, Component.text(title), CHOOSER_ROWS)
        (listOf(MIDDLE) + CHOOSER_SLOTS).zip(choices).forEach { (slot, choice) ->
            val icon = named(choice.icon, choice.name)
            if (choice === selected) icon.itemMeta = icon.itemMeta?.apply { setEnchantmentGlintOverride(true) }
            menu.set(slot, icon) { chosen(choice) }
        }
        menu.set(BACK_SLOT, head(Heads.BACKWARD, backName)) { chosen(null) }
        menu.open(player)
    }

    /** Every entity that has a spawn egg and passes [filter], with a search button. */
    public fun pickEntity(
        plugin: Plugin,
        player: Player,
        title: Component,
        filter: (EntityType) -> Boolean = { true },
        labels: ViewLabels = ViewLabels(),
        callback: (EntityType) -> Unit,
    ): Menu {
        val entities = EntityType.entries.filter { it != EntityType.UNKNOWN && filter(it) }.mapNotNull { type ->
            Material.matchMaterial("${type.key.key}_spawn_egg")?.let { type to ItemStack(it) }
        }
        return pick(plugin, player, title, labels, callback) { menu, button, previous, next ->
            menu.paginate(entities.map { (type, icon) -> button(type, icon) }, previous, next)
        }
    }

    /** A length of time, to the second. It cannot be confirmed under [minimum]. */
    public fun pickTime(
        plugin: Plugin,
        player: Player,
        title: Component,
        initial: Duration = Duration.ZERO,
        minimum: Duration = Duration.ZERO,
        labels: ViewLabels = ViewLabels(),
        callback: (Duration) -> Unit,
    ): Menu {
        val units = listOf(labels.days to 86_400L, labels.hours to 3_600L, labels.minutes to 60L, labels.seconds to 1L)
        return stepper(
            plugin, player, title, labels, units, TIME_COLUMNS,
            initial.inWholeSeconds, minimum.inWholeSeconds,
            { it.seconds.toString() },
        ) { callback(it.seconds) }
    }

    /** A number of ticks. It cannot be confirmed under [minimum]. */
    public fun pickTicks(
        plugin: Plugin,
        player: Player,
        title: Component,
        initial: Long = 0,
        minimum: Long = 0,
        labels: ViewLabels = ViewLabels(),
        callback: (Long) -> Unit,
    ): Menu = stepper(
        plugin, player, title, labels, listOf(labels.ticks to 1L), TICKS_COLUMN,
        initial, minimum, Long::toString, callback,
    )

    /** A date and time in [zone], to the minute. */
    public fun pickDateTime(
        plugin: Plugin,
        player: Player,
        title: Component,
        zone: ZoneId,
        initial: Instant = Instant.now(),
        labels: ViewLabels = ViewLabels(),
        callback: (Instant) -> Unit,
    ): Menu {
        val menu = menu(plugin, title, 4)
        val answer = once(player, callback)
        var time = ZonedDateTime.ofInstant(initial, zone).truncatedTo(ChronoUnit.MINUTES)
        val columns = listOf(
            Triple(labels.years, ChronoUnit.YEARS) { time.year },
            Triple(labels.months, ChronoUnit.MONTHS) { time.monthValue },
            Triple(labels.days, ChronoUnit.DAYS) { time.dayOfMonth },
            Triple(labels.hours, ChronoUnit.HOURS) { time.hour },
            Triple(labels.minutes, ChronoUnit.MINUTES) { time.minute },
        )
        fun draw() {
            columns.forEachIndexed { index, (label, unit, value) ->
                val column = index + 2
                fun move(amount: Long): (MenuClick) -> Unit = {
                    time = time.plus(if (it.type.isShiftClick) amount * FAST_STEP else amount, unit)
                    draw()
                }
                menu.set(column, named(Material.LIME_DYE, "+ $label", listOf(labels.hint)), move(1))
                menu.set(column + LABEL_ROW, named(Material.PAPER, "$label: ${value()}"))
                menu.set(column + MINUS_ROW, named(Material.RED_DYE, "- $label", listOf(labels.hint)), move(-1))
            }
            val text = time.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
            val name = "${labels.confirm}: $text"
            menu.set(CONFIRM_SLOT, named(Material.EMERALD_BLOCK, name)) { answer(it, time.toInstant()) }
        }
        draw()
        menu.open(player)
        return menu
    }

    /** A menu of 6 rows with search, which [fill] gives its list of choices. */
    private fun <T> pick(
        plugin: Plugin,
        player: Player,
        title: Component,
        labels: ViewLabels,
        callback: (T) -> Unit,
        fill: (Menu, button: (T, ItemStack) -> MenuButton, previous: ItemStack, next: ItemStack) -> Unit,
    ): Menu {
        val menu = menu(plugin, title, 6)
        val answer = once(player, callback)
        menu.picker = true
        val plain = PlainTextComponentSerializer.plainText().serialize(title)
        menu.pickerTitle = { query, page, pages ->
            title.append(Component.text(titleSuffix(plain, query, labels.pages(page, pages))))
        }
        fill(
            menu,
            { value, icon -> MenuButton(icon) { answer(it, value) } },
            head(Heads.BACKWARD, labels.previous, labels.previousHint),
            head(Heads.FORWARD, labels.next, labels.nextHint),
        )
        val compass = named(Material.COMPASS, labels.search, labels.searchHint)
            menu.search(SEARCH_SLOT, compass, Component.text(labels.search))
        menu.open(player)
        return menu
    }

    /** Plus and minus buttons for each of [units], in their [columns], over one [initial] total. */
    private fun stepper(
        plugin: Plugin,
        player: Player,
        title: Component,
        labels: ViewLabels,
        units: List<Pair<String, Long>>,
        columns: List<Int>,
        initial: Long,
        minimum: Long,
        format: (Long) -> String,
        callback: (Long) -> Unit,
    ): Menu {
        val menu = menu(plugin, title, 4)
        val answer = once(player, callback)
        var total = initial.coerceAtLeast(0)
        fun draw() {
            units.forEachIndexed { index, (label, size) ->
                val column = columns[index]
                fun move(delta: Long): (MenuClick) -> Unit = {
                    total = stepped(total, delta, it.type.isShiftClick)
                    draw()
                }
                menu.set(column, named(Material.LIME_DYE, "+ $label", listOf(labels.hint)), move(size))
                menu.set(column + LABEL_ROW, named(Material.CLOCK, label))
                menu.set(column + MINUS_ROW, named(Material.RED_DYE, "- $label", listOf(labels.hint)), move(-size))
            }
            if (total >= minimum) {
                val name = "${labels.confirm}: ${format(total)}"
                menu.set(CONFIRM_SLOT, named(Material.EMERALD_BLOCK, name)) { answer(it, total) }
            } else {
                menu.set(CONFIRM_SLOT, named(Material.BARRIER, "${labels.minimum}: ${format(minimum)}"))
            }
        }
        draw()
        menu.open(player)
        return menu
    }

    private fun menu(plugin: Plugin, title: Component, rows: Int) =
        requireModule<MenuModule>().create(plugin, title, rows)

    /**
     * Hands over the first answer, as later clicks may still arrive. The view is closed first, so
     * that whatever [callback] opens, a dialog included, stays open.
     */
    private fun <T> once(player: Player, callback: (T) -> Unit): (MenuClick, T) -> Unit {
        var answered = false
        return answer@{ click, value ->
            if (answered) return@answer
            answered = true
            val plugin = click.menu.plugin
            val run = run@{
                if (!plugin.isEnabled) return@run
                if (player.openInventory.topInventory.holder === click.menu) player.closeInventory()
                runCatching { callback(value) }.onFailure {
                    plugin.logger.log(Level.SEVERE, "View callback failed", it)
                }
                Unit
            }
            player.scheduler.run(hostPlugin(), { run() }, null)
        }
    }

    private fun head(
        texture: String,
        name: String,
        hint: List<String> = emptyList()
    ): ItemStack = item(Material.PLAYER_HEAD) {
        texture(texture)
        name(Component.text(name))
        meta.lore(hint.map { Component.text(it).decoration(TextDecoration.ITALIC, false) }.ifEmpty { null })
    }

    private fun named(material: Material, name: String, hint: List<String> = emptyList()): ItemStack = item(material) {
        name(Component.text(name))
        meta.lore(hint.map { Component.text(it).decoration(TextDecoration.ITALIC, false) }.ifEmpty { null })
    }

    private companion object {
        const val YES_SLOT = 11
        const val NO_SLOT = 15

        const val SEARCH_SLOT = 49
        const val CATEGORY_SLOT = 50

        /** The slot in the middle of a row. */
        const val MIDDLE = 4
        const val CHOOSER_ROWS = 3
        const val BACK_SLOT = 18

        /** Two rows of five, centered under the middle of the first one. */
        val CHOOSER_SLOTS = listOf(11, 12, 13, 14, 15, 20, 21, 22, 23, 24)
        const val CONFIRM_SLOT = 31

        /** How far below its plus button the value and the minus button of a column sit. */
        const val LABEL_ROW = 9
        const val MINUS_ROW = 18
        const val FAST_STEP = 10L
        val TIME_COLUMNS = listOf(1, 3, 5, 7)
        val TICKS_COLUMN = listOf(4)
    }
}
