# Implementación y verificación del modelo en DESKit

Secciones del informe técnico del Parcial 4 (internación pediátrica) que corresponden a DESKit. Los resultados numéricos salen de las corridas de este repositorio. Los de SIMIO son los que informó el equipo. Lo que falta se marca **[PENDIENTE]**.

[PENDIENTE: ajustar la numeración de estas secciones a la del informe.]

---

## 1. Implementación en DESKit

### 1.1 El framework

DESKit es un framework Java de simulación de eventos discretos con avance del tiempo al próximo evento (*next-event time advance*, en términos de Law). El motor está en el paquete `des/`, que no se modificó:

- **`ProgramaPrincipal`** ejecuta la rutina de inicialización y después repite tres pasos: rutina de tiempo, rutina de evento y evaluación de la condición de fin. Al terminar, invoca al generador de reportes.
- **La FEL** (`ListaDeEventos`) guarda, para cada evento, el tiempo que falta para que ocurra. La rutina de tiempo extrae el evento más inminente, descuenta ese salto a los demás y avanza el reloj. A igual tiempo, sale el evento que se agregó primero.
- **`ConfiguradorXML`** lee `configuracion.xml` e instancia por reflexión el estado del sistema, los contadores estadísticos, el generador de reportes, la librería de rutinas, el evento inicial y la condición de fin.

El modelo se construye extendiendo esos puntos: `EstadoDelSistema`, `Entity`, `Evento`, `ContadoresEstadisticos`, `GeneradorDeReportes` y `LibreriaDeRutinas`.

### 1.2 Estructura de paquetes y clases

La estructura sigue la del ejemplo de la cátedra: estado del sistema, eventos y componentes propios (D1). Se agrega un paquete para la experimentación y la verificación.

```
internacion/
├── estadodelsistema/   Sanatorio, Paciente, Sector, ColaSemet, HospitalDeNinos, Codigos
├── eventos/            EventoInternacion, EventoInicioSimulacion, EventoArriboPaciente, EventoFinInternacion
├── componentespropios/ Parametros, LibreriaDeRutinasInternacion,
│                       ContadoresEstadisticosInternacion, GeneradorDeReportesInternacion
└── experimentos/       CorridasDeProduccion, RegistroDeReplicas, PruebaDeterministica,
                        PruebaIndependenciaSemilla, ComparacionConSimio
```

| Clase | Extiende | Corresponde a |
|---|---|---|
| `Sanatorio` | `EstadoDelSistema` | Estado del sistema. Crea y registra las entidades permanentes, con estado inicial vacío (D19) |
| `Paciente` | `Entity` | Entidad transitoria Paciente del MD |
| `Sector` | `Entity` | Entidades permanentes Pediatría, Terapia Intensiva y Neonatología: una sola clase con tres instancias, porque las fichas del MD son idénticas y el MC ya las generaliza en Sector (D2) |
| `ColaSemet` | `Entity` | Entidad permanente Cola SEMET: una lista ordenada por gravedad descendente y, a igual gravedad, por orden de llegada |
| `HospitalDeNinos` | `Entity` | Entidad permanente Hospital de Niños |
| `Codigos` | — | Codificación de la tabla lateral del MD (origen, sector, tipo de egreso) |
| `EventoInternacion` | `Evento` (abstracta) | Plantilla de la rutina de evento y rutinas compartidas de las entidades permanentes (D11) |
| `EventoInicioSimulacion` | `EventoInternacion` | Evento inicial que exige el XML. No existe en el MD (D9) |
| `EventoArriboPaciente` | `EventoInternacion` | Paciente · Inicio entrada al sistema |
| `EventoFinInternacion` | `EventoInternacion` | Paciente · Fin de internación ≡ Sector · Finaliza egreso paciente |
| `Parametros` | — | Datos de entrada, factores experimentales y parámetros de corrida |
| `LibreriaDeRutinasInternacion` | `LibreriaDeRutinas` | Generación de variables aleatorias |
| `ContadoresEstadisticosInternacion` | `ContadoresEstadisticos` | Contadores estadísticos de las 11 salidas y auxiliares de verificación |
| `GeneradorDeReportesInternacion` | `GeneradorDeReportes` | Cálculo de las salidas, auxiliares y balances |

**Atributos que se agregaron al MD**, porque las rutinas los usan y las fichas no los declaran:
- en el Paciente, `diasInternacion`, `tiempoInicioInternacion` y `pasoPorSemet` (D4);
- en el Sector, la lista de pacientes internados (D3), en reemplazo de la Cama que el MC excluye del alcance.

El fin de la corrida se configura por cantidad. `alcanzoHorizonte()` devuelve 1 cuando el último evento ocurre en `t ≥ HORIZONTE_DIAS`, así que el horizonte figura solo en `Parametros` (D21):

```xml
<condicionFin><tipo>cantidad</tipo><valor>1</valor><metodoContador>alcanzoHorizonte</metodoContador></condicionFin>
```

### 1.3 Mapeo de los eventos del MD a DESKit

El mapeo aplica las convenciones de la cátedra:

| Código | Convención | Fuente |
|---|---|---|
| R1 | Solo los eventos primarios se implementan como subclases de `Evento` | Apuntes Parcial 2 ("Regla DESKit") |
| R2 | Los eventos secundarios no son clases ni van a la FEL: se ejecutan dentro de la rutina del primario que los habilita | Apuntes Parcial 2 |
| R3 | La rutina de arribo de una entidad transitoria programa el arribo siguiente de su misma clase | Apuntes Parcial 2 |
| R4 | Si dos primarios de entidades distintas son equivalentes, la rutina se escribe una sola vez, en la entidad permanente | Apuntes Parcial 2 |
| R5 | Si una actividad dura 0, su evento primario de fin ocurre en el mismo instante que la rutina que la inicia, y se resuelve como un paso de esa rutina | Práctica de los ejemplos de la cátedra (Ejercicio 1 y Kiosco), no una regla escrita |
| R6 | Una actividad de duración conocida al iniciarse termina con un primario que se agenda en `t + duración` | Apuntes Parcial 2 (cuadro actividad/demora) |

R5 se apoya en que Entrar al sistema, Ingresar paciente, Encolar y Desencolar duran 0 (D7b), y en que Dar alta, Trasladar, Derivar y Recibir paciente también duran 0 (D7a).

**Eventos primarios**

