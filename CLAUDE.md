# CLAUDE.md — Parcial 4 Simulación: internación pediátrica en DESKit

Contexto de trabajo para este repositorio. **Regla principal: no inventar distribuciones, valores ni reglas.** Todo lo que no figure en los documentos fuente va a "Pendiente de definir". Lo que el equipo decida pasa a "Decisiones cerradas", con fecha y motivo.

---

## 1. Objetivo del proyecto

**Contexto académico** (Enunciado Parcial 4, UTN Santa Fe, Simulación, nov. 2026): elegir un sistema y desarrollarlo con el enfoque de Robinson. Hay que describirlo, armar el modelo conceptual y el de diseño, implementarlo **en DESKit y en SIMIO**, verificar ambas implementaciones, validar el modelo, diseñar y correr experimentos y sacar conclusiones. Se entrega un informe técnico junto con todos los archivos (modelos SIMIO y DESKit, planillas, datos). Entrega: 28/11/2026. Defensa oral: entre el 01/12 y el 04/12/2026.

**Sistema:** ingresos a internación de pacientes pediátricos en un sanatorio de la ciudad de Santa Fe. Hay tres sectores (Pediatría, Terapia Intensiva Pediátrica y Neonatología), una cola de espera (SEMET) y derivación externa al Hospital de Niños.

**Objetivo de estudio (MC, textual):** "Analizar cómo mejorar la utilización de las camas disponibles en los sectores de Pediatría, Terapia Intensiva Pediátrica y Neonatología, con el objetivo de atender a la mayor cantidad posible de pacientes dentro del sanatorio y reducir las derivaciones al Hospital de Niños."

**Este repo:** contiene la implementación DESKit. SIMIO se trabaja aparte. El diseño propuesto de la implementación (clases, mapeo de eventos, rutinas, contadores, `Parametros` y decisiones D1–D31) está en [docs/diseno-deskit.md](docs/diseno-deskit.md). Sus decisiones son propuestas hasta que el equipo las pase a "Decisiones cerradas". Las secciones del informe sobre la implementación y la verificación en DESKit están en [docs/informe-deskit.md](docs/informe-deskit.md); lo que falta figura ahí como [PENDIENTE].

### Documentos fuente

| Documento | Contenido |
|---|---|
| `Modelo_Conceptual_1.pdf` | Descripción del sistema, estructura (clases UML), dinámica (estados UML), objetivo, salidas, entradas, alcance, nivel de detalle y flujo del paciente |
| `Modelo_de_Diseno_1.pdf` | Fichas de entidad: Paciente, Cola SEMET, Pediatría, Neonatología, Terapia Intensiva y Hospital de Niños |
| `Pacientes_TP_internacion.pdf` | Base sintética de 321 episodios, criterios, capacidades, división ajuste/validación y referencia diaria NEO/TIP/PED |
| `Cinquini, Fumis, Mazzuferi, Moreno - Informe Parcial 4 Simulacion (1).pdf` | Borrador del informe: secciones 1, 2.a, 2.b, 2.c y descripción parcial de la implementación SIMIO |
| `Enunciado Parcial 4.pdf` | Consigna y fechas |
| `Ejemplo de Uso DESKit (1).pdf` | Diapositivas de la cátedra: Ejercicio 1 (servidor en la nube) resuelto paso a paso en DESKit |
| `Parcial 2 (1).pdf` | Apuntes de teoría: DES, MC, MD, DESKit, SIMIO y V&V |

---

## 2. Estructura del framework DESKit

### 2.1 Repositorio

```
DESKit/
├── configuracion.xml   ← se lee con ruta relativa "configuracion.xml": ejecutar desde la raíz
├── README.md
└── des/                ← motor genérico. NO MODIFICAR.
    ├── ProgramaPrincipal.java       main(): bucle do-while
    ├── ConfiguradorXML.java         lee el XML e instancia por reflexión
    ├── RelojDeSimulacion.java       valor (double)
    ├── ListaDeEventos.java          FEL: LinkedList<Evento>
    ├── RutinaDeInicializacion.java
    ├── RutinaDeTiempo.java
    ├── EstadoDelSistema.java        abstracta: punto de extensión <modelo>
    ├── Entity.java                  abstracta
    ├── Evento.java                  abstracta
    ├── ContadoresEstadisticos.java  abstracta: <contadores>
    ├── GeneradorDeReportes.java     abstracta: <reporte>
    └── LibreriaDeRutinas.java       abstracta y vacía: <libreria>
```

No hay herramienta de build (Maven o Gradle) ni `module-info`. Todavía no existen paquetes del modelo.

### 2.2 Ciclo de simulación (lo que hace el motor)

1. `crearComponentesDependientes()`: `ConfiguradorXML.cargarConfiguracion("configuracion.xml")` instancia, con el constructor sin argumentos, el modelo, los contadores, el reporte y la librería. Después invoca por reflexión el método `<metodoTiempo>` de la librería y crea el evento inicial con `new ClaseEvento(double)`. Por último lee la condición de fin.
2. `RutinaDeInicializacion.run(...)`: `reloj.inicializar()` (lo pone en 0), luego `modelo.inicializar()`, `contadores.inicializar()` y `eventos.inicializar()` (crea la lista y agrega el evento inicial).
3. Bucle `do { ... } while (!terminoLaSimulacion(reloj, contadores))`:
   - `RutinaDeTiempo.run(eventos, reloj)`: `obtenerMasInminente()` saca el evento con menor `tiempoQueFaltaParaQueOcurra` y descuenta ese salto a todos los demás (`refreshTiempo`). Después `reloj.actualizar(salto)` suma el salto y `setTiempoDeOcurrencia(reloj.getValor())`.
   - `evento.rutinaDeEvento(modelo, contadores, eventos, libreria)`: se ejecuta la subclase concreta por polimorfismo.
