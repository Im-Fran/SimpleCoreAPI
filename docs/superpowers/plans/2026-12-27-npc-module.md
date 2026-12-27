# NpcModule Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** `NpcModule` en `paper`: NPCs de lobby que el cliente ve como jugadores, con clics, mirada, rutas y animaciones.

**Architecture:** El servidor no crea entidades: el módulo lleva el estado y los espectadores de cada NPC y envía packets a través de la interfaz interna `NpcPlatform`. La única implementación con NMS es `NmsNpcPlatform`; los tests usan una falsa, así que la lógica se prueba con MockBukkit sin NMS.

**Tech Stack:** Kotlin, Paper 26.3, `paperweight-userdev` 2.0.0-beta.24, MockBukkit, kotlin.test.

**Spec:** [docs/superpowers/specs/2026-12-27-npc-module-design.md](../specs/2026-12-27-npc-module-design.md)

## Global Constraints

- Solo Paper 26.3 (`26.3.build.278-stable`, o la versión que tenga `gradle/libs.versions.toml`), Java 25.
- `explicitApi()`: visibilidad y tipos de retorno explícitos.
- Sin dependencias nuevas en el servidor.
- El módulo es perezoso: nada se carga sin `requireModule<NpcModule>()`.
- Nombre de NPC: 1 a 16 caracteres. Nunca aparece en TAB ni en `Bukkit.getOnlinePlayers()`.
- Clic válido: solo mano principal, máximo uno por jugador y tick, a 6 bloques o menos, y solo de un espectador.
- Mirada: cada 2 ticks, a menos de 8 bloques. Ruta: 4.3 bloques/s por defecto.
- Ramas desde `dev`, Conventional Commits en inglés con emoji (como el historial), commits firmados, sin push directo a `dev`. Cada commit termina con la línea `Co-Authored-By` que dé el harness.
- Antes de empezar: rebasar sobre `origin/dev`. Hay una rama `im-fran/chore/detekt` en curso; si ya está mergeada, su tarea también debe pasar.

Rutas abreviadas: `main/` = `paper/src/main/kotlin/cl/franciscosolis/simplecoreapi/paper/`, `test/` = `paper/src/test/kotlin/cl/franciscosolis/simplecoreapi/paper/`.

## Review Focus

1. El cliente manda ids inventados o clics repetidos: no ejecutan nada (tarea 5).
2. Ruta vacía, velocidad ≤ 0 o `NaN`, o bucle de puntos coincidentes: error claro o ruta terminada, nunca un bucle infinito (tareas 3 y 6).
3. Un jugador que sale o cambia de mundo mientras el NPC camina: no recibe más packets (tareas 4 y 6).
4. Llamar a un NPC ya eliminado (también `remove()` dos veces, o desde su propio callback): no hace nada (tareas 4 y 5).
5. Un jugador que llega tarde ve el estado actual (posición, rotación, agachado), no el inicial (tarea 6).

---

### Task 1: Compilar `paper` contra el server

**Files:**
- Modify: `gradle/libs.versions.toml`, `paper/build.gradle.kts`, `build.gradle.kts` (plugin `apply false`)

**Interfaces:**
- Produces: las clases `net.minecraft.*` disponibles en `paper` `main`, no en `test`.

- [ ] **Step 1:** Añadir el plugin `io.papermc.paperweight.userdev` `2.0.0-beta.24` al catálogo como `paperweight`, declararlo `apply false` en la raíz y aplicarlo en `paper`.
- [ ] **Step 2:** En `paper/build.gradle.kts`, reemplazar `compileOnly(libs.paper.api)` por `paperweight.paperDevBundle(libs.versions.paper.get())`, dejando los `testImplementation`, y añadir:

```kotlin
paperweight.addServerDependencyTo = configurations.named(JavaPlugin.COMPILE_ONLY_CONFIGURATION_NAME).map { setOf(it) }
```

- [ ] **Step 3:** Run: `./gradlew clean build`. Expected: `BUILD SUCCESSFUL`, los tests de MockBukkit siguen pasando. Si chocan con el dev bundle, mover NMS a un subproyecto `paper-nms` (según el spec) antes de seguir.
- [ ] **Step 4:** Run: `./gradlew :paper:publishToMavenLocal`. Expected: el `.pom` de `simplecoreapi-paper` en `~/.m2` no lista `dev-bundle` ni `paper-server`.
- [ ] **Step 5:** Commit: `build(paper): 👷 compile against the Paper server with paperweight`