| Entidad · evento del MD | Implementación | Justificación |
|---|---|---|
| Paciente · Inicio entrada al sistema | Clase `EventoArriboPaciente` | R1 y R6: el tiempo entre arribos se conoce al programarlo. R3: la rutina programa el próximo arribo del mismo origen |
| Paciente · Fin entrada al sistema | Paso final de `EventoArriboPaciente` | R5 (D7b) |
| Paciente · Fin de internación | Clase `EventoFinInternacion` | R1 y R6: la duración se conoce al ingresar ("Programar Fin de internación en t + t1") |
| Sector · Finaliza egreso paciente | La misma `EventoFinInternacion` | R4: es equivalente a Paciente · Fin de internación (D-EQ1) |
| Cola · Finalizar la Incorporación de un Paciente | Procedimiento `finalizarIncorporacion`, dentro del arribo | R5 (D7b) |
| Cola · Finaliza la Remoción de un Paciente | Procedimiento `finalizarRemocion`, invocado desde `revisarCamas` | R5 (D7b). Se ejecuta en el mismo instante, sin agendar un evento de salto 0 (D13) |
| Sector · Finaliza ingreso paciente | Procedimiento `ingresarEnCama` | R5 (D7b) |
| Sector · Finaliza traslado paciente | Procedimiento `trasladar`, dentro de `revisarCamas` | R5 (D7a) |
| Sector · Finalizar derivación | Procedimiento `derivar`, dentro del arribo | R5 (D7a) y R4: es equivalente a HN · Finaliza la recepción (D-EQ2), cuya rutina define el MD |
| HN · Finaliza la recepción | El mismo `derivar` | R4 (D-EQ2) |
| *(sin evento en el MD)* | Clase `EventoInicioSimulacion`, con salto 0 | El XML admite un solo evento inicial y hay tres flujos de arribo (D9) |

Solo dos eventos del MD se convierten en subclases de `Evento` (D8). Los dos terminan actividades de duración positiva: el tiempo entre arribos y la internación.

**Eventos secundarios.** Todos son pasos dentro de una rutina primaria (R2):

| Entidad · evento del MD | Dentro de | Condición |
|---|---|---|
| Paciente · inicio de internación ≡ Sector · Comienza ingreso (D-EQ4) | `ingresarEnCama` | Hay cama libre en el sector requerido |
| Paciente · inicio de espera ≡ Cola · Incorporar un Paciente (D-EQ5) | `finalizarIncorporacion` | Sin cama y gravedad de 1 a 4 |
| Cola · Remueve un Paciente | `finalizarRemocion` | Hay cama libre y pacientes del sector en la cola |
| Cola · Inicio de Espera / Fin de Espera | Inicio y final de las rutinas de la cola | No cambian el estado |
| Sector · Comienza egreso paciente | `EventoFinInternacion` | El paciente cumplió su internación y no fue trasladado |
| Sector · Comienza traslado paciente | `trasladar` | Sin camas libres, pacientes de gravedad 2 a 4 del sector en la cola y un internado de gravedad 1 |
| Sector · Comienza derivación ≡ HN · Inicio de recepción (D-EQ3) | `derivar` | Sin cama y gravedad 5 |
| HN · Inicio de espera | Final de `derivar` | No cambia el estado: el HN siempre tiene lugar |

El MD original no declaraba equivalencias. Las cinco (D-EQ1 a D-EQ5) relacionan eventos del mismo tipo de dos entidades distintas que representan un mismo hecho físico, y se agregan a las dos fichas de cada par.

### 1.4 Rutinas de evento

Cada rutina de evento hace tres cosas, como indica la cátedra: actualiza el estado, actualiza los contadores estadísticos y programa los eventos futuros. Notación: `t` = `getTiempoDeOcurrencia()`, porque la rutina de evento no recibe el reloj.

**Plantilla común** (`EventoInternacion.rutinaDeEvento`, `final`):
```
castear modelo, contadores y librería a las clases concretas
contadores.actualizarAreas(t, camas ocupadas por sector, largo de la cola)   // antes de cambiar el estado
ejecutar(...)                                                                // rutina propia de cada evento
si TRAZA: mostrar el estado de las entidades
```
Como el cast y la actualización de las áreas están en la plantilla, ninguna rutina puede omitirlos.

**`EventoInicioSimulacion`** (t = 0): agenda el primer arribo de cada origen con `tiempoEntreArribos(origen)`.

**`EventoArriboPaciente(origen)`**:
```
agendar el próximo arribo del mismo origen                         // R3
crear el Paciente: orden, origen, tiempo de arribo, sector, gravedad y días de internación
registrar la llegada
si hay cama libre en su sector:  ingresarEnCama (directo);  revisarCamas(sector)
si no, si gravedad = 5:          derivar
si no:                           finalizarIncorporacion;  revisarCamas(sector)
```

**`EventoFinInternacion(paciente)`**:
```
si el paciente ya egresó por traslado: no hacer nada              // cancelación lógica (D12)
Sector.egresar(paciente);  tipo de egreso ← alta;  registrar el alta
revisarCamas(sector)
```

**Procedimientos compartidos** (en `EventoInternacion`):
- `ingresarEnCama(p, s, directo)`: `s.ingresar(p)`, tiempo de inicio de internación ← t, registrar la internación y agendar `EventoFinInternacion` con salto `p.diasInternacion` (R6).
- `derivar(p, s)`: `HospitalDeNinos.recibir(p)` (recibidos + 1; tipo de egreso ← derivación) y registrar la derivación. Es la rutina del HN que define el MD.
- `finalizarIncorporacion(p)`: tiempo de inicio de espera ← t, incorporar a la cola según la gravedad y registrar el ingreso a la cola. Es la rutina del MD sin la regla de traslado, que pasó a `revisarCamas`.
- `finalizarRemocion(s)`: quitar de la cola al prioritario del sector, registrar la espera `t − tiempo de inicio de espera` e `ingresarEnCama` (no directo). Es la rutina del MD.
- `trasladar(q, s)`: `s.egresar(q)`, tipo de egreso ← traslado y registrar el traslado. El `EventoFinInternacion` de `q` queda en la FEL y se ignora al ejecutarse (D12), porque `ListaDeEventos` no permite quitar eventos.

**`revisarCamas(s)`**. Regla de revisión de camas de SIMIO (D14 y D15). Se invoca después de cada alta, de cada ingreso a cama y de cada incorporación a la cola:
```
repetir:
    si hay cama libre en s:
        si no hay pacientes de s en la cola: terminar
        finalizarRemocion(s)       // mayor gravedad; a igual gravedad, menor orden de llegada
    si no:
        si no hay pacientes de gravedad 2 a 4 de s en la cola: terminar
        q ← internado de gravedad 1 de s con menor orden;  si no hay: terminar
        trasladar(q, s)            // libera una cama: se vuelve a revisar
```
El ciclo termina porque cada vuelta quita un paciente de la cola o un internado de gravedad 1. Así se cumple el diagrama de estados del Sector del MC. Cuando se libera una cama y hay pacientes del sector esperando, la cama se reasigna en el mismo instante y el sector sigue Completo. Si no hay, el sector pasa a Con camas libres.

