package cl.franciscosolis.simplecoreapi.modules

import cl.franciscosolis.simplecoreapi.modules.command.CommandTree
import cl.franciscosolis.simplecoreapi.modules.command.TokenArgumentType
import cl.franciscosolis.simplecoreapi.modules.command.argument
import cl.franciscosolis.simplecoreapi.modules.command.choice
import cl.franciscosolis.simplecoreapi.modules.command.command
import cl.franciscosolis.simplecoreapi.modules.command.literal
import cl.franciscosolis.simplecoreapi.modules.command.runs
import cl.franciscosolis.simplecoreapi.modules.command.suggest
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CommandTreeTest {

    private val ran = mutableListOf<String>()

    private val tree = CommandTree(
        command<Boolean>("home") {
            literal("set") {
                argument("name", StringArgumentType.word()) {
                    suggest { listOf("base", "Barn", "farm") }
                    runs { ran += "set ${it.getArgument("name", String::class.java)}" }
                }
            }
            literal("wait") {
                argument("seconds", IntegerArgumentType.integer(1, 10)) {
                    runs { ran += "wait ${IntegerArgumentType.getInteger(it, "seconds")}" }
                }
            }
            choice(listOf("list", "clear")) { option -> runs { ran += option } }
            literal("admin") {
                requires { admin -> admin }
                argument("who", TokenArgumentType) { runs { ran += it.getArgument("who", String::class.java) } }
            }
        },
    )

    private fun run(line: String, admin: Boolean = false): List<String> {
        val replies = mutableListOf<String>()
        tree.execute(admin, line.split(" ").toTypedArray(), replies::add)
        return replies
    }

    private fun suggest(line: String, admin: Boolean = false) = tree.suggest(admin, line.split(" ").toTypedArray())

    @Test
    fun `subcommands run with typed arguments`() {
        assertEquals(emptyList(), run("set base"))
        assertEquals(emptyList(), run("wait 3"))
        assertEquals(emptyList(), run("list"))

        assertEquals(listOf("set base", "wait 3", "list"), ran)
    }

    @Test
    fun `invalid input runs nothing and answers with the usage`() {
        val outOfRange = run("wait 11")
        assertTrue(outOfRange.first().contains("10"), outOfRange.first())
        assertTrue(outOfRange.any { it.startsWith("/home set <name>") }, "$outOfRange")
        assertTrue(run("nope").isNotEmpty())

        assertEquals(emptyList(), ran)
    }

    @Test
    fun `suggestions follow what was typed`() {
        assertEquals(listOf("clear", "list", "set", "wait"), suggest("").sorted())
        assertEquals(listOf("set"), suggest("s"))
        assertEquals(listOf("Barn", "base"), suggest("set ba").sorted())
        assertEquals(emptyList(), suggest("set base "))
    }

    @Test
    fun `a subcommand without permission is neither suggested nor run`() {
        assertTrue("admin" !in suggest(""))
        assertTrue(run("admin @a").isNotEmpty())
        assertEquals(emptyList(), ran)

        assertTrue("admin" in suggest("", admin = true))
        run("admin @a[distance=..5]", admin = true)
        assertEquals(listOf("@a[distance=..5]"), ran)
    }
}