4. `reporte.run(contadores)`.

### 2.3 Puntos de extensión

| Clase base | Qué exige | Uso en el modelo |
|---|---|---|
| `EstadoDelSistema` | `inicializar()` | Crear las entidades permanentes y registrarlas con `agregarEntidad()`. También ofrece `removerEntidad()` y `getEntidades()` |
| `Entity` | constructor `(String id)` o `(String id, String lifecyclePhase)` y `showState()` | Una subclase por entidad del MD |
| `Evento` | constructor `(double saltoDeTiempo)` y `rutinaDeEvento(modelo, contadores, eventos, libreria)` | Una subclase por evento primario |
| `ContadoresEstadisticos` | `inicializar()` | Acumuladores de las salidas. Si `<tipo>` es cantidad, debe tener el método que figura en `<metodoContador>` y que devuelve un `Number` |
| `GeneradorDeReportes` | `run(ContadoresEstadisticos)` | Calcular e imprimir las salidas |
| `LibreriaDeRutinas` | nada (está vacía) | Métodos públicos sin parámetros que devuelven `Number`, para tiempos y valores aleatorios |

### 2.4 `configuracion.xml`

```xml
<simulacion>
  <modelo>FQN de la subclase de EstadoDelSistema</modelo>
  <contadores>FQN de la subclase de ContadoresEstadisticos</contadores>
  <reporte>FQN de la subclase de GeneradorDeReportes</reporte>
  <libreria>FQN de la subclase de LibreriaDeRutinas</libreria>
  <eventoInicial>
    <clase>FQN del evento inicial (necesita un constructor (double))</clase>
    <metodoTiempo>método de la librería que devuelve el salto inicial</metodoTiempo>
  </eventoInicial>
  <condicionFin>
    <tipo>tiempo | cantidad</tipo>
    <valor>número</valor>
    <metodoContador>método de los contadores (vacío si el tipo es tiempo)</metodoContador>
  </condicionFin>
</simulacion>
```

Hoy el archivo solo tiene comentarios de ejemplo, así que no corre hasta que se complete.

### 2.5 Detalles del motor que condicionan la implementación

- **La FEL guarda tiempos relativos.** Un evento nuevo se crea con el salto desde "ahora" (`new EventoX(duracion)`), no con la hora absoluta.
- **Empates:** la búsqueda usa `<` estricto, así que a igual tiempo restante sale el evento que se agregó primero. Un evento con salto 0 se ejecuta en el mismo instante.
- **`rutinaDeEvento` no recibe el reloj.** La hora actual se obtiene con `this.getTiempoDeOcurrencia()`. Es el valor que se usa para marcar tiempos de arribo, inicio de espera, etc.
- **`reporte.run` solo recibe los contadores.** No tiene el reloj ni la hora del último evento. Cualquier estadística ponderada en el tiempo tiene que guardar en los contadores lo que necesite para cerrarse.
- **La condición de fin se evalúa después de ejecutar el evento.** Con fin por tiempo, el evento que lleva el reloj a un valor ≥ `valorFin` igual se ejecuta y queda contado.
- **Lista vacía:** si la FEL queda vacía, `obtenerMasInminente()` devuelve `null` y `RutinaDeTiempo` lanza una excepción. La cadena de arribos debe mantenerla con eventos.
- **No hay generador de aleatorios ni manejo de semilla.** La librería está vacía y se instancia por reflexión sin argumentos. `ProgramaPrincipal` hace una sola corrida y no se puede modificar.
- **Los textos del XML no se recortan:** no dejar espacios ni saltos de línea dentro de las etiquetas. Además `Class.forName` distingue mayúsculas y minúsculas; el README dice lo contrario, pero manda el código.
- Las diapositivas usan `modeloActual.mostrarEstadoEntidades()`, pero ese método **no existe** en esta versión de `EstadoDelSistema`. Solo están `getEntidades()` y `Entity.showState()`.
- El tiempo acumula restas de `double`, así que puede haber pequeños errores de redondeo.

### 2.6 Convenciones de la cátedra (diapositivas y apuntes)

- Solo los **eventos primarios** se implementan como subclases de `Evento`. Los secundarios no van a la FEL: se ejecutan dentro de la rutina del primario que los habilita.
- En `rutinaDeEvento` se castean `modelo`, `contadores` y `libreria` a sus clases concretas.
- Una rutina de evento hace tres cosas: actualiza el estado, actualiza los contadores y genera eventos futuros (con la librería) que agrega a la lista.
- Toda rutina de arribo de una entidad transitoria programa el arribo siguiente de su misma clase.
- Si dos eventos primarios son equivalentes, la rutina se escribe una sola vez, normalmente en la entidad permanente.
- Los contadores estadísticos no aparecen en el MD. Lo que no está en los contadores no se puede reportar.
- Hay que distinguir el origen de cada decisión: diseño del modelo, análisis del enunciado o implementación.
- Paquetes del ejemplo, con nombres ilustrativos: `<ejercicio>.estadodelsistema`, `<ejercicio>.componentespropios` y `<ejercicio>.eventos`.
- Técnicas de verificación en DESKit: walkthrough de código, debugger con breakpoints, trazas por consola (la FEL se puede inspeccionar), modelos determinísticos (librería con constantes), casos simplificados, test de continuidad y de degeneración, e independencia de semilla.

---

## 3. Modelo Conceptual (tal como figura)

### 3.1 Estructura (diagrama de clases del MC)