### 1.5 Contadores estadísticos

Los contadores solo registran dentro de la ventana de medición `[CALENTAMIENTO_DIAS, HORIZONTE_DIAS)` (D22):
- **Salidas de conteo:** los métodos `registrarX(t, …)` descartan los hechos con `t` fuera de la ventana.
- **Salidas ponderadas en el tiempo:** `actualizarAreas` acumula `valor × (min(t, H) − max(tÚltimo, C))` y se ejecuta antes de cambiar el estado.

La ventana resuelve dos limitaciones del motor:
- el evento que cruza el horizonte igual se ejecuta, porque la condición de fin se evalúa después de la rutina de evento. Con la ventana, ese evento no suma a ningún contador;
- `reporte.run` solo recibe los contadores. Las áreas quedan cerradas en H porque ese mismo evento actualiza las áreas antes de cambiar el estado.

| # | Salida del MC | Contadores | Cálculo | Definición |
|---|---|---|---|---|
| 1–3 | Pacientes internados en PED / TIP / NEO | `internados[s]` | conteo de ingresos a cama, directos y desde la cola | D27 |
| 4 | Derivados al HN | `derivados` | conteo | — |
| 5 | Pacientes que esperaron en el SEMET | `ingresosACola` | conteo al incorporar a la cola | D28 |
| 6 | Tiempo promedio de espera en el SEMET | `sumaEsperas`, `esperasFinalizadas` | `sumaEsperas / esperasFinalizadas`, en días y en horas | D29 |
| 7 | % que consigue cama sin espera | `internadosDirectos`, `llegadas` | `100 · internadosDirectos / llegadas` | D30 |
| 8–10 | % de utilización de camas en PED / TIP / NEO | `areaOcupadas[s]` = ∫ camas ocupadas dt | `100 · areaOcupadas[s] / (CAMAS[s] · T)` | D31 |
| 11 | Longitud promedio de la cola | `areaCola` = ∫ largo de la cola dt | `areaCola / T` | D31 |

Con `T = HORIZONTE_DIAS − CALENTAMIENTO_DIAS`.

**Auxiliares de verificación:**
- llegadas por origen;
- altas, traslados, derivados e ingresos a la cola por sector;
- máximo de la cola;
- camas ocupadas y largo de la cola en H.

Los traslados totales y las llegadas totales se guardan además por réplica, para compararlos con SIMIO. Los atributos-contador del MD (`cantidadPacientesInternados` del Sector y `cantidadPacientesRecibidos` del HN) se mantienen en las entidades y se duplican en los contadores. Esa duplicación permite un control cruzado (D25).

### 1.6 Variables aleatorias y parámetros

`LibreriaDeRutinasInternacion` tiene un único `java.util.Random` con semilla `SEMILLA_BASE + réplica` (D23):

- **Tiempo entre arribos:** exponencial por transformada inversa, `−media · ln(1 − U)`.
- **Sector y gravedad:** distribuciones discretas por transformada inversa.
- **Días de internación:** determinísticos según la gravedad.
- **Números aleatorios comunes:** cada arribo sortea siempre en el mismo orden (próximo arribo, sector y gravedad), y la cantidad de sorteos no depende de las camas. Por eso, con la misma semilla, todos los escenarios reciben los mismos pacientes.

| Parámetro | Valor | Fuente |
|---|---|---|
| Camas PED / TIP / NEO (factores experimentales) | 12 / 4 / 10 | Base sintética: PED estimado; TIP y NEO reales |
| Tiempo entre arribos por origen | Exponencial, con medias de 17,43 / 31,18 / 41,24 h = 0,72625 / 1,29917 / 1,71833 días | SIMIO |
| Probabilidad de sector PED / TIP / NEO | 0,50 / 0,30 / 0,20 | SIMIO, Assign `asignacion` |
| Probabilidad de gravedad 1 a 5 | 0,2 cada una | SIMIO, Assign `asignacion` |
| Días de internación por gravedad 1 a 5 | 1 / 5 / 10 / 20 / 30 | SIMIO, Assign `asignacion` (coinciden con los criterios de la base) |
| Horizonte | 365 días | SIMIO |
| Calentamiento | 0 días | SIMIO |
| Réplicas | 30 | [PENDIENTE: justificar la cantidad con un criterio de precisión] |
| Semilla base | 20261124 (réplica r: 20261124 + r) | La de la base sintética, por trazabilidad |

Las probabilidades de sector y de gravedad difieren de las de la base sintética:
- **Sector:** el set de ajuste da 72,3 / 17,8 / 9,9 %, por conteo manual.
- **Gravedad:** los 321 pacientes dan 25,5 / 32,1 / 21,2 / 14,6 / 6,5 %.

Estas probabilidades se revisan en la validación.

La unidad de tiempo es el día (D20). Las salidas de espera también se informan en horas, para compararlas con SIMIO.

### 1.7 Corridas de producción

`ProgramaPrincipal` hace una sola corrida y no se modificó. `CorridasDeProduccion` llama a `ProgramaPrincipal.main` una vez por réplica, con la salida estándar silenciada (D24). Se revisó el motor: `System.exit` solo aparece en los bloques que manejan errores del XML o de la reflexión, así que en el camino normal no corta el lote.

Por cada salida, `CorridasDeProduccion` informa:
- la media, el desvío y el IC 95 % de la media, con la t de Student;
- el mínimo y el máximo de las réplicas;
- los percentiles 2,5 % y 97,5 % de las réplicas, con interpolación lineal en la posición (n − 1)·p, el método 7 de Hyndman y Fan, que es el mismo de PERCENTIL.INC de Excel.

Los resultados se exportan a `resultados/replicas.csv` y `resultados/resumen.csv`.

### 1.8 Decisiones de implementación

El estado es el registrado en `CLAUDE.md`. "Cerrada" significa que el equipo la confirmó (la mayoría, contra la implementación SIMIO). "Propuesta" significa que está implementada pero falta la confirmación formal. [PENDIENTE: confirmar o modificar las decisiones en estado Propuesta.]

**Diseño del modelo**

