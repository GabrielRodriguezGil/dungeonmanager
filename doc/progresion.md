# Progresión de la dungeon

Documento de diseño, no de fases. Recoge cómo crece la dungeon hacia abajo (pisos, escalado, loot, equipo y crafteo). Las fases que lo implementan se apuntan en [roadmap.md](roadmap.md). Lo marcado como **Por decidir** se pregunta al usuario al planificar la fase correspondiente.

## Visión

- La dungeon es un cúmulo de maná al estilo *DanMachi*. El objetivo es llegar hasta el **piso 100**, con pisos cada vez más grandes y con ecosistemas propios. Habrá muchos tipos de monstruos.
- **Todo el loot es del mod** y se puede vender en el gremio del servidor, a través del mod de economía. No hay oro, esmeraldas ni otros drops vanilla.
- **La dungeon se retroalimenta:** lo que se consigue en un tramo de pisos sirve para pasar el siguiente. A partir del piso 10, el equipo del modpack base ya no basta.
- **Sin healers ni armas de curación.** La supervivencia se basa en la **regeneración de vida por segundo** que da la armadura, sobre todo la de los tanques.
- Se juega en grupo, con clases: tanque, warrior, ranger, asesino y mago.

---

## 1. Pisos

- **Un piso = una dungeon del mod**: la selección grande que contiene campamentos, minas y spawns.
- Por la altura máxima del mundo, los pisos se reparten en **varias torres** (unos 10 pisos por torre). Al final de una torre, un teletransporte lleva a lo alto de la siguiente. El jugador no lo nota, porque nunca ve el exterior.
- Como las dungeons no saben qué piso son, se añade un campo **Piso** (número) en cada dungeon:
  - Por defecto, sin piso, para que los JSON antiguos sigan funcionando igual y no escalen.
  - Si un piso no cabe en una sola selección, varias dungeons pueden llevar el mismo número.
- **Tramo** = bloque de 5 pisos (1–5, 6–10…), con un boss al final de cada tramo. **Estrato** = bloque de 10 pisos, que marca el grado de los núcleos.

## 2. Escalado por piso

Los mobs del namespace `dungeonmanager` que aparecen en una dungeon con piso multiplican sus stats base de forma **compuesta**: cada piso sube un porcentaje respecto al anterior. La **vida sube más que el daño**, para que las peleas duren.

Implementado en la fase 19 (1.13.0). Valores por defecto, **configurables** sin recompilar ni reiniciar:

| Piso | Vida (+6 % por piso) | Daño (+3 % por piso) | Regeneración (+3 % por piso) |
|---|---|---|---|
| 1 | ×1 | ×1 | ×1 |
| 10 | ×1,7 | ×1,3 | ×1,3 |
| 20 | ×3,0 | ×1,75 | ×1,75 |
| 50 | ×17 | ×4,3 | ×4,3 |
| 100 | ×321 | ×19 | ×19 |

- El multiplicador de Prominence por nivel tiene techo (×10 a nivel 65). A partir de ahí, que el daño escale depende solo de nosotros.
- **Decidido (fase 19):**
  - Porcentajes de partida: **vida +6 %, daño +3 %**.
  - **La regeneración también escala**, con su propio porcentaje (**+3 %** por defecto): se nota, pero sube mucho menos que la vida, así que no se dispara. **La armadura no escala.**
  - Configuración **global**, desde la **GUI** (botón ⚙ de `/dungeon`), guardada en `<mundo>/dungeon_manager_settings.json`. Cada porcentaje va de 0 a 50 %.
  - **Pestaña Stats × piso:** el valor de la pestaña Stats es la base del spawn y el piso la multiplica (vida 400 en el piso 10 → ~676). Así, un campamento copiado a otro piso escala solo.
  - Solo se multiplica el **valor base** de los atributos: los bonus de otros mods (DAS…) no.
  - Se aplica al aparecer el mob, que guarda el piso en su NBT (`DungeonFloor`) para el grado del núcleo. Los refuerzos del Berserker heredan su piso.

### El escalado no basta: el daño base sube con cada tipo de mob

**Probado en el juego (fase 19):** un goblin en el piso 20 quita **~20 por golpe** a un jugador con 13 de armadura y Protección V completa. Es demasiado poco: en el piso 20, el usuario espera que cada jugador tenga **3000–5000 de vida**.

