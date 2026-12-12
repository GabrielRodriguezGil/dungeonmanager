# Dungeon Manager: pautas para Claude Code

Este archivo se carga automáticamente en cada sesión. Contiene las reglas **permanentes** del proyecto.

## Documentación (vault de Obsidian)

La documentación de desarrollo **no está en el repo**: está en el vault de Obsidian `C:\Users\Gabriel\Documents\DM`. Empieza por `Inicio.md` (índice y "Cómo usar esta bóveda").

- **Roadmaps:** `Roadmaps/Roadmap principal.md` (cúmulo de maná y goblins) y `Roadmaps/Roadmap Iglesia (Luminar).md` (expansión de la facción Luminar). Cada fase tiene su nota en `Fases/Principal/` o `Fases/Luminar/`. Cuando el usuario pida una fase, confirma de qué roadmap es.
- **Progresión** (pisos, escalado, loot, equipo y crafteo): `Proyecto/Progresión de la dungeon.md`. Léelo antes de tocar loot, stats por piso o ítems nuevos.
- **Balance:** `Balance/Balance objetivo.md` antes de fijar stats de un mob.
- **Detalle técnico de cada sistema** (spawns, campamentos, rutas, JSON, validaciones, tipos de daño, estructura del código…): `Sistemas/`. Cada mob tiene su nota en `Mobs/`.
- **Encargo original:** `Proyecto/Encargo original.md`. Sus reglas de compatibilidad siguen vigentes, pero **lo que diga este archivo tiene prioridad**. En concreto, ya **no** hay que mantener comandos de gestión.
- Las imágenes de referencia de los mobs y los mapas están en `Adjuntos/`.

El `README.md` del repo es solo la **guía de uso** para quien monta las dungeons: sin detalles técnicos.

## Proyecto

- Mod **Fabric para Minecraft 1.20.1**, Java 17, Yarn `1.20.1+build.10`, Fabric API `0.92.6+1.20.1` (la misma versión que el modpack; no la subas) y **GeckoLib 4.7.4** (incluido en el modpack y aprobado como dependencia).
- La instancia local del modpack para consultar versiones y mods está en `%USERPROFILE%/curseforge/minecraft/Instances/Prominence_ II Hasturian Era/`.
- Destino: **servidor dedicado** con el modpack *Prominence II RPG: Hasturian Era 3.9.12*. El mod va instalado también en los clientes.
- Objetivo: crear dungeons (regiones del mundo) con spawns de **mobs propios del mod**, configurados desde una GUI.
- Los scripts que generan texturas, modelos, animaciones, sprites y loot tables están en `tools/` y se ejecutan desde la raíz del proyecto.

## Decisiones ya tomadas (no reabrir sin preguntar)

- **Toda la gestión se hace desde la GUI.** El único comando es `/dungeon`, que abre la interfaz (op nivel 2). No añadas más comandos.
- El atajo de teclado de la GUI existe, pero **sin tecla por defecto**.
- **El servidor es la autoridad.** Todo lo que envía el cliente se valida en el servidor (rangos, permisos, existencia de entidades/dungeons).
- Los datos se guardan en `<mundo>/dungeon_manager.json` (Gson). Cualquier campo nuevo debe tener un valor por defecto, para que los JSON antiguos se sigan cargando.
- Los mobs del mod heredan de `DungeonMobEntity`: no aparecen de forma natural, no hacen despawn y se animan con GeckoLib (con las animaciones `idle`, `walk` y `attack`). Excepción: el ganado pacífico de la cueva (`mobs/livestock/`, fase 40) hereda de `AnimalEntity` (sin stats por spawn ni escalado, solo cría, animaciones `idle` y `walk`).
- **Balance:** los mobs de los pisos 1–5 se equilibran para jugadores de Prominence de nivel 50–65 (200–300+ PV y golpes de ~170). Las stats de vanilla se quedan muy cortas. Los de pisos más profundos parten de más daño base (ver la progresión).
- Las estadísticas personalizables (vida, daño, etc.) y el escalado por piso solo se aplican a **mobs del namespace `dungeonmanager`**, nunca a mobs vanilla ni de otros mods.
- Todo el loot de la dungeon es del mod (nada vanilla). Los iconos de los ítems son pixel art de 32×32 (la comida y los materiales de la granja de la cueva se dibujan a 16 px, estilo vanilla, y se guardan duplicados a 32×32). GeckoLib se usa para los mobs, la armadura puesta, las armas del mod y los bloques animados (decidido en la fase 25a).

## Reglas de compatibilidad (modpack grande)