| # | Decisión | Estado |
|---|---|---|
| D3 | El Sector guarda la lista de sus internados en orden de ingreso, en reemplazo de la Cama excluida | Cerrada |
| D4 | Se agregan al Paciente `diasInternacion`, `tiempoInicioInternacion` y `pasoPorSemet`. `AutorizaTraslado` no se modela, porque SIMIO no lo usa | Propuesta |
| D7b | Entrar al sistema, Ingresar paciente, Encolar y Desencolar duran 0 | Cerrada |
| D14 | Traslado: si no hay camas libres y hay pacientes de gravedad 2 a 4 del sector esperando, se traslada al internado de gravedad 1 con menor orden | Cerrada (fuente SIMIO) |
| D15 | Remoción: si hay cama libre y pacientes del sector en la cola, se interna al de mayor gravedad; a igual gravedad, al de menor orden. La revisión se ejecuta después de cada alta, ingreso a cama e incorporación a la cola | Cerrada (fuente SIMIO) |
| D18 | El SEMET es solo una cola, sin puestos de atención | Cerrada |
| D-EQ1 a D-EQ5 | Equivalencias de eventos (§1.3) | Cerrada |

**Análisis del enunciado**

| # | Decisión | Estado |
|---|---|---|
| D6 | El tipo de egreso es un entero con los códigos 0 a 3 de la tabla lateral | Propuesta |
| D7a | Dar alta, Trasladar, Derivar y Recibir paciente duran 0: el informe dice que la derivación es inmediata y que la cama se libera en el mismo instante | Propuesta |
| D16 | Una sola distribución de gravedad, para todos los sectores. El sector no depende del origen | Cerrada (valores de SIMIO) |
| D17 | Los días de internación dependen solo de la gravedad y son determinísticos | Cerrada (valores de SIMIO) |
| D19 | Estado inicial vacío | Cerrada |
| — | Tiempo entre arribos exponencial por origen, con las medias de SIMIO | Cerrada |
| D27 | Internados por sector = ingresos a cama dentro de la ventana, directos y desde la cola | Propuesta |
| D28 | "Esperaron en el SEMET" = ingresos a la cola dentro de la ventana, incluidos los que salen en el mismo instante por un traslado | Cerrada (coincide con SIMIO) |
| D29 | Espera promedio = suma de las esperas de los que salieron de la cola / cantidad de esos pacientes | Cerrada (coincide con el HoldingTime de `semet` en SIMIO) |
| D30 | % sin espera = ingresos directos / todas las llegadas, incluidos los derivados | Cerrada (coincide con SIMIO) |
| D31 | Utilización y longitud de la cola ponderadas en el tiempo | Propuesta |

**Implementación DESKit**

| # | Decisión | Estado |
|---|---|---|
| D1 | Paquete `internacion` con subpaquetes por rol, como en el ejemplo de la cátedra | Propuesta |
| D2 | Una sola clase `Sector` con tres instancias | Propuesta |
| D5 | `lifecyclePhase` (Ingresando, En espera, Internado, Saliendo) reemplaza a TieneCama, EnEspera y Destino | Propuesta |
| D8 | Solo dos eventos del MD son subclases de `Evento`, más el evento inicial | Propuesta |
| D9 | `EventoInicioSimulacion` arranca los tres flujos de arribo | Propuesta |
| D10 | Una sola clase de arribo, con el origen como parámetro | Propuesta |
| D11 | La clase base `EventoInternacion` hace los casts, actualiza las áreas y concentra las rutinas compartidas | Propuesta |
| D12 | Cancelación lógica del fin de internación de un paciente trasladado | Propuesta |
| D13 | Las remociones y los traslados se resuelven en el mismo instante, sin agendar eventos de salto 0 | Propuesta |
| D20 | La unidad de tiempo es el día | Propuesta |
| D21 | El fin se configura por cantidad, con `alcanzoHorizonte()` | Propuesta |
| D22 | Ventana de medición `[calentamiento, horizonte)` | Propuesta |
| D23 | Un único `Random` con semilla base + réplica, y números aleatorios comunes entre escenarios | Propuesta |
| D24 | Las réplicas las corre una clase propia que llama a `ProgramaPrincipal.main` | Propuesta |
| D25 | Los atributos-contador del MD se duplican en los contadores estadísticos | Propuesta |
| D26 | Solo se registran las entidades permanentes. `mostrarEstadoEntidades()` se implementa en `Sanatorio`, porque no existe en `des/` | Propuesta |
| — | Horizonte de 365 días y calentamiento 0 | Cerrada (SIMIO) |

---

## 2. Verificación

En términos de Robinson, la verificación comprueba que el modelo de diseño se transformó en un modelo computacional con suficiente exactitud. Law la plantea como determinar que el programa de simulación hace lo que se pretende. Responde a la pregunta "¿el modelo se construyó correctamente?". Si el modelo representa al sistema real es objeto de la validación, que no se trata en esta sección.

Se aplicaron las técnicas de verificación de la cátedra:

| Técnica | Sección |
|---|---|
| Walkthrough del motor y del código | §2.1 |
| Traza por consola con un modelo determinístico y cálculo a mano | §2.2 |
| Caso simplificado que fuerza la regla de traslado | §2.3 |
| Balances de conservación de entidades | §2.4 |
| Independencia de semilla | §2.5 |
| Comparación con otra implementación (SIMIO) | §2.6 |

### 2.1 Walkthrough

**Motor (`des/`).** Se recorrió el código del motor antes de implementar, porque su comportamiento condiciona la implementación:

| Comportamiento del motor | Tratamiento en el modelo |
|---|---|
| La FEL guarda tiempos relativos | Cada evento se agenda con su duración: `new EventoFinInternacion(diasInternacion, p)` |
| A igual tiempo, sale el evento agregado primero (comparación estricta `<`) | Las remociones y los traslados se resuelven dentro de la rutina, sin agendar eventos de salto 0 (D13) |
| La rutina de evento no recibe el reloj | `t = getTiempoDeOcurrencia()` |
| `reporte.run` solo recibe los contadores | Las estadísticas ponderadas se cierran en los contadores (§1.5) |
| La condición de fin se evalúa después de ejecutar el evento | Ventana de medición: el evento que cruza el horizonte no suma (D22) |
| `ListaDeEventos` no permite quitar eventos | Cancelación lógica del fin de internación de un trasladado (D12) |
| Con la FEL vacía, la rutina de tiempo lanza una excepción | La cadena de arribos se mantiene siempre activa (R3) |
| No hay generador de números aleatorios | `Random` propio en la librería (D23) |
| `ProgramaPrincipal` hace una sola corrida. `System.exit` solo aparece en los bloques de manejo de errores | Las réplicas se corren llamando a `main` (D24) |
| `EstadoDelSistema` no tiene `mostrarEstadoEntidades()`, aunque las diapositivas lo usan | Se implementa en `Sanatorio` (D26) |
| El encabezado `***PROGRAMA PRINCIPAL *** t=` se imprime antes de la rutina de tiempo | Al leer la traza, los eventos de cada bloque ocurren en el tiempo del bloque siguiente (§2.2) |
| `ConfiguradorXML` no recorta los textos | Cada valor del XML va en una sola línea, sin espacios |