- Pediatría, Terapia Intensiva Pediátrica y Neonatología heredan de **Sector**.
- Sector `1` *posee* `1..*` Cama. **Incubadora** hereda de Cama.
- Paciente `0..1` *ocupa* `0..1` Cama.
- Paciente `0..*` *es derivado a* `0..1` Hospital de Niños.
- Paciente `0..*` *se encuentra en* `1` Cola SEMET (composición).
- Cama `1..*` *atiende* `1` Cola SEMET.

### 3.2 Suposiciones

1. Siempre habrá lugar en el Hospital de Niños para derivación.
2. El nivel de gravedad no empeora ni cambia a lo largo de los días.
3. La cola de espera del SEMET no tiene limitaciones de tamaño.
4. Si llegan dos pacientes de igual nivel de gravedad, la cola los atiende por FIFO.

Agregadas en el informe (sección 2.c): ningún paciente abandona la cola, la derivación es inmediata, la preparación de la cama después del egreso es despreciable y el origen es solo descriptivo ("no cambia cómo se trata al paciente").

### 3.3 Dinámica (diagramas de estado del MC)

- **Sector:** Con camas libres ⇄ Completo. Pasa a Completo cuando un paciente ocupa la última cama. Desde Completo, un alta o traslado libera una cama: si hay pacientes del sector en la Cola SEMET, la cama se les asigna y sigue Completo; si no hay, vuelve a Con camas libres.
- **Paciente:** Ingresando → Internado (hay cama libre en su sector) | En espera en Cola SEMET (sin cama y gravedad 1 a 4) | Saliendo (sin cama y gravedad 5: derivación al HN). En espera → Internado cuando se libera una cama de su sector y es el de mayor prioridad. Internado → Saliendo por fin del tiempo de internación (alta médica), o por traslado si es gravedad 1 y hay pacientes de gravedad 2 a 4 esperando.
- **Cola SEMET:** Vacía → ConPacientes (llega un paciente sin cama, de gravedad 1 a 4). ConPacientes → ConPacientes (llega otro y se ordena por gravedad, o se libera una cama y sale el de mayor prioridad). ConPacientes → Vacía (se libera una cama y sale el último).

### 3.4 Flujo del paciente (MC, pág. 8)

Ingresar al sistema (registrar arribo, origen, sector requerido y gravedad) → ¿hay cama libre en el sector requerido?
- **Sí:** ocupa una cama del sector.
- **No:** ¿gravedad = 5? Si es así, se deriva al Hospital de Niños y sale. Si no, ingresa a la Cola SEMET (ordenada por gravedad, FIFO a igual gravedad) y espera hasta que se libere una cama de su sector y sea el de mayor prioridad; entonces sale de la cola y ocupa la cama.
- Después permanece internado → ¿gravedad = 1 y hay pacientes de gravedad 2 a 4 esperando por su sector? Si es así, se lo traslada fuera de los sectores modelados. Si no, recibe el alta médica al cumplir el tiempo de internación. En los dos casos se libera la cama.

### 3.5 Salidas

| # | Salida | Componente |
|---|---|---|
| 1 | Cantidad total de pacientes internados en Pediatría | Pediatría |
| 2 | Cantidad total de pacientes internados en Terapia Intensiva Pediátrica | Terapia Intensiva Pediátrica |
| 3 | Cantidad total de pacientes internados en Neonatología | Neonatología |
| 4 | Cantidad de pacientes derivados al Hospital de Niños | Hospital de Niños |
| 5 | Cantidad de pacientes que esperaron en el SEMET | Cola SEMET |
| 6 | Tiempo promedio de espera de pacientes en el SEMET | Paciente |
| 7 | Porcentaje de pacientes que consiguen cama sin espera | Paciente |
| 8 | Porcentaje de utilización de camas en Pediatría | Pediatría |
| 9 | Porcentaje de utilización de camas en Terapia Intensiva Pediátrica | Terapia Intensiva Pediátrica |
| 10 | Porcentaje de utilización de camas en Neonatología | Neonatología |
| 11 | Longitud promedio de la cola | Cola SEMET |

### 3.6 Entradas

| Entrada | Tipo |
|---|---|
| Tiempo entre arribos de pacientes | Parámetro |
| Cantidad de camas en el sector de Pediatría | Factor experimental |
| Cantidad de camas en el sector de Terapia Intensiva Pediátrica | Factor experimental |
| Cantidad de camas en el sector de Neonatología | Factor experimental |
| Probabilidad de que un paciente tenga un nivel de gravedad del 1 al 5 | Parámetro |

### 3.7 Alcance

| Componente | Decisión | Argumento |
|---|---|---|
| Pediatría | Incluir | Salida (salidas 1 y 8) |
| Terapia Intensiva Pediátrica | Incluir | Salida (salidas 2 y 9) |
| Neonatología | Incluir | Salida (salidas 3 y 10) |
| Hospital de Niños | Incluir | Salida (salida 4) |
| Cola SEMET | Incluir | Salida (salidas 5 y 11) |
| Cama | **Excluir** | Simplificación |
| Paciente | Incluir | Salida (salidas 6 y 7) |

### 3.8 Nivel de detalle

