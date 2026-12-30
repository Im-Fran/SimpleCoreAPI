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
    compileOnly("cl.franciscosolis:simplecoreapi-spigot:0.3.0")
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

### Command trees (Brigadier)

Subcommands, typed arguments, choices, per-node permissions and filtered suggestions. The same
helpers work on every platform; only the source type changes.

```kotlin
import cl.franciscosolis.simplecoreapi.modules.command.*
import cl.franciscosolis.simplecoreapi.spigot.modules.command.*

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
        playersArgument("target") { runs { ctx -> teleport(ctx.players("target")) } }
    }
    choice(listOf("list", "clear")) { option -> runs { run(option) } }
}

requireModule<CommandModule>().register(this, home, aliases = listOf("h"))
```

Spigot has no Brigadier registration: SimpleCoreAPI parses and completes the tree on the server, and
answers a wrong input with the error and the usage. Selectors such as `@a` need the
`minecraft.command.selector` permission. Your build needs `com.mojang:brigadier`, which comes with
this artifact.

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

## 💬 Translations and `TextModule`

Texts use **`&` codes** (`&a`, `&l`, `&#12abef`) and `{name}` placeholders. There is no MiniMessage
here: Paper and Velocity use it, so a text written for one syntax does not work in the other.

```kotlin
import cl.franciscosolis.simplecoreapi.spigot.modules.translations.open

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

val bar = text.bossBar(this, player, component, progress = 1.0)
bar.text = text.parse("&cHurry up")
bar.progress = 0.5
bar.hide()
```

- **Placeholder values are never interpreted**: color codes in them are shown as text. Pass values
  as placeholders, never concatenate them into the text.
- URLs are shown as text, not turned into links.
- `translations.locale(sender)` is the client language, or the default one.
- Boss bars stay until `hide()`, until their plugin is disabled or until the player leaves. Call the module from the main\n  thread.

---

## 🎒 Items

```kotlin
import cl.franciscosolis.simplecoreapi.spigot.modules.item.item

val sword = item(Material.DIAMOND_SWORD) {
    name("§bExcalibur")
    lore("§7A sharp one")
    enchant(Enchantment.SHARPNESS, 5)
    glow()
    meta.isUnbreakable = true   // anything else, straight on the ItemMeta
}
```

A plain function, not a module. Texts are legacy strings with `§` color codes already applied.

---

## 🗃 `MenuModule`

Same shape as on [Paper](../paper), with `String` titles.

```kotlin
val menu = requireModule<MenuModule>().create(this, "Kits", rows = 3)
menu.set(13, item(Material.BREAD)) { click -> menu.close(click.player) }
menu.open(player)
```

Every click and drag is cancelled while a menu is open, actions only run for clicks on the menu
itself, and `open`/`close` happen on the next tick. `tabs` adds category tabs, which scroll past 7.

`ViewsModule.pickMaterial` asks a player for a material, with the categories of the creative inventory, and
`Heads` holds ready made button heads:

```kotlin
val views = requireModule<ViewsModule>()
views.pickMaterial(this, player, "Food", setOf(MaterialCategory.FOOD_AND_DRINKS)) { material -> }
item(Material.PLAYER_HEAD) { texture(Heads.BACKWARD) }
```

The arrows move 1 page on a click, 5 on a right click, 10 on a shift right click, and go to the first or
last page with Q. Q on the search button clears the search. The title shows the search and the page.

The category list comes from the Paper server's version: newer materials only show under "All", so a
picker limited to some categories does not offer them until the list is regenerated.

---

## 💬 `DialogModule`

Native client dialogs: `notice`, `confirm` and `form`, with the same shape and guarantees as on
[Paper](../paper). Texts are legacy strings; button labels default to the client's translations.

```kotlin
val dialogs = requireModule<DialogModule>()

dialogs.form(this, player, "New home", listOf(FormField.Text("name", "Name"))) { values ->
    createHome(player, values.text("name"))
}
```

`closeable = false`, `onCancel` and `onFailure` make forms the player cannot dismiss, exactly as
[on Paper](../paper#forms-that-cannot-be-dismissed). Opening an inventory or another dialog still
replaces them.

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
