# Utilidades para plugins: plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Añadir cabezas, búsqueda en menús, PlaceholderAPI y hologramas a SimpleCoreAPI en Paper y Spigot.

**Architecture:** Lo que no toca Bukkit va en `core`, con sus pruebas. Cada plataforma repite la capa fina sobre su API, como ya hacen `item`, `Menu` y `DialogModule`.

**Tech Stack:** Kotlin, Gradle multiproyecto, Paper y Spigot API, MockBukkit, PlaceholderAPI 2.12.3 (`compileOnly`).

**Spec:** `docs/superpowers/specs/2026-12-27-plugin-utilities-design.md`

## Global Constraints

- Java 25, `explicitApi()`, KDoc en todo lo público, módulos perezosos.
- Sin romper la API publicada: solo se añaden miembros.
- Ninguna dependencia obligatoria nueva en el servidor.
- Lo que un plugin registra se libera en `onOwnerDisable`.
- Texto escrito por un jugador nunca se interpreta como formato.
- Rutas: `P` = `paper/src/main/kotlin/cl/franciscosolis/simplecoreapi/paper`, `S` = `spigot/src/main/kotlin/cl/franciscosolis/simplecoreapi/spigot`, `C` = `core/src/main/kotlin/cl/franciscosolis/simplecoreapi`. Pruebas en el `src/test` paralelo.
- Un PR hacia `dev` por utilidad: Task 1, Task 2, Task 3, y Tasks 4 y 5 juntas. Si se apilan, cada rama sale de la anterior.
- Commits Conventional Commits con gitmoji, como el historial (`feat(menu): ✨ ...`).
- MockBukkit marca como omitida (no fallida) la prueba que toca algo sin implementar: en cada ejecución, comprobar que no haya `SKIPPED` nuevos.

## Review Focus

- Texturas falsas (`textures.minecraft.net.evil.com`, `user@host`, Base64 roto, JSON sin `SKIN`): `IllegalArgumentException`. Task 1.
- Buscar estando en la página 3, o sin resultados: vuelve a la página 0 y no se rompe. Task 2.
- Un callback de placeholder que lanza: se registra y el placeholder queda sin resolver. Task 3.
- Usar un holograma ya eliminado: no hace nada y no reaparece al cargar el chunk. Task 4.
- Holograma creado en un chunk sin cargar: no lo fuerza; aparece cuando carga. Task 4.

---

### Task 1: Cabezas

**Files:**
- Create: `C/modules/item/SkinTextures.kt`
- Modify: `P/modules/item/Items.kt`, `S/modules/item/Items.kt`, `README.md`
- Test: `core/.../modules/SkinTexturesTest.kt`, `paper/.../paper/HeadItemTest.kt`

**Interfaces:**
- Consumes: `P/modules/npc/Skin` (`value`, `signature`).
- Produces (core): `public fun skinTextureUrl(value: String): java.net.URL` (URL o Base64 → `https://textures.minecraft.net/texture/<id>`); `public fun skinTextureValue(url: URL): String` (Base64 de `{"textures":{"SKIN":{"url":"..."}}}`).
- Produces (ambas, en `ItemBuilder`): `public fun owner(player: OfflinePlayer)`, `public fun texture(value: String)`; solo Paper: `public fun skin(skin: Skin)`.

- [ ] **Step 1: Pruebas que fallan**

```kotlin
private val url = "https://textures.minecraft.net/texture/abc123"

@Test fun `accepts a url and its base64 form, always as https`() {
    assertEquals(url, skinTextureUrl("http://textures.minecraft.net/texture/abc123").toString())
    assertEquals(url, skinTextureUrl(skinTextureValue(URI(url).toURL())).toString())
}

@Test fun `rejects anything else`() {
    val bad = listOf(
        "", "not base64!!", "https://textures.minecraft.net.evil.com/texture/abc123",
        "https://textures.minecraft.net@evil.com/texture/abc123", "https://textures.minecraft.net/other",
        Base64.getEncoder().encodeToString("""{"textures":{}}""".toByteArray()),
        Base64.getEncoder().encodeToString("[]".toByteArray()),
    )
    bad.forEach { assertFailsWith<IllegalArgumentException> { skinTextureUrl(it) } }
}
```

En `HeadItemTest` (MockBukkit): `owner(player)` deja `meta.owningPlayer` con su UUID; `texture(url)` deja en el perfil la propiedad `textures` igual a `skinTextureValue(url)`; dos `item` con la misma textura cumplen `isSimilar`; `skin(Skin("v", "s"))` deja valor y firma; `item(Material.STONE) { texture(url) }` lanza `IllegalArgumentException`.

