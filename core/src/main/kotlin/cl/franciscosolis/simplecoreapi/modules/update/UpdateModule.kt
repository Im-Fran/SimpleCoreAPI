package cl.franciscosolis.simplecoreapi.modules.update

import cl.franciscosolis.simplecoreapi.module.Module
import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.networking.NetworkingModule
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import java.net.URLEncoder
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors

/** Outcome of an update check. */
public data class UpdateResult(
    public val currentVersion: String,
    public val latestVersion: String,
    /** Web page of the latest version, to show to whoever has to update. */
    public val url: String,
    public val isUpdateAvailable: Boolean,
)

/**
 * Asks GitHub Releases, Modrinth or Hangar for the latest release of a project. Nothing is ever
 * downloaded.
 *
 * ```kotlin
 * requireModule<UpdateModule>()
 *     .github("Im-Fran", "SimpleCoreAPI", currentVersion)
 *     .thenAccept { if (it.isUpdateAvailable) logger.info("Update: ${it.latestVersion} ${it.url}") }
 * ```
 *
 * Checks run off the calling thread. A network error, an unknown project or an unexpected answer
 * completes the future exceptionally, and nothing is logged. Callbacks do **not** return to the
 * main thread.
 */
public class UpdateModule : Module {

    private val networking = requireModule<NetworkingModule>()
    private val executor = Executors.newVirtualThreadPerTaskExecutor()

    internal var githubApi = "https://api.github.com"
    internal var modrinthApi = "https://api.modrinth.com"
    internal var hangarApi = "https://hangar.papermc.io"

    /** Latest release of `owner/repository`; GitHub leaves drafts and prereleases out. */
    public fun github(owner: String, repository: String, currentVersion: String): CompletableFuture<UpdateResult> =
        check(currentVersion) {
            val path = "${encode(owner)}/${encode(repository)}"
            val release = json("$githubApi/repos/$path/releases/latest").asJsonObject
            val page = release.text("html_url")?.takeIf { it.startsWith("https://") }
            release.text("tag_name") to (page ?: "https://github.com/$path/releases/latest")
        }

    /**
     * Highest `release` version of a Modrinth [project] (id or slug). Give [loaders] (`paper`,
     * `velocity`...) when the project publishes different versions for each.
     */
    public fun modrinth(
        project: String,
        currentVersion: String,
        loaders: List<String> = emptyList(),
    ): CompletableFuture<UpdateResult> = check(currentVersion) {
        val id = encode(project)
        val filter = if (loaders.isEmpty()) {
            ""
        } else {
            "&loaders=" + encode(loaders.joinToString(",", "[", "]") { "\"$it\"" })
        }
        val latest = json("$modrinthApi/v2/project/$id/version?include_changelog=false$filter").asJsonArray
            .map { it.asJsonObject }
            .filter { it.text("version_type") == "release" && it.text("version_number") != null }
            .maxWithOrNull { a, b -> compareVersions(a.text("version_number")!!, b.text("version_number")!!) }
        val page = latest?.text("id")?.let { "https://modrinth.com/project/$id/version/${encode(it)}" }
        latest?.text("version_number") to (page ?: "https://modrinth.com/project/$id")
    }

    /** Latest version in the `Release` channel of a Hangar project, by its [slug]. */
    public fun hangar(slug: String, currentVersion: String): CompletableFuture<UpdateResult> =
        check(currentVersion) {
            val api = "$hangarApi/api/v1/projects/${encode(slug)}"
            val latest = body("$api/latestrelease").trim()
            // The web address needs the project owner, which only the project itself tells.
            val namespace = json(api).asJsonObject.get("namespace")?.takeIf { it.isJsonObject }?.asJsonObject
            val owner = checkNotNull(namespace?.text("owner")) { "Hangar did not tell who owns $slug" }
            latest to "https://hangar.papermc.io/${encode(owner)}/${encode(slug)}/versions/${encode(latest)}"
        }

    /** [fetch] returns the latest version and its page. */
    private fun check(currentVersion: String, fetch: () -> Pair<String?, String>): CompletableFuture<UpdateResult> =
        CompletableFuture.supplyAsync({
            val (latest, url) = fetch()
            check(!latest.isNullOrBlank() && latest.length <= MAX_VERSION && latest.none { it.isISOControl() }) {
                "No usable release found"
            }
            UpdateResult(currentVersion, latest, url, compareVersions(latest, currentVersion) > 0)
        }, executor)

    private fun body(url: String): String {
        val response = networking.get(url)
        check(response.isSuccess) { "Update check failed: HTTP ${response.code} from $url" }
        return response.body
    }

    private fun json(url: String): JsonElement = JsonParser.parseString(body(url))

    /** The string value of [key], or `null` when it is missing or not a string. */
    private fun com.google.gson.JsonObject.text(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

    /** Encodes one URL path segment or query value. */
    private fun encode(value: String): String {
        require(value.isNotBlank() && value != "." && value != "..") { "Invalid identifier: '$value'" }
        return URLEncoder.encode(value, Charsets.UTF_8).replace("+", "%20")
    }

    override fun onDisable() {
        executor.shutdownNow()
    }

    private companion object {
        const val MAX_VERSION = 128
    }
}
