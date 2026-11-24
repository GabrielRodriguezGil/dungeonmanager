# Roadmap de Dungeon Manager

Plan por fases. Cada fase incluye su objetivo, el alcance, los criterios para darla por terminada y un **prompt listo para pegar en Claude Code en modo plan**. Las reglas generales están en [CLAUDE.md](../CLAUDE.md) y no hace falta repetirlas en los prompts.

> La facción **Luminar** (la iglesia, mini instancias de dungeon) tiene su propio roadmap: [roadmap_church.md](roadmap_church.md).
>
> El diseño de la **progresión** (pisos, escalado, núcleos de maná, loot, sets por clase y forja de maná) está en [progresion.md](progresion.md). Las fases que lo implementen se apuntan aquí.

Estado: ✅ hecha · 🔄 en curso · ⏳ pendiente · 💬 por definir

| # | Fase | Estado |
|---|---|---|
| 0 | Gestión solo por GUI (`/dungeon` abre la interfaz) | ✅ |
| 1 | Rediseño de la interfaz | ✅ |
| 2 | Base de mobs propios + primer mob de prueba | ✅ |
| 3 | Estadísticas personalizadas por spawn desde la GUI | ✅ |
| 4 | Goblin arquero | ✅ |
| 5 | Great Goblin (mini boss) | ✅ |
| 6 | Goblin minero (pico) | ✅ |
| 7 | Goblin minero grande (taladro) | ✅ |
| 8 | Minas regenerables | ✅ |
| 9 | Goblin chamán (círculos mágicos: erupción y raíces) | ✅ |
| 10 | Mena de maná (cristales de maná y mana shards) | ✅ |
| 11 | Primera prueba en el servidor dedicado | ✅ |
| 12 | Goblin guerrero definitivo y Great Goblin como tanque | ✅ |
| 13 | Campamentos (spawns agrupados que se limpian y reinician juntos) | ✅ |
| 14 | Cofre de campamento (se desbloquea al limpiarlo, loot por jugador) | ✅ |
| 15 | Goblin Berserker (miniboss del piso 1) | ✅ |
| 16 | Campamentos cerrados (los mobs no salen del área) y reinicio de combate | ✅ |
| 17 | Zonas de boss (tipo de campamento, barra de vida sin número) | ✅ |
| 18 | Reloj holográfico (tiempo para que reaparezca un campamento o boss) | ✅ |
| 19 | Pisos y escalado por piso | ✅ |
| 20a | Loot del mod: núcleos de maná y fuera el loot vanilla de los mobs | ✅ |
| 20b | Loot del mod: partes del cuerpo, armas de los mobs y tesoros de los cofres | ✅ |
| 21a | Goblin ballestero | ✅ |
| 21b | Goblin piromante | ✅ |
| 22 | Autocompletado de loot tables en la GUI del campamento | ✅ |
| 23a | Goblin jinete de lobo: modelo y animaciones (idle, walk) | ✅ |
| 23b | Goblin jinete de lobo: ataques y habilidades | ✅ |
| 24 | Rutas de patrulla diseñadas a mano en la GUI | ✅ |
| 25+ | Boss del piso 5 | 💬 |

> **Orden:** la fase 2 va antes que la 3 porque, para personalizar las stats de "nuestros mobs", primero tiene que existir al menos uno con el que probar.

---

## Balance objetivo (aplica a todos los mobs definitivos)

El goblin de prueba (16 PV, 3 de daño) pasó a ser el goblin guerrero definitivo en la fase 12. Los mobs definitivos tienen que estar equilibrados para el nivel real del grupo en Prominence II:

- Jugadores entre **nivel 50 y 65**, con **200–300+ de vida**.
- Daño de los jugadores: por ejemplo, una ballesta que hace **~170 por flecha**.
- La **primera zona** de la dungeon tiene que ser un reto ya a ese nivel. Si los mobs tienen stats de vanilla, el grupo pasa sin despeinarse.
- Más adelante habrá armas y armaduras del mod que harán escalar al jugador rápido, así que el balance se revisará entonces.

**Datos del modpack** (sacados de la instancia local):
- **AttributeFix** sube los límites vanilla: vida y daño hasta 10 000 000, armadura hasta 100 y dureza hasta 20. Los rangos de validación de la fase 3 **no** deben limitar la vida a 1024 (el límite vanilla).
- **Custom Entity Attributes** (de Prominence) aplica a *todos* los mobs, incluidos los nuestros, **+3 de daño y +15 % de velocidad de ataque en el Nether** y **+5 de daño y +20 % en el End**. En el Overworld no suma nada globalmente. Hay que tenerlo en cuenta si una dungeon está en esas dimensiones.

**Daño real que recibe un jugador** (medido en el juego con un diagnóstico, en la fase 4):

```
daño final ≈ (daño base del mob + DAS) × nivel × dificultad, y después armadura
```

| Factor | Valor |
|---|---|
| **DAS** (*SimplySkills*) | Suma stats a todos los mobs según el nivel de los jugadores cercanos. Con jugadores de nivel ~50: **+3,6 de daño**, **+38,4 de vida**, +1,2 de armadura y +1,2 de dureza. |
| **Nivel** (*Prominent Talents*, `LevelScaleDamageMixin`) | Todo daño de un mob a un jugador se multiplica por **1 + (nivel − 1) × 9/63**: ×8 a nivel 50 y ×10,1 a nivel 65. Es la contrapartida de los +4 PV por nivel ("Player Level Health Gain"). |
| **Dificultad** | En difícil: ×1,5 de vanilla y ×1,3 de `Prominent`, unos ×1,95 en total. En normal, ×1. |

- Ejemplos a nivel 50 en difícil (factor total ×15,6): un zombi vanilla (3 + 3,6 de DAS) pega **103** antes de la armadura, y un esqueleto unos 94 por flecha.
- **Consecuencia:** el **daño** base de nuestros mobs tiene que ser de **escala vanilla** (unos 2–6), porque Prominence ya lo escala con el nivel del jugador. Un daño de 25 se convierte en unos 450 en difícil, que es un one-shot.
- La **vida** sí hay que subirla: el escalado por nivel solo afecta al daño que reciben los jugadores, no al que hacen.

**Más datos medidos** (fase 6, con el diagnóstico `[DGM-DIAG]`, en difícil, con 20 de armadura y 8 de dureza):
- **El DAS suma +3,6 fijos**, así que el daño base tiene un suelo:
  - Base 0: unos 47 netos por golpe.
  - Base 1: unos 59.
  - Base 4: unos 100.
  - En difícil no se puede llegar a "aguantar 8–12 golpes" con 220 PV. Para un mob normal, el daño base útil es **1–2**.
- **La armadura apenas reduce:** con golpes de 70–120, 20 de armadura solo quita un **~16–17 %** (la fórmula vanilla pierde fuerza con golpes grandes). Por eso, ignorar la armadura por sí solo no es una habilidad que se note.
- **Nuestros tipos de daño propios reciben el mismo escalado** que el `mob_attack` vanilla (nivel y dificultad).
- **Críticos externos:** algún golpe cuerpo a cuerpo entra ×1,5 más fuerte (107,6 en lugar de 71,8) sin que lo haga nuestro mod. Parece un crítico de otro mod del modpack; no se sabe cuál.
- El nivel que cuenta es el de Prominence, no el nivel de experiencia vanilla (en el log salía `xpLevel=1` con el multiplicador ×8).

**Método propuesto:** antes de fijar las stats de un mob definitivo, medir en el juego a un jugador típico del grupo (vida, armadura, dureza y daño por golpe; con `/attribute @s minecraft:generic.armor get`, etc.). Con eso se decide cuánto tiene que durar el combate, por ejemplo:
- Un mob normal aguanta 3–5 golpes del arma principal.
- Un jugador aguanta 8–12 golpes de un mob normal.

De ahí salen la vida y el daño base, que se definen en el código del mob. Después, la fase 3 permite subir o bajar las stats de cada spawn desde la GUI, sin recompilar, para afinar cada zona de la dungeon.

---

## Fase 1: Rediseño de la interfaz

**Objetivo:** que la GUI (`DungeonManagementScreen`) parezca una herramienta profesional y no una lista de botones sueltos. Además, tiene que dejar sitio para el panel de estadísticas de la fase 3.

**Problemas actuales** (detectados al revisar el código):
- Todo está colocado con píxeles fijos (`26`, `54`, `80`…), así que con escalas de GUI pequeñas o grandes se solapa o se sale.
- Los campos X/Y/Z se usan **a la vez** para las esquinas de la selección y para la posición del spawn, lo que confunde.
- Las listas de dungeons y spawns son texto plano sin un estado seleccionado claro.
- Solo hay un mensaje de estado y no distingue entre errores y éxitos.

**Alcance:**
- Distribución por paneles: una barra lateral con las dungeons y un panel principal con los detalles de la dungeon seleccionada y sus spawns.
- Separar la sección "Región / selección" de la sección "Spawn".
- Etiquetas visibles en todos los campos (no solo el texto de ayuda), una fila seleccionada resaltada y spawns desactivados que se vean atenuados.
- Mensajes de estado con color: verde si todo va bien y rojo si hay error.
- Diseño adaptable al tamaño de la ventana y a la escala de la GUI (mínimo 1280×720 con escala 3).
- Solo componentes vanilla (`Screen`, widgets, `DrawContext`). Sin librerías de GUI externas.
- **No cambiar** el protocolo de red ni la lógica del servidor en esta fase.

**Terminado cuando:**
- [x] Compila y no hay solapamientos con escala de GUI 2, 3 y 4.
- [x] Todas las acciones actuales siguen funcionando (crear y borrar dungeon, pos1/pos2, añadir, editar, activar y borrar spawn, highlights, refresh).
- [x] Hay hueco previsto para un panel de stats.

**Prompt:**

```text
Fase 1 del doc/roadmap.md: rediseño de la GUI (DungeonManagementScreen).
Actúa como un diseñador/desarrollador senior de interfaces. Primero analiza la pantalla actual y
propón en el plan un boceto en ASCII de la nueva distribución, la paleta de colores y la jerarquía
visual. Inspírate en herramientas de edición profesionales: paneles, encabezados de sección,
estados seleccionados y deshabilitados claros. Solo widgets vanilla; no toques el protocolo de red
ni el servidor. Espera a que apruebe el boceto antes de programar.
```

---

## Fase 2: Base de mobs propios + primer mob de prueba

**Objetivo:** tener la infraestructura para registrar mobs del mod y un primer mob sencillo con el que probar las fases siguientes.

**Alcance:**
- Una clase base común (por ejemplo `DungeonMobEntity extends HostileEntity`) de la que hereden todos los mobs del mod. Es la que "sabe" aplicar stats personalizadas.
- Registro de entidades, atributos por defecto (`FabricDefaultAttributeRegistry`), renderer y modelo en el cliente, huevo de spawn y traducción.
- Mob de prueba: **el goblin**. Claude genera el modelo como proyecto de Blockbench (`.bbmodel`, que es JSON) con su textura de 64×64. El usuario lo abre en Blockbench, lo retoca y lo exporta al formato que se elija abajo. Si el usuario ya tiene su propio `.bbmodel` del goblin, se parte de ese.
- Los mobs del mod **no aparecen de forma natural** en el mundo: solo a través de los spawns de las dungeons.
- La GUI y el servidor deben distinguir los mobs del mod (`dungeonmanager:*`) del resto.

**Decidido: GeckoLib 4.7.4.** Prominence II 3.9.12 ya lo incluye (`geckolib-fabric-1.20.1-4.7.4`), así que no supone ningún requisito extra. Además, el proyecto pasa a compilar contra Fabric API 0.92.6, la misma versión que el modpack. Opciones que se valoraron:
- *Modelo Java vanilla* (`EntityModel`, se exporta desde Blockbench como "Modded Entity"): sin dependencias, pero las animaciones se programan a mano.
- *GeckoLib*: animaciones hechas en Blockbench, mucho más cómodas. Es una dependencia extra; hay que comprobar si Prominence II ya incluye GeckoLib y en qué versión.

**Terminado cuando:**
- [x] El mob de prueba se puede seleccionar en un spawn y aparece en la dungeon.
- [x] Funciona en un servidor dedicado (no hay clases de cliente cargadas en el servidor).
- [x] No aparece de forma natural fuera de las dungeons.

**Prompt:**

```text
Fase 2 del doc/roadmap.md: infraestructura de mobs propios y un mob de prueba.
En el plan, compara usar un modelo Java vanilla frente a GeckoLib. Comprueba si el modpack
Prominence II 3.9.12 trae GeckoLib y en qué versión, y si no puedes comprobarlo, dilo. Recomienda
una opción y pregúntame antes de añadir cualquier dependencia. Diseña la clase base pensando en
que en la fase 3 se le aplicarán stats personalizadas por spawn.
```

---

## Fase 3: Estadísticas personalizadas por spawn

**Objetivo:** al configurar un spawn de un mob del mod, poder ajustar sus estadísticas desde la GUI. Así, un spawn puede sacar goblins normales y otro, en otra zona de la dungeon, un "goblin alfa" con más vida, sin cambiar de modelo.