**Rutinas del MD contra el código.** Se recorrió cada paso de las rutinas que define el MD:

| Rutina del MD | Paso | Código | Resultado |
|---|---|---|---|
| Cola · Finalizar la Incorporación | Tiempo de inicio de espera = t | `finalizarIncorporacion` | Coincide |
| | Agregar según la gravedad, de mayor a menor; a igual gravedad, por orden de llegada | `ColaSemet.incorporar`: inserta antes del primer paciente de menor gravedad o de igual gravedad y mayor orden | Coincide |
| | Si gravedad 2 a 4 y hay un internado de gravedad 1, trasladarlo | Pasó a `revisarCamas` (D14), que además repite la revisión | Diferencia deliberada, con fuente SIMIO |
| Cola · Finaliza la Remoción | Buscar al de mayor gravedad del sector de la cama liberada (a igual gravedad, el primero en llegar) y quitarlo | `ColaSemet.removerPrioritario`: el primero de ese sector en la lista ordenada | Coincide |
| | Tiempo de espera = t − Tiempo de inicio de espera | `finalizarRemocion` | Coincide |
| | Tiempo de inicio de internación = t; Paciente internado = SELF | `ingresarEnCama` y `Sector.ingresar` (lista de internados, D3) | Coincide |
| | t1 = días según la gravedad; programar Fin de internación en t + t1 | `diasInternacion` se asigna al arribo y `ingresarEnCama` agenda con salto t1 | Equivalente: t1 solo depende de la gravedad y es determinístico. Asignarlo al arribo conserva el orden de sorteo de §1.6 |
| HN · Finaliza la recepción | Recibidos + 1; tipo de egreso = "Derivado"; sale del sistema; inicio de espera | `HospitalDeNinos.recibir` y `derivar` (código de egreso 3, D6) | Coincide |

**Controles en tiempo de ejecución.** Ante un estado imposible, el código lanza una excepción en vez de seguir:
- `Sector.ingresar` sin cama libre;
- `Sector.egresar` de un paciente que no está internado;
- violación de los invariantes `disponibles + ocupadas = camas` y `ocupadas = cantidad de internados`, que se verifican en cada ingreso y egreso;
- `finalizarRemocion` sin pacientes del sector en la cola;
- una gravedad fuera de 1 a 5 en la secuencia de prueba.

Ninguna de las corridas de este documento lanzó una excepción: las dos pruebas determinísticas, las 30 réplicas de producción y las 90 de la prueba de semillas.

### 2.2 Traza determinística: caso `una-gravedad`

**Configuración:**
- arribos con tiempo constante igual a la media de cada origen: 0,72625, 1,29917 y 1,71833 días;
- todos los pacientes de gravedad 2, con 5 días de internación;
- 1 cama por sector;
- el sector se sortea con `P_SECTOR` y la semilla de la réplica 0, así que la corrida es reproducible;
- traza activada.

Clase `PruebaDeterministica`, caso `una-gravedad`.

**Primeros eventos de la traza.** Los tiempos de arribo surgen de los múltiplos de cada media. El sector es el que muestra la traza.

| Paciente | Origen | Arribo (días) | Sector | Qué hace el modelo |
|---|---|---|---|---|
| P1 | Guardia | 0,72625 | TIP | Ingreso directo a TIP; fin de internación en 5,72625 |
| P2 | Consultorio | 1,29917 | PED | Ingreso directo a PED; fin en 6,29917 |
| P3 | Guardia | 1,45250 | TIP | A la cola: TIP sin camas |
| P4 | Derivación | 1,71833 | NEO | Ingreso directo a NEO; fin en 6,71833 |
| P5 | Guardia | 2,17875 | NEO | A la cola |
| P6 | Consultorio | 2,59833 | TIP | A la cola |
| P7 | Guardia | 2,90500 | PED | A la cola |
| P8 | Derivación | 3,43667 | PED | A la cola |

**Esperas de las primeras remociones, a mano y en la traza:**

| Remoción | Momento | Cálculo a mano | Traza |
|---|---|---|---|
| P3 entra a TIP, por el alta de P1 | 0,72625 + 5 = 5,72625 | 5,72625 − 1,45250 = 4,27375 | 4,27375 |
| P7 entra a PED, por el alta de P2 | 1,29917 + 5 = 6,29917 | 6,29917 − 2,90500 = 3,39417 | 3,39417 |
| P5 entra a NEO, por el alta de P4 | 1,71833 + 5 = 6,71833 | 6,71833 − 2,17875 = 4,53958 | 4,53958 |
| P6 entra a TIP, por el alta de P3 | 5,72625 + 5 = 10,72625 | 10,72625 − 2,59833 = 8,12792 | 8,12792 |

P7 entra antes que P8 aunque los dos esperan cama en PED, porque a igual gravedad se respeta el orden de llegada.

**Totales a mano.**
- **Llegadas:** cada origen aporta los múltiplos de su media menores que 365.
  - Guardia: 502, porque 502 × 0,72625 = 364,58 y 503 × 0,72625 = 365,30.
  - Consultorio: 280, porque 280 × 1,29917 = 363,77 y 281 × 1,29917 = 365,07.
  - Derivación: 212, porque 212 × 1,71833 = 364,29 y 213 × 1,71833 = 366,01.
  - Total: 994.
  - El evento que cruza el horizonte es el arribo 281 de consultorio, en 365,0658. Es el "último evento" que informa el reporte.
- **Internados por sector:** las tres colas se forman en los primeros días y no se vacían, así que cada cama se reocupa apenas se libera. Si t₀ es el primer ingreso del sector, hay internaciones en t₀ + 5k < 365:
  - TIP: ⌊(365 − 0,72625)/5⌋ + 1 = 73;
  - PED: ⌊(365 − 1,29917)/5⌋ + 1 = 73;
  - NEO: ⌊(365 − 1,71833)/5⌋ + 1 = 73.
- **Altas:** 72 por sector, porque la internación 73 termina después de H. Queda 1 cama ocupada por sector en H.
- **Utilización:** cada cama está ocupada desde t₀ hasta H, así que la utilización es (365 − t₀)/365:
  - PED: 363,70083/365 = 99,6441 %;
  - TIP: 364,27375/365 = 99,8010 %;
  - NEO: 363,28167/365 = 99,5292 %.
- **% sin espera:** hay 3 ingresos directos, así que 3/994 = 0,3018 %.

