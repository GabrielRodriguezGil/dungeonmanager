# Dungeon Manager

Mod para **Minecraft 1.20.1 (Fabric)** que permite definir *dungeons* (zonas rectangulares del mundo) y colocar dentro de ellas **puntos de aparición de mobs** (*spawns*) que se regeneran solos siguiendo unas reglas fijas, **campamentos** que agrupan spawns para que salgan y se reinicien juntos (con un **cofre de recompensa** que se abre al limpiarlos y un **reloj holográfico** que dice cuánto falta para que reaparezcan), **rutas de patrulla** que los mobs patrulleros recorren punto a punto, y **minas** cuyas menas vuelven a salir un tiempo después de picarlas.

Está pensado para un servidor dedicado multijugador (modpack objetivo: *Prominence II RPG: Hasturian Era 3.9.12*). El servidor es quien manda: guarda los datos, decide cuándo aparece cada mob y valida todo lo que llega desde el cliente.

### La idea de la dungeon

La dungeon se inspira en *DanMachi*: es un **cúmulo de maná** que crece cuanto más se baja. Los primeros pisos son cuevas pobladas de goblins; más abajo habrá auténticos ecosistemas internos, con más criaturas y más interacciones piso a piso. El maná aflora en las minas del piso 1 como **cristales de maná**, que los jugadores pican para conseguir *mana shards*.

---

## Índice