**Diseño acordado:**
- Cada mob tiene sus **stats base definidas en código** (la clase del mob). Ese es "el goblin normal".
- Cada spawn puede guardar **modificaciones opcionales**. Si un campo se deja vacío, se usa el valor base. Solo se guarda lo que se cambia.
- Stats propuestas:

| Stat | Cómo se aplica |
|---|---|
| Vida máxima | Atributo `generic.max_health` (y se cura al máximo al aparecer) |
| Daño de ataque | `generic.attack_damage` |
| Velocidad | `generic.movement_speed` |
| Armadura / dureza | `generic.armor`, `generic.armor_toughness` |
| Resistencia al empuje | `generic.knockback_resistance` |
| Rango de detección | `generic.follow_range` |
| Regeneración (vida por segundo) | **No existe como atributo vanilla**: se implementa en la clase base del mob y se guarda en su NBT |
| Nombre visible (opcional) | `setCustomName`, por ejemplo "Goblin Alfa" |

- Los atributos vanilla ya se guardan en el NBT de la entidad, así que se conservan al descargar y recargar chunks y al reiniciar el servidor.
- Validación en el servidor con rangos que encajen con AttributeFix del modpack (vida bastante por encima de 1024, armadura hasta 100 y dureza hasta 20). Ver "Balance objetivo".
- En la GUI, el panel de stats solo se activa si la entidad elegida es del namespace `dungeonmanager`.
- Cambiar las stats de un spawn afecta a las **siguientes** oleadas, no a los mobs que ya están vivos.

**Ampliación opcional (más adelante):** si los mismos valores se repiten en muchos spawns, crear **variantes con nombre** (por ejemplo `goblin_alpha` = goblin con vida ×2 y daño ×1,5) que se puedan elegir en lugar de escribir los números cada vez.

**Terminado cuando:**
- [x] Un spawn con vida 60 genera goblins con 60 de vida, y uno sin modificaciones genera goblins con la vida base.
- [x] Las stats se mantienen al reiniciar el servidor (tanto en el JSON como en los mobs vivos).
- [x] Con un mob vanilla o de otro mod, el panel aparece desactivado y el servidor rechaza las stats.
- [x] Un `dungeon_manager.json` antiguo, sin el campo de stats, se sigue cargando bien.

**Prompt:**

```text
Fase 3 del doc/roadmap.md: stats personalizadas por spawn para mobs del namespace dungeonmanager.
Sigue el "Diseño acordado" de esa sección. En el plan, detalla los cambios en SpawnDefinition,
el protocolo de red (GUI_ACTION/GUI_STATE), la validación en el servidor, cómo se aplican las
stats al generar el mob y el panel de la GUI. Mantén la compatibilidad con los JSON antiguos.
```

---

## Visión de la v1

- La primera versión tiene los **5 primeros pisos**: cuevas tipo dungeon, con cuevitas, pobladas de **goblins**.
- Cada **5 pisos hay un boss**. El del piso 5 está por decidir; puede que tenga más relación con los pisos siguientes que con los goblins.
- En los pisos sin boss hay **campamentos con mini boss**: unos 5 goblins normales y un **Great Goblin**, más fuerte, que da más loot o activa un cofre.
- Primero se diseñan los mobs, uno a uno, y después el resto de sistemas.
- **Progresión por equipo:** en cada piso los jugadores irán consiguiendo armaduras del mod mejores (por ejemplo, una armadura de goblin con +10 de vida por pieza). Por eso los mobs tienen que subir de nivel **piso a piso**:
  - El multiplicador de daño de Prominence depende **solo del nivel del jugador**, no de su vida. La vida extra de nuestras armaduras **no** hace que los mobs peguen más, así que el equipo nuevo hace a los jugadores más resistentes.
  - Para mantener el reto, el daño y la vida de los mobs de cada piso se suben con la pestaña Stats de sus spawns (o con variantes más fuertes del mismo mob), a la par que el equipo que se da en el piso anterior.

> Un "piso" se construye en el mundo con una o varias dungeons: el mod **no tiene concepto de piso**. Un mob no "pertenece" a ningún sitio; aparece donde se coloque su spawn, y su dificultad se ajusta con las stats del spawn (fase 3).

---

## Fase 4: Goblin arquero ✅

### Goblin arquero (`dungeonmanager:goblin_archer`)
- **Concepto:** goblin con capucha verde, carcaj a la espalda y arco. Apoya a distancia a los goblins cuerpo a cuerpo.
- **Comportamiento / IA:**
  - Kiting: dispara desde unos 15 bloques, un disparo cada ~2 s (1 s tensando y 1 s de espera).
  - Se mueve de lado como un esqueleto y retrocede si te acercas. Sin ataque cuerpo a cuerpo.
  - Sus flechas atraviesan a los mobs del mod (sin fuego amigo).
- **Stats base:** vida 250, daño 2 por flecha (como un esqueleto vanilla), velocidad 0,28, armadura 2, detección 24.
  - Vida pensada para el nivel 50–65: cae en 1–2 golpes de ~170. El daño va en escala vanilla porque Prominence ya lo multiplica por el nivel del jugador.
  - El daño por flecha se ajusta con el campo *Daño* de la pestaña Stats.
- **Drops:** 0–3 flechas (+0–1 por nivel de botín) y 0–1 pepita de oro.
- **Modelo / animaciones:**
  - `goblin_archer.geo.json`: la base del goblin con capucha, carcaj y arco.
  - Animaciones: `idle`, `walk` y `attack` (tensar el arco y mantenerlo mientras apunta).
  - Textura generada con `doc/tools/generate_goblin_archer_texture.ps1`, para retocar en Blockbench.
- **Notas:** sonidos provisionales (zombi agudo y disparo de esqueleto).
  - **Daño de las flechas en Prominence:** en la primera prueba, el arquero mataba de un golpe a un jugador de 220 PV y 11 de armadura.
  - *Projectile Damage* (`ServerWorldMixin`) recalcula el daño de toda flecha lanzada por un mob que lleve un arco.
  - Primer intento: fijar el daño de la flecha vanilla al impactar. **No bastó**: con Daño 10, el jugador seguía perdiendo más de 100 de vida.
  - Solución actual: todo propio.
    - El arquero no lleva nada en la mano y usa una IA propia (`GoblinRangedAttackGoal`).
    - Dispara una flecha propia (`dungeonmanager:goblin_arrow`) con un tipo de daño propio, que aplica el daño directamente.
  - **Causa real**, encontrada con un diagnóstico temporal que ya se ha retirado: *Prominent Talents* multiplica todo el daño que hacen los mobs a los jugadores según el nivel del jugador (×8 a nivel 50). Afecta igual a los mobs vanilla. Ver "Balance objetivo".
  - Por eso el daño base del arquero baja de 25 a **2**, en escala vanilla. A nivel 50, con el DAS, cada flecha hace ~87 en difícil y ~45 en normal antes de la armadura, como un esqueleto del modpack.

**Terminado cuando:**
- [x] Aparece con su modelo (capucha, carcaj y arco) desde el huevo y desde un spawn.
- [x] Dispara a distancia, se mueve de lado y retrocede; la animación de tensar se ve al apuntar.
- [x] Cada flecha hace lo mismo que la de un esqueleto del modpack (~87 en difícil a nivel 50, antes de la armadura) y cambia con el campo *Daño* de la pestaña Stats.
- [x] No hiere a los otros goblins ni se pelea con ellos.
- [x] Suelta flechas y pepitas, nunca el arco.

---

## Fase 5: Great Goblin ✅

### Great Goblin (`dungeonmanager:great_goblin`, "Gran goblin" en español)
- **Concepto:** mini boss de los campamentos. Goblin grande (1,0 × 2,1 bloques) y robusto, con hombreras, cinturón con calavera, colmillos y un garrote de madera tachonado.
- **Comportamiento / IA:**
  - Cuerpo a cuerpo como el goblin (`MeleeAttackGoal`).
  - **Golpe en área** (`GreatGoblinSlamGoal`):
    - Se activa con el objetivo a ≤ 4 bloques y con el mob en el suelo. Se repite cada 8 s, y el primero llega 3 s después de empezar el combate.
    - 0,75 s de aviso (se para, gruñe y levanta el garrote) y luego golpea el suelo.
    - Daña a los jugadores en 4 bloques con `attack_damage × 1` y los empuja hacia fuera.
    - Después se queda quieto 0,4 s.
    - No afecta a los mobs del mod.
  - Tipo de daño propio `dungeonmanager:great_goblin_slam` (mensaje "fue aplastado por").
- **Stats base:** vida 800, daño 5, velocidad 0,25, armadura 8, empuje 0,6, detección 32.
  - Aguanta ~5 golpes de ~170. A nivel 50 en difícil pega unos 135 antes de la armadura.
- **Drops:** 4–9 pepitas de oro (+0–2 por nivel de botín), 1–2 lingotes de oro, 0–2 de hierro, una esmeralda (25 %) y 40 de XP (solo si lo mata un jugador). El cofre del campamento queda para otra fase.
- **Modelo / animaciones:**
  - `great_goblin.geo.json` (textura de 128×128).
  - Animaciones: `idle`, `walk`, `attack` (garrotazo) y `slam` (1,15 s; el impacto es a los 0,75 s).
  - Textura generada con `doc/tools/generate_great_goblin_texture.ps1`, para retocar en Blockbench.
- **Notas:** sonidos provisionales (zombi grave, golpe de gólem y explosión suave).
  - **Medido en Prominence** (nivel 58, difícil, después de la armadura): el golpe normal hace **~110** y el golpe en área **~80**. Se da por bueno: tiene que ser un reto.
  - La diferencia entre los dos **no** viene del tipo de daño propio. En la fase 6 se midió que Prominence escala nuestros tipos de daño igual que el `mob_attack` vanilla. Lo más probable es que el golpe de ~110 fuera un crítico ×1,5 de algún mod del modpack (ver "Balance objetivo"). Se deja así.

**Terminado cuando:**
- [x] Aparece con su modelo desde el huevo y desde un spawn, con la cabeza siguiendo al jugador.
- [x] Golpea cuerpo a cuerpo, y cada ~8 s hace el golpe en área con su animación; daña y empuja a los jugadores cercanos.
- [x] El golpe en área no hiere a los goblins de alrededor.
- [x] El daño es un reto para el nivel del grupo: ~110 el golpe normal y ~80 el golpe en área a nivel 58 en difícil, después de la armadura.
- [x] Aguanta unos 5 golpes de ~170.
- [x] Suelta su loot y el mensaje de muerte del golpe en área sale bien.

---

## Fase 6: Goblin minero ✅

### Goblin minero (`dungeonmanager:goblin_miner`)
- **Concepto:** "minero pobre" de las zonas de mina. Goblin calvo de orejas grandes, con pantalón remendado, tirantes de cuero, botas grandes y un pico que agarra con las dos manos. La referencia es una miniatura que pasó el usuario.
- **Comportamiento / IA:**
  - Cuerpo a cuerpo con el pico (la IA del goblin).
  - **Cada 3.er golpe que acierta es un golpe perforante:** hace `attack_damage × 1,5` e ignora la armadura.
    - Usa el tipo de daño `dungeonmanager:goblin_miner_pierce`, con la etiqueta `minecraft:bypasses_armor`: ignora la armadura y la dureza, pero no la protección.
    - Avisa con partículas de crítico y un golpe metálico.
    - El ×1,5 hace falta porque, solo con ignorar la armadura, se medían 71 frente a 59 de un golpe normal (+19 %): a estas cifras la armadura apenas reduce.
- **Stats base:** vida 400, **daño 1**, velocidad 0,27, armadura 4, empuje 0,2, detección 24.
  - Aguanta ~3 golpes de ~170.
  - **Medido** (difícil, 20 de armadura, 8 de dureza): con daño 1 (4,6 con el DAS), **59** por golpe normal. Con el daño 4 inicial eran 100, y un jugador de 220 PV caía antes del tercer golpe.
  - Golpe perforante con ×1,5: **106,6** medidos (entra con 107,6 y la armadura no lo reduce).
- **Drops:** 1–3 de carbón, 0–2 de hierro en bruto y 0–2 de cobre en bruto (+0–1 por nivel de botín en cada uno).
- **Modelo / animaciones:**
  - `goblin_miner.geo.json`: base del goblin con botas y un hueso `pickaxe`.
  - Animaciones: `idle` (encorvado), `walk` y `attack` (picotazo a dos manos).
  - Textura generada con `doc/tools/generate_goblin_miner_texture.ps1`.
- **Notas:** el balance se midió con un diagnóstico temporal (líneas `[DGM-DIAG]` en el log), que se retira antes del commit.

**Terminado cuando:**
- [x] Aparece con su modelo (pico, tirantes y botas) desde el huevo y desde un spawn.
- [x] Ataca con el pico, con su animación, y cada 3.er golpe es perforante (confirmado en el log).
- [x] En el golpe perforante salen partículas de crítico y suena el golpe metálico.
- [x] El golpe perforante hace notablemente más daño neto que el normal a un jugador con armadura: medido **106,6 frente a 59,3** en tres ciclos seguidos.
- [x] Aguanta unos 3 golpes de ~170.
- [x] Suelta sus minerales y sale el mensaje de muerte "fue perforado por".

---

## Fase 7: Goblin minero grande ✅

