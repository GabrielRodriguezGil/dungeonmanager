# Roadmap de la Iglesia (Luminar)

Segunda línea de desarrollo de Dungeon Manager, **independiente del [roadmap principal](roadmap.md)** (el cúmulo de maná y sus goblins). Es como una **expansión** del mod: la facción **Luminar, "La Purificación"**, con sus mini instancias de dungeon (la iglesia) y sus enemigos.

Las reglas generales están en [CLAUDE.md](../CLAUDE.md) y el balance de stats en la sección "Balance objetivo" del [roadmap principal](roadmap.md). Al pedir trabajo, indica **roadmap y fase**: por ejemplo, "roadmap de la iglesia, fase 2".

Estado: ✅ hecha · 🔄 en curso · ⏳ pendiente · 💬 por definir

| # | Fase | Rango | Estado |
|---|---|---|---|
| 1 | Acólito de la Luz | Normal | ✅ |
| 2 | Guardia Luminar | Normal | ⏳ **siguiente** |
| 3+ | Inquisidor, Fanático de la Luz, Caballero Purificador, Sacerdote de Luminar, Arconte de la Luz | Élite / Mini boss / Boss | 💬 |

**Convenciones de la expansión:**
- Los assets van en subcarpetas `luminar/`: `geo/entity/luminar/`, `animations/entity/luminar/` y `textures/entity/luminar/`. Las entidades usan el prefijo `luminar_` (`dungeonmanager:luminar_<nombre>`).
- Los modelos, texturas y animaciones se generan con scripts Python en `doc/tools/` (`generate_luminar_<nombre>.py`), siguiendo la imagen de referencia del usuario: túnicas o armaduras blancas con ribetes dorados y luz dorada brillante (glowmask).
- Se reutiliza lo que ya existe: `DungeonMobEntity`, `KiteGoal` + `StaffStriker` (mobs a distancia) y `LightBoltEntity` (proyectil de luz).
- Para cada mob se decide: nombre y concepto, comportamiento, stats base, drops y aspecto (lo más parecido posible a la imagen).

---

## Fase 1: Acólito de la Luz ✅

**Contexto:** primera criatura de la mini dungeon **Luminar**, una instancia pequeña aparte del cúmulo de maná.

### Acólito de la Luz (`dungeonmanager:luminar_acolyte`, "Light Acolyte" en inglés)
- Modelo, texturas y animaciones generados con `doc/tools/generate_luminar_acolyte.py` y `generate_luminar_acolyte_animations.py` (idle, walk, attack = bastonazo, cast = disparo).
- Mob a distancia: mantiene ~12 bloques (`KiteGoal`, compartido con el chamán vía `StaffStriker`), dispara un proyectil de luz (`dungeonmanager:light_bolt`) cada ~2,5 s y da un bastonazo si lo arrinconan.
- Stats: 200 PV, daño 3 (escala vanilla), velocidad 0,27, armadura 2.

**Terminado cuando:**
- [x] idle, walk, attack y cast se ven bien en el juego y el báculo queda en la mano.
- [x] Dispara a ~12–16 bloques, el proyectil brilla, deja estela y hace daño.
- [x] Retrocede si te acercas y da el bastonazo si lo arrinconas.
- [x] El proyectil no daña a otros mobs del mod; el chamán sigue igual tras el refactor.
- [ ] Funciona en el servidor dedicado.

---

## Fase 2: Guardia Luminar ⏳

**Referencia (imagen del usuario):** caballero con armadura blanca y dorada, yelmo cerrado con una púa alta, espada en la mano derecha y escudo con una cruz dorada en la izquierda. Rango **normal**.

**Por definir antes de empezar (preguntar al usuario):**
- Comportamiento: cuerpo a cuerpo, ¿bloquea con el escudo (reduce el daño frontal, empuja con el escudo)?
- Stats base (mob normal de nivel 50–65: ver "Balance objetivo").
- Drops.

**Alcance previsto:** modelo, textura y animaciones (idle, walk, attack + las que pida su habilidad), entidad, IA, registro, huevo, traducciones, README y versión.

**Terminado cuando:** *(se concreta al planificar la fase)*

---

## Fases siguientes 💬

El resto de la facción, según la imagen de referencia:
- **Élite:** Inquisidor y Fanático de la Luz.
- **Mini boss:** Caballero Purificador y Sacerdote de Luminar.
- **Boss:** Arconte de la Luz.
- **La iglesia:** cómo se montan y se usan las mini instancias de dungeon. El usuario lo explicará más adelante.