- [ ] **Step 2:** `./gradlew :core:test :paper:test` → falla por símbolos inexistentes.
- [ ] **Step 3: Implementar.** El UUID del perfil es `UUID.nameUUIDFromBytes(textura)`, para que las cabezas iguales se apilen. Paper: `Bukkit.createProfile(uuid).setProperty(ProfileProperty("textures", ...))`. Spigot: `Bukkit.createPlayerProfile(uuid)`, `textures.skin = url`, `meta.ownerProfile`. Meta que no sea `SkullMeta` → `IllegalArgumentException`.
- [ ] **Step 4:** `./gradlew :core:test :paper:test :spigot:compileKotlin` → pasa.
- [ ] **Step 5:** Ejemplo en el README (sección Items) y commit `feat(item): ✨ player heads from a player or a skin texture`.

---

### Task 2: Búsqueda en menús

**Files:**
- Create: `C/modules/menu/MenuSearch.kt`
- Modify: `P/modules/menu/Menu.kt`, `S/modules/menu/Menu.kt`, `README.md`
- Test: `core/.../modules/MenuSearchTest.kt`, `paper/.../paper/MenuModuleTest.kt`

**Interfaces:**
- Consumes: `DialogModule.form(...)`, `FormField.Text`.
- Produces (core): `public fun matchesSearch(query: String, texts: List<String>): Boolean`.
- Produces: `public fun Menu.search(slot: Int, item: ItemStack, title: Component)` (`String` en Spigot); `internal fun filter(query: String)`.

- [ ] **Step 1: Pruebas que fallan**

```kotlin
@Test fun `matches any text ignoring case, and a blank query matches all`() {
    assertTrue(matchesSearch("SWORD", listOf("Excalibur", "diamond_sword")))
    assertFalse(matchesSearch("bow", listOf("Excalibur")))
    assertTrue(matchesSearch("  ", emptyList()))
}
```

En `MenuModuleTest`, con 3 filas y 40 botones `PAPER` llamados `item 0`..`item 39`:
- `page = 2; filter("item 3")` → `page == 0`, `pageCount == 1`, el slot 0 es `item 3` y el 1 es `item 30`.
- `filter("nada")` → `pageCount == 1`, slot 0 vacío, el botón de búsqueda sigue en su slot.
- `filter("")` → `pageCount == 3`.
- Filtrar y volver a llamar `paginate` conserva el filtro.
- Coincide también por lore y por `diamond_sword` en un ítem sin nombre.
- `search` en los slots `size - 9` o `size - 1` lanza `IllegalArgumentException`.

- [ ] **Step 2:** `./gradlew :core:test :paper:test` → falla.
- [ ] **Step 3: Implementar.** `paged` guarda todo; `buttonAt` y `pageCount` usan la lista filtrada. Textos de un ítem: nombre y lore en plano (Paper: `PlainTextComponentSerializer`; Spigot: `ChatColor.stripColor`) y `type.key.key`. El botón, en el siguiente tick, cierra el inventario y abre un formulario con un campo `query` (`initial` = filtro actual, `maxLength = 64`); al enviar: `filter(...)` y `open(player)`. KDoc: el filtro es compartido y cancelar deja el menú cerrado.
- [ ] **Step 4:** `./gradlew :core:test :paper:test :spigot:compileKotlin` → pasa.
- [ ] **Step 5:** README y commit `feat(menu): ✨ search through paginated menus`.

---

### Task 3: PlaceholderAPI

**Files:**
- Create: `C/modules/placeholder/PlaceholderRequests.kt`, `P/modules/placeholder/{PlaceholderModule,PapiBridge}.kt`, `S/modules/placeholder/{PlaceholderModule,PapiBridge}.kt`
- Modify: `gradle/libs.versions.toml`, `settings.gradle.kts` (repo `https://repo.extendedclip.com/releases/`), `paper/build.gradle.kts`, `spigot/build.gradle.kts`, `dist/src/main/resources/{paper-plugin.yml,plugin.yml}`, `README.md`
- Test: `core/.../modules/PlaceholderRequestsTest.kt`, `paper/.../paper/PlaceholderModuleTest.kt`

**Interfaces:**
- Produces (core): `public fun isPlaceholderIdentifier(identifier: String): Boolean` (`[a-z0-9-]+`); `public fun answerPlaceholder(logger: Logger, params: String, resolver: (String) -> String?): String?`.
- Produces (`PlaceholderModule`, ambas): `val isAvailable: Boolean`; `register(plugin: Plugin, identifier: String, resolver: (player: OfflinePlayer?, params: String) -> String?): Boolean`; `unregister(plugin: Plugin, identifier: String)`; `set(player: OfflinePlayer?, text: String): String`.

- [ ] **Step 1: Pruebas que fallan**

```kotlin
@Test fun `identifiers cannot hold the separator of PlaceholderAPI`() {
    assertTrue(isPlaceholderIdentifier("my-plugin2"))
    listOf("", "My", "my_plugin", "a%b", "a b").forEach { assertFalse(isPlaceholderIdentifier(it)) }
}

@Test fun `a resolver that throws leaves the placeholder unresolved`() {
    assertNull(answerPlaceholder(Logger.getAnonymousLogger(), "coins") { error("boom") })
    assertEquals("5", answerPlaceholder(Logger.getAnonymousLogger(), "coins") { "5" })
}
```

