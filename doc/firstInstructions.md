# Desarrollo de un mod de Minecraft Fabric 1.20.1: Dungeon Manager para Prominence II RPG 3.9.12

## 1. Contexto y objetivo del proyecto

Quiero desarrollar un mod para Minecraft Java Edition que permita crear, guardar y administrar dungeons dentro de un mundo, así como configurar puntos de aparición de entidades (spawns) mediante comandos y una interfaz gráfica.

El proyecto ya está abierto y configurado en mi IDE. Antes de realizar cambios, debes analizar el código y la configuración existentes para adaptar la implementación al entorno real.

### Entorno objetivo

* Minecraft Java Edition 1.20.1.
* Fabric Loader.
* Fabric API, en la versión compatible que utilice el proyecto y el modpack.
* Modpack objetivo: Prominence II RPG: Hasturian Era, versión 3.9.12.
* Entorno de ejecución principal: servidor dedicado de Minecraft con el modpack instalado.
* Proyecto existente: el código, las dependencias y la configuración de mi IDE deben inspeccionarse antes de modificar nada.

**La prioridad principal es crear un mod estable, compatible con el modpack y preparado para funcionar en multijugador.** La compatibilidad no debe darse por supuesta únicamente porque el mod utilice Minecraft 1.20.1 y Fabric.

No quiero que el mod interfiera con los sistemas existentes del modpack, altere mecánicas globales de Minecraft ni provoque errores en el arranque del servidor o en la conexión de los jugadores.

## 2. Requisito crítico: compatibilidad con Prominence II RPG 3.9.12

Antes de implementar funcionalidades, debes investigar el entorno real en el que se ejecutará el mod.

No debes asumir qué mods, bibliotecas, versiones o configuraciones están presentes. Debes comprobar los archivos disponibles del proyecto y del modpack, incluyendo los archivos del servidor cuando estén accesibles.

### Auditoría de compatibilidad

Analiza, como mínimo:

* La versión exacta de Minecraft, Fabric Loader, Fabric API y Java.
* Las dependencias declaradas en el proyecto y sus versiones.
* Los archivos de configuración de Gradle, Loom y los metadatos del mod.
* Los mods instalados en Prominence II RPG 3.9.12 y los que están presentes específicamente en el servidor.
* Las bibliotecas, los sistemas de generación de entidades y las API que podrían afectar al funcionamiento del mod.
* Los mods que alteren atributos, niveles, escalado, comportamiento, aparición o registro de entidades, cuando estén presentes.
* Los sistemas de permisos, protección de regiones y gestión del mundo que puedan ser relevantes.
* Los posibles conflictos de identificadores, mixins, eventos, registros, dependencias y puntos de entrada del mod.

No es necesario modificar sistemas existentes del modpack simplemente por detectar que están presentes. El objetivo es desarrollar el mod de manera que conviva correctamente con ellos.

### Reglas estrictas para evitar incompatibilidades

1. No modifiques ni sustituyas configuraciones del modpack si no es estrictamente necesario.
2. Evita sobrescribir comportamientos vanilla o de otros mods.
3. No alteres globalmente las reglas de generación, los atributos de las entidades, el sistema de combate ni la progresión RPG.
4. Evita introducir mixins. Utiliza primero las API públicas, los eventos y los puntos de extensión compatibles disponibles.
5. Si un mixin fuese imprescindible, justifica su necesidad y analiza sus posibles conflictos antes de utilizarlo.
6. No añadas dependencias externas salvo que exista una necesidad técnica clara y hayas comprobado su compatibilidad.
7. Utiliza un espacio de nombres propio para todos los identificadores, registros y recursos del mod.
8. No dependas directamente de clases internas de otros mods cuando exista una API pública adecuada.
9. No presupongas que las entidades de Minecraft vanilla son las únicas entidades disponibles. Deben poder seleccionarse entidades válidas registradas por otros mods.
10. No declares que la compatibilidad está garantizada si no has podido verificarla y probarla en el entorno correspondiente.

Si detectas alguna incompatibilidad potencial, debes identificarla, explicar el riesgo y proponer una solución antes de introducir cambios que puedan afectar al servidor.