| Componente | Propiedad | Decisión | Argumento |
|---|---|---|---|
| Cada sector (PED, NEO, TIP) | Cantidad de camas | Incluir | Dato de entrada |
| | Cantidad total de pacientes | Incluir | Cálculo de salida |
| | Tiempo de camas libres | **Excluir** | Cálculo de salida |
| | Cantidad promedio de camas ocupadas | Incluir | Cálculo de salida (% de utilización) |
| Hospital de Niños | Cantidad de pacientes derivados | Incluir | Cálculo de salida |
| Cola SEMET | Cantidad de pacientes | Incluir | Cálculo de salida (salidas 5 y 11) |
| | Pacientes en cola | Incluir | Simplificación: estructura ordenada por gravedad, FIFO a igual gravedad |
| Paciente | Origen | Incluir | Dato de entrada: "determina el tiempo entre arribos según venga de guardia, consultorio o derivación" |
| | Gravedad | Incluir | Dato de entrada: prioridad en la cola, derivación (5) y traslado (1) |
| | Identificador | Incluir | Simplificación |
| | Tiempo entre arribos según origen | Incluir | Dato de entrada |
| | Sector al que se dirige | Incluir | Dato de entrada: "las camas no se comparten entre sectores" |
| | Tipo de egreso | Incluir | Cálculo de salida (alta, derivación o traslado) |
| | Tiempo de espera en SEMET | Incluir | Cálculo de salida (salidas 6 y 7) |

---

## 4. Modelo de Diseño (tal como figura)

### 4.1 Entidades

**Paciente** (transitoria)
- Atributos: Tiempo de arribo (Float), Tiempo de inicio de espera (Float), id (Integer), origen (Integer), gravedad (Integer), sector al que se dirige (Integer), tipo de egreso (String), Tiempo de fin de espera (Float).
- Actividades: *Entrar al sistema* (Inicio entrada al sistema → Fin entrada al sistema) y *Estar internado en cama* (inicio de internación → Fin de internación).
- Demoras: *Esperar en cola* (Inicio de espera → inicio de internación).
- Funciones: ninguna.

**Cola SEMET** (permanente)
- Atributos: Pacientes en Cola, una estructura ordenada según la gravedad del paciente.
- Actividades: *Encolar* (Incorporar un Paciente → Finalizar la Incorporación de un Paciente) y *Desencolar* (Remueve un Paciente → Finaliza la Remoción de un Paciente).
- Demoras: *Esperar* (Inicio de Espera → Fin de Espera).
- Funciones: Cantidad de Paciente (Integer): tamaño de Pacientes en Cola.

**Pediatría / Neonatología / Terapia Intensiva** (permanentes, con fichas idénticas)
- Atributos (Entero): Cantidad de camas, Cantidad de camas disponibles, Cantidad de camas ocupadas, Cantidad de pacientes internados. Hay además dos filas Float sin nombre.
- Actividades: *Ingresar paciente* (Comienza ingreso → Finaliza ingreso), *Dar alta paciente* (Comienza egreso paciente → Finaliza egreso paciente), *Trasladar paciente* (Comienza traslado → Finaliza traslado) y *Derivar al Hospital de Niños* (Comienza derivación → Finaliza derivación).
- Demoras: ninguna.
- Funciones: Porcentaje de utilización de cama (Float) = cantidad de camas ocupadas / cantidad de camas × 100.

**Hospital de Niños** (permanente)
- Atributos: Cantidad de pacientes recibidos (Entero).
- Actividades: *Recibir paciente* (Inicio de recepción → Finaliza la recepción).
- Demoras: *Esperar paciente* (Inicio de espera → Inicio de recepción).
- Funciones: Cantidad de pacientes derivados (Entero) = pacientes recibidos al final de la simulación.

**Codificación de estados** (tabla lateral de la hoja Paciente del MD; coincide con las variables del informe SIMIO):

| Estado | Significado |
|---|---|
| IdPaciente | Número correlativo del paciente. También resuelve empates por llegada |
| Origen | 1 = guardia; 2 = consultorio; 3 = derivación externa |
| Sector | 1 = Pediatría; 2 = TIP; 3 = Neonatología |
| Gravedad | Nivel de 1 a 5 |
| Destino | 1 = PED; 2 = TIP; 3 = NEO; 4 = SEMET; 5 = Hospital |
| TieneCama | 0 = todavía no tiene cama; 1 = cama asignada |
| EnEspera | 0 = no está esperando; 1 = espera una cama en SEMET |
| TipoEgreso | 0 = sigue en el sistema; 1 = alta; 2 = traslado; 3 = derivación al hospital |
| AutorizaTraslado | 1 = tiene autorización para trasladarse; 0 = no. *No se modela: SIMIO no lo usa (D14, §6)* |

### 4.2 Eventos primarios

| Entidad | Evento | Cierra | Observación del MD | ¿Rutina en el MD? |
|---|---|---|---|---|
| Paciente | Inicio entrada al sistema | (inicia *Entrar al sistema*) | No depende del estado de otras entidades | No |
| Paciente | Fin entrada al sistema | *Entrar al sistema* | Ídem | No |
| Paciente | Fin de internación | *Estar internado en cama* | Ídem | No |
| Cola SEMET | Finalizar la Incorporación de un Paciente | *Encolar* | Se da cuando el paciente queda ubicado en la posición que le corresponde según su gravedad | **Sí** (§4.4) |
| Cola SEMET | Finaliza la Remoción de un Paciente | *Desencolar* | Fin de actividad | **Sí** (§4.4) |
| Sectores | Finaliza ingreso paciente | *Ingresar paciente* | No depende de nada | Nombrada, sin diagrama |
| Sectores | Finaliza egreso paciente | *Dar alta paciente* | No depende de nada | No |
| Sectores | Finaliza traslado paciente | *Trasladar paciente* | No depende de nada | No |
| Sectores | Finalizar derivación | *Derivar al HN* | No depende de nada | No |
| Hospital de Niños | Finaliza la recepción | *Recibir paciente* | No depende de ninguna entidad y es fin de actividad | **Sí** (§4.4) |

### 4.3 Eventos secundarios