| Magnitud | A mano | DESKit |
|---|---|---|
| Llegadas (guardia / consultorio / derivación) | 502 / 280 / 212 = 994 | 502 / 280 / 212 = 994 |
| Internados PED / TIP / NEO | 73 / 73 / 73 | 73 / 73 / 73 |
| Altas por sector | 72 / 72 / 72 | 72 / 72 / 72 |
| Ingresos directos | 3 | 3 |
| Ingresos a la cola | 994 − 3 = 991 | 991 |
| Esperas finalizadas | 219 − 3 = 216 | 216 |
| En cola en H | 991 − 216 = 775 | 775 |
| Utilización PED / TIP / NEO | 99,6441 / 99,8010 / 99,5292 % | 99,6441 / 99,8010 / 99,5292 % |
| % sin espera | 0,3018 % | 0,3018 % |
| Derivados | 0 (no hay gravedad 5) | 0 |

### 2.3 Caso de traslado

**Configuración:**
- arribos constantes, como en §2.2;
- sector fijo en PED (`P_SECTOR = {1, 0, 0}`);
- 1 cama por sector;
- gravedades en secuencia fija 1, 3, 1, 3… según el orden de llegada (`SECUENCIA_GRAVEDAD_PRUEBA`, un parámetro solo para pruebas).

La corrida es totalmente determinística y fuerza la regla de traslado de `revisarCamas`. Clase `PruebaDeterministica`, caso `traslado`.

**Extracto de la traza** (el evento ocurre en 1,29917):
```
-- El MODELO registra el arribo de P2 (consultorio, PED, gravedad 3).
-- El MODELO incorpora a P2 (consultorio, PED, gravedad 3) a la Cola SEMET: PED no tiene camas libres.
-- El MODELO traslada a P1 (guardia, PED, gravedad 1) fuera de los sectores modelados y libera su cama en PED.
-- El MODELO remueve de la Cola SEMET a P2 (consultorio, PED, gravedad 3) tras esperar 0.0 días.
-- El MODELO interna a P2 (consultorio, PED, gravedad 3) en PED (desde la Cola SEMET) por 10.0 días.
```
Y, en 1,72625:
```
-- El MODELO ignora el fin de internación de P1: ya egresó por traslado.
```

**Secuencia, a mano:**
1. **0,72625:** P1 (gravedad 1) ingresa directo a PED, con fin programado en 1,72625.
2. **1,29917:** P2 (gravedad 3) no tiene cama y va a la cola. `revisarCamas` encuentra que no hay camas libres y que hay un paciente de gravedad 3 esperando, así que traslada a P1. Con la cama libre, remueve a P2, que entra con espera 0 y fin en 11,29917. P2 cuenta como "esperó en el SEMET" (D28) pero no como "sin espera", que solo cuenta los ingresos directos (D30).
3. **1,72625:** el fin de internación de P1 sigue en la FEL y se ignora (D12).
4. **Remociones siguientes:** cada 10 días entra el paciente de gravedad 3 que llegó primero:
   - P4: 11,29917 − 1,71833 = 9,58083;
   - P6: 21,29917 − 2,59833 = 18,70083;
   - P8: 31,29917 − 3,43667 = 27,86250.

   Coinciden con la traza.
5. **Totales:**
   - internados: P1 más los de gravedad 3 que ingresan en 1,29917 + 10k < 365, k = 0…36. Son 1 + 37 = 38.
   - altas: 36, porque la internación de k = 36 termina en 371,30;
   - traslados: 1;
   - camas ocupadas en H: 1;
   - utilización de PED: (365 − 0,72625)/365 = 99,8010 %, porque el traslado y la remoción ocurren en el mismo instante y la cama nunca queda libre;
   - % sin espera: 1/994 = 0,1006 %.

   DESKit da exactamente esos valores.

Hay un solo traslado porque, después de P1, siempre hay un paciente de gravedad 3 esperando. Por eso ningún paciente de gravedad 1 vuelve a recibir cama. Es el comportamiento esperado de la regla de prioridad, y es la razón por la que, en las corridas de producción, la espera crece más para la gravedad 1.

### 2.4 Balances

El generador de reportes verifica en cada corrida que se conserven las entidades. Los balances valen exactamente con calentamiento 0:
- **B1:** llegadas = ingresos directos + ingresos a la cola + derivados.
- **B2:** Σ internados = Σ altas + Σ traslados + Σ camas ocupadas en H.
- **B3:** ingresos a la cola = esperas finalizadas + pacientes en cola en H.
- **B4:** derivados (contadores) = pacientes recibidos por el HN (entidad, D25). Si el evento que cruza el horizonte es una derivación, la entidad muestra uno más, porque ese evento cae fuera de la ventana.

| Corrida | B1 | B2 | B3 | B4 |
|---|---|---|---|---|
| `una-gravedad` | 994 = 3 + 991 + 0 ✓ | 219 = 216 + 0 + 3 ✓ | 991 = 216 + 775 ✓ | 0 = 0 ✓ |
| `traslado` | 994 = 1 + 993 + 0 ✓ | 38 = 36 + 1 + 1 ✓ | 993 = 37 + 956 ✓ | 0 = 0 ✓ |
| Producción (30 réplicas) | 30 / 30 ✓ | 30 / 30 ✓ | 30 / 30 ✓ | Se controla en las corridas con traza |
| Independencia de semilla (90 réplicas) | Sin fallas | Sin fallas | Sin fallas | — |

En la prueba de semillas, el resultado de los balances surge de que el reporte no emitió ninguna falla. Las fallas se emiten por la salida de error, que no se silencia.

### 2.5 Independencia de semilla

**Método.** El escenario base se corrió con tres juegos de 30 semillas que no se superponen:
- A: 20261124 a 20261153, el de producción;
- B: 20262124 a 20262153;
- C: 20263124 a 20263153.

Para cada salida se calculó el IC 95 % de la diferencia de medias A − B y A − C, con el método de Welch (varianzas distintas). Si el intervalo contiene al 0, no hay evidencia de que el resultado dependa del juego de semillas. Clase `PruebaIndependenciaSemilla`.