### Gran goblin minero (`dungeonmanager:great_goblin_miner`, "Great Goblin Miner" en inglés)
- **Concepto:** el "Great Goblin" de las minas, su mini boss. La referencia es la 2.ª miniatura del usuario:
  - Goblin enorme y musculoso, agachado como un luchador.
  - **Casco de minero con lámpara roja**, **máscara de gas** con dos tubos hacia la espalda y arnés de cuero.
  - Cinturón con hebilla dorada, **pantalón morado roto** y los pies descalzos.
  - **Un taladro cónico en cada mano.**
  - Los cubos de mineral de la peana inspiran el loot.
- **Comportamiento / IA:**
  - Cuerpo a cuerpo (`MeleeAttackGoal`). La animación `attack` golpea con un taladro y luego con el otro.
  - **Taladro continuo** (`GreatGoblinMinerDrillGoal`):
    - Se activa con el objetivo a ≤ 3 bloques, visible y con el mob en el suelo. Se repite cada 10 s, y el primero llega 3 s después de empezar el combate.
    - 0,6 s de aviso: se para, arranca los taladros y se gira hacia el objetivo.
    - Después fija la dirección y taladra 1,5 s.
    - Da **3 golpes** (uno cada 10 ticks, para que no los anule la invulnerabilidad vanilla) a los jugadores dentro de un cono frontal de ~120° y 3,5 bloques.
    - Cada golpe hace `attack_damage × 0,25` con un empuje muy leve.
    - Al terminar, 0,4 s quieto.
    - No afecta a los mobs del mod.
  - Tipo de daño propio `dungeonmanager:great_goblin_miner_drill` (mensaje "fue taladrado por"). **No** ignora la armadura.
  - **Por qué solo 3 golpes flojos:** el DAS suma +3,6 a cada golpe, así que cada uno hace como mínimo ~47–70 netos. Con más golpes sería un one-shot.
- **Stats base:** vida 800, daño 4, velocidad 0,26, armadura 10, empuje 0,6, detección 32.
  - Aguanta ~5 golpes de ~170.
  - Daño estimado a nivel 50–65 en difícil: unos 100 por golpe normal y unos 50–70 por golpe del taladro (está por medir).
- **Drops:**
  - 2–5 de hierro en bruto y 2–5 de oro en bruto (+0–1 por nivel de botín en cada uno).
  - 1–3 de cobre en bruto.
  - Un diamante (10 %).
  - 40 de XP.
- **Modelo / animaciones:**
  - `great_goblin_miner.geo.json` (1,0 × 2,1 bloques, textura de 128×128).
  - Huesos propios: `helmet`, `lamp`, `mask`, `tubes`, `right_drill` y `left_drill`.
  - Animaciones: `idle` (agachado), `walk`, `attack` y `drill` (2,5 s, con los taladros girando sobre su eje).
  - Textura generada con `doc/tools/generate_great_goblin_miner_texture.ps1`, para retocar en Blockbench.
- **Notas:** sonidos provisionales (zombi grave, pistón como motor y golpe metálico).

**Terminado cuando:**
- [x] Aparece con su modelo (casco, máscara, tubos y dos taladros) desde el huevo y desde un spawn, con la cabeza siguiendo al jugador.
- [x] Golpea cuerpo a cuerpo con la animación de los dos taladros.
- [x] Cada ~10 s, con el jugador cerca, hace el aviso y taladra 1,5 s con los taladros girando y 3 golpes. Si sales del cono, no te da.
- [x] El taladro no hiere a los goblins de alrededor.
- [x] Daño medido en difícil (nivel ~58): unos 100 el golpe normal y unos 50–70 cada golpe del taladro, después de la armadura.
- [x] Aguanta unos 5 golpes de ~170.
- [x] Suelta sus minerales y sale el mensaje de muerte "fue taladrado por".

---

## Fase 8: Minas regenerables ✅

**Objetivo:** zonas de mina dentro de una dungeon cuyas menas vuelven a salir un tiempo después de picarlas, como los spawns de mobs. Se gestionan desde la GUI.

**Diseño acordado:**
- **Captura de zona:**
  - El admin construye la mina a mano con sus menas.
  - Marca un cuboide dentro de la dungeon (como máximo 64×64×64) y el mod captura las menas que hay (hasta 4096 por mina y 32 minas por dungeon).
  - Cada mena se regenera en su sitio y con su estado de bloque.
- **Qué es una mena:**
  - Bloques con la etiqueta `c:ores`, o con `_ore` al final o en medio del ID.
  - La etiqueta `dungeonmanager:mine_ores` (vacía, ampliable con un datapack).
  - El campo *Extra* de cada mina (IDs separados por comas).
  - Así funcionan también las menas que se añadan más adelante al modpack, como la mena de maná, sin tocar el código.
- **Hueco:** mientras está agotada, en su sitio hay roca base.
  - En *auto*: pizarra profunda, netherrack, piedra del End o piedra, según la mena.
  - También se puede elegir un bloque de relleno para toda la mina.
- **Tiempo:** cada mena vuelve X segundos después de picarla (por defecto 5 min), en **tiempo real**, como los spawns.
- **Drops:** los de vanilla (Fortuna y Toque de seda incluidos).
- **Detección:**
  - `PlayerBlockBreakEvents.AFTER` (sin mixins).
  - Una revisión cada segundo en los chunks cargados para lo que quite otra cosa (explosiones, pistones).
  - En creativo, romper una mena la quita de la mina, para poder editarla.
- **GUI:** selector *Spawns / Minas* en la vista de la dungeon, con formulario propio (ID, esquinas, intervalo, relleno y extra) y los botones Capturar, Regenerar, Pausar y Eliminar. Se usa un paquete de red propio, `dungeonmanager:mine_action`.

**Terminado cuando:**
- [x] Al crear una mina se capturan sus menas (de piedra, de deepslate y de otros mods).
- [x] Al picar una mena sale su drop vanilla y en su sitio queda la roca correcta. Vuelve al cumplirse el intervalo, también después de reiniciar el servidor.
- [x] Las menas destruidas por TNT también se regeneran.
- [x] Pausar, Regenerar, Capturar (fusionando con las agotadas) y Eliminar funcionan.
- [x] Un bloque añadido en *Extra* se captura y se regenera.
- [x] Un `dungeon_manager.json` antiguo, sin `mines`, se sigue cargando.

---

## Fase 9: Goblin chamán ✅

### Goblin chamán (`dungeonmanager:goblin_shaman`, "Goblin Shaman" en inglés)
- **Concepto:** mago de tierra, sacado del dibujo que pasó el usuario. Es el último goblin "normal" por ahora, antes de la primera prueba en el servidor.
  - Capucha verde oliva, braga oscura sobre la boca, aros de oro, vendas, hombrera de cuero, calavera y bolsa en la cadera.
  - **Bastón** de madera vendado con una cabeza de piedra con pinchos y una **gema verde menta**, que es el color de toda su magia.
- **Decisiones del usuario:** magia verde menta, dos hechizos (erupción y raíces), las raíces **inmovilizan** y es solo ofensivo (no cura ni protege).
- **Comportamiento / IA:**
  - `GoblinShamanKiteGoal`: guarda la distancia como el arquero (~12 bloques). Si lo arrinconas (≤ 2,2 bloques), da un **bastonazo** de `attack_damage × 0,5` que te aparta (cada 1,5 s).
  - `GoblinShamanSpellGoal`: con el objetivo visible a ≤ 16 bloques y el chamán en el suelo, se para y dibuja un **círculo mágico** (`dungeonmanager:shaman_circle`) en los pies del objetivo. Si sales a tiempo, no te da.
  - **Erupción:** círculo de 2,5 bloques, 1,2 s de carga (animación `cast_circle`, el bastón se clava al estallar). Hace `attack_damage × 1,0` y lanza hacia arriba. Cada 6 s; la primera a los 1,5 s.
  - **Raíces:** círculo de 1,2 bloques, 0,8 s de carga (animación `cast_roots`). Salen unas raíces (`dungeonmanager:shaman_root`, GeckoLib, animación `emerge`) que hacen `attack_damage × 0,3` y aplican **Enraizado** 1,5 s. Cada 12 s; la primera a los 4 s. Van antes que la erupción si las dos están listas.
  - **Enraizado** (`dungeonmanager:rooted`): efecto propio con un modificador de velocidad de −100 %. Caduca solo, también tras reiniciar. Después de soltarte, 3 s de inmunidad (mapa en memoria en el servidor) para que no te encadenen.
  - Tipos de daño `dungeonmanager:goblin_shaman_eruption` ("fue sepultado por") y `dungeonmanager:goblin_shaman_roots` ("fue estrangulado por las raíces de"). **No** ignoran la armadura. Ningún ataque afecta a los mobs del mod.
- **Stats base:** vida 220, daño 3, velocidad 0,27, armadura 2, detección 24.
  - Caster frágil: cae en 1–2 golpes de ~170. Una erupción hace ~100 antes de la armadura a nivel 50 en difícil (revisado en el juego).
- **Drops (provisionales):** 0–2 huesos (+0–1 por nivel de botín), un fragmento de amatista (25 %) y 10 de XP.
- **Modelo / animaciones:**
  - `goblin_shaman.geo.json` (base del arquero, textura de 64×64) con los huesos `scarf`, `skull`, `pouches`, `shoulder_pad`, `staff`, `staff_head` y `gem`, y aros en las orejas.
  - Animaciones: `idle`, `walk`, `attack` (bastonazo), `cast_circle` y `cast_roots`.
  - La gema y los ojos brillan (`goblin_shaman_glowmask.png` con `AutoGlowingGeoLayer`).
  - Texturas: `generate_goblin_shaman_texture.ps1`, `generate_shaman_circle_textures.ps1` (dos capas del círculo, 256×256) y `generate_shaman_root_textures.ps1` (raíces, su glowmask y el icono del efecto).
- **Notas:** sonidos provisionales (evocador al lanzar, explosión grave en la erupción, tierra enraizada y colmillos del evocador en las raíces). Riesgo por probar: el rodar de *Combat Roll* podría sacarte de las raíces.

**Terminado cuando:**
- [x] El círculo aparece bajo los pies del jugador, gira y brilla también en una cueva oscura, y queda pegado al suelo en pendientes y losas.
- [x] Si sales del círculo a tiempo no te da. Si no, la erupción hace ~100 antes de la armadura (nivel ~50, difícil) y te lanza hacia arriba.
- [x] Las raíces te dejan quieto 1,5 s con el icono de Enraizado, y no te vuelven a enraizar durante 3 s.
- [x] Los hechizos y el bastonazo no hieren a los goblins de alrededor.
- [x] El modelo se parece al dibujo, la gema brilla y el bastón se clava justo cuando estalla la erupción.
- [x] Salen los mensajes de muerte y sus drops.
- [x] Probado con Combat Roll. Al reiniciar con alguien enraizado, nadie se queda bloqueado.

---

## Fase 10: Mena de maná ✅

**Contexto:** la dungeon es un cúmulo de maná al estilo *DanMachi*, que crece cuanto más se baja (cuevas arriba, ecosistemas internos más abajo). En las minas del piso 1 aflora como cristales de maná que sueltan *mana shards*, material de crafteos futuros (las recetas se verán más adelante).

**Diseño acordado (decisiones del usuario):**
- **Tres tamaños** de cristal, como la foto de referencia: pequeño y mediano (en cualquier cara, como los brotes de amatista) y grande (aguja de 2 bloques con rocas en la base, solo en el suelo).
- **Colores:** blanco hielo translúcido con núcleo cian; dan luz (4, 6 y 9).
- **Drops:** 1–2, 2–3 y 4–6 *mana shards*; Fortuna suma (+0..nivel); Toque de seda **no** da el bloque. Pico de hierro o mejor.
- **Agotado:** dentro de una mina queda un **cristal apagado propio** del mismo tamaño (no piedra). Interfaz `DepletableOre`, que `MineManager` consulta antes que el relleno; también resuelve el cristal grande de 2 bloques (se captura la mitad de abajo y espera a tener sitio para regenerarse).
- Los cristales van en la etiqueta `dungeonmanager:mine_ores`, así que se capturan sin rellenar *Extra*.

**Terminado cuando:**
- [x] Los tres cristales se ven translúcidos y brillan en una cueva oscura; pequeño y mediano en paredes y techo; el grande ocupa 2 bloques.
- [x] Con pico de piedra no sueltan nada; con hierro, los shards de su tamaño; Fortuna III da más; Toque de seda da shards.
- [x] Romper la mitad de arriba del grande suelta los shards una sola vez.
- [x] En una mina se capturan (el grande cuenta como 1), al picarlos queda el cristal apagado correcto y vuelven al intervalo, también tras TNT y tras reiniciar.
- [x] Con un bloque encima del grande, no se regenera hasta que se quita.
- [x] Funciona en el servidor dedicado.

---

## Fase 10b: Pestaña del creativo ✅

Cambio menor de apoyo para probar: una pestaña propia del creativo, *Dungeon Manager* (icono: cristal de maná grande), con todos los objetos, bloques y huevos del namespace `dungeonmanager` en orden de registro. Se rellena sola, así que lo que se añada después aparece sin tocarla. Los objetos siguen también en sus pestañas vanilla.

