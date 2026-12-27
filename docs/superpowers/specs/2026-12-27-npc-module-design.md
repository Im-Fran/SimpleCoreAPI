# Diseño: `NpcModule` para Paper

## Intención

Crear NPCs de lobby como los de CubeCraft: jugadores falsos que el cliente trata como jugadores
reales, de modo que mods como WAILA o Jade los detecten como entidades `player`.

## Objetivos (v1)

- NPC con nombre y skin, visible para todos los jugadores que estén cerca.
- Clic izquierdo y derecho con callback.
- Mirar al jugador (cada espectador ve al NPC mirándolo a él).
- Caminar rutas de puntos, una vez o en bucle.
- Animaciones: golpear con el brazo y agacharse.
- El NPC se elimina cuando su plugin se deshabilita.
- Sin dependencias externas en el servidor.

## No objetivos (decididos por mí; corrígelos si alguno te hace falta)

- Física, gravedad, daño, combate, inventario y pathfinding.
- Hologramas o varias líneas sobre la cabeza.
- Ítems en las manos y armadura.
- Persistencia y comando `/npc`: es una librería, los crea tu plugin.
- Mostrar un NPC solo a ciertos jugadores.
- Spigot, BungeeCord, Velocity y Folia.

## Anti-objetivos

- Que el NPC aparezca en la lista TAB o en `Bukkit.getOnlinePlayers()`.
- Que un error del módulo desconecte al jugador o frene el servidor.

## Restricciones

- Solo Paper 26.3, con Java 25.
- `explicitApi()` activo: es API pública.
- El módulo es perezoso, como todos: nada se carga sin `requireModule<NpcModule>()`.

## Enfoques

| Enfoque | A favor | En contra |
|---|---|---|
| **A. Packets con NMS (elegido)** | Sin dependencias; no esperamos a terceros para actualizar | Solo Paper; revisar en cada versión de Minecraft |
| B. Packets con PacketEvents | Paper y Spigot | Otro plugin que instalar y esperar |
| C. `ServerPlayer` real | El servidor maneja el movimiento | Otros plugins lo ven como jugador; frágil |

`Mannequin`, la entidad nativa de Paper, se descartó: su tipo es `mannequin`, no `player`.

## API

```kotlin
val npcs = requireModule<NpcModule>()

val npc = npcs.create(this, location, name = "Guia", skin = Skin(value, signature))
npc.lookAtViewers = true
npc.onClick { click -> click.player.sendMessage("Hola") }   // click.isAttack

npc.walk(listOf(a, b, c), speed = 4.3, loop = true)          // bloques por segundo
npc.stop()
npc.swing()
npc.sneaking = true
npc.teleport(otherLocation)
npc.remove()

Skin.of("Notch").thenAccept { skin -> }                      // asíncrono; null si no existe
```

- `name`: de 1 a 16 caracteres, porque es el nombre de perfil del protocolo y lo que leen los mods.
- `skin`: opcional; sin ella el cliente usa la skin por defecto.
- `nameVisible = false` oculta el nombre sobre la cabeza.
- La API se llama desde el hilo principal, como el resto de Bukkit.

## Cómo funciona

### Piezas

Todo en `paper/.../paper/modules/npc/`:

| Archivo | Responsabilidad | Usa NMS |
|---|---|---|
| `NpcModule.kt` | Registro de NPCs, listeners, tarea de tick y limpieza por dueño | No |
| `Npc.kt` | Estado de un NPC, sus espectadores y la API pública; `Skin` | No |
| `Route.kt` | Calcula posición y rotación en cada tick de una ruta. Kotlin puro | No |
| `NpcPackets.kt` | Construye y envía los packets. Único archivo que cambia entre versiones | Sí |

### Aparecer y desaparecer

El servidor no tiene ninguna entidad. Para cada espectador:

1. Se envía la información del jugador (`ClientboundPlayerInfoUpdatePacket`) con `listed = false`,
   para que no salga en TAB.
2. Se envía la entidad de tipo `player` (`ClientboundAddEntityPacket`) con su metadata (capas de la
   skin y pose) y la rotación de la cabeza.

El NPC aparece cuando el jugador recibe su chunk (`PlayerChunkLoadEvent`) y desaparece cuando lo
descarga (`PlayerChunkUnloadEvent`). El estado del espectador se olvida al salir, reaparecer o
cambiar de mundo.

- El id de entidad sale de `Bukkit.getUnsafe().nextEntityId(world)`.
- El UUID es aleatorio y de versión 2, para no chocar con cuentas reales.
- Con `nameVisible = false` se envía, solo a los espectadores, un team del cliente que oculta el
  nombre. Si otro plugin ya pone ese nombre en un team, gana el último enviado.

### Clics

`PlayerUseUnknownEntityEvent`, de la API de Paper, entrega el id de la entidad. No hace falta tocar
Netty. El cliente puede mandar varios eventos por un clic: solo se cuenta la mano principal y como
máximo uno por jugador y tick.

El id llega desde el cliente: se ignora si el jugador no es espectador del NPC o está a más de
6 bloques.

### Movimiento y mirada

Una sola tarea repetitiva, activa solo mientras algún NPC camina o mira.

- Las rutas son líneas rectas entre puntos, a velocidad constante. Sin pathfinding: quien define la
  ruta evita los obstáculos.
- Cada tick se envía la posición nueva. Si el NPC cruza a un chunk que un jugador no tiene, desaparece
  para él; si entra a uno que sí tiene, aparece.
- La mirada se calcula por espectador, cada 2 ticks, a menos de 8 bloques. Al caminar, el NPC mira
  hacia donde va.
- Los puntos de una ruta deben estar en el mismo mundo; si no, `walk` lanza `IllegalArgumentException`.

### Errores

- Un callback que falla se registra con el nombre del plugin dueño, como en `MenuModule`.
- Si construir un packet falla (versión no compatible), `requireModule<NpcModule>()` falla con un
  mensaje claro en vez de desconectar jugadores.

## Build

- `paper` pasa a compilar con `paperweight-userdev` y `paperDevBundle`, en reemplazo de
  `compileOnly(libs.paper.api)`. Desde 26.1 no hay remapeo.
- El servidor no puede quedar como dependencia en el artefacto publicado.
- Riesgo: el dev bundle puede chocar con MockBukkit en los tests. Primero se intenta dejarlo fuera
  del classpath de test (`paperweight.addServerDependencyTo`). Si no funciona, `NpcPackets` se mueve
  a un subproyecto `paper-nms`.
- Riesgo: CI tarda más en la primera descarga del dev bundle.

## Pendiente de verificar contra el código de 26.3

Los nombres de clases NMS de este documento no están comprobados contra el dev bundle. La primera
tarea de la implementación es un spike que haga aparecer un NPC en un servidor real y confirme:

- Los packets de aparición, metadata y posición.
- El packet del golpe de brazo (hay un reporte de que 26.3 lo cambió).
- Que Jade lo muestra como jugador. Si no, se revisa este diseño antes de seguir.

## Verificación

- Tests: `Route` (posición, rotación, bucle y final) y la limpieza por dueño.
- Manual, en un servidor 26.3 con `example-plugin`: aparecer, skin, TAB vacío, clics, mirada, ruta
  entre chunks, agacharse, golpear, reconectar, morir, cambiar de mundo, deshabilitar el plugin y
  Jade.
- Documentar el módulo en `paper/README.md` y en el `README.md` raíz.
