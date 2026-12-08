"""Merges the texts of the villages and NPCs (phase 34) into en_us.json and es_es.json.

Run from the project root: python tools/village_lang.py
Existing keys are overwritten with the values here; the rest of the files is kept as it is.
"""
import json
import os

LANG = "src/main/resources/assets/dungeonmanager/lang"

# key: (english, spanish)
T = {}


def add(prefix, pairs):
    for k, v in pairs.items():
        T[prefix + k] = v


add("", {
    "entity.dungeonmanager.villager_npc": ("Villager", "Aldeano"),
    "item.dungeonmanager.village_wand": ("Village Wand", "Vara de pueblo"),
    "item.dungeonmanager.village_wand.tooltip": ("Ops only. Right-click blocks to designate; sneak + right-click in the air to change mode.",
                                                 "Solo ops. Clic derecho en bloques para designar; Mayús + clic derecho al aire para cambiar de modo."),
    "npc.dungeonmanager.full_name": ("%s %s", "%s %s"),
})

add("npc.dungeonmanager.nick.", {
    "mill": ("of the Mill", "del Molino"),
    "redbeard": ("Redbeard", "Barbarroja"),
    "old": ("the Old", "el Viejo"),
    "whiteford": ("of Whiteford", "de Vadoblanco"),
    "longbridge": ("of Longbridge", "de Puentelargo"),
    "stonehill": ("of Stonehill", "de Cerropiedra"),
    "the_tall": ("the Tall", "el Alto"),
    "the_quiet": ("the Quiet", "el Callado"),
    "greenvale": ("of Greenvale", "de Valleverde"),
    "oakshield": ("Oakshield", "Escudo de Roble"),
    "fairhair": ("Fairhair", "Pelorrubio"),
    "of_the_river": ("of the River", "del Río"),
    "of_the_marsh": ("of the Marsh", "de la Marisma"),
    "the_younger": ("the Younger", "el Joven"),
    "the_elder": ("the Elder", "el Mayor"),
    "highmoor": ("of Highmoor", "de Páramo Alto"),
    "smith_son": ("Smithson", "hijo del Herrero"),
    "the_strong": ("the Strong", "el Fuerte"),
    "barrelchest": ("Barrelchest", "Pechotonel"),
    "smith_daughter": ("Smith's Daughter", "hija del Herrero"),
    "the_gentle": ("the Gentle", "la Dulce"),
    "goldbraid": ("Goldbraid", "Trenzadorada"),
    "brother": ("of the Brotherhood", "de la Hermandad"),
    "sister": ("of the Sisterhood", "de las Hermanas"),
    "of_the_cloister": ("of the Cloister", "del Claustro"),
    "wanderer": ("the Wanderer", "el Errante"),
    "the_bold": ("the Bold", "el Audaz"),
    "far_traveller": ("Farwalker", "Caminalejos"),
    "goblin_bane": ("Goblinbane", "Matagoblins"),
    "of_the_north": ("of the North", "del Norte"),
    "swift_arrow": ("Swiftarrow", "Flecharrápida"),
})