Si no tienes acceso a los archivos reales del modpack, debes indicarlo expresamente y distinguir entre las comprobaciones realizadas y las que todavía están pendientes.

## 3. Arquitectura orientada al servidor dedicado

El mod debe funcionar correctamente en un servidor dedicado y no depender de que el mundo se ejecute en una partida individual.

La lógica principal debe ejecutarse en el servidor. El cliente solo debe intervenir en la interacción con la interfaz gráfica y en la comunicación necesaria para presentar y modificar los datos autorizados.

### Requisitos de arquitectura

* El servidor debe ser la autoridad sobre las dungeons, sus configuraciones y los puntos de aparición.
* La lógica de los spawns debe continuar funcionando aunque no haya jugadores mirando la región, salvo que se implemente deliberadamente una condición configurable de activación.
* La configuración debe conservarse al reiniciar el servidor.
* Las operaciones de modificación deben validarse en el servidor.
* No se debe confiar en los valores enviados por el cliente sin comprobarlos.
* Los comandos administrativos deben tener las restricciones de permisos adecuadas.
* Las conexiones y desconexiones de jugadores no deben provocar pérdida de datos ni errores de ejecución.

Se debe separar correctamente el código común del código específico del cliente. Ninguna clase que utilice exclusivamente API gráficas del cliente debe provocar errores de carga en un servidor dedicado.

### Compatibilidad con jugadores

Quiero minimizar los requisitos adicionales para los jugadores que se conecten al servidor.

Evalúa si la interfaz puede implementarse mediante mecanismos compatibles con clientes vanilla o si necesita un componente del lado del cliente.

Si una GUI personalizada requiere que todos los jugadores tengan instalado el mod, debes explicarlo y aislar las clases cliente para impedir que se carguen en el servidor.

En cualquier caso, los comandos deben permitir gestionar las funcionalidades esenciales sin depender de que la GUI esté disponible.

El objetivo de distribución debe quedar documentado: servidor Fabric con Prominence II 3.9.12 y, si resulta necesario, clientes que utilizan la misma versión del mod.

No presupongas que el mod podrá instalarse en un servidor exclusivamente vanilla, sin Fabric. Si esto fuera una limitación, indícala claramente.

## 4. Selección de regiones y creación de dungeons

Quiero poder seleccionar un área tridimensional del mundo de Minecraft y registrarla como una dungeon con un nombre.

### Selección mediante herramienta

Implementa una herramienta de selección propia, si es compatible con la arquitectura elegida.

La herramienta permitirá seleccionar dos bloques que representarán esquinas opuestas de una región rectangular:

* Primer clic: posición inicial.
* Segundo clic: posición final.
* La región incluirá todos los bloques comprendidos entre ambas posiciones, incluidos los extremos.

La selección debe guardarse de forma independiente para cada jugador cuando corresponda y validarse en el servidor.

Si la herramienta no fuese necesaria o existiera una solución más sencilla y fiable, justifica la decisión sin eliminar la posibilidad de utilizar coordenadas mediante comandos.

### Selección mediante comandos

Implementa comandos para definir las dos posiciones de selección, utilizando coordenadas y, cuando proceda, la posición actual del jugador.

Ejemplos conceptuales:

* `/dungeon pos1`
* `/dungeon pos2`
* `/dungeon pos1 <x> <y> <z>`
* `/dungeon pos2 <x> <y> <z>`

El registro de la región debe realizarse mediante un comando como:

`/dungeon create <nombre>`

El sistema debe almacenar los límites, la dimensión y la información necesaria para identificar de forma inequívoca la dungeon.

También deben existir comandos para:

* Consultar las dungeons registradas.
* Consultar la información de una dungeon concreta.
* Eliminar una dungeon.
* Consultar sus coordenadas y dimensión.
* Validar que las posiciones seleccionadas pertenecen a un contexto válido.

La sintaxis definitiva puede adaptarse a las convenciones de Brigadier y Fabric, siempre que sea coherente, fácil de utilizar y compatible con Minecraft 1.20.1.

La dungeon es una región lógica: registrarla no debe modificar los bloques del mundo ni alterar el terreno.

