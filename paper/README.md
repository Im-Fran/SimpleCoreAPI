<div align="center">

# 📄 SimpleCoreAPI — Paper

**Paper bootstrap and modules for SimpleCoreAPI, including runtime command registration and Brigadier access.**

[![License](https://img.shields.io/badge/license-GPL--3.0-blue)](../LICENSE)
[![CI](https://img.shields.io/github/actions/workflow/status/Im-Fran/SimpleCoreAPI/ci.yml?label=CI)](https://github.com/Im-Fran/SimpleCoreAPI/actions/workflows/ci.yml)
[![Paper](https://img.shields.io/badge/paper-26.3-blue)](https://papermc.io)

</div>

---

## 📖 Overview

`paper` is published as **`simplecoreapi-paper`**. It depends on `core` through `api`, so
the module registry, `FilesModule`, `CompressionModule` and `NetworkingModule` all come along (see
[`core`](../core)). The Paper API itself is `compileOnly`, because the server provides it.

It adds:

- **`PaperBootstrap`**: the `JavaPlugin` that `paper-plugin.yml` points to in the universal jar.
- **`CommandModule`**: registers commands at runtime, plus direct Brigadier access.
- **`TasksModule`**: delayed, repeating, asynchronous, region and entity tasks.
- **`FilesModule` extensions**: `yaml(plugin, ...)` and `json(plugin, ...)`.

> **Folia is not supported yet.** The modules are written for Folia's threading rules, but the
> descriptor does not declare `folia-supported: true`: that will only happen after testing on a real
> Folia server.

---

## 📦 Installation

```kotlin
dependencies {
    compileOnly("cl.franciscosolis:simplecoreapi-paper:0.3.0")
}
```

Use `compileOnly`: SimpleCoreAPI is already installed on the server as a plugin. Then declare it in
your `paper-plugin.yml`:

```yaml
dependencies:
  server:
    SimpleCoreAPI:
      load: BEFORE
      required: true
      join-classpath: true
```

`join-classpath: true` gives your plugin access to SimpleCoreAPI's classes, including
`kotlin-stdlib`.

---

## 🚀 `PaperBootstrap`

| Phase | What it does |
|---|---|
| `onEnable` | `SimpleCoreAPI.init(Platform.PAPER, logger, dataFolder)`, listens to `PluginDisableEvent` and installs the Brigadier `COMMANDS` lifecycle hook |
| Another plugin disables | `ModuleManager.releaseOwner(plugin)` |
| `onDisable` | `ModuleManager.disableAll()`, then `SimpleCoreAPI.reset()` |

It loads no modules. It installs the Brigadier hook at startup because Paper only accepts lifecycle
handlers while the owning plugin is enabling, and `CommandModule` is usually requested later. The
hook itself instantiates nothing.

`PaperBootstrap.instance` gives access to the plugin instance once the server has enabled it.

---

## 📄 Plugin files

```kotlin
import cl.franciscosolis.simplecoreapi.paper.modules.files.json
import cl.franciscosolis.simplecoreapi.paper.modules.files.yaml

val files = requireModule<FilesModule>()
val config = files.yaml(this, "config.yml", mapOf("locale" to "en"))   // in your data folder
val data = files.json(this, "data.json")
```

See [`core`](../core) for everything `FilesModule` does.

---

## ⌨️ `CommandModule`

### Simple commands: any time

Same signature as on Spigot and BungeeCord. The command goes into the server's `CommandMap` under
your plugin's name as fallback prefix (`myplugin:login`), and you don't need to declare it in your
descriptor.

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
    sender.sendPlainMessage("Usage: /login <password>")
}

commands.unregisterCommand(this, "login")
commands.commands   // names registered through registerCommand
```

- Registering a name again from the same plugin replaces the command. A name another plugin holds
  is not taken from it: yours stays reachable as `<plugin>:<name>`.
- When a plugin is disabled, its commands (simple and Brigadier) are removed.
- After each register or unregister, online players get their command list refreshed
  (`updateCommands()`), so tab completion stays accurate.
- Unregistering really removes the entry from `knownCommands`, so the old command is no longer
  dispatched.

### Brigadier: during `onEnable`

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

The commands are attributed to the plugin you pass, namespace included.

The builder runs again on every `COMMANDS` event, so these commands survive datapack reloads. Paper
fires that event after plugins are enabled, so **call `registerBrigadier` from your plugin's
`onEnable`**. If you register later, the command won't appear until the next datapack reload. For
commands registered late, use `registerCommand`.

On shutdown, the module unregisters every command it added and clears the Brigadier builders.

### Command trees (Brigadier)

Subcommands, typed arguments, choices, per-node permissions and filtered suggestions. The same
helpers work on every platform; only the source type changes.

```kotlin
import cl.franciscosolis.simplecoreapi.modules.command.*
import cl.franciscosolis.simplecoreapi.paper.modules.command.*

val home = command<CommandSourceStack>("home") {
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
        argument("target", ArgumentTypes.player()) {
            runs { ctx ->
                val target = ctx.getArgument("target", PlayerSelectorArgumentResolver::class.java)
                teleport(target.resolve(ctx.source).first())
            }
        }
    }
    choice(listOf("list", "clear")) { option -> runs { run(option) } }
}

requireModule<CommandModule>().register(this, home, aliases = listOf("h"))
```

Registered natively: call `register` from `onEnable`. For players, entities and other Minecraft values
use Paper's `ArgumentTypes`, which bring native selectors.

---

## ⏱ `TasksModule`

```kotlin
val tasks = requireModule<TasksModule>()

tasks.run(this) { }                               // next tick
tasks.runLater(this, 5.seconds) { }
val timer = tasks.runTimer(this, 1.minutes) { }   // first run after one period, or pass `delay`
timer.cancel()

tasks.runAsync(this) { }
tasks.runAsyncLater(this, 5.seconds) { }
tasks.runAsyncTimer(this, 1.minutes, delay = 0.seconds) { }

// Folia: the thread that owns a block or an entity. Both take `delay` and `period`.
tasks.runAt(this, location) { location.block.type = Material.STONE }
tasks.runFor(this, player, delay = 2.seconds, retired = { /* they left */ }) { player.heal(2.0) }
```

- `run`, `runLater` and `runTimer` use the global region scheduler (the main thread on Paper), the
  `Async` ones the async scheduler.
- Tick based durations are rounded up to whole ticks (50 ms), with a minimum of one. Negative delays
  and periods of zero are rejected.
- A removed entity cannot run tasks: `runFor` then calls `retired` instead. If it was already
  removed, `retired` runs immediately on the calling thread and `runFor` returns `null`.
- The server cancels a plugin's tasks when it is disabled.

---

## 💬 Translations and `TextModule`

Texts use **MiniMessage** (`<red>`, `<#12abef>`, `<hover:...>`). Spigot and BungeeCord use `&` codes
instead: a text written for one syntax does not work in the other.

```kotlin
import cl.franciscosolis.simplecoreapi.paper.modules.translations.open

val translations = requireModule<TranslationsModule>().open(        // <your data folder>/lang
    this,
    mapOf(Locale.ENGLISH to mapOf("welcome" to "<green>Welcome {name}")),
)
val text = requireModule<TextModule>()

// In the player's client language; the console gets the default one.
text.send(player, text.translate(translations, player, "welcome", mapOf("name" to player.name)))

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
- `translations.locale(viewer)` is the client language, or the default one.
- Boss bars stay until `hide()` or until their plugin is disabled. A bar shown to one player is also
  removed when they leave; one shown to a composite audience, such as the whole server, is not.

---

## 🎒 Items

```kotlin
import cl.franciscosolis.simplecoreapi.paper.modules.item.item

val sword = item(Material.DIAMOND_SWORD, amount = 1) {
    name(Component.text("Excalibur", NamedTextColor.AQUA))
    lore(Component.text("A sharp one"))
    enchant(Enchantment.SHARPNESS, 5)
    flags(ItemFlag.HIDE_ENCHANTS)
    glow()
    meta.isUnbreakable = true   // anything else, straight on the ItemMeta
}
```

A plain function, not a module. Names and lore are not italic unless the component says so.

---

## 🗃 `MenuModule`

```kotlin
val menu = requireModule<MenuModule>().create(this, Component.text("Kits"), rows = 3)

menu.set(13, item(Material.BREAD)) { click -> menu.close(click.player) }
menu.filler = item(Material.GRAY_STAINED_GLASS_PANE)
menu.paginate(buttons, previousItem = item(Material.ARROW), nextItem = item(Material.ARROW))
menu.open(player)
```

- 1 to 6 rows. Changing a button redraws it for whoever is looking; `refresh()` redraws everything.
  Nothing is polled.
- Every click and drag is cancelled while a menu is open, on either inventory, so items cannot be
  taken, added or duplicated. Actions only run for clicks on the menu itself.
- A failing action is logged under the name of the owner plugin.
- `open` and `close` happen on the next tick, so they are safe to call from a button. Use
  `menu.close(player)` there rather than `player.closeInventory()`.
- The content and page of a menu are shared by its viewers. Create one per player when they differ.
- Menus close when their plugin is disabled or the player leaves.
- `tabs` adds category tabs on the first row. Past 7 they scroll, with a head on each end, named as
  the page items given to it.

`ViewsModule.pickMaterial` asks a player for a material, with the categories of the creative inventory, and
`Heads` holds ready made button heads:

```kotlin
val views = requireModule<ViewsModule>()
views.pickMaterial(this, player, Component.text("Food"), setOf(MaterialCategory.FOOD_AND_DRINKS)) { material -> }
item(Material.PLAYER_HEAD) { texture(Heads.BACKWARD) }
```

The arrows move 1 page on a click, 5 on a right click, 10 on a shift right click, and go to the first or
last page with Q. Q on the search button clears the search. The title shows the search and the page.

A material newer than the generated list only shows under "All": a picker limited to some categories
does not offer it until the list is regenerated.

---

## 🧍 `NpcModule`

Lobby NPCs: fake players made of packets, so clients and their mods (WAILA, Jade) take them for real
players. The server has no entity for them.

```kotlin
val npcs = requireModule<NpcModule>()
val npc = npcs.create(this, location, name = "Guide", skin = Skin(value, signature))

npc.lookAtViewers = true
npc.onClick { click -> click.player.sendMessage("Hello") }   // click.isAttack
npc.walk(listOf(a, b, c), speed = 4.3, loop = true)          // blocks per second
npc.stop()
npc.swing()
npc.sneaking = true
npc.teleport(elsewhere)
npc.remove()

Skin.of("Notch").thenAccept { skin -> }                      // off the main thread, null if unknown
```

- **Paper 26.3 only**: the packets are tied to the Minecraft version, and `requireModule` fails on
  any other one. Call everything from the main thread.
- A name has 1 to 16 characters; `nameVisible = false` hides it above the head. NPCs never show in
  the player list nor in `Bukkit.getOnlinePlayers()`.
- Each player sees an NPC while its chunk is sent to them.
- Walking is straight lines between points: no pathfinding, gravity or collisions. NPCs do not push
  players: each one is in a team that only exists on the client, so a scoreboard team that has the
  same name as an entry is overridden for who sees the NPC.
- NPCs are removed when their plugin is disabled or their world is unloaded. They are not saved.

---

## 💬 `DialogModule`

Native client dialogs, built on Paper's **experimental** Dialog API.

```kotlin
val dialogs = requireModule<DialogModule>()

dialogs.notice(this, player, Component.text("Welcome"), Component.text("Have fun"))

dialogs.confirm(this, player, Component.text("Delete home?"), Component.text("It cannot be undone")) { yes ->
    if (yes) deleteHome(player)
}

val fields = listOf(
    FormField.Text("name", Component.text("Name"), maxLength = 16),
    FormField.Toggle("public", Component.text("Public")),
    FormField.Range("radius", Component.text("Radius"), min = 1f, max = 50f, step = 1f),
    FormField.Option(
        "color",
        Component.text("Color"),
        listOf(FormField.Choice("red", Component.text("Red")), FormField.Choice("blue", Component.text("Blue"))),
    ),
)
dialogs.form(this, player, Component.text("New home"), fields) { values ->
    createHome(player, values.text("name"), values.toggle("public"), values.number("radius"), values.text("color"))
}
```

- Answers are bound to the player the dialog was shown to, count once and expire (`timeout`, five
  minutes by default). Missing, mistyped, too long or out of range values drop the whole answer.
- Callbacks run on the player's thread. They are dropped when the player leaves or the plugin is
  disabled. Closing a form with Escape triggers no callback by itself.
- In a confirmation, **Escape counts as the no button** (`false`): do not hang anything destructive
  on `false`.
- Only the latest dialog shown to a player can be answered. A form replaced by a newer one is
  forgotten: none of its callbacks run.

### Forms that cannot be dismissed

`form` also takes:

| Parameter | Default | Effect |
|---|---|---|
| `closeable` | `true` | `false`: Escape does not close the form. Without `onCancel` there is no cancel button either. |
| `onCancel` | `null` | Runs when the cancel button is pressed. |
| `onFailure` | `null` | Runs with `FormFailure.INVALID` or `FormFailure.EXPIRED`, to show the form again. |

Only one of the submit callback, `onCancel` and `onFailure` runs for each form shown.

```kotlin
fun askPassword(player: Player) {
    dialogs.form(
        this, player, Component.text("Log in"),
        listOf(FormField.Text("password", Component.text("Password"), maxLength = 64)),
        cancel = Component.text("Disconnect"),
        closeable = false,
        onCancel = { player.kick() },
        onFailure = { askPassword(player) },
    ) { values ->
        if (!checkPassword(player, values.text("password"))) askPassword(player)
    }
}
```

- "Cannot be dismissed" is about the player: **opening an inventory or showing another dialog still
  replaces it**, from your plugin or any other. Its timeout keeps running after an inventory, so
  `onFailure` still arrives; after a newer `form` or `confirm` it is forgotten.
- The client closes the form on submit. If you still need an answer (wrong password, invalid value,
  timeout), show it again: pass `onFailure` whenever `closeable` is `false`.
- With `closeable = true`, the client does not report Escape, so `onFailure` receives `EXPIRED` when
  the timeout passes.
- `notice` and `confirm` have no `closeable`: Escape there does the same as a button.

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
./gradlew :paper:build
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