En `PlaceholderModuleTest`, sin PlaceholderAPI: `isAvailable == false`, `register(...) == false`, `set(player, "%x_y%") == "%x_y%"`, y un identificador inválido lanza `IllegalArgumentException`.

- [ ] **Step 2:** `./gradlew :core:test :paper:test` → falla.
- [ ] **Step 3: Implementar.** Solo `PapiBridge` importa clases de PlaceholderAPI, para que el módulo cargue sin él. `isAvailable` = `isPluginEnabled("PlaceholderAPI")`. La expansión devuelve `persist() = true`; identificador ya registrado → `false`. `onOwnerDisable` y `onDisable` la quitan. `compileOnly("me.clip:placeholderapi")` sin transitivas. `paper-plugin.yml`: `PlaceholderAPI` con `load: BEFORE`, `required: false`, `join-classpath: true`. `plugin.yml`: `softdepend: [PlaceholderAPI]`. KDoc de `set`: su resultado es un valor, nunca una plantilla de `TextModule`.
- [ ] **Step 4:** `./gradlew build` → pasa.
- [ ] **Step 5:** README y commit `feat(placeholder): ✨ PlaceholderModule for Paper and Spigot`.

---

### Task 4: Hologramas en Paper

**Files:**
- Create: `P/modules/hologram/{Hologram,HologramModule}.kt`
- Modify: `README.md`
- Test: `paper/.../paper/HologramModuleTest.kt`

**Interfaces:**
- Produces: `public sealed class Hologram` con `plugin: Plugin`, `location: Location` (copia), `isRemoved: Boolean`, `var visibleByDefault: Boolean = true`, `teleport(location: Location)`, `show(player: Player)`, `hide(player: Player)`, `remove()`; `TextHologram.text: Component`; `ItemHologram.item: ItemStack`.
- Produces: `HologramModule.text(plugin, location, text: Component): TextHologram`, `HologramModule.item(plugin, location, item: ItemStack): ItemHologram`.

- [ ] **Step 1: Pruebas que fallan** (MockBukkit). Una por comportamiento:
  - `text` crea un `TextDisplay` con ese texto, `isPersistent == false` y billboard `CENTER`; `item` crea un `ItemDisplay`.
  - Cambiar `text` e `item` actualiza la entidad; `teleport` la mueve.
  - `hide`/`show` cambian `player.canSee(entity)`; con `visibleByDefault = false`, solo lo ve quien recibió `show`.
  - Tras `EntitiesUnloadEvent` la entidad desaparece; tras `EntitiesLoadEvent` vuelve con el mismo texto y visibilidad.
  - Creado en un chunk sin cargar: no hay entidad ni se carga el chunk; aparece con el evento de carga.
  - Tras `remove()`: `isRemoved`, los setters, `teleport` y `show` no lanzan, y cargar el chunk no lo recrea.
  - Deshabilitar el plugin dueño lo elimina; `disableAll` elimina todos.
  - Al salir un jugador se olvida su `show`/`hide`.
  - `Location` sin mundo lanza `IllegalArgumentException`.
- [ ] **Step 2:** `./gradlew :paper:test` → falla.
- [ ] **Step 3: Implementar.** El módulo guarda los hologramas activos; la entidad puede ser `null`. Comprobar `world.isChunkLoaded(x, z)` antes de crear. Cambiar `visibleByDefault` recrea la entidad y reaplica las excepciones por jugador, porque `showEntity`/`hideEntity` son relativos a ese valor. `WorldUnloadEvent` elimina los de ese mundo. KDoc: solo hilo principal; Folia no soportado.
- [ ] **Step 4:** `./gradlew :paper:test` → pasa, sin `SKIPPED`.
- [ ] **Step 5:** Commit `feat(hologram): ✨ HologramModule for Paper`.

---

### Task 5: Hologramas en Spigot y prueba en servidor

**Files:**
- Create: `S/modules/hologram/{Hologram,HologramModule}.kt`
- Modify: `README.md`

**Interfaces:**
- Consumes: el comportamiento de Task 4.
- Produces: la misma API, con `TextHologram.text: String` (códigos `§` ya aplicados) y `HologramModule.text(plugin, location, text: String)`.

- [ ] **Step 1: Implementar** como en Task 4, con `setText`, `SpigotBootstrap.instance` y los mismos eventos. `spigot` no tiene MockBukkit: se verifica en el paso 3.
- [ ] **Step 2:** `./gradlew build` → pasa.
- [ ] **Step 3: Prueba en servidor** Paper y Spigot 26.3 (con un plugin de humo como el de `.claude/smoke` del checkout principal), con y sin PlaceholderAPI. Comprobar: las tres formas de cabeza; buscar en un menú; `%id_x%` resuelto y `/papi reload`; holograma visible, oculto por jugador, presente tras alejarse y volver, y ausente tras reiniciar sin recrearlo. Si no hay servidor disponible, decirlo en el PR en vez de darlo por probado.
- [ ] **Step 4:** README (sección nueva `HologramModule` — Paper y Spigot) y commit `feat(hologram): ✨ HologramModule for Spigot`.