1. Nada de mixins salvo que sea imprescindible. Si lo es, justifícalo y pregunta antes.
2. No modificar comportamientos globales: generación natural de mobs, atributos de mobs ajenos, combate, progresión.
3. No añadir dependencias nuevas sin preguntar antes y sin comprobar que la versión es compatible con el modpack.
4. Todo identificador, registro y recurso va en el namespace `dungeonmanager`.
5. El código del cliente (pantallas, renderers, modelos) va en `src/client/`. Ninguna clase de `src/main/` puede importar clases solo de cliente.
6. No afirmes que algo es compatible o que funciona en el juego si no se ha probado. Distingue entre "compila" y "probado en el juego".

## Convenciones

- Paquete base `gabriel.dgm`: `command/`, `model/`, `network/`, `storage/`, `items/`, `mobs/`, `blocks/`, `camps/`, `mines/`, `patrols/`. Lo del cliente va en `gabriel.dgm.client`.
  - `mobs/`: en la raíz solo `ModMobs` y `DungeonMobEntity`. Lo compartido va en `ai/`, `combat/` y `effects/`; cada mob, con sus goals y proyectiles, en `goblin/<mob>/` o `luminar/<mob>/`; el ganado pacífico, en `livestock/`.
  - `items/`: en la raíz solo `ModItems` y `ModItemGroup`. El resto en `loot/`, `manacore/`, `farm/` (comida de la granja de la cueva) y `gear/` (con `armor/`, `weapons/` y `stats/`).
  - `client/mobs/` replica las subcarpetas de `mobs/`: cada renderer va en la de su entidad. Los del equipo van en `client/gear/`.
- Código e identificadores en inglés. Textos para el jugador: en el código en inglés y con traducción en `assets/dungeonmanager/lang/es_es.json` y `en_us.json`.
- Commits: `feat:…`, `fix:…`, `refactor:…`, `docs:…`, con descripción en español. Haz commit solo cuando te lo pida. El vault tiene su propio git: no lo confirmes salvo que te lo pida.
- **Versión del jar:** cada implementación sube `version` en `gradle.properties` (de ahí sale el nombre del jar y la versión de `fabric.mod.json`). Usa versionado semántico: `feat` sube el minor (`1.1.0` → `1.2.0`); `fix` y `refactor` suben el patch (`1.1.0` → `1.1.1`); `docs` no cambia la versión. Súbela una sola vez por cambio o commit, no en cada iteración dentro del mismo cambio.
- **Documentar en el vault**, en el mismo cambio, siguiendo "Cómo usar esta bóveda" de `Inicio.md`:
  - Al planificar o terminar una fase: su nota en `Fases/` (desde `Plantillas/Plantilla fase.md`, con "Decidido al planificar", "Terminado cuando" y los enlaces Anterior/Siguiente) y su fila en la tabla del roadmap.
  - Cada mob nuevo: su nota en `Mobs/` (desde `Plantillas/Plantilla mob.md`) y su fila en `Mobs/Mobs.md`.
  - Sistemas nuevos o cambiados: su nota en `Sistemas/` y el índice `Inicio.md`.
  - Imágenes en `Adjuntos/`. Enlaces con `[[Nota]]`.
- Si cambia el comportamiento visible del mod, actualiza también el `README.md` (en lenguaje de usuario, sin JSON, NBT, clases ni cifras de IA).

## Ramas (git flow)

- Solo hay dos ramas fijas: `main` y `develop`. Cada fase o trabajo va en su rama `feature/fase-N` (o `feature/<tema>`) creada desde `develop`.
- **Al terminar cada fase o trabajo, fusiónalo en `develop`**: el usuario ejecuta `./gradlew runClient` desde `develop`, así que todo lo terminado tiene que estar ahí para poder probarlo. No lo dejes solo en la rama de la fase.
- `develop` → `main` solo después de que el usuario lo haya probado en el juego y lo pida.
- Si hay otras fases en curso (otras ramas, cambios sin commit), no cambies de rama ni toques su trabajo sin preguntar.

## Cómo trabajar

- **Usa el modo plan** antes de cualquier cambio que toque más de 2–3 archivos. Presenta el plan y espera a que lo apruebe.
- Trabaja **una fase de un roadmap cada vez**. No adelantes trabajo de fases siguientes.
- Si una decisión de diseño no está clara (aspecto visual, valores por defecto, qué stats exponer…), **pregunta** en lugar de suponer.
- Verifica siempre compilando: `./gradlew build`. Para probar en el juego, el usuario ejecuta `./gradlew runClient` o el servidor. Indica siempre qué hay que probar a mano.
- Responde en español.