**Terminado cuando:**
- [x] La pestaña aparece en el creativo con su nombre e icono y contiene todo lo del mod.

---

## Fase 11: Primera prueba en el servidor dedicado ✅

Prueba de los goblins de los pisos 1–5 en el servidor del grupo, con las stats base de cada mob (sin tocar nada en la pestaña Stats de los spawns).

**Resultados:**
- Las animaciones (GeckoLib) se ven bien en los clientes y los mobs pegan bien.
- El balance se hizo en el mundo de pruebas del usuario: **220 PV y ~12 de armadura**. Para la mayoría del grupo el reto encaja.
- **Caso extremo:** el jugador mejor equipado del servidor tiene **300 PV, 36 de armadura, Protección V en todas las piezas** (Prominence permite nivel 5) y un efecto de **Resistencia II al recibir golpes** (de su armadura, *Titan Shroud*, o del encantamiento *Berserker II*; por confirmar). A él los goblins del piso 1 apenas le hacen daño.

**Decisión:** **no** se cambia el balance base. El resto del grupo no va tan equipado, y ese jugador puede pasarse en solitario los 5 pisos de la v1. El equilibrio para su nivel queda para la **v2.0** (pisos 6–10), y si hace falta se afina por spawn desde la pestaña Stats.

**Terminado cuando:**
- [x] El mod carga en el servidor dedicado y en los clientes.
- [x] Las animaciones se ven y los ataques hacen daño.
- [x] Hay datos de un jugador real bien equipado para el balance de la v2.0.

---

## Diseño de la dungeon en el servidor (contexto de las fases 12–14)

El mod sirve para montar cualquier dungeon. Esto es cómo la monta el usuario en su servidor, que es lo que guía las fases siguientes:

- **Se juega en parejas** con roles de Prominence: tanque + mago, tanque + ranger, tanque + asesino, doble warrior (semitanques con bastante DPS)…
- **Lo que importa es la vida de los mobs**, no su daño: peleas más largas e intensas en grupo. El daño se irá subiendo piso a piso.
- Pisos 1–5: cuevas con **salas que son campamentos goblin** (tiendas y chabolas), montados a mano por el usuario:
  - Unos cuantos arqueros, unos cuantos chamanes, unos cuantos guerreros (melee), **2–3 Great Goblins** como tanques y un **jefe**.
  - Al limpiar el campamento entero se **desbloquea un cofre**.
  - Los mineros van en campamentos aparte (las minas).
- **Por los pasillos no hay mobs**, o solo fauna que "vive" allí (por ejemplo, una manada de murciélagos).
- Los **spawns sueltos** de ahora se quedan para los **bosses de final de piso** (un solo mob) y esa fauna de pasillo.
- **El jefe del campamento no es un mob nuevo:** es un Great Goblin con más vida (orientativo: 2000–2500) y nombre visible (por ejemplo, "Jefe goblin"), puesto desde la pestaña Stats de su spawn. Si más adelante se quiere un jefe con modelo y habilidades propias, será una fase aparte.

---

## Fase 12: Goblin guerrero definitivo y Great Goblin como tanque ✅

Cambio de stats, sin modelos nuevos:

- **Goblin guerrero:** el goblin de prueba (`dungeonmanager:goblin`, el del cuchillo) pasa a ser el melee definitivo. Mismo modelo, animaciones e **ID**, así los spawns que ya existen siguen funcionando.
  - Stats base: **vida 300, daño 2, velocidad 0,30** (antes 0,32), armadura 2, detección 24. Es el melee que hace de pared, sin pegar más que un arquero.
  - Nombre: "Goblin guerrero" / "Goblin Warrior" (también el huevo).
- **Great Goblin:** pasa de mini boss a **tanque del campamento** (2–3 por campamento).
  - Stats base: **vida 1000** (antes 800) y **daño 3** (antes 5). El resto sigue igual (velocidad 0,25, armadura 8, empuje 0,6).
  - El golpe en área sigue haciendo `attack_damage × 1,0`: unos 103 en difícil a nivel 50, antes de la armadura, así que 2–3 a la vez ya no hacen un one-shot.
- Actualizar README, traducciones y "Balance objetivo" si cambia algo.

**Terminado cuando:**
- [ ] El goblin guerrero aparece con las stats nuevas y los spawns antiguos de `dungeonmanager:goblin` lo usan sin tocar nada.
- [ ] Un jugador "normal" (unos 220 PV y 12 de armadura) aguanta varios golpes del guerrero y de un Great Goblin.
- [ ] Un Great Goblin con más vida y nombre desde la pestaña Stats sirve como jefe.

---

## Fase 13: Campamentos ✅

Ahora cada spawn repone su oleada por su cuenta, así que un campamento nunca se podría "limpiar". Un **campamento** agrupa spawns que salen y se reinician juntos.

- **Es un área dentro de la dungeon**, que se selecciona igual que una mina. Nueva sección en la GUI junto a Spawns y Minas.
- **Los spawns del campamento se colocan a mano**, como ahora (por ejemplo, el jefe en el centro y los arqueros a los lados), y se asignan al campamento. Varios mobs en el mismo punto = un spawn con varios por oleada. Se descarta que salgan en posiciones aleatorias del área: se perdería el control de la composición.
- **Los spawns de un campamento no reaparecen por separado.** Su intervalo propio deja de contar.
- **Ciclo:**
  1. **Activo:** salen todos los mobs del campamento.
  2. **Limpio:** cuando han muerto todos.
  3. **Espera:** un tiempo configurable por campamento, en **tiempo real** como las minas.
  4. **Reinicio:** vuelven a salir todos. Solo si **no hay jugadores dentro del área**, para que no aparezcan encima de nadie.
- Al resaltar la dungeon se ve el área del campamento (color propio) y su estado en la lista.
- Los JSON antiguos se siguen cargando (campamentos vacíos por defecto; los spawns sin campamento funcionan como ahora).

**Decidido al planificar:**
- **Espera por defecto: 30 min**, configurable por campamento (1 s – 24 h).
- **Resaltado según el estado:** rojo = activo, verde = limpio o listo, gris = pausado.
- **Asignación desde el spawn:** campo "Camp." en la pestaña General (vacío = spawn suelto). El servidor comprueba que el campamento existe y que el spawn está dentro de su área.
- ~~**Mob que sale del área:** no pasa nada, sigue contando hasta que muere (permite sacar mobs de uno en uno).~~ Sustituido en la fase 16: los mobs ya no salen del área.
- Extras: botón **Reiniciar** (elimina los mobs vivos sin loot y deja el campamento listo), **Pausar**, y al **eliminar** un campamento sus spawns pasan a sueltos. Máximo 32 campamentos por dungeon.
- El reinicio también exige que la zona de todos sus spawns esté cargada, para no sacar medio campamento.

**Terminado cuando:**
- [ ] Un mundo con un `dungeon_manager.json` anterior carga sin errores y sus spawns sueltos funcionan igual.
- [ ] Los spawns de un campamento salen todos juntos y no reaparecen por su cuenta.
- [ ] Al matarlos a todos, el campamento queda limpio, espera su tiempo y solo se reinicia cuando no hay nadie dentro.
- [ ] Reiniciar, Pausar, renombrar y eliminar funcionan desde la GUI, y el resaltado muestra el estado.

---

## Fase 14: Cofre de campamento ✅

- **Bloque propio del mod** asociado a un campamento.
- **Bloqueado** mientras el campamento esté activo: no se puede abrir ni romper (en supervivencia).
- Al **limpiar** el campamento se desbloquea. El loot sale de una ***loot table*** elegida en la GUI.
- **Loot por jugador:** cada jugador que lo abre ve su propio loot, para que en pareja no haya peleas por el botín. Lootr está en el modpack, pero se hace en nuestro propio cofre, sin depender de él.
- Al **reiniciar** el campamento, el cofre se vuelve a bloquear y a llenar.

**Decidido al planificar:**
- **Modelo:** bloque JSON con forma de cofre (sin animación de tapa) y texturas pixel art propias (`textures/block/camp_chest_*.png`, se pueden sustituir). Bloqueado: con cadenas y candado; desbloqueado: sin ellas.
- **Asociación:** el cofre pertenece al campamento en cuya área está. Puede haber varios.
- **Loot tables de inicio:** una por piso, `dungeonmanager:chests/goblin_camp_floor1` … `floor5` (orientativas, para afinar por datapack). Campo **Loot** en el formulario del campamento; el servidor comprueba que exista.
- **Jugador que llega tarde:** solo lootean los **participantes**, los que estuvieron en el área o a menos de 8 bloques mientras la oleada estaba fuera. Los demás reciben un aviso.
- **Nunca se rompe en supervivencia** (ni explosiones ni Wither). En creativo se rompe y se abre siempre.
- El loot de cada jugador se guarda en el cofre (NBT), por ciclo del campamento; al salir la oleada o con Reiniciar se renueva.

**Terminado cuando:**
- [ ] Un mundo con un JSON de la 1.6.0 carga y sus campamentos usan la loot table del piso 1.
- [ ] Con el campamento activo, el cofre sale con cadenas y en supervivencia no se abre ni se rompe.
- [ ] Al limpiarlo, el cofre se desbloquea y cada jugador de la pareja abre su propio loot.
- [ ] Un jugador que no estuvo en el combate recibe el aviso de no participante.
- [ ] Al reiniciarse el campamento, el cofre se bloquea y el loot se renueva.

---

## Fase 15: Goblin Berserker ✅

### Goblin Berserker (`dungeonmanager:goblin_berserker`, "Goblin Berserker")
- **Concepto:** el primer miniboss "de verdad", al final del piso 1. Una pareja se enfrenta a él sola en su sala. Tiene que ser complicado y divertido, con mecánicas que se vean venir: **todos los ataques avisan y todos se pueden evitar**.
- **Aspecto** (imagen de referencia: [`doc/references/goblin_berserker.webp`](references/goblin_berserker.webp)):
  - Más grande que el Great Goblin: unos **1,4 × 2,8 bloques** (el Great Goblin mide 1,0 × 2,1).
  - Capa de piel, hombreras de hierro con pinchos y cota de malla.
  - Faldón con un cráneo y vendas.
  - Lanza a la espalda con dos calaveras clavadas.
  - **Un hacha en cada mano.**
- **Stats base:** vida **3500**, daño **4** (unos 120 por golpe a nivel 50 en difícil, antes de la armadura), armadura **10**, resistencia al empuje **0,9**. Más tanque y más fuerte que el Great Goblin (1000 de vida, daño 3).
- **Ataques:**
  1. **Golpes cruzados:** alterna las hachas. Cada 3.er golpe es un **tajo en X** que aplica **Sangrado** (efecto propio, daño por segundo pequeño durante unos 4 s).
  2. **Torbellino:** levanta las hachas y gruñe, y después gira 3 s avanzando despacio. Golpea varias veces y empuja en un radio de unos 3 bloques. Al terminar se queda **mareado 2 s** y recibe **+50 % de daño**: es la ventana de DPS.
  3. **Hacha bumerán:** lanza un hacha (proyectil propio) contra el jugador **más alejado**. Vuela en línea recta, **vuelve** a su mano y golpea a la ida y a la vuelta. Mientras está en el aire, él pega con una sola mano.
  4. **Salto aplastante:** salta hacia el jugador **más lejano**. Un círculo rojo en el suelo marca dónde va a caer unos 1,2 s antes de aterrizar. Al caer hace daño en área y empuja.
  5. **Furia (por debajo del 50 % de vida):** un **rugido** que empuja y da Lentitud 2 s a todos. Los ojos se le ponen rojos (glowmask) y a partir de ahí ataca más rápido y hace el torbellino más a menudo.
- **Drops:** algo mejores que los del Great Goblin (oro, hierro, esmeralda segura) y unos 100 de XP.
- **Uso:** spawn suelto en su sala, sin campamento. Ningún ataque daña a los mobs del mod.
- **Modelo / animaciones (GeckoLib):** `idle`, `walk`, `attack`, y las de las habilidades: `cross_slash`, `whirlwind`, `dizzy`, `throw`, `leap`, `land` y `roar`.
- **Sonidos:** provisionales, de vanilla.

**Decidido al planificar:**
- **Dos partes.** 15a (1.8.0): modelo, textura, stats, drops, golpes cruzados con Sangrado, y torbellino con mareo. 15b (1.9.0): hacha bumerán, salto aplastante y furia.
- **Grito de guerra en la furia: sí.** Invoca una sola vez a 2 goblins guerreros. Se puede desactivar con una constante en el código (`REINFORCEMENTS_ENABLED`), sin campo en la GUI. Los guerreros desaparecen sin loot si el Berserker desaparece (salvo por descarga del chunk).
- **Cifras** (constantes, se afinan al probar): torbellino cada 14 s (9 s en furia) con radio 3; hacha cada 12 s; salto cada 16 s con el objetivo a ≥ 6 bloques y radio 3,5.