add("village.dungeonmanager.group.", {
    "peasant": ("Peasant", "Campesino"), "middle": ("Middle class", "Clase media"), "upper": ("Upper class", "Clase alta"),
    "monk": ("Monk", "Monje"), "nun": ("Nun", "Monja"), "adventurer": ("Adventurer", "Aventurero"),
})
add("village.dungeonmanager.tier.", {"low": ("low", "baja"), "middle": ("middle", "media"), "high": ("high", "alta")})
add("village.dungeonmanager.zone.", {
    "church": ("Church", "Iglesia"), "convent": ("Convent", "Convento"), "tavern": ("Tavern", "Taberna"), "shop": ("Shop", "Tienda"),
})
add("village.dungeonmanager.job.", {
    "bell_ringer": ("Bell ringer", "Campanero"), "guard": ("Guard", "Guardia"), "sweeper": ("Sweeper", "Barrendero"),
    "fisher": ("Fisher", "Pescador"), "farmer": ("Farmer", "Granjero"), "tavernkeeper": ("Tavernkeeper", "Tabernero"),
    "waiter": ("Waiter", "Camarero"),
})
add("village.dungeonmanager.poi.", {
    "fountain": ("Fountain", "Fuente"), "square": ("Square", "Plaza"), "market": ("Market", "Mercado"), "bench": ("Bench", "Banco"),
    "well": ("Well", "Pozo"), "garden": ("Garden", "Jardín"), "dock": ("Dock", "Muelle"),
})
add("village.dungeonmanager.outline.", {
    "house": ("House (%s) · %s beds", "Casa (%s) · %s camas"),
    "shop": ("Shop %s · %s", "Tienda %s · %s"),
    "table": ("Table %s", "Mesa %s"),
})
add("village.dungeonmanager.wand.", {
    "mode": ("Wand: %s", "Vara: %s"),
    "with": ("%s · %s", "%s · %s"),
    "ops_only": ("Only operators can use the village wand.", "Solo los operadores pueden usar la vara de pueblo."),
    "corner": ("Corner %s: %s", "Esquina %s: %s"),
    "outside": ("That block is not inside any village of this dimension.", "Ese bloque no está dentro de ningún pueblo de esta dimensión."),
    "not_door": ("That is not a door.", "Eso no es una puerta."),
    "house_selected": ("House (%s) selected · %s beds. Now click its beds.", "Casa (%s) seleccionada · %s camas. Ahora clica sus camas."),
    "house_added": ("House (%s) added. Now click its beds.", "Casa (%s) añadida. Ahora clica sus camas."),
    "limit": ("Limit reached.", "Límite alcanzado."),
    "not_bed": ("That is not a bed.", "Eso no es una cama."),
    "bed_removed": ("Bed removed.", "Cama quitada."),
    "bed_convent": ("Convent bed added (%s).", "Cama del convento añadida (%s)."),
    "bed_inn": ("Inn bed added (%s).", "Cama de la posada añadida (%s)."),
    "select_house": ("First click the door of a house (or select one in /dungeon npcs).", "Primero clica la puerta de una casa (o selecciónala en /dungeon npcs)."),
    "bed_house": ("Bed added to the house (%s).", "Cama añadida a la casa (%s)."),
    "need_zone": ("That must be inside a zone: %s.", "Tiene que estar dentro de una zona: %s."),
    "set_altar": ("Altar set (click again to remove).", "Altar marcado (clica otra vez para quitarlo)."),
    "set_bar": ("Bar set (click again to remove).", "Barra marcada (clica otra vez para quitarla)."),
    "set_kitchen": ("Kitchen set (click again to remove).", "Cocina marcada (clica otra vez para quitarla)."),
    "table_selected": ("Table %s selected · %s seats. Use Seat mode.", "Mesa %s seleccionada · %s asientos. Usa el modo Asiento."),
    "table_added": ("Table %s added. Use Seat mode for its seats.", "Mesa %s añadida. Usa el modo Asiento para sus asientos."),
    "seat_removed": ("Seat removed.", "Asiento quitado."),
    "select_table": ("First click a table in Table mode.", "Primero clica una mesa en el modo Mesa."),
    "seat_added": ("Seat added to table %s (%s).", "Asiento añadido a la mesa %s (%s)."),
    "spot_removed": ("Removed.", "Quitado."),
    "spot_added": ("Added: %s", "Añadido: %s"),
    "erased": ("Removed.", "Borrado."),
    "nothing": ("There is nothing designated on that block.", "No hay nada designado en ese bloque."),
})
add("village.dungeonmanager.wand.mode.", {
    "corners": ("Village corners", "Esquinas del pueblo"),
    "house_low": ("Low-class house", "Casa de clase baja"),
    "house_middle": ("Middle-class house", "Casa de clase media"),
    "house_high": ("Upper-class house", "Casa de clase alta"),
    "bed": ("Bed", "Cama"),
    "altar": ("Altar", "Altar"),
    "bar": ("Bar", "Barra"),
    "kitchen": ("Kitchen", "Cocina"),
    "table": ("Table", "Mesa"),
    "seat": ("Seat", "Asiento"),
    "job": ("Workplace", "Puesto de trabajo"),
    "poi": ("Point of interest", "Punto de interés"),
    "entrance": ("Entrance", "Entrada"),
    "erase": ("Erase", "Borrar"),
})
add("village.dungeonmanager.msg.", {
    "village_created": ("Village created.", "Pueblo creado."),
    "no_village": ("That village does not exist.", "Ese pueblo no existe."),
    "village_deleted": ("Village %s deleted.", "Pueblo %s borrado."),
    "zone_created": ("Zone created.", "Zona creada."),
    "deleted": ("Deleted.", "Borrado."),
    "not_found": ("Not found.", "No encontrado."),
    "unknown_player": ("That player has never joined the server.", "Ese jugador no ha entrado nunca al servidor."),
    "saved": ("Saved.", "Guardado."),
    "house_selected": ("House selected: the wand now adds beds to it.", "Casa seleccionada: la vara ahora le añade camas."),
    "beds_reassigned": ("Beds reassigned: %s residents moved.", "Camas reasignadas: %s residentes cambiados."),
    "bad_name": ("Invalid name.", "Nombre no válido."),
    "teleported": ("Teleported.", "Teletransportado."),
    "not_loaded": ("That NPC is not loaded right now.", "Ese NPC no está cargado ahora mismo."),
    "bad_id": ("Invalid name: use letters, numbers, - and _ (max 32).", "Nombre no válido: usa letras, números, - y _ (máx. 32)."),
    "exists": ("That name is already taken.", "Ese nombre ya existe."),
    "limit": ("Limit reached.", "Límite alcanzado."),
    "need_corners": ("Mark two corners with the wand first (Corners mode).", "Marca antes dos esquinas con la vara (modo Esquinas)."),
    "too_big": ("Too big: at most %s blocks per side.", "Demasiado grande: como mucho %s bloques por lado."),
    "overlap": ("It overlaps village %s.", "Se solapa con el pueblo %s."),
    "bad_type": ("Unknown type.", "Tipo desconocido."),
    "zone_outside": ("The zone must be inside the village.", "La zona tiene que estar dentro del pueblo."),
    "generated": ("Generated %s.", "Generados %s."),
    "missing_beds": ("Missing %s beds (%s).", "Faltan %s camas (%s)."),
    "missing_designs": ("Missing %s designs (%s).", "Faltan %s diseños (%s)."),
    "max_residents": ("A village holds at most %s residents.", "Un pueblo admite como mucho %s residentes."),
})
add("screen.dungeonmanager.hub.", {
    "title": ("Dungeon Manager", "Dungeon Manager"),
    "dungeon": ("Dungeon", "Mazmorra"),
    "dungeon_desc": ("Dungeons, spawns, camps, mines and patrols", "Mazmorras, spawns, campamentos, minas y patrullas"),
    "village": ("Village & NPCs", "Pueblo y NPCs"),
    "village_desc": ("Villages, residents and their life", "Pueblos, residentes y su vida"),
})
add("screen.dungeonmanager.npcs.", {
    "title": ("Village & NPCs", "Pueblo y NPCs"),
    "tab.villages": ("Villages", "Pueblos"),
    "tab.population": ("Population", "Población"),
    "tab.pool": ("Pool", "Pool"),
    "tab.prices": ("Prices", "Precios"),
    "tab.economy": ("Economy", "Economía"),
    "coming_soon": ("Coming soon", "Próximamente"),
    "villages": ("Villages (%s)", "Pueblos (%s)"),
    "no_villages": ("No villages", "No hay pueblos"),
    "village_name": ("Village name", "Nombre del pueblo"),
    "create_village": ("Create village", "Crear pueblo"),
    "wand_corners": ("Wand: corners", "Vara: esquinas"),
    "highlight": ("Highlight", "Resaltar"),
    "highlight_on": ("Highlighted", "Resaltado"),
    "delete": ("Delete", "Borrar"),
    "sure": ("Sure?", "¿Seguro?"),
    "wand": ("Wand: %s", "Vara: %s"),
    "zone_id": ("Zone name", "Nombre de zona"),
    "owner": ("Owner", "Dueño"),
    "create_zone": ("Create zone", "Crear zona"),
    "empty_village": ("Nothing designated yet", "Aún no hay nada designado"),
    "select_house": ("Add beds (wand)", "Añadir camas (vara)"),
    "save": ("Save", "Guardar"),
    "nick": ("Nickname", "Apodo"),
    "goto": ("Go", "Ir"),
    "bring": ("Bring", "Traer"),
    "remove": ("Remove", "Quitar"),
    "priest": ("Priest (player)", "Sacerdote (jugador)"),
    "save_priest": ("Set priest", "Poner cura"),
    "row.house": ("House (%s) · door %s · %s/%s beds", "Casa (%s) · puerta %s · %s/%s camas"),
    "row.no_altar": ("no altar", "sin altar"),
    "row.altar": ("altar ✓", "altar ✓"),
    "row.beds": ("%s beds", "%s camas"),
    "row.tavern": ("bar %s · %s tables · %s inn beds", "barra %s · %s mesas · %s camas de posada"),
    "no_bed": ("no bed", "sin cama"),
    "residents": ("%s residents", "%s residentes"),
    "active": ("Active (players nearby)", "Activo (hay jugadores cerca)"),
    "frozen": ("Frozen (no players nearby)", "Congelado (sin jugadores cerca)"),
    "help_villages": ("Select a village or create one: mark two corners with the village wand (Corners mode), type a name and press Create village. Then designate houses, beds, zones and spots with the wand.",
                      "Selecciona un pueblo o crea uno: marca dos esquinas con la vara de pueblo (modo Esquinas), escribe un nombre y pulsa Crear pueblo. Después designa casas, camas, zonas y puntos con la vara."),
    "select_village": ("Select a village on the left.", "Selecciona un pueblo a la izquierda."),
    "population_title": ("Population of %s", "Población de %s"),
    "population_hint": ("How many to add of each kind. Only those with a free bed and design are made.",
                        "Cuántos añadir de cada tipo. Solo se crean los que tienen cama y diseño libres."),
    "pop_info": ("free beds %s/%s · designs %s", "camas libres %s/%s · diseños %s"),
    "generate": ("Generate", "Generar"),
    "reassign": ("Reassign beds", "Reasignar camas"),
    "pool_title": ("Designs by group (never repeated across villages)", "Diseños por grupo (nunca se repiten entre pueblos)"),
    "pool_row": ("%s total · %s in use · %s free", "%s en total · %s en uso · %s libres"),
    "pool_empty": ("No free designs", "Sin diseños libres"),
})

