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

## 3. Loot

### Núcleos de maná

Como los monstruos están hechos de maná, **todos sueltan un núcleo** al morir. Cada combinación de **tamaño × grado** es un **ítem distinto**, para que la economía pueda poner un precio a cada uno.

- **Tamaño**, según el rango del mob: **diminuto** (normal), **pequeño** (élite o tanque, como el Great Goblin o el gran minero), **mediano** (miniboss, como el Berserker o los jefes de campamento) y **grande** (boss de tramo).
- **Grado (condensación)**, según el **piso donde aparece el mob**, no según el tipo de mob. Cambia cada estrato de 10 pisos:

| Pisos | Grado (provisional) |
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

### Piezas de cada mob

Además del núcleo, cada mob suelta **partes propias** de su cuerpo: de cada goblin, por ejemplo, orejas, colmillos o tela; de un dragón, garras, escamas o cuernos. Las **armas y objetos** de los mobs (la daga oxidada, la gema del chamán, el hacha del Berserker…) van sobre todo a los **cofres** (ver "Cofres"). El mob que lleva un arma también puede soltarla al morir, con **probabilidad baja**.

- Son los materiales de las recetas de la forja (sección 5) y también se venden.
- Las piezas tienen que alcanzar para los sets de **todas las clases** del tramo (sección 4).
- **Por decidir:** la lista concreta de cada mob. La primera propuesta para los goblins:
  - Una oreja común a todos los goblins normales.
  - Un colmillo para los grandes.
  - Una pieza rara de arma por mob.
  - Un trofeo de calaveras para el Berserker.

### Cofres

Los cofres de campamento y de boss son **tesoros**, no un segundo drop del mob:

- **No dan piezas del cuerpo de los mobs** (orejas, colmillos, escamas…). Esas solo las suelta el mob al morir.
- **Sí pueden dar armas y objetos que los mobs usan o guardan**: por ejemplo, la daga oxidada o el arco roto de los goblins.
- Además, tesoros propios: objetos de valor para vender y, en el futuro, otros que encajen con el piso.
- Esto vale también para las zonas de criaturas que no son una "raza" con campamento (por ejemplo, los grifos): su cofre es un tesoro escondido, no un saco de partes de grifo.
- **Los cofres no dan núcleos de maná**: los núcleos solo salen al matar mobs. Excepción temática: los cofres de los campamentos de mineros pueden dar **fragmentos de maná** (el material de los cristales de las minas), que no son núcleos.
- **Por decidir:** qué tesoros hay en cada tramo.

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

- **Todos los ítems nuevos del mod son modelos 3D con GeckoLib**, no pixel art plano: núcleos, piezas, armas, armaduras y la forja. Si hacen falta, con animaciones (por ejemplo, armas con efectos) y con brillo (*glowmask*), como los cristales de maná.
- **Modelos de cubos** (estilo Blockbench, el formato de GeckoLib), como los mobs actuales. Por ejemplo, un núcleo de maná son cubitos que forman un rombo, con textura detallada y brillo.
- En el inventario, el icono es el propio modelo 3D renderizado.