### Parte 15a ✅ (1.8.0)
- `GoblinBerserkerEntity` (hereda de `GoblinEntity`), `GoblinBerserkerMeleeGoal` y `GoblinBerserkerWhirlwindGoal`.
- **Golpes cruzados:** alterna las hachas (`attack` / `attack_left`). Cada 3.er golpe es el tajo en X (`cross_slash`): 0,6 s de aviso (se para, cruza las hachas, gruñe y raspa el hacha); acierta solo si el objetivo sigue a su alcance + 0,5 bloques. Hace `attack_damage × 1,3` y aplica **Sangrado** 4 s.
- **Sangrado** (`dungeonmanager:bleeding`, `BleedingStatusEffect`): el efecto solo pone el icono y las partículas. El daño lo hace el Berserker cada segundo (`attack_damage × 0,1`, con él como atacante para que Prominence lo escale; unos 12/s a nivel 50 en difícil). El tipo de daño está en `minecraft:no_knockback`. Si el Berserker muere o te tomas leche, se acaba.
- **Torbellino:** con un jugador a ≤ 6 bloques, cada 14 s (el primero a los 5 s). 0,9 s de aviso (`whirlwind_windup`: abre los brazos y ruge), 3 s girando (`whirlwind`) hacia el objetivo a media velocidad. Cada 0,5 s golpea a los jugadores a 3 bloques con `attack_damage × 0,6` y los empuja. Después, **2 s mareado** (`dizzy`, chispas sobre la cabeza) recibiendo **+50 %** de daño.
- Tipos de daño `goblin_berserker_cross_slash`, `goblin_berserker_whirlwind` y `goblin_berserker_bleed`, con sus mensajes de muerte. Inmune a Sangrado y Enraizado.
- Stats: vida 3500, daño 4, velocidad 0,26, armadura 10, dureza 2, empuje 0,9, detección 32. 100 de XP.
- Drops: 8–14 pepitas de oro (+0–3 por botín), 2–4 lingotes de oro, 1–3 de hierro, una esmeralda segura y otra al 30 %.
- Modelo `goblin_berserker.geo.json` (128×128) con los huesos `cape`, `skirt`, `back_spear`, `axe_right` y `axe_left` (este se ocultará al lanzar el hacha). Textura e icono de Sangrado: `doc/tools/generate_goblin_berserker_texture.ps1` (para retocar en Blockbench).

**Terminado cuando (15a):** probado en el juego por el usuario.
- [x] Aparece con su modelo desde el huevo (pestaña del creativo) y desde un spawn suelto, y se parece a la imagen.
- [x] Alterna las hachas; el tajo en X avisa y falla si retrocedes; si te da, aplica Sangrado.
- [x] El torbellino avisa, se puede esquivar alejándose y termina en mareo con +50 % de daño recibido.
- [x] Ningún ataque hiere a los mobs del mod; los mensajes de muerte y los drops salen bien.

### Parte 15b ✅ (1.9.0)
- **Hacha bumerán** (`GoblinBerserkerThrowGoal`, `BerserkerAxeEntity`, `dungeonmanager:berserker_axe`):
  - Cada 12 s (la primera a los 8 s), contra el jugador más alejado a 6–16 bloques. 0,7 s de aviso (anim `throw`).
  - La ida va recta a 0,8 bloques/tick, hasta 14 bloques o hasta chocar con un bloque. La vuelta, a 0,9 bloques/tick, persigue su mano atravesando bloques.
  - `attack_damage × 0,8` a cada jugador una vez a la ida y otra a la vuelta, con el tipo `goblin_berserker_axe`.
  - Mientras vuela, el modelo oculta `axe_left`: solo pega con la derecha y el tajo en X espera. No se guarda; si se pierde, el Berserker recupera el hacha.
- **Salto aplastante** (`GoblinBerserkerLeapGoal`):
  - Cada 16 s (el primero a los 10 s), contra el jugador más alejado a 6–16 bloques.
  - `ShamanCircleEntity` con el nuevo tipo `WARNING` (solo visual, teñido de rojo) marca el punto 1,2 s antes de caer: 8 ticks agachado y 16 de vuelo en parábola de 3 bloques con `move(SELF)`, así respeta paredes y techos.
  - Al caer: radio 3,5, `attack_damage × 1,0`, empuje 1,2 y elevación 0,5. Tipo de daño `goblin_berserker_leap`.
- **Furia** (`GoblinBerserkerRoarGoal`):
  - Por debajo del 50 % de vida, una sola vez (se guarda en NBT).
  - Rugido (anim `roar`): empuje 1,0 y Lentitud I 2 s a 8 bloques. Invoca 2 goblins guerreros (`REINFORCEMENTS_ENABLED`), que desaparecen sin loot si el Berserker muere o se elimina.
  - Ojos rojos (glowmask solo en furia), golpes cada 16 ticks en vez de 20 y torbellino cada 9 s.

**Terminado cuando (15b):** probado en el juego por el usuario.
- [x] El hacha bumerán va al jugador más alejado, vuelve y golpea a la ida y a la vuelta.
- [x] El salto marca el círculo rojo ~1,2 s antes de caer.
- [x] Por debajo del 50 % ruge, se le encienden los ojos, se vuelve más agresivo y llama a 2 guerreros una vez.
- [x] La pelea en pareja (nivel 50–65) es un reto, pero se puede ganar.

---

## Fase 16: Campamentos cerrados ✅ (1.10.0)

El usuario quiere que los campamentos sean la "zona segura" de los mobs: **ningún mob sale del área**. Sobre todo para que un jugador nunca se quede sin encontrar el último mob. Sustituye la decisión de la fase 13 ("si un mob sale, sigue contando").

- **No persiguen fuera del área.** Si el objetivo sale, el mob se queda en el borde sin cruzarlo.
- **Pueden atacar desde dentro** a un jugador que esté fuera: los arqueros y chamanes disparan, y el melee se queda en el borde.
- **Si los sacan a la fuerza** (empujón, golpe en área, agua…), vuelven andando. Si a los ~3 s siguen fuera, o están a más de ~4 bloques del área, **se teletransportan a su punto de spawn**, con partículas.
- **Reinicio de combate (decisión del usuario, opción B):** si **no hay ningún jugador dentro del área** durante ~10 s, los mobs vuelven a su punto de spawn y **se curan del todo**. Así no se puede debilitar un campamento desde fuera ni dejarlo a medias.
- Mobs vanilla o de otros mods dentro de un campamento: solo el teletransporte de vuelta y el reinicio de combate, sin tocar su IA (reglas de compatibilidad).
- Habilidades con desplazamiento (el salto del Berserker): solo a puntos dentro del área.
- Los spawns sueltos no cambian.

**Decidido al planificar:**
- **Cifras** (constantes en `CampManager`, sin GUI): fuera del área, vuelve andando; teletransporte al punto de spawn si sigue fuera a los **3 s** o si está a más de **4 bloques**. Reinicio de combate tras **10 s** sin jugadores vivos (no espectadores) dentro.
- **El reinicio de combate** cura del todo, quita los efectos **dañinos** y el fuego (los buffs se quedan), olvida el objetivo y teletransporta al spawn a los que estén a más de 2 bloques. Mientras siga vacío, cada segundo vuelve a curar a los que reciban daño.
- **Aviso:** partículas de portal y sonido de enderman al teletransportarse; corazones y un tintineo al curarse.
- **Sin mixins:** los mobs del mod usan su propia navegación (`CampAreaNavigation` + `CampAreaNodeMaker`). Para un mob dentro del área, los bloques de fuera son intransitables, así que el pathfinding se queda en el borde (el *strafe* también lo respeta). `ReturnToCampGoal` (prioridad 0) lo devuelve andando. `CampManager` comprueba la contención cada 5 ticks; el área no se guarda en NBT.
- **Berserker:** el punto del salto se ajusta dentro del área (si queda a < 3 bloques, no salta). El reinicio de combate le quita la furia (puede volver a rugir), hace desaparecer los refuerzos, para el Sangrado y recupera el hacha. Sus refuerzos heredan el área (solo el pathfinding).

**Terminado cuando:** probado en el juego por el usuario.
- [x] Al salir del área, los melee se paran en el borde y los arqueros y chamanes siguen disparando desde dentro.
- [x] Un mob sacado a la fuerza vuelve andando, o se teletransporta a los 3 s o al pasar de 4 bloques.
- [x] Tras 10 s sin nadie dentro, los mobs vuelven a su sitio curados y sin efectos negativos; disparar desde fuera no los debilita.
- [x] Un mob vanilla de un campamento se teletransporta de vuelta y se reinicia igual.
- [x] El salto del Berserker nunca cae fuera del área.
- [x] Los spawns sueltos se comportan como antes; el campamento se limpia y el cofre se desbloquea igual.

---

## Fase 17: Zonas de boss ✅ (1.11.0)

Una zona de boss es un **campamento con otro tipo**, no un sistema nuevo: área, spawn del boss dentro, cofre que se abre al matarlo, tiempo de reaparición y mobs encerrados (fase 16).

- Nuevo campo **Tipo** en el campamento: *Campamento* (por defecto, para los JSON antiguos) o *Zona de boss*. Cambia el color del resaltado y la etiqueta en la GUI.
- El boss suelta su propio drop al morir (como las escamas del dragón) **y además** se desbloquea el cofre de la zona, que usa una loot table de boss.
- **Barra de vida de boss** arriba de la pantalla, como la del Wither, con el nombre del boss y **sin número** (solo la barra). La ven los jugadores que están dentro de la zona.

**Decidido al planificar:**
- **Barra para todos** los mobs que siguen los spawns de la zona (normalmente solo el boss), sin casilla "boss" en el spawn. Los refuerzos del Berserker no la llevan.
- **Color rojo fijo**, estilo continuo (sin muescas). `ServerBossBar` de vanilla: sin mixins ni código de cliente. Se actualiza cada tick y solo la ven los jugadores dentro del área (no espectadores).
- **Loot tables de boss: una por piso**, `dungeonmanager:chests/goblin_boss_floor1` … `floor5` (orientativas). Al cambiar el tipo en la GUI, el campo Loot cambia a la del piso 1 del nuevo tipo si aún tenía la del otro por defecto.
- **GUI:** botón **Tipo** en la fila de Espera; etiqueta morada "Boss" en la lista y "Zona de boss · …" en la línea de información.
- **Resaltado:** la caja sigue con el color del estado y las zonas de boss añaden un contorno morado alrededor.
- JSON: campo `type` (`CAMP` / `BOSS`); sin él, campamento.

**Terminado cuando:** probado en el juego por el usuario.
- [x] Un mundo con el JSON de la 1.10.0 carga y sus campamentos siguen siendo campamentos.
- [x] Al pulsar Tipo, la zona pasa a Zona de boss, el Loot cambia a `goblin_boss_floor1` y la lista y el resaltado (contorno morado) la distinguen.
- [x] Dentro de la zona se ve la barra roja con el nombre del boss y sin número; al salir desaparece y baja al pegarle. Ningún mod del modpack le añade números.
- [x] Al matar al boss: suelta su drop, la barra desaparece y el cofre se desbloquea con el loot de boss por jugador.
- [x] El reinicio de combate y la reaparición funcionan como en un campamento, y la barra vuelve con el boss.

---

## Fase 18: Reloj holográfico ✅ (1.12.0)

Para que el jugador que llega después sepa cuánto falta para que reaparezca un campamento o un boss.

- **Bloque del mod** que se coloca en un campamento o una zona de boss y se asocia al área donde está, como el cofre. Es un proyector pequeño que brilla con el cian del maná. No se rompe en supervivencia.
- Encima, un **texto flotante** visible a unos 16 bloques, según el estado:
  - ⚔ Activo
  - ✔ Reaparece en 14:32 (cuenta atrás en tiempo real)
  - ⏸ Esperando a que no haya nadie dentro
  - ⏸ Pausado
- El servidor manda el estado y la hora de reaparición; el cliente hace la cuenta atrás.

**Decidido al planificar:**
- **Modelo:** pedestal bajo (`dungeonmanager:hologram_clock`): base de piedra oscura de 12×3×12 px, un anillo emisor y una lente cian de maná. Luz 7, y de vez en cuando una chispa cian. Texturas de `doc/tools/generate_hologram_clock_textures.ps1`, que se pueden retocar en Blockbench.
- **Solo el estado**, sin el nombre del campamento. Colores: rojo (activo), verde (cuenta atrás), amarillo (esperando a que no haya nadie) y gris (pausado o fuera de un campamento: "✖ Fuera de un campamento").
- **Se ve a 16 bloques**, mira a la cámara como un nametag, tiene brillo completo y no se ve a través de las paredes.
- **Sin paquetes nuevos:** usa la sincronización vanilla de block entities.
  - El servidor recalcula el estado cada segundo (`findCampAt` + `computeStatus`) y solo lo envía cuando cambia el estado o `resetAt`.
  - Manda los **milisegundos que faltan**, no la hora absoluta, para no depender del reloj del cliente. El cliente cuenta hacia atrás desde que lo recibe.
  - Nada se guarda en el disco.
- No se rompe en supervivencia (tags `dragon_immune` / `wither_immune`, como el cofre).