# ---------------------------------------------------------------- phase 34b: phrases and mass
# Phrase categories: the counts go to assets/dungeonmanager/npc/phrases.json so the server knows how many there are.
PHRASES = {
    "peasant": [
        ("The harvest looks good this year, if Sundara wills it.", "La cosecha viene buena este año, si Sundara quiere."),
        ("Bread is dearer again. Nobody can live like this.", "El pan ha subido otra vez. Así no hay quien viva."),
        ("My back aches from all the digging.", "Me duelen los riñones de tanto cavar."),
        ("They say there are goblins in the dungeon as big as oxen.", "Dicen que en la mazmorra hay goblins grandes como bueyes."),
        ("If it rains tomorrow, my turnips will rot.", "Si llueve mañana, se me pudren los nabos."),
        ("Good day, stranger. Come from far?", "Buenos días, forastero. ¿Vienes de lejos?"),
        ("My cow gives more milk when I sing to her.", "Mi vaca da más leche cuando le canto."),
        ("I work from dawn to dusk, but I don't complain.", "Trabajo de sol a sol, pero no me quejo."),
    ],
    "middle": [
        ("Business is good, though the taxes eat it all.", "El negocio va bien, aunque los impuestos se lo comen todo."),
        ("I'm saving up so my children can study.", "Estoy ahorrando para que mis hijos puedan estudiar."),
        ("Have you seen the shops? They have everything.", "¿Has visto las tiendas? Hay de todo."),
        ("A good deal leaves both sides happy.", "Un buen trato deja contentos a los dos."),
        ("This village is growing. Ten years ago there was only mud here.", "Este pueblo crece. Hace diez años aquí solo había barro."),
        ("I keep my accounts in order; Sundara rewards those who plan.", "Llevo las cuentas al día; Sundara premia al que planifica."),
    ],
    "upper": [
        ("The prices in this village are a scandal.", "Los precios de este pueblo son un escándalo."),
        ("I'm giving a dinner tonight. No, you're not invited.", "Esta noche doy una cena. No, no estás invitado."),
        ("Silk? Here? It will have to be ordered from the capital.", "¿Seda? ¿Aquí? Habrá que encargarla a la capital."),
        ("My family has held this land for five generations.", "Mi familia lleva cinco generaciones en esta tierra."),
        ("The tavern's wine is dishwater. I bring my own.", "El vino de la taberna es aguachirle. Yo traigo el mío."),
        ("Well-bred folk do not run. Not even from a goblin.", "La gente de bien no corre. Ni siquiera de un goblin."),
    ],
    "folk": [
        ("By the blood of Aeterna, it's hot today!", "Por la sangre de Aeterna, ¡qué calor hace hoy!"),
        ("May Atlas hold you up.", "Que Atlas te sostenga."),
        ("May the Light guide you, traveller.", "Que la Luz te guíe, viajero."),
        ("There's mass every seventh day. Don't miss it.", "Cada séptimo día hay misa. No faltes."),
        ("Vacuo sends storms to make us strong, they say.", "Vacuo manda tormentas para hacernos fuertes, dicen."),
    ],
    "job.bell_ringer": [
        ("At dawn, the bell. Every single day.", "Al alba, la campana. Así todos los días."),
        ("When I ring for mass you can hear it down by the river.", "Cuando toco a misa se me oye hasta el río."),
        ("Don't touch the bell without leave, the rope is old.", "No toques la campana sin permiso, que la cuerda es vieja."),
    ],
    "job.guard": [
        ("All quiet. For now.", "Todo tranquilo. Por ahora."),
        ("If you see goblins, tell the guard.", "Si ves goblins, avisa a la guardia."),
        ("Nobody gets in with ill intent while I stand here.", "Nadie entra con malas intenciones mientras yo esté aquí."),
    ],
    "job.sweeper": [
        ("Atlas asks us to care for what belongs to all. That's why I sweep.", "Atlas nos pide cuidar lo de todos. Por eso barro."),
        ("If you drop rubbish, I'm the one who picks it up. Don't.", "Si tiras basura, la recojo yo. No la tires."),
        ("A clean street is a healthy village.", "Una calle limpia es un pueblo sano."),
    ],
    "job.fisher": [
        ("They're not biting today. Must be the moon.", "Hoy pican poco. Será la luna."),
        ("Patience is half of fishing.", "La paciencia es la mitad de la pesca."),
        ("Once I landed a fish as big as you.", "Una vez saqué un pez tan grande como tú."),
    ],
    "job.farmer": [
        ("The soil gives back what you give it.", "La tierra devuelve lo que le das."),
        ("Sundara guards the fertile soil; I only water it.", "Sundara protege la tierra fértil; yo solo la riego."),
        ("Mind the furrows.", "Cuidado con pisar los surcos."),
    ],
    "job.tavernkeeper": [
        ("Thirsty? Come into the tavern, there's room.", "¿Sed? Pasa a la taberna, que hay sitio."),
        ("My stew is the best in the shire.", "Mi estofado es el mejor de la comarca."),
        ("Here we drink in moderation, as Vitios commands.", "Aquí se bebe con medida, que lo manda Vitios."),
    ],
    "job.waiter": [
        ("Coming, coming!", "¡Enseguida voy, enseguida voy!"),
        ("Tables don't clean themselves.", "Las mesas no se limpian solas."),
        ("If you liked the service, tell the tavernkeeper.", "Si te gusta el servicio, díselo al tabernero."),
    ],
    "night": [
        ("Zzz... Huh? Come back tomorrow...", "Zzz… ¿Eh? Vuelve mañana…"),
        ("Mmm... five more minutes...", "Mmm… cinco minutos más…"),
    ],
    "rain": [
        ("You can't work in this rain.", "Con esta lluvia no se puede trabajar."),
        ("Vacuo is in a foul mood today.", "Vacuo está de mal humor hoy."),
    ],
    "deity.luminar": [
        ("You shall always seek knowledge and self-improvement, for stagnation is the death of the soul.", "Buscarás siempre el conocimiento y la mejora personal, pues el estancamiento es la muerte del alma."),
        ("You shall not bear false witness nor lie, for lies darken understanding.", "No levantarás falso testimonio ni mentirás, pues la mentira oscurece el entendimiento."),
        ("You shall share your wisdom and teach the ignorant; you shall not hide knowledge.", "Compartirás tu sabiduría y enseñarás al ignorante; no ocultarás el conocimiento."),
        ("Do not do things just because they were always done so. Seek better ways.", "No hagas las cosas porque siempre se han hecho así. Busca formas mejores."),
    ],
    "deity.sundara": [
        ("You shall value time as the most precious resource; you shall not waste it on idle deeds.", "Valorarás el tiempo como el recurso más preciado; no lo malgastarás en acciones inútiles."),
        ("You shall honour your parents and ancestors, for they are your past and the root of your future.", "Honrarás a tus padres y ancestros, pues ellos son tu pasado y la base de tu futuro."),
        ("You shall not betray, for loyalty is the foundation of family and army.", "No cometerás traición, pues la lealtad es el cimiento de la familia y el ejército."),
        ("Plan before you act. Time is money and life.", "Planifica antes de actuar. El tiempo es dinero y vida."),
    ],
    "deity.atlas": [
        ("You shall always defend justice and protect the innocent from oppression.", "Defenderás siempre la justicia y protegerás a los inocentes de la opresión."),
        ("You shall not steal the fruit of another's toil, for you break the scales of fairness.", "No robarás el fruto del esfuerzo ajeno, pues rompes la balanza de la equidad."),
        ("You shall care for nature and all its creatures, living in balance with the world.", "Cuidarás la naturaleza y a sus criaturas, viviendo en equilibrio con el mundo."),
        ("You shall not kill nor shed innocent blood, for life is the sacred balance.", "No matarás ni derramarás sangre inocente, pues la vida es el equilibrio sagrado."),
    ],
    "deity.vacuo": [
        ("You shall not yield to misfortune; you shall accept chaos and rise again.", "No te rendirás ante la desgracia; aceptarás el caos y te levantarás de nuevo."),
        ("You shall not neglect your body, for it is the tool to face adversity.", "No descuidarás tu cuerpo, pues es la herramienta para enfrentar la adversidad."),
        ("You shall face challenges bravely, accepting struggle as part of existence.", "Enfrentarás los desafíos con valentía, aceptando la lucha como parte de la existencia."),
        ("We do not pray for the storm to stop, but to be strong enough to endure it.", "No rezamos para que la tormenta cese, sino para ser fuertes y aguantarla."),
    ],
    "deity.vitios": [
        ("You shall not covet your neighbour's goods, for envy is a fire that consumes its bearer.", "No codiciarás los bienes de tu prójimo, pues la envidia es un fuego que consume al portador."),
        ("You shall not abuse the vices that cloud reason; eat and drink with self-control.", "No abusarás de los vicios que nublan la razón; beberás y comerás con dominio propio."),
        ("Accept your emotions and dark desires; do not deny them, master them.", "Acepta tus emociones y deseos oscuros; no los niegues, gestiónalos."),
        ("Put your heart into what you do. Do not live like an automaton.", "Pon corazón en lo que haces. No vivas como un autómata."),
    ],
    "clergy": [
        ("No one is pure light. To deny our shadow is to deny our nature.", "Nadie es pura luz. Negar nuestra sombra es negar nuestra naturaleza."),
        ("Justice does not fall from the sky. You make it with your own hands.", "La justicia no cae del cielo. La justicia la hacéis vosotros con vuestras manos."),
        ("Peace is grown like the land.", "La paz se cultiva como la tierra."),
        ("The gods have given you the tools: go and build your destiny.", "Los dioses os han dado las herramientas: id y construid vuestro destino."),
        ("We are not here to ask for miracles, but for the wisdom to make them ourselves.", "No estamos aquí para pedir milagros, sino para obtener la sabiduría de crearlos nosotros mismos."),
        ("Innovation needs upkeep and constancy. Nothing great is built in a day.", "La innovación requiere de mantenimiento y constancia. Nada grande se construye en un día."),
    ],
    "adventurer": [
        ("They say the dungeon goes deeper every year.", "Dicen que la mazmorra baja más cada año."),
        ("I need a better blade before I face those goblins again.", "Necesito una hoja mejor antes de volver con esos goblins."),
        ("A good potion is worth more than gold down there.", "Allí abajo una buena poción vale más que el oro."),
        ("The inn beds here are softer than a cave floor, I'll give them that.", "Las camas de la posada son más blandas que el suelo de una cueva, eso sí."),
        ("I lost my shield on the third floor. Anyone selling one?", "Perdí el escudo en el tercer piso. ¿Alguien vende uno?"),
        ("Tomorrow I head out again. Wish me luck.", "Mañana vuelvo a salir. Deséame suerte."),
    ],
    "adventurer_complaint": [
        ("Nothing in these shops for someone like me. I'm off.", "Nada en estas tiendas para alguien como yo. Me marcho."),
        ("No decent gear at a decent price here. Maybe the next village.", "Aquí no hay equipo decente a precio decente. Quizá en el próximo pueblo."),
    ],
    "farewell": [
        ("May the Light guide you, Time shape you, Justice uphold you, the Void strengthen you and Passion drive you.",
         "Que la Luz te guíe, el Tiempo te moldee, la Justicia te sostenga, el Vacío te fortalezca y la Pasión te impulse."),
    ],
}
for cat, lines in PHRASES.items():
    for i, (en, es) in enumerate(lines):
        T[f"npc.dungeonmanager.say.{cat}.{i}"] = (en, es)

