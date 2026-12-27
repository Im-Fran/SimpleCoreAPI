package cl.franciscosolis.simplecoreapi.modules

import cl.franciscosolis.simplecoreapi.modules.files.FilesModule
import cl.franciscosolis.simplecoreapi.modules.files.JsonFile
import cl.franciscosolis.simplecoreapi.modules.files.YamlFile
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class FilesModuleTest {

    @TempDir
    lateinit var folder: File

    private val files = FilesModule()

    @Test
    fun `the same file name in two folders is two files`() {
        val first = files.yaml(File(folder, "First"), "config.yml", mapOf("owner" to "first"))
        val second = files.yaml(File(folder, "Second"), "config.yml", mapOf("owner" to "second"))

        assertNotSame(first, second)
        assertEquals("first", first.getString("owner"))
        assertEquals("second", second.getString("owner"))
        assertSame(first, files.yaml(folder, "Second/../First/config.yml"))
    }

    @Test
    fun `a path that escapes its folder is rejected`() {
        val own = File(folder, "Own")
        listOf("../other.yml", "a/../../other.yml", "..", "", File(folder, "abs.yml").absolutePath).forEach {
            val error = assertThrows<IllegalArgumentException> { files.yaml(own, it, mapOf("a" to 1)) }
            assertContains(error.message!!, "escapes")
        }
        assertThrows<IllegalArgumentException> { files.json(own, "../other.json") }
        assertThrows<IllegalArgumentException> { files.file("../other.txt") }
        assertTrue(folder.list()!!.isEmpty())
    }

    @Test
    fun `forget drops only the files under that folder`() {
        val gone = files.yaml(File(folder, "Foo"), "config.yml")
        val kept = files.yaml(File(folder, "FooBar"), "config.yml")

        files.forget(File(folder, "Foo"))

        assertNotSame(gone, files.yaml(File(folder, "Foo"), "config.yml"))
        assertSame(kept, files.yaml(File(folder, "FooBar"), "config.yml"))
    }

    @Test
    fun `a failed serialization leaves the original file and no temporary file`() {
        val json = JsonFile(File(folder, "data.json"))
        json["a"] = 1
        json.save()
        val original = json.file.readText()

        json["a"] = Double.NaN // gson refuses to write it
        assertThrows<IllegalArgumentException> { json.save() }

        assertEquals(original, json.file.readText())
        assertEquals(listOf("data.json"), folder.list()!!.toList())
    }

    @Test
    fun `a failed move leaves no temporary file`() {
        val occupied = File(folder, "data.yml").apply { mkdirs() }
        File(occupied, "keep").writeText("x")
        val yaml = YamlFile(occupied)
        yaml["a"] = 1

        assertThrows<IOException> { yaml.save() }

        assertEquals(listOf("data.yml"), folder.list()!!.toList())
        assertEquals("x", File(occupied, "keep").readText())
    }

    @Test
    fun `saving keeps the permissions of the replaced file`() {
        assumeTrue("posix" in folder.toPath().fileSystem.supportedFileAttributeViews())
        listOf("rw-------", "rw-r-----").forEach { mode ->
            val file = File(folder, "$mode.yml").apply { writeText("a: 1\n") }
            val permissions = PosixFilePermissions.fromString(mode)
            Files.setPosixFilePermissions(file.toPath(), permissions)

            YamlFile(file).apply { this["a"] = 2 }.save()

            assertEquals(permissions, Files.getPosixFilePermissions(file.toPath()))
        }
    }

    @Test
    fun `a new file gets the same permissions as any other new file`() {
        assumeTrue("posix" in folder.toPath().fileSystem.supportedFileAttributeViews())
        val plain = File(folder, "plain.yml").apply { writeText("") }

        val yaml = YamlFile(File(folder, "new.yml"))
        yaml.save()

        assertEquals(
            Files.getPosixFilePermissions(plain.toPath()),
            Files.getPosixFilePermissions(yaml.file.toPath()),
        )
    }

    @Test
    fun `a failed first save does not leave an empty file behind`() {
        val json = JsonFile(File(folder, "new.json"))
        json["a"] = Double.NaN

        assertThrows<IllegalArgumentException> { json.save() }

        assertTrue(folder.list()!!.isEmpty())
    }

    @Test
    fun `saving writes through symlinks`() {
        assumeTrue("posix" in folder.toPath().fileSystem.supportedFileAttributeViews())
        val real = File(folder, "real.yml").apply { writeText("a: 1\n") }
        val link = File(folder, "link.yml")
        Files.createSymbolicLink(link.toPath(), real.toPath())

        val yaml = YamlFile(link)
        yaml["a"] = 2
        yaml.save()

        assertTrue(Files.isSymbolicLink(link.toPath()))
        assertEquals(2, YamlFile(real).getInt("a"))
    }

    @Test
    fun `maps and lists going in or out are copies`() {
        val yaml = files.yaml(folder, "copies.yml")
        val list = mutableListOf("a")
        yaml["list"] = list
        yaml["map.key"] = 1
        list += "b"
        val root = yaml.root
        val section = yaml.section("map")!!

        yaml["map.other"] = 2

        assertEquals(listOf("a"), yaml.getStringList("list"))
        assertEquals(mapOf("key" to 1), section)
        assertEquals(mapOf("key" to 1), root["map"])
    }

    @Test
    fun `concurrent access returns one instance and loses no write`() {
        val pool = Executors.newFixedThreadPool(8)
        try {
            val results = (0 until 200).map { i ->
                pool.submit<YamlFile> {
                    files.yaml(folder, "shared.yml").also {
                        it["values.key$i"] = i
                        it.root.toString()
                        if (i % 20 == 0) it.save()
                    }
                }
            }.map { it.get() }

            assertEquals(1, results.toSet().size)
            results.first().save()
            assertEquals(200, YamlFile(File(folder, "shared.yml")).keys("values").size)
        } finally {
            pool.shutdown()
        }
    }
}