### Task 2: Packets NMS y spike en un servidor real

**Files:**
- Create: `main/modules/npc/NpcPlatform.kt`, `main/modules/npc/NmsNpcPlatform.kt`, `main/modules/npc/Skin.kt`

**Interfaces:**
- Produces:

```kotlin
public data class Skin(val value: String, val signature: String)

internal class NpcState(
    val entityId: Int, val uuid: UUID, val name: String, val skin: Skin?,
    val nameVisible: Boolean, var location: Location, var sneaking: Boolean = false,
)

internal interface NpcPlatform {
    fun nextEntityId(world: World): Int                     // Bukkit.getUnsafe().nextEntityId(world)
    fun isChunkSent(player: Player, location: Location): Boolean
    fun spawn(player: Player, npc: NpcState)
    fun despawn(player: Player, npc: NpcState)
    fun move(player: Player, npc: NpcState)                 // posición y rotación de npc.location
    fun look(player: Player, npc: NpcState, yaw: Float, pitch: Float)
    fun metadata(player: Player, npc: NpcState)             // capas de skin y pose
    fun swing(player: Player, npc: NpcState)
}
```

Los nombres NMS siguientes **no están verificados**: confirmarlos en las fuentes del dev bundle.

| Método | Packets candidatos |
|---|---|
| `spawn` | `ClientboundPlayerInfoUpdatePacket` (`ADD_PLAYER`, `listed = false`), `ClientboundAddEntityPacket` (tipo `PLAYER`), metadata, rotación de cabeza y, si `!nameVisible`, `ClientboundSetPlayerTeamPacket` |
| `despawn` | `ClientboundRemoveEntitiesPacket`, `ClientboundPlayerInfoRemovePacket`, baja del team |
| `move` | `ClientboundEntityPositionSyncPacket`, `ClientboundRotateHeadPacket` |
| `look` | `ClientboundMoveEntityPacket.Rot`, `ClientboundRotateHeadPacket` |
| `metadata` | `ClientboundSetEntityDataPacket` (capas de skin en `Avatar`, shared flags, pose) |
| `swing` | `ClientboundAnimatePacket`, o el packet de golpe nuevo de 26.3 si cambió |

- [ ] **Step 1:** Escribir `NpcPlatform.kt` y `Skin.kt` con las firmas de arriba.
- [ ] **Step 2:** Implementar `internal class NmsNpcPlatform : NpcPlatform`. El constructor resuelve todos los accesores de metadata, para que una versión incompatible falle al cargar el módulo con un mensaje que nombre la versión soportada.
- [ ] **Step 3:** Spike sin commitear: un comando temporal en `PaperBootstrap` que llame a cada método sobre quien lo ejecuta. Run: `./gradlew :dist:shadowJar`, copiar el jar a un servidor 26.3.
- [ ] **Step 4:** Verificar con un cliente y Jade: se ve con su skin y todas las capas, Jade lo muestra como jugador, TAB no lo lista, se mueve suave, se agacha y golpea, sin errores en consola ni desconexión. **Requiere que Fran lo mire. Si Jade no lo muestra como jugador, parar y revisar el spec.**
- [ ] **Step 5:** Quitar el comando temporal y commit: `feat(npc): ✨ add the Paper packets for fake players`

### Task 3: `Route`

**Files:**
- Create: `main/modules/npc/Route.kt`
- Test: `test/RouteTest.kt`

**Interfaces:**
- Produces:

```kotlin
internal data class RouteStep(val position: Vector, val yaw: Float)

/** Va desde [start] a cada punto; en bucle, del último vuelve al primero. [speed] en bloques por segundo. */
internal class Route(start: Vector, points: List<Vector>, speed: Double, loop: Boolean, yaw: Float) {
    fun next(): RouteStep?   // un tick; null cuando terminó
}

internal fun facing(from: Vector, to: Vector): Pair<Float, Float>   // yaw, pitch
```