add("village.dungeonmanager.", {
    "say": ("%s: \"%s\"", "%s: «%s»"),
    "mass.speaker": ("[Mass] %s: \"%s\"", "[Misa] %s: «%s»"),
    "mass.all": ("All", "Todos"),
    "mass.started": ("The bells ring: mass in %s.", "Tocan las campanas: misa en %s."),
    "priest.call": ("The villagers of %s come to church.", "Los vecinos de %s acuden a la iglesia."),
    "priest.end": ("The villagers of %s go back to their lives.", "Los vecinos de %s vuelven a sus quehaceres."),
})
# The mass of the Bible of Aeternism, in order. C = celebrant, A = all.
MASS = [
    ("C", "We begin this cycle under the gaze of Aeterna, mother of all that was, is and shall be. But to see the path, first we need light.",
     "Iniciamos este ciclo bajo la mirada de Aeterna, madre de todo lo que fue, es y será. Pero para ver el camino, primero necesitamos luz."),
    ("A", "May the darkness of ignorance fade away.", "Que la oscuridad de la ignorancia se disipe."),
    ("C", "We call upon Luminar. May his clarity let us see not only the world, but our own faults, so we can mend them.",
     "Invocamos a Luminar. Que su claridad nos permita ver no solo el mundo, sino nuestros propios fallos para poder corregirlos."),
    ("C", "No one is pure light. Before Vitios we look within. Think of your envy, your anger, your selfish wishes of this week.",
     "Nadie es puro luz. Ante Vitios, miramos hacia adentro. Pensad en vuestra envidia, en vuestra ira, en vuestros deseos egoístas de esta semana."),
    ("S", "", ""),
    ("C", "Do you accept your demons?", "¿Aceptáis vuestros demonios?"),
    ("A", "I accept them, I understand them and I master them. I am not the slave of my passions, I am their master.",
     "Los acepto, los comprendo y los domino. No soy esclavo de mis pasiones, soy su dueño."),
    ("C", "May the dark fire burn the guilt, but leave the lesson.", "Que el fuego oscuro queme la culpa, pero deje la lección."),
    ("C", "Sundara reminds us: the time you have spent today will not return. Atlas demands: have you protected the weak?",
     "Sundara nos recuerda: el tiempo que habéis gastado hoy ya no volverá. Atlas nos exige: ¿habéis protegido al débil?"),
    ("K", "", ""),
    ("C", "Justice does not fall from the sky. You make it with your own hands. Peace is grown like the land.",
     "La justicia no cae del cielo. La justicia la hacéis vosotros con vuestras manos. La paz se cultiva como la tierra."),
    ("A", "I will be a guardian of justice and a warrior of time. My legacy will be fertile.",
     "Seré guardián de la justicia y guerrero del tiempo. Mi legado será fértil."),
    ("C", "The universe is chaos. Vacuo teaches us the storm will come. We do not pray for it to stop, but to be strong enough to endure it.",
     "El universo es caos. Vacuo nos enseña que la tormenta llegará. No rezamos para que cese, sino para ser lo suficientemente fuertes para aguantarla."),
    ("V", "Endure the cold. Bear the weight. Be unbreakable.", "Resiste el frío. Aguanta el peso. Sé inquebrantable."),
    ("C", "We have passed through Light, Shadow, Time, Justice and the Void. We are whole. We are children of Aeterna.",
     "Hemos pasado por la Luz, la Sombra, el Tiempo, la Justicia y el Vacío. Somos completos. Somos hijos de Aeterna."),
    ("C", "You have the mind of Luminar, the strategy of Sundara, the heart of Atlas, the strength of Vacuo and the passion of Vitios.",
     "Tenéis la mente de Luminar. La estrategia de Sundara. El corazón de Atlas. La fuerza de Vacuo. Y la pasión de Vitios."),
    ("C", "Go and build your destiny.", "Id y construid vuestro destino."),
    ("A", "So it has been said, so it shall be done.", "Así se ha dicho, así se hará."),
]
MASS_FAITHFUL = ("I accept chaos and remain standing.", "Acepto el caos y permanezco de pie.")
for i, (who, en, es) in enumerate(MASS):
    if en:
        T[f"village.dungeonmanager.mass.{i}"] = (en, es)