| Salida | Media A | Media B | Media C | IC de A − B | IC de A − C |
|---|---|---|---|---|---|
| Internados en PED | 409,30 | 411,40 | 412,10 | [−10,54; 6,34] | [−10,47; 4,87] |
| Internados en TIP | 92,07 | 92,97 | 92,90 | [−6,39; 4,59] | [−5,57; 3,90] |
| Internados en NEO | 192,13 | 199,00 | 193,30 | **[−13,09; −0,65]** | [−7,92; 5,58] |
| Derivados al HN | 139,37 | 143,40 | 139,97 | [−10,95; 2,88] | [−6,33; 5,13] |
| Esperaron en el SEMET | 559,00 | 567,77 | 566,70 | [−28,33; 10,80] | [−25,29; 9,89] |
| Espera promedio (días) | 13,49 | 15,34 | 14,39 | [−3,80; 0,09] | [−2,85; 1,06] |
| % sin espera | 29,58 | 29,17 | 28,80 | [−1,08; 1,91] | [−0,69; 2,27] |
| % de utilización PED | 93,48 | 93,87 | 93,65 | [−1,18; 0,40] | [−1,04; 0,71] |
| % de utilización TIP | 98,88 | 99,04 | 98,78 | [−0,49; 0,15] | [−0,26; 0,46] |
| % de utilización NEO | 65,29 | 65,85 | 65,69 | [−2,66; 1,55] | [−2,83; 2,04] |
| Longitud promedio de la cola | 79,85 | 82,29 | 80,04 | [−10,72; 5,85] | [−6,94; 6,56] |
| Traslados (auxiliar) | 28,53 | 29,27 | 27,67 | [−4,27; 2,81] | [−3,00; 4,73] |
| Llegadas totales (auxiliar) | 991,53 | 1003,03 | 992,00 | [−27,61; 4,61] | [−13,47; 12,53] |

**Resultado.** De 26 intervalos, uno no contiene al 0: internados en NEO, A contra B. Con 26 comparaciones al 95 % se esperan unos 1,3 rechazos solo por azar, y el mismo par A − C sí contiene al 0. No hay evidencia de que los resultados dependan de las semillas.

La espera promedio es la salida más dispersa: el desvío entre réplicas es de 3,26 días sobre una media de 13,49. La razón es que PED y TIP tienen más demanda que camas y la cola no se estabiliza.

### 2.6 Comparación con SIMIO

#### 2.6.1 Condiciones y limitación de la licencia

Las dos implementaciones usan los mismos datos de entrada (§1.6), el mismo horizonte (365 días), estado inicial vacío y calentamiento 0. Las definiciones de las salidas 5, 6 y 7 se verificaron contra SIMIO (D28, D29 y D30). [PENDIENTE: confirmar que SIMIO calcula igual los internados por sector (D27) y la utilización y la longitud de la cola ponderadas en el tiempo (D31).]

De SIMIO se dispone de **una sola corrida interactiva de 365 días**. [PENDIENTE: describir la limitación de la licencia Personal Edition y confirmar que es la razón por la que no se corrieron réplicas en SIMIO.]

Con una sola corrida no se puede estimar la variabilidad del resultado de SIMIO ni construir su intervalo de confianza. Por eso no corresponde una prueba de diferencia de medias como la de §2.5, ni comparar el valor de SIMIO con el IC 95 % de la media de DESKit. Ese intervalo describe la precisión de un promedio de 30 réplicas, no la dispersión de una corrida individual.

#### 2.6.2 Método

El valor de SIMIO se trata como **una réplica individual** y se compara con la distribución empírica de las 30 réplicas de DESKit. La pregunta es si cae entre los percentiles 2,5 % y 97,5 %, extremos incluidos. Clase `ComparacionConSimio`.

Si las dos implementaciones fueran equivalentes, cada salida de SIMIO caería fuera del rango con una probabilidad cercana al 5 %. En las 13 comparaciones se esperaría alrededor de 0,65 fuera. Pero las salidas no son independientes entre sí: dependen, entre otras cosas, de las llegadas de la corrida.

#### 2.6.3 Resultados

Escenario base: camas 12 / 4 / 10, 30 réplicas de DESKit contra 1 corrida de SIMIO de 365 días.

| Salida | SIMIO | DESKit: media [IC 95 %] | Mín. | Máx. | P2,5 | P97,5 | Resultado |
|---|---|---|---|---|---|---|---|
| Internados en PED | 380 | 409,30 [403,96; 414,64] | 383 | 437 | 384,45 | 432,65 | **Fuera (por debajo)** |
| Internados en TIP | 97 | 92,07 [88,52; 95,61] | 77 | 118 | 80,63 | 109,30 | Dentro |
| Internados en NEO | 208 | 192,13 [187,88; 196,39] | 171 | 214 | 172,45 | 211,10 | Dentro |
| Derivados al HN | 117 | 139,37 [135,78; 142,95] | 115 | 157 | 119,35 | 154,83 | **Fuera (por debajo)** |
| Esperaron en el SEMET | 521 | 559,00 [547,74; 570,26] | 487 | 609 | 488,45 | 605,38 | Dentro |
| Espera promedio (h) | 277,62 | 323,72 [294,54; 352,89] | 211,67 | 468,26 | 216,31 | 462,60 | Dentro |
| % sin espera | 33,89 | 29,58 [28,62; 30,55] | 25,42 | 36,15 | 25,59 | 34,48 | Dentro |
| % de utilización PED | 91,21 | 93,48 [92,83; 94,13] | 88,78 | 96,20 | 90,04 | 95,95 | Dentro |
| % de utilización TIP | 99,84 | 98,88 [98,62; 99,14] | 96,67 | 99,71 | 97,39 | 99,70 | **Fuera (por encima)** |
| % de utilización NEO | 65,39 | 65,29 [63,68; 66,90] | 56,54 | 72,26 | 56,72 | 71,43 | Dentro |
| Longitud promedio de la cola | 70,33 | 79,85 [74,99; 84,72] | 49,25 | 97,29 | 51,86 | 96,14 | Dentro |
| Traslados (auxiliar) | 22 | 28,53 [25,67; 31,40] | 15 | 42 | 15,73 | 40,55 | Dentro |
| Llegadas totales (auxiliar) | 965 | 991,53 [982,69; 1000,37] | 910 | 1041 | 937,55 | 1020,70 | Dentro |

DESKit calcula la espera en días. En la tabla se pasó a horas (× 24), igual que el valor de SIMIO: en días, SIMIO da 11,5675 y el rango de DESKit va de 9,0128 a 19,2751.

**10 de 13 valores de SIMIO caen dentro del rango.** Quedan fuera los internados en PED, los derivados y la utilización de TIP. Los tres casos se analizan a continuación.

#### 2.6.4 Diferencia de llegadas

Las llegadas esperadas en la ventana son:

365 × (24/17,43 + 24/31,18 + 24/41,24) = 365 × 2,7286 = 995,95

