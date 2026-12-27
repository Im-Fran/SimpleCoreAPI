# Color, animación y vistas en los menús: plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans. Steps use checkbox (`- [ ]`) syntax.

**Goal:** Menús con color, animación y vistas listas en Paper y Spigot.

**Architecture:** Colores, ventanas y sumas en `core`; cada plataforma pinta y repite la capa fina de menú. La animación es una tarea por espectador que se cancela sola y calcula el paso con un reloj del menú.

**Tech Stack:** Kotlin, Adventure/MiniMessage (Paper), API de Spigot, MockBukkit.

**Spec:** `docs/superpowers/specs/2026-12-27-menu-visuals-design.md`

## Global Constraints

- Paper y Spigot iguales; `explicitApi()`; KDoc público; solo se añaden miembros.
- Texto de jugador nunca se interpreta. Nada de tareas tras cerrar el menú o deshabilitar el plugin.
- Cada tarea: prueba que falla, implementación, `./gradlew build` sin fallos ni omitidas, commit.

## Review Focus

- Dos clics antes de que la vista se cierre: el callback corre una sola vez.
- `render` que lanza: se registra una vez y el resto del menú sigue.
- `<gradient>` o `&c` dentro de un valor de placeholder: queda literal.
- Buscar o paginar con pestañas: opera sobre la pestaña activa y no tapa la fila de pestañas.
- Texto vacío o de un solo carácter en degradado y efectos: no lanza.

### Task 1: Texto con color y efectos

**Files:** `core/.../modules/text/TextColors.kt`; `{paper,spigot}/.../modules/text/TextEffects.kt`; `paper/.../modules/item/Items.kt`.

**Interfaces (core):** `gradientColors(length: Int, colors: List<Int>): List<Int>`, `waveColors(length, step: Long, colors)`, `fadeColor(step: Long, colors): Int`, `<T> scrollWindow(lines: List<T>, height: Int, step: Long): List<T>`, `colored(template: String, placeholders: Map<String, String> = emptyMap()): String`, `hexCode(rgb: Int): String`.
`TextEffects.wave/fade(text: String, step: Long, vararg colors)` (`TextColor`→`Component`; `ChatColor`→`String`), `TextEffects.scroll(lines, height, step)`. Paper: `ItemBuilder.name(String)`, `lore(vararg String)` con MiniMessage.

- [ ] Pruebas: extremos del degradado son el primer y último color; `length` 0 y 1; la ola se desplaza una letra por paso y es cíclica; el desvanecido vuelve al inicio; scroll con menos líneas que `height` devuelve todas; `colored` con gradiente, `&l` conservado y valor `<gradient…>&c` literal; MiniMessage en `name`.
- [ ] Implementar, verificar, commit `feat(text): ✨ gradients and text effects`.

### Task 2: Animación

**Files:** `core/.../modules/menu/Frames.kt`; `{paper,spigot}/.../modules/menu/{Menu,MenuModule}.kt`.

**Interfaces:** `<T> frames(vararg items: T): (Long) -> T`; `MenuButton(period: Duration, action: ((MenuClick) -> Unit)? = null, render: (Long) -> ItemStack)`; `Menu.animate(slot, period, action = null, render)`; `Menu.animateTitle(period, render: (Long) -> Component|String)`; `internal var clock: () -> Long` (milisegundos).

- [ ] Pruebas (MockBukkit, con `clock` falso): avanza con el reloj; el clic de un botón animado funciona; `set` detiene; también en `paginate`; al cerrar no quedan tareas; `render` que lanza se registra una vez y otro slot sigue; periodo < 50 ms lanza.
- [ ] Implementar, verificar, commit `feat(menu): ✨ animated buttons and titles`.

### Task 3: Vistas

**Files:** `core/.../modules/menu/{ViewLabels,Pickers}.kt`; `{paper,spigot}/.../modules/views/ViewsModule.kt`.

**Interfaces:** `ViewLabels` (textos en inglés por defecto); `enum TimeUnitStep(seconds)`; `stepped(value: Long, delta: Long, fast: Boolean): Long` (×10, nunca < 0). `ViewsModule.confirm/pickMaterial/pickEntity/pickTime/pickTicks/pickDateTime(plugin, player, title, …, callback)`; todas devuelven el `Menu`.

- [ ] Pruebas: cada vista entrega su valor; segundo clic no repite; cerrar no llama; `Shift` suma de 10 en 10; el mínimo impide confirmar; selector de material excluye aire y respeta el filtro; fecha suma mes con desborde correcto.
- [ ] Implementar, verificar, commit `feat(views): ✨ confirmation and picker menus`.

### Task 4: Pestañas, crafteo y horno

**Files:** `{paper,spigot}/.../modules/menu/{Menu,MenuModule}.kt`, `README.md`.

**Interfaces:** `MenuTab(icon: ItemStack, buttons: List<MenuButton>)`; `Menu.tabs(tabs: List<MenuTab>, previousItem, nextItem)` (1 a 7, filas ≥ 3); `enum MenuLayout { CHEST, WORKBENCH, FURNACE }`; `MenuModule.create(plugin, title, layout: MenuLayout)`.

- [ ] Pruebas: pestañas centradas, cambiar de pestaña, paginar y buscar dentro de ella; 0 u 8 pestañas lanzan; crafteo y horno tienen 10 y 3 slots, cancelan clics y rechazan `paginate`.
- [ ] Implementar, README, verificar, commit `feat(menu): ✨ tabs, workbench and furnace layouts`.