T["village.dungeonmanager.mass.faithful"] = MASS_FAITHFUL

# ---------------------------------------------------------------- phase 34b2: tavern
DISHES = {
    "water": ("Water", "Agua", "Clears nausea", "Quita la náusea"),
    "beer": ("Beer", "Cerveza", "Strength I 1 min, brief nausea", "Fuerza I 1 min, náusea corta"),
    "mead": ("Mead", "Hidromiel", "Speed I 1 min", "Velocidad I 1 min"),
    "cider": ("Cider", "Sidra", "Haste I 1 min", "Prisa I 1 min"),
    "wine": ("Red wine", "Vino tinto", "Resistance I 2 min", "Resistencia I 2 min"),
    "spirits": ("Spirits", "Aguardiente", "Short Regeneration I, nausea 10 s", "Regeneración I corta, náusea 10 s"),
    "bread_cheese": ("Bread and cheese", "Pan con queso", "Hunger", "Hambre"),
    "porridge": ("Porridge with honey", "Gachas con miel", "Hunger, short Regeneration I", "Hambre, Regeneración I corta"),
    "onion_soup": ("Onion soup", "Sopa de cebolla", "Hunger, short Fire Resistance", "Hambre, Resistencia al fuego corta"),
    "legume_stew": ("Legume pottage", "Potaje de legumbres", "Very filling", "Mucha saciedad"),
    "meat_stew": ("Meat stew", "Guiso de carne", "Hunger + Saturation", "Hambre + Saturación"),
    "roast_leg": ("Roast leg", "Muslo asado", "Hunger + short Strength I", "Hambre + Fuerza I corta"),
    "meat_pie": ("Meat pie", "Pastel de carne", "Very filling", "Mucha saciedad"),
    "apple_tart": ("Apple tart", "Tarta de manzana", "Hunger + short Absorption I", "Hambre + Absorción I corta"),
}
for k, (en, es, den, des) in DISHES.items():
    T[f"village.dungeonmanager.dish.{k}"] = (en, es)
    T[f"village.dungeonmanager.dish.{k}.desc"] = (den, des)
