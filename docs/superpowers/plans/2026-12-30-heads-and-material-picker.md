# Heads and Material Picker Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Reusable head textures and a material picker with the creative inventory's categories, on Paper and Spigot.

**Architecture:** `core` holds the head textures, the category enum and a resource generated from the vanilla creative tabs. `Menu.tabs` learns to scroll, and `ViewsModule.pickMaterial` gets an overload that builds one tab per category.

**Tech Stack:** Kotlin 2.5, Paper 26.3, Spigot 26.4, paperweight, MockBukkit.

**Spec:** `docs/superpowers/specs/2026-12-30-heads-and-material-picker-design.md`

## Global Constraints

- `explicitApi()` is on: declare visibility and return types, with KDoc in English.
- `core` has no Minecraft dependencies; no new dependencies anywhere.
- Published API only gains members: no changed signatures, no new parameters on existing functions or constructors.
- Paper and Spigot behave the same. Every change in a Paper module has its Spigot twin.
- Conventional Commits in English with gitmoji, as in `git log`; signed; branch `im-fran/feat/material-picker`.
- Leave `docs/superpowers/specs/2026-12-29-remote-translations-design.md` untracked.

## Review Focus

- A `filter` that rejects everything: an empty menu without tabs, no exception (Task 4).
- A material newer than the generated list: still under "All" when every category is asked for (Task 4).
- A search that empties the selected tab, then switching tabs: the search stays and the page is 0 (Task 4).
- Choosing a tab after scrolling: the clicked one is selected, not the one that had that slot before (Task 3).
- The generated list missing from the jar: fails naming the resource, not with an empty picker (Task 1).

---

### Task 1: Categories and their generated list

**Files:**
- Create: `core/src/main/kotlin/cl/franciscosolis/simplecoreapi/modules/item/MaterialCategory.kt`
- Create: `core/src/main/resources/simplecoreapi/creative-tabs.properties` (generated, committed)
- Create: `paper/src/generator/kotlin/CreativeTabsGenerator.kt`
- Modify: `paper/build.gradle.kts`
- Test: `core/src/test/kotlin/cl/franciscosolis/simplecoreapi/modules/MaterialCategoryTest.kt`, `paper/src/test/kotlin/cl/franciscosolis/simplecoreapi/paper/MaterialCategoryListTest.kt`

**Interfaces — Produces:**
```kotlin
public enum class MaterialCategory(public val label: String, public val icon: String) {
    // label / icon (material key), in creative order:
    // BUILDING_BLOCKS "Building Blocks"/bricks, COLORED_BLOCKS "Colored Blocks"/cyan_wool,
    // NATURAL_BLOCKS "Natural Blocks"/grass_block, FUNCTIONAL_BLOCKS "Functional Blocks"/oak_sign,
    // REDSTONE_BLOCKS "Redstone Blocks"/redstone, TOOLS_AND_UTILITIES "Tools & Utilities"/diamond_pickaxe,
    // COMBAT "Combat"/netherite_sword, FOOD_AND_DRINKS "Food & Drinks"/golden_apple,
    // INGREDIENTS "Ingredients"/iron_ingot, SPAWN_EGGS "Spawn Eggs"/pig_spawn_egg
    /** Material keys without namespace, in the order of the creative tab. */
    public val materials: Set<String>
}
```
Resource format: one line per constant, `FOOD_AND_DRINKS=apple,golden_apple,…`, keys without repeats.

- [ ] **Step 1: Failing tests**