**Decisión del usuario:**
- Cada tramo de pisos tiene **sus propios mobs** (no habrá goblins en el piso 20).
- Los mobs de pisos más profundos tienen **más daño base** que los anteriores. No pueden tener el daño base de un goblin y depender solo del escalado por piso.
- El escalado por piso se aplica **encima** de ese daño base, para la subida gradual dentro de un tramo y entre tramos.
- Al diseñar un mob nuevo, su daño base (y su vida base) se fija pensando en la **vida y las defensas que tendrá el jugador en esos pisos** con el equipo de la dungeon (sección 4), no en el balance de nivel 50–65 de los goblins.
- **Por decidir:** una tabla de referencia de daño y vida base por tramo, para que cada mob nuevo parta de ella. Se hará cuando se diseñen los mobs y el primer set de equipo.

## 3. Loot

### Núcleos de maná

Como los monstruos están hechos de maná, **todos sueltan un núcleo** al morir. Cada combinación de **tamaño × grado** es un **ítem distinto**, para que la economía pueda poner un precio a cada uno.

- **Tamaño**, según el rango del mob: **diminuto** (normal), **pequeño** (élite o tanque, como el Great Goblin o el gran minero), **mediano** (miniboss, como el Berserker o los jefes de campamento) y **grande** (boss de tramo).
- **Grado (condensación)**, según el **piso donde aparece el mob**, no según el tipo de mob. Cambia cada estrato de 10 pisos:

| Pisos | Grado |
|---|---|
| 1–10 | Turbio |
| 11–20 | Opaco |
| 21–30 | Claro |
| 31–40 | Puro |
| 41–50 | Brillante |
| 51–60 | Radiante |
| 61–70 | Prismático |
| 71–80 | Astral |
| 81–90 | Arcano |
| 91–100 | Primordial |

- 4 tamaños × 10 grados = 40 ítems: el mismo modelo por tamaño, con otro color y otra intensidad de brillo por grado.
- El mob guarda al aparecer el piso de su dungeon, y al morir suelta el núcleo de ese grado. Un mob sin piso suelta grado Turbio.
- **Implementado en la fase 20a (1.14.0):**
  - Los ids son `mana_core_<tiny|small|medium|large>_<murky…primordial>`, y los nombres de los grados son definitivos.
  - Cada grado tiene su color, del gris-marrón turbio al blanco primordial (el prismático va cambiando), y brilla más cuanto más profundo.
  - El grado lo elige la función de loot `dungeonmanager:mana_core_grade`.
  - **Tamaños:**
    - Diminuto: goblin, arquero, minero, chamán y acólito; desde la fase 21, también el ballestero y el piromante.
    - Pequeño: Great Goblin y gran minero; desde la fase 23a, también el goblin jinete de lobo.
    - Mediano: Berserker.

### Piezas de cada mob

Además del núcleo, cada mob suelta **partes propias** de su cuerpo: de cada goblin, por ejemplo, orejas, colmillos o tela; de un dragón, garras, escamas o cuernos. Las **armas y objetos** de los mobs (la daga oxidada, la gema del chamán, el hacha del Berserker…) van sobre todo a los **cofres** (ver "Cofres"). El mob que lleva un arma también puede soltarla al morir, con **probabilidad baja**.

- Son los materiales de las recetas de la forja (sección 5) y también se venden.
- Las piezas tienen que alcanzar para los sets de **todas las clases** del tramo (sección 4).
- **Implementado en la fase 20b (1.15.0):**
  - Las armas son solo material y venta: no pegan y se apilan de 16 en 16.
  - El color del nombre va por tipo: partes en blanco, armas en amarillo y tesoros en aguamarina.
  - Los pesos están en `doc/tools/generate_loot_tables.py`.
  - **Partes.** Saqueo suma +1.
    - Oreja de goblin: goblin, arquero, minero y chamán; desde la fase 21, también el ballestero y el piromante, y desde la 23a, el jinete de lobo.
    - Colmillo de lobo (1–2): goblin jinete de lobo (fase 23a).
    - Colmillo de gran goblin: Great Goblin y gran minero.
    - Trofeo de calaveras, más orejas: Berserker.
  - **Armas:** daga oxidada, arco roto, pico mellado, gema del chamán, garrote, lámpara, broca y hacha del Berserker.
    - El mob las suelta con un 5 % (normales), un 10 % (élite) o un 25 % (Berserker).
    - Saqueo suma +1 % por nivel.
- **Fase 21 (1.16.0 y 1.17.0):** los goblins menos comunes del piso 2 en adelante sueltan su arma al **8 %**: la **ballesta goblin** (ballestero) y la **brasa eterna** (piromante). Las dos salen también en los cofres de campamento y de boss, **solo del piso 2 al 5**.
- **Fase 23a (1.19.0):** el **goblin jinete de lobo** (patrullero de los pisos 3–5) suelta su **lanza goblin** al **8 %** (+1 % por Saqueo). La lanza sale también en los cofres de campamento y de boss, **solo del piso 3 al 5**.
- **Por decidir:** las piezas de los mobs de los tramos siguientes.

