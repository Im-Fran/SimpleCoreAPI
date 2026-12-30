# Diseño: cabezas reutilizables y buscador de materiales con categorías (Paper y Spigot)

## Intención

Que los menús hechos con SimpleCoreAPI tengan botones reconocibles sin que cada plugin busque sus
texturas, y que pedirle un ítem a un jugador se sienta como el inventario creativo: categorías,
búsqueda y el resultado de vuelta en código.

## Objetivos

- Catálogo de cabezas con la textura guardada: aplicarlas no consulta la red desde el servidor.
- `pickMaterial` con las categorías del creativo y filtro por categoría desde código.
- Lo mismo en Paper y Spigot.
- No romper la API publicada: solo se añaden miembros.

## No objetivos

- Elegir variantes de ítem (pociones, libros encantados, etc.): el resultado sigue siendo `Material`.
- Categorías definidas por otros plugins.
- Ítems de resource packs o de datapacks.

## Anti-objetivos

- Listas de materiales mantenidas a mano.
- Que una versión de Minecraft más nueva que la lista deje materiales imposibles de elegir: los que
  no estén en ella siguen apareciendo en "Todo".

## Enfoques

| Enfoque | A favor | En contra |
|---|---|---|
| **Lista generada desde vanilla (elegido)** | Pestañas exactas, igual en ambas plataformas | Regenerar con cada versión |
| Leer las pestañas con NMS en vivo | Paper siempre al día | Spigot necesita la lista igual: dos caminos |
| Reglas con `isBlock`, `isEdible` y tags | Sin archivos | No coincide con el juego |

## 1. Cabezas (`core`)

`Heads`, en `modules/item`: una propiedad por cabeza con su valor Base64, lista para
`item(Material.PLAYER_HEAD) { texture(Heads.BACKWARD) }`.

Juego de roble, con valores tomados de mcheads.ru: atrás (la textura que dio Fran), siguiente, arriba,
abajo, cerrar, confirmar, más y menos. Cada textura se revisó visualmente. No hay lupa de roble, así
que no existe `Heads.SEARCH` y el botón de buscar sigue siendo la brújula.

`ViewsModule` las usa en página anterior y página siguiente, en lugar de flechas. La pestaña "Todo"
usa un cofre.

## 2. Categorías (`core`)

`MaterialCategory`: `BUILDING_BLOCKS`, `COLORED_BLOCKS`, `NATURAL_BLOCKS`, `FUNCTIONAL_BLOCKS`,
`REDSTONE_BLOCKS`, `TOOLS_AND_UTILITIES`, `COMBAT`, `FOOD_AND_DRINKS`, `INGREDIENTS`, `SPAWN_EGGS`.
La pestaña de operador no se incluye.

Cada una expone su nombre en inglés y las claves de sus materiales (`Set<String>`), leídas de un
recurso generado desde las pestañas creativas de vanilla. Un material puede estar en varias.

El generador queda en el repo y se corre a mano al subir de versión. Una prueba falla si la lista
nombra un material que no existe en la API.

## 3. Buscador (`ViewsModule`)

```kotlin
views.pickMaterial(
    plugin, player, title,
    categories = setOf(MaterialCategory.FOOD_AND_DRINKS),
) { material -> }
```

- Sobrecarga nueva con `categories`; la actual pasa a mostrar todas.
- Con varias categorías: pestaña "Todo" (seleccionada al abrir) más una por categoría, en orden del
  creativo. Con una sola: sin pestañas.
- "Todo" es la unión de las categorías pedidas; si se piden todas, incluye además los materiales que
  no estén en ninguna.
- `filter` se aplica además de las categorías. Una pestaña que quede vacía no se muestra.
- `categories` vacío lanza `IllegalArgumentException`.
- La búsqueda es la actual: un diálogo, que filtra la pestaña elegida y se mantiene al cambiar.
- Nombres de pestaña en inglés, reemplazables con un parámetro
  `categoryName: (MaterialCategory) -> String`; el de "Todo", con otro.
- El resto (callback una sola vez, cerrar no llama nada) no cambia.

Distribución (pedida por Fran tras probarlo): la fila sobre la barra inferior queda vacía. Con
pestañas, estas van en la última fila y la paginación y la búsqueda en la primera. Sin pestañas, la
paginación y la búsqueda siguen abajo. `Menu.tabs` no cambia para otros plugins.

## 4. Pestañas con desplazamiento (`Menu.tabs`)

Deja de limitarse a 7. Con 8 o más, los slots 1 a 7 muestran una ventana de pestañas y los slots 0 y
8 la desplazan con las cabezas de atrás y siguiente; solo aparecen si hay hacia dónde ir. Hasta 7 se
ve como hoy.

## Pruebas

- `core`: cada categoría tiene materiales; todas las `Heads` pasan `skinTextureUrl`.
- Paper con MockBukkit: desplazamiento de pestañas; `pickMaterial` con una categoría, con varias, con
  `filter` y con búsqueda; la lista contra `Material`.
- En servidor Paper y Spigot con cliente: cabezas y pestañas.

## A cargo de quien implemente

Cómo se ejecuta el generador, el formato del recurso y los íconos de cada pestaña (los del creativo).