**Terminado cuando:** probado en el juego por el usuario.
- [x] El reloj sale en la pestaña del creativo y se ve como un pedestal con la lente cian que brilla.
- [x] Con la oleada fuera, muestra "⚔ Activo". Al matar el último mob, pasa a "✔ Reaparece en m:ss" y baja cada segundo.
- [x] Al acabar la espera con alguien dentro, muestra "⏸ Esperando a que no haya nadie dentro". Al salir todos, el campamento reaparece y vuelve "⚔ Activo".
- [x] Pausado muestra "⏸ Pausado". Fuera de un área, "✖ Fuera de un campamento".
- [x] En una zona de boss funciona igual.
- [x] El texto no se ve a más de 16 bloques ni a través de las paredes.
- [x] En supervivencia no se rompe (ni con explosiones).
- [x] En el servidor dedicado, un segundo jugador que llega después ve la misma cuenta atrás.
- [x] Los símbolos ⚔ ✔ ⏸ ✖ se ven bien con las fuentes del modpack (si salen cuadrados, se cambian).

---

## Fase 19: Pisos y escalado por piso ✅ (1.13.0)

Primera fase de la progresión ([progresion.md](progresion.md), secciones 1 y 2): cada dungeon del mod es un **piso** y los mobs propios se hacen más fuertes cuanto más abajo.

- Campo **Piso** (número) en cada dungeon. Sin piso por defecto: los JSON antiguos se cargan igual y no escalan. Varias dungeons pueden tener el mismo piso. Se edita desde la GUI y lo valida el servidor.
- Los mobs del namespace `dungeonmanager` que aparecen en una dungeon con piso multiplican sus stats base de forma **compuesta** (piso 1 = ×1). Los porcentajes se configuran sin recompilar.
- La pestaña Stats de cada spawn se sigue aplicando. Los mobs vanilla o de otros mods no se tocan.
- El mob guarda en su NBT el **piso donde apareció**, para el loot de la fase siguiente (aquí solo se guarda).

**Decidido al planificar:**
- **Piso** = campo `floor` de la dungeon, de 1 a 100; vacío o ausente = sin piso. Se edita en la cabecera de la vista de dungeon (campo **Piso** + **✓** o Intro). En la lista de dungeons sale como `P5`.
- **Escalado compuesto:** `(1 + %/100)^(piso − 1)`. Por defecto, **vida +6 %**, **daño +3 %** y **regeneración +3 %** (se nota, pero sin dispararse). La armadura no escala.
- **Configuración global desde la GUI:** botón **⚙** de la barra de título, con una vista previa en los pisos 10, 20, 50 y 100. Cada porcentaje va de 0 a 50 %, lo valida el servidor y se guarda en `<mundo>/dungeon_manager_settings.json` (archivo aparte, para no cambiar el formato de `dungeon_manager.json`). Se aplica sin reiniciar.
- **Pestaña Stats × piso:** el valor de la pestaña Stats es la base del spawn y el piso lo multiplica.
- Se multiplica solo el **valor base** de vida y daño (no los bonus de otros mods) y la regeneración de `DungeonMobEntity`, una vez, al aparecer. Los mobs ya vivos no se reescalan.
- El mob guarda el piso en su NBT (`DungeonFloor`). Los refuerzos del Berserker heredan su piso.
- Sin paquetes nuevos: acciones `set_floor` y `save_scaling` del paquete de la GUI. Sin mixins.

**Terminado cuando:** probado en el juego por el usuario.
- [x] Un mundo con un `dungeon_manager.json` antiguo carga igual: las dungeons salen sin piso y sus mobs tienen las stats de siempre.
- [x] Poner piso 10 a una dungeon desde la cabecera (✓ o Intro). Se conserva al cerrar y reabrir la GUI y al reiniciar el servidor. En la lista sale `P10`.
- [x] 0, 101 o texto ponen el campo en rojo y el servidor lo rechaza. Vaciar el campo y pulsar ✓ quita el piso.
- [x] Un goblin de un spawn en el piso 10 tiene la vida ×1,69 y el daño ×1,30 (`/attribute @e[type=dungeonmanager:goblin,limit=1,sort=nearest] minecraft:generic.max_health base get`). En el piso 1 o sin piso, igual que antes.
- [x] Con vida 400 en la pestaña Stats y piso 10, el mob sale con ~676 de vida.
- [x] Un spawn con regeneración en la pestaña Stats regenera ×1,30 en el piso 10 (`/data get entity … DungeonRegen`).
- [x] `/data get entity @e[type=dungeonmanager:goblin,limit=1,sort=nearest] DungeonFloor` devuelve 10; en un mob sin piso no aparece.
- [x] El botón ⚙ abre *Escalado por piso*: la vista previa cambia al escribir. Al guardar (p. ej. vida 10 %), los mobs que aparecen después usan el nuevo valor; se guarda en `dungeon_manager_settings.json` y se conserva al reiniciar. Fuera de 0–50 % se rechaza.
- [x] En un campamento del piso 10, el reinicio de combate cura a los mobs hasta su vida escalada, y los refuerzos del Berserker también escalan.
- [x] Un mob vanilla en un spawn de una dungeon con piso no cambia.
- [x] Los símbolos ⚙ y ✓ se ven bien con las fuentes del modpack.

---

## Fase 20: Loot del mod

Segunda fase de la progresión ([progresion.md](progresion.md), secciones 3 y 6): todo el loot de la dungeon pasa a ser del mod, para venderlo en el gremio y, más adelante, usarlo en la forja. Son muchos modelos, así que se divide en dos partes.

**Decidido al planificar (para las dos partes):**
- **Grados** de los núcleos: Turbio, Opaco, Claro, Puro, Brillante, Radiante, Prismático, Astral, Arcano y Primordial (*Murky, Dull, Clear, Pure, Bright, Radiant, Prismatic, Astral, Arcane, Primordial*). Cada grado tiene su color, del gris-marrón al blanco, y brilla más cuanto más profundo.
- **Partes del cuerpo.** Solo las suelta el mob, y Saqueo suma +1.
  - Oreja de goblin: goblin, arquero, minero y chamán (1, casi siempre).
  - Colmillo de gran goblin: Great Goblin y gran minero (1–2).
  - Trofeo de calaveras: Berserker (1 seguro), más orejas.
- **Armas y objetos de los mobs.**
  - Daga oxidada (goblin), arco roto (arquero), pico mellado (minero), gema del chamán, garrote (Great Goblin), lámpara y broca (gran minero) y hacha del Berserker.
  - El mob las suelta con un 5 % (normales), un 10 % (élite) o un 25 % (Berserker). Saqueo suma +1 % por nivel.
  - También salen en los cofres.
- **Tesoros** de los cofres del tramo goblin (pisos 1–5):
  - Moneda goblin (común, en montones), anillo robado, cáliz abollado, gema en bruto (rara) e ídolo goblin de oro (muy raro, sobre todo en los cofres de boss).
  - Del piso 1 al 5 hay más cantidad y más probabilidad de lo raro.
- **Cofres de mineros:** loot tables propias `goblin_mine_camp_floor1–5`, las únicas con `mana_shard`. `goblin_camp_floorN` deja de darlos.

### Parte 20a: núcleos de maná ✅ (1.14.0)

- **40 núcleos** (`mana_core_<tiny|small|medium|large>_<grado>`), uno por tamaño × grado. Todos los mobs del mod sueltan **siempre** uno:
  - Diminuto: goblin, arquero, minero, chamán y acólito Luminar.
  - Pequeño: Great Goblin y gran minero.
  - Mediano: Berserker.
  - Grande: se reserva para el boss del piso 5.
- **El grado depende del piso** guardado en el NBT (`DungeonFloor`): 1–10 Turbio … 91–100 Primordial. Sin piso, Turbio.
  - Lo calcula la función de loot propia `dungeonmanager:mana_core_grade` (sin mixins).
  - Así, las loot tables se pueden cambiar por datapack.
- **Fuera el loot vanilla** de las 8 loot tables de mobs, también la del acólito Luminar.
  - La experiencia se queda.
  - **Los cofres no se tocan hasta la 20b**, y nunca dan núcleos.
- **Aspecto:** en la 20a eran modelos GeckoLib; en la 20b se cambiaron a **pixel art 32×32** (ver la parte 20b).
- **Nombre y tooltip:**
  - El nombre sale con el color del grado (la rareza vanilla solo tiene 4 colores).
  - El tooltip muestra el grado, sus pisos y una línea de lore.
- Traducciones en `es_es` y `en_us`.

**Terminado cuando:** probado en el juego por el usuario.
- [x] La pestaña del creativo muestra los 40 núcleos con el rombo 3D como icono. Cada grado tiene su color y su brillo. El nombre sale coloreado y el tooltip muestra el grado y el lore.
- [x] En el suelo, en la mano (en primera y tercera persona) y en un marco, el núcleo se ve bien (escala y orientación) y brilla en la oscuridad.
- [x] Un goblin sin piso suelta 1 núcleo diminuto turbio y nada más, y sigue dando experiencia.
- [x] Con piso 15, el goblin suelta un núcleo diminuto opaco; con piso 95, uno primordial.
- [x] El Great Goblin y el gran minero sueltan uno pequeño, y el Berserker, uno mediano. Sus refuerzos, el chamán, el arquero, el minero y el acólito sueltan uno diminuto.
- [x] Con Saqueo III sigue saliendo 1 núcleo.
- [x] Los cofres de campamento y de boss dan lo mismo que antes, sin núcleos.
- [x] En el servidor dedicado no hay crash al arrancar y el cliente ve los modelos.

### Parte 20b: partes, armas y tesoros ✅ (1.15.0)

- **Cambio de estilo (decisión del usuario al probar):** los modelos 3D no convencían. **Todos los ítems del loot, también los 40 núcleos de la 20a, pasan a pixel art detallado de 32×32** (`item/generated`, y `item/handheld` en las armas). Se quitan los modelos y renderers GeckoLib de los ítems: GeckoLib sigue solo para los mobs.
  - Núcleos: rombo facetado con el corazón brillante y un halo que crece con el grado; el Prismático, animado (`.mcmeta`).
- **16 ítems:**
  - 3 partes: oreja, colmillo y trofeo de calaveras.
  - 8 armas: daga oxidada, arco roto, pico mellado, gema del chamán, garrote, lámpara, broca y hacha del Berserker.
  - 5 tesoros: moneda, anillo, cáliz, gema en bruto e ídolo.
  - La gema del chamán, la lámpara y la gema en bruto llevan un halo suave.
- **Las armas son solo material y venta:** no pegan y se apilan de 16 en 16.
- **Color del nombre por tipo** (rareza vanilla, decidido al probar):
  - Partes: blanco (común).
  - Armas: amarillo (poco común).
  - Tesoros: aguamarina (raro).
  - Los núcleos, el color de su grado.
  - Todos llevan una línea de lore.
- **Drops de los mobs:**
  - Siempre el núcleo, más su parte: la oreja al 90 %, 1–2 colmillos, o el trofeo con 2–3 orejas.
  - Su arma (5 %, 10 % o 25 %, +1 % por nivel de Saqueo).
  - Las partes, +0–1 por nivel de Saqueo.
- **Cofres sin nada vanilla** (`goblin_camp_floorN`, `goblin_mine_camp_floorN` nuevas y `goblin_boss_floorN`):
  - Tesoros y armas.
  - `mana_shard` solo en los de mineros.
  - Premio garantizado en los de boss.
- **Código:**
  - `LoreItem` es la base común (lore en el tooltip); `ManaCoreItem` hereda de ella.
  - `LootItems` registra los ítems.
  - Sin renderers propios ni mixins.
- **Generadores:**
  - `doc/tools/generate_item_sprites.py`: los 56 sprites (núcleos y loot), sus modelos de ítem y el lang. Es un pequeño kit de pixel art: rampas de color con cambio de tono, luz desde arriba a la izquierda, brillos, contorno selectivo y texturas (óxido, veta, vendas, destellos).
  - `doc/tools/generate_loot_tables.py`: todos los pesos y cantidades.

**Terminado cuando:** probado en el juego por el usuario.
- [x] La pestaña del creativo muestra los 40 núcleos y los 16 ítems en pixel art. Ninguno sale como el cubo morado y negro de textura que falta.
- [x] Partes en blanco, armas en amarillo y tesoros en aguamarina. Los núcleos, del color de su grado. El tooltip muestra el lore.
- [x] El núcleo prismático cambia de color. El halo de los núcleos de grado alto, de la gema del chamán, de la lámpara y de la gema en bruto se ve bien en la mano y en el suelo.
- [x] Las armas se llevan en diagonal, como una herramienta vanilla.
- [x] Las armas no hacen más daño que el puño y se apilan de 16 en 16.
- [x] Al matar ~20 goblins sale casi siempre oreja, alguna daga y siempre su núcleo. Con Saqueo III salen más orejas.
- [x] El Great Goblin y el gran minero sueltan colmillos (a veces garrote, lámpara o broca). El Berserker suelta el trofeo, orejas y, a veces, el hacha.
- [x] Un cofre de campamento del piso 1 da monedas, anillos, cálices y alguna arma. Ni nada vanilla ni `mana_shard`, ni núcleos ni partes.
- [x] Un campamento con Loot `dungeonmanager:chests/goblin_mine_camp_floor1` da picos, lámparas o brocas y `mana_shard`.
- [x] Un cofre de boss del piso 1 trae siempre gema en bruto, hacha o ídolo.
- [x] En el servidor dedicado arranca sin crash.

---

## Fase 21: Goblin ballestero y goblin piromante ✅