add("village.dungeonmanager.tavern.", {
    "served": ("Enjoy your %s!", "¡Que aproveche tu %s!"),
    "refund": ("Your order could not be served: money refunded.", "No se pudo servir tu pedido: te devuelven el dinero."),
    "closed": ("The tavern is not serving right now.", "La taberna no está sirviendo ahora."),
    "wait": ("Wait for your orders first.", "Espera primero a tus pedidos."),
    "no_money": ("You don't have enough coins.", "No tienes monedas suficientes."),
    "ordered": ("Ordered: %s. It's on its way.", "Pedido: %s. Enseguida te lo traen."),
})
add("screen.dungeonmanager.tavern.", {
    "title": ("Tavern %s · Menu", "Taberna %s · Carta"),
    "hint": ("Click to order. You pay now and eat or drink it here.", "Clica para pedir. Pagas ahora y te lo tomas aquí."),
})

# ---------------------------------------------------------------- phase 34c: shop displays
add("block.dungeonmanager.shop_", {
    "mannequin": ("Shop Mannequin", "Maniquí de tienda"),
    "sword_rack": ("Sword Rack", "Espadero"),
    "wall_rack": ("Wall Weapon Rack", "Armero de pared"),
    "shelf": ("Food Shelf", "Estante de comida"),
    "bottle_rack": ("Bottle Rack", "Botellero"),
})
add("village.dungeonmanager.shop.", {
    "only_in_shop": ("Shop displays only go inside a shop zone of a village.", "Los expositores solo se ponen dentro de una zona de tienda de un pueblo."),
    "not_your_shop": ("That shop zone belongs to someone else.", "Esa zona de tienda es de otra persona."),
    "returned": ("The display's stock and coins went to your inventory.", "El stock y las monedas del expositor han ido a tu inventario."),
    "sold": ("Sold %s × %s for %s.", "Vendido %s × %s por %s."),
    "mail": ("You got back the contents of shop displays that were removed while you were away.", "Has recibido el contenido de expositores que se quitaron mientras no estabas."),
    "summary": ("While you were away your shops earned %s coins:", "Mientras no estabas, tus tiendas ganaron %s monedas:"),
    "busy": ("Someone else is managing this display.", "Otra persona está gestionando este expositor."),
    "saved": ("Saved.", "Guardado."),
    "has_stock": ("Take out the stock first.", "Saca primero el stock."),
    "no_item": ("Set an item first (hold it and press ✋).", "Pon antes un ítem (llévalo en la mano y pulsa ✋)."),
    "hold_item": ("Hold the item in your main hand.", "Lleva el ítem en la mano principal."),
    "not_accepted": ("This display does not take that item (or not in that slot).", "Este expositor no admite ese ítem (o no en ese hueco)."),
    "no_items": ("Nothing to move.", "No hay nada que mover."),
    "stock_added": ("Added %s to the stock.", "Añadidas %s ventas al stock."),
    "stock_taken": ("Took %s out of the stock.", "Sacadas %s ventas del stock."),
    "withdrawn": ("Coins withdrawn.", "Monedas retiradas."),
    "no_earnings": ("No coins to withdraw.", "No hay monedas que retirar."),
    "bad": ("Invalid action.", "Acción no válida."),
    "not_for_sale": ("Not for sale.", "No está a la venta."),
    "own": ("You cannot buy from your own display.", "No puedes comprar en tu propio expositor."),
    "sold_out": ("Sold out.", "Agotado."),
    "bought": ("Bought %s × %s.", "Comprado %s × %s."),
})
add("screen.dungeonmanager.shop.", {
    "owner": ("Owner: %s", "Dueño: %s"),
    "withdraw": ("Withdraw coins", "Retirar monedas"),
    "earnings": ("Earnings: %s", "Ganancias: %s"),
    "manage_hint": ("✋ item in hand · amount ✓ · price ✓ · add/take stock from your inventory",
                    "✋ ítem de la mano · cantidad ✓ · precio ✓ · meter/sacar stock del inventario"),
    "buy_hint": ("Pay with the coins you carry.", "Pagas con las monedas que lleves encima."),
    "buy": ("Buy", "Comprar"),
    "take": ("Take", "Sacar"),
    "add": ("Add", "Meter"),
    "empty": ("Empty", "Vacío"),
    "stock": ("%s in stock", "%s en stock"),
    "slot.head": ("Helmet", "Casco"),
    "slot.chest": ("Chestplate", "Peto"),
    "slot.legs": ("Leggings", "Grebas"),
    "slot.feet": ("Boots", "Botas"),
    "hint.no_reference": ("no reference price: NPCs won't buy it", "sin precio de referencia: los NPCs no lo compran"),
    "hint.cheap": ("cheap (ref. %s)", "barato (ref. %s)"),
    "hint.fair": ("fair (ref. %s)", "justo (ref. %s)"),
    "hint.dear": ("dear (ref. %s)", "caro (ref. %s)"),
    "hint.none": ("no NPC will buy it (ref. %s)", "ningún NPC lo comprará (ref. %s)"),
})

