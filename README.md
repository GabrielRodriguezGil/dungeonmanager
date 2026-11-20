# Dungeon Manager

Mod para **Minecraft 1.20.1 (Fabric)** que permite definir *dungeons* (zonas rectangulares del mundo) y colocar dentro de ellas **puntos de aparición de mobs** (*spawns*) que se regeneran solos siguiendo unas reglas fijas.

Está pensado para un servidor dedicado multijugador (modpack objetivo: *Prominence II RPG: Hasturian Era 3.9.12*). El servidor es quien manda: guarda los datos, decide cuándo aparece cada mob y valida todo lo que llega desde el cliente.

---

## Índice

1. [Conceptos](#conceptos)
2. [Requisitos e instalación](#requisitos-e-instalación)
3. [Flujo de trabajo rápido](#flujo-de-trabajo-rápido)
4. [Reglas de los spawns](#reglas-de-los-spawns)
5. [Abrir la interfaz](#abrir-la-interfaz)
6. [Interfaz gráfica](#interfaz-gráfica)
7. [Persistencia de datos](#persistencia-de-datos)
8. [Validaciones y límites](#validaciones-y-límites)
9. [Extras](#extras)
10. [Estructura del código](#estructura-del-código)
11. [Compilar](#compilar)

---

## Conceptos

| Concepto | Qué es |
|---|---|
| **Selección** | Dos esquinas (`pos1` y `pos2`) que marca cada jugador. Es temporal, vive en memoria y es distinta para cada jugador. |
| **Dungeon** | Una caja (cuboide) con nombre, creada a partir de la selección. Guarda su dimensión (Overworld, Nether, etc.) y sus límites mínimo/máximo, **ambos incluidos**. |
| **Spawn** | Un punto **dentro** de una dungeon que hace aparecer un tipo de entidad (`minecraft:zombie`, mobs de otros mods…) cada cierto tiempo y en grupos de N. |

Una dungeon puede tener tantos spawns como quieras. Cada spawn tiene:

| Campo | Descripción | Por defecto |
|---|---|---|
| `id` | Nombre del spawn, único dentro de su dungeon | — |
| `entityId` | Entidad a invocar, p. ej. `minecraft:skeleton` | `minecraft:zombie` |
| `x, y, z` | Posición exacta donde aparecen los mobs | Posición del jugador |
| `intervalTicks` | Tiempo mínimo entre oleadas (20 ticks = 1 segundo) | `200` (10 s) |
| `batchSize` | Cuántos mobs salen en cada oleada | `1` |
| `enabled` | Si el spawn está activo o pausado | `true` |

---

## Requisitos e instalación

- Minecraft Java **1.20.1**
- Fabric Loader **≥ 0.18.3**
- Fabric API (desarrollado con `0.92.12+1.20.1`)
- Java **17+**

El `.jar` tiene que estar en la carpeta `mods/` del **servidor** y también en la del **cliente**, porque toda la gestión se hace desde la interfaz gráfica.

Para usar el comando y la GUI hace falta **permiso de operador nivel 2** (`/op`).

---

## Flujo de trabajo rápido

```text
1. Abre la interfaz                        →  /dungeon
2. Ponte en una esquina de la zona         →  Set pos1
3. Ve a la esquina opuesta                 →  Set pos2
4. Escribe un nombre ("cripta")            →  Create
5. Haz clic en "cripta" en la lista
6. Colócate donde quieras que salgan mobs  →  Here
7. Rellena Spawn ID, Entity ID (minecraft:zombie), Ticks (200) y Amount (3)  →  Add spawn
8. Listo: cuando mueren los 3 zombis y han pasado al menos 10 s, salen otros 3.
```

---

## Reglas de los spawns

Son el núcleo del mod. En **cada tick del servidor**, para cada spawn de cada dungeon, se comprueba lo siguiente y, si alguna condición falla, ese tick no se hace nada:

1. **La dimensión de la dungeon está cargada** en el servidor.
2. **El spawn está activado** (`enabled = true`).
3. **No queda vivo ningún mob de la oleada anterior.** Un spawn no vuelve a generar nada mientras siga viva *cualquiera* de las entidades que creó. Esto evita que los mobs se acumulen sin límite.
4. **Ha pasado el intervalo.** Desde la última oleada tienen que haber pasado al menos `intervalTicks`.
5. **La entidad es válida**: existe en el registro y se puede invocar.
6. **La posición del spawn está dentro de los límites de la dungeon.**

Si se cumple todo, aparecen `batchSize` entidades en `(x, y, z)`. Solo se tienen en cuenta entidades **vivas** (`LivingEntity`); no se pueden usar, por ejemplo, flechas o barcos.

### Cómo se cuenta el tiempo

El intervalo empieza a contar **desde que aparece la oleada**, no desde que muere el último mob. Así:

- Si los mobs mueren **antes** de que acabe el intervalo → la siguiente oleada sale cuando se cumple el intervalo.
- Si los mobs mueren **después** → la siguiente oleada sale **justo** al morir el último.

Es decir: la siguiente oleada sale cuando se cumplen **las dos** condiciones, *todos muertos* **y** *intervalo cumplido*.

### Seguimiento de los mobs

Cada mob generado se marca con una etiqueta interna única del spawn (`dungeonmanager.spawn.<uuid>`), y su UUID y el chunk donde está se guardan en el archivo de datos. Gracias a eso:

- **Muerte** → el mob deja de contar y el spawn queda libre.
- **Conversión** (zombi que se ahoga y pasa a ser *drowned*, aldeano que se convierte en zombi, etc.) → el mob nuevo **hereda** el seguimiento: el spawn sigue ocupado.
- **El chunk se descarga** (nadie cerca) → el mob sigue contando como vivo. Cuando el chunk vuelve a cargarse, el mob se reconoce por su etiqueta.
- **Desaparición** (*despawn* natural, `/kill`, `/tp` a otra dimensión…) → cuando el chunk donde estaba el mob está cargado y el mob ya no aparece en él, se olvida y el spawn queda libre.
- **Reinicio del servidor / salir y entrar al mundo** → el seguimiento se guarda en disco, así que **no se duplican oleadas** al reiniciar. El temporizador del intervalo sí se reinicia al arrancar, porque los ticks del servidor vuelven a empezar desde 0.

> **Nota:** como un spawn no repone mobs mientras quede uno vivo, si un mob se escapa lejos y su chunk queda descargado, el spawn no volverá a generar nada hasta que alguien pase por esa zona.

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

Se abre con `/dungeon`. Al abrirla, el servidor envía la lista actualizada de dungeons y spawns.

**Columna izquierda: dungeons**

- Campo de nombre + **Create**: crea la dungeon con tu selección.
- **Set pos1 / Set pos2**: marcan las esquinas en tu posición actual.
- **Pos1 XYZ / Pos2 XYZ**: marcan las esquinas usando los campos X, Y y Z.
- **Delete dungeon**: borra la dungeon seleccionada (hay que pulsarlo **dos veces** para confirmar).
- Lista desplazable de dungeons: haz clic en una para seleccionarla.

**Columna derecha: spawns de la dungeon seleccionada**

- Campos: **Spawn ID**, **Entity ID**, **X / Y / Z**, **Ticks** (intervalo) y **Amount** (mobs por oleada, de 1 a 64).
- **Here**: rellena X, Y y Z con tu posición.
- **Add spawn**: crea un spawn nuevo con los valores de los campos.
- **Save spawn**: guarda los cambios del spawn seleccionado (también permite renombrarlo).
- **Toggle**: activa o pausa el spawn seleccionado.
- **Remove spawn**: lo elimina (también hay que pulsarlo dos veces).
- **Spawn highlights: ON/OFF**: dibuja un contorno naranja parpadeante alrededor del bloque de cada spawn de la dungeon seleccionada, visible a través de las paredes. Solo se muestra si estás en la misma dimensión.
- Lista desplazable de spawns: al hacer clic en uno, sus datos se cargan en los campos.

**Refresh** vuelve a pedir los datos al servidor, y **Close** cierra la ventana.

Antes de guardar nada, el servidor valida la entidad, los rangos y que el spawn esté dentro de la dungeon. Si algo no es válido, el motivo aparece en el mensaje de estado de la ventana.

---

## Persistencia de datos

Todo se guarda en un único archivo JSON dentro de la carpeta del mundo:

```text
<mundo>/dungeon_manager.json
```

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
        "trackedEntities": { "<uuid-del-mob>": 1234567890 },
        "trackingTag": "dungeonmanager.spawn.<uuid>"
      }
    ]
  }
]
```

Se puede editar a mano **con el servidor apagado**. No modifiques `trackingTag` ni `trackedEntities` salvo que quieras "liberar" un spawn bloqueado (en ese caso, deja `trackedEntities` como `{}`).

---

## Validaciones y límites

| Regla | Valor |
|---|---|
| Nombre de dungeon / id de spawn | 1–32 caracteres: letras, números, `_` o `-` |
| Coordenadas X/Z | ±30 000 000 |
| Coordenada Y | −2048 a 2048 |
| Intervalo (GUI) | 1–72 000 ticks (hasta 1 hora) |
| Cantidad por oleada (GUI) | 1–64 |
| Selección | Las dos esquinas tienen que estar en la misma dimensión |
| Spawn | Tiene que estar dentro de los límites de su dungeon |

---

## Extras

- **Espada del Vacío** (`dungeonmanager:simplesword`): espada de prueba con material de madera, añadida a la pestaña de Combate del inventario creativo. Es un elemento en desarrollo y no tiene relación con el sistema de dungeons.

---

## Estructura del código

```text
src/main/java/gabriel/dgm/
├── DungeonManager.java        Punto de entrada del servidor: eventos, tick de spawns, seguimiento de mobs, acciones de la GUI
├── command/DungeonCommand.java  Comando /dungeon (abre la GUI)
├── model/
│   ├── DungeonDefinition.java Datos de una dungeon (límites, dimensión, spawns)
│   ├── DungeonSelection.java  Selección temporal pos1/pos2 de un jugador
│   └── SpawnDefinition.java   Datos y estado de seguimiento de un spawn
├── network/DungeonNetworking.java  Paquetes servidor ↔ cliente
├── storage/DungeonStorage.java     Lectura/escritura del JSON (Gson)
└── items/ModItems.java             Objetos del mod

src/client/java/gabriel/dgm/client/
├── DungeonManagerClient.java       Punto de entrada del cliente y atajo de teclado (sin asignar)
├── DungeonManagementScreen.java    La GUI
├── DungeonClientNetworking.java    Envío de acciones y recepción del estado
└── SpawnHighlightRenderer.java     Contornos de los spawns en el mundo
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