## 5. Sistema de spawns configurables

Cada dungeon debe admitir múltiples puntos de aparición de entidades independientes entre sí.

Cada spawn tendrá, como mínimo, las siguientes propiedades:

* Identificador único dentro de su dungeon.
* Tipo de entidad.
* Posición X, Y y Z.
* Dimensión correspondiente, coherente con la de la dungeon.
* Intervalo entre intentos de aparición.
* Cantidad de entidades que se intentará generar en cada ejecución.
* Estado de activación.
* Información temporal necesaria para gestionar su siguiente ejecución.

Debe ser posible crear, consultar, editar, activar, desactivar y eliminar cada spawn.

### Configuración de entidades

El tipo de entidad debe identificarse mediante un identificador de registro válido, por ejemplo, `minecraft:zombie`.

El sistema debe permitir las entidades registradas por otros mods, siempre que estén disponibles y sean compatibles con el mundo en ejecución.

No crees una lista cerrada de entidades vanilla.

Valida los identificadores mediante el registro de entidades correspondiente y gestiona correctamente los casos en los que una entidad no exista o un mod del que depende haya dejado de estar disponible.

### Gestión de temporización

El sistema debe utilizar los ticks del servidor o una abstracción equivalente adecuada para Minecraft 1.20.1.

Cada spawn debe mantener su propio intervalo y ejecutarse únicamente cuando corresponda. Evita crear tareas independientes innecesarias o realizar operaciones costosas en cada tick.

La lógica debe comprobar que:

* El spawn sigue existiendo y está activo.
* El mundo y la dimensión son correctos.
* Las coordenadas y el tipo de entidad son válidos.
* Las condiciones mínimas de aparición se cumplen.
* No se exceden los límites configurados por el propio sistema.

La cantidad configurada representa el número objetivo de intentos de aparición por ejecución, no una garantía de que todas las entidades vayan a generarse con independencia de las condiciones del juego.

Utiliza un mecanismo de creación e inserción de entidades compatible con Fabric 1.20.1. Respeta los requisitos de aparición de Minecraft y evita eludir innecesariamente los controles del juego o de otros mods.

No modifiques de forma global las tasas de aparición, los atributos, el nivel de las entidades ni los sistemas de escalado RPG de Prominence II.

El diseño debe permitir añadir más adelante condiciones de activación, límites de entidades, oleadas o requisitos de proximidad, pero estas funcionalidades no forman parte del alcance inicial.

## 6. Interfaz gráfica (GUI)

Quiero administrar las dungeons y sus spawns desde una interfaz gráfica dentro de Minecraft.

La GUI debe ser funcional, no simplemente visual.

### Pantalla principal

Debe mostrar una lista de las dungeons existentes y permitir seleccionar una para consultar sus datos.

Para la dungeon seleccionada, debe mostrar:

* Nombre.
* Dimensión.
* Coordenadas de los límites.
* Número de puntos de aparición registrados.

### Gestión de spawns

Debe incluir una lista de los spawns asociados a la dungeon seleccionada.

Al seleccionar uno, se deben mostrar controles para editar:

* Identificador.
* Tipo de entidad.
* Posición.
* Intervalo de aparición.
* Cantidad por ejecución.
* Estado activado o desactivado.

Debe ser posible crear nuevos spawns, guardar cambios y eliminar los existentes, con validaciones y confirmaciones cuando corresponda.

La interfaz debe proporcionar mensajes claros para errores de validación, registros inexistentes y operaciones que no puedan completarse.

### Integración cliente-servidor

La GUI debe leer los datos del servidor y enviar solicitudes de modificación mediante el mecanismo de comunicación adecuado para Fabric 1.20.1.

El servidor debe comprobar permisos, validar los valores y aplicar los cambios.

No permitas que la interfaz modifique directamente el estado interno del servidor ni que el cliente sea la única fuente de verdad.

Utiliza las API y los mecanismos disponibles en las versiones reales del proyecto. No copies implementaciones destinadas a versiones posteriores de Minecraft.

## 7. Persistencia de datos

Todos los datos deben persistir entre reinicios del servidor.

