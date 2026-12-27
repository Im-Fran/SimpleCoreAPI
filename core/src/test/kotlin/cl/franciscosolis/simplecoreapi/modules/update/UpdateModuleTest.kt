package cl.franciscosolis.simplecoreapi.modules.update

import cl.franciscosolis.simplecoreapi.module.ModuleManager
import cl.franciscosolis.simplecoreapi.module.requireModule
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CompletionException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** A local HTTP server stands in for the three sites: no test goes to the internet. */
class UpdateModuleTest {

    private lateinit var server: HttpServer
    private lateinit var updates: UpdateModule

    private val requested = mutableListOf<String>()
    private val answers = mutableMapOf<String, String>()

    @BeforeTest
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            requested += exchange.requestURI.toString()
            val body = answers[exchange.requestURI.path]?.toByteArray()
            exchange.sendResponseHeaders(if (body == null) 404 else 200, body?.size?.toLong() ?: -1)
            body?.let { exchange.responseBody.write(it) }
            exchange.close()
        }
        server.start()
        updates = requireModule<UpdateModule>()
        val url = "http://127.0.0.1:${server.address.port}"
        updates.githubApi = url
        updates.modrinthApi = url
        updates.hangarApi = url
    }

    @AfterTest
    fun stop() {
        ModuleManager.disableAll()
        server.stop(0)
    }

    @Test
    fun `versions compare semantically`() {
        val ascending = listOf(
            "0.9", "1.0.0-alpha", "1.0.0-alpha.1", "1.0.0-alpha.beta", "1.0.0-beta.2", "1.0.0-beta.11",
            "1.0.0rc1", "1.0.0", "v1.0.1", "1.2", "1.10", "2",
        )
        ascending.zipWithNext().forEach { (older, newer) ->
            assertTrue(compareVersions(older, newer) < 0, "$older < $newer")
            assertTrue(compareVersions(newer, older) > 0, "$newer > $older")
        }
        listOf("1.0" to "v1.0.0", "1.2.3+build7" to "1.2.3", "V2" to "2.0").forEach { (a, b) ->
            assertEquals(0, compareVersions(a, b), "$a == $b")
        }
    }

    @Test
    fun `github reports the latest release`() {
        answers["/repos/me/my repo/releases/latest"] = """{"tag_name":"v1.3.0","html_url":"https://example.com/r"}"""

        val result = updates.github("me", "my repo", "1.2.0").join()

        assertEquals(UpdateResult("1.2.0", "v1.3.0", "https://example.com/r", true), result)
        assertEquals("/repos/me/my%20repo/releases/latest", requested.single())
    }

    @Test
    fun `modrinth picks the highest release and tolerates missing fields`() {
        answers["/v2/project/kit/version"] = """[
            {"id":"b","version_number":"2.0.0-beta","version_type":"beta"},
            {"id":"a","version_number":"1.1.0","version_type":"release"},
            {"version_type":"release"},
            {"id":"c","version_number":"1.0.0","version_type":"release"}
        ]"""

        val result = updates.modrinth("kit", "1.1.0", listOf("paper")).join()

        assertEquals("1.1.0", result.latestVersion)
        assertEquals("https://modrinth.com/project/kit/version/a", result.url)
        assertEquals(false, result.isUpdateAvailable)
        assertTrue("loaders=%5B%22paper%22%5D" in requested.single())
    }

    @Test
    fun `hangar reads the plain text version and the project owner`() {
        answers["/api/v1/projects/kit/latestrelease"] = "3.0\n"
        answers["/api/v1/projects/kit"] = """{"namespace":{"owner":"me","slug":"kit"}}"""

        val result = updates.hangar("kit", "2.9").join()

        assertEquals(UpdateResult("2.9", "3.0", "https://hangar.papermc.io/me/kit/versions/3.0", true), result)
    }

    @Test
    fun `failures complete the future with the error`() {
        answers["/repos/a/b/releases/latest"] = "<html>not json"
        answers["/v2/project/empty/version"] = "[]"

        assertFailsWith<CompletionException> { updates.github("a", "b", "1").join() }
        assertFailsWith<CompletionException> { updates.github("a", "missing", "1").join() }
        assertFailsWith<CompletionException> { updates.modrinth("empty", "1").join() }
        assertFailsWith<CompletionException> { updates.hangar("..", "1").join() }
    }
}