- [ ] **Step 1: Tests que fallan** (tolerancia `1e-6`):
  - `avanza speed/20 por tick`: de `(0,0,0)` a `(0,0,1)` con `speed = 10.0`: z = 0.5, z = 1.0, `null`.
  - `el sobrante pasa al tramo siguiente`: puntos `(0,0,0.75)`, `(1,0,0.75)`, speed 10: el segundo paso es `(0.25,0,0.75)`.
  - `en bucle vuelve al primer punto`: 100 llamadas sobre dos puntos nunca devuelven `null`.
  - `bucle de puntos coincidentes termina`: `loop = true`, todos iguales a `start`: `null`.
  - `yaw mira hacia donde va`: +z → 0, −x → 90, −z → ±180, +x → −90; un tramo vertical conserva el anterior.
  - `datos inválidos`: `points` vacío, speed `0.0`, negativa o `NaN` → `IllegalArgumentException`.
- [ ] **Step 2:** Run: `./gradlew :paper:test --tests '*RouteTest'`. Expected: FAIL (no existe `Route`).
- [ ] **Step 3:** Implementar. `yaw = atan2(-dx, dz)` y `pitch = -atan2(dy, hypot(dx, dz))`, en grados.
- [ ] **Step 4:** Mismo comando. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(npc): ✨ add NPC route interpolation`

### Task 4: `NpcModule`: crear, mostrar, eliminar

**Files:**
- Create: `main/modules/npc/Npc.kt`, `main/modules/npc/NpcModule.kt`
- Test: `test/NpcModuleTest.kt`, `test/FakeNpcPlatform.kt`

**Interfaces:**
- Consumes: `NpcPlatform`, `NpcState`, `Skin`, `NmsNpcPlatform`; `hostPlugin()`.
- Produces:

```kotlin
public class NpcModule internal constructor(private val factory: () -> NpcPlatform) : Module {
    public constructor() : this(::NmsNpcPlatform)
    public fun create(plugin: Plugin, location: Location, name: String, skin: Skin? = null, nameVisible: Boolean = true): Npc
}

public class Npc {
    public val owner: Plugin
    public val name: String
    public val location: Location        // copia
    public val isRemoved: Boolean
    internal val state: NpcState
    public fun teleport(location: Location)
    public fun remove()
}
```

`FakeNpcPlatform` anota cada llamada como `"spawn:Steve:Guia"` (método, jugador, NPC) en `calls`; `isChunkSent` responde según un `MutableSet<Pair<Player, Long>>`.

- [ ] **Step 1: Tests que fallan** (`MockBukkit.mock()` como en `MenuModuleTest`, el módulo construido con `NpcModule { fake }` y `onEnable()` a mano):
  - `create aparece solo a quien tiene el chunk`
  - `aparece al cargar el chunk y desaparece al descargarlo` (`PlayerChunkLoadEvent` / `PlayerChunkUnloadEvent`)
  - `reaparecer, cambiar de mundo o salir olvida al espectador`: tras cada evento no hay más packets para él, y un nuevo `PlayerChunkLoadEvent` produce `spawn` otra vez
  - `teleport cambia de espectadores`
  - `remove despawnea una vez`: segundo `remove()` y `teleport` posterior no producen llamadas
  - `onOwnerDisable elimina solo los NPCs de ese plugin`
  - `nombre vacío o de 17 caracteres lanza IllegalArgumentException`; lo mismo una `location` sin mundo y un plugin deshabilitado
  - `no se crea ninguna entidad ni jugador`: `world.entities` y `onlinePlayers` no cambian
- [ ] **Step 2:** Run: `./gradlew :paper:test --tests '*NpcModuleTest'`. Expected: FAIL.
- [ ] **Step 3:** Implementar. NPCs en un `LinkedHashMap<Int, Npc>` por entity id; espectadores en un `MutableSet<Player>` por NPC. UUID: `UUID.randomUUID()` con el nibble de versión puesto en 2. `onEnable` crea la plataforma y registra el listener; `onDisable` elimina todo y lo desregistra.
- [ ] **Step 4:** Mismo comando. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(npc): ✨ add NpcModule with per-player visibility`

### Task 5: Clics

**Files:**
- Modify: `main/modules/npc/Npc.kt`, `main/modules/npc/NpcModule.kt`
- Test: `test/NpcModuleTest.kt`

**Interfaces:**
- Produces: `public data class NpcClick(val player: Player, val npc: Npc, val isAttack: Boolean)` y `public fun Npc.onClick(action: (NpcClick) -> Unit)` (miembro; reemplaza el callback anterior).

