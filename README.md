<div align="center">

<h1><img src="docs/assets/simplecoreapi-github-readme.png" alt="SimpleCoreAPI" width="100%"></h1>

**A modular Kotlin API for building Minecraft plugins on Paper, Spigot, BungeeCord and Velocity — without shipping the same library inside every plugin.**

[![License](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)
[![CI](https://img.shields.io/github/actions/workflow/status/Im-Fran/SimpleCoreAPI/ci.yml?label=CI)](https://github.com/Im-Fran/SimpleCoreAPI/actions/workflows/ci.yml)
[![Kotlin](https://img.shields.io/badge/kotlin-2.4.20-7F52FF)](https://kotlinlang.org)
[![Java](https://img.shields.io/badge/java-25-ED8B00)](https://adoptium.net)

</div>

---

## 📖 Overview

SimpleCoreAPI is installed on the server as **just another plugin**. Your plugins declare it as a
dependency in their descriptor and compile against it with `compileOnly`: every plugin jar stays
tiny, and `kotlin-stdlib` ships once, inside SimpleCoreAPI. The example plugin in this repository
weighs **4.7 KB** and contains neither SimpleCoreAPI nor the Kotlin standard library.

Everything it offers is organized into **modules loaded on demand**. When the server starts there is
not a single instance in memory: the first call to `requireModule<T>()` creates it, and from then on
every plugin shares the same one. A server that only touches files never instantiates the networking
module.

The core (`simplecoreapi-core`) has no Minecraft dependencies and works in any JVM project: its 76
tests run without starting a server. Another 32 cover the Paper modules (MockBukkit), 9 the Velocity
ones (hand-written fakes) and 1 the Spigot ones.

```kotlin
val commands = requireModule<CommandModule>()

commands.registerCommand(this, "login", aliases = listOf("l"), permission = "simpleauth.login") { sender, args ->
    sender.sendPlainMessage("Usage: /login <password>")
}
```

---

## ✨ Features

- **Genuinely lazy loading** — No module is instantiated until someone asks for it. The registry is
  reentrant, so a module can request others from its own constructor.
- **Circular dependency detection** — `A → B → A` is reported with the full chain instead of blowing
  the stack.
- **One jar for all four platforms** — Paper reads `paper-plugin.yml`, Spigot reads `plugin.yml`,
  BungeeCord reads `bungee.yml` and Velocity reads `velocity-plugin.json`; each one loads only its
  own bootstrap.
- **Third-party modules with zero setup** — Any class implementing `Module` with a no-argument
  constructor works, no matter which jar it comes from. Your plugins can expose modules to each
  other.
- **`FilesModule`** — YAML and JSON configuration in each plugin's own folder, with dot-separated
  paths, atomic saves and defaults that never overwrite what the user customized.
- **`CompressionModule`** — Zip, unzip and gzip on top of `java.util.zip`, with zip slip protection.
- **`NetworkingModule`** — HTTP and downloads on the JDK `HttpClient`, no dependencies.
- **`CommandModule`** — Register commands at runtime without declaring them in your descriptor. Same
  shape on all four platforms, plus Brigadier access on Paper and Velocity.
- **`TasksModule`** — Delayed, repeating and asynchronous tasks with `kotlin.time.Duration`, on
  Paper's region-aware schedulers and on the proxies.
- **Command trees and `ChatModule`** — Brigadier subcommands with typed arguments and suggestions on
  all four platforms, and clickable buttons in the chat.
- **`TranslationsModule` and `TextModule`** — One file per language and texts in each player's own,
  plus messages, titles, action bars and boss bars that never interpret what a player typed.
- **`MenuModule` and `DialogModule`** — Inventory menus safe against item duplication and native
  client dialogs with validated answers, on Paper and Spigot.
- **`NpcModule`** — Lobby NPCs that clients take for real players, on Paper.
- **`DatabaseModule`, `MessagingModule` and `UpdateModule`** — Pooled SQL, messages between servers
  and proxy, and update checks.
- **Ownership** — Commands, tasks and files belong to the plugin that asks for them, and are released when
  it is disabled.
- **Relocated dependencies** — `snakeyaml`, HikariCP and the MariaDB driver ship under
  `cl.franciscosolis.simplecoreapi.libs`, so none clashes with another copy.
  `gson` is the one the server provides.

---

## 🛠 Tech Stack

| Layer | Technology |
|-------|-----------|
| Language | Kotlin 2.4.20, Java 25 toolchain |
| Build | Gradle 9.7.1 (multi-project, version catalog) |
| Server | Paper API 26.3, Spigot-API 26.3-R0.1, BungeeCord API 26.1-R0.1, Velocity API 4.4.1 |
| Serialization | snakeyaml 2.7 (relocated), gson (provided by the server) |
| Database | HikariCP 7.1.0, MariaDB driver 4.0.0 (relocated) |
| Tests | JUnit 6.1.3 + kotlin-test |
| Packaging | Shadow 9.6.1 |
| Publishing | Maven Central via `com.vanniktech.maven.publish` |
| CI/CD | GitHub Actions |

---

## 📋 Requirements

To **run** SimpleCoreAPI on your server:

- **Java 25** or newer
- **Paper 26.3+**, **Spigot 26.3+**, a recent **BungeeCord** or **Velocity 4**

To **build** this repository:

- **Git**
- The bundled Gradle wrapper — **JDK 25** is downloaded automatically on the first build

---

## 🚀 Getting Started

### Install it on the server

Download `SimpleCoreAPI-<version>.jar` from the
[releases](https://github.com/Im-Fran/SimpleCoreAPI/releases) and drop it into `plugins/`. The same
jar works on all four platforms.

### Use it from your plugin

```kotlin
repositories {
    mavenCentral()
}

dependencies {
    // Pick the artifact for your platform. Each one brings simplecoreapi-core along.
    compileOnly("cl.franciscosolis:simplecoreapi-paper:0.3.0")
    // compileOnly("cl.franciscosolis:simplecoreapi-spigot:0.3.0")
    // compileOnly("cl.franciscosolis:simplecoreapi-bungee:0.3.0")
    // compileOnly("cl.franciscosolis:simplecoreapi-velocity:0.3.0")
}
```

`compileOnly` is deliberate: SimpleCoreAPI is already on the server and your jar must not contain it.
Development builds are published under the `cl.franciscosolis.dev` group.

Declare the dependency in your descriptor so the server loads SimpleCoreAPI first:

<table>
<tr><th>Paper — <code>paper-plugin.yml</code></th><th>Spigot — <code>plugin.yml</code></th><th>Bungee — <code>bungee.yml</code></th><th>Velocity — <code>@Plugin</code></th></tr>
<tr valign="top"><td>

```yaml
dependencies:
  server:
    SimpleCoreAPI:
      load: BEFORE
      required: true
      join-classpath: true
```

</td><td>

```yaml
depend: [ SimpleCoreAPI ]
```

</td><td>

```yaml
depends: [ SimpleCoreAPI ]
```

</td><td>

```kotlin
dependencies = [
    Dependency(id = "simplecoreapi"),
]
```

</td></tr>
</table>

> `join-classpath: true` is what gives your plugin access to SimpleCoreAPI's classes, including
> `kotlin-stdlib`.

### Outside Minecraft

```kotlin
dependencies {
    implementation("cl.franciscosolis:simplecoreapi-core:0.3.0")
}
```

With no server around, `SimpleCoreAPI.platform` is `STANDALONE` and `dataFolder` points at
`simplecoreapi/` inside the working directory. Nothing needs to be initialized.

### Build the repository

```bash
git clone https://github.com/Im-Fran/SimpleCoreAPI.git
cd SimpleCoreAPI
./gradlew build
```

---

## 🧩 Module system

```kotlin
class SimpleAuth : JavaPlugin() {

    override fun onEnable() {
        val files = requireModule<FilesModule>()          // instantiated now
        val config = files.yaml(this, "config.yml", mapOf("attempts" to 3))

        val commands = requireModule<CommandModule>()     // instantiated now
        val sameFiles = requireModule<FilesModule>()      // returns the previous instance
    }
}
```

### Writing your own module

All it takes is implementing `Module` and having a public no-argument constructor. There are no
annotations, no registration step and no classpath scanning, and it works the same when the module
lives inside your own plugin jar: other plugins can consume it with `requireModule<YourModule>()`.

```kotlin
class EconomyModule : Module {

    private val files = requireModule<FilesModule>()   // requesting other modules here is fine
    private lateinit var data: YamlFile

    override fun onEnable() {
        data = files.yaml("economy.yml")
    }

    override fun onDisable() {
        data.save()
    }

    fun balance(uuid: UUID): Double = data.getDouble("balances.$uuid")
}
```

`onEnable` runs exactly once, right after instantiation. `onDisable` runs on server shutdown in
reverse load order, so a module is always disabled before the ones it depends on.

A module that keeps something on behalf of other plugins can also override
`onOwnerDisable(owner: Any)` to release it. On Paper and Spigot it is called whenever a plugin is
being disabled, just before its own `onDisable`; BungeeCord only disables plugins on shutdown.

> **Known limitation.** The registry is global and lives as long as SimpleCoreAPI is enabled. If you
> reload a third-party plugin with `/reload`, its module stays around pointing at the old
> classloader. `/reload` is already discouraged and broken on Paper and Spigot: restart the server.

---

## 📦 Bundled modules

### `FilesModule` — core

```kotlin
val files = requireModule<FilesModule>()
val config = files.yaml(this, "config.yml", defaults = mapOf("locale" to "en", "debug" to false))

config.getString("locale")            // "en"
config.getInt("limits.players", 20)   // default value when the path does not exist
config["limits.players"] = 50
config.save()
```

`yaml(plugin, path)` and `json(plugin, path)` keep the file in that plugin's data folder; import them
from your platform's `modules.files` package, such as
`cl.franciscosolis.simplecoreapi.paper.modules.files.yaml`. Without a plugin, `files.yaml("x.yml")`
opens a file in `plugins/SimpleCoreAPI`, **shared by every plugin**: use it only on purpose.

### `CompressionModule` — core

```kotlin
val compression = requireModule<CompressionModule>()
compression.zip(File("plugins/MyPlugin"), File("backups/myplugin.zip"))
compression.unzip(File("backups/myplugin.zip"), File("plugins/MyPlugin"))
compression.gzip(File("logs/latest.log"), File("logs/latest.log.gz"))
```

`unzip` rejects entries pointing outside the destination folder (zip slip).

### `NetworkingModule` — core

```kotlin
val net = requireModule<NetworkingModule>()

val response = net.get("https://api.example.com/version")
if (response.isSuccess) println(response.body)

net.download("https://example.com/file.zip", File("downloads/file.zip"))
```

Calls are blocking: run them off the server's main thread.

### `CommandModule` — Paper, Spigot, BungeeCord and Velocity

Registers commands without declaring them in your descriptor, at any time and not just during
startup. The call has the same shape on all four platforms; the `sender` is always the native type of
each one, with no conversion layers in between. On Velocity `plugin` is your `@Plugin` instance,
and `registerBrigadier` takes a `BrigadierCommand` (see [`velocity`](velocity)).

Every command belongs to the plugin passed first: it is also reachable as `<plugin>:<name>`, a name
another plugin holds is never taken from it, and it is removed when its plugin is disabled.

```kotlin
val commands = requireModule<CommandModule>()

commands.registerCommand(
    plugin = this,
    name = "login",
    aliases = listOf("l"),
    permission = "simpleauth.login",
    tabCompleter = { sender, args -> listOf("help") },
) { sender, args ->
    sender.sendPlainMessage("Usage: /login <password>")
}

commands.unregisterCommand(this, "login")
```

On **Paper** you also get direct Brigadier access, with typed arguments and native client-side
suggestions:

```kotlin
commands.registerBrigadier(this) { registrar ->
    registrar.register(
        Commands.literal("greet")
            .then(
                Commands.argument("name", StringArgumentType.word())
                    .executes { ctx ->
                        ctx.source.sender.sendPlainMessage("Hello, ${StringArgumentType.getString(ctx, "name")}")
                        Command.SINGLE_SUCCESS
                    },
            )
            .build(),
        "Greets someone",
    )
}
```

Call `registerBrigadier` from your plugin's `onEnable`: Paper fires the registration event after
plugins are enabled. If you call it later, the commands will not show up until the next datapack
reload; use `registerCommand` for those cases.

Command trees add subcommands, typed arguments, choices, permissions and suggestions, natively on
Paper and Velocity and run by SimpleCoreAPI on Spigot and BungeeCord:

```kotlin
val home = command<CommandSource>("home") {
    literal("set") {
        argument("name", StringArgumentType.word()) { runs { ctx -> set(StringArgumentType.getString(ctx, "name")) } }
    }
}
requireModule<CommandModule>().register(this, home)
```

### `ChatModule` — Paper, Spigot, BungeeCord and Velocity

Messages with clickable buttons, bound to the player who received them, single use and expiring.

### `TasksModule` — Paper, Spigot, BungeeCord and Velocity

```kotlin
val tasks = requireModule<TasksModule>()

tasks.runLater(this, 5.seconds) { announce() }                  // server thread (Paper and Spigot)
val autosave = tasks.runAsyncTimer(this, 5.minutes) { save() }  // every platform
autosave.cancel()
```

Proxies have no main thread, so they only offer the three `runAsync*` methods. Paper adds `runAt`
(region of a location) and `runFor` (an entity) for Folia; see [`paper`](paper).

---

### `TranslationsModule` (core) and `TextModule` (every platform)

One YAML file per language in your plugin's `lang` folder, with `es_CL → es → default → key`
fallback. Missing defaults are added without overwriting edits. Placeholder values are never
interpreted, so they can safely come from players. BungeeCord has no boss bars.

| Platform | Text syntax | `parse` placeholders | Translation placeholders |
|---|---|---|---|
| Paper, Velocity | MiniMessage (`<red>`) | `<name>` | `{name}` |
| Spigot, BungeeCord | `&c`, `&#rrggbb` | `{name}` | `{name}` |

### Items, `MenuModule` and `DialogModule` — Paper and Spigot

An `item { }` builder, inventory menus with buttons and pagination, and native client notices,
confirmations and forms.

```kotlin
item(Material.PLAYER_HEAD) { owner(player) }
item(Material.PLAYER_HEAD) { texture("https://textures.minecraft.net/texture/...") } // or its Base64 value
```

On Paper, `skin(Skin)` also takes what `Skin.of("Notch")` returns.

A paginated menu can be searched by item name, lore or material:

```kotlin
menu.search(49, item(Material.COMPASS), Component.text("Search")) // on Spigot the title is a String
```

#### Colors, animation and ready made views

```kotlin
item(Material.CLOCK) { name("<gradient:#ffcc00:#ff5500>Shop</gradient>") } // MiniMessage on Paper
item(Material.CLOCK) { name(colored("<gradient:#ffcc00:#ff5500>Shop</gradient>")) } // Spigot

menu.animate(13, 100.milliseconds) { step ->
    item(Material.CLOCK) { name(TextEffects.wave("Shop", step, NamedTextColor.GOLD, NamedTextColor.WHITE)) }
}
menu.animate(14, 500.milliseconds, render = frames(ruby, emerald, diamond))
menu.animateTitle(100.milliseconds) { step -> TextEffects.fade("Sale", step, NamedTextColor.RED, NamedTextColor.YELLOW) }
```

Animations run only while someone looks at the menu. `menu.tabs(...)` adds categories (scrolling past seven), and
`create(plugin, title, MenuLayout.WORKBENCH)` shapes it differently, and `FURNACE` too on Paper. `ViewsModule` has
`confirm`, `pickMaterial`, `pickEntity`, `pickTime`, `pickTicks` and `pickDateTime`.

`pickMaterial` offers the categories of the creative inventory behind a button, and can be limited to some:

```kotlin
views.pickMaterial(this, player, Component.text("Pick a food"), setOf(MaterialCategory.FOOD_AND_DRINKS)) { material -> }
```

The arrows move 1 page on a click, 5 on a right click, 10 on a shift right click, and go to the first or
last page with Q. Q on the search button clears the search. The title shows the search and the page.

`Heads` holds ready made button heads (arrows, cross, checkmark, plus and minus):

```kotlin
item(Material.PLAYER_HEAD) { texture(Heads.BACKWARD) }
```

The categories are a list generated from vanilla. Regenerate it with `./gradlew :paper:generateCreativeTabs` when
the Minecraft version changes; materials missing from it still show under "All".

### `PlaceholderModule` — Paper and Spigot

Registers PlaceholderAPI placeholders and fills them in texts. PlaceholderAPI is optional: without it
`register` returns `false` and `set` returns the text unchanged.

```kotlin
val placeholders = requireModule<PlaceholderModule>()
placeholders.register(this, "myplugin") { player, params -> if (params == "coins") "5" else null } // %myplugin_coins%
val rank = placeholders.set(player, "%vault_rank%")
```

### `HologramModule` — Paper and Spigot

Floating texts and items made of display entities, which face the viewer. They are not saved in the
world: they come back when their chunk loads and are removed when their plugin is disabled.

```kotlin
val holograms = requireModule<HologramModule>()
val sign = holograms.text(this, location, Component.text("Shop")) // on Spigot the text is a String
holograms.item(this, location.add(0.0, 0.5, 0.0), ItemStack(Material.EMERALD))

sign.visibleByDefault = false
sign.show(player) // until they leave
```

### `NpcModule` — Paper

Fake players made of packets, which clients and mods such as WAILA take for real ones. They have a
skin, answer clicks, look at who is near and walk routes. See [`paper`](paper).

### Data and network

| Module | Platforms | What it does |
|---|---|---|
| `DatabaseModule` | core (all) | Pooled SQLite and MySQL/MariaDB: queries, transactions, migrations, async. SQLite needs the server's driver (Paper, Spigot). Remote MySQL uses TLS (`verify-full`) unless you set `sslMode`. |
| `MessagingModule` | Paper, Spigot, BungeeCord, Velocity | Plugin messages between servers and proxy. Needs a connected player; servers can only trust it behind a proxy running SimpleCoreAPI. |
| `UpdateModule` | core (all) | Latest release from GitHub, Modrinth or Hangar, asynchronously. Never downloads anything. |

---

## 🏗 Layout and build

| Module | Published artifact | Contents |
|---|---|---|
| [`core`](core) | `simplecoreapi-core` | Module registry and the modules with no Minecraft dependencies |
| [`paper`](paper) | `simplecoreapi-paper` | Paper 26.3 bootstrap and modules |
| [`spigot`](spigot) | `simplecoreapi-spigot` | Spigot 26.3 bootstrap and modules |
| [`bungee`](bungee) | `simplecoreapi-bungee` | BungeeCord bootstrap and modules |
| [`velocity`](velocity) | `simplecoreapi-velocity` | Velocity bootstrap and modules |
| `dist` | — | Universal jar with all four platforms and `kotlin-stdlib` |
| `example-plugin` | — | Example plugin, end-to-end verification |

```bash
./gradlew build              # compiles the 7 subprojects and runs the tests
./gradlew :core:test         # core tests only, no Minecraft server involved
./gradlew :dist:shadowJar    # universal jar in dist/build/libs/
./gradlew publishToMavenLocal
```

---

## 🌐 Publishing

A `vX.Y.Z` tag triggers the `publish.yml` workflow: it publishes to Maven Central under
`cl.franciscosolis` — the release sits in *staging* for manual approval at `central.sonatype.com` —
and attaches the universal jar to the GitHub release. A `vX.Y.Z-SNAPSHOT` tag publishes under
`cl.franciscosolis.dev` and is
marked as a pre-release.

Required repository secrets:

| Secret | Description |
|--------|-------------|
| `MAVEN_CENTRAL_USERNAME` | Central Portal user token |
| `MAVEN_CENTRAL_PASSWORD` | Central Portal password token |
| `SIGNING_KEY` | Private GPG key in ASCII armor format |
| `SIGNING_KEY_PASSWORD` | Passphrase for that key |

Without those secrets signing is skipped, so `publishToMavenLocal` works locally with no setup.

---

## 🤝 Contributing

Contributions are welcome.

1. Fork the repository
2. Create a branch: `git checkout -b feat/your-feature`
3. Make sure `./gradlew build` passes
4. Commit following [Conventional Commits](https://www.conventionalcommits.org/): `git commit -m "feat: add your feature"`
5. Open a Pull Request

---

## 📄 License

This project is licensed under the **GNU General Public License v3.0** — see the
[LICENSE](LICENSE) file for details.

---

<div align="center">
Made with ☕ by <a href="https://franciscosolis.cl">Fran</a>
</div>