### Cofres

Los cofres de campamento y de boss son **tesoros**, no un segundo drop del mob:

- **No dan piezas del cuerpo de los mobs** (orejas, colmillos, escamas…). Esas solo las suelta el mob al morir.
- **Sí pueden dar armas y objetos que los mobs usan o guardan**: por ejemplo, la daga oxidada o el arco roto de los goblins.
- Además, tesoros propios: objetos de valor para vender y, en el futuro, otros que encajen con el piso.
- Esto vale también para las zonas de criaturas que no son una "raza" con campamento (por ejemplo, los grifos): su cofre es un tesoro escondido, no un saco de partes de grifo.
- **Los cofres no dan núcleos de maná**: los núcleos solo salen al matar mobs. Excepción temática: los cofres de los campamentos de mineros pueden dar **fragmentos de maná** (el material de los cristales de las minas), que no son núcleos.
- **Implementado en la fase 20b (1.15.0):**
  - **Premio garantizado en los cofres de boss:** gema en bruto, hacha del Berserker o ídolo.
  - **Tesoros del tramo goblin (pisos 1–5):** moneda goblin, anillo robado, cáliz abollado, gema en bruto e ídolo goblin de oro. Del piso 1 al 5 hay más cantidad y más probabilidad de lo raro.
  - **Cofres de los campamentos de mineros:** tienen loot tables propias (`goblin_mine_camp_floor1–5`) y son los únicos con fragmentos de maná.
- **Por decidir:** los tesoros de los tramos siguientes.

## 4. Equipo por clases

- **Un set por tramo y por clase:** tanque, warrior, ranger, asesino y mago. Cada set lleva armadura y, según la clase, arma.
- Los materiales salen de ese tramo, y el set está pensado para pasar el **siguiente**: lo del 1–5 para el 6–10, y lo del 6–10 para el 11–15 o incluso el 16.
- **A partir del piso 10**, los sets de la dungeon tienen que superar a lo mejor del modpack. El escalado de la sección 2 hace que sin ellos no se pueda pasar.
- **Regeneración de vida por segundo** en la armadura, en lugar de curación. Los tanques tienen la más alta.
  - Es un atributo propio del mod que el servidor aplica cada tick, sin mixins.
  - Antes de crearlo, hay que comprobar si `puffish_attributes`, `zenith_attributes` o `eternal_attributes` del modpack ya tienen uno usable.
- **Por decidir:**
  - Qué da cada clase (armadura, vida, regeneración, daño mágico, daño a distancia…).
  - Cómo encaja con las clases y atributos de Prominence (*SimplySkills*, *extraspellattributes*).

## 5. Forja de maná (crafteo)

Es un **proceso de infusión**, no un crafteo normal:

- Se depositan **grandes cantidades** de materiales: por ejemplo, 40 telas, 50 orejas y unas cuantas garras. Las cantidades no caben en una cuadrícula de crafteo, así que el bloque guarda contadores propios.
- Cuando están todos, la forja hace una **animación** de unos segundos (GeckoLib, partículas, sonido) y da la pieza.
- **Recetas en JSON (datapack)**, para ajustar cantidades sin recompilar.
- **Rol de herrero:** la forja **no se puede craftear**. Solo se obtiene desde el creativo, y el staff se la da a los jugadores herreros del roleplay.
- **Por decidir:**
  - Si la forja se puede romper o mover en supervivencia (si se rompe y suelta el bloque, alguien podría quitársela al herrero).
  - Si las recetas necesitan un **plano** de la pieza (por ejemplo, que suelte el boss del tramo) o si se eligen en la propia forja.
  - Si el proceso tarda más que la animación.

## 6. Estilo visual de los ítems

- **Los ítems son pixel art detallado de 32×32**, al estilo de las armas bonitas del modpack: sombreado con rampas de color, brillos, contorno y texturas (óxido, veta, vendas…). Cuadra mejor con la estética de Minecraft.
- **Decidido por el usuario en la fase 20b**, después de probar en el juego modelos 3D con GeckoLib para los núcleos y el loot: no convencían. GeckoLib queda para los mobs (y, si hace falta, para bloques animados como la forja).
- Los sprites salen de `doc/tools/generate_item_sprites.py` y se pueden retocar a mano. El brillo es un halo semitransparente pintado en el propio sprite. Si hace falta movimiento, se usa una textura animada (`.mcmeta`), como en el núcleo prismático.
- **El color del nombre va por tipo:** partes en blanco, armas en amarillo, tesoros en aguamarina y núcleos del color de su grado.