1. [Conceptos](#conceptos)
2. [Requisitos e instalación](#requisitos-e-instalación)
3. [Flujo de trabajo rápido](#flujo-de-trabajo-rápido)
4. [Reglas de los spawns](#reglas-de-los-spawns)
5. [Campamentos](#campamentos) (y [zonas de boss](#zonas-de-boss))
6. [Rutas de patrulla](#rutas-de-patrulla)
7. [Pisos y escalado](#pisos-y-escalado)
8. [Minas regenerables](#minas-regenerables) (y [cristales de maná](#cristales-de-maná))
9. [Abrir la interfaz](#abrir-la-interfaz)
10. [Interfaz gráfica](#interfaz-gráfica)
11. [Persistencia de datos](#persistencia-de-datos)
12. [Validaciones y límites](#validaciones-y-límites)
13. [Mobs del mod](#mobs-del-mod) (y [núcleos de maná](#núcleos-de-maná) y [partes, armas y tesoros](#partes-armas-y-tesoros))
14. [Extras](#extras)
15. [Estructura del código](#estructura-del-código)
16. [Compilar](#compilar)

---

## Conceptos

| Concepto | Qué es |
|---|---|
| **Selección** | Dos esquinas (`pos1` y `pos2`) que marca cada jugador. Es temporal, vive en memoria y es distinta para cada jugador. |
| **Dungeon** | Una caja (cuboide) con nombre, creada a partir de la selección. Guarda su dimensión (Overworld, Nether, etc.) y sus límites mínimo/máximo, **ambos incluidos**. |
| **Spawn** | Un punto **dentro** de una dungeon que hace aparecer un tipo de entidad (`minecraft:zombie`, mobs de otros mods…) cada cierto tiempo y en grupos de N. |
| **Campamento** | Un cuboide **dentro** de una dungeon (una sala) que agrupa spawns. Sus spawns salen todos juntos y no vuelven a salir hasta que se limpia el campamento entero y pasa su tiempo de espera. Ver [Campamentos](#campamentos). |
| **Piso** | Número opcional (1–100) de una dungeon: qué piso del cúmulo de maná es. Los mobs del mod que aparecen en ella escalan con él. Varias dungeons pueden tener el mismo piso. Ver [Pisos y escalado](#pisos-y-escalado). |
| **Mina** | Un cuboide **dentro** de una dungeon cuyas menas se regeneran solas: cuando un jugador pica una, en su sitio queda roca y la mena vuelve al cabo del intervalo. Ver [Minas regenerables](#minas-regenerables). |

Una dungeon puede tener tantos spawns como quieras. Cada spawn tiene:

| Campo | Descripción | Por defecto |
|---|---|---|
| `id` | Nombre del spawn, único dentro de su dungeon | — |
| `entityId` | Entidad a invocar, p. ej. `minecraft:skeleton` | `minecraft:zombie` |
| `x, y, z` | Posición exacta donde aparecen los mobs | Posición del jugador |
| `intervalTicks` | Tiempo que tarda en salir la siguiente oleada desde que muere el último mob (en el JSON se guarda en ticks: 20 ticks = 1 segundo; en la GUI se escribe en segundos) | `200` (10 s) |
| `batchSize` | Cuántos mobs salen en cada oleada | `1` |
| `enabled` | Si el spawn está activo o pausado | `true` |
| `camp` | ID del campamento al que pertenece. Vacío = spawn suelto, con su propio intervalo | `""` |

---

## Requisitos e instalación

- Minecraft Java **1.20.1**
- Fabric Loader **≥ 0.18.3**
- Fabric API **≥ 0.92.6+1.20.1** (la versión que trae Prominence II)
- **GeckoLib 4.7.4+** para Fabric 1.20.1, para los modelos animados de los mobs. Prominence II ya lo incluye; en otro modpack hay que añadirlo.
- Java **17+**

El `.jar` tiene que estar en la carpeta `mods/` del **servidor** y también en la del **cliente**, porque toda la gestión se hace desde la interfaz gráfica.

Para usar el comando y la GUI hace falta **permiso de operador nivel 2** (`/op`).

---

## Flujo de trabajo rápido

```text
1. Abre la interfaz                        →  /dungeon  (sale la vista "Nueva dungeon")
2. Ponte en una esquina de la zona         →  Esquina 1 · Mi posición
3. Ve a la esquina opuesta                 →  Esquina 2 · Mi posición
4. Escribe un nombre ("cripta")            →  Crear dungeon  (se selecciona sola)
5. Colócate donde quieras que salgan mobs  →  Posición · Aquí
6. Rellena ID, Entidad (minecraft:zombie), Intervalo (10 segundos) y Cantidad (3)  →  Añadir
7. Listo: 10 s después de que muera el último de los 3 zombis, salen otros 3.
```

---

## Reglas de los spawns

Son el núcleo del mod. Lo que sigue vale para los **spawns sueltos**; los que pertenecen a un campamento siguen las reglas de su [campamento](#campamentos). En **cada tick del servidor**, para cada spawn suelto de cada dungeon, se comprueba lo siguiente y, si alguna condición falla, ese tick no se hace nada:

1. **La dimensión de la dungeon está cargada** en el servidor.
2. **El spawn está activado** (`enabled = true`).
3. **No queda vivo ningún mob de la oleada anterior.** Un spawn no vuelve a generar nada mientras siga viva *cualquiera* de las entidades que creó. Esto evita que los mobs se acumulen sin límite.
4. **Ha pasado el intervalo desde que murió el último mob.** El temporizador de `intervalTicks` empieza cuando se limpia la oleada anterior.
5. **La entidad es válida**: existe en el registro y se puede invocar.
6. **La posición del spawn está dentro de los límites de la dungeon.**
7. **La zona del spawn está cargada** (hay algún jugador cerca). Nunca se generan mobs en chunks descargados.

Si se cumple todo, aparecen `batchSize` entidades en `(x, y, z)`. Solo se tienen en cuenta entidades **vivas** (`LivingEntity`); no se pueden usar, por ejemplo, flechas o barcos.

### Cómo se cuenta el tiempo

El intervalo empieza a contar **cuando muere el último mob de la oleada**, no cuando aparece:

1. El spawn genera la oleada.
2. Mientras quede algún mob vivo, no pasa nada, por mucho tiempo que pase.
3. Cuando muere (o desaparece) el último, arranca el temporizador.
4. Al cumplirse `intervalTicks`, sale la siguiente oleada.

Ejemplo con un intervalo de 10 segundos: el goblin aparece, se pasea 2 minutos, lo matas y **10 segundos después** sale otro.

**El temporizador corre siempre, en tiempo real.** El intervalo se mide en tiempo de reloj. Por eso sigue avanzando aunque no haya nadie en la dungeon, aunque todos se hayan desconectado e incluso con el servidor apagado. Si se cumple con la zona descargada, la oleada queda "lista" y aparece en cuanto alguien vuelve a cargar la zona.

Ejemplo: el jugador 1 mata al jefe (30 min) y se va. A los 45 minutos llega el jugador 2: el jefe ya está ahí esperándole.

Casos especiales:
- **Primera oleada**: al crear el spawn (o al arrancar el servidor sin ningún mob vivo de ese spawn), la oleada sale enseguida.
- **Servidor apagado o reiniciado**: el temporizador va en **tiempo real**. Se guarda la hora exacta en la que toca la siguiente oleada (`nextRunAt`), así que el tiempo con el servidor apagado también cuenta. Si faltaban 30 minutos y el servidor está apagado 2 horas, al arrancar la oleada ya está lista.
- **Lag**: como es tiempo real, si el servidor va lento (menos de 20 TPS), los 30 minutos siguen siendo 30 minutos de reloj.
- **Spawn pausado**: si la oleada muere mientras está pausado, el temporizador corre igualmente; al reanudarlo, sale en cuanto se cumpla.

### Seguimiento de los mobs

Cada mob generado se marca con una etiqueta interna única del spawn (`dungeonmanager.spawn.<uuid>`), y su UUID y el chunk donde está se guardan en el archivo de datos. Gracias a eso:

- **Muerte** → el mob deja de contar y el spawn queda libre.
- **Conversión** (zombi que se ahoga y pasa a ser *drowned*, aldeano que se convierte en zombi, etc.) → el mob nuevo **hereda** el seguimiento: el spawn sigue ocupado.
- **El chunk se descarga** (nadie cerca) → el mob sigue contando como vivo. Cuando el chunk vuelve a cargarse, el mob se reconoce por su etiqueta.
- **Desaparición** (*despawn* natural, `/kill`, `/tp` a otra dimensión…) → cuando el chunk donde estaba el mob está cargado y el mob ya no aparece en él, se olvida y el spawn queda libre.
- **Reinicio del servidor / salir y entrar al mundo** → el seguimiento se guarda en disco, así que **no se duplican oleadas** al reiniciar. El temporizador es de tiempo real, así que el tiempo con el servidor apagado también cuenta.

> **Nota:** como un spawn no repone mobs mientras quede uno vivo, si un mob se escapa lejos y su chunk queda descargado, el spawn no volverá a generar nada hasta que alguien pase por esa zona.

---

## Campamentos

Un campamento es una sala de la dungeon (por ejemplo, un campamento goblin con sus tiendas) cuyos mobs salen y se reinician **juntos**, para que se pueda **limpiar**. Los spawns sueltos se quedan para los jefes de final de piso y la fauna de pasillo.

### Flujo

```text
1. /dungeon → selecciona la dungeon → Camp. → +
2. Esquina 1 · Aquí y Esquina 2 · Aquí (o escribe las coordenadas). Mientras escribes, el área se ve en el mundo en amarillo.
3. ID ("campamento1") y Espera en segundos (por defecto 1800 = 30 min) → Añadir
4. Vista de spawns: coloca los spawns a mano dentro de la sala (el jefe en el centro, los arqueros a los lados…)
   y escribe "campamento1" en su campo Camp. Varios mobs en el mismo punto = un spawn con Cantidad > 1.
5. Sal de la sala: aparecen todos los mobs del campamento a la vez.
```

### Ciclo

1. **Activo**: han salido los mobs de **todos** los spawns del campamento. Mientras quede alguno vivo, no pasa nada.
2. **Limpio**: ha muerto (o desaparecido) el último. Empieza la **espera**.
3. **Espera**: el tiempo del campamento, en **tiempo real** como los spawns y las minas. Cuenta aunque la zona esté descargada o el servidor apagado.
4. **Reinicio**: al acabar la espera, vuelven a salir todos los mobs, pero **solo si no hay ningún jugador dentro del área** (los espectadores no cuentan) y si la zona de todos sus spawns está cargada. Así nunca aparecen encima de nadie ni sale medio campamento. Mientras tanto, el campamento queda **listo**.

Reglas:
- **Los spawns de un campamento no reaparecen por separado.** Su Intervalo no cuenta (la GUI lo muestra en gris). Cantidad, entidad, posición y stats se usan igual.
- Un spawn **pausado** no sale en el siguiente reinicio. Si todos están pausados, el campamento no reaparece.
- Un campamento nuevo empieza **listo**: sale en cuanto no haya nadie dentro, así que sal de la sala después de crearlo.
- Si un mob se queda vivo en un chunk descargado, el campamento sigue activo hasta que alguien pase por allí.

### Campamentos cerrados

Mientras la oleada está fuera, **ningún mob sale del área del campamento**, así que el último mob siempre está en la sala:

- **No persiguen fuera.** Si su objetivo sale del área, los mobs del mod se paran en el borde. Desde dentro siguen atacando a quien esté fuera: los arqueros y chamanes disparan, y el melee pega si alcanza.
- **Si los sacan a la fuerza** (empujón, golpe en área, agua…), los mobs del mod **vuelven andando**. Si a los **3 s** siguen fuera, o están a más de **4 bloques** del área, se **teletransportan** a su punto de spawn (partículas de portal y sonido de enderman).
- **Reinicio de combate:** si **no hay ningún jugador vivo dentro del área** durante **10 s**, todos los mobs vuelven a su punto de spawn (los que estén a más de 2 bloques, con teletransporte), se **curan del todo**, pierden los efectos negativos y el fuego, y olvidan a su objetivo. Los que se curan echan corazones. Mientras siga sin haber nadie dentro, cada segundo se vuelve a curar a los que hayan recibido daño: **un campamento no se puede debilitar desde fuera**. Los buffs no se quitan.
- El Goblin Berserker, además, pierde la furia en el reinicio (puede volver a rugir), sus refuerzos desaparecen y el hacha vuelve a su mano. Su **salto aplastante solo cae dentro del área**: si el jugador está fuera, el círculo rojo se coloca en el punto del área más cercano (si queda a menos de 3 bloques, no salta). Los guerreros que invoca tampoco salen del área andando.
- **Mobs vanilla o de otros mods** en un campamento: no se toca su IA, así que pueden perseguir fuera, pero se teletransportan igual (3 s / 4 bloques) y también tienen el reinicio de combate.
- Los **spawns sueltos** no cambian: sus mobs persiguen sin límite.
- Las cifras son constantes en el código (`CampManager`), sin campo en la GUI.
- Los spawns que añadas a un campamento activo no salen hasta el siguiente reinicio. Para aplicar cambios al momento, usa **Reiniciar**.
- **Reiniciar** (botón): elimina los mobs vivos del campamento (sin loot) y lo deja listo. Vuelve a salir en cuanto no haya nadie dentro.
- **Pausar**: el campamento no se reinicia mientras esté pausado. Los mobs que ya hay siguen ahí.
- **Eliminar** un campamento: sus spawns pasan a ser **sueltos** (con su propio intervalo) y sus mobs vivos siguen en el mundo.
- El servidor comprueba que el campamento del spawn existe y que el spawn está **dentro** de su área. Al mover las esquinas de un campamento, se rechaza el cambio si alguno de sus spawns quedaría fuera. Al renombrarlo, sus spawns se actualizan solos.

### Cofre de campamento

El **Cofre de campamento** (`dungeonmanager:camp_chest`, en la pestaña *Dungeon Manager* del creativo) es la recompensa por limpiar un campamento.

- **Se asocia solo:** pertenece al campamento en cuya área está colocado. No hay que configurar nada más. Puede haber varios en un campamento (cada uno da su propio loot). Fuera de un campamento no se abre.
- **Bloqueado** (con cadenas y candado) mientras la oleada está fuera, y también después de **Reiniciar** o de crear el campamento, hasta que se limpia. Al intentar abrirlo, la barra de acción dice cuántos enemigos quedan.
- Se **desbloquea al limpiar** el campamento (pierde las cadenas) y sigue abierto durante la espera, hasta que el campamento vuelve a salir.
- **Loot por jugador:** cada jugador ve su propio cofre de 27 casillas, que se llena con la *loot table* del campamento la primera vez que lo abre en ese ciclo. Lo que no se lleve se queda ahí hasta el reinicio. En pareja, cada uno tiene su botín.
- **Solo lootean los que participaron:** los jugadores que estuvieron dentro del área del campamento **o a menos de 8 bloques** en algún momento mientras la oleada estaba fuera. Los demás ven "No participaste en la limpieza de este campamento".
- **Al reiniciarse** el campamento (al salir la oleada otra vez o con el botón Reiniciar), el cofre se vuelve a bloquear y el loot de todos se renueva.
- **No se puede romper en supervivencia** (como la roca madre), ni con explosiones, ni con el Wither. Las tolvas no sacan nada. En **creativo** se rompe, y se abre aunque esté bloqueado o no hayas participado (para montar y probar).
- La *loot table* se elige en el campo **Loot** del campamento, con un autocompletado (ver *Vista de campamentos* en [Interfaz gráfica](#interfaz-gráfica)) que muestra cada tabla con un nombre legible ("Cofre de campamento goblin · piso 2"). El mod trae, para los pisos 1–5, las de los campamentos goblin (`dungeonmanager:chests/goblin_camp_floor1` … `floor5`) y las de los **campamentos de mineros** (`dungeonmanager:chests/goblin_mine_camp_floor1` … `floor5`, las únicas con *mana shards*). Dan [tesoros y armas de los goblins](#partes-armas-y-tesoros), nada vanilla. Se pueden cambiar con un datapack o usar cualquier otra que exista (por ejemplo `minecraft:chests/simple_dungeon`). Vacío = el cofre se abre vacío.

### Reloj holográfico

El **Reloj holográfico** (`dungeonmanager:hologram_clock`, en la pestaña *Dungeon Manager* del creativo) es un proyector pequeño (un pedestal de piedra oscura con una lente cian de maná que brilla y suelta alguna chispa) para que quien llega más tarde sepa en qué estado está el campamento.

- **Se asocia solo**, como el cofre: muestra el campamento o la zona de boss en cuya área está colocado. Puede haber varios.
- Encima proyecta un **texto flotante** con el estado:

| Texto | Cuándo |
|---|---|
| ⚔ Activo (rojo) | La oleada (o el boss) está fuera. |
| ✔ Reaparece en 14:32 (verde) | Limpio: cuenta atrás en tiempo real hasta el final de la espera (`h:mm:ss` a partir de una hora). |
| ⏸ Esperando a que no haya nadie dentro (amarillo) | La espera ha terminado, pero hay jugadores dentro del área (o la zona no está cargada del todo). |
| ⏸ Pausado (gris) | El campamento está pausado desde la GUI. |
| ✖ Fuera de un campamento (gris) | El reloj no está dentro de ningún campamento. |

- El texto mira siempre al jugador, se lee a oscuras, **se ve hasta a 16 bloques** y **no atraviesa paredes**.
- El servidor manda el estado y los segundos que faltan solo cuando cambian; la cuenta atrás la lleva el cliente, así que no gasta red.
- **No se puede romper en supervivencia**, ni con explosiones ni con el Wither (como el cofre). En creativo, sí.

### Zonas de boss

Una **zona de boss** es un campamento de otro **Tipo**: tiene todo lo de un campamento (área cerrada, reinicio de combate, espera, reaparición cuando no hay nadie dentro y cofre por jugador), pero pensada para un boss, como el Goblin Berserker al final del piso 1.

```text
1. Crea el área como un campamento (Camp. → +), y antes de Añadir pulsa el botón Tipo hasta que diga "Zona de boss".
   El campo Loot pasa solo a dungeonmanager:chests/goblin_boss_floor1 (si no lo habías cambiado).
2. Pon el spawn del boss dentro del área y escribe el ID de la zona en su campo Camp.
3. Coloca un Cofre de campamento dentro de la zona (y, si quieres, un Reloj holográfico).
```

- **Barra de vida de boss:** cada mob de los spawns de la zona tiene una **barra roja** arriba de la pantalla, como la del Wither, con su **nombre** (el de la pestaña Stats si tiene uno) y **sin número**. Solo la ven los jugadores que están **dentro del área** (los espectadores no); al salir, desaparece. Lo normal es que en la zona solo esté el boss, así que sale una barra. Los refuerzos que invoca el Berserker no llevan barra.
- **Recompensa doble:** el boss suelta **su propio drop** al morir y, además, se **desbloquea el cofre** de la zona, con loot por jugador y solo para los participantes, igual que en un campamento.
- **Loot tables de boss**, orientativas: `dungeonmanager:chests/goblin_boss_floor1` … `floor5`. Son mejores que las de campamento del mismo piso: más tesoros, armas de todos los goblins y un **premio garantizado** (gema en bruto, hacha del Berserker o ídolo goblin de oro, más probables al bajar). Sin *mana shards*. Se pueden cambiar por datapack o elegir otra en el campo **Loot**.
- Al **resaltar**, la zona de boss se ve con el color de su estado (rojo, verde o gris) y, además, un **contorno morado** alrededor. En la lista lleva la etiqueta morada **Boss**.
- Se puede cambiar el tipo de un campamento existente en cualquier momento (botón Tipo → Guardar).

---

## Rutas de patrulla

Una **ruta de patrulla** es una serie de puntos de una dungeon, colocados a mano desde la GUI, que recorren los mobs de los spawns que la usan. Está pensada para los patrulleros de pasillo, como el [Goblin jinete de lobo](#mobs-del-mod) de los pisos 3 a 5, pero sirve para **cualquier mob del mod** (`dungeonmanager:*`).

```text
1. /dungeon → selecciona la dungeon → selector Rutas → +.
2. Escribe un ID. Ve al primer sitio de la ruta, abre la GUI y pulsa "+ Mi posición". Cierra la GUI, camina hasta el
   siguiente sitio, vuelve a abrirla y pulsa otra vez "+ Mi posición". Repite (mínimo 2 puntos, máximo 32).
3. Elige el modo (Ida y vuelta / Bucle) y, si quieres, una pausa en algún punto. Pulsa Añadir.
4. En la pestaña General de un spawn suelto, escribe o elige la ruta en el campo Ruta y pulsa Guardar.
```

- **Recorrido:** al aparecer (o al acabar un combate, o al recargar el mundo) el mob va al **punto más cercano** de la ruta y sigue desde ahí:
  - **Ida y vuelta** (por defecto): A → B → C → B → A… Va bien en pasillos sin salida.
  - **Bucle:** A → B → C → A… Al llegar al último vuelve al primero.
- **Pausas:** cada punto tiene su propia pausa en segundos (0 = pasa de largo). Durante la pausa se queda quieto mirando hacia el siguiente punto.
- **Camino:** entre punto y punto usa el pathfinding normal del mob, a paso de patrulla. Los puntos consecutivos no pueden estar a más de **32 bloques** (el pathfinding no llega más lejos): en las esquinas y los pasillos largos, añade puntos intermedios. Si en 10 s no consigue llegar a un punto (pasillo tapado, punto dentro de un muro…), lo salta y va al siguiente.
- **En combate:** si ve a un jugador, lo **persigue** con su IA normal (el jinete de lobo sigue con sus lanzazos, retiradas y cargas). Cuando pierde al objetivo, vuelve andando al punto más cercano y sigue la ruta.
  - **Correa:** si se aleja más de **32 bloques** de la ruta, suelta al objetivo y vuelve andando, sin teletransporte, hasta estar a 6 bloques de la ruta.
  - **Reinicio de combate:** si está herido y pasa **10 s sin objetivo y sin perder vida**, se cura del todo y pierde los efectos dañinos y el fuego, con corazones y un tintineo (como en los [campamentos cerrados](#campamentos-cerrados)). El jinete de lobo, además, olvida la carga y puede volver a aullar.
- **Limitaciones:**
  - Solo spawns **sueltos**: un spawn de un campamento no puede tener ruta.
  - Solo mobs del mod: un mob vanilla o de otro mod no puede tener ruta, porque no se toca su IA.
  - Varios spawns pueden compartir la misma ruta. Cada mob la recorre por su cuenta.
- **Editar y borrar:** al guardar los cambios de una ruta, los mobs que ya la patrullan siguen la versión nueva en menos de un segundo. Al **renombrar** una ruta, sus spawns se actualizan solos. Al **eliminarla**, o al vaciar el campo Ruta de un spawn, sus mobs dejan de patrullar y vuelven a deambular. Un spawn sin ruta es válido: el jinete de lobo simplemente deambula.
- **Cambiar la entidad de un spawn** no quita sus mobs vivos: siguen contando como su oleada, así que el mob nuevo no sale hasta que mueren (la barra de estado lo avisa al guardar).
- **En el mundo:** mientras editas una ruta en la GUI, sus puntos se ven aunque el resaltado esté apagado. Cada punto es un cubo pequeño (el primero en verde), con líneas entre los puntos y una línea más tenue que cierra el bucle. El punto seleccionado parpadea en blanco. Con **Resaltar** activado se ven también las demás rutas guardadas de la dungeon.

---

## Pisos y escalado

La dungeon es un cúmulo de maná con muchos pisos. Cada **dungeon del mod es un piso** (o parte de uno: si un piso no cabe en una selección, varias dungeons llevan el mismo número).

- **Piso** de una dungeon: se escribe en la cabecera de la vista de dungeon (campo **Piso** + **✓** o Intro). Vacío = sin piso. Las dungeons de antes de esta versión no tienen piso y sus mobs no escalan.
- Los mobs del namespace `dungeonmanager` que aparecen en una dungeon con piso **multiplican al aparecer** su vida, su daño y su regeneración de forma **compuesta**: cada piso sube un porcentaje respecto al anterior.

```
multiplicador = (1 + % / 100) ^ (piso − 1)        (piso 1 = ×1)
```

| Piso | Vida (+6 %) | Daño (+3 %) | Regeneración (+3 %) |
|---|---|---|---|
| 1 | ×1 | ×1 | ×1 |
| 10 | ×1,69 | ×1,30 | ×1,30 |
| 20 | ×3,03 | ×1,75 | ×1,75 |
| 50 | ×17,4 | ×4,26 | ×4,26 |
| 100 | ×321 | ×18,7 | ×18,7 |

- **Los porcentajes son globales** y se cambian sin reiniciar desde el botón **⚙** de la barra de título (vista *Escalado por piso*, con una vista previa de los multiplicadores en los pisos 10, 20, 50 y 100). Cada uno va de 0 a 50 %. Por defecto: vida 6 %, daño 3 % y regeneración 3 %.
- **Encima de la pestaña Stats:** el valor de la pestaña Stats es la base del spawn, y el piso la multiplica. Un spawn con vida 400 en el piso 10 saca mobs de ~676 de vida. Así, un campamento copiado a otro piso escala solo.
- Solo cambia el **valor base** de los atributos, así que los bonus de otros mods (por ejemplo el DAS de SimplySkills) no se multiplican. La armadura no escala.
- Todo el daño de nuestros mobs (golpes, flechas, círculos del chamán, hacha del Berserker, taladro…) sale de su atributo de daño, así que escala entero.
- Se aplica **al aparecer**: cambiar el piso o los porcentajes afecta a las siguientes oleadas, no a los mobs que ya están vivos. El reinicio de combate de un campamento los cura hasta su vida escalada.
- Los **refuerzos del Berserker** heredan su piso y escalan igual.
- Cada mob guarda en su NBT el piso donde apareció (`DungeonFloor`; no aparece si no tiene piso). Con él se elige el grado del [núcleo de maná](#núcleos-de-maná) que suelta.
- Los mobs vanilla o de otros mods **nunca** se tocan.

---

## Minas regenerables

Una mina es una zona de la dungeon con menas que se regeneran. Se construye a mano, como cualquier otra parte de la dungeon, y el mod se encarga de reponer las menas.

### Flujo

```text
1. Construye la mina con sus menas (en creativo).
2. /dungeon → selecciona la dungeon → Minas → +
3. Esquina 1 · Aquí y Esquina 2 · Aquí (o escribe las coordenadas). El cuboide se ve en el mundo en amarillo.
4. ID ("vetas") e Intervalo en segundos (por defecto 300 = 5 min) → Añadir
5. El mod captura las menas de la zona: "Mine 'vetas' added: 48 ores captured."
```

### Qué cuenta como mena

Al capturar, un bloque cuenta como mena si cumple **cualquiera** de estas condiciones:

1. Tiene la etiqueta `c:ores` (la convención de Fabric que usan la mayoría de mods).
2. Su ID termina en `_ore` o contiene `_ore_` (por ejemplo `algúnmod:mana_ore`).
3. Está en la etiqueta `dungeonmanager:mine_ores`. Trae los [cristales de maná](#cristales-de-maná) del mod y se puede ampliar con un datapack.
4. Está en el campo **Extra** de esa mina: IDs de bloque separados por comas (por ejemplo `otromod:mana_crystal, otromod:veta`). El servidor comprueba que existan.

Así, una mena nueva que se añada al modpack funciona sin tocar el mod: si no la detectan las reglas 1–3, se escribe en **Extra** y se pulsa **Guardar**. Se guarda el estado completo del bloque (con sus propiedades), así que se restaura tal cual.

### Reglas

- **Al picar una mena** (en supervivencia o aventura), suelta su **drop vanilla** (con Fortuna y Toque de seda, como siempre) y en su sitio aparece el **relleno**. La mena queda *agotada*.
- **Relleno**:
  - Las menas del mod tienen su propio aspecto agotado, que tiene prioridad sobre el relleno: un cristal de maná deja su **cristal apagado** del mismo tamaño.
  - Por defecto (*auto*): `deepslate` para las menas de pizarra profunda, `netherrack` para las del Nether, `end_stone` para las del End y `stone` para el resto.
  - En el campo **Relleno** se puede poner otro bloque para toda la mina (por ejemplo `minecraft:tuff`). No puede ser un bloque con inventario.
- **Regeneración**: la mena vuelve **en su sitio** cuando se cumple el intervalo de la mina, contado desde que se picó.
  - Va en **tiempo real**, igual que los spawns: el tiempo cuenta aunque la zona esté descargada o el servidor apagado. Si se cumple con la zona descargada, la mena vuelve en cuanto alguien se acerque.
  - Sustituye lo que haya en ese bloque (el relleno, aire o un bloque que haya puesto un jugador), **salvo** que sea un bloque con inventario o que haya un ser vivo ocupando el sitio. En ese caso lo vuelve a intentar cada segundo.
- **Otras formas de quitar una mena** (explosiones, pistones, otros mods): cada segundo se revisan las menas de las zonas cargadas. Si falta alguna, se marca como agotada, se pone el relleno si el hueco está vacío y vuelve igual que las demás.
- **En creativo**, romper una mena capturada la **quita de la mina** (no se regenera). Así se edita una mina: pon o quita menas en creativo y pulsa **Capturar**.
- **Capturar** vuelve a leer la zona:
  - Añade las menas nuevas, conserva las agotadas y olvida las posiciones que ya no son mena.
  - La zona entera tiene que estar cargada, así que acércate a ella.
  - **Guardar** también recaptura si cambian las esquinas o los bloques extra.
- **Pausar**: las menas picadas se siguen registrando, pero no vuelve ninguna hasta reanudar la mina.
- **Regenerar**: repone al momento todas las menas agotadas de las zonas cargadas, sin esperar al intervalo.
- **Eliminar una mina** (o la dungeon entera) repone antes sus menas agotadas, para no dejar la construcción con huecos.
- El mod **no protege** la mina ni el resto de la dungeon: los jugadores pueden picar el relleno y otros bloques como en cualquier otro sitio.

### Cristales de maná

La mena propia del mod. Son cristales translúcidos de color blanco hielo con un núcleo cian que da luz en las cuevas. Están en la pestaña *Dungeon Manager* del creativo (y también en *Bloques naturales*) y la mina los captura sin rellenar *Extra*.

| Bloque | ID | Forma | Luz | Drop |
|---|---|---|---|---|
| Cristal de maná pequeño | `dungeonmanager:mana_crystal_small` | Bajo; en suelo, paredes o techo | 4 | 1–2 *mana shards* |
| Cristal de maná | `dungeonmanager:mana_crystal_medium` | 1 bloque; en suelo, paredes o techo | 6 | 2–3 |
| Cristal de maná grande | `dungeonmanager:mana_crystal_large` | Aguja de **2 bloques** con rocas en la base; solo en el suelo | 9 | 4–6 |

- Hace falta un **pico de hierro** o mejor; con otra herramienta no sueltan nada.
- **Fortuna** suma de 0 a su nivel en shards. **Toque de seda** no da el cristal: suelta shards igual.
- En el grande, romper cualquiera de las dos mitades rompe el cristal entero y suelta los shards **una vez**. La mina guarda solo la mitad de abajo y, al regenerarlo, espera a que el bloque de encima esté libre.
- Se rompen si se quita el bloque que los sostiene (como la amatista), y los pistones los destruyen.
- Dentro de una mina, al picarlos queda su **cristal apagado** (`dungeonmanager:depleted_mana_crystal_small/medium/large`): un muñón gris sin brillo que no suelta nada. Fuera de una mina se rompen como una mena normal y no vuelven.
- **Mana shard** (`dungeonmanager:mana_shard`, *Fragmento de maná*): material para crafteos futuros. Por ahora no tiene recetas.
- **Modelos:** son modelos de bloque 3D hechos con cubos (`models/block/*mana_crystal*.json`) que se abren y se editan en **Blockbench** (formato *Java Block/Item*). El cristal grande está entero en el modelo de la mitad de abajo (`mana_crystal_large.json`, hasta y = 32); la de arriba no tiene geometría. Las texturas de las caras (`mana_crystal`, `depleted_mana_crystal` y `mana_rock`) y los iconos del cristal grande y del shard se generan con `doc/tools/generate_mana_crystal_textures.ps1`.

---

## Abrir la interfaz

| Comando | Qué hace |
|---|---|
| `/dungeon` | Abre la interfaz de gestión. Hay que ejecutarlo como jugador, con permiso de nivel 2 y con el mod instalado en el cliente. |

Es el único comando del mod: todo lo demás se hace desde la interfaz.

También existe un atajo de teclado (*Controles → Dungeon Manager*), pero viene **sin tecla asignada** para no chocar con otros mods del modpack. Si lo quieres usar, asígnale una tecla tú.

Los nombres de dungeons y spawns no distinguen mayúsculas de minúsculas (`Cripta` y `cripta` son la misma).

---

## Interfaz gráfica

Se abre con `/dungeon`. Es una ventana con tema oscuro que se adapta al tamaño de la pantalla y a la escala de la GUI. No pausa el juego, así que los spawns siguen funcionando mientras la tienes abierta. Recuerda la dungeon y el spawn seleccionados al cerrarla y volver a abrirla.

```
┌─ DUNGEON MANAGER ───────────────────────────────────── ↻ ✕ ┐
│ DUNGEONS (3)  │ cripta                  [Resaltar] [Borrar] │
│ ┃ cripta    3 │ overworld · 41×21×41 · (100,60,200) → (…)   │
│   torre     1 │[Spawns][Minas][+]│ [General] [Stats (2)]    │
│               │ ● entrada        │ ID        [entrada      ] │
│               │ ● alfa         ✦ │ Entidad   [minecraft:…  ] │
│               │ ● pasillo        │ Posición  [x][y][z][Aquí]│
│               │ ○ jefe           │ Intervalo [10] segundos  │
│               │                  │ Cantidad  [3] Camp. [   ]│
│ [+ Nueva]     │                  │ [Guardar][Pausar][Elimin.]│
├───────────────┴──────────────────┴──────────────────────────┤
│ ✔ Spawn 'entrada' updated.                                  │
└─────────────────────────────────────────────────────────────┘
```

**Barra lateral: dungeons**
- Lista desplazable con el número de spawns de cada dungeon y, si tiene piso, su etiqueta en cian (`P5`). Haz clic en una para seleccionarla.
- **+ Nueva dungeon**: quita la selección y abre la vista de creación.

**Vista "Nueva dungeon"** (cuando no hay ninguna dungeon seleccionada)
- **Esquina 1 / Esquina 2**: muestran la selección actual. **Mi posición** marca cada una en el bloque donde estás.
- **X Y Z** + **Aquí / → E1 / → E2**: escribe unas coordenadas (o rellénalas con tu posición) y asígnalas a una esquina.
- **Tamaño**: vista previa de las dimensiones de la selección.
- **Nombre** + **Crear dungeon**: crea la dungeon y la selecciona automáticamente.
- **Vista previa en el mundo:** mientras no haya ninguna dungeon seleccionada, la esquina 1 se marca en verde, la esquina 2 en rojo y el área entre las dos en blanco. Se ve aunque cierres la ventana, así puedes ir hasta la otra esquina viendo dónde está la primera.

**Vista "Escalado por piso"** (botón **⚙** de la barra de título)
- Porcentaje compuesto por piso de la vida, el daño y la regeneración de los mobs del mod (0–50 % cada uno). Ver [Pisos y escalado](#pisos-y-escalado).
- Debajo, una **vista previa** de los multiplicadores en los pisos 10, 20, 50 y 100 con los valores escritos.
- **Guardar** los aplica a los mobs que aparezcan a partir de ahora, sin reiniciar.

**Vista de dungeon** (cuando hay una seleccionada)
- Cabecera con el nombre, la dimensión, el tamaño y los límites, y el campo **Piso** (1–100, vacío = sin piso) con su botón **✓** (también vale Intro). En rojo si el valor no es válido.
- **Spawns / Minas / Camp. / Rutas**: el selector de encima de la lista (dos filas de dos botones) cambia entre los spawns, las minas, los campamentos y las rutas de patrulla de la dungeon. El botón **+** crea un spawn, una mina, un campamento o una ruta, según lo que se esté viendo.
- **Resaltar**: dibuja en el mundo el **área de la dungeon** (contorno azul claro), un contorno naranja parpadeante alrededor del bloque de cada spawn, el área de cada **mina** en dorado (más tenue si está pausada) y el área de cada **campamento** según su estado: **rojo** activo, **verde** limpio o listo, **gris** pausado. Las zonas de boss llevan además un contorno **morado** alrededor. Solo se ve si estás en la misma dimensión que la dungeon.
- **Borrar**: elimina la dungeon y todos sus spawns. Hay que pulsarlo **dos veces**: la segunda vez se pone rojo y dice "¿Seguro?".
- **Lista de spawns**: ● activo, ○ pausado, ✦ con stats personalizadas, ⌂ pertenece a un campamento, ⇄ patrulla una ruta. Al hacer clic en uno, sus datos se cargan en el formulario. **+** vacía el formulario para crear uno nuevo.
- El formulario tiene dos pestañas, **General** y **Stats**. Los botones de abajo son comunes a las dos, y **Guardar** guarda las dos a la vez.
- **Pestaña General**: ID, Entidad (el campo se pone en rojo si el ID no existe; ver el autocompletado justo debajo), Posición (**Aquí** pone el centro del bloque donde estás), Intervalo en **segundos** (admite decimales, como 2,5; a partir de 60 muestra también su equivalencia, por ejemplo "s = 30 min") Cantidad y **Camp.** (ID del campamento; vacío = spawn suelto). El campo Camp. se pone en rojo si ese campamento no existe en la dungeon, y con un campamento puesto el Intervalo sale en gris porque no cuenta. A la derecha del Intervalo está **Ruta**: la ruta de patrulla de sus mobs (vacío = ninguna). Al enfocarlo sale una lista con "ninguna" y las rutas de la dungeon (con su número de puntos); se pone en rojo si la ruta no existe. Ver [Rutas de patrulla](#rutas-de-patrulla).
- **Autocompletado de la entidad:** al escribir en el campo Entidad aparece una lista con los **mobs del mod** (`dungeonmanager:*`) que coinciden con el texto, por ID o por nombre traducido (por ejemplo, "minero" encuentra los dos goblins mineros). Si el campo ya tiene un ID completo (por ejemplo, el `minecraft:zombie` por defecto), la lista muestra todos los mobs del mod para poder cambiarlo.
  - **↑/↓** para moverte, **Tab** o **Intro** para elegir, **Esc** para cerrar la lista (no cierra la pantalla). También se puede hacer clic o usar la rueda del ratón.
  - La lista solo **sugiere** mobs del mod (la flecha del arquero no sale porque no es un mob). Se puede seguir escribiendo a mano cualquier entidad vanilla o de otro mod.
- **Pestaña Stats** (solo se activa si la entidad es `dungeonmanager:*`): vida, daño, velocidad, detección, armadura, dureza, resistencia al empuje, regeneración (vida por segundo) y nombre visible. Un campo **vacío** usa el valor base del mob, que se muestra en gris dentro del campo. Al pasar el ratón por una etiqueta se ve su nombre completo, el valor base y el rango permitido. Un valor no numérico o fuera de rango pone el campo en rojo. La pestaña indica cuántos valores se han cambiado, por ejemplo "Stats (2)". Si cambias la entidad de un spawn a un mob vanilla o de otro mod, al guardar se descartan sus stats. Ver [Stats por spawn](#stats-por-spawn).
- **Añadir / Guardar**: dice "Añadir" si estás creando un spawn nuevo y "Guardar" si estás editando uno (también permite renombrarlo).
- **Pausar / Reanudar** y **Eliminar** (con doble confirmación).

**Vista de minas** (selector en *Minas*)
- **Lista**: ● activa, ○ pausada. A la derecha sale el número de menas y, en naranja, cuántas están agotadas (por ejemplo `48 -3`).
- **Formulario**:
  - Campos: ID, Esquina 1 y Esquina 2 (**Aquí** usa el bloque donde estás), Intervalo en segundos, Relleno (vacío = *auto*) y Extra (bloques que también cuentan como mena).
  - Debajo se muestran el número de menas, cuántas están agotadas y el tamaño de la mina.
- Mientras escribes las esquinas, el cuboide de la mina se ve en el mundo en amarillo, aunque el resaltado esté apagado.
- Botones: **Añadir / Guardar**, **Capturar**, **Regenerar**, **Pausar / Reanudar** y **Eliminar** (con doble confirmación). Ver [Minas regenerables](#minas-regenerables).

**Vista de campamentos** (selector en *Camp.*)
- **Lista**: punto rojo si está activo, verde si está limpio o listo y ○ gris si está pausado. A la derecha, el número de spawns del campamento, con la etiqueta morada **Boss** si es una zona de boss.
- **Formulario**: ID, Esquina 1 y Esquina 2 (**Aquí** usa el bloque donde estás), Espera en segundos (a partir de 60 muestra su equivalencia, por ejemplo "s = 30 min"), el botón **Tipo** a su derecha (*Campamento* / *Zona de boss*; ver [Zonas de boss](#zonas-de-boss)) y **Loot**: la *loot table* de sus cofres (por defecto el cofre de campamento goblin del piso 1; vacío = cofres vacíos). El servidor comprueba que exista.
- **Autocompletado del Loot:** al enfocar el campo sale una lista con **"Sin loot (cofre vacío)"** y las *loot tables* de cofres del mod (`dungeonmanager:chests/*`) con un **nombre legible**: "Cofre de campamento goblin · piso 2", "Cofre de mineros goblin · piso 3", "Cofre de boss goblin · piso 1"… La ruta sale en gris a la derecha.
  - Se filtra al escribir, por nombre o por ID ("boss", "piso 3"), y se elige con el ratón o con las flechas y Enter/Tab. Escape la cierra.
  - El campo muestra el **nombre** de la tabla, no su ruta, también al editar un campamento ya guardado. Al guardar se envía el ID real.
  - La lista la envía el servidor al abrir la GUI, así que una tabla nueva del mod (o de un datapack en el namespace `dungeonmanager`) sale sola. Si no tiene traducción, su nombre sale de la ruta.
  - Se puede seguir escribiendo a mano cualquier otra *loot table* (por ejemplo `minecraft:chests/simple_dungeon`); el servidor comprueba que exista.
  - Los nombres se traducen en `lang/` (claves `loot_table.dungeonmanager.chests.*`), que escribe `doc/tools/generate_loot_tables.py`.
- Debajo se ven los spawns del campamento y su estado: "activo · 12 vivos", "limpio · reinicio en 23 min", "listo: sale cuando no haya nadie dentro" o "pausado". El estado se actualiza con cada acción y con **↻**; la cuenta atrás avanza sola.
- Mientras escribes las esquinas, el área se ve en el mundo en amarillo, aunque el resaltado esté apagado.
- Botones: **Añadir / Guardar**, **Reiniciar**, **Pausar / Reanudar** y **Eliminar** (con doble confirmación). Ver [Campamentos](#campamentos).

**Vista de rutas** (selector en *Rutas*)
- **Lista**: ⇄ ida y vuelta o ↻ bucle, el ID y, a la derecha, el número de puntos · el número de spawns que la usan.
- **Formulario**: ID y el botón de **modo** (*Ida y vuelta* / *Bucle*). Debajo, la **lista de puntos** (número, coordenadas y ⏸ pausa si tiene). Un punto en **rojo** está a más de 32 bloques del anterior.
- **Punto**: X, Y, Z y ⏸ pausa en segundos del punto seleccionado. Se editan directamente.
- **+ Mi posición** añade un punto en el centro del bloque donde estás, detrás del seleccionado (o al final). **↑ Subir** / **↓ Bajar** cambian su orden y **Quitar** lo borra.
- Lo que editas es un **borrador** que se recuerda al cerrar la GUI, así puedes ir andando de punto en punto. No llega al servidor hasta que pulsas **Añadir / Guardar**. Si hay cambios sin guardar en una ruta existente, lo avisa la línea de abajo. **Eliminar** pide doble confirmación.

**Barra de estado:** muestra el resultado de cada acción, en verde (✔) si ha ido bien y en rojo (✖) si ha fallado. **↻** recarga los datos del servidor y **✕** cierra la ventana.

Antes de guardar nada, el servidor valida la entidad, los rangos y que el spawn esté dentro de la dungeon. Si algo no es válido, el motivo aparece en rojo en la barra de estado. Los mensajes del servidor de momento están en inglés.

---

## Persistencia de datos

Las dungeons se guardan en un archivo JSON dentro de la carpeta del mundo:

```text
<mundo>/dungeon_manager.json
```

El campo `floor` de cada dungeon es su piso; si no está, la dungeon no tiene piso. Los porcentajes globales de escalado van aparte, en `<mundo>/dungeon_manager_settings.json` (`healthPercent`, `damagePercent`, `regenPercent`). Si ese archivo no existe se usan los valores por defecto.

Se guarda automáticamente al crear, editar o borrar algo, cuando cambia el seguimiento de mobs (como mucho una vez por segundo), cuando se descargan chunks y al apagar el servidor. Ejemplo:

```json
[
  {
    "name": "cripta",
    "dimension": "minecraft:overworld",
    "minX": 100, "minY": 60, "minZ": 200,
    "maxX": 140, "maxY": 80, "maxZ": 240,
    "spawns": [
      {
        "id": "entrada",
        "entityId": "minecraft:zombie",
        "x": 120.5, "y": 61.0, "z": 210.5,
        "dimension": "minecraft:overworld",
        "intervalTicks": 200,
        "batchSize": 3,
        "enabled": true,
        "waveActive": true,
        "nextRunAt": 0,
        "trackedEntities": { "<uuid-del-mob>": 1234567890 },
        "trackingTag": "dungeonmanager.spawn.<uuid>"
      },
      {
        "id": "alfa",
        "entityId": "dungeonmanager:goblin",
        "…": "…",
        "stats": { "maxHealth": 300.0, "attackDamage": 25.0, "customName": "Goblin Alfa" }
      }
    ]
  }
]
```

Cada dungeon guarda también sus minas en `mines`:

```json
"mines": [
  {
    "id": "vetas",
    "minX": 110, "minY": 60, "minZ": 210,
    "maxX": 125, "maxY": 68, "maxZ": 222,
    "intervalTicks": 6000,
    "enabled": true,
    "filler": "",
    "extraBlocks": [ "otromod:mana_crystal" ],
    "ores": [
      { "x": 112, "y": 61, "z": 214, "state": "minecraft:iron_ore", "depletedUntil": 0 },
      { "x": 113, "y": 61, "z": 214, "state": "minecraft:deepslate_gold_ore", "depletedUntil": 1763650000000 }
    ]
  }
]
```

Y sus campamentos en `camps` (los spawns indican el suyo en `camp`):

```json
"camps": [
  {
    "id": "campamento1",
    "type": "CAMP",
    "minX": 105, "minY": 60, "minZ": 205,
    "maxX": 130, "maxY": 70, "maxZ": 230,
    "cooldownTicks": 36000,
    "enabled": true,
    "active": false,
    "resetAt": 1763650000000,
    "lootTable": "dungeonmanager:chests/goblin_camp_floor1",
    "cycle": 4,
    "clearedCycle": 4,
    "participants": ["0f8c…-uuid-de-un-jugador"]
  }
]
```

`type` es `CAMP` (campamento) o `BOSS` (zona de boss); sin el campo, es un campamento. `active` indica que la oleada del campamento está fuera y `resetAt` es la hora real (en milisegundos) a la que puede reiniciarse; `0` = listo. `cycle` sube cada vez que sale la oleada (o con Reiniciar) y `clearedCycle` es el último ciclo limpiado: los cofres están abiertos cuando son iguales y no hay oleada fuera. `participants` son los jugadores que pueden lootear los cofres de este ciclo. El loot de cada jugador se guarda en el propio cofre (en el mundo), no en este archivo. Un JSON sin estos campos usa la loot table del piso 1 y deja los cofres abiertos si el campamento ya estaba limpio (pero sin participantes: nadie lo lootea hasta la siguiente limpieza, salvo en creativo).

Y sus rutas de patrulla en `routes` (los spawns indican la suya en `route`):

```json
"routes": [
  {
    "id": "pasillo_norte",
    "mode": "PING_PONG",
    "points": [
      { "x": 120.5, "y": 61.0, "z": 210.5, "pauseTicks": 0 },
      { "x": 120.5, "y": 61.0, "z": 238.5, "pauseTicks": 60 }
    ]
  }
]
```

`mode` es `PING_PONG` (ida y vuelta) o `LOOP` (bucle); sin el campo, ida y vuelta. `pauseTicks` es la pausa en ticks (20 = 1 s). El punto por el que va cada mob no se guarda: tras reiniciar el servidor sigue desde el más cercano.

`depletedUntil` es la hora real (en milisegundos) a la que vuelve una mena agotada; `0` significa que la mena está puesta.

`stats` es opcional y solo contiene los valores cambiados. Lo mismo pasa con `mines`, `camps`, `camp`, `routes` y `route`. Los archivos de versiones anteriores, que no los tienen, se cargan igual (el spawn usa las stats base del mob).

Se puede editar a mano **con el servidor apagado**. No modifiques `trackingTag` ni `trackedEntities` salvo que quieras "liberar" un spawn bloqueado (en ese caso, deja `trackedEntities` como `{}`).

---

## Validaciones y límites

| Regla | Valor |
|---|---|
| Nombre de dungeon / id de spawn | 1–32 caracteres: letras, números, `_` o `-` |
| Coordenadas X/Z | ±30 000 000 |
| Coordenada Y | −2048 a 2048 |
| Intervalo (GUI) | 0,05 s – 24 horas |
| Cantidad por oleada (GUI) | 1–64 |
| Selección | Las dos esquinas tienen que estar en la misma dimensión |
| Spawn | Tiene que estar dentro de los límites de su dungeon |
| Stats personalizadas | Solo para entidades `dungeonmanager:*` |
| Vida máxima | 1 – 1 000 000 (no se limita a 1024: el modpack trae AttributeFix) |
| Daño de ataque | 0 – 100 000 |
| Velocidad | 0 – 2 |
| Rango de detección | 1 – 128 bloques |
| Armadura / dureza | 0 – 100 / 0 – 20 |
| Resistencia al empuje | 0 – 1 |
| Regeneración | 0 – 10 000 vida/s |
| Nombre visible | Hasta 48 caracteres, sin códigos de formato `§` |
| Piso de una dungeon | Vacío (sin piso) o un número entero de 1 a 100 |
| Escalado por piso | 0 – 50 % por piso (vida, daño y regeneración) |
| ID de mina | 1–32 caracteres: letras, números, `_` o `-` |
| Minas por dungeon | Hasta 32 |
| Tamaño de una mina | Hasta 64×64×64 bloques, con las dos esquinas dentro de la dungeon |
| Menas por mina | Hasta 4096 |
| Intervalo de una mina | 1 s – 24 horas (por defecto, 5 min) |
| Bloques extra | Hasta 16 IDs de bloques registrados |
| ID de campamento | 1–32 caracteres: letras, números, `_` o `-` |
| Campamentos por dungeon | Hasta 32 |
| Área de un campamento | Las dos esquinas dentro de la dungeon; sus spawns, dentro del área |
| Espera de un campamento | 1 s – 24 horas (por defecto, 30 min) |
| Loot de un campamento | Vacío o el ID de una *loot table* que exista en el servidor |
| Tipo de un campamento | Campamento o Zona de boss (un valor desconocido se trata como campamento) |
| ID de ruta | 1–32 caracteres: letras, números, `_` o `-` |
| Rutas por dungeon | Hasta 32 |
| Puntos de una ruta | 2–32, todos dentro de la dungeon |
| Distancia entre puntos consecutivos | Hasta 32 bloques |
| Pausa en un punto | 0 – 600 s |
| Ruta de un spawn | Una ruta que exista en la dungeon; solo spawns sueltos (sin campamento) de mobs `dungeonmanager:*` |

---

## Mobs del mod

Los mobs propios se usan en los spawns igual que cualquier otro: en el campo **Entidad** se escribe su ID (por ejemplo `dungeonmanager:goblin`) o se elige en la lista de autocompletado. Todos comparten estas reglas:

- **No aparecen de forma natural** en el mundo. Solo salen de los spawns de las dungeons o de su huevo generador (pestañas *Dungeon Manager* y *Huevos generadores* del creativo).
- **No hacen despawn** al alejarse el jugador: solo desaparecen al morir.
- Están animados con GeckoLib. Los modelos (`geo/entity/*.geo.json`) y las animaciones (`animations/entity/*.animation.json`) se pueden abrir y editar en Blockbench con el plugin de GeckoLib.

| Mob | ID | Vida | Daño | Velocidad | Armadura | Comportamiento |
|---|---|---|---|---|---|---|
| Goblin guerrero (*Goblin Warrior*) | `dungeonmanager:goblin` | 300 | 2 (escala vanilla) | 0,30 (zombi: 0,23) | 2 | El melee normal de los campamentos: pequeño (1,2 bloques) y rápido, hace de pared delante de arqueros y chamanes. Persigue al jugador y ataca cuerpo a cuerpo. Suelta un núcleo de maná diminuto, una oreja (90 %) y, a veces, su daga oxidada (5 %). |
| Goblin arquero | `dungeonmanager:goblin_archer` | 250 | 2 por flecha (escala vanilla, ver abajo) | 0,28 | 2 | Con capucha, carcaj y arco. Dispara desde unos 15 bloques (un disparo cada ~2 s), se mueve de lado como un esqueleto y retrocede si te acercas. No ataca cuerpo a cuerpo. Suelta un núcleo de maná diminuto, una oreja (90 %) y, a veces, su arco roto (5 %). |
| Goblin ballestero (*Goblin Crossbowman*) | `dungeonmanager:goblin_crossbowman` | 300 | 5 por virote (escala vanilla, ver abajo) | 0,26 | 3 | Goblin **menos común del piso 2 en adelante**. Capucha de cuero con un mechón negro, ojos amarillos que brillan y una **ballesta con runas verdes**. Se planta a unos 18 bloques, **apunta 1 s** (línea roja y clic de ballesta) y dispara un **virote que atraviesa en parte las defensas**: un disparo cada ~4,5 s. Retrocede si te acercas. Suelta un núcleo de maná diminuto, una oreja (90 %) y, a veces, su ballesta goblin (8 %). |
| Goblin piromante (*Goblin Pyromancer*) | `dungeonmanager:goblin_pyromancer` | 260 | 4 (escala vanilla) | 0,27 | 2 | Mago de fuego **menos común del piso 2 en adelante**. Capucha marrón puntiaguda, ojos rojos que brillan, túnica gris rasgada con cordón dorado y **una llama en cada mano** (sin bastón). Se queda a unos 12 bloques y lanza **bolas de fuego**, un **charco de llamas** y, de vez en cuando, una **lluvia de brasas**. Si lo arrinconas, te aparta con un manotazo de fuego. Inmune al fuego. Suelta un núcleo de maná diminuto, una oreja (90 %), a veces su brasa eterna (8 %) y 10 de experiencia. |
| Goblin jinete de lobo (*Goblin Wolf Rider*) | `dungeonmanager:goblin_wolf_rider` | 450 | 6 (escala vanilla) | 0,36 | 5 | **Patrullero de pasillo del piso 3 al 5**: un goblin con lanza (banderolas rojas), hombrera de pinchos, capa roja rasgada y moño negro, montado en un **lobo gris grande** con la boca abierta. Es **una sola entidad** (goblin y lobo en el mismo modelo), sin monturas. Grande (1,3 × 2,0 bloques: necesita pasillos de **2 de ancho**) y **mucho más rápido** que un goblin a pie. Resiste algo el empuje (0,4) y sube escalones de 1 bloque sin saltar. **Golpea y se aleja:** lanzazos de largo alcance (3,5 bloques) con un **lanzazo perforante** cada 3 golpes; luego se retira al trote y vuelve con una **carga del lobo** que arrolla y ralentiza (contra un muro se queda aturdido). Al 50 % de vida **aúlla** y da *Furia de manada* a los goblins cercanos. Recorre una **[ruta de patrulla](#rutas-de-patrulla)** si se la asignas en su spawn. Suelta un núcleo de maná pequeño, una oreja (90 %), 1–2 colmillos de lobo, a veces su lanza goblin (8 %) y 10 de experiencia. |
| Gran goblin (*Great Goblin*) | `dungeonmanager:great_goblin` | 1000 | 3 (escala vanilla) | 0,25 | 8 | Tanque de los campamentos (2–3 por campamento; el jefe es uno con más vida y nombre visible, puesto desde la pestaña Stats): grande (2,1 bloques de alto), lento y duro, con garrote. Resiste el empuje (0,6). Ataca cuerpo a cuerpo y, cada ~8 s, da un **golpe en área** al suelo. Suelta un núcleo de maná pequeño, 1–2 colmillos, a veces su garrote (10 %) y 40 de experiencia. |
| Goblin Berserker | `dungeonmanager:goblin_berserker` | 3500 | 4 (escala vanilla) | 0,26 | 10 | **Miniboss del piso 1**, para una pareja en su sala (en una [zona de boss](#zonas-de-boss), o como spawn suelto). Enorme (1,4 × 2,8 bloques), con capa de piel, hombreras de hierro con pinchos, una lanza con calaveras a la espalda y **un hacha en cada mano**. Resiste casi todo el empuje (0,9). Alterna las hachas y cada 3.er golpe hace un **tajo en X** que aplica **Sangrado**; cada ~14 s hace un **torbellino** y después se queda **mareado** (recibe +50 % de daño). Al jugador más alejado le lanza un **hacha bumerán** o le cae encima con un **salto aplastante**. Por debajo del 50 % de vida entra en **furia**: ruge, llama a 2 goblins guerreros y pega más rápido. Suelta un núcleo de maná mediano, su trofeo de calaveras, 2–3 orejas, a veces su hacha (25 %) y 100 de experiencia. |
| Goblin minero | `dungeonmanager:goblin_miner` | 400 | 1 (ver abajo) | 0,27 | 4 | Minero pobre de las zonas de mina, con pico, tirantes y botas. Ataca cuerpo a cuerpo y **cada 3.er golpe perfora la armadura**. Suelta un núcleo de maná diminuto, una oreja (90 %) y, a veces, su pico mellado (5 %). |
| Gran goblin minero (*Great Goblin Miner*) | `dungeonmanager:great_goblin_miner` | 800 | 4 (escala vanilla) | 0,26 | 10 | Mini boss de las minas: enorme (2,1 bloques de alto) y musculoso, con casco de minero, máscara de gas y **un taladro en cada mano**. Resiste el empuje (0,6). Ataca cuerpo a cuerpo y, cada ~10 s, hace un **taladro continuo** en un cono delante de él. Suelta un núcleo de maná pequeño, 1–2 colmillos, a veces su lámpara o su broca (10 % cada una) y 40 de experiencia. |
| Goblin chamán | `dungeonmanager:goblin_shaman` | 220 | 3 (escala vanilla) | 0,27 | 2 | Mago de tierra con capucha, braga y un bastón con una gema menta que brilla. Se queda a unos 12 bloques y lanza **hechizos con un círculo mágico en el suelo**: una **erupción** y unas **raíces** que inmovilizan. Si lo arrinconas, te aparta con un bastonazo. Suelta un núcleo de maná diminuto, una oreja (90 %), a veces su gema (5 %) y 10 de experiencia. |
| Acólito de la Luz | `dungeonmanager:luminar_acolyte` | 200 | 3 (escala vanilla) | 0,27 | 2 | Primer mob de la mini dungeon **Luminar**. Túnica blanca con ribetes dorados, capucha con el rostro en sombra y un báculo dorado con una cruz que brilla. Se queda a unos 12 bloques y lanza **proyectiles de luz**; si lo arrinconas, te aparta con un bastonazo. Suelta un núcleo de maná diminuto y 10 de experiencia. |
| *(Proyectil de luz)* | `dungeonmanager:light_bolt` | – | – | – | – | Proyectil del acólito. No se puede invocar ni usar en un spawn. |
| *(Flecha de goblin)* | `dungeonmanager:goblin_arrow` | – | – | – | – | Proyectil del arquero. No es un mob: si la eliges en un spawn, el spawn no genera nada. |
| *(Virote de goblin)* | `dungeonmanager:goblin_bolt` | – | – | – | – | Proyectil del ballestero. No se puede invocar ni usar en un spawn. |
| *(Bola de fuego de piromante)* | `dungeonmanager:pyromancer_fireball` | – | – | – | – | Proyectil del piromante. No se puede invocar ni usar en un spawn. |
| *(Círculo mágico, raíces de chamán)* | `dungeonmanager:shaman_circle`, `dungeonmanager:shaman_root` | – | – | – | – | Efectos de los hechizos del chamán. El círculo también marca en rojo el salto del Berserker y, en naranja, el charco y las brasas del piromante. No se pueden invocar ni usar en un spawn. |
| *(Hacha del berserker)* | `dungeonmanager:berserker_axe` | – | – | – | – | Hacha bumerán del Goblin Berserker. No se puede invocar ni usar en un spawn. |

Las stats de todos los goblins están pensadas para jugadores de nivel 50–65.

**Goblin arquero:**
- Su **daño** (`attack_damage`, el campo *Daño* de la pestaña Stats) es el daño de cada flecha, antes de la armadura.
- Todo es propio del mod, para que los mods de Prominence que reescalan las flechas de los mobs no le afecten:
  - **No lleva ningún objeto en la mano.** El arco que se ve forma parte del modelo.
  - Su **IA de disparo** es propia: se comporta como la de un esqueleto, pero sin necesitar un arco.
  - Dispara su propia **flecha** (`dungeonmanager:goblin_arrow`) con su propio **tipo de daño** (`dungeonmanager:goblin_arrow`, etiquetado como proyectil). La flecha ignora el daño vanilla y aplica directamente el `attack_damage` del arquero.
- Sus flechas **atraviesan a los demás mobs del mod**, así que no hiere a los goblins de su grupo ni se pelea con ellos. No se pueden recoger y desaparecen al impactar.

**Goblin ballestero:**
- Tirador lento y pesado. No se mueve de lado: se acerca hasta tenerte a **18 bloques** y a la vista, retrocede si estás a menos de 7 y, si no, se queda quieto.
- **Disparo:** se planta y **apunta 1 s**: suena el clic de la ballesta y sale una **línea de partículas rojas** hasta ti (la ven todos). **0,25 s antes de disparar fija la puntería**, así que un paso de lado en el último momento lo esquiva. Después recarga ~3,5 s (1 disparo cada ~4,5 s). El primero, 1 s después de verte.
- **Virote** (`dungeonmanager:goblin_bolt`): rápido (el doble que una flecha), recto, sin gravedad. No se clava: se rompe al tocar un bloque y desaparece a los 3 s. **Atraviesa a los mobs del mod**, como las flechas del arquero.
- **Daño perforante.** Su **daño** (`attack_damage`, el campo *Daño* de la pestaña Stats) es el total de cada virote, repartido en dos golpes:
  - **60 %**: golpe normal de proyectil (`dungeonmanager:goblin_crossbow_bolt`). La armadura, la Protección y la Resistencia lo reducen y empuja.
  - **40 %**: `dungeonmanager:goblin_crossbow_pierce`, que **ignora la armadura, la Protección y el efecto Resistencia** (etiquetas vanilla `bypasses_armor`, `bypasses_effects` y `bypasses_enchantments`). Lleva `bypasses_cooldown` para que no se pierda por la invulnerabilidad del primer golpe, y no empuja.
  - Así, ni un jugador con Resistencia alta es invencible ante él. A nivel 50 en difícil, un virote hace unos 134 antes de las defensas (estimado), y unos 54 entran siempre.
  - **Un escudo levantado lo para entero**, también la parte perforante.
  - Los dos golpes tienen el mismo mensaje de muerte: "fue atravesado por un virote de Goblin ballestero".
- Como el arquero, no lleva nada en la mano (la ballesta es parte del modelo) y el disparo es propio, así que los mods que reescalan los disparos de los mobs no le afectan.
- Sonidos provisionales: los del goblin y los de la ballesta vanilla (carga, disparo y recarga).
- Modelo, texturas (con la glowmask de los ojos y las runas) y la textura del virote: `doc/tools/generate_goblin_crossbowman.py`.

**Goblin piromante:**
- Se mueve como el chamán (de lado, a unos 12 bloques, retrocediendo si te acercas) y lanza un hechizo cuando te ve a 16 bloques o menos. Mientras lanza, se queda quieto. Si tiene varios listos, va primero la lluvia de brasas, luego el charco y luego la bola de fuego.
- **Bola de fuego** (cada 4 s; la primera, 1,5 s después de detectarte): echa la mano atrás y lanza una bola de fuego **lenta** (se esquiva) que vuela recta, sin gravedad, hasta 5 s. Al chocar con un jugador o un bloque **explota en 2,5 bloques**: `attack_damage × 1,0` a los jugadores y **fuego 3 s**. **No rompe bloques** ni hiere a los goblins. Tipo de daño `dungeonmanager:goblin_pyromancer_fireball` (proyectil), mensaje "fue calcinado por Goblin piromante".
- **Charco de llamas** (cada 10 s; el primero, a los 4 s): un **círculo naranja** de 2,5 bloques bajo tus pies que carga 1,2 s. Después **el suelo arde 4 s**: cada segundo, `attack_damage × 0,4` y fuego 2 s a quien siga dentro. Tipo de daño `dungeonmanager:goblin_pyromancer_flames`, mensaje "ardió en las llamas de Goblin piromante".
  - Ojo: el DAS suma +3,6 a *cada* golpe, así que cada segundo dentro hace unos 80 a nivel 50 en difícil. Es para echarte del sitio.
- **Lluvia de brasas** (cada 15 s; la primera, a los 8 s): **4 círculos naranjas** de 1,5 bloques, uno en tus pies y tres a tu alrededor (a 1,5–3 bloques). Caen chispas sobre ellos y estallan **uno tras otro** (a 1 s, 1,3 s, 1,6 s y 1,9 s): `attack_damage × 0,8` y fuego 2 s cada uno. Tipo de daño `dungeonmanager:goblin_pyromancer_embers`, mensaje "cayó bajo la lluvia de brasas de Goblin piromante".
- **Manotazo de fuego:** si estás a ~2 bloques, te da con la mano en llamas (`attack_damage × 0,5`), te empuja y te prende fuego 2 s. Cada 1,5 s. Usa el tipo de daño de las llamas.
- El campo *Daño* de la pestaña Stats ajusta todos sus ataques. Ninguno ignora la armadura ni afecta a los mobs del mod. El fuego que deja es el vanilla.
- Es **inmune al fuego y la lava**.
- Sonidos provisionales: los del goblin, el del blaze al lanzar y disparar, la carga de fuego y una pequeña explosión.
- Modelo y texturas (con la glowmask de los ojos y las llamas): `doc/tools/generate_goblin_pyromancer.py`. Los círculos naranjas: `generate_shaman_circle_textures.ps1 -Palette fire`. La bola de fuego tiene su propio modelo GeckoLib (núcleo al rojo blanco dentro de una corteza de fuego rota que gira y late), a plena luz y con estela de llamas; sale del mismo script.

**Goblin jinete de lobo:**
- **Lanzazo largo:** alcance de **3,5 bloques** (desde el centro del lobo), uno cada **1,5 s**, `attack_damage × 1,0`. Tipo de daño `dungeonmanager:goblin_wolf_rider_spear`, mensaje "fue ensartado por Goblin jinete de lobo".
- **Lanzazo perforante** (cada 3.er lanzazo): se para, echa la lanza atrás con un roce metálico y, **0,4 s** después, la clava si sigues a su alcance (+0,5): `attack_damage × 1,3`. Como el virote del ballestero, el **70 %** es un golpe normal y el **30 %** (`goblin_wolf_rider_pierce`) **ignora la armadura, la Protección y la Resistencia**. Retroceder a tiempo lo esquiva; un escudo levantado lo para entero.
- **Golpear y alejarse:** tras el lanzazo perforante se retira al trote (×1,2) a **8–10 bloques** durante 3 s como mucho, y vuelve cargando. En un campamento no sale de su área.
- **Carga del lobo** (cada **10 s**, con el objetivo a **6–14 bloques** y a la vista; la primera a los 3 s, o nada más retirarse):
  - **Aviso de 0,8 s:** el lobo se agacha, gruñe y levanta polvo. La dirección se fija **0,25 s antes de salir**: un paso de lado en el último momento la esquiva.
  - **Embestida** en línea recta a 0,9 bloques/tick (unos 16 bloques como mucho). Cada jugador que toca recibe **una vez** `attack_damage × 1,6`, un **empuje fuerte** y **Lentitud II 2 s**. Tipo de daño `goblin_wolf_rider_charge`, mensaje "fue arrollado por el lobo de Goblin jinete de lobo". Sube escalones de 1 bloque.
  - Si **choca contra un muro**, queda **aturdido 1,5 s** (estrellas y gemido del lobo): es el momento de pegarle. En un campamento, la carga se para en el borde del área sin aturdirse.
- **Aullido de manada** (una vez por combate, al bajar del **50 %** de vida): se para 1,5 s, aúlla y da **Furia de manada** (`dungeonmanager:pack_fury`) durante **8 s** a todos los mobs del mod a 12 bloques, él incluido: **+20 % de velocidad y +30 % de daño**. Es un porcentaje, así que sube igual a un goblin débil que a uno fuerte (Fuerza vanilla suma +3 fijo y duplicaría al goblin guerrero). Se reinicia cuando el campamento reinicia el combate.
- El campo *Daño* de la pestaña Stats ajusta todos sus ataques. Ninguno hiere a los mobs del mod.
- Animaciones: `idle` (el lobo jadea y mueve la cola; el goblin se balancea y la capa ondea), `walk` (trote en diagonal, el lobo cabecea y el goblin bota encima), `attack` (lanzazo), `pierce`, `charge_windup` (agachado), `charge` (galope con la lanza en ristre), `stunned` y `howl`.
- Los ojos del lobo brillan un poco en la oscuridad (glowmask). El hueso `head` es la cabeza del goblin, que mira hacia donde mira el mob.
- Sonidos provisionales: los del lobo vanilla (gruñido, daño, muerte y pasos), algo más graves.
- Modelo, textura, glowmask y animaciones: `doc/tools/generate_goblin_wolf_rider.py`.

**Gran goblin:**
- **Golpe en área:** si tiene a un jugador a 4 bloques o menos y han pasado 8 s desde el último (3 s al empezar el combate), se para, gruñe y levanta el garrote (0,75 s de aviso). Al golpear el suelo:
  - Daña a todos los **jugadores** en un radio de 4 bloques con su `attack_damage` y los empuja hacia fuera.
  - Después se queda quieto un momento, que es la oportunidad de los jugadores para contraatacar.
- El campo *Daño* de la pestaña Stats ajusta a la vez el golpe normal y el golpe en área.
- El golpe en área **no afecta a los mobs del mod**, así que no hiere a los goblins de su campamento.
- Usa su propio tipo de daño (`dungeonmanager:great_goblin_slam`), con su propio mensaje de muerte ("fue aplastado por Gran goblin").
- Mide 2,1 bloques: no cabe por pasillos de 2 bloques de alto. Tenlo en cuenta al construir los campamentos.

**Goblin Berserker:**
- Todos sus ataques avisan y todos se pueden esquivar. El campo *Daño* de la pestaña Stats ajusta todos a la vez, y ninguno afecta a los mobs del mod.
- **Golpes cruzados:** alterna el hacha derecha y la izquierda. **Cada 3.er golpe es un tajo en X:** se para, cruza las hachas por encima de la cabeza y gruñe (0,6 s de aviso). Si sigues a su alcance (medio bloque más que un golpe normal), te da `attack_damage × 1,3` y te deja **Sangrado** (`dungeonmanager:bleeding`) 4 s. Si retrocedes a tiempo, falla.
  - El Sangrado hace `attack_damage × 0,1` cada segundo (unos 12 a nivel 50 en difícil) y no empuja. El daño lo hace el propio Berserker, así que se escala como sus golpes y para si él muere. La leche lo quita.
- **Torbellino** (cada 14 s; el primero a los 5 s, con un jugador a 6 bloques o menos): se para, abre los brazos y ruge (0,9 s de aviso). Después gira 3 s avanzando despacio hacia su objetivo; cada 0,5 s golpea a los **jugadores** a 3 bloques con `attack_damage × 0,6` y los empuja hacia fuera. Para esquivarlo, aléjate: camina a la mitad de su velocidad.
- **Mareo:** al terminar el torbellino se queda **quieto 2 s**, con chispas sobre la cabeza, y **recibe +50 % de daño**. Es la ventana para pegarle fuerte.
- Es inmune a su propio Sangrado y a Enraizado.
- Tipos de daño propios, con su mensaje de muerte: `goblin_berserker_cross_slash` ("fue despedazado por el tajo en X de…"), `goblin_berserker_whirlwind` ("fue triturado por el torbellino de…") y `goblin_berserker_bleed` ("se desangró por las hachas de…"), `goblin_berserker_axe` ("fue alcanzado por el hacha de…") y `goblin_berserker_leap` ("fue aplastado por el salto de…"). Ninguno ignora la armadura.
- Mide 2,8 bloques: su sala necesita al menos 3 bloques de alto.
- **Hacha bumerán** (cada 12 s; la primera a los 8 s): si un jugador está a 6–16 bloques, se para, echa el brazo izquierdo atrás y gruñe (0,7 s de aviso), y lanza el hacha al jugador **más alejado**.
  - El hacha va recta unos 14 bloques (o hasta chocar con un bloque) y **vuelve a su mano** atravesando bloques. Golpea con `attack_damage × 0,8` una vez a la ida y otra a la vuelta a cada jugador que toque. Para esquivarla, apártate de su línea, también a la vuelta.
  - Mientras está en el aire, le falta el hacha izquierda: solo pega con la derecha y no hace el tajo en X.
- **Salto aplastante** (cada 16 s; el primero a los 10 s): elige al jugador **más alejado** (6–16 bloques) y aparece un **círculo rojo** bajo sus pies. Se agacha, salta y **cae en el círculo 1,2 s después**: `attack_damage × 1,0` y un buen empujón a todos los jugadores a 3,5 bloques. Sal del círculo a tiempo.
- **Furia** (por debajo del 50 % de vida, una sola vez, también tras reiniciar el servidor):
  - **Rugido:** se para, abre los brazos y ruge. Empuja a los jugadores a 8 bloques y les da **Lentitud I 2 s**.
  - **Grito de guerra:** invoca **2 goblins guerreros** a sus lados. Si el Berserker muere o se elimina (por ejemplo, con Reiniciar), sus guerreros desaparecen sin loot. Se puede desactivar en el código (`GoblinBerserkerEntity.REINFORCEMENTS_ENABLED`).
  - A partir de ahí **le brillan los ojos en rojo**, pega un 25 % más rápido y hace el torbellino cada 9 s.

**Goblin minero:**
- Ataca con el pico como un goblin normal, pero **cada tercer golpe que acierta es un golpe perforante**: salen partículas de crítico y suena un golpe metálico.
- El golpe perforante hace **×1,5 de daño** y usa su propio tipo de daño (`dungeonmanager:goblin_miner_pierce`, con la etiqueta `minecraft:bypasses_armor`). **Ignora la armadura y la dureza**, pero no los encantamientos de protección.
- Su daño base es solo **1** porque en Prominence el DAS le suma +3,6. En difícil, con 20 de armadura, se midieron **59** por golpe normal.
- Su daño es el `attack_damage` del mob, así que el campo *Daño* de la pestaña Stats ajusta los dos golpes.
- Mensaje de muerte propio: "fue perforado por Goblin minero".

**Gran goblin minero:**
- **Taladro continuo:** si tiene a un jugador a 3 bloques o menos y han pasado 10 s desde el último (3 s al empezar el combate):
  - Se para, arranca los taladros y se gira hacia el jugador (0,6 s de aviso, con el sonido del motor).
  - Después **fija la dirección** y taladra durante 1,5 s: da **3 golpes**, uno cada 0,5 s, a todos los **jugadores** que estén en un cono de unos 120° delante de él, hasta 3,5 bloques.
  - Para esquivarlo, sal del cono o rodéalo. Al terminar se queda quieto un momento.
- Cada golpe del taladro hace `attack_damage × 0,25` con su propio tipo de daño (`dungeonmanager:great_goblin_miner_drill`). **No** ignora la armadura.
  - Son pocos golpes y flojos a propósito: el DAS suma +3,6 a *cada* golpe, así que cada uno sigue haciendo unos 50–70 netos a nivel 50–65 en difícil.
- El campo *Daño* de la pestaña Stats ajusta a la vez el golpe normal y el taladro.
- El taladro **no afecta a los mobs del mod**.
- Mensaje de muerte propio: "fue taladrado por Gran goblin minero".
- Mide 2,1 bloques: no cabe por pasillos de 2 bloques de alto.

**Goblin chamán:**
- Se mueve como el arquero (de lado, retrocediendo si te acercas) y lanza un hechizo cuando te ve a 16 bloques o menos. Cada hechizo empieza con un **círculo mágico verde menta en el suelo, donde estás en ese momento**: si sales del círculo a tiempo, no te pasa nada.
- **Erupción** (cada 6 s; la primera, 1,5 s después de detectarte): círculo de 2,5 bloques que carga **1,2 s** girando cada vez más rápido. El chamán levanta el bastón y lo clava en el suelo, y el círculo estalla: hace `attack_damage × 1,0` a los jugadores que sigan dentro y los lanza hacia arriba. Tipo de daño `dungeonmanager:goblin_shaman_eruption`, mensaje "fue sepultado por Goblin chamán".
- **Raíces** (cada 12 s; la primera, a los 4 s): círculo pequeño (1,2 bloques) que carga **0,8 s**. Luego salen unas raíces que hacen `attack_damage × 0,3` y dejan **Enraizado** (`dungeonmanager:rooted`) **1,5 s**: no te puedes mover, aunque sí saltar en el sitio.
  - Después de soltarte, durante **3 s** no te pueden volver a enraizar (tampoco otro chamán), para que no te encadenen.
  - Si tiene las dos listas, empieza por las raíces, así que la erupción que viene detrás puede pillarte atrapado.
  - Enraizado es un efecto normal: caduca solo (también tras reiniciar) y la leche lo quita.
  - Tipo de daño `dungeonmanager:goblin_shaman_roots`, mensaje "fue estrangulado por las raíces de Goblin chamán".
- **Bastonazo:** si estás a ~2 bloques, te da un golpe flojo (`attack_damage × 0,5`) y te empuja. Se repite cada 1,5 s.
- El campo *Daño* de la pestaña Stats ajusta todos sus ataques. Ninguno afecta a los mobs del mod.
- Ninguno de sus ataques ignora la armadura.

**Acólito de la Luz:**
- Se mueve como el chamán: de lado, a unos 12 bloques, retrocediendo si te acercas.
- **Proyectil de luz** (cada 2,5 s más la carga; el primero, 1 s después de detectarte): si te ve a 16 bloques o menos, se para, alza el báculo (0,8 s) y a los 0,5 s dispara una cruz de luz que vuela recta, sin gravedad, durante 3 s y deja una estela. Hace `attack_damage × 1,0`. Tipo de daño `dungeonmanager:light_bolt` (cuenta como proyectil), mensaje "fue purificado por Acólito de la Luz". Atraviesa a los mobs del mod.
- **Bastonazo:** igual que el del chamán (`attack_damage × 0,5` y empuje, cada 1,5 s, a ~2 bloques).
- Sonidos: un tono de faro al empezar a cargar, el hechizo del ilusionista al disparar y amatista al impactar.

**Ojo con el daño en Prominence:** el modpack escala el daño de **todos** los mobs, también los nuestros:
- *SimplySkills* (DAS) les suma daño y vida según el nivel de los jugadores cercanos.
- *Prominent Talents* multiplica todo el daño que reciben los jugadores según su nivel: ×8 a nivel 50.
- En difícil se multiplica además por ~1,95.

Por eso el campo **Daño** tiene que ir en escala vanilla (unos 2–6). Detalles en la sección "Balance objetivo" de `doc/roadmap.md`.

Las texturas se generan con los scripts de `doc/tools/` (`generate_goblin_texture.ps1`, `generate_goblin_archer_texture.ps1`, `generate_great_goblin_texture.ps1`, `generate_goblin_berserker_texture.ps1` (también la glowmask de los ojos y el icono de Sangrado), `generate_goblin_miner_texture.ps1`, `generate_great_goblin_miner_texture.ps1`, `generate_goblin_shaman_texture.ps1`, `generate_shaman_circle_textures.ps1` y `generate_shaman_root_textures.ps1`), y se pueden retocar libremente. Los sonidos son provisionales:
- Goblins: los del zombi con un tono más agudo, y el del esqueleto al disparar.
- Gran goblin: los del zombi con un tono más grave, y el golpe del gólem de hierro con una pequeña explosión en el golpe en área.
- Goblin Berserker: los del zombi aún más graves, el raspado del hacha antes del tajo en X, el rugido del devastador (agudo) antes del torbellino y el barrido de espada en cada golpe del torbellino y del hacha bumerán, el tridente al lanzar y recoger el hacha, y el golpe del gólem con una explosión al caer del salto.
- Gran goblin minero: los del zombi con un tono más grave, el pistón como motor del taladro y un golpe metálico en cada golpe del taladro.
- Goblin chamán: los del goblin, el hechizo del evocador al lanzar, una explosión grave en la erupción y raíces rompiéndose con los colmillos del evocador en las raíces.

### Núcleos de maná

Los monstruos de la dungeon están hechos de maná: **todos los mobs del mod sueltan siempre un núcleo de maná** al morir, además de la experiencia. Es lo único que sueltan (ni oro ni huesos ni otros drops vanilla). Se venden en el gremio y, más adelante, servirán para la forja. Los cofres de los campamentos y de boss **nunca** dan núcleos.

Hay **40 núcleos**, uno por cada **tamaño × grado** (`dungeonmanager:mana_core_<tamaño>_<grado>`, por ejemplo `mana_core_tiny_murky`), para que cada uno tenga su precio:

- **Tamaño**, según el rango del mob: **diminuto** (`tiny`: goblin guerrero, arquero, ballestero, minero, chamán, piromante y acólito), **pequeño** (`small`: gran goblin, gran minero y goblin jinete de lobo), **mediano** (`medium`: Berserker) y **grande** (`large`: para los bosses de final de tramo).
- **Grado**, según el **piso donde apareció el mob** (`DungeonFloor`), uno por cada 10 pisos. Un mob sin piso (o fuera de una dungeon con piso) da **Turbio**.

| Pisos | Grado | ID |
|---|---|---|
| 1–10 | Turbio | `murky` |
| 11–20 | Opaco | `dull` |
| 21–30 | Claro | `clear` |
| 31–40 | Puro | `pure` |
| 41–50 | Brillante | `bright` |
| 51–60 | Radiante | `radiant` |
| 61–70 | Prismático | `prismatic` |
| 71–80 | Astral | `astral` |
| 81–90 | Arcano | `arcane` |
| 91–100 | Primordial | `primordial` |

- Son **sprites de pixel art de 32×32**, uno por núcleo: un rombo de cristal facetado con el corazón brillante. El mediano lleva un anillo, y el grande, además, cristales flotando alrededor. Cada grado tiene su color (del gris turbio, con impurezas, al blanco primordial con destellos dorados) y **brilla más cuanto más profundo** (un halo suave a su alrededor). El prismático está animado y va cambiando de color. El nombre sale del color del grado y el tooltip dice el grado y sus pisos.
- Salen en la pestaña *Dungeon Manager* del creativo.
- El tamaño de cada mob se fija en su *loot table* (`data/dungeonmanager/loot_tables/entities/*.json`). La función de loot `dungeonmanager:mana_core_grade` cambia el núcleo por el del grado del piso, así que se puede ajustar con un datapack:

```json
{"type": "minecraft:item", "name": "dungeonmanager:mana_core_small_murky",
 "functions": [{"function": "dungeonmanager:mana_core_grade"}]}
```

- Los sprites (`textures/item/mana_core_*.png`) salen de `doc/tools/generate_item_sprites.py`, que también escribe los modelos de ítem y las traducciones. Se pueden retocar a mano con cualquier editor de pixel art.

### Partes, armas y tesoros

El resto del loot de la dungeon, también del mod, con **sprites de pixel art de 32×32**. Se vende en el gremio y servirá en la forja. Todos salen en la pestaña *Dungeon Manager* del creativo, con una línea de lore. **El color del nombre va por tipo:** partes en blanco (común), armas en amarillo (poco común) y tesoros en aguamarina (raro).

| Tipo | Ítem | ID | Quién lo da |
|---|---|---|---|
| Parte | Oreja de goblin | `goblin_ear` | Goblin, arquero, ballestero, minero, chamán, piromante y jinete de lobo (90 %); Berserker (2–3) |
| Parte | Colmillo de gran goblin | `great_goblin_fang` | Gran goblin y gran minero (1–2) |
| Parte | Colmillo de lobo | `wolf_fang` | Goblin jinete de lobo (1–2) |
| Parte | Trofeo de calaveras | `skull_trophy` | Berserker (siempre) |
| Arma | Daga oxidada | `rusty_dagger` | Goblin (5 %), cofres |
| Arma | Arco roto | `broken_bow` | Arquero (5 %), cofres |
| Arma | Ballesta goblin | `goblin_crossbow` | Ballestero (8 %), cofres de campamento y de boss desde el piso 2 |
| Arma | Brasa eterna | `eternal_ember` | Piromante (8 %), cofres de campamento y de boss desde el piso 2 |
| Arma | Lanza goblin | `goblin_spear` | Jinete de lobo (8 %), cofres de campamento y de boss desde el piso 3 |
| Arma | Pico mellado | `chipped_pickaxe` | Minero (5 %), cofres de mineros y de boss |
| Arma | Gema del chamán | `shaman_gem` | Chamán (5 %), cofres |
| Arma | Garrote goblin | `goblin_club` | Gran goblin (10 %), cofres |
| Arma | Lámpara de minero | `miner_lamp` | Gran minero (10 %), cofres de mineros y de boss |
| Arma | Broca de taladro | `drill_bit` | Gran minero (10 %), cofres de mineros y de boss |
| Arma | Hacha del Berserker | `berserker_axe` | Berserker (25 %), premio de los cofres de boss |
| Tesoro | Moneda goblin | `goblin_coin` | Cofres (en montones) |
| Tesoro | Anillo robado | `stolen_ring` | Cofres |
| Tesoro | Cáliz abollado | `dented_chalice` | Cofres |
| Tesoro | Gema en bruto | `rough_gem` | Cofres (rara) |
| Tesoro | Ídolo goblin de oro | `golden_goblin_idol` | Cofres de campamento desde el piso 3 (muy raro) y premio de los de boss |

- **Las partes del cuerpo solo las suelta el mob**; los cofres nunca dan partes ni núcleos.
- **Saqueo:** +0–1 parte por nivel y +1 % de probabilidad del arma por nivel.
- **Las armas no son armas:** son trofeos rotos para vender o forjar. No pegan más que el puño y se apilan de 16 en 16. En la mano se llevan como una herramienta (en diagonal).
- Del piso 1 al 5, los cofres dan más tiradas, más monedas y más probabilidad de lo raro.
- **Campamentos de mineros:** si ya existían con `goblin_camp_floorN`, cámbiales el campo **Loot** a "Cofre de mineros goblin · piso N" (`dungeonmanager:chests/goblin_mine_camp_floorN`) desde la GUI para que den picos, lámparas, brocas y *mana shards*.
- Los sprites salen de `doc/tools/generate_item_sprites.py` y las *loot tables* (mobs y cofres) de `doc/tools/generate_loot_tables.py`, donde están todos los pesos y cantidades: se retocan allí y se vuelve a ejecutar. También se pueden cambiar con un datapack.

### Stats por spawn

Cada spawn de un mob del mod puede cambiar sus stats desde la pestaña **Stats** de la GUI. Así, un spawn saca goblins normales y otro, en otra zona, un "Goblin Alfa" con más vida y daño.

- Se aplican **al generar cada mob de la oleada**, encima de sus stats base, y la vida se rellena al máximo al aparecer. Si la dungeon tiene piso, el [escalado por piso](#pisos-y-escalado) multiplica después la vida, el daño y la regeneración resultantes.
- Cambiar las stats de un spawn afecta a las **siguientes oleadas**, no a los mobs que ya están vivos.
- Vida, daño, velocidad, detección, armadura, dureza y empuje son atributos vanilla (`generic.*`): se guardan en el NBT del mob y se conservan al descargar chunks o reiniciar el servidor. El nombre también.
- La **regeneración** no es un atributo vanilla: la implementa la clase base `DungeonMobEntity`, que cura al mob en cada tick mientras está herido, y se guarda en su NBT (`DungeonRegen`).
- **Ojo en el Nether y el End:** *Custom Entity Attributes* de Prominence suma a todos los mobs, también a los nuestros, +3 de daño (Nether) o +5 (End) y más velocidad de ataque, encima de lo que pongas aquí.

---

## Extras

- **Pestaña del creativo *Dungeon Manager*** (icono: cristal de maná grande): reúne todos los objetos, bloques y huevos generadores del mod, en orden de registro. Lo que se añada al mod aparece en ella sin más cambios. Los objetos siguen también en sus pestañas vanilla.
- **Espada del Vacío** (`dungeonmanager:simplesword`): espada de prueba con material de madera, añadida a la pestaña de Combate del inventario creativo. Es un elemento en desarrollo y no tiene relación con el sistema de dungeons.

---

## Estructura del código

```text
src/main/java/gabriel/dgm/
├── DungeonManager.java        Punto de entrada del servidor: eventos, tick de spawns, seguimiento de mobs, acciones de la GUI
├── command/DungeonCommand.java  Comando /dungeon (abre la GUI)
├── model/
│   ├── DungeonDefinition.java Datos de una dungeon (límites, dimensión, spawns, minas, campamentos y rutas)
│   ├── DungeonSelection.java  Selección temporal pos1/pos2 de un jugador
│   ├── SpawnDefinition.java   Datos y estado de seguimiento de un spawn
│   ├── CampDefinition.java    Datos y estado de un campamento o zona de boss (tipo, área, espera, activo, hora de reinicio)
│   ├── PatrolRoute.java       Ruta de patrulla (modo y puntos) y sus límites; PatrolPoint.java, un punto con su pausa
│   ├── MineDefinition.java    Datos de una mina (área, intervalo, relleno, bloques extra, menas)
│   ├── FloorScaling.java      Porcentajes globales de escalado por piso y su multiplicador compuesto
│   ├── MineOre.java           Una mena capturada: posición, estado del bloque y cuándo vuelve
│   └── SpawnStats.java        Stats personalizadas opcionales de un spawn y sus rangos
├── mines/MineManager.java           Minas: captura de menas, agotado al picarlas y regeneración
├── camps/CampManager.java           Campamentos: limpieza, espera, reinicio conjunto, contención y barras de boss
├── patrols/PatrolManager.java       Rutas de patrulla: reparte la ruta a los mobs, correa y reinicio de combate
├── network/DungeonNetworking.java  Paquetes servidor ↔ cliente
├── storage/DungeonStorage.java     Lectura/escritura del JSON (Gson): dungeons y ajustes de escalado
├── items/ModItems.java             Objetos del mod (mana shard y los 40 núcleos de maná)
├── items/ManaCore*.java            Núcleos de maná: tamaño, grado (color y brillo), ítem y función de loot mana_core_grade
├── items/LoreItem.java             Base de los ítems del loot (lore en el tooltip)
├── items/LootItems.java            Partes, armas de los mobs y tesoros de los cofres
├── items/ModItemGroup.java         Pestaña del creativo con todo el mod
├── blocks/                         Cristales de maná (pequeño/mediano, grande de 2 bloques), DepletableOre, cofre de campamento
│                                   (aspecto agotado en las minas), reloj holográfico y ModBlocks (registro)
└── mobs/                           DungeonMobEntity (base de los mobs), los goblins (normal, arquero, gran goblin, berserker, minero, gran minero y chamán), el acólito de la Luz,
                                    sus IA propias (KiteGoal compartido por los mobs a distancia), la flecha de goblin, el hacha del berserker, el proyectil de luz, el círculo y las raíces del chamán,
                                    los efectos Enraizado y Sangrado, ModMobs y ModEffects (registro); PatrolGoal / ReturnToPatrolGoal /
                                    PatrolPath (patrulla) y CombatReset (reinicio de combate compartido con los campamentos)

src/client/java/gabriel/dgm/client/
├── DungeonManagerClient.java       Punto de entrada del cliente y atajo de teclado (sin asignar)
├── DungeonManagementScreen.java    La GUI
├── ui/                             Componentes de la GUI: tema de colores, botón plano, lista desplazable
├── DungeonClientNetworking.java    Envío de acciones y recepción del estado
├── SpawnHighlightRenderer.java     Contornos de la dungeon, sus spawns, sus minas, sus campamentos y sus rutas en el mundo
├── HologramClockRenderer.java      Texto flotante del reloj holográfico (estado y cuenta atrás local)
└── mobs/                           Renderers GeckoLib de los mobs y de las raíces, y el del círculo mágico
```

El mod no usa mixins para su lógica (los que hay son los de ejemplo de la plantilla). Todo funciona con eventos de Fabric API, para reducir conflictos con otros mods del modpack.

---

## Compilar

```bash
./gradlew build
```

El `.jar` se genera en `build/libs/`.

## Licencia

CC0-1.0: puedes usar, modificar y redistribuir el código libremente.