| Entidad | Evento | Condición según el MD |
|---|---|---|
| Paciente | inicio de internación | Solo cuando hay camas disponibles en el sector correspondiente |
| Paciente | inicio de espera | Solo cuando no hay camas disponibles en el sector correspondiente |
| Cola SEMET | Incorporar un Paciente | Cuando llega un paciente de gravedad 1 a 4 y no hay cama libre |
| Cola SEMET | Remueve un Paciente | Únicamente cuando se libera una cama del sector que requiere el paciente |
| Cola SEMET | Inicio de Espera | Cuando finaliza una incorporación o una remoción |
| Cola SEMET | Fin de Espera | Cuando hay que incorporar o remover un paciente |
| Sectores | Comienza ingreso paciente | Depende de que haya camas disponibles |
| Sectores | Comienza egreso paciente | Depende de que el paciente haya cumplido su tiempo de internación |
| Sectores | Comienza traslado paciente | Depende de que el paciente sea de gravedad 1 y haya otro más grave esperando una cama |
| Sectores | Comienza derivación | Depende de que no haya camas y el paciente sea de gravedad 5 |
| Hospital de Niños | Inicio de recepción | Sector sin camas libres y paciente de gravedad 5; es fin de demora |
| Hospital de Niños | Inicio de espera | Cuando termina una recepción (el HN siempre tiene lugar) |

El MD **no declara equivalencias** entre eventos.

### 4.4 Rutinas de evento definidas en el MD

**Cola SEMET: Finalizar la Incorporación de un Paciente**
1. Tiempo de inicio de espera del Paciente = t.
2. Agregar al Paciente a Pacientes en Cola según su gravedad (de mayor a menor; a igual gravedad, por orden de llegada).
3. ¿Gravedad del Paciente entre 2 y 4 y hay un paciente de gravedad 1 internado en su sector? Si es así, trasladar al paciente de gravedad 1, liberar su cama y programar "Finaliza la Remoción de un Paciente" en t.

**Cola SEMET: Finaliza la Remoción de un Paciente**
1. Buscar en Pacientes en Cola al de mayor gravedad que requiere el sector de la cama liberada (a igual gravedad, el que llegó primero).
2. Quitarlo de Pacientes en Cola.
3. Tiempo de espera = t − Tiempo de inicio de espera.
4. Tiempo de inicio de internación = t.
5. Paciente internado = SELF para la cama liberada.
6. Setear t1 con los días de internación que corresponden a la gravedad del Paciente.
7. Programar "Fin de internación" en t + t1.

**Hospital de Niños: Finaliza la recepción**
1. Cantidad de pacientes recibidos = Cantidad de pacientes recibidos + 1.
2. Registrar en el Paciente Tipo de egreso = "Derivado".
3. El Paciente sale del sistema.
4. Inicio espera derivación (el Hospital de Niños queda disponible).

---

## 5. Parámetros y datos disponibles

Vienen de `Pacientes_TP_internacion.pdf` (hoja "Criterios de la base"). Son **datos y supuestos de la base sintética, no distribuciones ajustadas.**

| Dato | Valor | Origen declarado |
|---|---|---|
| Camas de Pediatría | 12 | Estimado ("capacidad propuesta en la base anterior") |
| Camas de Terapia Intensiva | 4 | Real (camas habilitadas del reporte del sanatorio) |
| Camas de Neonatología | 10 | Real |
| Puestos de atención SEMET | 2 | Estimado ("supuesto anterior: dos atenciones simultáneas") |
| Cola del SEMET | Sin límite | MC |
| Orden de la cola | Gravedad descendente, FIFO a igual gravedad | MC |
| Gravedad 5 sin cama | Hospital de Niños | MC |
| Días de internación por gravedad | 1 → 1, 2 → 5, 3 → 10, 4 → 20, 5 → 30 | Supuesto ("editable") |
| Pacientes por gravedad en la base (321) | 82 / 103 / 68 / 47 / 21 (25,5% / 32,1% / 21,2% / 14,6% / 6,5%) | Base sintética completa |
| Pesos iniciales de generación de la gravedad | 30 / 30 / 20 / 15 / 5% | Generación de la base (semilla 20261124) |
| Pesos de generación del origen | 70 / 20 / 10% (guardia / consultorio / derivación) | Generación de la base |
| Horarios estimados | Guardia y derivaciones: todo el día; consultorios: 08:00–18:00 | Estimado |
| Set de ajuste | 01/07–30/09/2026 (92 días, 242 pacientes) | División cronológica 75/25 |
| Set de validación | 01/10–30/10/2026 (30 días, 79 pacientes) | Ídem; "la validación empírica usa los agregados reales de octubre" |
| Ocupación inicial | "No se agregaron pacientes previos al 01/07. Ese estado y sus tiempos restantes se definen aparte" | — |

Otras notas de la base:
- Los conteos diarios de NEO y TIP son reales. En PED la cantidad de ingresos es estimada.
- Origen, hora, gravedad y egreso de cada paciente son estimados.
- Tomar los ingresos como llegadas es una aproximación, porque el reporte no contiene solicitudes ni esperas previas.
- Los atributos se regeneraron hasta que las estadías no superaran 12/4/10 camas.
- La "Referencia diaria" trae, por día, ingresos, egresos, camas y ocupación real de NEO y TIP, e ingresos estimados de PED. El 01/07 la ocupación real era NEO 10,0% y TIP 85,4%.

### Referencia: implementación SIMIO (según el informe)

- Hay tres Source (guardia, consultorio, derivación), un Server `admision` con tiempo 0, Servers `semet`, `pediatria`, `terapiaIntensiva` y `neonatologia`, y Sinks `derivacionHospital`, `dardeAlta` y `trasladoTipo1`.
- `arriboPacienteGeneral` asigna id, tiempo de arribo, sector, gravedad y días de internación. Después `evaluarAdmision` decide el destino (1–5) según las camas libres y la gravedad.
- En los sectores, el tiempo de proceso es el tiempo de internación **en horas**.
- La descripción del informe está incompleta: la lógica de egreso y traslado (`revisarCamas`, `egresoListo`) no está terminada en el texto.