- **DESKit:** promedia 991,53, con un IC 95 % de [982,69; 1000,37]. El intervalo contiene al valor esperado, así que el generador de arribos queda verificado.
- **Dispersión de DESKit:** como los arribos son procesos de Poisson independientes, el total en 365 días es Poisson, con desvío √995,95 = 31,56. En las 90 réplicas de §2.5, la raíz del error cuadrático medio respecto del esperado es 29,37, compatible con ese valor.
- **SIMIO:** tuvo 965 llegadas, un 3,1 % menos que las esperadas, a 0,98 desvíos de Poisson por debajo de la media. Es un valor plausible para una corrida (cae entre P2,5 y P97,5 de DESKit), pero baja.

Esa diferencia afecta a las salidas que dependen de la cantidad de pacientes. En las 30 réplicas de DESKit, la correlación de las llegadas es de 0,61 con los internados en PED y de 0,46 con los derivados. La réplica 0 de DESKit tuvo 910 llegadas y dio 383 internados en PED y 115 derivados, valores del orden de los de SIMIO.

Sin embargo, la diferencia de llegadas **explica la dirección pero no toda la magnitud**. Las réplicas de DESKit con entre 968 y 975 llegadas, cerca de las 965 de SIMIO, dieron entre 393 y 402 internados en PED y entre 131 y 148 derivados. SIMIO dio 380 y 117. [PENDIENTE: obtener de la corrida de SIMIO las llegadas por sector y por gravedad, para separar el efecto de la cantidad de llegadas del efecto del sorteo de sector y de gravedad.]

#### 2.6.5 El caso de TIP

La utilización de TIP de SIMIO (99,84 %) supera a la de las 30 réplicas de DESKit (máximo 99,71 %). Esta diferencia no se explica por las llegadas: con menos pacientes, la utilización debería ser igual o menor.

En DESKit, casi todo el tiempo con camas libres en TIP corresponde al **llenado inicial**. El estado inicial es vacío (D19), y las 4 camas recién se completan con las primeras llegadas a TIP:
- **Cota aproximada:** con λ_TIP = 0,30 × 2,7286 = 0,8186 pacientes/día, la cama j queda libre hasta la j-ésima llegada a TIP. El tiempo libre esperado es Σ j/λ_TIP, para j de 1 a 4, = 10/0,8186 ≈ 12,2 días-cama. Es una cota aproximada, porque ignora las altas que ocurren antes de completar las camas.
- **Diagnóstico con las mismas semillas:** se midió la utilización desde el día 30 (`CALENTAMIENTO_DIAS = 30`) y se comparó con la medida desde el día 0.
  - Desde el día 30, la utilización de TIP da 99,95 % de media (mínimo 99,16 %, máximo 100 %).
  - Los días-cama libres en el año son 4 × 365 × (1 − 0,988767) = 16,40 de media.
  - De ellos, 4 × 30 − (0,988767 × 1460 − 0,999495 × 1340) = 15,72 caen en los primeros 30 días.

  El 96 % del tiempo libre de TIP en DESKit corresponde al llenado inicial.
- **SIMIO:** el 99,84 % equivale a 4 × 365 × 0,0016 = 2,34 días-cama libres en todo el año. Es menos que lo que DESKit pierde en promedio solo en el llenado inicial.

Para llegar a ese valor con un arranque vacío, las cuatro primeras llegadas a TIP tendrían que ocurrir casi juntas al comienzo. Ninguna de las 30 réplicas llega a ese valor: la de mayor utilización da 99,71 %, que equivale a 4,23 días-cama libres. La explicación que queda por verificar es que SIMIO calcule la utilización de otra manera o que no arranque TIP vacío, aunque D19 y el calentamiento 0 se confirmaron con SIMIO. [PENDIENTE: revisar en SIMIO qué estadístico se informa como utilización de `terapiaIntensiva` y cómo evoluciona la ocupación de TIP en los primeros días de la corrida.]

#### 2.6.6 Error de origen cruzado en SIMIO

[PENDIENTE: describir el error de origen cruzado que se encontró y se corrigió en el modelo SIMIO:
- qué se observó y cómo se detectó (por ejemplo, si fue al comparar con DESKit);
- cuál era la causa en el modelo;
- cómo se corrigió;
- qué salidas afectaba.

Confirmar también que los valores de SIMIO de §2.6.3 son posteriores a la corrección.]

En DESKit el origen solo determina el tiempo entre arribos: el sector y la gravedad no dependen de él (D16). Por eso, un error en el atributo origen no cambiaría ninguna salida del MC, salvo que afecte a las medias de arribo.

#### 2.6.7 Síntesis

Las técnicas de §2.1 a §2.5 no muestran errores en la implementación DESKit:
- el walkthrough no detectó diferencias no justificadas con el MD;
- las trazas determinísticas coinciden con el cálculo a mano;
- los balances se cumplen en todas las corridas;
- los resultados no dependen de las semillas.

La comparación con SIMIO da 10 de 13 salidas dentro del rango de DESKit. De las tres que quedan fuera, dos van en la dirección que explica una corrida de SIMIO con menos llegadas que las esperadas. La tercera, la utilización de TIP, apunta a una diferencia en el cálculo o en el arranque de SIMIO, que hay que revisar.

Para una comparación concluyente hacen falta réplicas de SIMIO, que permitirían comparar medias con intervalos de confianza. [PENDIENTE: depende de la limitación de §2.6.1.]

### 2.7 Reproducción

Desde la raíz del repositorio:

```
javac -encoding UTF-8 -d out des/*.java internacion/*/*.java
java -cp out internacion.experimentos.PruebaDeterministica una-gravedad   # §2.2
java -cp out internacion.experimentos.PruebaDeterministica traslado       # §2.3
java -cp out internacion.experimentos.CorridasDeProduccion                # resultados/*.csv
java -cp out internacion.experimentos.PruebaIndependenciaSemilla          # §2.5
java -cp out internacion.experimentos.ComparacionConSimio                 # §2.6.3
```

El diagnóstico de §2.6.5 se reproduce así:
1. poner `Parametros.CALENTAMIENTO_DIAS = 30`;
2. correr `CorridasDeProduccion`, que sobrescribe los CSV;
3. restaurar el valor 0.

---

## Pendientes de este documento

- Numeración de las secciones en el informe.
- Justificación de la cantidad de réplicas (§1.6).
- Confirmación de las decisiones en estado Propuesta (§1.8).
- Verificación contra SIMIO de las definiciones D27 y D31 (§2.6.1).
- Limitación de la licencia Personal Edition (§2.6.1 y §2.6.7).
- Llegadas por sector y por gravedad de la corrida de SIMIO (§2.6.4).
- Estadístico de utilización de TIP en SIMIO y su comportamiento inicial (§2.6.5).
- Descripción del error de origen cruzado y su corrección en SIMIO (§2.6.6).
