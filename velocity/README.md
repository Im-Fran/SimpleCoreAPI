<div align="center">

# 🚀 SimpleCoreAPI — Velocity

**Velocity bootstrap and modules for SimpleCoreAPI, so proxy plugins can use the same module system as the backend servers.**

[![License](https://img.shields.io/badge/license-GPL--3.0-blue)](../LICENSE)
[![CI](https://img.shields.io/github/actions/workflow/status/Im-Fran/SimpleCoreAPI/ci.yml?label=CI)](https://github.com/Im-Fran/SimpleCoreAPI/actions/workflows/ci.yml)
[![Velocity](https://img.shields.io/badge/velocity-4.4.1-1bafe0)](https://papermc.io/software/velocity)

</div>

---

## 📖 Overview

`velocity` is published as **`simplecoreapi-velocity`**. It depends on `core` through `api`, so
the module registry, `FilesModule`, `CompressionModule` and `NetworkingModule` all come along (see
[`core`](../core)). The Velocity API itself is `compileOnly`, because the proxy provides it.

It adds:

- **`VelocityBootstrap`**: the plugin that `velocity-plugin.json` points to in the universal jar.
- **`CommandModule`**: registers proxy commands at runtime, simple or Brigadier.
- **`TasksModule`**: delayed and repeating tasks.
- **`FilesModule` extensions**: `yaml(plugin, ...)` and `json(plugin, ...)`.

On Velocity a plugin is any object: the `plugin` parameter is the instance the proxy created from
your `@Plugin` class. Anything else is rejected.

---

## 📦 Installation

```kotlin
dependencies {
    compileOnly("cl.franciscosolis:simplecoreapi-velocity:0.3.0")
}
```

Use `compileOnly`: SimpleCoreAPI is already installed on the proxy as a plugin. Then declare it as a
dependency of your plugin:

```kotlin
@Plugin(id = "myplugin", dependencies = [Dependency(id = "simplecoreapi")])
```

---

## 🚀 `VelocityBootstrap`

| Phase | What it does |
|---|---|
| `ProxyInitializeEvent`, highest priority | `SimpleCoreAPI.init(Platform.VELOCITY, logger, dataDirectory)` |
| `ProxyShutdownEvent`, lowest priority | `ModuleManager.disableAll()`, then `SimpleCoreAPI.reset()` |

It loads no modules: each one is created the first time a plugin requests it. Request them from your
`ProxyInitializeEvent` handler or later, not from your constructor.

---

## 📄 Plugin files

```kotlin
import cl.franciscosolis.simplecoreapi.velocity.modules.files.json
import cl.franciscosolis.simplecoreapi.velocity.modules.files.yaml

val files = requireModule<FilesModule>()
val config = files.yaml(this, "config.yml", mapOf("locale" to "en"))   // in plugins/<your id>
val data = files.json(this, "data.json")
```

See [`core`](../core) for everything `FilesModule` does.

---

## ⌨️ `CommandModule`

```kotlin
val commands = requireModule<CommandModule>()

commands.registerCommand(
    plugin = this,
    name = "lobby",
    aliases = listOf("hub"),
    permission = "network.lobby",
    tabCompleter = { sender, args -> emptyList() },
) { sender, args ->
    sender.sendMessage(Component.text("Sending you to the lobby..."))
}

commands.registerBrigadier(
    this,
    BrigadierCommand(BrigadierCommand.literalArgumentBuilder("glist2").executes { 1 }),
)

commands.unregisterCommand(this, "lobby")
commands.commands   // names registered by this module
```

- Commands are attributed to your plugin and are also reachable as `<plugin id>:<name>`.
- Registering a name again from the same plugin replaces the command. A name or alias held by
  anything else, the proxy's own commands included, is left alone: yours keeps the rest and
  `<plugin id>:<name>`. A Brigadier command whose name is taken is renamed to that.
- Without the `permission`, Velocity treats the command as unknown and forwards it to the backend
  server. Brigadier commands express permissions with `requires`.
- On shutdown, the module unregisters every command it added.

### Command trees (Brigadier)

Subcommands, typed arguments, choices, per-node permissions and filtered suggestions. The same
helpers work on every platform; only the source type changes.

```kotlin
import cl.franciscosolis.simplecoreapi.modules.command.*
import cl.franciscosolis.simplecoreapi.velocity.modules.command.*

val home = command<CommandSource>("home") {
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

Registered natively, at any time.

---

## ⏱ `TasksModule`

Velocity has no main thread, so every task is asynchronous.

```kotlin
val tasks = requireModule<TasksModule>()

tasks.runAsync(this) { }
tasks.runAsyncLater(this, 5.seconds) { }
val timer = tasks.runAsyncTimer(this, 1.minutes) { }   // first run after one period, or pass `delay`
timer.cancel()
```

Durations are rounded up to whole milliseconds. Negative delays and periods of zero are rejected.
The proxy cancels every task when it shuts down.

---

## 💬 Translations and `TextModule`

Texts use **MiniMessage** (`<red>`, `<#12abef>`, `<hover:...>`). Spigot and BungeeCord use `&` codes
instead: a text written for one syntax does not work in the other.

```kotlin
import cl.franciscosolis.simplecoreapi.velocity.modules.translations.open

val translations = requireModule<TranslationsModule>().open(        // <your data folder>/lang
    this,
    mapOf(Locale.ENGLISH to mapOf("welcome" to "<green>Welcome {name}")),
)
val text = requireModule<TextModule>()

// In the player's client language; the console gets the default one.
text.send(player, text.translate(translations, player, "welcome", mapOf("name" to player.username)))

text.parse("<gray>Hi <name>", mapOf("name" to input))
text.actionBar(player, component)
text.title(player, title, subtitle, fadeIn = 500.milliseconds, stay = 3.seconds, fadeOut = 1.seconds)

val bar = text.bossBar(this, player, component, progress = 1f)
bar.text = text.parse("<red>Hurry up")
bar.progress = 0.5f
bar.hide()
```

- **Placeholder values are never interpreted**: a `<click:run_command:...>` typed by a player is
  shown as text. Pass values as placeholders, never concatenate them into the text.
- `parse` takes `<name>` placeholders (lowercase names). Translations write `{name}`, which
  `translate` hands to MiniMessage for you. `{name}` is not replaced inside tag arguments such as
  `<click:run_command:...>`.
- `translations.locale(source)` is the client language, or the default one.
- Boss bars stay until `hide()` or until the proxy shuts down (it has no plugin disable event). A bar
  shown to one player is also removed when they disconnect; one shown to a composite audience, such
  as the whole proxy, is not.

---

## 🔘 `ChatModule`

A dialog that lives in the chat: a message with buttons that run your code when clicked.

```kotlin
requireModule<ChatModule>().send(
    this, player, Component.text("Delete your home?"),
    listOf(
        ChatButton(Component.text("[Yes]")) { deleteHome(it) },
        ChatButton(Component.text("[No]")) { },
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

messaging.listen(this, "sync") { source, data -> }
messaging.send(this, player, "sync", "hello".toByteArray())          // to the player's server
messaging.sendToServer(this, server, "sync", "hello".toByteArray())  // false if it is empty
```

- Channels are `<plugin id>:<name>`, all on `simplecoreapi:main`. Pass a full `plugin:name` when the
  other side is called differently.
- **A connected player has to carry the message**: an empty server cannot be reached.
- Up to about 32 KiB towards a server.
- **Security:** SimpleCoreAPI consumes the channel from startup, even if the module is never
  requested. Nothing on it is forwarded, and only messages from servers reach listeners.

---

## 🔨 Build

```bash
./gradlew :velocity:build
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
