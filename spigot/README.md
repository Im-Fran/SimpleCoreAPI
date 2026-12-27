<div align="center">

# 🚰 SimpleCoreAPI — Spigot

**Spigot bootstrap and modules for SimpleCoreAPI, including runtime command registration without touching `plugin.yml`.**

[![License](https://img.shields.io/badge/license-GPL--3.0-blue)](../LICENSE)
[![CI](https://img.shields.io/github/actions/workflow/status/Im-Fran/SimpleCoreAPI/ci.yml?label=CI)](https://github.com/Im-Fran/SimpleCoreAPI/actions/workflows/ci.yml)
[![Spigot](https://img.shields.io/badge/spigot-26.3-orange)](https://www.spigotmc.org)

</div>

---

## 📖 Overview

`spigot` is published as **`simplecoreapi-spigot`**. It depends on `core` through `api`, so
the module registry, `FilesModule`, `CompressionModule` and `NetworkingModule` all come along (see
[`core`](../core)). The Spigot API itself is `compileOnly`, because the server provides it.

It adds:

- **`SpigotBootstrap`**: the `JavaPlugin` that `plugin.yml` points to in the universal jar.
- **`CommandModule`**: registers commands at runtime.
- **`TasksModule`**: delayed, repeating and asynchronous tasks.
- **`FilesModule` extensions**: `yaml(plugin, ...)` and `json(plugin, ...)`.

---

## 📦 Installation

```kotlin
dependencies {
    compileOnly("cl.franciscosolis:simplecoreapi-spigot:0.1.0")
}
```

Use `compileOnly`: SimpleCoreAPI is already installed on the server as a plugin. Then declare it in
your `plugin.yml`:

```yaml
depend: [ SimpleCoreAPI ]
```

---

## 🚀 `SpigotBootstrap`

| Phase | What it does |
|---|---|
| `onEnable` | `SimpleCoreAPI.init(Platform.SPIGOT, logger, dataFolder)` and listens to `PluginDisableEvent` |
| Another plugin disables | `ModuleManager.releaseOwner(plugin)` |
| `onDisable` | `ModuleManager.disableAll()`, then `SimpleCoreAPI.reset()` |

It loads no modules: each one is created the first time a plugin requests it.
`SpigotBootstrap.instance` gives access to the plugin instance once the server has enabled it.

---

## 📄 Plugin files

```kotlin
import cl.franciscosolis.simplecoreapi.spigot.modules.files.json
import cl.franciscosolis.simplecoreapi.spigot.modules.files.yaml

val files = requireModule<FilesModule>()
val config = files.yaml(this, "config.yml", mapOf("locale" to "en"))   // in your data folder
val data = files.json(this, "data.json")
```

See [`core`](../core) for everything `FilesModule` does.

---

## ⌨️ `CommandModule`

Registers commands at any time, including long after startup, without declaring them in your
`plugin.yml`. Same signature as on Paper and BungeeCord.

```kotlin
val commands = requireModule<CommandModule>()

commands.registerCommand(
    plugin = this,
    name = "login",
    aliases = listOf("l"),
    permission = "simpleauth.login",   // checked by Bukkit before the executor runs
    description = "Log in",
    usage = "/login <password>",
    tabCompleter = { sender, args -> listOf("help") },
) { sender, args ->
    sender.sendMessage("Usage: /login <password>")
}

commands.unregisterCommand(this, "login")
commands.commands   // names registered by this module
```

- Commands go into the server's `CommandMap` under your plugin's name as fallback prefix
  (`myplugin:login`).
- Registering a name again from the same plugin replaces the command. A name another plugin holds
  is not taken from it: yours stays reachable as `<plugin>:<name>`.
- When a plugin is disabled, its commands are removed.
- After each change, online players get their command list refreshed (`updateCommands()`).
- On shutdown, the module unregisters every command it added.

### How it reaches the `CommandMap`

Spigot doesn't expose the `CommandMap` in its API, so the module uses reflection twice:
`CraftServer#getCommandMap()`, which is public on every version, and the protected
`SimpleCommandMap.knownCommands` field. Removing the entry from that field is what really frees the
command name once it's unregistered. If the field can't be accessed, unregistering still works
through `Command#unregister`, but the name stays taken.

---

## ⏱ `TasksModule`

```kotlin
val tasks = requireModule<TasksModule>()

tasks.run(this) { }                               // next tick, main thread
tasks.runLater(this, 5.seconds) { }
val timer = tasks.runTimer(this, 1.minutes) { }   // first run after one period, or pass `delay`
timer.cancel()

tasks.runAsync(this) { }
tasks.runAsyncLater(this, 5.seconds) { }
tasks.runAsyncTimer(this, 1.minutes, delay = 0.seconds) { }
```

Durations are rounded up to whole ticks (50 ms), with a minimum of one. Negative delays and periods
of zero are rejected. The server cancels a plugin's tasks when it is disabled.

---

## 📡 `MessagingModule`

Messages between this server and its proxy, which also needs SimpleCoreAPI.

```kotlin
val messaging = requireModule<MessagingModule>()

messaging.listen(this, "sync") { player, data -> }
messaging.send(this, player, "sync", "hello".toByteArray())   // false if no proxy is listening
messaging.unlisten(this, "sync")
```

- Everything travels on `simplecoreapi:main` inside an envelope naming the logical channel
  `<plugin>:<name>`. Pass a full `plugin:name` when the other side is called differently.
- **A connected player has to carry the message.** Right after a join `send` may still return
  `false`: wait for `PlayerRegisterChannelEvent` if you need to send immediately.
- Up to about 1 MiB towards the proxy. Call it from the player's region on Folia.
- **Trust:** the server cannot tell the proxy from a modified client. Incoming data is only
  trustworthy behind a proxy running SimpleCoreAPI, with the server unreachable from elsewhere.
- Request the module in `onEnable`: earlier messages are lost.

---

## 🔨 Build

```bash
./gradlew :spigot:build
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
