# Diseño: color, animación y vistas en los menús (Paper y Spigot)

## Intención

Que un menú hecho con SimpleCoreAPI pueda verse y sentirse como los de UltraPermissions: texto con
color y degradados, ítems y textos animados, y vistas listas para pedir datos. Se implementa desde
cero sobre `MenuModule` e `item { }`, sin copiar su código.

## Objetivos

- Lo mismo en Paper y Spigot.
- Animar no cuesta nada mientras nadie mira el menú.
- Sin romper la API publicada: solo se añaden miembros.

## No objetivos

- Ajustes de apariencia, prefijo global y paneles de su plugin.
- Animar texto fuera de los menús (chat, hologramas, scoreboard).
- Fondos o texturas con resource pack.

## Anti-objetivos

- Que un texto escrito por un jugador se interprete como formato.
- Que un menú animado deje tareas corriendo tras cerrarse o deshabilitarse su plugin.
- Que un botón animado que lanza inunde el log o rompa el resto del menú.

## Enfoques

| Enfoque | A favor | En contra |
|---|---|---|
| **Botones que se redibujan (elegido)** | Sirve para frames, texto y datos en vivo | Cada botón animado se calcula en cada paso |
| Solo lista de frames | Más simple | No muestra datos que cambian |
| Redibujar el menú entero | Como UltraPermissions | Redibuja slots que no cambian |

## 1. Texto con color

El formato es el subconjunto de MiniMessage que ambas plataformas pueden mostrar, más `&` en Spigot.

- **Paper:** `ItemBuilder.name(miniMessage: String)` y `lore(vararg miniMessage: String)`, junto a los
  de `Component`. Son plantillas del programador: lo que venga de un jugador va como placeholder
  (`TextModule.parse`), nunca concatenado.
- **Spigot:** función `colored(template, placeholders)` que devuelve un `String` con `§`: admite `&c`,
  `&#rrggbb`, `<gradient:#a:#b>texto</gradient>` y `{nombre}`. Los valores no se interpretan.
  `name(String)` no cambia.

## 2. Animación

```kotlin
menu.animate(slot = 13, period = 100.milliseconds, action = { click -> }) { step ->
    item(Material.CLOCK) { name(TextEffects.wave("Tienda", step, gold, white)) }
}
menu.animate(14, 500.milliseconds, render = frames(ruby, emerald, diamond))
menu.animateTitle(100.milliseconds) { step -> TextEffects.fade("Ofertas", step, red, yellow) }
```

- `render(step)` devuelve el ítem del paso `step`. `step` sale de un reloj común, así que todos los
  espectadores ven lo mismo.
- También en la lista paginada: `MenuButton` gana un constructor con `period` y `render`.
- `set` o `remove` sobre el slot detienen su animación. Solo se escribe el slot si el ítem cambió.
- La tarea existe mientras alguien mira el menú. Periodo mínimo: 1 tick (50 ms).
- Si `render` lanza, se registra una vez, el botón se queda en su último ítem y el resto sigue.
- La búsqueda compara el ítem del paso 0.

Ayudas (`Component` en Paper, `String` en Spigot):

| Ayuda | Efecto |
|---|---|
| `frames(vararg items)` | Recorre los ítems en bucle |
| `TextEffects.wave(text, step, vararg colors)` | Un degradado que se desplaza por las letras |
| `TextEffects.fade(text, step, vararg colors)` | Todo el texto pasa de un color a otro |
| `TextEffects.scroll(lines, height, step)` | Ventana de `height` líneas que avanza sobre un lore largo |

El cálculo de colores y ventanas vive en `core`; cada plataforma solo lo pinta. `text` es texto
plano: no se interpreta.

## 3. Vistas listas

`ViewsModule`, construido sobre `MenuModule`. Cada vista abre un menú propio para ese jugador y
devuelve el resultado en un callback que corre una sola vez; cerrar sin elegir no llama nada.

| Vista | Resultado | Cómo se elige |
|---|---|---|
| `confirm` | `Boolean` | Dos botones; cerrar no cuenta como respuesta |
| `pickMaterial` | `Material` | Paginado con búsqueda; filtro opcional |
| `pickEntity` | `EntityType` | Igual, con el huevo de cada entidad |
| `pickTime` | `Duration` | Sumar y restar segundos, minutos, horas y días; `Shift` de 10 en 10; mínimo opcional |
| `pickTicks` | `Long` | Igual, en ticks |
| `pickDateTime` | `java.time.Instant` | Año, mes, día, hora y minuto, en una zona horaria dada |

Los títulos y etiquetas tienen un texto en inglés por defecto y se pueden reemplazar.

## 4. Otros menús

- **Pestañas:** `menu.tabs(categories, …)`: la fila superior elige categoría y el resto muestra sus
  botones, paginados. Hasta 7 pestañas, centradas.
- **Mesa de crafteo y horno:** `MenuModule.create(plugin, title, MenuType)` con `CHEST`, `WORKBENCH`
  (slot 0 resultado, 1 a 9 rejilla) y `FURNACE` (0 entrada, 1 combustible, 2 salida). Mismas
  garantías: no se puede meter ni sacar nada. `paginate`, `search` y `tabs` solo en cofres.
  `FURNACE` solo en Paper: Spigot no conserva el dueño de ese inventario y se podrían sacar los ítems.

## Pruebas

- `core`: colores de degradado, ola y desvanecido, ventana de scroll, `colored`, sumas y límites de
  los selectores.
- Paper con MockBukkit: animación (avanza, se detiene al cerrar, `render` que lanza) y cada vista.
- En servidor Paper y Spigot con cliente: que se vea, y que el título animado no mueva el cursor ni
  cierre el menú. Si lo hace, `animateTitle` se descarta y se avisa.

## Entrega

En la rama `im-fran/feat/plugin-utilities`, antes de abrir la PR, en el orden de las secciones.