Elige un sistema de almacenamiento apropiado para Fabric 1.20.1, aprovechando las API disponibles y evitando introducir dependencias innecesarias.

Debe guardarse:

* Identificador y nombre de cada dungeon.
* Dimensión.
* Coordenadas de sus límites.
* Identificadores de los spawns.
* Tipos de entidad.
* Posiciones de aparición.
* Intervalos y cantidades configurados.
* Estado de activación.
* Cualquier dato temporal estrictamente necesario para la lógica de programación.

La carga y el guardado deben integrarse con el ciclo de vida del mundo o servidor.

Los datos deben validarse al cargarse para evitar que una configuración dañada provoque fallos.

Las modificaciones deben persistirse de forma fiable, sin escribir innecesariamente en disco en cada tick.

Considera cómo gestionar los datos si se elimina una dungeon, se cambia una configuración o deja de estar disponible un mod que proporciona alguna de las entidades registradas.

Los datos de las dungeons deben estar asociados a la instancia correcta del mundo y conservar la información de dimensión necesaria para evitar confusiones entre coordenadas coincidentes.

## 8. Compatibilidad operativa y aislamiento de funcionalidades

El mod debe modificar únicamente los elementos necesarios para ejecutar su propia funcionalidad.

No debe:

* Cambiar mecánicas globales de Minecraft.
* Sobrescribir sistemas generales de generación natural de mobs.
* Modificar los atributos o el escalado de las entidades creados por Prominence II.
* Sustituir la lógica de combate, progresión o misiones del modpack.
* Crear registros duplicados o sobrescribir identificadores de otros mods.
* Introducir cambios de mundo que no sean necesarios para las dungeons.
* Depender de API privadas o internas de otros mods sin una justificación clara.

Utiliza un identificador propio para el mod y aplica las convenciones de nombres de recursos de Minecraft.

Los comandos administrativos y las modificaciones de configuración deben respetar el modelo de permisos que exista en el proyecto. Si hay un sistema de permisos compatible instalado, evalúa su integración mediante su API pública; de lo contrario, utiliza los mecanismos apropiados disponibles sin introducir una dependencia obligatoria innecesaria.

La creación de una dungeon no debe conceder permisos adicionales, alterar regiones protegidas ni permitir modificar bloques ajenos.

## 9. Organización del código

Mantén una arquitectura modular, legible y extensible.

Separa las responsabilidades de:

* Gestión de dungeons.
* Selección de regiones.
* Gestión de spawns.
* Temporización y ejecución de apariciones.
* Persistencia.
* Comandos.
* GUI.
* Comunicación cliente-servidor.
* Validación y permisos.
* Integración con el ciclo de vida del servidor.

Los comandos y la GUI deben utilizar la misma capa de lógica para leer y modificar los datos. No debe haber sistemas duplicados que puedan acabar mostrando configuraciones diferentes.

Utiliza las convenciones de Fabric y Minecraft 1.20.1, respetando la estructura, las dependencias y las decisiones arquitectónicas existentes.

No introduzcas una abstracción compleja para resolver una funcionalidad que puede implementarse de forma sencilla y segura.

## 10. Proceso de desarrollo obligatorio

Trabaja por fases y no modifiques el proyecto a ciegas.

### Fase 1: inspección y análisis

Antes de programar, presenta un informe breve con:

* Estructura actual del proyecto.
* Configuración de Minecraft, Fabric, Java y Gradle.
* Dependencias disponibles.
* Punto de entrada del mod.
* Versiones y API que se utilizarán.
* Riesgos de compatibilidad identificados.
* Información del modpack que se haya podido comprobar.
* Propuesta de arquitectura para la primera implementación.

Si no tienes acceso a los archivos del servidor de Prominence II 3.9.12, indícalo y especifica qué aspectos siguen sin verificar.

### Fase 2: dungeons y persistencia

Implementa la selección de regiones, los comandos para registrar y consultar dungeons y el almacenamiento persistente.

Verifica que los datos sobreviven al reinicio del servidor.

### Fase 3: sistema de spawns

Implementa los puntos de aparición, su configuración, la temporización y las validaciones.

