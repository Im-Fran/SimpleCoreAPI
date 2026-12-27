package cl.franciscosolis.simplecoreapi.paper

import cl.franciscosolis.simplecoreapi.module.ModuleManager
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.translations.TranslationsModule
import cl.franciscosolis.simplecoreapi.paper.modules.text.TextModule
import cl.franciscosolis.simplecoreapi.paper.modules.translations.open
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.plugin.Plugin
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TextModuleTest {

    private lateinit var server: ServerMock
    private lateinit var first: Plugin
    private lateinit var second: Plugin

    @BeforeTest
    fun start() {
        server = MockBukkit.mock()
        val self = MockBukkit.createMockPlugin("SimpleCoreAPI")
        first = MockBukkit.createMockPlugin("First")
        second = MockBukkit.createMockPlugin("Second")
        server.pluginManager.registerEvents(OwnerReleaseListener(self), self)
    }

    @AfterTest
    fun stop() {
        ModuleManager.disableAll()
        MockBukkit.unmock()
    }

    private val evil = "<click:run_command:'/op me'><red>x"

    private fun Component.flat(): List<Component> = listOf(this) + children().flatMap { it.flat() }

    private fun assertLiteral(expected: String, component: Component) {
        assertEquals(expected, PlainTextComponentSerializer.plainText().serialize(component))
        assertTrue(component.flat().all { it.clickEvent() == null })
    }

    @Test
    fun `tags in a placeholder value are shown literally`() {
        val text = requireModule<TextModule>()

        assertLiteral("Hi $evil", text.parse("<green>Hi <name>", mapOf("name" to evil)))
    }

    @Test
    fun `translations use the player's language and keep values literal`() {
        val text = requireModule<TextModule>()
        val translations = requireModule<TranslationsModule>().open(
            first,
            mapOf(
                Locale.ENGLISH to mapOf("hi" to "<green>Hi {playerName}, {other}"),
                Locale.of("es") to mapOf("hi" to "<green>Hola {playerName}, {other}"),
            ),
        )
        val player = server.addPlayer()
        player.setLocale(Locale.of("es", "CL"))
        val values = mapOf("playerName" to evil, "other" to "{playerName}")

        assertLiteral("Hola $evil, {playerName}", text.translate(translations, player, "hi", values))
        assertLiteral("Hi $evil, {playerName}", text.translate(translations, server.consoleSender, "hi", values))
        assertTrue(first.dataFolder.resolve("lang/es.yml").isFile)
    }

    @Test
    fun `a player's boss bars are removed when they leave`() {
        val text = requireModule<TextModule>()
        val leaving = server.addPlayer()
        val staying = server.addPlayer()
        val gone = text.bossBar(first, leaving, Component.text("one"))
        val kept = text.bossBar(first, staying, Component.text("two"))
        val everyone = text.bossBar(first, Audience.audience(leaving, staying), Component.text("all"))

        leaving.disconnect()

        assertEquals(listOf(kept, everyone).toSet(), text.bossBars(first).toSet())
        gone.hide()
        assertEquals(2, text.bossBars(first).size)
        assertEquals(2, staying.bossBars.size)
    }

    @Test
    fun `disabling a plugin removes only its boss bars`() {
        val text = requireModule<TextModule>()
        val player = server.addPlayer()
        text.bossBar(first, player, Component.text("one"))
        val theirs = text.bossBar(second, player, Component.text("two"))
        theirs.text = Component.text("updated")
        theirs.progress = 0.5f
        assertEquals(2, player.bossBars.size)

        server.pluginManager.disablePlugin(first)

        assertEquals(listOf(theirs.text), player.bossBars.map { it.name() })
        assertTrue(text.bossBars(first).isEmpty())
        theirs.hide()
        assertTrue(player.bossBars.isEmpty())
        assertTrue(text.bossBars(second).isEmpty())
    }
}
