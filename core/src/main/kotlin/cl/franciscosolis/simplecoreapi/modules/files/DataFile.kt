package cl.franciscosolis.simplecoreapi.modules.files

import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/**
 * A data file backed by a nested map, accessed through dot-separated paths.
 *
 * Shared base of [YamlFile] and [JsonFile]: all the navigation and typed access lives here,
 * and subclasses only supply how text becomes a map and back.
 *
 * Changes stay in memory until [save] is called.
 *
 * Instances are safe to share between threads. Maps and lists are copied on the way in and on
 * the way out, so changing one that you passed or received does not change the file.
 *
 * The dot is always a path separator: a key containing dots cannot be reached directly,
 * only through [section].
 */
public abstract class DataFile(public val file: File) {

    private var data: MutableMap<String, Any?> = LinkedHashMap()

    /** A read-only snapshot of the full contents of the file. */
    @Suppress("UNCHECKED_CAST")
    public val root: Map<String, Any?>
        @Synchronized get() = copy(data) as Map<String, Any?>

    protected abstract fun deserialize(text: String): MutableMap<String, Any?>

    protected abstract fun serialize(data: Map<String, Any?>): String

    /** Re-reads the file from disk, discarding unsaved changes. */
    @Synchronized
    public fun reload() {
        data = if (file.isFile) {
            val text = file.readText()
            if (text.isBlank()) LinkedHashMap() else deserialize(text)
        } else {
            LinkedHashMap()
        }
    }

    /**
     * Writes the current contents to disk, creating any missing folders.
     *
     * The write is atomic where the file system allows it: the contents go to a temporary file
     * that then replaces the original, which is left untouched if anything fails.
     *
     * On POSIX systems the temporary file is only readable by its owner while it is written.
     * A replaced file keeps its permissions (or stays owner-only if they cannot be copied) and
     * a new one gets the ones the umask grants.
     */
    @Synchronized
    public fun save() {
        // Canonical, so a symlinked file is written through instead of being replaced.
        val target = file.canonicalFile
        target.parentFile.mkdirs()
        // Born 0600 on POSIX, unlike File.createTempFile, which follows the umask.
        val temp = Files.createTempFile(target.parentFile.toPath(), ".${target.name}.", ".tmp")
        var createdEmpty = false
        var saved = false
        try {
            // A new file is created empty first: that is how it gets the permissions of the umask.
            createdEmpty = target.createNewFile()
            temp.toFile().writeText(serialize(data))
            // Fails without harm, leaving 0600, on systems without POSIX permissions.
            runCatching {
                Files.setPosixFilePermissions(temp, Files.getPosixFilePermissions(target.toPath()))
            }
            try {
                Files.move(temp, target.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp, target.toPath(), REPLACE_EXISTING)
            }
            saved = true
        } finally {
            Files.deleteIfExists(temp) // Already gone when the move succeeded.
            if (createdEmpty && !saved) target.delete()
        }
    }

    /**
     * Fills in the missing keys from [defaults] and saves if anything changed.
     *
     * This is the usual configuration pattern: new keys show up in the user's file without
     * overwriting the values they already customized.
     *
     * @return `true` if something was written.
     */
    @Synchronized
    public fun applyDefaults(defaults: Map<String, Any?>): Boolean {
        val changed = defaults.entries.count { (path, value) -> add(path, value) } > 0
        if (changed) save()
        return changed
    }

    /** Sets [value] only if [path] does not exist. @return `true` if it was set. */
    @Synchronized
    public fun add(path: String, value: Any?): Boolean {
        if (contains(path)) return false
        set(path, value)
        return true
    }

    @Synchronized
    public operator fun get(path: String): Any? {
        val (parent, key) = resolve(path, create = false) ?: return null
        return copy(parent[key])
    }

    @Synchronized
    public operator fun set(path: String, value: Any?) {
        val (parent, key) = resolve(path, create = true)!!
        parent[key] = copy(value)
    }

    @Synchronized
    public operator fun contains(path: String): Boolean {
        val (parent, key) = resolve(path, create = false) ?: return false
        return parent.containsKey(key)
    }

    /** Removes [path]. @return `true` if it existed. */
    @Synchronized
    public fun remove(path: String): Boolean {
        val (parent, key) = resolve(path, create = false) ?: return false
        if (!parent.containsKey(key)) return false
        parent.remove(key)
        return true
    }

    /** Direct keys under [path], or the root ones when it is `null`. */
    @Synchronized
    public fun keys(path: String? = null): Set<String> =
        if (path == null) data.keys.toSet() else section(path)?.keys.orEmpty()

    /** Sub-map at [path], or `null` if it does not exist or is not a map. */
    @Suppress("UNCHECKED_CAST")
    public fun section(path: String): Map<String, Any?>? = get(path) as? Map<String, Any?>

    public fun getString(path: String, default: String? = null): String? =
        get(path)?.toString() ?: default

    public fun getInt(path: String, default: Int = 0): Int = number(path)?.toInt() ?: default

    public fun getLong(path: String, default: Long = 0L): Long = number(path)?.toLong() ?: default

    public fun getDouble(path: String, default: Double = 0.0): Double =
        number(path)?.toDouble() ?: default

    public fun getBoolean(path: String, default: Boolean = false): Boolean = when (val v = get(path)) {
        is Boolean -> v
        is String -> v.toBooleanStrictOrNull() ?: default
        else -> default
    }

    public fun getList(path: String, default: List<Any?> = emptyList()): List<Any?> =
        get(path) as? List<Any?> ?: default

    public fun getStringList(path: String, default: List<String> = emptyList()): List<String> =
        (get(path) as? List<*>)?.map { it.toString() } ?: default

    /** Accepts both real numbers and numeric strings, since json hands back doubles. */
    private fun number(path: String): Number? = when (val v = get(path)) {
        is Number -> v
        is String -> v.toDoubleOrNull()
        else -> null
    }

    /** Deep copy of the maps and lists, the only mutable containers a file hands back. */
    private fun copy(value: Any?): Any? = when (value) {
        is Map<*, *> -> value.entries.associateTo(LinkedHashMap()) { it.key to copy(it.value) }
        is List<*> -> value.map(::copy)
        else -> value
    }

    /**
     * Locates the map holding the last segment of [path].
     *
     * With `create = false` it returns `null` when an intermediate segment is missing or is
     * not a map; with `create = true` it creates the intermediate maps as needed.
     */
    @Suppress("UNCHECKED_CAST")
    private fun resolve(path: String, create: Boolean): Pair<MutableMap<String, Any?>, String>? {
        require(path.isNotEmpty()) { "Path cannot be empty" }
        val parts = path.split('.')
        var current = data
        for (part in parts.dropLast(1)) {
            val next = current[part]
            current = when {
                next is MutableMap<*, *> -> next as MutableMap<String, Any?>
                create -> LinkedHashMap<String, Any?>().also { current[part] = it }
                else -> return null
            }
        }
        return current to parts.last()
    }
}