- [ ] **Step 1: Tests que fallan**, disparando `PlayerUseUnknownEntityEvent(player, id, attack, hand, null)`:
  - `clic izquierdo y derecho llegan con isAttack`
  - `mano secundaria e id desconocido no ejecutan nada`
  - `dos eventos en el mismo tick cuentan una vez`; tras `performTicks(1)` vuelve a contar
  - `un no espectador o a más de 6 bloques se ignora`
  - `remove desde el callback es seguro`
  - `un callback que falla se registra en el logger del plugin dueño` (mismo `Handler` que `MenuModuleTest`)
- [ ] **Step 2:** Run: `./gradlew :paper:test --tests '*NpcModuleTest'`. Expected: FAIL.
- [ ] **Step 3:** Implementar en el listener; anti-repetición con `Bukkit.getCurrentTick()` por jugador, borrado al salir.
- [ ] **Step 4:** Mismo comando. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(npc): ✨ run callbacks on NPC clicks`

### Task 6: Caminar, mirar y animar

**Files:**
- Modify: `main/modules/npc/Npc.kt`, `main/modules/npc/NpcModule.kt`
- Test: `test/NpcModuleTest.kt`

**Interfaces:**
- Consumes: `Route`, `facing`.
- Produces, en `Npc`:

```kotlin
public var lookAtViewers: Boolean
public var sneaking: Boolean
public fun walk(points: List<Location>, speed: Double = 4.3, loop: Boolean = false)
public fun stop()
public fun swing()
```

- [ ] **Step 1: Tests que fallan:**
  - `walk mueve al NPC y envía move cada tick`, y al terminar no envía más
  - `stop y teleport cancelan la ruta`
  - `walk a otro mundo o sin puntos lanza IllegalArgumentException`
  - `al cruzar de chunk aparece y desaparece según isChunkSent`
  - `mira a cada espectador cada 2 ticks a menos de 8 bloques`, no mientras camina
  - `quien sale a media ruta no recibe más packets`
  - `un espectador tardío recibe la posición, rotación y agachado actuales`: comprobar el `NpcState` que recibe `spawn`
  - `sneaking y swing llegan solo a los espectadores`; asignar el mismo valor de `sneaking` no reenvía
  - `sin nadie caminando ni mirando no queda tarea`: `server.scheduler.pendingTasks` sin tareas del módulo
- [ ] **Step 2:** Run: `./gradlew :paper:test --tests '*NpcModuleTest'`. Expected: FAIL.
- [ ] **Step 3:** Implementar una sola tarea `runTaskTimer(hostPlugin(), …, 1L, 1L)` que se crea al hacer falta y se cancela sola.
- [ ] **Step 4:** Mismo comando. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(npc): ✨ let NPCs walk, look, sneak and swing`

### Task 7: `Skin.of`, ejemplo y documentación

**Files:**
- Modify: `main/modules/npc/Skin.kt`, `example-plugin/src/main/kotlin/cl/franciscosolis/exampleplugin/ExamplePlugin.kt`, `paper/README.md`, `README.md`
- Test: `test/SkinTest.kt`

**Interfaces:**
- Produces: `Skin.of(playerName: String): CompletableFuture<Skin?>` (en `companion object`) e `internal fun skinFrom(properties: Collection<ProfileProperty>): Skin?`.

- [ ] **Step 1: Test que falla:** `skinFrom` devuelve value y signature de la propiedad `textures`; `null` si falta o no tiene firma.
- [ ] **Step 2:** Run: `./gradlew :paper:test --tests '*SkinTest'`. Expected: FAIL.
- [ ] **Step 3:** Implementar con `Bukkit.createProfile(playerName).update()`. Documentar en KDoc que el resultado llega fuera del hilo principal.
- [ ] **Step 4:** Mismo comando. Expected: PASS.
- [ ] **Step 5:** En `ExamplePlugin`, un comando `/npc` que crea un NPC donde está el jugador, lo hace mirar, responde al clic y con `/npc walk` recorre un cuadrado. Sección `NpcModule` en `paper/README.md` (tras `MenuModule`) y en `README.md` (junto a `MenuModule`, marcando Paper).
- [ ] **Step 6:** Run: `./gradlew build`. Expected: `BUILD SUCCESSFUL`.
- [ ] **Step 7:** Manual en servidor 26.3 con Jade: aparecer, skin, TAB vacío, clics, mirada, ruta entre chunks, agacharse, golpear, reconectar, morir, cambiar de mundo y deshabilitar `ExamplePlugin`. Anotar en el PR lo que no se haya probado.
- [ ] **Step 8:** Commit: `docs(npc): 📝 document NpcModule and add it to the example plugin`