```kotlin
@Test fun `every category lists its materials`() {
    MaterialCategory.entries.forEach { assertTrue(it.materials.isNotEmpty(), it.name) }
    assertTrue("apple" in MaterialCategory.FOOD_AND_DRINKS.materials)
    assertTrue("goat_horn" in MaterialCategory.TOOLS_AND_UTILITIES.materials)
    MaterialCategory.entries.forEach { assertTrue(it.icon in it.materials || Material.matchMaterial(it.icon) != null) }
}
```
(In `core`, drop the last line; it goes in the Paper test together with:)
```kotlin
@Test fun `the list only names materials of the API`() {
    val unknown = MaterialCategory.entries.flatMap { it.materials }.filter { Material.matchMaterial(it) == null }
    assertEquals(emptyList(), unknown)
}
```
- [ ] **Step 2:** `./gradlew :core:test :paper:test` → FAIL, `MaterialCategory` unresolved.
- [ ] **Step 3: Generator.** Source set `generator` in `paper` whose classpath is `main`'s compile classpath (where paperweight puts the server), and a `JavaExec` task `generateCreativeTabs` that writes the resource in `core`. It bootstraps vanilla (`SharedConstants.tryDetectVersion()`, `Bootstrap.bootStrap()`), rebuilds the tabs with `CreativeModeTabs.tryRebuildTabContents(FeatureFlags.DEFAULT_FLAGS, false, VanillaRegistries.createLookup())` and writes, per tab key in `CreativeModeTabs`, the distinct `BuiltInRegistries.ITEM.getKey(stack.item).path` of `displayItems`. If 26.3 needs extra bootstrapping (item components or tags), add it in the generator; never edit the output by hand.
- [ ] **Step 4:** `./gradlew :paper:generateCreativeTabs` → 10 lines in the resource.
- [ ] **Step 5:** Implement the enum: load the resource once (`by lazy`), `error("Missing resource: simplecoreapi/creative-tabs.properties")` if absent.
- [ ] **Step 6:** `./gradlew :core:test :paper:test` → PASS.
- [ ] **Step 7:** Commit `feat(item): ✨ creative inventory categories`.

### Task 2: Heads

**Files:**
- Create: `core/src/main/kotlin/cl/franciscosolis/simplecoreapi/modules/item/Heads.kt`
- Test: `core/src/test/kotlin/cl/franciscosolis/simplecoreapi/modules/HeadsTest.kt`

**Interfaces — Produces:** `public object Heads` with `const val` Base64 strings `BACKWARD, FORWARD, UP, DOWN, SEARCH, CLOSE, CONFIRM, PLUS, MINUS`, and `public val all: List<String>`.

- [ ] **Step 1: Failing test**

```kotlin
@Test fun `every head is a different Minecraft skin`() {
    assertEquals(9, Heads.all.toSet().size)
    Heads.all.forEach { skinTextureUrl(it) }
    assertEquals(
        "https://textures.minecraft.net/texture/8652e2b936ca8026bd28651d7c9f2819d2e923697734d18dfdb13550f8fdad5f",
        skinTextureUrl(Heads.BACKWARD).toString(),
    )
}
```
- [ ] **Step 2:** `./gradlew :core:test` → FAIL, `Heads` unresolved.
- [ ] **Step 3:** Find the "Oak Wood" set on minecraft-heads.com. `BACKWARD` is `eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvODY1MmUyYjkzNmNhODAyNmJkMjg2NTFkN2M5ZjI4MTlkMmU5MjM2OTc3MzRkMThkZmRiMTM1NTBmOGZkYWQ1ZiJ9fX0=`. Look at each skin in the browser before saving it. If a value cannot be obtained, ask Fran; never make one up.
- [ ] **Step 4:** `./gradlew :core:test` → PASS.
- [ ] **Step 5:** Commit `feat(item): ✨ reusable heads for menu buttons`.

### Task 3: Scrolling tabs

**Files:**
- Modify: `paper/.../modules/menu/Menu.kt` and `spigot/.../modules/menu/Menu.kt` (`tabs`, `drawTabs`, `select`, `TAB_SLOTS`)
- Test: `paper/src/test/kotlin/cl/franciscosolis/simplecoreapi/paper/MenuModuleTest.kt`

**Interfaces — Produces:** `Menu.tabs(...)` with the same signature accepts any non-empty list. From 8 tabs on, slots 1..7 show a window of 7, slot 0 (`Heads.BACKWARD`) and 8 (`Heads.FORWARD`) move it by one and only show when there is somewhere to go; each takes the display name of `previousItem` / `nextItem`.

