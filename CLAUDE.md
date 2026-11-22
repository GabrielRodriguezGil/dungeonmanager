# Dungeon Manager: pautas para Claude Code

Este archivo se carga automáticamente en cada sesión. Contiene las reglas **permanentes** del proyecto. El plan de trabajo por fases está en dos roadmaps independientes: [doc/roadmap.md](doc/roadmap.md) (principal: cúmulo de maná y goblins) y [doc/roadmap_church.md](doc/roadmap_church.md) (expansión de la iglesia: facción Luminar). Cuando el usuario pida una fase, confirma de qué roadmap es. El diseño de la progresión (pisos, escalado, loot, equipo y crafteo) está en [doc/progresion.md](doc/progresion.md): léelo antes de tocar loot, stats por piso o ítems nuevos.

## Proyecto

- Mod **Fabric para Minecraft 1.20.1**, Java 17, Yarn `1.20.1+build.10`, Fabric API `0.92.6+1.20.1` (la misma versión que el modpack; no la subas) y **GeckoLib 4.7.4** (incluido en el modpack y aprobado como dependencia).
- La instancia local del modpack para consultar versiones y mods está en `%USERPROFILE%/curseforge/minecraft/Instances/Prominence_ II Hasturian Era/`.
- Destino: **servidor dedicado** con el modpack *Prominence II RPG: Hasturian Era 3.9.12*. El mod va instalado también en los clientes.
- Objetivo: crear dungeons (regiones del mundo) con spawns de **mobs propios del mod**, configurados desde una GUI.
- Para entender el funcionamiento actual, lee el [README.md](README.md).
- [doc/firstInstructions.md](doc/firstInstructions.md) es el encargo original. Sus reglas de compatibilidad siguen vigentes, pero **lo que diga este archivo tiene prioridad**. En concreto, ya **no** hay que mantener comandos de gestión.

## Decisiones ya tomadas (no reabrir sin preguntar)

- **Toda la gestión se hace desde la GUI.** El único comando es `/dungeon`, que abre la interfaz (op nivel 2). No añadas más comandos.
- El atajo de teclado de la GUI existe, pero **sin tecla por defecto**.
- **El servidor es la autoridad.** Todo lo que envía el cliente se valida en el servidor (rangos, permisos, existencia de entidades/dungeons).
- Los datos se guardan en `<mundo>/dungeon_manager.json` (Gson). Cualquier campo nuevo debe tener un valor por defecto, para que los JSON antiguos se sigan cargando.
- Los mobs del mod heredan de `DungeonMobEntity`: no aparecen de forma natural, no hacen despawn y se animan con GeckoLib (con las animaciones `idle`, `walk` y `attack`).
- **Balance:** los mobs definitivos se equilibran para jugadores de Prominence de nivel 50–65 (200–300+ PV y golpes de ~170). Las stats de vanilla se quedan muy cortas. Ver la sección "Balance objetivo" de `doc/roadmap.md` antes de fijar stats.
- Las estadísticas personalizables (vida, daño, etc.) solo se aplican a **mobs del namespace `dungeonmanager`**, nunca a mobs vanilla ni de otros mods.

## Reglas de compatibilidad (modpack grande)

1. Nada de mixins salvo que sea imprescindible. Si lo es, justifícalo y pregunta antes.
2. No modificar comportamientos globales: generación natural de mobs, atributos de mobs ajenos, combate, progresión.
3. No añadir dependencias nuevas (por ejemplo GeckoLib) sin preguntar antes y sin comprobar que la versión es compatible con el modpack.
4. Todo identificador, registro y recurso va en el namespace `dungeonmanager`.
5. El código del cliente (pantallas, renderers, modelos) va en `src/client/`. Ninguna clase de `src/main/` puede importar clases solo de cliente.
6. No afirmes que algo es compatible o que funciona en el juego si no se ha probado. Distingue entre "compila" y "probado en el juego".

## Convenciones

- Paquete base `gabriel.dgm`: `command/`, `model/`, `network/`, `storage/`, `items/`, `mobs/`, `blocks/`. Lo del cliente va en `gabriel.dgm.client`.
- Código e identificadores en inglés. Textos para el jugador: en el código en inglés y con traducción en `assets/dungeonmanager/lang/es_es.json` (y `en_us.json` cuando se creen).
- Commits: `feat:…`, `fix:…`, `refactor:…`, `docs:…`, con descripción en español. Haz commit solo cuando te lo pida.
- Si cambia el comportamiento visible del mod, actualiza el `README.md` en el mismo cambio.
- **Versión del jar:** cada implementación sube `version` en `gradle.properties` (de ahí sale el nombre del jar y la versión de `fabric.mod.json`). Usa versionado semántico: `feat` sube el minor (`1.1.0` → `1.2.0`); `fix` y `refactor` suben el patch (`1.1.0` → `1.1.1`); `docs` no cambia la versión. Súbela una sola vez por cambio o commit, no en cada iteración dentro del mismo cambio.

## Cómo trabajar

- **Usa el modo plan** antes de cualquier cambio que toque más de 2–3 archivos. Presenta el plan y espera a que lo apruebe.
- Trabaja **una fase de un roadmap cada vez**. No adelantes trabajo de fases siguientes.
- Si una decisión de diseño no está clara (aspecto visual, valores por defecto, qué stats exponer…), **pregunta** en lugar de suponer.
- Verifica siempre compilando: `./gradlew build`. Para probar en el juego, el usuario ejecuta `./gradlew runClient` o el servidor. Indica siempre qué hay que probar a mano.
- Responde en español.