Dos goblins nuevos, **menos comunes y más fuertes**, que aparecen a partir del **piso 2**. El piso 2 se parece al 1, pero es más difícil. Referencias del usuario: `doc/references/goblin_crossbowman.webp` y `doc/references/goblin_pyromancer.webp`.

Se hace en dos partes (decidido con el usuario): **21a** el ballestero (1.16.0) y **21b** el piromante (1.17.0). Las cifras de detalle de cada parte se cierran al planificarla; la 21b se planifica después de probar la 21a.

### Goblin ballestero (`dungeonmanager:goblin_crossbowman`)
- **Concepto (imagen):** capucha de cuero oscuro con un mechón negro saliendo por arriba, aros en las orejas y ojos amarillos que brillan. Brazaletes y correas de cuero, cinturón con bolsas y carcaj de virotes a la cadera. Faldón de tela rasgada y botas de cuero. **Ballesta de madera con runas verdes que brillan.**
- **Comportamiento / IA:**
  - A distancia, como el arquero, pero lento y fuerte: **1 disparo cada ~4,5 s**.
  - **Apuntado visible:** se para y apunta **1 s**, con una línea de partículas rojas hacia el objetivo y el clic de la ballesta. Después dispara.
  - **Virote** propio, rápido y recto. Atraviesa a los mobs del mod sin dañarlos, como las flechas del arquero.
  - **El 40 % del daño ignora la armadura, la Protección y la Resistencia**; el otro 60 % entra como un golpe normal. Motivo: la Resistencia hacía invencible a un jugador muy equipado del servidor.
  - Se hace con dos golpes de tipos de daño propios y etiquetas vanilla (`bypasses_armor`, `bypasses_effects`, `bypasses_enchantments`, `bypasses_cooldown` para la invulnerabilidad de 10 ticks). **Sin mixins.**
- **Stats base:** vida **300**, daño **5** por virote (el arquero tiene 2).

### Parte 21a: goblin ballestero ✅ (1.16.0)

**Decidido al planificar:**
- Alcance **18 bloques**. No se mueve de lado: se acerca si estás lejos o fuera de su vista, retrocede si estás a menos de 7 y, si no, se queda quieto. Al apuntar se planta.
- **Apunta 1 s** (clic de ballesta y línea de partículas rojas, cortada en el primer bloque) y **fija la puntería 0,25 s antes de disparar**: un paso de lado en el último momento lo esquiva. Recarga 3,5 s (un disparo cada 4,5 s). El primero, 1 s después de verte.
- **Virote** `dungeonmanager:goblin_bolt`: velocidad 3 (el doble que la flecha del arquero), sin gravedad ni dispersión. No se clava: se rompe en los bloques y desaparece a los 3 s.
- **Daño en dos golpes** (verificado en el bytecode de 1.20.1: `bypasses_effects` se salta la Resistencia y la Protección; `bypasses_cooldown`, la invulnerabilidad):
  - 60 % con `goblin_crossbow_bolt` (`is_projectile`), un golpe normal.
  - 40 % con `goblin_crossbow_pierce` (`bypasses_armor`, `bypasses_effects`, `bypasses_enchantments`, `bypasses_cooldown`, `no_knockback`).
  - Un escudo levantado lo para entero. Mismo mensaje de muerte para los dos.
- Stats: vida 300, daño 5, velocidad 0,26, armadura 3, detección 28.
- **Loot:** núcleo diminuto, oreja (90 %) y **ballesta goblin** (`goblin_crossbow`, arma en pixel art con runas verdes) al **8 %** (+1 % por Saqueo). La ballesta sale también en los cofres de campamento y de boss **solo del piso 2 al 5**.
- **Modelo:** base del arquero (64×64). Huesos `hood`, `tuft` (mechón), aros en las orejas, brazaletes, hombrera, `quiver` (virotes a la cadera), `pouches`, faldón rasgado, botas y `crossbow` (en su pose de apuntar; `idle` y `walk` la bajan).
  - Animaciones: `idle`, `walk`, `aim` (subir la ballesta y mantener), `attack` (retroceso del disparo) y `reload` (bajarla y tensar).
  - Glowmask: ojos amarillos y runas verdes.
  - Todo sale de `doc/tools/generate_goblin_crossbowman.py`, también la textura del virote.
- Código: `GoblinCrossbowmanEntity`, `GoblinCrossbowAttackGoal` y `GoblinBoltEntity`. Sin mixins.

**Terminado cuando:** probado en el juego por el usuario.
- [x] El huevo está en las pestañas del creativo. El modelo se parece a la imagen; los ojos y las runas brillan en la oscuridad.
- [x] Desde ~18 bloques se planta, sale la línea roja y el clic, y dispara al segundo. Recarga con su animación; ~4,5 s entre disparos. Retrocede si te acercas a menos de 7.
- [x] Un paso de lado en el último momento esquiva el virote. El virote va recto y rápido y no se queda clavado.
- [x] Con armadura completa, Protección IV y Resistencia II, el virote sigue quitando bastante (el 40 % entra). El campo *Daño* de Stats lo cambia.
- [x] Un escudo lo bloquea entero. No hiere a los otros goblins.
- [x] Sale su mensaje de muerte. Suelta núcleo diminuto (grado según el piso), oreja y, a veces, la ballesta goblin. Los cofres del piso 2+ pueden dar la ballesta; los del piso 1, no.
- [x] En el servidor dedicado arranca sin crash.

### Parte 21b: goblin piromante ✅ (1.17.0)

**Decidido al planificar:**
- **Arma:** la **brasa eterna** (`eternal_ember`), un carbón que nunca se apaga, con halo naranja. Cae al **8 %** (+1 % por Saqueo) y sale en los cofres de campamento y de boss del piso 2 al 5.
- **Bola de fuego:** cada 4 s (la primera a 1,5 s), `× 1,0`. Lenta (0,6 bloques/tick), explota en 2,5 bloques y prende fuego 3 s. Sin romper bloques ni `createExplosion`.
- **Charco de llamas:** cada 10 s (el primero a 4 s), círculo de 2,5 bloques, 1,2 s de carga. Arde 4 s y hace `× 0,4` y fuego 2 s cada segundo.
- **Lluvia de brasas:** cada 15 s (la primera a 8 s), 4 círculos de 1,5 bloques (uno en los pies del objetivo y tres a 1,5–3 bloques). 1 s de carga y estallan cada 0,3 s, con `× 0,8` y fuego 2 s cada uno.
- **Manotazo de fuego** (`KiteGoal`): `× 0,5`, empuje y fuego 2 s.
- Stats: vida 260, daño 4, velocidad 0,27, armadura 2, detección 24 y 10 de XP. Inmune al fuego.
- **Código:** `GoblinPyromancerEntity`, `GoblinPyromancerSpellGoal` y `PyromancerFireballEntity`.
  - `ShamanCircleEntity` gana los tipos `FLAME_POOL` y `EMBER`, que se dibujan con texturas naranjas (`pyromancer_circle_*.png`).
  - La bola de fuego tiene su propio modelo GeckoLib (`pyromancer_fireball.geo.json`, animación `spin`): núcleo al rojo blanco dentro de una corteza de fuego rota que gira y late. Se dibuja a plena luz.
  - Sin mixins.
- **Modelo:** capucha con punta (`hood_tip`), túnica gris rasgada con cordón dorado y una llama en cada mano (`right_flame` y `left_flame`).
  - Las llamas se contrarrotan en las animaciones para que ardan siempre hacia arriba.
  - Animaciones: `idle`, `walk`, `attack`, `cast_fireball`, `cast_pool` y `cast_embers`.
  - Glowmask: los ojos y las llamas.
  - Sale de `doc/tools/generate_goblin_pyromancer.py`, igual que el modelo y la textura de la bola de fuego.

**Terminado cuando:** probado en el juego por el usuario.
- [x] El huevo tiene textura y está en las pestañas del creativo. El modelo se parece a la imagen. Los ojos rojos y las llamas de las manos brillan a oscuras y sueltan brasas.
- [x] Mantiene unos 12 bloques. Si lo arrinconas, te da el manotazo, te empuja y te prende fuego.
- [x] La bola de fuego es lenta y se esquiva. Al explotar hace daño en área y prende fuego 3 s, sin romper bloques ni herir a los goblins.
- [x] El charco naranja carga, arde 4 s y quema cada segundo. Si sales, dejas de recibir daño.
- [x] La lluvia de brasas pone 4 círculos que estallan en cadena y se puede esquivar moviéndose.
- [x] Salen sus 3 mensajes de muerte. Suelta núcleo diminuto, oreja y, a veces, la brasa eterna. Los cofres del piso 2 al 5 pueden darla.
- [x] El chamán sigue igual (círculos menta, erupción y raíces).
- [x] En el servidor dedicado arranca sin crash.

### Goblin piromante (`dungeonmanager:goblin_pyromancer`)
- **Concepto (imagen):** capucha marrón puntiaguda y ojos rojos que brillan. Túnica gris rasgada con un cordón dorado en la cintura. **Sin bastón:** lanza **llamas con las manos**; en cada mano lleva una llama animada con glowmask que suelta brasas.
- **Comportamiento / IA:** como el chamán. Mantiene la distancia (~12 bloques) y, si lo arrinconan, te aparta con un manotazo de fuego.
- **Hechizos:**
  1. **Bola de fuego:** proyectil lento que explota en área al impactar, **sin romper bloques**, y prende fuego unos 3 s.
  2. **Charco de llamas:** círculo naranja en el suelo (misma técnica que `shaman_circle`). Tras la carga, el suelo arde 4 s y quema cada segundo a quien esté dentro.
  3. **Lluvia de brasas** (rara, cada ~15 s): 3–4 círculos pequeños alrededor del objetivo que estallan uno tras otro.
  - Ningún ataque daña a los mobs del mod. Tipos de daño propios, con mensajes de muerte.
- **Stats base:** vida **260**, daño **4** (el chamán tiene 3). Tiene que pegar más que el chamán.

### Común a los dos
- **Loot:** núcleo **diminuto** (grado según el piso) y oreja de goblin. Con probabilidad baja, su arma: una **ballesta goblin**, y algo de fuego para el piromante (por decidir con el usuario). Las armas también van a los cofres de tesoro. Ítems en pixel art 32×32, como en la fase 20b.
- Huevos en la pestaña del creativo, traducciones en `es_es` y `en_us`, animaciones GeckoLib (`idle`, `walk`, `attack` y las de las habilidades) y sonidos provisionales vanilla.
- **Fuera de esta fase:** el mineral nuevo para las minas.

---

## Fase 22: Autocompletado de loot tables en la GUI del campamento ✅ (1.18.0)

Pedido por el usuario al terminar la 21a. Hoy, el campo **Loot** del formulario de campamento es un texto libre donde hay que escribir el id completo (`dungeonmanager:chests/goblin_camp_floor2`).

- **Autocompletado** en el campo Loot, como el de **Entidad** en los spawns: una lista desplegable que se filtra al escribir y se elige con el ratón o el teclado.
- **Nombres que se entiendan:** la lista muestra un nombre legible, no la ruta. Por ejemplo, "Cofre de campamento goblin · piso 2", "Cofre de campamento minero · piso 3" o "Cofre de boss goblin · piso 1". Al elegirlo, se guarda el id real.
- Se mantiene la regla de siempre: el servidor valida que la loot table existe.

**Decidido al planificar:**
- La lista ofrece **solo las tablas de cofres del mod** (`dungeonmanager:chests/*`), más **"Sin loot (cofre vacío)"**.
- El **servidor envía la lista** al final del paquete del estado de la GUI, porque el cliente de un servidor dedicado no tiene los datos de loot. Una tabla nueva del mod, o de un datapack en ese namespace, sale sola.
- **Nombres:** traducción `loot_table.dungeonmanager.chests.<ruta>` en `es_es`/`en_us` (la escribe `generate_loot_tables.py`); sin traducción, un nombre sacado de la ruta.
- El campo **muestra el nombre**, también al editar. Al guardar, el nombre se convierte en su id; vacío o "Sin loot" se guarda vacío; cualquier otro texto se envía tal cual, como id escrito a mano.
- La lista desplegable se extrae a `client/ui/SuggestionDropdown`, que usan el campo Entidad y el campo Loot.

**Terminado cuando:** probado en el juego por el usuario.
- [x] Al enfocar el campo Loot sale la lista con "Sin loot" y las 15 tablas con su nombre, y la ruta en gris. Escribir "boss" o "piso 3" la filtra. Se elige con el ratón o con flechas y Enter/Tab.
- [x] Al elegir una, el campo muestra su nombre y, al guardar, el cofre usa esa tabla (un cofre de mineros da *mana shards*).
- [x] "Sin loot" deja el cofre vacío. Un id escrito a mano que existe se guarda; uno que no existe da el error de siempre.
- [x] Al editar un campamento guardado, el campo muestra el nombre de su tabla. Cambiar campamento ↔ zona de boss cambia la tabla por defecto como antes.
- [x] El autocompletado del campo Entidad funciona igual que antes.
- [x] En inglés, los nombres salen en inglés. En el servidor dedicado, la lista aparece.

## Fase 23: Goblin jinete de lobo (patrullero de pasillo)

Referencia: [references/goblin_wolf_rider.webp](references/goblin_wolf_rider.webp). Es un goblin con lanza montado sobre un lobo gris grande, con capa roja y hombrera de pinchos.

