# Roadmap de Dungeon Manager

Plan por fases. Cada fase incluye su objetivo, el alcance, los criterios para darla por terminada y un **prompt listo para pegar en Claude Code en modo plan**. Las reglas generales están en [CLAUDE.md](../CLAUDE.md) y no hace falta repetirlas en los prompts.

Estado: ✅ hecha · 🔄 en curso · ⏳ pendiente · 💬 por definir

| # | Fase | Estado |
|---|---|---|
| 0 | Gestión solo por GUI (`/dungeon` abre la interfaz) | ✅ |
| 1 | Rediseño de la interfaz | ✅ |
| 2 | Base de mobs propios + primer mob de prueba | 🔄 (implementada, falta probarla en el juego) |
| 3 | Estadísticas personalizadas por spawn desde la GUI | ⏳ |
| 4 | Mobs del mod (goblin, etc.) | 💬 |

> **Orden:** la fase 2 va antes que la 3 porque, para personalizar las stats de "nuestros mobs", primero tiene que existir al menos uno con el que probar.

---

## Balance objetivo (aplica a todos los mobs definitivos)

El goblin actual (16 PV, 3 de daño) es **solo de prueba**. Los mobs definitivos tienen que estar equilibrados para el nivel real del grupo en Prominence II:

- Jugadores entre **nivel 50 y 65**, con **200–300+ de vida**.
- Daño de los jugadores: por ejemplo, una ballesta que hace **~170 por flecha**.
- La **primera zona** de la dungeon tiene que ser un reto ya a ese nivel. Si los mobs tienen stats de vanilla, el grupo pasa sin despeinarse.
- Más adelante habrá armas y armaduras del mod que harán escalar al jugador rápido, así que el balance se revisará entonces.

**Datos del modpack** (sacados de la instancia local):
- **AttributeFix** sube los límites vanilla: vida y daño hasta 10 000 000, armadura hasta 100 y dureza hasta 20. Los rangos de validación de la fase 3 **no** deben limitar la vida a 1024 (el límite vanilla).
- **Custom Entity Attributes** (de Prominence) aplica a *todos* los mobs, incluidos los nuestros, **+3 de daño y +15 % de velocidad de ataque en el Nether** y **+5 de daño y +20 % en el End**. En el Overworld no suma nada globalmente. Hay que tenerlo en cuenta si una dungeon está en esas dimensiones.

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
- [ ] Compila y no hay solapamientos con escala de GUI 2, 3 y 4.
- [ ] Todas las acciones actuales siguen funcionando (crear y borrar dungeon, pos1/pos2, añadir, editar, activar y borrar spawn, highlights, refresh).
- [ ] Hay hueco previsto para un panel de stats.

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
- [ ] El mob de prueba se puede seleccionar en un spawn y aparece en la dungeon.
- [ ] Funciona en un servidor dedicado (no hay clases de cliente cargadas en el servidor).
- [ ] No aparece de forma natural fuera de las dungeons.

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
- [ ] Un spawn con vida 60 genera goblins con 60 de vida, y uno sin modificaciones genera goblins con la vida base.
- [ ] Las stats se mantienen al reiniciar el servidor (tanto en el JSON como en los mobs vivos).
- [ ] Con un mob vanilla o de otro mod, el panel aparece desactivado y el servidor rechaza las stats.
- [ ] Un `dungeon_manager.json` antiguo, sin el campo de stats, se sigue cargando bien.

**Prompt:**

```text
Fase 3 del doc/roadmap.md: stats personalizadas por spawn para mobs del namespace dungeonmanager.
Sigue el "Diseño acordado" de esa sección. En el plan, detalla los cambios en SpawnDefinition,
el protocolo de red (GUI_ACTION/GUI_STATE), la validación en el servidor, cómo se aplican las
stats al generar el mob y el panel de la GUI. Mantén la compatibilidad con los JSON antiguos.
```

---

## Fase 4: Mobs del mod 💬

Por definir. Una dungeon es solo un área y los spawns se colocan a mano dentro de ella; **no hay pisos ni niveles** en el mod. Por eso un mob no "pertenece" a ningún sitio: aparece donde se coloque su spawn, y su dificultad se ajusta con las stats del spawn (fase 3).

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
