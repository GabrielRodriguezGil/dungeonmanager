# Dungeon Manager

Mod para **Minecraft 1.20.1 (Fabric)** para montar dungeons en un servidor: marcas una zona del mundo, colocas dónde salen los mobs y el mod se encarga del resto. Los mobs reaparecen solos, los campamentos se limpian y se reinician, los bosses tienen su sala y su cofre, los patrulleros recorren los pasillos y las minas se regeneran.

Está pensado para el servidor del modpack *Prominence II RPG: Hasturian Era 3.9.12*. Todo se gestiona desde una ventana en el juego, sin comandos.

**La idea:** la dungeon es un **cúmulo de maná** (al estilo *DanMachi*) que crece cuanto más se baja. Los primeros pisos son cuevas llenas de goblins; más abajo habrá otros ecosistemas. Los monstruos están hechos de maná y, al morir, sueltan **núcleos de maná**.

---

## Índice

1. [Instalación](#instalación)
2. [Abrir la interfaz](#abrir-la-interfaz)
3. [Primeros pasos: una dungeon con un spawn](#primeros-pasos-una-dungeon-con-un-spawn)
4. [Spawns](#spawns)
5. [Pisos](#pisos)
6. [Campamentos](#campamentos)
7. [Zonas de boss](#zonas-de-boss)
8. [Cofre de campamento y reloj holográfico](#cofre-de-campamento-y-reloj-holográfico)
9. [Rutas de patrulla](#rutas-de-patrulla)
10. [Minas y cristales de maná](#minas-y-cristales-de-maná)
11. [Portales entre pisos](#portales-entre-pisos)
12. [Mobs](#mobs)
13. [Loot](#loot)
14. [Granja de la cueva](#granja-de-la-cueva)
15. [Forja de maná y equipo](#forja-de-maná-y-equipo)
16. [Yunque de maná](#yunque-de-maná)
17. [Pueblos y NPCs](#pueblos-y-npcs)
18. [Datos y copias de seguridad](#datos-y-copias-de-seguridad)
19. [Compilar](#compilar)

---

## Instalación

- Minecraft Java **1.20.1**, Fabric Loader **0.18.3** o superior y Java **17**.
- **Fabric API 0.92.6+1.20.1** y **GeckoLib 4.7.4** (Prominence II ya trae los dos).
- El `.jar` va en la carpeta `mods/` del **servidor** y también en la de **cada cliente**.
- Para gestionar dungeons hace falta ser **operador** (`/op`, nivel 2).

## Abrir la interfaz

- Escribe **`/dungeon`**. Es el único comando del mod. Abre un menú con dos botones: **Mazmorra** (todo lo de las dungeons) y **Pueblo y NPCs**.
- `/dungeon dungeon` abre directamente la mazmorra y `/dungeon npcs` el pueblo.
- También hay un atajo de teclado en *Controles → Dungeon Manager* (abre el menú), pero viene **sin tecla**: asígnale una si lo quieres usar.
- La ventana no pausa el juego y recuerda lo que tenías seleccionado. Abajo, una barra dice si cada acción ha ido bien (✔ verde) o no (✖ rojo) y por qué. **↻** recarga los datos y **✕** cierra.

## Primeros pasos: una dungeon con un spawn

```text
1. /dungeon dungeon                               (sale la vista "Nueva dungeon")
2. Ponte en una esquina de la zona  → Esquina 1 · Mi posición
3. Ve a la esquina opuesta          → Esquina 2 · Mi posición
4. Escribe un nombre ("cripta")     → Crear dungeon
5. En la lista de Campamentos, pulsa "Sin campamento" y luego "+ Spawn"
6. Colócate donde quieras que salgan mobs → Posición · Aquí
7. Elige la Entidad (por ejemplo, un goblin), Intervalo 10 s y Cantidad 3 → Añadir
8. Listo: 10 s después de que muera el último de los 3, salen otros 3.
```

Mientras marcas las esquinas, el área se ve en el mundo (esquina 1 en verde, esquina 2 en rojo), aunque cierres la ventana. Con **Resaltar** ves en el mundo la dungeon y todo lo que tiene dentro, con el **nombre de cada spawn** flotando encima (y su campamento debajo). Los nombres se ven a través de las paredes, hasta unos 48 bloques.

## Spawns

Un **spawn** es un punto de la dungeon donde aparece una **oleada** de mobs (del mod, vanilla o de otros mods).

- **La siguiente oleada no sale hasta que muere el último mob** de la anterior, y después de esperar su **Intervalo**.
- El tiempo va en **tiempo real**: cuenta aunque no haya nadie cerca o el servidor esté apagado. Si se cumple sin nadie cerca, la oleada sale en cuanto alguien vuelve.
- Los mobs solo aparecen si hay algún jugador cerca. Los mobs del mod **no hacen despawn** y nunca aparecen fuera de las dungeons.
- **Dónde están:** en la sección **Campamentos** de la dungeon. Cada campamento lleva sus spawns dentro: al pulsarlo se despliegan debajo y, con **+ Spawn**, creas uno que ya pertenece a ese campamento. Los spawns sueltos (de pasillo, por ejemplo) están en el grupo **Sin campamento**, el primero de la lista.
- Para **mover** un spawn a otro campamento, cambia su campo **Camp.** (vacío = sin campamento) y guarda.
- En la lista: ● activo, ○ pausado, ✦ con stats cambiadas, ⇄ con ruta de patrulla.
- **Entidad:** al escribir sale una lista con los mobs del mod (busca también por nombre: "minero" encuentra los dos mineros). Cualquier otra entidad se puede escribir a mano.
- **Pestaña Stats** (solo mobs del mod): cambia la vida, el daño, la velocidad, la armadura, la regeneración, el daño de maná o el nombre de los mobs de ese spawn, por ejemplo para un "Jefe goblin" con más vida. Vacío = el valor normal del mob (se ve en gris). Afecta a las siguientes oleadas.
- **Pausar** detiene el spawn; **Eliminar** pide confirmación.
- Si cambias la entidad de un spawn, el mob nuevo no sale hasta que mueran los que ya hay.

## Pisos

Cada dungeon puede ser un **piso** del cúmulo de maná (campo **Piso** de la cabecera, del 1 al 100, y **✓**). En la lista sale como `P5`.

- **Cuanto más abajo, más fuertes:** los mobs del mod ganan vida, daño y regeneración con cada piso, encima de lo que pongas en la pestaña Stats. Los mobs vanilla o de otros mods no cambian.
- El piso también decide el **grado del núcleo de maná** que sueltan los mobs.
- El botón **⚙** de la barra de título ajusta cuánto suben por piso (con una vista previa). Se aplica a las oleadas siguientes, sin reiniciar.
- Sin piso, los mobs tienen sus stats normales.

## Campamentos

Un **campamento** es una sala de la dungeon (por ejemplo, un campamento goblin con sus tiendas) cuyos mobs salen **todos juntos** y no vuelven hasta que se ha **limpiado** entero.

```text
1. /dungeon → tu dungeon → Campamentos → +
2. Marca las dos esquinas de la sala, pon un ID ("campamento1") y la Espera (por defecto 30 min) → Añadir
3. Pulsa el campamento en la lista y, debajo, + Spawn: crea sus spawns dentro de la sala.
   Varios mobs en el mismo sitio = un spawn con Cantidad mayor que 1.
4. Sal de la sala: aparecen todos a la vez.
```

- **Ciclo:** activo (los mobs están fuera) → limpio (ha muerto el último) → espera → reaparece **cuando no hay ningún jugador dentro**.
- **Los mobs no salen de la sala.** No persiguen fuera del área (los arqueros y magos sí disparan desde dentro). Si los sacas a empujones, vuelven solos.
- **Rutina:** mientras no te ven, los mobs hacen guardia en su sitio, se acercan a la olla, la mesita o el tótem y charlan entre ellos. Coloca esos props cerca de sus spawns para dar vida al campamento. Los grandes, el jinete de lobo y los bosses solo hacen guardia.
- **Reinicio de combate:** si no queda ningún jugador dentro durante 10 s, los mobs vuelven a su sitio y se curan del todo. Un campamento no se puede debilitar desde fuera ni dejar a medias.
- En la lista y al resaltar: **rojo** activo, **verde** limpio o listo, **gris** pausado. Pulsar un campamento abre sus datos a la derecha y despliega sus spawns; pulsarlo otra vez los pliega.
- **Reiniciar** quita los mobs vivos y deja el campamento listo para salir otra vez (útil después de cambiar sus spawns). **Pausar** lo congela. **Eliminar** deja sus spawns como spawns normales (pasan a *Sin campamento*).

## Zonas de boss

Una **zona de boss** es un campamento pensado para un solo boss, como el Goblin Berserker al final del piso 1.

```text
1. Crea el área como un campamento y, antes de Añadir, pulsa Tipo hasta que diga "Zona de boss".
2. Pulsa la zona en la lista y crea el spawn del boss con + Spawn.
3. Coloca un Cofre de campamento dentro (y, si quieres, un Reloj holográfico).
```

- Dentro de la zona, los jugadores ven la **barra de vida del boss** arriba de la pantalla, con su nombre.
- Al matarlo, suelta su loot **y además** se abre el cofre de la zona, con un premio asegurado.
- En la lista lleva la etiqueta morada **Boss** y, al resaltar, un contorno morado.

## Cofre de campamento y reloj holográfico

Los dos están en la pestaña *Dungeon Manager* del creativo. Se colocan dentro de un campamento o una zona de boss y **se asocian solos**. En la misma pestaña están la barricada de pinchos y los props para decorar los campamentos.

**Cofre de campamento**
- Está **cerrado con cadenas** mientras quedan enemigos (al intentar abrirlo, dice cuántos quedan) y se **abre al limpiar** el campamento.
- **Cada jugador tiene su propio loot**, así que en pareja no hay peleas por el botín.
- Solo lo abren los que **participaron** en el combate (los que estuvieron dentro o muy cerca).
- Al reaparecer el campamento, se vuelve a cerrar y el loot se renueva.
- El loot se elige en el campo **Loot** del campamento, con una lista de nombres claros ("Cofre de campamento goblin · piso 2", "Cofre de mineros goblin · piso 3", "Cofre de boss goblin · piso 1"…). "Sin loot" lo deja vacío.
- No se puede romper en supervivencia. En creativo, sí, y se abre siempre.

**Reloj holográfico**
- Un pequeño proyector de maná que muestra encima el estado del campamento: **⚔ Activo**, **✔ Reaparece en 14:32** (cuenta atrás), **⏸ Esperando a que no haya nadie dentro** o **⏸ Pausado**.
- Se lee a 16 bloques y no se ve a través de las paredes. No se puede romper en supervivencia.

**Barricada de pinchos**
- Estacas afiladas cruzadas y alambre de espino para cerrar los campamentos. Al colocarla, el lado del alambre queda mirando hacia ti; varias en fila forman un muro continuo.
- **Hace daño a quien choca contra ella** (jugadores y mobs normales), pero no a los goblins de la dungeon, que pueden pegarse a ella. No se puede saltar.
- No se puede romper en supervivencia ni se mueve con pistones. No tiene que estar dentro de ningún campamento.

**Props de campamento goblin**
- Decoración para los campamentos, a escala goblin: **Tótem de la Boca de Abajo**, **Taburete goblin**, **Mesita de tablones**, **Camastro de paja**, **Olla de guiso**, **Pica de calavera**, **Estandarte de la tribu**, **Saco de botín** y **Montón de huesos**.
- Al colocarlos, el frente queda mirando hacia ti (el camastro, con la almohada hacia donde miras, como una cama).
- El tótem, la pica y el estandarte miden **2 bloques**: se colocan de una vez, como una puerta, y necesitan el bloque de arriba libre.
- El tótem da una luz verde suave y la olla, la de sus brasas.
- Al taburete, la mesita, la olla y el saco se puede subir; el montón de huesos se atraviesa.
- **En el camastro se puede dormir** (clic derecho), como en una cama: solo de noche y sin monstruos cerca, y si duerme todo el mundo pasa la noche. **No cambia el punto de reaparición.**
- No se pueden romper en supervivencia ni se mueven con pistones. No tienen que estar dentro de ningún campamento.

**Props de campamento Chitine**
- Decoración de seda, piedra oscura y presas envueltas para los campamentos de las chitines: **Ídolo de la Tejedora**, **Capullo de presa**, **Saco de huevos**, **Nido de seda**, **Telar de seda**, **Armero de dagas**, **Colgadero de presas** y **Restos envueltos**.
- Se colocan igual que los goblin, con el frente mirando hacia ti. El ídolo, el capullo y el colgadero miden **2 bloques** y necesitan el bloque de arriba libre.
- El ídolo da una luz suave y el saco de huevos, una muy tenue.
- **En el nido de seda se puede dormir**, con las mismas reglas que en el camastro: **no cambia el punto de reaparición.**
- Los restos envueltos se atraviesan.
- No se pueden romper en supervivencia ni se mueven con pistones. No tienen que estar dentro de ningún campamento.

## Rutas de patrulla

Una **ruta** es un camino de puntos que recorren los mobs de un spawn, por ejemplo el goblin jinete de lobo por los pasillos.

```text
1. /dungeon → tu dungeon → Rutas → +. Escribe un ID.
2. Ve al primer punto, abre la interfaz y pulsa "+ Mi posición". Cierra, camina al siguiente punto y repite
   (de 2 a 32 puntos; la interfaz recuerda lo que llevas).
3. Elige el modo, Ida y vuelta o Bucle, y si quieres una pausa en algún punto. Pulsa Añadir.
4. En un spawn suelto de un mob del mod, elige la ruta en el campo Ruta y pulsa Guardar.
```

- Los puntos seguidos no pueden estar a más de **32 bloques** (sale en rojo). Pon un punto en cada curva o cruce.
- Si el patrullero ve a un jugador, lo persigue; si lo pierde o se aleja demasiado de la ruta, vuelve andando a ella. Si nadie le ataca durante un rato, se cura.
- Solo para mobs del mod y spawns que no estén en un campamento. Varios spawns pueden compartir ruta.
- La ruta que editas se ve en el mundo (el primer punto en verde); con **Resaltar** ves también las demás.

## Minas y cristales de maná

Una **mina** es una zona de la dungeon cuyas menas vuelven a salir un tiempo después de picarlas.

```text
1. Construye la mina con sus menas (en creativo).
2. /dungeon → tu dungeon → Minas → +
3. Marca las dos esquinas, pon un ID ("vetas") y el Intervalo (por defecto 5 min) → Añadir.
   El mod reconoce las menas de la zona: "48 ores captured".
```

- Al picar una mena sale su drop normal y en su sitio queda roca; la mena vuelve en su sitio al cumplirse el intervalo (también en tiempo real).
- Reconoce las menas de vanilla y de casi todos los mods. Si alguna no la reconoce, escríbela en el campo **Extra**.
- Para cambiar una mina, pon o quita menas en creativo y pulsa **Capturar**. **Regenerar** repone todo al momento.
- El mod no protege la mina: el resto de bloques se pueden picar como en cualquier sitio.

**Cristales de maná:** la mena propia del mod, en tres tamaños (pequeño, mediano y una aguja grande de 2 bloques). Brillan en la oscuridad y, con un pico de hierro o mejor, sueltan **fragmentos de maná** (Fortuna da más). Dentro de una mina, al picarlos queda un cristal apagado que vuelve a brillar con el tiempo.

**Bloque de cristal de maná:** un cubo macizo del color de los cristales, que brilla un poco. Es **solo decoración**: no es una mena, las minas no lo reconocen y al picarlo se suelta a sí mismo (no da fragmentos). Está en la pestaña *Dungeon Manager* del creativo, junto a los cristales.

## Portales entre pisos

Un **portal** lleva al siguiente piso, como el del End: hay que encajar unas ofrendas en sus marcos para abrirlo.

```text
1. Construye el portal (en creativo): deja un hueco libre (el área) y pon
   "Marcos de portal de la dungeon" pegados a él, uno por ofrenda.
2. /dungeon → tu dungeon → Portales → +
3. Área 1 y Área 2: las esquinas del hueco. Destino: ve a la entrada del piso
   siguiente y pulsa "Aquí" (guarda también la dimensión y hacia dónde miras).
4. Ítems: las ofrendas que piden los marcos (por defecto, oreja de goblin,
   gran colmillo de goblin e ídolo de goblin dorado). Abierto: cuántos segundos
   se queda abierto (por defecto 10 min; 0 = hasta que lo cierres) → Añadir.
```

- Los jugadores encajan cada ofrenda con click derecho en un marco y **se gasta**. Mientras el portal siga cerrado, se puede recuperar con la mano vacía. Al hacer click con otra cosa, te dice qué falta.
- Al encajar la última ofrenda, el portal se abre con un sonido y un remolino morado. Quien entra aparece en el destino.
- Mientras está abierto lo puede cruzar cualquiera. Al acabar el tiempo se cierra y los marcos se vacían: el siguiente grupo tendrá que traer otras ofrendas.
- **Volver:** pon otro portal en la entrada del piso siguiente sin ítems. Un portal sin ofrendas está **siempre abierto**.
- Desde la interfaz puedes **Abrir** (para probar), **Cerrar** (lo cierra y vacía los marcos) o **Eliminar** un portal. Al guardar cambios en un portal, también se cierra.
- Los marcos no se pueden romper en supervivencia.

## Mobs

Los mobs del mod están pensados para jugadores de **nivel 50–65** de Prominence. Todos avisan antes de sus ataques fuertes. Ninguno daña a los otros mobs del mod.

**Daño de maná:** parte de cada golpe de los mobs del mod es maná, que atraviesa los encantamientos de Protección y los efectos como Resistencia (la armadura sí lo reduce). Si llevas Protección, notarás que entra más daño que con otros mobs, y verás unas chispas moradas cuando el maná atraviesa tus defensas. Sin encantamientos, el golpe es el de siempre. Los mobs normales usan un 20 %, los más duros hasta un 40 %. En la pestaña Stats de cada spawn puedes cambiarlo (de 0 a 100 %; 0 lo desactiva).

| Mob | Dónde | Qué hace |
|---|---|---|
| Goblin guerrero | Campamentos | Pequeño y rápido, cuerpo a cuerpo. Hace de pared. |
| Goblin arquero | Campamentos | Dispara desde lejos y se aparta si te acercas. |
| Goblin chamán | Campamentos | Magia de tierra: círculos en el suelo que estallan o te atrapan con raíces. Cargan rápido: ¡sal del círculo en cuanto lo veas! |
| Gran goblin | Campamentos (tanque) | Grande y duro. Cada poco golpea el suelo y empuja a todos. Con más vida y nombre, hace de jefe del campamento. |
| Goblin minero | Minas | Con pico; cada tercer golpe atraviesa la armadura. |
| Gran goblin minero | Minas (jefe) | Enorme, con dos taladros; taladra todo lo que tiene delante. Rodéalo. |
| Goblin ballestero | Desde el piso 2 | Apunta un segundo (línea roja) y dispara un virote cargado de maná (el 40 % del golpe atraviesa la Protección). Apártate en el último momento; un escudo lo para. |
| Goblin piromante | Desde el piso 2 | Bolas de fuego, charcos de llamas y lluvia de brasas. No te quedes quieto. |
| Goblin jinete de lobo | Patrulla, pisos 3–5 | Rápido, con lanza larga. Golpea, se aleja y vuelve cargando. Si choca contra un muro, se queda aturdido. A media vida aúlla y potencia a los goblins cercanos. |
| Chitine | Campamentos propios, piso 5 | Criatura delgada de cuatro brazos, con dos dagas. Te escupe un hilo de seda que no se puede esquivar y te deja clavado un momento, salta a tu lado y te da tres cortes que te hacen sangrar. Si te alejas, te lanza una daga: esa sí se esquiva o se para con el escudo. Van en grupo: no pelees contra todas a la vez. |
| Goblin Berserker | Boss del piso 1 | Dos hachas, torbellino (después se marea: ¡pégale!), hacha bumerán, salto con círculo rojo y furia a media vida, cuando llama a dos guerreros. |
| Chamán devorador | Boss del piso 5 | Un goblin enorme, de casi 5 bloques de alto (más de 6 cuando muta). Se queda a media distancia: erupciones bajo cada jugador, una línea de zarzas que te atrapa, un temblor si te pegas a él y calaveras en llamas que te persiguen (¡derríbalas de un golpe o una flecha!). A tres cuartos de vida llama a tres chamanes y tres arqueros. A media vida se come un cristal de maná y muta en la Abominación del cúmulo: crece, le brotan cristales y pelea cuerpo a cuerpo con un zarpazo, un rayo de maná que barre por delante y una fila de cristales que brota del suelo. Cada cierto tiempo lanza un gancho de cristal al jugador que esté más lejos: lo arrastra hasta él y le da un golpe, y no se puede esquivar. Levanta tres pilares de cristal que casi lo hacen inmune: rómpelos todos y se queda aturdido unos segundos, recibiendo más daño. Al final de la pelea se vuelve inestable, pega más fuerte y caen cristales del techo. La sala necesita al menos 7 bloques de alto. |
| Acólito de la Luz | Facción Luminar | Mago de luz que dispara a distancia. |

Todos tienen su **huevo** en la pestaña *Dungeon Manager* del creativo.

## Loot

Todo lo que dan los mobs y los cofres de la dungeon es **propio del mod** (nada de oro ni esmeraldas). Está pensado para venderse en el gremio y para forjar equipo en la [forja de maná](#forja-de-maná-y-equipo).

- **Núcleos de maná:** todos los mobs sueltan siempre uno. El **tamaño** depende del mob (diminuto, pequeño, mediano o grande) y el **grado** del piso: Turbio (pisos 1–10), Opaco, Claro, Puro, Brillante, Radiante, Prismático, Astral, Arcano y Primordial (91–100). Cuanto más profundo, más brillan.
- **Partes:** orejas de goblin, colmillos, seda de chitine, trofeo de calaveras… Solo las sueltan los mobs.
- **Armas rotas** de los mobs (daga oxidada, arco roto, ballesta, lanza, hacha del Berserker, bastón del devorador…): las sueltan de vez en cuando y también salen en los cofres. Son trofeos para vender, no armas de verdad.
- **Corazón de maná corrupto:** lo suelta siempre el Chamán devorador, el boss del piso 5. Todas las piezas de los sets de los pisos 1–5 piden uno en la forja.
- **Tesoros** de los cofres: monedas goblin, anillos robados, cálices, gemas en bruto e ídolos de oro.
- **Fragmentos de maná:** de los cristales de las minas y de los cofres de los campamentos de mineros.
- El color del nombre indica el tipo: partes en blanco, armas en amarillo, tesoros en aguamarina, materiales de boss en morado y núcleos del color de su grado.

## Granja de la cueva

Cultivos, árboles y ganado propios de las cuevas goblin (pisos 1–5). Viven del **maná**, no de la luz: crecen a oscuras. Sirven para decorar los campamentos (huertos y corrales hechos a mano) y para que los jugadores tengan comida y madera; se pueden plantar y criar **en cualquier sitio**, también fuera de la dungeon. Nada aparece solo en el mundo: todo está en la pestaña *Dungeon Manager* del creativo.

**Tierra abonada de cueva.** Los cultivos solo crecen sobre ella. Se fabrica con 4 de tierra alrededor de un fragmento de maná (salen 4). No necesita agua, no se seca y no se pisotea.

| Cultivo | Se planta con | Qué da |
|---|---|---|
| Papa ciega | La propia papa | Papas ciegas (crudas o asadas en el horno) |
| Colmillera | Esporas de colmillera | Colmilleras (para el guiso y para el tragamusgo) y esporas |
| Espiga pálida | Grano pálido | Espiga (harina → pan pálido; la comen carneros y uros) y grano |
| Farolillo | El propio fruto | Frutos que se comen; la planta madura da luz suave |

Tienen 4 fases y tardan unos 20 minutos en madurar; el polvo de hueso adelanta una fase.

**Árboles.** Crecen de su brote, sin luz. Dan troncos, tablones y hojas que sirven como los de cualquier madera (palos, mesa de trabajo, cofres, combustible) y se descortezan con el hacha.
- **Osario:** tronco blanco hueso. Bajo sus hojas cuelgan **racimos de bayas hueso**: clic derecho cuando estén maduros (blancos y grandes) y vuelven a crecer.
- **Sombrerón:** seta gigante. La espora se planta en tierra o en piedra. Las láminas verdes de debajo del sombrero dan luz.
- **Llorón del techo:** el brote se planta **debajo de un bloque de piedra** y el árbol crece hacia abajo. De sus hebras (se puede trepar por ellas) cuelgan **lágrimas de maná** que brillan: clic derecho para cogerlas; vuelven a salir.

**Ganado.** Animales pacíficos: no atacan, no cuentan como monstruos y no bloquean la limpieza de un campamento. No aparecen solos ni reaparecen con los spawns: pon los primeros con su huevo generador y después **crían** como los animales normales con su comida favorita.

| Animal | Se cría con | Qué da |
|---|---|---|
| Carnero espiral | Espiga pálida | Chuletas, lana espiral y, a veces, un cuerno espiral. Se **esquila** con tijeras (la lana vuelve a crecer). |
| Uro cornudo | Espiga pálida | Filetes, cuero de uro y, rara vez, un asta de uro. Se **ordeña** con un cubo. |
| Tragamusgo | Colmillera | Es el que más carne da: lomos y alguna colmillera. |
| Pavón de maná | Grano pálido | Muslos y plumas de ojo. **Pone huevos de pavón** (solo sirven para cocinar: fritos en el horno). |

**Cocina.** Toda la carne, la papa y el huevo se asan en el horno, el ahumador o la hoguera. Platos: **pan pálido** (3 de harina), **guiso goblin** (lomo de tragamusgo asado, colmillera, papa ciega asada y un cuenco) y **brocheta de uro** (filete de uro asado, fruto de farolillo y un palo). La comida de la cueva alimenta algo más que la normal. Los materiales (lana, cuero, cuernos, plumas) son del mod y se venden en el gremio.

## Forja de maná y equipo

El equipo de la dungeon no se reparte por comando: lo fabrican los **herreros** del servidor en la **forja de maná**, con lo que se consigue en la dungeon.

**La forja**
- Está en la pestaña *Dungeon Manager* del creativo y **no se puede craftear**: el staff la coloca para los herreros.
- En supervivencia **no se puede romper** ni la mueven los pistones, así que los materiales que tiene dentro nunca se pierden.
- **Clic derecho** para abrirla:
  1. Elige a la izquierda la pieza que quieres forjar. En el centro verás lo que pide y cuánto has metido ya (en rojo lo que falta, en verde lo que ya está). Debajo de cada material, **cuántos llevas en el inventario**: en verde si te llega para completarlo y en rojo si no.
  2. Pulsa **Depositar** y la forja coge de tu inventario de golpe todo lo que le falta a esa pieza. También puedes hacer **Mayús + clic** sobre un material del inventario para meterlo. En los dos casos, la forja solo se queda con lo que le falta y el resto sigue en tu inventario.
  3. Cuando todo está en verde, pulsa **Infundir**. La forja se enciende unos segundos y deja la pieza en la ranura de abajo.
- **Monedas:** cada pieza cuesta también monedas del servidor (*Lightman's Currency*). El precio aparece debajo de la lista de piezas, junto a lo que llevas encima (en rojo si no te llega). Se cobran **de tu inventario al pulsar Infundir**, no hace falta depositarlas. Como en el yunque, vale **cualquier moneda** y el cambio vuelve al momento a tu inventario.
- Lo depositado se queda guardado en la forja aunque cambies de pieza o cierres la pantalla, así que puedes ir completando la pieza poco a poco. **Retirar** te lo devuelve todo.
- Pasa el ratón por encima de un material para ver cuánto hay en la forja, cuánto llevas encima y cuánto falta.

**Set de tanque de los pisos 1–5: Baluarte Goblin**
- Yelmo, coraza, grebas y botas: placas de hierro oscuro con colmillos de gran goblin y vetas de maná.
- Dan mucha **vida**, **armadura** y **resistencia al empuje**, y **regeneración de vida**: curan unos puntos de vida cada segundo sin necesidad de pociones. Con las **4 piezas puestas** regeneran todavía más.
- A cambio, **pegas menos**: cada pieza hace que hagas un **7,5 % menos de daño** a las criaturas de la dungeon (un **30 %** con el set completo), con cualquier arma, encantamiento o habilidad. Contra criaturas de fuera de la dungeon pegas normal.
- Es la **recompensa por terminar los pisos 1–5** y está pensado para los pisos 6–10. Todas las piezas piden un **corazón de maná corrupto** del boss del piso 5 y materiales de los pisos 3–5 (sobre todo **colmillos de lobo** de los jinetes, y alguna lanza, ballesta, brasa eterna o pieza del gran goblin minero), además de orejas, colmillos de gran goblin, fragmentos de maná y núcleos turbios. El detalle aparece en la pantalla de la forja.
- Se pueden encantar, salvo con **Reparación** (Mending) e **Irrompibilidad**: el equipo de la dungeon tiene su propio desgaste.
- El tooltip indica la clase, los pisos para los que están pensadas, su durabilidad y el bonus del set completo.
- Viene con dos armas del mismo estilo, que no cuentan para el bonus del set:
  - **Martillo del Baluarte Goblin**, a una mano. **Casi no hace daño**: no está para matar, sino para acompañar al escudo. Da algo de vida. Con *Better Combat* (Prominence) ataca como una maza.
  - **Escudo del Baluarte Goblin**, para la **mano izquierda**. Para los golpes como un escudo normal (clic derecho) y, en la mano izquierda, da **armadura y vida**.
- **Provocar (taunt):** con el escudo en la mano izquierda, pulsa la tecla **Provocar** y todas las criaturas de la dungeon que tengas a **8 bloques** o menos **solo te atacarán a ti durante 10 segundos**. Sale un anillo de chispas que marca el alcance, y cada criatura provocada lleva encima un **escudo rojo con una exclamación** que ven todos los jugadores.
  - Se recarga en **7 segundos**, así que, si vuelves a provocar a tiempo, puedes tener a los enemigos pegados a ti todo el combate. Mientras se recarga, junto a la barra rápida aparece un icono con los segundos que faltan.
  - Lo que se desvía hacia ti son los **ataques normales** de las criaturas: golpes cuerpo a cuerpo, flechas, virotes y lo que lancen contra su objetivo. Las **habilidades en área** (golpes al suelo, torbellinos, círculos…) siguen alcanzando a todo el que esté dentro.
  - Las criaturas que quedan fuera del alcance siguen atacando a quien quieran. Si mueres, sales de la zona o pasas a creativo o espectador, la provocación se acaba.
  - Solo afecta a las criaturas de la dungeon, nunca a las de Minecraft ni a las de otros mods.
  - **La tecla no viene asignada:** ve a *Opciones > Controles > Asignación de teclas*, busca la categoría *Dungeon Manager* y asigna una tecla a *Provocar (escudo de tanque)*. Si la pulsas sin el escudo en la mano izquierda o antes de que se recargue, un aviso te lo dice.
- El martillo y el escudo también se forjan en la forja de maná, con un **corazón de maná corrupto** y materiales de los pisos 3–5: el martillo pide **garrotes goblin** y **colmillos de gran goblin**, y el escudo, **colmillos de lobo** y **colmillos de gran goblin**.

**Set de warrior de los pisos 1–5: Cazador de goblins**
- Yelmo, coraza, grebas y botas: cota de malla bajo placas de acero claro, pieles de lobo y trofeos de orejas y colmillos, con vetas de maná.
- Es el término medio: **aguanta menos que el tanque, pero pega más**. Cada pieza da vida, armadura, algo de regeneración y **daño de ataque**, y con las **4 piezas puestas** el daño sube todavía más.
- Viene con su arma: el **Espadón del Cazador de goblins**, a dos manos, lento y con mucho daño por golpe. Con *Better Combat* (Prominence) ataca con barridos amplios que alcanzan a varios enemigos. Admite los encantamientos de espada (Afilado, etc.), salvo Reparación e Irrompibilidad.
- Igual que el tanque, es la recompensa por terminar los pisos 1–5 y todas sus piezas piden materiales de los pisos 3–5. El espadón pide además el **hacha del Berserker**.

**Set de asesino de los pisos 1–5: Sombra de la cueva**
- Capucha, jubón, calzas y botas: cuero oscuro ajustado, máscara de tela, correas con cuchillos y vetas de maná violeta.
- Es un set **frágil**, pero el que más **pega cuerpo a cuerpo**: cada pieza da algo de vida y armadura, **daño de ataque**, **velocidad de ataque** y un **5 % más de velocidad de movimiento**. Con las **4 piezas puestas** atacas todavía más rápido.
- Viene con su arma: las **Dagas gemelas de la Sombra de la cueva**, una empuñadura con una hoja curva en cada extremo. Pegan menos por golpe que el espadón, pero muchísimo más rápido. Con *Better Combat* (Prominence) encadenan un combo rápido de tajos. Admiten los encantamientos de espada, salvo Reparación e Irrompibilidad.
- También es la recompensa por terminar los pisos 1–5. Sus piezas piden sobre todo **colmillos de lobo**, y el jubón y las dagas, **dagas oxidadas**.

**Set de ranger de los pisos 1–5: Acechador de la espesura**
- Capucha, jubón, calzas y botas: cuero verde musgo y pardo, una capa corta, un carcaj a la espalda, brazal de arquero y vetas de maná verdes.
- Aguanta lo mismo que el asesino, pero su fuerte es el **daño a distancia**: cada pieza da algo de vida y armadura y **daño a distancia**, y con las **4 piezas puestas** sube todavía más.
- Viene con su arma: el **Arco largo del Acechador de la espesura**. Se tensa como un arco normal y usa las flechas del inventario (también las de efecto y las espectrales). Cuanto más tensas, más pega; a tensión completa, con el set entero, cada flecha pega bastante más que la de un arco corriente. Admite Poder, Llama, Retroceso e Infinidad, pero no Reparación ni Irrompibilidad.
- En Prominence, el daño a distancia del set y del arco es **el mismo que el del modpack**: se suma al de tus talentos y joyas, sube con sus porcentajes y sale en tus estadísticas. Por eso el set también mejora los demás arcos del modpack.
- Sin Prominence, el daño a distancia del set **solo lo aprovecha el arco del mod**: con un arco normal o de otro mod, las piezas solo dan vida y defensa.
- También es la recompensa por terminar los pisos 1–5. El jubón y el arco piden **arcos rotos** de los goblins arqueros.

**Set de mago de los pisos 1–5: Hechicero del cúmulo**
- Capucha puntiaguda, túnica, faldones y botas: tela azul noche y violeta con runas cian bordadas, hombreras con cristales arcanos violetas y una faja con frascos.
- Es el set **más frágil** de todos: poca vida, poca armadura y poca regeneración. A cambio, cada pieza da **poder mágico**, y con las **4 piezas puestas** sube todavía más.
- Viene con su arma: el **Bastón del Hechicero del cúmulo**, de madera retorcida con un cristal arcano flotando entre raíces. Con **clic derecho** lanza un **orbe de maná** que vuela recto y **estalla** al chocar: el enemigo alcanzado recibe el golpe entero y los que están a su alrededor (unos 3 bloques), algo menos. Después hay que esperar un segundo y medio para el siguiente.
- El orbe **no hace daño a otros jugadores ni a sus mascotas**, y no rompe bloques.
- En Prominence, el poder mágico del set y del bastón es el **poder de hechizo arcano** del modpack: se suma al de tus talentos, joyas y túnicas, puede ser crítico y la celeridad de hechizo acorta la espera entre orbes. Por eso el set también mejora los hechizos arcanos del modpack.
- En Prominence, el bastón permite usar los **libros de habilidades** del modpack: el clic derecho sigue lanzando el orbe y las habilidades del libro salen con las teclas **2, 3, 4…** (los controles por defecto).
- Sin Prominence, el poder mágico del set **solo lo aprovecha el bastón del mod**.
- También es la recompensa por terminar los pisos 1–5. La capucha, la túnica y el bastón piden **gemas del chamán**.

**Sets de mago de hielo y de fuego: Hechicero de escarcha y Hechicero de brasas**
- Son el mismo set de mago en otra escuela de magia: **mismas piezas, mismas recetas, misma vida, armadura y durabilidad**, y el mismo bonus con las 4 piezas. Se fabrican en la misma forja.
- **Hechicero de escarcha:** túnica azul escarcha con paneles blancos, cristales de hielo y escarcha en los bajos. Su bastón es de madera helada, con tres púas de hielo y un fragmento de hielo flotando, y lanza un **orbe de escarcha**.
- **Hechicero de brasas:** túnica granate con paneles color carbón, cristales de brasa y chispas en los bajos. Su bastón es de madera carbonizada con grietas encendidas, con cuernos y una brasa viva flotando, y lanza un **orbe de fuego**.
- Los orbes vuelan y estallan igual que el de maná y hacen el mismo daño. Solo cambian el aspecto, las partículas y el sonido. No queman ni ralentizan.
- En Prominence, cada set da el poder de hechizo **de su escuela** (escarcha o fuego), así que también mejora los hechizos de esa escuela del modpack, y su bastón usa ese poder, su crítico y su celeridad. Los tres bastones permiten usar los libros de habilidades.
- Mezclar piezas de sets distintos no tiene sentido: cada pieza solo suma poder a su escuela, y el bonus pide las 4 del mismo set.
- Sin Prominence, los tres sets dan el mismo poder mágico y valen igual con cualquiera de los tres bastones.

**Desgaste**
- El equipo de la dungeon **se gasta con los golpes**: cada golpe que recibes de un enemigo quita 1 punto a cada pieza que llevas puesta, pegue lo que pegue. Las caídas, el fuego o el hambre no lo gastan, y un golpe parado con el escudo tampoco: ese gasta 1 punto del **escudo**, si es el del Baluarte Goblin.
- Cada pieza del set de tanque aguanta unos **2500 golpes**, lo suficiente para unos tres pisos; las del warrior, unos **2000**, las del asesino y el ranger, unos **1500**, y las del mago, unos **1200**.
- Las **armas** se gastan al pegar: cada golpe que das quita 1 punto (un barrido que alcanza a varios enemigos cuenta como uno). El espadón aguanta unos **3000 golpes**, y las dagas gemelas, unos **6000**, porque pegan mucho más a menudo. El arco largo gasta 1 punto por flecha disparada (acierte o no) y aguanta unas **3000**. El bastón gasta 1 punto por orbe lanzado y aguanta unos **2000**. El martillo del tanque aguanta unos **3000 golpes**, y su escudo, unos **2500 golpes parados**. Lo que le queda a cada pieza se ve en la barra del icono y en el tooltip (*Durabilidad: 2341 / 2500*).
- Cuando a una pieza le queda menos del 10 %, sale un aviso. **Si llega a 0, se rompe y desaparece**, con todas sus mejoras.
- Solo se repara en el [yunque de maná](#yunque-de-maná). Ni el yunque normal ni otros métodos de reparación sirven.

Los administradores pueden cambiar las recetas y las estadísticas de las piezas con un datapack, sin tocar el mod.

## Yunque de maná

Las piezas que salen de la forja se pueden **mejorar** y **reparar** en el **yunque de maná**, también reservado a los herreros. Cada mejora sube la pieza un nivel (**+1, +2…** hasta **+10**, y después **PRI, DUO, TRI, TET y PEN**), pero a partir del +4 **puede fallar**.

**El yunque**
- Como la forja: está en la pestaña *Dungeon Manager* del creativo, **no se puede craftear**, en supervivencia **no se puede romper** y no lo mueven los pistones.
- **Clic derecho** para abrirlo:
  1. Pon la pieza en la ranura de la **izquierda**. Debajo verás su nivel (por ejemplo, `+3 → +4`), a la derecha la **probabilidad de éxito** y lo que gana con el siguiente: más vida, armadura y regeneración, en el caso del tanque. Las armas también se ponen aquí.
  2. En el centro aparece lo que cuesta el siguiente nivel y cuánto **llevas en el inventario** (en rojo lo que no te llega, en verde lo que sí). Debajo de la pieza, las **monedas** que hacen falta. Con **Mayús + clic** sobre una pieza del inventario, la pieza va directa a su ranura.
  3. Cuando todo está en verde, pulsa **Mejorar**. El yunque cobra el nivel **directamente de tu inventario**, sin tener que dejar nada antes. En el centro aparece una **ruleta**: la parte verde es la probabilidad de éxito y la roja la de fallo. Gira mientras el martillo golpea, frena y cae en verde (**¡ÉXITO!**, la pieza sube de nivel) o en rojo (**FALLO**). Mientras dura, la pieza no se puede sacar. Puedes cerrar la pantalla: el resultado se aplica igual.
- **Monedas:** se paga con las monedas del servidor (*Lightman's Currency*). Vale **cualquier moneda**: el yunque cuenta su valor, usa primero las más pequeñas que hagan falta y te devuelve el **cambio** en el momento.
- Los yunques de versiones anteriores pueden tener guardados materiales o monedas: se gastan primero al mejorar, y mientras quede algo aparece el botón **Retirar** para recuperarlo.

**Probabilidad y fallos**
- Del +1 al +3 la mejora **siempre sale**. Desde el +4, cada nivel es más difícil: 90 % el +4, 30 % el +10, 20 % PRI… y solo un 3 % PEN.
- **Cada fallo hace más fácil el siguiente intento** de ese mismo nivel en esa pieza. Los fallos se guardan **por nivel** y no se pierden aunque la pieza baje: si fallas DUO y lo vuelves a intentar más tarde, sigues donde lo dejaste.
- **Pity de PRI a PEN:** después de varios fallos en el mismo nivel, el siguiente intento **sale seguro** (PRI al 4.º intento, DUO al 5.º, TRI al 6.º, TET al 8.º y PEN al 10.º). En la ruleta ves, por ejemplo, *Pity 2/4*, y en el intento seguro, *¡Éxito asegurado!*. El tooltip de la pieza enseña los fallos que tiene guardados.
- **Al fallar** se pierde lo pagado y la pieza pierde algo de **durabilidad** (un 10 % de la máxima; en PRI, un 15 %). Si la pieza ya está en **DUO o más**, además **baja un nivel** (por ejemplo, fallar el paso a TRI deja la pieza en PRI). Fallar el paso a DUO no baja: te quedas en PRI.
- **Un fallo nunca rompe la pieza.** Si no le queda durabilidad suficiente, el yunque no deja mejorar: repárala antes.

**Reparar**
- Arriba hay dos pestañas, **Mejorar** y **Reparar**. En **Reparar**, debajo de la pieza ves su durabilidad, y en el centro lo que cuesta dejarla entera.
- Pagas **solo lo que se ha gastado**: reparar una pieza a medio gastar cuesta la mitad que una casi rota. Cada nivel de mejora encarece un poco la reparación, y la coraza cuesta más que el yelmo y las botas.
- Se cobra igual que la mejora (materiales y monedas del inventario, con cambio). Pulsa **Reparar**: el martillo golpea un par de segundos y la pieza queda como nueva. Su nivel no cambia.

**Cómo sube una pieza**
- Cada nivel sube un poco las estadísticas principales de la pieza: el tanque gana **vida, armadura, dureza y regeneración** (su martillo y su escudo también suben la vida y la armadura, pero el daño del martillo no), y el warrior y el asesino, eso mismo y **daño de ataque** (las armas, su daño), el ranger, eso mismo y **daño a distancia** (el arco también), y el mago, eso mismo y **poder mágico** (el bastón también). La velocidad de ataque y de movimiento del asesino no cambian con el nivel. A +10, el set de tanque tiene bastante más aguante que a +0. El bonus del set completo no cambia.
- Cada nivel es **más caro** que el anterior: más orejas, colmillos y núcleos de maná, y en los últimos niveles trofeos de calaveras, ballestas y núcleos grandes. La coraza y las armas cuestan más que el resto, y el yelmo y las botas, menos.
- Los niveles **PRI, DUO, TRI, TET y PEN** son los cinco que van después del +10, y cada uno sube el doble que un nivel normal.
- El nivel se ve en el **nombre** de la pieza (*Yelmo del Baluarte Goblin +4*, *… PRI*) y en el tooltip (*Mejora: +4 / PEN*).
- El nivel **es de la pieza** y no se puede pasar a otra. Se pierde si la pieza se rompe por desgaste.

**Con Zenith (Prominence)**
- Las piezas se pueden **reforjar** y llevar **gemas**, y conservan su nivel. Si reforjar les cambia el nombre, el nivel sigue apareciendo en el tooltip.
- **Cuidado con el desguace de Zenith:** si desguazas una pieza mejorada, pierdes la pieza y todas sus mejoras.

Los administradores pueden cambiar con un datapack cuánto sube cada nivel, el nivel máximo, la probabilidad de cada nivel y qué pasa al fallar, los costes de mejora y de reparación, cuántos golpes aguanta cada pieza y qué monedas acepta el yunque.

## Pueblos y NPCs

Un pueblo es una zona del mundo con vecinos propios del mod: viven, trabajan, duermen, van a misa, a la taberna y compran en las tiendas de los jugadores.

### Crear un pueblo
1. Coge la **vara de pueblo** (pestaña del mod en creativo). Solo funciona para operadores.
2. Con la vara en modo **Esquinas**, haz clic derecho en dos esquinas opuestas del pueblo. Tras la primera, el rectángulo sigue a tu mira hasta que clicas la segunda.
3. `/dungeon npcs` → pestaña **Pueblos** → escribe un nombre → **Crear pueblo**.
4. Designa con la vara. **Mayús + clic derecho** abre el selector de modos; **Mayús + clic izquierdo** deshace el último cambio; volver a clicar lo mismo lo quita. Al clicar una puerta o una cama, la vara se pone sola en el modo que toca. Mientras la llevas, arriba a la izquierda ves el modo, el pueblo, la casa o mesa seleccionada y qué hacer después; el bloque al que apuntas se resalta.
   - **Casas** de clase baja, media o alta: clica la puerta y después sus camas (la vara pasa sola de casa a cama y vuelve a casa con otra puerta).
   - **Zonas**: marca dos esquinas y en la pantalla elige el tipo (iglesia, convento, taberna, tienda) y pulsa **Crear zona**. En la tienda pon el nombre de su dueño.
   - Dentro de ellas: **altar** (iglesia), **barra**, **cocina**, **mesas** y **asientos** (taberna). Las camas que pongas dentro del convento son de los monjes y monjas; las de la taberna, la posada de los aventureros.
   - **Puestos de trabajo** (campanero, guardia, barrendero, pescador, granjero, tabernero, camarero), **puntos de interés** (fuente, plaza…) y **entradas** del pueblo.
5. Con la vara en la mano (o con **Resaltar**) ves todo lo designado.

### Poner vecinos
Pestaña **Población**: escribe cuántos monjes, monjas y vecinos de clase baja, media y alta quieres y pulsa **Generar**. Solo se crean los que tienen cama libre de su clase y un aspecto libre (ningún aspecto se repite en el servidor; la pestaña **Pool** dice cuántos quedan). En **Pueblos** puedes renombrarlos, quitarlos, ir hasta ellos o traerlos.

### Qué hacen
- Duermen de noche, trabajan o rezan por la mañana, pasean y charlan, van a la taberna por la tarde y se meten en casa cuando llueve. Solo se mueven si hay algún jugador cerca.
- No se les puede hacer daño; si desaparecen, vuelven a aparecer.
- Clic derecho: te dicen algo según quiénes son (los monjes y monjas, frases de la Biblia del Aeternismo).
- **Misa**: cada 7 días, por la mañana, suenan las campanas y todos van a la iglesia a una misa dirigida por un monje o una monja.
- **El cura convoca**: un operador (o el jugador puesto como sacerdote del pueblo) toca una campana dentro de la iglesia y los vecinos van a sentarse; al volver a tocarla, se van.

### La taberna
Con una taberna (barra, mesas con asientos), un **tabernero** y un **camarero**, los vecinos van por la tarde y piden. Tú puedes pedir: clic derecho al tabernero o al camarero dentro de la taberna, elige de la carta y paga con tus monedas. Te lo traen y te lo tomas allí (no se te da ningún objeto).

### Tiendas
- Dentro de una zona de tienda, su dueño coloca **expositores**: maniquí (armaduras), espadero (armas), armero de pared (arcos, bastones…), estante (comida) y botellero (pociones y vinos).
- Clic derecho en tu expositor: pon el objeto que llevas en la mano, la cantidad por venta y el precio, y mete o saca existencias de tu inventario. Las ganancias se quedan en el expositor hasta que las retiras.
- Los demás jugadores hacen clic derecho y compran con sus monedas.
- **Los vecinos también compran**, según su clase y su dinero, si el objeto tiene precio en la pestaña **Precios** y no es demasiado caro. Al entrar al servidor ves un resumen de lo que vendiste mientras no estabas.
- Solo el dueño (o un operador) puede romper un expositor; su contenido y su dinero vuelven al dueño.

### Precios y economía
- **Precios**: todos los objetos del juego (con buscador y filtro por mod) y la carta de la taberna. La comida, los vinos, las pociones, las armas, las armaduras, las herramientas y el equipo del mod ya tienen un **precio automático** (aparece con «≈»); puedes poner el tuyo, que manda sobre el automático. Lo que no tiene ningún precio, los vecinos no lo compran. **Exportar/Importar** usan un archivo en la carpeta del mundo.
- **Economía**: cuánto gastan los vecinos en cada salida, el techo de dinero diario de cada pueblo, la demanda de cada tipo de objeto, el día de mercado, cuántos aventureros llegan, cuánto más vale el equipo mejorado en cada nivel (+1 … PEN) y los números de la inversión en casas. Están pensados para que una tienda sea un complemento, no una granja de dinero.

### Aventureros
Si el pueblo tiene **entradas** y camas en la **posada**, de vez en cuando llega un aventurero por el camino, se aloja unos días, compra armas, armaduras y pociones, y se va. Si no encuentra nada para él, se marcha antes y lo dice.

### Gremio de aventureros
- Un operador pone el **mostrador del gremio** (pensado para el pueblo de arriba de la mazmorra). Todos los mostradores son el mismo gremio.
- Clic derecho: **vende** el botín de la mazmorra (orejas, colmillos, trofeos, tesoros, núcleos y fragmentos de maná) y cobras al momento, o **compra** lo que han vendido otros jugadores. El gremio solo vende lo que le han vendido.
- El precio se mueve con lo que tiene el gremio: cuanto más tiene de algo, menos paga por ello y más barato lo vende (pero siempre lo vende bastante más caro de lo que lo paga).
- El **corazón de maná corrupto** no lo compra: se consigue bajando o comprándoselo a otro jugador.
- Pestaña **Gremio** de `/dungeon npcs`: precio base y stock objetivo de cada objeto, y lo que tiene ahora. Con precio 0 el gremio no compra ese objeto.

### Inversión en casas
- Con la vara, marca **solares** en el pueblo: dos esquinas sobre el suelo y, en la pantalla, zona de tipo **Solar**. El terreno tiene que estar llano.
- Un operador pone un **tablón de obras** dentro del pueblo. Ahí cualquier jugador ve los solares y compra uno entero eligiendo la clase (baja, media o alta): se construyen todas las casas de esa clase que caben.
- La obra avanza sola durante unas horas reales (solo mientras la zona está cargada). Al acabar, las casas pasan a ser del pueblo, llegan vecinos y el dueño cobra un **alquiler cada día real**, que se ingresa en su **banco** de Lightman's Currency. Con los valores por defecto, lo invertido se recupera en unos 30 días y después es ganancia.
- Si no se puede ingresar en el banco, el alquiler llega en monedas al inventario, o al entrar al servidor si no estabas conectado.

## Datos y copias de seguridad

Todo se guarda en la carpeta del mundo:

- `dungeon_manager.json`: las dungeons, sus spawns, campamentos, rutas y minas.
- `dungeon_manager_settings.json`: el escalado por piso.
- `dungeon_manager_villages.json`: los pueblos, sus vecinos, los precios, la economía, el gremio y las casas compradas.

Para hacer una copia, copia esos archivos con el servidor apagado. Si vienes de una versión anterior del mod, tus datos se cargan igual.

## Compilar

```bash
./gradlew build
```

El `.jar` se genera en `build/libs/`.

> La documentación de desarrollo (roadmaps, diseño, detalles técnicos de cada sistema) está aparte, en el vault de Obsidian del proyecto.

## Licencia

CC0-1.0: puedes usar, modificar y redistribuir el código libremente.