---

## 6. Decisiones cerradas

<!-- Formato sugerido: - AAAA-MM-DD — Decisión — Motivo / fuente — Tipo (diseño del modelo | análisis del enunciado | implementación) -->

- 2026-11-28 — **D18:** el SEMET se modela solo como cola, sin puestos de atención. No se usan los "2 puestos de atención SEMET" de la base de datos. — Confirmado con la implementación SIMIO; el MC trata al SEMET como una cola. — Diseño del modelo.
- 2026-11-28 — **D30:** % de pacientes que consiguen cama sin espera = ingresos directos a cama / todas las llegadas × 100. El denominador incluye a los derivados al Hospital de Niños. — Confirmado con la implementación SIMIO. — Análisis del enunciado.
- 2026-11-28 — **D19:** estado inicial vacío, sin pacientes internados ni en cola en t = 0. — Confirmado con la implementación SIMIO; la base no tiene pacientes anteriores al 01/07. — Análisis del enunciado.
- 2026-11-28 — **Horizonte:** 365 días (`Parametros.HORIZONTE_DIAS`). — Confirmado con la implementación SIMIO. — Implementación.
- 2026-11-28 — **Calentamiento:** 0 días (`Parametros.CALENTAMIENTO_DIAS`). — Confirmado con la implementación SIMIO. — Implementación.
- 2026-11-28 — **D14 y D15: regla de revisión de camas.** Un procedimiento `revisarCamas(sector)` se ejecuta después de cada alta, de cada ingreso a cama y de cada incorporación a la Cola SEMET, y repite la revisión después de cada acción:
  - si hay cama libre y pacientes del sector en la cola, remueve al de mayor gravedad (a igual gravedad, al de menor orden de llegada) y lo interna;
  - si no hay camas libres y hay pacientes de gravedad 2 a 4 del sector esperando, traslada al internado de gravedad 1 con menor orden de llegada.

  No hay autorización de traslado: se eliminaron `AutorizaTraslado` y `P_AUTORIZA_TRASLADO`. Esta regla reemplaza la evaluación del traslado dentro de "Finalizar la Incorporación" del MD y define que la remoción tras un alta la dispara la revisión. — Fuente: implementación SIMIO (proceso `revisarCamas`). — Diseño del modelo.
- 2026-11-28 — **D3:** cada Sector guarda la lista de sus pacientes internados, en orden de ingreso, en reemplazo de la Cama excluida del alcance. — Motivo: la rutina de remoción usa "la cama liberada" y la regla de traslado necesita encontrar al internado de gravedad 1 con menor orden; ningún atributo del MD lo permite. Hay que agregar el atributo "Pacientes internados" a las fichas de los sectores. — Diseño del modelo.
- 2026-11-28 — **D7b:** Entrar al sistema, Ingresar paciente, Encolar y Desencolar duran 0. Su evento primario de fin ocurre en el mismo instante y se resuelve dentro de la rutina que las inicia. — Motivo: ningún documento les asigna duración. Con duración 0 no hay un salto que agendar en la FEL, igual que en los ejemplos de la cátedra (Ejercicio 1 y Kiosco), donde esos eventos no son clases. — Diseño del modelo.
- 2026-11-28 — **Equivalencias D-EQ1 a D-EQ5:** — Motivo: en cada par, un mismo hecho físico se ve desde dos entidades distintas y los dos eventos son del mismo tipo. Cuando son primarios, la rutina se escribe una sola vez, en la entidad permanente. Hay que declararlas en las dos fichas del MD. — Diseño del modelo.
  - D-EQ1: Paciente · Fin de internación (EP) ≡ Sector · Finaliza egreso paciente (EP).
  - D-EQ2: Sector · Finalizar derivación (EP) ≡ HN · Finaliza la recepción (EP).
  - D-EQ3: Sector · Comienza derivación (ES) ≡ HN · Inicio de recepción (ES).
  - D-EQ4: Paciente · inicio de internación (ES) ≡ Sector · Comienza ingreso paciente (ES).
  - D-EQ5: Paciente · inicio de espera (ES) ≡ Cola · Incorporar un Paciente (ES).