- **Papel:** patrulla los pasillos entre campamentos. Aparece del **piso 3 al 5**.
- **Dificultad base:** más alta que la del piromante y la del ballestero (ver "El escalado no basta" en [progresion.md](progresion.md)). Las stats exactas se fijan al planificar la 23a.
- **Diseño técnico:** una sola entidad (goblin y lobo en un mismo modelo GeckoLib), no dos entidades montadas. Así se evitan problemas de monturas y desmontes.

### Parte 23a: modelo y movimiento ✅ (1.19.0)
- La entidad, el modelo y la textura en cubos, con las animaciones `idle` y `walk` (el lobo al trote y el goblin botando encima).
- Stats base, huevo, traducciones y la pestaña del creativo.
- La IA es provisional (cuerpo a cuerpo simple con un `attack` básico) hasta la 23b.

**Decidido al planificar:**
- `dungeonmanager:goblin_wolf_rider` (`GoblinWolfRiderEntity`): vida **450**, daño **6**, velocidad **0,36**, armadura **5**, empuje **0,4**, detección **32** y 10 de XP.
  - El ballestero tiene 300 de vida, 5 de daño, velocidad 0,26 y 3 de armadura.
  - El piromante tiene 260, 4, 0,27 y 2.
- **Hitbox 1,3 × 2,0** (elegido por el usuario): ajusta al modelo, pero necesita pasillos de 2 de ancho.
  - Con ese ancho, el alcance cuerpo a cuerpo vanilla ya es de ~2,7 bloques, suficiente para la lanza.
  - Sube escalones de 1 bloque sin saltar.
- **IA provisional:** como la del goblin guerrero (`MeleeAttackGoal`, deambular y buscar jugadores).
- **Sonidos provisionales:** los del lobo vanilla.
- **Modelo:** sale de `doc/tools/generate_goblin_wolf_rider.py`, igual que la textura de 128×128 y las animaciones. Los UV de caja usan el tamaño del cubo redondeado hacia abajo, como hace GeckoLib (`Math.floor`): con `ceil`, la textura no cuadraba en los cubos de medida decimal.
  - Huesos del lobo: `wolf_body`, `wolf_neck`, `wolf_head`, `wolf_jaw`, `wolf_tail` > `wolf_tail_tip` y patas en dos piezas (`wolf_leg_fl/fr/bl/br` > `*_lower`), para que rodillas y corvejones se doblen al trotar.
  - Detalle del lobo (pedido por el usuario tras la primera versión): melena en capas sobre la cruz y el cuello, gorguera en el pecho y la garganta, cejas marcadas, trufa, colmillos sueltos, lengua, orejas de dos piezas con el interior rosado, carrilleras, mechones en codos, caderas y cola, manta bajo la silla y pelaje con mechones claros y oscuros (lomo más oscuro, vientre claro).
  - Huesos del goblin: `rider`, `head`, orejas, `right_arm` con la `spear`, `left_arm` con la `shoulder_pad`, `cape` y piernas.
  - Glowmask: los ojos del lobo.
  - Animaciones: `idle`, `walk` (trote en diagonal, con el goblin botando con desfase) y `attack` (lanzazo provisional y mordisco al aire).
- **Loot** (sistema de la fase 20):
  - Núcleo **pequeño**.
  - Oreja (90 %) y **colmillo de lobo** (`wolf_fang`, 1–2, +Saqueo).
  - **Lanza goblin** (`goblin_spear`) al 8 % (+1 % por Saqueo). También sale en los cofres de campamento y de boss **solo del piso 3 al 5**.
  - Sprites de 32×32 en `generate_item_sprites.py`.

**Terminado cuando:** probado en el juego por el usuario.
- [x] El huevo sale en las pestañas del creativo con su nombre. El modelo se parece a la imagen y los ojos del lobo brillan un poco a oscuras.
- [x] Quieto, el lobo jadea y mueve la cola, y el goblin se balancea. Andando, el lobo trota con las patas en diagonal y el goblin bota encima. La cabeza del goblin sigue al jugador.
- [x] Persigue y pega con el lanzazo (y el lobo chasquea las fauces). Va claramente más rápido que un goblin a pie y sube escalones de 1 bloque.
- [x] Cabe por un pasillo de 2 de ancho. Las stats de la pestaña Stats y el escalado por piso se le aplican.
- [x] Suelta núcleo pequeño, oreja, 1–2 colmillos de lobo y, a veces, la lanza goblin. Los cofres de los pisos 3 a 5 pueden dar la lanza; los de los pisos 1 y 2, no.
- [x] En el servidor dedicado arranca sin crash.

### Parte 23b: ataques y habilidades ✅ (1.20.0)

**Decidido con el usuario:**
- **Habilidades:** lanzazo largo, carga del lobo y aullido de manada. El mordisco desgarrador se descartó.
- **Ritmo "golpear y alejarse":** tras el combo de lanzazos se retira y vuelve cargando.
- Daño = `attack_damage` (6) × factor.

**Lanzazo largo** (`GoblinWolfRiderMeleeGoal`):
- Alcance de 3,5 bloques + medio ancho del objetivo, uno cada 1,5 s, `× 1,0` (`goblin_wolf_rider_spear`).
- **Cada 3.er golpe, lanzazo perforante:** 0,4 s de aviso (pose `pierce` y roce metálico) y `× 1,3`.
  - El 70 % entra normal y el 30 % con `goblin_wolf_rider_pierce`, que lleva las etiquetas del virote del ballestero.
  - Retroceder lo esquiva.

**Retirada** (`GoblinWolfRiderRetreatGoal`):
- Tras el perforante se aleja a 8–10 bloques (×1,2, 3 s como mucho, con `FuzzyTargeting`) y deja la carga lista.

**Carga del lobo** (`GoblinWolfRiderChargeGoal`):
- Con el objetivo a 6–14 bloques y a la vista, cada 10 s. La primera a los 3 s, o tras la retirada.
- 0,8 s agachado. La dirección se fija 0,25 s antes de salir.
- Luego 0,9 bloques/tick durante 1,2 s con `move(SELF)`.
- Golpe único por jugador: `× 1,6` (`goblin_wolf_rider_charge`), empuje 1,4 + 0,4 y Lentitud II 2 s.
- Contra un muro: aturdido 1,5 s. En un campamento se para en el borde.

**Aullido de manada** (`GoblinWolfRiderHowlGoal`):
- Una vez por combate al bajar del 50 %. Se guarda en el NBT (`Howled`) y se reinicia con el combate del campamento.
- Efecto propio `pack_fury` (`PackFuryStatusEffect`): +20 % de velocidad y +30 % de daño (`MULTIPLY_TOTAL`) durante 8 s, para los mobs del mod a 12 bloques.
- **Por qué no Fuerza I:** suma +3 fijo y triplicaría casi al goblin guerrero.

**Animaciones y sonidos:**
- Animaciones nuevas, en el mismo script: `pierce`, `charge_windup`, `charge` (galope), `stunned` y `howl`, más el icono del efecto.
- Sonidos provisionales de vanilla: lobo, rávager, caballo y tridente.

**Terminado cuando:** probado en el juego por el usuario.
- [x] Los lanzazos llegan desde unos 3,5 bloques, uno cada 1,5 s.
- [x] Al 3.er golpe echa la lanza atrás y suena el roce; el perforante entra en parte con armadura completa, Protección y Resistencia. Retroceder a tiempo lo esquiva y un escudo lo para.
- [x] Tras el perforante se aleja al trote y vuelve cargando.
- [x] La carga avisa (agachado, gruñido y polvo), se esquiva con un paso lateral en el último momento, arrolla, empuja y aplica Lentitud II. Contra un muro se queda aturdido 1,5 s con estrellas. No atraviesa bloques y sube escalones.
- [x] Al bajar del 50 % aúlla una sola vez: los goblins cercanos y él van más rápido y pegan más durante 8 s (partículas de enfado).
- [x] Salen los mensajes de muerte de la lanza y de la carga. No hiere a otros goblins.
- [x] En el servidor dedicado arranca sin crash.

## Fase 24: Rutas de patrulla ✅ (1.21.0)

Diseñar a mano en la GUI un recorrido de puntos (de A a B, o en bucle) para que los patrulleros lo sigan.

**Decidido con el usuario:**
- **Puntos:** botón **+ Mi posición** (centro del bloque, detrás del punto seleccionado). Además, cada punto se edita a mano (X/Y/Z), se reordena (↑/↓) y se quita.
- **Modelo:** las rutas son una **entidad de la dungeon** (`routes`: id, modo y puntos) que se asigna a un spawn con su campo **Ruta** (`route`). Varios spawns pueden compartir una ruta.
- **Modo** por ruta: **Ida y vuelta** (por defecto) o **Bucle**.
- **Pausa propia en cada punto**, en segundos (0–600).
- **Combate:** persigue con su IA normal y luego vuelve andando al punto más cercano. No hay teletransporte.
  - **Correa:** a más de 32 bloques de la ruta suelta al objetivo y vuelve hasta estar a 6.
  - **Reinicio:** herido, 10 s sin objetivo y sin perder vida → se cura del todo, pierde los efectos dañinos y el fuego, y se llama a `onCampCombatReset()`. Lleva corazones y tintineo.
- **Visualización** con el resaltado del cliente:
  - La ruta que se edita se ve siempre, aunque el resaltado esté apagado.
  - Las demás rutas, con **Resaltar** activado.
  - Cubos en los puntos (el primero en verde), líneas entre ellos y el punto seleccionado parpadeando.
- Vale para **cualquier mob del mod** de un spawn **suelto**. Ni en campamentos ni en mobs vanilla o de otros mods: el servidor lo rechaza.

**Decidido al planificar:**
- **Límites:**
  - 32 rutas por dungeon, de 2 a 32 puntos por ruta y todos los puntos dentro de la dungeon.
  - Como mucho **32 bloques entre puntos consecutivos**, porque el pathfinding no llega más lejos. La GUI marca en rojo el punto que se pasa.
- **Borrador estático en la GUI:** sobrevive a cerrar la ventana para ir andando al siguiente punto. Solo se envía al servidor con Añadir / Guardar, y el paquete `route_action` lleva la ruta entera.
- **Sin mixins:** `PatrolManager` (cada 5 ticks) da a cada mob una copia de la ruta (`PatrolPath`), que no se guarda en NBT.
- **Goals:**
  - `PatrolGoal`, prioridad 4, por encima de deambular (5) y solo sin objetivo. Si en 10 s no llega a un punto, lo salta.
  - `ReturnToPatrolGoal`, prioridad 0.
- El punto por el que va cada mob no se guarda: al aparecer, tras un combate o tras recargar, sigue desde el más cercano.
- **Refactor:** la curación del reinicio de combate se saca de `CampManager` a `CombatReset`, que comparten campamentos y patrullas.
- **Cambio visible en la GUI:** el selector de secciones pasa a dos filas (Spawns / Minas, Camp. / Rutas). El campo Ruta del spawn va a la derecha del Intervalo, con autocompletado.

**Terminado cuando:** probado en el juego por el usuario.
- **Curvas:** entre punto y punto el mob usa el pathfinding, así que dobla las esquinas solo. Conviene poner un punto en cada curva cerrada, cruce o ramificación, para evitar atajos y no pasarse del alcance del pathfinding.
- [x] Un mundo con un `dungeon_manager.json` anterior carga sin errores, y sus spawns y campamentos siguen igual.
- [x] Crear una ruta con varios puntos usando "+ Mi posición", cerrando y abriendo la GUI entre punto y punto. Editar, reordenar y quitar puntos. En el mundo se ven los cubos y las líneas.
- [x] Un spawn de `goblin_wolf_rider` con la ruta recorre los puntos, hace las pausas y respeta el modo (ida y vuelta / bucle).
- [x] Persigue a un jugador. Al perderlo, o al alejarse 32 bloques de la ruta, vuelve andando. A los 10 s sin daño se cura (corazones).
- [x] El servidor rechaza: ruta en un spawn de campamento, ruta en un mob vanilla, puntos fuera de la dungeon y puntos a más de 32 bloques.
- [x] Renombrar o eliminar una ruta actualiza o suelta sus spawns.
- [x] En el servidor dedicado arranca sin crash.

---

## Fases siguientes 💬

Por definir, en este orden aproximado: el resto de goblins de los pisos 1–5 (si surgen ideas al construir la dungeon), la fauna de pasillo (por ejemplo, murciélagos) y el boss del piso 5.

**Ideas nuevas (pendientes de definir):**
- El **Brute Goblin** que estaba pendiente es, en realidad, el **Great Goblin** en su papel de tanque (fase 12).
- El usuario pasará los **modelos** de los próximos goblins.

Para cada mob, decidir:
- Nombre y concepto.
- Comportamiento: cuerpo a cuerpo, a distancia, invocador, jefe…
- Stats base.
- Drops (*loot table*).
- Modelo, textura y animaciones (quién las hace y con qué herramienta).
- Sonidos.

Plantilla para añadir cada mob a esta lista:

```markdown
### <Nombre>
- Concepto:
- Comportamiento / IA:
- Stats base: vida __, daño __, velocidad __, armadura __
- Drops:
- Modelo / animaciones:
- Notas:
```