Comprueba que funcionan independientemente y que pueden utilizar entidades válidas registradas por otros mods.

### Fase 4: interfaz gráfica

Implementa la GUI y conecta todas sus acciones con el sistema real de gestión.

Verifica que los cambios se validan en el servidor y que el funcionamiento multijugador es correcto.

### Fase 5: auditoría y pruebas de integración

Compila y prueba el mod en el entorno disponible.

Debes distinguir entre una compilación correcta y una prueba de compatibilidad real: que el código compile no demuestra que no existan conflictos durante la ejecución.

## 11. Pruebas obligatorias antes de considerar terminado el mod

Realiza las siguientes pruebas siempre que dispongas del entorno necesario:

**Arranque y compatibilidad**

* Iniciar un servidor dedicado con Prominence II RPG 3.9.12 y el mod instalado.
* Comprobar que no hay errores de carga, clases cliente ausentes ni dependencias incompatibles.
* Revisar los registros de inicio en busca de advertencias o conflictos relevantes.
* Confirmar que el servidor funciona sin necesidad de abrir un mundo en un cliente.

**Funcionamiento multijugador**

* Conectar uno o más jugadores.
* Probar los permisos de los comandos.
* Crear una dungeon y configurar sus spawns.
* Abrir y utilizar la GUI desde los clientes que correspondan.
* Comprobar que las modificaciones se reflejan correctamente y que un cliente no autorizado no puede modificar la configuración.

**Funcionamiento del mundo**

* Probar los spawns con entidades vanilla.
* Probar entidades de otros mods instalados, cuando resulte posible.
* Confirmar que no se generan entidades en una dimensión incorrecta.
* Verificar los intervalos, las cantidades y la activación o desactivación.
* Reiniciar el servidor y comprobar que los datos se conservan.
* Revisar posibles errores cuando se elimina una dungeon o se utiliza un identificador de entidad inválido.

**Compatibilidad con el modpack**

* Comprobar que no se alteran los sistemas globales de aparición de mobs, progresión, atributos o escalado RPG.
* Revisar los posibles conflictos de integración identificados durante la auditoría.
* Probar, siempre que sea posible, tanto con el mod aislado como con la versión objetivo del modpack.

No declares superada una prueba que no se haya ejecutado realmente. Documenta las pruebas realizadas, sus resultados y las comprobaciones que queden pendientes.

## 12. Entrega final

Al terminar, proporciona:

1. Resumen de la arquitectura implementada.
2. Lista de los archivos creados y modificados.
3. Dependencias añadidas, si existen, y su justificación.
4. Lista completa de comandos.
5. Instrucciones para configurar las dungeons y los spawns mediante la GUI.
6. Ubicación y formato de los datos persistentes.
7. Instrucciones para instalar el mod en el servidor y en los clientes cuando corresponda.
8. Resultados de compilación y pruebas.
9. Informe de compatibilidad con Prominence II RPG 3.9.12, separando los aspectos comprobados de los que no se hayan podido verificar.
10. Posibles riesgos residuales y requisitos para futuras pruebas.

## 13. Alcance y prioridades

La primera versión debe incluir únicamente:

* Selección de regiones.
* Creación, consulta y eliminación de dungeons.
* Gestión de varios spawns por dungeon.
* Configuración del tipo de entidad, la posición, el intervalo, la cantidad y el estado.
* Ejecución real de los spawns.
* Interfaz gráfica funcional.
* Persistencia entre reinicios.
* Funcionamiento en servidor dedicado.
* Compatibilidad verificada, en la medida de lo posible, con Prominence II RPG 3.9.12.

No implementes todavía oleadas, jefes, recompensas, misiones ni sistemas completos de progresión.

**Prioridad absoluta:** entregar una base estable, modular y segura para un servidor dedicado con Prominence II RPG 3.9.12, minimizando las incompatibilidades y evitando modificar los sistemas existentes del modpack.

No añadas funcionalidades fuera de alcance por iniciativa propia. Si una decisión técnica puede comprometer la compatibilidad, analiza primero las alternativas y elige la solución menos invasiva que cumpla los requisitos.