# ---------------------------------------------------------------- phase 34d: prices
add("village.dungeonmanager.category.", {
    "food": ("Food", "Comida"), "fine_food": ("Fine food", "Comida elaborada"), "wine": ("Wine", "Vino"),
    "fine_wine": ("Fine wine", "Vino bueno"), "potion": ("Potion", "Poción"), "fine_potion": ("Fine potion", "Poción buena"),
    "weapon": ("Weapon", "Arma"), "fine_weapon": ("Quality weapon", "Arma de calidad"), "armor": ("Armour", "Armadura"),
    "fine_armor": ("Quality armour", "Armadura de calidad"), "tool": ("Tool", "Herramienta"), "other": ("Other", "Otros"),
})
add("village.dungeonmanager.msg.", {
    "bad_item": ("Unknown item or category.", "Ítem o categoría desconocidos."),
    "exported": ("Prices exported to %s (world folder).", "Precios exportados a %s (carpeta del mundo)."),
    "imported": ("Imported %s prices.", "Importados %s precios."),
    "io_error": ("Could not read or write the prices file (dungeon_manager_prices.json in the world folder).",
                 "No se pudo leer o escribir el archivo de precios (dungeon_manager_prices.json en la carpeta del mundo)."),
})
add("screen.dungeonmanager.prices.", {
    "none": ("No items", "No hay ítems"),
    "search": ("Search…", "Buscar…"),
    "all_mods": ("All mods", "Todos los mods"),
    "tavern": ("Tavern", "Taberna"),
    "only_priced": ("Priced", "Con precio"),
    "export": ("Export", "Exportar"),
    "import": ("Import", "Importar"),
    "remove": ("No price", "Sin precio"),
    "price": ("Reference price (smallest coin)", "Precio de referencia (moneda pequeña)"),
    "category": ("Market category", "Categoría de mercado"),
    "help": ("Without a price NPCs never buy the item. Prices are provisional until the economy phase. Export/Import use dungeon_manager_prices.json in the world folder.",
             "Sin precio, los NPCs no compran el ítem. Los precios son provisionales hasta la fase de economía. Exportar/Importar usan dungeon_manager_prices.json en la carpeta del mundo."),
})

