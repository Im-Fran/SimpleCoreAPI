<div align="center">

# 🧩 SimpleCoreAPI — Core

**The platform-independent heart of SimpleCoreAPI: the lazy module registry and the modules that need no Minecraft server.**

[![License](https://img.shields.io/badge/license-GPL--3.0-blue)](../LICENSE)
[![CI](https://img.shields.io/github/actions/workflow/status/Im-Fran/SimpleCoreAPI/ci.yml?label=CI)](https://github.com/Im-Fran/SimpleCoreAPI/actions/workflows/ci.yml)

</div>

---

## 📖 Overview

`core` is published as **`simplecoreapi-core`**. It has no Minecraft dependencies, so it works in
any JVM project as well as underneath the [`paper`](../paper), [`spigot`](../spigot),
[`bungee`](../bungee) and [`velocity`](../velocity) modules, which all expose it through `api(project(":core"))`.

It contains four things:

- **`SimpleCoreAPI`**: the global context (platform, logger, data folder).
- **`ModuleManager`**: the lazy, reentrant module registry, plus the `requireModule<T>()` shortcut.
- **The bundled modules**: `FilesModule`, `CompressionModule` and `NetworkingModule`.
- **`Task`**: what every platform's `TasksModule` returns (`isCancelled`, `cancel()`).

Its only external dependencies are `snakeyaml` and `gson`. Neither appears in the public API, and
the universal jar relocates `snakeyaml` under `cl.franciscosolis.simplecoreapi.libs` and uses the
`gson` of the server.

---

## 📦 Installation

```kotlin
dependencies {
    // Standalone JVM project: ship it with your application.
    implementation("cl.franciscosolis:simplecoreapi-core:0.1.0")
}
```

On a Minecraft server, depend on the platform artifact (`simplecoreapi-paper`, `-spigot`,
`-bungee` or `-velocity`) with `compileOnly` instead. Each one already brings `core` along.

---

## 🌍 `SimpleCoreAPI` and `Platform`

```kotlin
SimpleCoreAPI.platform      // PAPER, SPIGOT, BUNGEE, VELOCITY or STANDALONE
SimpleCoreAPI.logger        // the platform logger, or a plain java.util.logging one
SimpleCoreAPI.dataFolder    // plugins/SimpleCoreAPI on a server, ./simplecoreapi standalone

SimpleCoreAPI.platform.isMinecraft  // false only on STANDALONE
SimpleCoreAPI.platform.isBukkit     // true on PAPER and SPIGOT
```

Each platform bootstrap calls `SimpleCoreAPI.init(...)` on enable and `reset()` on disable. When
there's no server, nothing needs initializing and the defaults apply.

---

## ⚙️ Module system

```kotlin
val files = requireModule<FilesModule>()   // created on first call, shared afterwards
ModuleManager.isLoaded(FilesModule::class.java)   // true
ModuleManager.loaded                               // loaded classes, in load order
```

| Behavior | Details |
|---|---|
| Lazy | Nothing is instantiated at startup. The first `requireModule<T>()` creates the instance. |
| Shared | Every later call, from any plugin, returns the same instance. |
| Reentrant | A module can call `requireModule` from its constructor or `onEnable`. |
| Cycle detection | `A -> B -> A` fails with an `IllegalStateException` that shows the whole chain. |
| Clear errors | A missing no-arg constructor or a failing constructor throws the real cause, not a reflection wrapper. |
| Ownership | `ModuleManager.releaseOwner(owner)` calls `onOwnerDisable` in reverse load order, so modules free what a disabled plugin registered. |
| Ordered shutdown | `ModuleManager.disableAll()` calls `onDisable` in reverse load order and logs failures without stopping the rest. |

A module is any class that implements `Module` and has a public no-argument constructor:

```kotlin
class EconomyModule : Module {
    private val files = requireModule<FilesModule>()
    private lateinit var data: YamlFile

    override fun onEnable() { data = files.yaml("economy.yml") }
    override fun onDisable() { data.save() }
}
```

---

## 📦 Bundled modules

### `FilesModule`

YAML and JSON files. Both go through `DataFile`, which reads and writes values with dot-separated
paths.

```kotlin
val files = requireModule<FilesModule>()
val folder = File("data/my-app")
val config = files.yaml(folder, "config.yml", defaults = mapOf("locale" to "en", "limits.players" to 20))

config.getString("locale")          // "en"
config.getInt("limits.players")     // 20
config["limits.players"] = 50
config.save()

val shared = files.json("data.json")   // inside SimpleCoreAPI.dataFolder
```

- On a server, use the `yaml(plugin, path)` / `json(plugin, path)` extensions of your platform
  artifact. The overloads without a folder work in `SimpleCoreAPI.dataFolder`, which **every plugin
  shares**.
- Paths that leave their folder (`../`) are rejected.
- Files are **cached by canonical path**, so asking for the same file returns one instance.
  `clearCache()` makes the next access read from disk again.
- `save()` is atomic where the file system allows it, keeps the permissions of the file it replaces
  and writes through symlinks. `DataFile` is safe to use from several threads.
- Maps and lists are copied on the way in and out: to change one, `set` it again.
- Defaults only **fill in missing keys** and never overwrite values the user has already set.
- Changes stay in memory until you call `save()`, and `reload()` reads the file again.
- Typed getters: `getString`, `getInt`, `getLong`, `getDouble`, `getBoolean`, `getList`,
  `getStringList`. Also available: `contains`, `remove`, `keys`, `section`, `add`, `applyDefaults`.
- JSON numbers come back as `Double` (that's how gson returns them), so use `getInt`/`getLong`
  instead of casting.
- The dot is always a separator. To reach a key that contains dots, use `section(...)`.

### `CompressionModule`

Built only on `java.util.zip`.

```kotlin
val compression = requireModule<CompressionModule>()

compression.zip(File("plugins/MyPlugin"), File("backups/myplugin.zip"))   // file or folder
compression.unzip(File("backups/myplugin.zip"), File("restore"))          // zip slip protected
compression.gzip(File("latest.log"), File("latest.log.gz"))
compression.gunzip(File("latest.log.gz"), File("latest.log"))

val packed = compression.gzip(bytes)       // ByteArray overloads
compression.gzip(inputStream, outputStream) // stream overload, leaves both open
```

### `NetworkingModule`

HTTP on top of the JDK `HttpClient`: 15 s connect timeout, follows redirects, no extra
dependencies.

```kotlin
val net = requireModule<NetworkingModule>()

val response = net.get("https://api.example.com/version", headers = mapOf("Accept" to "text/plain"))
if (response.isSuccess) println(response.body)   // code, body, headers

net.post(url, body = "a=1")
net.postJson(url, body = """{"a":1}""")
net.download("https://example.com/file.zip", File("downloads/file.zip"))
```

Every method takes an optional `headers` map and `timeout`. `download` throws when the response
isn't 2xx and writes nothing in that case. **All calls block**, so on a server run them off the
main thread.

### `TranslationsModule`

One set of texts per plugin: a folder with a YAML file per language (`en.yml`, `es.yml`,
`es_CL.yml`).

```kotlin
val translations = requireModule<TranslationsModule>().open(
    File("data/lang"),                    // or open(plugin, ...) on a server: <data folder>/lang
    defaults = mapOf(
        Locale.ENGLISH to mapOf("welcome" to "Hello {name}"),
        Locale.of("es") to mapOf("welcome" to "Hola {name}"),
    ),
    defaultLocale = Locale.ENGLISH,
)

translations.get("welcome", Locale.of("es", "CL"), mapOf("name" to "Fran"))   // "Hola Fran"
translations.reload()
```

- Lookup order: `es_CL`, `es`, the default language, and finally the key itself.
- Missing default keys are written to the files; values the admin edited are never overwritten.
  Writing a file drops its comments.
- Languages the admin adds (`fr.yml`) are loaded too.
- Texts are kept in memory: the disk is only read by `open` and `reload()`. A file that cannot be
  read is logged and keeps the texts it had.
- Dots nest keys (`menu.title`). A list becomes one text with line breaks.
- `{name}` placeholders are replaced in a single pass, so a value containing `{other}` is not
  expanded.

### `legacyText`

`legacyText("&cHi {name}", mapOf("name" to input))` turns `&` and `&#rrggbb` codes into `§` codes
without interpreting the ones inside values. The Spigot and BungeeCord `TextModule` are built on it.

---

## 💬 Dialog forms

`FormField`, `FormValues` and `PendingResponses` are the platform independent half of the
`DialogModule` of Paper and Spigot: field definitions, validation of what a client sends back, and
single use answers bound to a player.

---

## 🧪 Tests

The core is tested without a Minecraft server:

```bash
./gradlew :core:test
```

The tests cover the registry (laziness, reentrancy, cycles, owner release, shutdown order),
`DataFile`, `FilesModule` (folders, escaping paths, atomic saves, concurrency), compression and
networking.

---

## 📄 License

**GNU General Public License v3.0**. See [LICENSE](../LICENSE).

---

<div align="center">
Made with ☕ by <a href="https://franciscosolis.cl">Fran</a>
</div>