- 2026-11-28 — **D28:** "Pacientes que esperaron en el SEMET" = pacientes que entraron a la Cola SEMET dentro de la ventana. Incluye a los que salen en el mismo instante por un traslado (espera 0) y a los que siguen esperando al final. Se cuenta al incorporarlos, antes de la revisión de camas. — Motivo: coincide con SIMIO según el informe (sección d, caso 2): al ingresar al server `semet` se pone `pasoPorSEMET` en 1 y "se aumenta en 1 la cola SEMET y la cantidad de pacientes que pasaron por SEMET"; después se llama a `activarRevision`. Se verificó contra la descripción del informe, porque los archivos del `.spfx` están cifrados y no se pueden leer. — Análisis del enunciado.
- 2026-11-28 — **D29:** tiempo promedio de espera en el SEMET = suma de las esperas de los pacientes que salieron de la Cola SEMET dentro de la ventana / cantidad de esos pacientes. La espera se registra al salir de la cola e incluye a los que salen con espera 0 por un traslado. Los que siguen esperando al final no entran en el promedio. — Motivo: en los resultados de SIMIO, `salidaPromedioEspera` = 277,62 h coincide con el HoldingTime promedio del server `semet`, que se calcula sobre las entidades que salieron del server, igual que en DESKit. — Análisis del enunciado.
- 2026-11-29 — **Datos de entrada: tiempo entre arribos, sector, gravedad y días de internación (D16 y D17).** Se usan tal como figuran en el informe del grupo: ajuste con el 75 % de los pacientes y sin corrección de medias. El 25 % restante (82 pacientes) queda para la validación (§6, criterio 75/25, y §7.4).
  - Tiempo entre arribos: exponencial por origen, con medias de 23,35 h (guardia), 42,94 h (consultorio) y 49,88 h (derivación). En DESKit se usan en días (÷ 24): 0,97292, 1,78917 y 2,07833 días.
  - `P_SECTOR` = {0,7016; 0,1976; 0,1008} (PED, TIP, NEO).
  - `P_GRAVEDAD` = {0,1855; 0,2863; 0,2500; 0,0847; 0,1935} (niveles 1 a 5).
  - `DIAS_POR_GRAVEDAD` = {1, 5, 10, 20, 30} días, es decir 24/120/240/480/720 h. No cambia: es un supuesto del grupo y coincide con la hoja Criterios de la base (§5). Tampoco cambian las camas, el horizonte de 365 días ni las 30 réplicas.

  Las dos distribuciones discretas suman exactamente 1,0000, así que no se ajustó ningún valor. Siguen siendo vectores únicos: el sector no depende del origen, la gravedad es global y los días dependen solo de la gravedad y son determinísticos.

  Con estas medias, la tasa total de arribos es de 2,068 pacientes/día, es decir, unas 252 llegadas esperadas en los 122 días del 01/07 al 30/10. Si los 82 pacientes de validación son el 25 %, el período tiene unos 328 pacientes y el 75 % de ajuste, unos 246. La tasa sin corrección reproduce entonces el flujo del 75 %, no el total.

  Reemplazan a dos juegos anteriores:
  - los de la hoja "Pacientes amoldado" del Excel del grupo, cargados el mismo día (medias de 17,39 / 31,10 / 43,29 h, `P_SECTOR` = {0,703; 0,201; 0,096} y `P_GRAVEDAD` = {0,193; 0,281; 0,245; 0,080; 0,201}), que se usaron en la validación cronológica contra octubre, ya sin efecto;
  - los de SIMIO del 2026-11-28 (medias de 17,43 / 31,18 / 41,24 h, `P_SECTOR` = {0,50; 0,30; 0,20} y `P_GRAVEDAD` = 0,2 por nivel), que se usaron en la comparación DESKit–SIMIO (§7.4).

  — Fuente: informe del grupo (ajuste con el 75 % de los pacientes, sin corrección de medias). — Análisis del enunciado.
- 2026-11-29 — **Validación con el criterio 75/25** (`internacion.experimentos.CorridaDeValidacion`). Reemplaza a la validación cronológica contra octubre, que queda sin efecto.
  - El 25 % de los pacientes que no se usó en el ajuste (82 pacientes) se compara con el modelo cargado con los `Parametros` actuales (informe del grupo, commit ddd0999).
  - Horizonte de 2928 h (122 días desde el 01/07), arranque vacío (D19) y las mismas 30 réplicas y semillas que la producción.
  - Como el 25 % se sorteó sobre todo el período, la ventana es el horizonte completo [0, 2928) h. Con calentamiento 0, el reporte verifica los balances B1–B3 en cada réplica.
  - Medidas por réplica:
    - % de derivados al HN sobre llegadas;
    - % de traslados de gravedad 1 sobre llegadas;
    - proporción de internados (ingresos a cama, D27) de PED, TIP y NEO sobre el total de internados.
  - Al cierre, los pacientes que siguen en la cola cuentan como llegadas, pero no como internados ni derivados.
  - Por medida se informan la media, el IC 95 % y P2,5–P97,5. El valor real es una sola muestra, así que se compara con [P2,5; P97,5], como en la comparación con SIMIO.
  - Valores reales del 25 % de validación, informados por el grupo: derivados 3,7 %, traslados 4,9 % y proporción de internados de 0,734 / 0,165 / 0,101 (PED/TIP/NEO).

  No modifica el experimento principal: cambia horizonte y ventana solo mientras corre y escribe `resultados/validacion.csv`. — Fuente: definición del grupo. — Análisis del enunciado.

---

## 7. Pendiente de definir

### 7.1 Distribuciones y valores

- **Horario de consultorios (08–18):** las medias exponenciales por origen (§6) no lo modelan. Falta decidir si se incorpora.
- **Duración de las actividades del MD** que no son la internación: Entrar al sistema, Ingresar, Encolar y Desencolar quedaron en 0 (D7b, §6). Dar alta, Trasladar, Derivar y Recibir paciente también duran 0 en el diseño (D7a, propuesta basada en el informe: "derivación inmediata", "la cama queda libre en ese mismo instante").
- **Unidad de tiempo** del modelo (días u horas). SIMIO usa horas.

### 7.2 Reglas del modelo no especificadas

- **Rutinas faltantes en el MD:** Paciente (Inicio entrada, Fin entrada, Fin de internación) y Sectores (Finaliza ingreso, egreso, traslado y derivación). Hay que escribirlas en el MD; la implementación DESKit está en `docs/diseno-deskit.md` §3, con la regla de revisión de camas de §6.
- **Escenarios experimentales:** el objetivo habla de "distintas alternativas de gestión y cambios en la disponibilidad de recursos", pero no los enumera. Tampoco están definidos los niveles de los factores (camas por sector).

### 7.3 Definición operativa de las salidas

