<div align="center">

# 🌉 SimpleCoreAPI — BungeeCord

**BungeeCord bootstrap and modules for SimpleCoreAPI, so proxy plugins can use the same module system as the backend servers.**

[![License](https://img.shields.io/badge/license-GPL--3.0-blue)](../LICENSE)
[![CI](https://img.shields.io/github/actions/workflow/status/Im-Fran/SimpleCoreAPI/ci.yml?label=CI)](https://github.com/Im-Fran/SimpleCoreAPI/actions/workflows/ci.yml)
[![BungeeCord](https://img.shields.io/badge/bungeecord-26.1-yellow)](https://www.spigotmc.org/wiki/bungeecord/)

</div>

---

## 📖 Overview

`bungee` is published as **`simplecoreapi-bungee`**. It depends on `core` through `api`, so
the module registry, `FilesModule`, `CompressionModule` and `NetworkingModule` all come along (see
[`core`](../core)). The BungeeCord API itself is `compileOnly`, because the proxy provides it.

It adds:

- **`BungeeBootstrap`**: the BungeeCord `Plugin` that `bungee.yml` points to in the universal jar.
- **`CommandModule`**: registers proxy commands at runtime.
- **`TasksModule`**: delayed and repeating tasks.
- **`FilesModule` extensions**: `yaml(plugin, ...)` and `json(plugin, ...)`.

---

## 📦 Installation

```kotlin
dependencies {
    compileOnly("cl.franciscosolis:simplecoreapi-bungee:0.1.0")
}
```

Use `compileOnly`: SimpleCoreAPI is already installed on the proxy as a plugin. Then declare it in
your `bungee.yml`:

```yaml
depends: [ SimpleCoreAPI ]
```

---

## 🚀 `BungeeBootstrap`

| Phase | What it does |
|---|---|
| `onEnable` | `SimpleCoreAPI.init(Platform.BUNGEE, logger, dataFolder)` |
| `onDisable` | `ModuleManager.disableAll()`, then `SimpleCoreAPI.reset()` |

It loads no modules: each one is created the first time a plugin requests it.
`BungeeBootstrap.instance` gives access to the plugin instance once the proxy has enabled it.

---

## 📄 Plugin files

```kotlin
import cl.franciscosolis.simplecoreapi.bungee.modules.files.json
import cl.franciscosolis.simplecoreapi.bungee.modules.files.yaml

val files = requireModule<FilesModule>()
val config = files.yaml(this, "config.yml", mapOf("locale" to "en"))   // in your data folder
val data = files.json(this, "data.json")
```

See [`core`](../core) for everything `FilesModule` does.

---

## ⌨️ `CommandModule`

Registers proxy commands at any time. The call looks the same as on Paper and Spigot, except there
are no `description` or `usage` parameters, because BungeeCord commands don't have them.

```kotlin
val commands = requireModule<CommandModule>()

commands.registerCommand(
    plugin = this,
    name = "lobby",
    aliases = listOf("hub"),
    permission = "network.lobby",   // checked by BungeeCord before the executor runs
    tabCompleter = { sender, args -> emptyList() },
) { sender, args ->
    sender.sendMessage(TextComponent("Sending you to the lobby..."))
}

commands.unregisterCommand(this, "lobby")
commands.commands   // names registered by this module
```

- Commands are registered with BungeeCord's `PluginManager` under your plugin, and are also
  reachable as `<plugin>:<name>`.
- BungeeCord has no plugin-disable event (plugins are only disabled on shutdown), so nothing is
  released before then.
- When a `tabCompleter` is passed, it's plugged in through BungeeCord's `TabExecutor`.
- Registering a name again from the same plugin replaces the command. A name or alias held by
  anything else, the proxy's own commands included, is left alone: yours keeps the rest and
  `<plugin>:<name>`.
- On shutdown, the module unregisters every command it added.

### Command trees (Brigadier)

Subcommands, typed arguments, choices, per-node permissions and filtered suggestions. The same
helpers work on every platform; only the source type changes.

```kotlin
import cl.franciscosolis.simplecoreapi.modules.command.*
import cl.franciscosolis.simplecoreapi.bungee.modules.command.*

val home = command<CommandSender>("home") {
    literal("set") {
        argument("name", StringArgumentType.word()) {
            suggest { listOf("base", "farm") }            // filtered by what was typed
            runs { ctx -> set(ctx.source, StringArgumentType.getString(ctx, "name")) }
        }
    }
    literal("limit") {
        permission("homes.admin")                            // hidden without it
        argument("amount", IntegerArgumentType.integer(1, 10)) { runs { limit(IntegerArgumentType.getInteger(it, "amount")) } }
    }
    literal("tp") {
        playerArgument("target") { runs { ctx -> teleport(ctx.player("target")) } }
    }
    choice(listOf("list", "clear")) { option -> runs { run(option) } }
}

requireModule<CommandModule>().register(this, home, aliases = listOf("h"))
```

BungeeCord has no Brigadier registration: SimpleCoreAPI parses and completes the tree on the server,
and answers a wrong input with the error and the usage.

---

## ⏱ `TasksModule`

BungeeCord has no main thread, so every task is asynchronous.

```kotlin
val tasks = requireModule<TasksModule>()

tasks.runAsync(this) { }
tasks.runAsyncLater(this, 5.seconds) { }
val timer = tasks.runAsyncTimer(this, 1.minutes) { }   // first run after one period, or pass `delay`
timer.cancel()
```

Durations are rounded up to whole milliseconds. Negative delays and periods of zero are rejected.
The proxy cancels a plugin's tasks when it shuts down.

---

## 💬 Translations and `TextModule`

Texts use **`&` codes** (`&a`, `&l`, `&#12abef`) and `{name}` placeholders. There is no MiniMessage
here: Paper and Velocity use it, so a text written for one syntax does not work in the other.

```kotlin
import cl.franciscosolis.simplecoreapi.bungee.modules.translations.open

val translations = requireModule<TranslationsModule>().open(        // <your data folder>/lang
    this,
    mapOf(Locale.ENGLISH to mapOf("welcome" to "&aWelcome {name}")),
)
val text = requireModule<TextModule>()

// In the player's client language; the console gets the default one.
text.send(player, text.translate(translations, player, "welcome", mapOf("name" to player.name)))

text.parse("&7Hi {name}", mapOf("name" to input))
text.actionBar(player, component)
text.title(player, title, subtitle, fadeIn = 500.milliseconds, stay = 3.seconds, fadeOut = 1.seconds)
```

- **Placeholder values are never interpreted**: color codes in them are shown as text. Pass values
  as placeholders, never concatenate them into the text.
- URLs are shown as text, not turned into links.
- `translations.locale(sender)` is the client language, or the default one.
- BungeeCord has no boss bar API, so there are no boss bars.

---

## 🔘 `ChatModule`

A dialog that lives in the chat: a message with buttons that run your code when clicked.

```kotlin
requireModule<ChatModule>().send(
    this, player, TextComponent("Delete your home?"),
    listOf(
        ChatButton(TextComponent("[Yes]")) { deleteHome(it) },
        ChatButton(TextComponent("[No]")) { },
    ),
    timeout = 1.minutes,
)
```

- Only the player who received the message can click it: one button, once, before `timeout` (five
  minutes by default). A button can also carry a `hover` text.
- Several messages can be waiting at once (the latest 50 per player).
- Clicking again, or too late, answers with `expiredMessage` (pass your own, or `null` for silence).
- Buttons stop working, silently, when the player leaves or your plugin is disabled.

---

## 📡 `MessagingModule`

Messages between the proxy and its servers, which also need SimpleCoreAPI.

```kotlin
val messaging = requireModule<MessagingModule>()

messaging.listen(this, "sync") { player, source, data -> }
messaging.send(this, player, "sync", "hello".toByteArray())          // to the player's server
messaging.sendToServer(this, server, "sync", "hello".toByteArray())  // false if it is empty
```

- Channels are `<plugin name>:<name>`, all on `simplecoreapi:main`. Pass a full `plugin:name` when the
  other side is called differently.
- **A connected player has to carry the message**: an empty server cannot be reached.
- Up to about 32 KiB towards a server.
- **Security:** SimpleCoreAPI consumes the channel from startup, even if the module is never
  requested. Nothing on it is forwarded, and only messages from servers reach listeners.

---

## 🔨 Build

```bash
./gradlew :bungee:build
```

This module produces only the library artifact. The installable plugin jar comes from
`./gradlew :dist:shadowJar`.

---

## 📄 License

**GNU General Public License v3.0**. See [LICENSE](../LICENSE).

---

<div align="center">
Made with ☕ by <a href="https://franciscosolis.cl">Fran</a>
</div>
