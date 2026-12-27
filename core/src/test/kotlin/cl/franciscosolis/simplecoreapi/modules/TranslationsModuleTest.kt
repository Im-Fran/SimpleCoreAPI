package cl.franciscosolis.simplecoreapi.modules

import cl.franciscosolis.simplecoreapi.module.ModuleManager
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.translations.TranslationsModule
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TranslationsModuleTest {

    @TempDir
    lateinit var folder: File

    private val chile = Locale.of("es", "CL")
    private val spanish = Locale.of("es")

    private fun open(defaults: Map<Locale, Map<String, String>>) =
        requireModule<TranslationsModule>().open(folder, defaults)

    @AfterTest
    fun stop() = ModuleManager.disableAll()

    @Test
    fun `falls back from the country to the language, the default language and the key`() {
        val translations = open(
            mapOf(
                Locale.ENGLISH to mapOf("a" to "en a", "b" to "en b", "c" to "en c"),
                spanish to mapOf("a" to "es a", "b" to "es b"),
                chile to mapOf("a" to "cl a"),
            ),
        )

        assertEquals("cl a", translations.get("a", chile))
        assertEquals("es b", translations.get("b", chile))
        assertEquals("en c", translations.get("c", chile))
        assertEquals("d", translations.get("d", chile))
        assertEquals("en a", translations.get("a", Locale.FRANCE))
        assertTrue(folder.resolve("es_CL.yml").isFile)
    }

    @Test
    fun `missing keys are written without overwriting what the admin edited`() {
        folder.resolve("en.yml").writeText("greeting: edited\nflat.key: mine\nsection: now a text\n")

        val translations = open(
            mapOf(
                Locale.ENGLISH to mapOf(
                    "greeting" to "default",
                    "flat.key" to "default",
                    "section.child" to "child",
                    "menu.title" to "Menu",
                ),
            ),
        )

        assertEquals("edited", translations.get("greeting"))
        assertEquals("mine", translations.get("flat.key"))
        assertEquals("now a text", translations.get("section"))
        assertEquals("child", translations.get("section.child"))
        assertEquals("Menu", translations.get("menu.title"))
        val written = folder.resolve("en.yml").readText()
        assertTrue("section: now a text" in written && "title: Menu" in written)
        assertFalse("default" in written)
    }

    @Test
    fun `placeholders are replaced in a single pass`() {
        val translations = open(mapOf(Locale.ENGLISH to mapOf("a" to "{first} {second} {missing}")))

        assertEquals(
            "{second} $1 {missing}",
            translations.get("a", placeholders = mapOf("first" to "{second}", "second" to "$1")),
        )
    }

    @Test
    fun `reload reads edits and new languages, keeping the texts of a broken file`() {
        val translations = open(mapOf(Locale.ENGLISH to mapOf("a" to "one")))
        folder.resolve("en.yml").writeText("a: two\n")
        folder.resolve("fr.yml").writeText("a: deux\n")
        assertEquals("one", translations.get("a"))

        translations.reload()

        assertEquals("two", translations.get("a"))
        assertEquals("deux", translations.get("a", Locale.FRANCE))

        folder.resolve("en.yml").writeText("a: [unclosed\n")
        translations.reload()

        assertEquals("two", translations.get("a"))
        assertEquals("a: [unclosed\n", folder.resolve("en.yml").readText())
    }
}