# ---------------------------------------------------------------- phase 34e: economy
add("screen.dungeonmanager.economy.", {
    "reset": ("Back to defaults", "Valores por defecto"),
    "provisional": ("PROVISIONAL values until the economy phase (35)", "Valores PROVISIONALES hasta la fase de economía (35)"),
    "today": ("Today in each village:", "Hoy en cada pueblo:"),
    "today_row": ("%s · day %s · spent %s/%s · exported %s · %s", "%s · día %s · gastado %s/%s · exportado %s · %s"),
})
ECO = {
    "daily_cap": ("Daily cap (coins)", "Techo diario (monedas)"),
    "trips_min": ("Trips/NPC/day min", "Salidas/NPC/día mín."),
    "trips_max": ("Trips/NPC/day max", "Salidas/NPC/día máx."),
    "market_day": ("Market day (0-6, -1 none)", "Día de mercado (0-6, -1 no)"),
    "market_multiplier": ("Market day × demand", "Día de mercado × demanda"),
    "export_price_factor": ("Export: max price/ref", "Exportar: precio/ref máx."),
    "export_limit": ("Export: units/day", "Exportar: unidades/día"),
    "saturation": ("Saturation per item", "Saturación por ítem"),
    "gear_level_factor": ("Price + per upgrade level", "Precio + por nivel de mejora"),
    "enchant_factor": ("Price + per enchant level", "Precio + por nivel de encantamiento"),
    "budget.peasant": ("Budget: peasant", "Presupuesto: campesino"),
    "budget.monk": ("Budget: monk", "Presupuesto: monje"),
    "budget.nun": ("Budget: nun", "Presupuesto: monja"),
    "budget.middle": ("Budget: middle class", "Presupuesto: clase media"),
    "budget.upper": ("Budget: upper class", "Presupuesto: clase alta"),
    "budget.adventurer": ("Budget: adventurer", "Presupuesto: aventurero"),
    "adventurer_level_factor": ("Adventurer × per level", "Aventurero × por nivel"),
    "adventurers_per_day": ("Adventurers/day (max)", "Aventureros/día (máx.)"),
}
for cat, (en, es) in {"food": ("food", "comida"), "fine_food": ("fine food", "comida elaborada"), "wine": ("wine", "vino"),
                      "fine_wine": ("fine wine", "vino bueno"), "potion": ("potion", "poción"), "fine_potion": ("fine potion", "poción buena"),
                      "weapon": ("weapon", "arma"), "fine_weapon": ("quality weapon", "arma de calidad"), "armor": ("armour", "armadura"),
                      "fine_armor": ("quality armour", "armadura de calidad"), "tool": ("tool", "herramienta"), "other": ("other", "otros")}.items():
    ECO["demand." + cat] = ("Demand/day: " + en, "Demanda/día: " + es)
for k, v in ECO.items():
    T["screen.dungeonmanager.economy.key." + k] = v


def write_counts():
    counts = {cat: len(lines) for cat, lines in PHRASES.items()}
    mass = "".join(who for who, _, _ in MASS)
    path = "src/main/resources/assets/dungeonmanager/npc/phrases.json"
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump({"phrases": counts, "mass": mass}, f, indent=2)
        f.write("\n")


def merge(file, idx):
    path = os.path.join(LANG, file)
    with open(path, encoding="utf-8") as f:
        data = json.load(f)
    for k, v in T.items():
        data[k] = v[idx]
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write("\n")


if __name__ == "__main__":
    merge("en_us.json", 0)
    merge("es_es.json", 1)
    write_counts()
    print(f"{len(T)} keys merged")