- [ ] **Step 1: Failing test** — 9 tabs, tab `i` with one `PAPER` button named `"tab $i"`, using the file's `named` and click helpers:
```kotlin
assertNull(menu.inventory.getItem(0)); assertEquals(Material.PLAYER_HEAD, menu.inventory.getItem(8)?.type)
click(menu, 8); click(menu, 8)          // window 2..8
assertNull(menu.inventory.getItem(8)); assertEquals(Material.PLAYER_HEAD, menu.inventory.getItem(0)?.type)
click(menu, 7)                          // last tab
assertEquals("tab 8", menu.named(9))
```
Keep the existing test that rejects an empty list; replace any that rejects 8 tabs. With 7 tabs, slots 0 and 8 stay as today.
- [ ] **Step 2:** `./gradlew :paper:test --tests '*MenuModuleTest'` → FAIL, "There are 1 to 7 tabs, not 9".
- [ ] **Step 3:** Implement with a `tabOffset` field, reset by `tabs`; update the KDoc. Copy to Spigot.
- [ ] **Step 4:** `./gradlew :paper:test :spigot:test` → PASS.
- [ ] **Step 5:** Commit `feat(menu): ✨ scroll tabs beyond seven`.

### Task 4: The picker, and heads in the views

**Files:**
- Modify: `paper/.../modules/views/ViewsModule.kt`, `spigot/.../modules/views/ViewsModule.kt`
- Modify: `README.md`, `paper/README.md`, `spigot/README.md` (views, tabs, `Heads`, `generateCreativeTabs` on version bumps)
- Test: `paper/src/test/kotlin/cl/franciscosolis/simplecoreapi/paper/ViewsModuleTest.kt`

**Interfaces — Consumes:** Tasks 1–3. **Produces** (Spigot: `title: String`):
```kotlin
public fun pickMaterial(
    plugin: Plugin, player: Player, title: Component,
    categories: Set<MaterialCategory>,
    filter: (Material) -> Boolean = { true },
    labels: ViewLabels = ViewLabels(),
    categoryName: (MaterialCategory) -> String = { it.label },
    allName: String = "All",
    callback: (Material) -> Unit,
): Menu
```
The old overload delegates with `MaterialCategory.entries.toSet()`.

Rules: `require(categories.isNotEmpty())`. "All" keeps `Material.entries` order; with a subset of categories it only has their union, with all of them also the unlisted materials. Category tabs keep the creative order, in enum order, without the empty ones. No tabs when `categories.size == 1` (paginate that category) or when no material passes. Tab icons are named with `categoryName` / `allName`; "All" uses `COMPASS`. In `pick`, previous, next and search become `Heads.BACKWARD`, `FORWARD`, `SEARCH`.

- [ ] **Step 1: Failing tests** (items are at slots 9..44 when there are tabs):
  - `one category has no tabs`: `setOf(FOOD_AND_DRINKS)` → slot 0 holds a food; click 0 → callback gets that material.
  - `several categories open on All`: `setOf(COMBAT, FOOD_AND_DRINKS)`, filter `{ it == APPLE || it == IRON_SWORD || it == STONE }` → slots 9, 10 are the apple and sword, slot 11 is null.
  - `every category also offers unlisted materials`: pick a `Material` that is an item and in no category (e.g. `COMMAND_BLOCK`), filter to it → it is at slot 9 of "All".
  - `a filter that rejects all opens an empty menu`: filter `{ false }` → slots 0..44 are null.
  - `the search survives a tab change`: `menu.filter("apple")`, click the Combat tab → no item in 9..44, `menu.page == 0`.
  - `no category is rejected`: `assertFailsWith<IllegalArgumentException>`.
- [ ] **Step 2:** `./gradlew :paper:test --tests '*ViewsModuleTest'` → FAIL, no such overload.
- [ ] **Step 3:** Implement in Paper, then Spigot; update the READMEs. `filter(text)` is `internal`: the test lives in the same module.
- [ ] **Step 4:** `./gradlew build` → PASS.
- [ ] **Step 5:** Commit `feat(views): ✨ creative categories in the material picker`.

### Task 5: Check in a real client

- [ ] Start a Paper server with the jar of `./gradlew :dist:shadowJar` and the example plugin, open the picker, and look at heads, tab arrows, search and a pick. Same on Spigot. Whatever could not be checked goes in the PR description.
