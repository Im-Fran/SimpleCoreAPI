# Diseño: utilidades para plugins (Paper y Spigot)

## Intención

Cuatro cosas que casi cualquier plugin termina escribiendo por su cuenta y que SimpleCoreAPI aún no
ofrece: cabezas, búsqueda en menús, hologramas y PlaceholderAPI. La idea sale de revisar la base de
un plugin de terceros; se implementan desde cero, sin copiar su código.

## Objetivos

- Las cuatro en Paper **y** Spigot, con la misma forma de API en ambas.
- Lo que un plugin registre se libera cuando se deshabilita, como en el resto de módulos.
- Sin dependencias obligatorias nuevas en el servidor. PlaceholderAPI es opcional.

## No objetivos

- Sincronización entre servidores ni nada de red.
- Hologramas: persistencia tras reiniciar, clics, animaciones, texto distinto por jugador y Folia.
- Precarga de cabezas.
- BungeeCord y Velocity.

## Anti-objetivos

- Que un texto escrito por un jugador se interprete como formato.
- Que un fallo o un reinicio dejen hologramas huérfanos en el mundo.
- Que un servidor sin PlaceholderAPI falle al cargar.

## Restricciones

- Java 25, `explicitApi()`, módulos perezosos.
- Sin romper la API publicada: solo se añaden miembros.

## Enfoques

| Enfoque | A favor | En contra |
|---|---|---|
| Solo Paper | Menos código | Spigot se queda atrás |
| **Paper y Spigot, APIs nativas (elegido)** | Coherente con `Menu`, `item` y `DialogModule` | Código y pruebas casi duplicados |
| Paper con packets NMS | No existe ninguna entidad en el mundo | Revisar en cada versión de Minecraft |

Elegido por ti. La lógica que no toca Bukkit va en `core`, para duplicar lo menos posible.

## Cabezas

Nuevo en `ItemBuilder`, solo válido sobre `PLAYER_HEAD` (en otro material lanza
`IllegalArgumentException`):

```kotlin
item(Material.PLAYER_HEAD) { owner(offlinePlayer) }   // ambas
item(Material.PLAYER_HEAD) { texture(value) }         // ambas: URL o Base64 de `textures`
item(Material.PLAYER_HEAD) { skin(skin) }             // solo Paper: el `Skin` de NpcModule
```

- `texture` solo acepta URLs de `textures.minecraft.net`, que se fuerzan a `https`. Lo demás lanza
  `IllegalArgumentException`.
- Decodificar el Base64 y validar la URL vive en `core`.
- `owner` no consulta a Mojang por su cuenta. La skin de un nombre arbitrario se pide antes con
  `Skin.of` (Paper) o con `PlayerProfile.update()` del servidor (Spigot).

## Búsqueda en menús

Nuevo en `Menu`, junto a `paginate`:

```kotlin
menu.search(slot = 49, item = icon, title = Component.text("Buscar"))   // String en Spigot
```

- Al hacer clic se abre un formulario de `DialogModule` con un campo de texto.
- Al enviar, la lista paginada muestra solo los botones cuyo nombre, lore o id de material contienen
  el texto, sin distinguir mayúsculas; vuelve a la página 0 y reabre el menú.
- Enviar vacío quita el filtro. Llamar a `paginate` de nuevo conserva el filtro.
- Cancelar o cerrar el diálogo deja el menú cerrado.
- Como la página, el filtro es del menú: lo comparten sus espectadores.
- El texto del jugador solo se compara; nunca se interpreta como formato.
- El slot no puede ser uno de los que usan los botones de página.

## Hologramas

`HologramModule` en cada plataforma, sobre entidades `TextDisplay` e `ItemDisplay`:

```kotlin
val holograms = requireModule<HologramModule>()

val sign = holograms.text(plugin, location, Component.text("Tienda"))   // String en Spigot
val icon = holograms.item(plugin, location, ItemStack(Material.EMERALD))

sign.text = Component.text("Cerrada")   // `\n` para varias líneas
sign.teleport(other)
sign.visibleByDefault = false
sign.show(player)                       // dura hasta que el jugador sale
sign.hide(player)
sign.remove()
```

- Miran siempre al jugador (billboard centrado).
- La entidad no es persistente, así que el servidor no la guarda. Como además desaparece al
  descargarse su chunk, el módulo la vuelve a crear cuando el chunk carga. El objeto `Hologram`
  sigue siendo válido entre medio.
- Se eliminan al deshabilitarse su plugin o SimpleCoreAPI.
- Se usan desde el hilo principal.

## PlaceholderAPI

`PlaceholderModule` en cada plataforma:

```kotlin
val placeholders = requireModule<PlaceholderModule>()

// %myplugin_coins%
placeholders.register(plugin, "myplugin") { player, params ->
    if (params == "coins") coins(player).toString() else null
}

val rank = placeholders.set(player, "%vault_rank%")
```

- `register` devuelve `false` si PlaceholderAPI no está; `set` devuelve el texto sin cambios.
- Identificador: letras minúsculas, dígitos y `-`. Si otro ya lo tiene, devuelve `false`.
- El callback puede llegar desde cualquier hilo. Si lanza, se registra el error y el placeholder
  queda sin resolver.
- La expansión persiste ante `/papi reload` y se quita al deshabilitarse su plugin.
- El resultado de `set` puede contener texto de jugadores: se pasa a `TextModule` como **valor** de
  un placeholder, nunca como plantilla. Va documentado en el KDoc.
- PlaceholderAPI entra como `compileOnly`, y se declara como dependencia opcional en
  `paper-plugin.yml` (`join-classpath: true`) y en `plugin.yml` (`softdepend`).

## Pruebas

- `core`: decodificación y validación de texturas, coincidencia de búsqueda, identificadores.
- Paper: MockBukkit para cabezas, filtro del menú y ciclo de vida de los hologramas. Lo que
  MockBukkit no simule se cubre con la lógica separada y la prueba en servidor.
- Spigot: la misma lógica vía `core`; lo que necesita servidor se prueba en uno real.
- Una prueba manual en servidor Paper y Spigot, con y sin PlaceholderAPI.

## Queda a criterio de quien implemente

Nombres internos, reparto de archivos y orden. Se sugiere un PR por utilidad: cabezas, búsqueda,
PlaceholderAPI y hologramas, en ese orden.