- **"Internados" por sector:** falta definir si cuenta ingresos directos y desde el SEMET, y cómo se tratan los que siguen internados al final.
- **% de utilización:** el MD lo define como un cociente instantáneo (ocupadas/camas) y el MC como "cantidad promedio de camas ocupadas" (ponderado en el tiempo).
- **Longitud promedio de la cola:** falta definir si se pondera en el tiempo y si es total o por sector.

### 7.4 Corrida y experimentación

- Cantidad de réplicas, manejo de semillas y cálculo de intervalos de confianza.
- **Validación 75/25:** el procedimiento está en §6 (2026-11-29). El 25 % de validación no participó del ajuste. No consta si el Excel del grupo es la misma planilla `Pacientes_Internacion_Pediatrica_TP.xlsx`.

  Resultado (2026-11-29, con los `Parametros` del commit ddd0999): **3 de 5 medidas dentro de [P2,5; P97,5]**. Quedan 2 fuera:
  - % de derivados: real 3,7 %, por debajo de P2,5 = 7,51 % (media de DESKit 10,86 %, IC [10,09; 11,64]);
  - proporción de internados en PED: real 0,734, por encima de P2,5–P97,5 = [0,644; 0,732] (media de DESKit 0,690).

  Hay dos cautelas para interpretarlo:
  - El rango de las réplicas sale de unas 255 llegadas cada una y la muestra real tiene 82 pacientes, así que el criterio es más estricto que el ruido de muestreo del valor real. Con una binomial que toma la media de DESKit como probabilidad fija, la PED queda dentro de ese ruido (P(≥ 58 de 79) ≈ 0,24). Los derivados no (P(≤ 3 de 82) ≈ 0,018).
  - Las medias sin corrección generan unas 252 llegadas en 122 días. Si 82 pacientes son el 25 %, el período tiene unos 328 y el 75 %, unos 246. El modelo genera entonces el flujo del 75 %, no el total. Corregir las medias aumentaría la congestión y, con ella, los derivados del modelo, así que no explicaría que DESKit derive más que la realidad.

  Falta analizar los derivados. Según la base (§5), los ingresos de PED son estimados; los de NEO y TIP son reales.
- **Comparación DESKit–SIMIO** (`internacion.experimentos.ComparacionConSimio`): indica si cada valor de SIMIO cae entre P2,5 y P97,5 de las 30 réplicas de DESKit. Los valores de SIMIO son de 1 corrida interactiva de 365 días, así que se comparan con los percentiles y no con el IC de la media. Resultado (2026-11-28): **10 de 13 dentro**. Quedan 3 fuera:
  - internados en PED: 380, por debajo de P2,5 = 384,45 y también del mínimo de DESKit, 383;
  - derivados: 117, por debajo de P2,5 = 119,35;
  - utilización de TIP: 99,84 %, por encima de P97,5 = 99,70 % y también del máximo de DESKit, 99,71 %.

  Esa corrida de SIMIO tuvo 965 llegadas, un 3,1 % menos que las 995,95 esperadas. DESKit promedia 991,5, con un IC que contiene al esperado. Menos llegadas empujan hacia abajo a los internados en PED y a los derivados, pero no explican que la utilización de TIP sea mayor. Falta revisar eso y correr réplicas en SIMIO.

  **Ese resultado se obtuvo con los parámetros de SIMIO** (commit 4c1cf9f). Desde el 2026-11-29, DESKit usa los datos del Excel (§6). Hasta que SIMIO se cargue con los mismos valores y se vuelva a correr, `ComparacionConSimio` compara modelos con entradas distintas, y `VALORES_SIMIO_BASE` corresponde a la corrida anterior.
- **Documentos desactualizados** por el cambio de datos de entrada del 2026-11-29: `docs/diseno-deskit.md` (§5.1, §5.2 y §5.4) y `docs/informe-deskit.md` (§1.6 y §2.2 a §2.6: trazas con cálculo a mano, balances, independencia de semilla y comparación con SIMIO). Siguen con los valores y resultados de los parámetros de SIMIO. Las salidas actuales están en `resultados/resumen.csv`.

### 7.5 Implementación en DESKit

- Nombres de los paquetes y de las clases del modelo.
- Qué eventos primarios del MD se convierten en subclases de `Evento` y cuáles se resuelven como pasos de otra rutina.
- Generador aleatorio y semilla (la librería está vacía y no recibe parámetros).
- Cómo hacer varias réplicas sin modificar `des/`.
- Cómo cerrar las estadísticas ponderadas en el tiempo al final, dado que `reporte.run` no recibe el reloj, y qué hacer con el último evento que pasa `valorFin`.
- Cómo compilar y ejecutar (no hay build tool; ejecutar desde la raíz por `configuracion.xml`).

### 7.6 Inconsistencias entre documentos (a resolver)

- MC "Tiempo de camas libres": la decisión es **Excluir**, pero las justificaciones de NEO y TIP dicen "se utilizará para la salida…". En Pediatría la justificación está vacía.
- Paciente en el MD:
  - `tipo de egreso` es String, pero la tabla lateral lo codifica como entero 0–3, y la rutina del HN usa "Derivado".
  - `origen` es Integer, pero la observación dice "nombre del lugar".
  - Faltan atributos que las rutinas usan: días o tiempo de internación, tiempo de inicio de internación y tiempo de espera.
  - Faltan los estados de la tabla lateral: destino, tieneCama y enEspera. AutorizaTraslado no se modela (D14, §6).
- La derivación aparece dos veces: como actividad "Derivar al Hospital de Niños" en cada sector y como actividad "Recibir paciente" en el HN. El informe, en cambio, la describe como inmediata y sin modelar la capacidad del HN.
- Sector (superclase) e Incubadora aparecen en la estructura del MC, pero no se evalúan en el alcance.
