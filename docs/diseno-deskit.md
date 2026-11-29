# Diseño de la implementación DESKit — Internación pediátrica

Es una propuesta para revisar antes de escribir código. Se basa en el MC y el MD tal como figuran en `CLAUDE.md` (§3 y §4) y no modifica nada de `des/`.

**Etiquetas**
- **[DM]** decisión de diseño del modelo: cómo abstraemos el sistema.
- **[AE]** decisión de análisis del enunciado: fue base del diseño y afecta al simulador.
- **[ID]** decisión de implementación DESKit: propia de la herramienta.
- **A CONFIRMAR**: regla o definición que no está en los documentos. Se propone una opción, y el equipo la confirma o la cambia.
- **PROVISORIO**: valor de `Parametros` que había que reemplazar por uno ajustado o acordado. Ya no queda ninguno: `P_SECTOR`, `P_GRAVEDAD` y `DIAS_POR_GRAVEDAD` se tomaron de SIMIO (§5.2).

Cada decisión tiene un número (D1, D2, …). La lista completa está en §7.

---

## 1. Paquetes y clases

```
internacion/
├── estadodelsistema/
│   ├── Codigos.java            constantes: origen, sector, tipo de egreso, fases
│   ├── Sanatorio.java          extends EstadoDelSistema
│   ├── Paciente.java           extends Entity   (transitoria)
│   ├── Sector.java             extends Entity   (permanente, 3 instancias: PED, TIP, NEO)
│   ├── ColaSemet.java          extends Entity   (permanente)
│   └── HospitalDeNinos.java    extends Entity   (permanente)
├── eventos/
│   ├── EventoInternacion.java      abstract extends Evento: plantilla y procedimientos compartidos
│   ├── EventoInicioSimulacion.java solo de implementación: arranca los 3 flujos de arribo
│   ├── EventoArriboPaciente.java
│   └── EventoFinInternacion.java
├── componentespropios/
│   ├── Parametros.java
│   ├── LibreriaDeRutinasInternacion.java       extends LibreriaDeRutinas
│   ├── ContadoresEstadisticosInternacion.java  extends ContadoresEstadisticos
│   └── GeneradorDeReportesInternacion.java     extends GeneradorDeReportes
└── experimentos/
    ├── CorridasDeProduccion.java   main propio: escenarios × réplicas
    ├── ComparacionConSimio.java    main: ¿cada valor de SIMIO cae entre P2,5 y P97,5 de DESKit?
    ├── CorridaDeValidacion.java    main: validación 75/25, 122 días desde vacío; ¿cada valor real cae entre P2,5 y P97,5?
    ├── PruebaDeterministica.java   main de verificación: arribos constantes, una gravedad, 1 cama por sector
    ├── PruebaIndependenciaSemilla.java  main de verificación: 3 juegos de semillas, IC de Welch de la diferencia
    └── RegistroDeReplicas.java     acumula las salidas de cada réplica
```

La estructura sigue la del ejemplo de la cátedra: estado del sistema, componentes propios y eventos (D1).

### 1.1 Entidades

**`Paciente`** (Entity, transitoria). Corresponde a la ficha Paciente del MD.

| Atributo | Tipo | Origen |
|---|---|---|
| `id` (String de Entity, p. ej. "P17") y `orden` (int correlativo) | String / int | MD `id`. La tabla lateral dice que también resuelve empates por llegada |
| `origen` | int (1 guardia, 2 consultorio, 3 derivación) | MD + tabla lateral |
| `sectorRequerido` | int (1 PED, 2 TIP, 3 NEO) | MD "sector al que se dirige" |
| `gravedad` | int 1..5 | MD |
| `tiempoArribo` | double | MD |
| `tiempoInicioEspera`, `tiempoFinEspera` | double | MD |
| `diasInternacion` | double | **agregado** (D4): lo usa la rutina de remoción ("t1") |
| `tiempoInicioInternacion` | double | **agregado** (D4): lo usa la rutina de remoción |
| `pasoPorSemet` | boolean | **agregado** (D4): para las salidas 5 y 7 (también existe en SIMIO) |
| `tipoEgreso` | int (0 en sistema, 1 alta, 2 traslado, 3 derivación) | MD + tabla lateral (D6) |
| `lifecyclePhase` (de Entity) | INGRESANDO / EN_ESPERA / INTERNADO / SALIENDO | estados del diagrama del Paciente en el MC (D5) |

**`Sector`** (Entity, permanente). Es una sola clase con tres instancias (D2) y corresponde a las fichas de Pediatría, Neonatología y Terapia Intensiva.

| Atributo | Origen |
|---|---|
| `codigo` (1, 2, 3) y `nombre` | — |
| `cantidadCamas`, `camasDisponibles`, `camasOcupadas` | MD |
| `cantidadPacientesInternados` (acumulado) | MD (D25) |
| `internados : List<Paciente>` (en orden de ingreso) | **agregado** (D3, cerrada) |

Funciones:
- `porcentajeUtilizacion()`: ocupadas / camas × 100, valor instantáneo (MD). Se usa en la traza.
- `hayCamaLibre()`.
- `ingresar(p)`.
- `egresar(p)`.
- `buscarTrasladable()`: el internado de gravedad 1 con menor orden (D14).

Invariantes para la verificación: `disponibles + ocupadas == camas` y `ocupadas == internados.size()`.

**`ColaSemet`** (Entity, permanente). Corresponde a la ficha Cola SEMET.
- Atributo `pacientesEnCola : List<Paciente>`, ordenada por gravedad descendente y, a igual gravedad, por `orden` ascendente (MD; suposición 4 del MC). Es una sola cola para los tres sectores (MC).
- Funciones:
  - `cantidadPacientes()` (MD).
  - `incorporar(p)`: inserta después del último paciente con gravedad ≥ `p.gravedad`.
  - `removerPrioritario(sector)`: el primero de la lista con ese sector. Como la lista está ordenada, es el de mayor gravedad y, entre iguales, el que llegó primero.
  - `hayPacientesDelSector(sector)` y `hayPacientesGravesDelSector(sector)` (gravedad 2 a 4, para D14).

**`HospitalDeNinos`** (Entity, permanente). Corresponde a la ficha del HN.
- Atributo `cantidadPacientesRecibidos` (MD, D25).
- Funciones: `recibir(p)` y `cantidadPacientesDerivados()` (MD).

### 1.2 Estado del sistema: `Sanatorio`

- Campos: `sectores[1..3]`, `cola`, `hospital` y `proximoOrden`.
- `inicializar()`:
  - crea los tres `Sector` con `Parametros.CAMAS`, la `ColaSemet` y el `HospitalDeNinos`;
  - llama a `agregarEntidad()` solo para las 5 entidades permanentes (D26);
  - pone `proximoOrden = 0`;
  - deja el estado inicial vacío (D19).
- Otros métodos:
  - `nuevoOrden()`;
  - `sector(codigo)`;
  - `ocupadasPorSector()`, que devuelve `int[3]`;
  - `mostrarEstadoEntidades()`, que recorre `getEntidades()` y llama a `showState()`. Ese método no existe en `des/` (D26).

Igual que en el ejemplo de la cátedra, el modelo solo cambia el estado. Las rutinas de evento son las que agendan eventos y actualizan los contadores.

### 1.3 Eventos

| Clase | Constructor | Representa |
|---|---|---|
| `EventoInternacion` (abstracta) | `(double salto)` | Plantilla común y procedimientos compartidos (D11) |
| `EventoInicioSimulacion` | `(double salto)`, el que pide el XML | Arranque de los tres flujos de arribo (D9). No existe en el MD |
| `EventoArriboPaciente` | `(double salto, int origen)` | Paciente · Inicio entrada al sistema (EP) (D10) |
| `EventoFinInternacion` | `(double salto, Paciente p)` | Paciente · Fin de internación (EP) ≡ Sector · Finaliza egreso paciente (EP) |

### 1.4 Componentes propios

- **`Parametros`**: todos los datos del modelo y de la corrida (§5.1).
- **`LibreriaDeRutinasInternacion`**: un único `Random` con semilla propia y las funciones de muestreo (§5.3).
- **`ContadoresEstadisticosInternacion`**: los acumuladores de las 11 salidas, más algunos auxiliares para verificar (§4).
- **`GeneradorDeReportesInternacion`**: calcula y muestra las 11 salidas. También deja los valores de cada réplica en `RegistroDeReplicas` (§6).

### 1.5 `configuracion.xml` propuesto

Cada valor va en una sola línea, sin espacios alrededor, porque el configurador no recorta el texto.

```xml
<simulacion>
    <modelo>internacion.estadodelsistema.Sanatorio</modelo>
    <contadores>internacion.componentespropios.ContadoresEstadisticosInternacion</contadores>
    <reporte>internacion.componentespropios.GeneradorDeReportesInternacion</reporte>
    <libreria>internacion.componentespropios.LibreriaDeRutinasInternacion</libreria>
    <eventoInicial>
        <clase>internacion.eventos.EventoInicioSimulacion</clase>
        <metodoTiempo>tiempoInicial</metodoTiempo>
    </eventoInicial>
    <condicionFin>
        <tipo>cantidad</tipo>
        <valor>1</valor>
        <metodoContador>alcanzoHorizonte</metodoContador>
    </condicionFin>
</simulacion>
```

El fin se configura como "cantidad" en lugar de "tiempo" para que el horizonte figure en un solo lugar, `Parametros` (D21). `alcanzoHorizonte()` devuelve 1 cuando la hora del último evento es ≥ `HORIZONTE_DIAS`. El efecto es el mismo que un fin por tiempo.

Para compilar y ejecutar desde la raíz: `javac -d out des/*.java internacion/*/*.java` y después `java -cp out des.ProgramaPrincipal` (o `internacion.experimentos.CorridasDeProduccion` para las réplicas).

---

## 2. Mapeo de los eventos del MD a DESKit

### Convenciones de la cátedra que justifican el mapeo

| Código | Regla | Fuente |
|---|---|---|
| **R1** | Solo los eventos primarios se implementan como subclases de `Evento` | Parcial 2, págs. 33 y 82 ("Regla DESKit") |
| **R2** | Los secundarios no son clases ni van a la FEL: se ejecutan dentro de la rutina del primario que los habilita | Parcial 2, págs. 33, 57 y 70 |
| **R3** | La rutina de arribo de una transitoria programa el arribo siguiente de su misma clase | Parcial 2, págs. 71 y 115 |
| **R4** | Si dos primarios de entidades distintas son equivalentes, la rutina se escribe una sola vez, normalmente en la entidad permanente | Parcial 2, págs. 9, 12 y 55 |
| **R5** | Si una actividad tiene duración 0, su evento primario de fin ocurre en el mismo instante que la rutina que la inicia. No hay salto que agendar y se resuelve como un paso de esa rutina. Es una *práctica de los ejemplos* de la cátedra, no una regla escrita: en el Ejercicio 1 (Ejemplo DESKit, págs. 36–37) y en el Kiosco (Parcial 2, págs. 80–82), el MD tiene "Finalizar incorporación" y "Finalizar remoción" de la Cola y "Fin de ingreso al sistema" como primarios, y la implementación solo tiene dos clases de evento (arribo y fin de atención) | Ejemplos de la cátedra |
| **R6** | Una actividad con duración conocida al inicio termina con un primario que se agenda en `t + duración` | Parcial 2, pág. 12 (cuadro actividad/demora) |

R5 depende de que esas actividades duren 0 (D7a y D7b).

### 2.1 Eventos primarios (CLAUDE.md §4.2)

| Entidad · evento del MD | Lugar en DESKit | Justificación |
|---|---|---|
| Paciente · Inicio entrada al sistema | **`EventoArriboPaciente`** (subclase) | R1 y R6: el tiempo entre arribos se conoce al programarlo y se agenda en la FEL. R3: su rutina programa el próximo arribo del mismo origen |
| Paciente · Fin entrada al sistema | Paso al final de `EventoArriboPaciente.ejecutar` | R5: "Entrar al sistema" dura 0 (D7b, cerrada) |
| Paciente · Fin de internación | **`EventoFinInternacion`** (subclase) | R1 y R6: la duración se conoce al ingresar (días por gravedad). El MD dice "Programar Fin de internación en t + t1" |
| Cola · Finalizar la Incorporación de un Paciente | Procedimiento `finalizarIncorporacion` dentro de `EventoArriboPaciente`, seguido de `revisarCamas` | R5: "Encolar" dura 0 (D7b). Es la misma práctica del Ejercicio 1, donde `encolarSolicitud` va dentro de `EventoArribarACola`. La regla de traslado que el MD pone acá pasó a `revisarCamas` (D14, cerrada) |
| Cola · Finaliza la Remoción de un Paciente | Procedimiento `finalizarRemocion`, llamado solo desde `revisarCamas` | R5: "Desencolar" dura 0 (D7b). Se ejecuta en el mismo instante, sin agendar un evento con salto 0 (D13). La dispara la revisión de camas (D15, cerrada) |
| Sector · Finaliza ingreso paciente | Procedimiento `ingresarEnCama`, llamado desde el arribo (ingreso directo) y desde `finalizarRemocion` | R5: "Ingresar paciente" dura 0 (D7b) |
| Sector · Finaliza egreso paciente | La misma clase `EventoFinInternacion` | R4: equivale a Paciente · Fin de internación (mismo hecho, entidades distintas, ambos primarios). La rutina se escribe una vez, con la lógica del Sector (D-EQ1). "Dar alta" dura 0 (D7a) |
| Sector · Finaliza traslado paciente | Procedimiento `trasladar` dentro de `revisarCamas` | R5: "Trasladar" dura 0 (D7a: el informe dice que la cama se libera en el mismo instante) |
| Sector · Finalizar derivación | Procedimiento `derivar` dentro de `EventoArriboPaciente` | R5 (D7a: el informe dice que la derivación es inmediata) y R4: equivale a HN · Finaliza la recepción (D-EQ2) |
| HN · Finaliza la recepción | La misma `derivar` (se usa la rutina del MD del HN) | R4 con Sector · Finalizar derivación. La rutina ya está definida en la ficha del HN, la entidad que recibe al paciente |
| *(sin evento en el MD)* | **`EventoInicioSimulacion`** (subclase, salto 0) | [ID] El XML admite un único evento inicial y el MC pide tres flujos de arribo (D9) |

### 2.2 Eventos secundarios (CLAUDE.md §4.3)

Todos son pasos dentro de una rutina primaria (R2).

| Entidad · evento del MD | Dentro de | Condición evaluada |
|---|---|---|
| Paciente · inicio de internación | `ingresarEnCama` (desde el arribo o desde `finalizarRemocion`) | Hay cama libre, o se liberó una cama y el paciente es el prioritario |
| Paciente · inicio de espera | `finalizarIncorporacion` | Sin cama y gravedad 1–4 |
| Cola · Incorporar un Paciente | Rama del arribo que llama a `finalizarIncorporacion` | Sin cama y gravedad 1–4 |
| Cola · Remueve un Paciente | Inicio de `finalizarRemocion` (desde `revisarCamas`) | Hay cama libre en el sector y pacientes de ese sector en la cola |
| Cola · Inicio de Espera | Final de `finalizarIncorporacion` y de `finalizarRemocion` | Sin cambio de estado: la cola queda a la espera. No tiene código |
| Cola · Fin de Espera | Inicio de `finalizarIncorporacion` y de `finalizarRemocion` | Sin cambio de estado. No tiene código |
| Sector · Comienza ingreso paciente | Inicio de `ingresarEnCama` | `camasDisponibles > 0` |
| Sector · Comienza egreso paciente | Inicio de `EventoFinInternacion` | El paciente cumplió su internación y sigue internado (no fue trasladado) |
| Sector · Comienza traslado paciente | Inicio de `trasladar` (desde `revisarCamas`) | Sin camas libres en el sector, pacientes de gravedad 2–4 del sector en la cola y un internado de gravedad 1 |
| Sector · Comienza derivación | Inicio de `derivar` | Sin cama y gravedad 5 |
| HN · Inicio de recepción | Inicio de `derivar` | Ídem (D-EQ3) |
| HN · Inicio de espera | Final de `derivar` | Sin cambio de estado (el HN siempre tiene lugar) |

### 2.3 Equivalencias (cerradas; el MD original no declaraba ninguna)

Las reglas exigen que los dos eventos sean de entidades distintas, del mismo tipo, y que la equivalencia se declare en ambas fichas.

| Id | Evento A | Evento B | Tipo |
|---|---|---|---|
| D-EQ1 | Paciente · Fin de internación | Sector · Finaliza egreso paciente | EP ≡ EP |
| D-EQ2 | Sector · Finalizar derivación | HN · Finaliza la recepción | EP ≡ EP |
| D-EQ3 | Sector · Comienza derivación | HN · Inicio de recepción | ES ≡ ES |
| D-EQ4 | Paciente · inicio de internación | Sector · Comienza ingreso paciente | ES ≡ ES |
| D-EQ5 | Paciente · inicio de espera | Cola · Incorporar un Paciente | ES ≡ ES |

No se propone ninguna equivalencia entre Sector · Finaliza ingreso (EP) y Paciente · inicio de internación (ES), porque son de distinto tipo.

---

## 3. Rutinas de evento (pseudocódigo)

Notación: `m` = Sanatorio, `c` = contadores, `ev` = lista de eventos, `lib` = librería y `t` = `getTiempoDeOcurrencia()`. Los comentarios `[Entidad · evento · tipo]` indican qué evento del MD resuelve cada línea.

### 3.0 Plantilla común (`EventoInternacion.rutinaDeEvento`, final)

```
m   ← (Sanatorio) modelo
c   ← (ContadoresEstadisticosInternacion) contadores
lib ← (LibreriaDeRutinasInternacion) libreria
t   ← getTiempoDeOcurrencia()
c.actualizarAreas(t, m.ocupadasPorSector(), m.cola.cantidadPacientes())   // SIEMPRE, antes de cambiar el estado
ejecutar(m, c, ev, lib, t)                                                 // abstracto: cada evento concreto
si Parametros.TRAZA: m.mostrarEstadoEntidades()
```

Como el cast y la actualización de áreas están en la plantilla, ninguna rutina puede olvidarse de hacerlos (D11).

### 3.1 `EventoInicioSimulacion` (t = 0)

```
para cada origen o en {GUARDIA, CONSULTORIO, DERIVACION}:
    ev.agregar(new EventoArriboPaciente(lib.tiempoEntreArribos(o), o))
```
- **Estado:** no cambia.
- **Contadores:** solo `actualizarAreas` (por la plantilla).
- **Eventos futuros:** el primer arribo de cada origen.

### 3.2 `EventoArriboPaciente(salto, origen)`

```
// [Paciente · Inicio entrada al sistema · EP]
ev.agregar(new EventoArriboPaciente(lib.tiempoEntreArribos(origen), origen))      // R3
p ← new Paciente(m.nuevoOrden(), origen)
p.tiempoArribo      ← t
p.sectorRequerido   ← lib.sectorRequerido()
p.gravedad          ← lib.gravedad()
p.diasInternacion   ← lib.diasInternacion(p.gravedad)
p.fase ← INGRESANDO ;  p.tipoEgreso ← EN_SISTEMA
c.registrarLlegada(t, origen)

// [Paciente · Fin entrada al sistema · EP]  (Entrar al sistema dura 0, D7b)
s ← m.sector(p.sectorRequerido)
si s.hayCamaLibre():
    ingresarEnCama(m, c, ev, t, p, s, directo = verdadero)
    revisarCamas(m, c, ev, t, s)                        // después de cada ingreso a cama (D14/D15)
sino si p.gravedad = 5:
    derivar(m, c, t, p, s)
sino:                                                   // gravedad 1 a 4
    finalizarIncorporacion(m, c, t, p)                  // [Cola · Incorporar un Paciente · ES]
    revisarCamas(m, c, ev, t, s)                        // después de cada incorporación a la cola (D14/D15)
```
- **Estado:** se crea el paciente y, según la rama, pasa a una cama, al HN o a la cola. La revisión puede trasladar a un internado de gravedad 1 e internar a un paciente de la cola.
- **Contadores:** `llegadas` y los que sumen la rama y la revisión.
- **Eventos futuros:** el próximo arribo y un `EventoFinInternacion` por cada internación.

### 3.3 `EventoFinInternacion(salto, p)`: Paciente · Fin de internación ≡ Sector · Finaliza egreso

```
si p.tipoEgreso ≠ EN_SISTEMA: terminar          // evento obsoleto: p ya fue trasladado (D12)
s ← m.sector(p.sectorRequerido)
// [Sector · Comienza egreso paciente · ES] + [Sector · Finaliza egreso paciente · EP]  (Dar alta dura 0, D7a)
s.egresar(p)                                     // ocupadas--, disponibles++, internados.quitar(p)
p.tipoEgreso ← ALTA ;  p.fase ← SALIENDO
c.registrarAlta(t, s.codigo)
revisarCamas(m, c, ev, t, s)                     // después de cada alta (D14/D15)
```
- **Estado:** se libera una cama y puede ocuparse en el mismo instante. La revisión puede encadenar remociones y traslados.
- **Contadores:** `altas[s]` y, si la revisión actuó, espera, internación y traslado.
- **Eventos futuros:** un `EventoFinInternacion` por cada paciente que sale de la cola.

Con esta rutina se cumple el diagrama del Sector del MC: si había pacientes del sector en la cola, la cama se asigna y sigue Completo; si no, vuelve a Con camas libres.

### 3.4 Procedimientos compartidos (en `EventoInternacion`)

**`ingresarEnCama(p, s, directo)`**: Sector · Comienza ingreso (ES) y Finaliza ingreso (EP), con Paciente · inicio de internación (ES)
```
s.ingresar(p)            // disponibles--, ocupadas++, cantidadPacientesInternados++, internados.agregar(p)
p.tiempoInicioInternacion ← t ;  p.fase ← INTERNADO
c.registrarInternacion(t, s.codigo, directo)
ev.agregar(new EventoFinInternacion(p.diasInternacion, p))        // R6: "Fin de internación en t + t1"
```

**`derivar(p, s)`**: Sector · Comienza derivación ≡ HN · Inicio de recepción (ES); Sector · Finalizar derivación ≡ HN · Finaliza la recepción (EP). Es la rutina del HN que figura en el MD.
```
m.hospital.recibir(p)    // cantidadPacientesRecibidos++ ; p.tipoEgreso ← DERIVACION ("Derivado")
p.fase ← SALIENDO        // "El Paciente sale del sistema"
c.registrarDerivacion(t, s.codigo)
// [HN · Inicio de espera · ES]: el HN queda disponible, sin cambio de estado
```

**`finalizarIncorporacion(p)`**: Cola · Finalizar la Incorporación de un Paciente (EP), con Paciente · inicio de espera (ES). Es la rutina del MD, sin la regla de traslado (pasó a `revisarCamas`, D14).
```
p.tiempoInicioEspera ← t ;  p.fase ← EN_ESPERA ;  p.pasoPorSemet ← verdadero
m.cola.incorporar(p)                         // gravedad desc; a igual gravedad, por orden de llegada
c.registrarIngresoACola(t, p.sectorRequerido)
```

**`revisarCamas(s)`**: regla de D14 y D15 (cerradas, fuente SIMIO). Se llama después de cada alta, de cada ingreso a cama y de cada incorporación a la cola.
```
repetir:
    si s.hayCamaLibre():
        si no m.cola.hayPacientesDelSector(s.codigo): terminar
        finalizarRemocion(m, c, ev, t, s)        // mayor gravedad; a igual gravedad, menor orden. Interna: se vuelve a revisar
    sino:
        si no m.cola.hayPacientesGravesDelSector(s.codigo): terminar     // gravedad 2 a 4
        q ← s.buscarTrasladable()                // internado de gravedad 1 con menor orden
        si q = nulo: terminar
        trasladar(q, s)                          // libera una cama: se vuelve a revisar
```
La vuelta del bucle después de una remoción es la revisión "después de cada ingreso a cama" para los ingresos desde la cola. El bucle termina porque cada acción quita un paciente de la cola o un internado de gravedad 1.

**`trasladar(q, s)`**: Sector · Comienza traslado (ES) y Finaliza traslado (EP)
```
s.egresar(q)
q.tipoEgreso ← TRASLADO ;  q.fase ← SALIENDO
c.registrarTraslado(t, s.codigo)             // auxiliar de verificación (no es una salida del MC)
// el EventoFinInternacion de q sigue en la FEL y se ignorará al ejecutarse (D12)
```

**`finalizarRemocion(s)`**: Cola · Remueve un Paciente (ES) y Finaliza la Remoción de un Paciente (EP). Es la rutina del MD.
```
p ← m.cola.removerPrioritario(s.codigo)      // mayor gravedad que requiere el sector; a igual gravedad, el primero en llegar
si p = nulo: error                            // no puede ocurrir: revisarCamas ya lo comprobó
p.tiempoFinEspera ← t
c.registrarFinEspera(t, t − p.tiempoInicioEspera)   // "Tiempo de espera = t − Tiempo de inicio de espera"
ingresarEnCama(m, c, ev, t, p, s, directo = falso)   // "Tiempo de inicio de internación = t", "Programar Fin de internación en t + t1"
```

Observación: la cama que libera un traslado no siempre la ocupa el paciente que acaba de llegar. La ocupa el prioritario del sector. Si es el recién llegado, su espera vale 0 y cuenta como "pasó por el SEMET" (D28). La prueba determinística `traslado` muestra este caso: P2, de gravedad 3, llega, provoca el traslado de P1, de gravedad 1, y entra con espera 0.

---

## 4. Contadores estadísticos

### 4.1 Ventana de medición (D22)

Solo se mide en `[CALENTAMIENTO_DIAS, HORIZONTE_DIAS)`.
- Los métodos `registrarX(t, …)` no cuentan si `t` queda fuera de la ventana.
- `actualizarAreas` recorta cada intervalo a la ventana: suma `valor × (min(t, H) − max(tUltimo, C))` cuando esa diferencia es positiva, y después hace `tUltimo ← t`.

Esto resuelve dos detalles del motor:
1. DESKit ejecuta el evento que cruza el horizonte antes de evaluar el fin. Con la ventana, ese evento no suma a ningún contador.
2. `reporte.run` no recibe el reloj. Las áreas ya quedan cerradas en H porque el evento que cruza el horizonte llama a `actualizarAreas` antes de cambiar el estado.

`T = HORIZONTE_DIAS − CALENTAMIENTO_DIAS`. Con `alcanzoHorizonte()` el fin coincide con el primer evento con `t ≥ H`, que es justamente el primero fuera de la ventana.

### 4.2 Salidas del MC

| # | Salida | Contador(es) | Se actualiza en | Cálculo en el reporte | Definición |
|---|---|---|---|---|---|
| 1–3 | Pacientes internados en PED / TIP / NEO | `internados[s]` | `ingresarEnCama` | `internados[s]` | D27 |
| 4 | Derivados al HN | `derivados` | `derivar` | `derivados` | — |
| 5 | Esperaron en el SEMET | `ingresosACola` | `finalizarIncorporacion` | `ingresosACola` | D28, cerrada |
| 6 | Tiempo promedio de espera en el SEMET | `sumaEsperas` y `esperasFinalizadas` | `finalizarRemocion` | `sumaEsperas / esperasFinalizadas`, en días y × 24 en horas (para comparar con SIMIO) | D29, cerrada |
| 7 | % que consigue cama sin espera | `internadosDirectos` y `llegadas` | `ingresarEnCama(directo)` y el arribo | `internadosDirectos / llegadas × 100` | D30, cerrada |
| 8–10 | % de utilización de camas en PED / TIP / NEO | `areaOcupadas[s]` (∫ camas ocupadas dt) | `actualizarAreas` (todas las rutinas) | `areaOcupadas[s] / (CAMAS[s] × T) × 100` | D31 |
| 11 | Longitud promedio de la cola | `areaCola` (∫ largo de la cola dt) | `actualizarAreas` | `areaCola / T` | D31 |

Las salidas 8 a 11 son las ponderadas en el tiempo. Aplican la fórmula de la función del MD (ocupadas / camas × 100) al promedio temporal de camas ocupadas que pide el nivel de detalle del MC.

### 4.3 Auxiliares (no son salidas del MC; sirven para verificar)

- `llegadasPorOrigen[3]`, `altas[s]`, `traslados[s]`, `derivadosPorSector[s]` e `ingresosAColaPorSector[s]`.
- Dos de estos se guardan por réplica en `RegistroDeReplicas`, después de las 11 salidas, para compararlos con SIMIO: **traslados totales** (Σ `traslados[s]`) y **llegadas totales** (`llegadas`). Por eso aparecen en `replicas.csv` y en `resumen.csv`. Las **llegadas por origen** también se guardan por réplica, pero en un campo aparte (`Resultado.llegadasPorOrigen`), así que no cambian esos CSV. Las usaba la validación contra octubre, que quedó sin efecto, y hoy no las usa ninguna clase.
- `maxCola`.
- `ultimasOcupadas[s]` y `ultimoLargoCola`: los últimos valores que recibió `actualizarAreas`, es decir, el estado en H.
- `tUltimo` y `alcanzoHorizonte()`, que devuelve `tUltimo ≥ HORIZONTE_DIAS ? 1 : 0`.

**Balances** (con `CALENTAMIENTO_DIAS = 0` se cumplen exactamente; el reporte los imprime como control):
- `llegadas = internadosDirectos + ingresosACola + derivados`
- `Σ internados[s] = Σ altas[s] + Σ traslados[s] + Σ ultimasOcupadas[s]`
- `ingresosACola = esperasFinalizadas + ultimoLargoCola`
- `derivados` = `HospitalDeNinos.cantidadPacientesRecibidos` en la traza (D25). Si el evento que cruza el horizonte es una derivación, la traza muestra uno más, porque ese evento cae fuera de la ventana.

---

## 5. Parámetros y librería

### 5.1 `Parametros`

La unidad de tiempo es el **día** (D20). Los códigos 1..3 de sector y origen son los de la tabla lateral del MD; los arreglos se indexan con `codigo − 1`.

```java
public final class Parametros {

    // ---- Capacidades (factores experimentales del MC). Las modifica CorridasDeProduccion por escenario.
    public static int[] CAMAS = { 12,   // PED — estimado en la base (escenario base del factor experimental)
                                   4,   // TIP — real (reporte del sanatorio)
                                  10 }; // NEO — real (reporte del sanatorio)

    // ---- Tiempo entre arribos por origen (MC: "tiempo entre arribos según origen"). Media en días.
    // Exponencial con las medias de SIMIO, que están en horas: se dividen por 24.
    public static final boolean ARRIBOS_EXPONENCIALES = true;           // SIMIO
    public static final double  MEDIA_ARRIBOS_GUARDIA     = 17.43 / 24;  // SIMIO: 17,43 h ≈ 0,7263 días
    public static final double  MEDIA_ARRIBOS_CONSULTORIO = 31.18 / 24;  // SIMIO: 31,18 h ≈ 1,2992 días
    public static final double  MEDIA_ARRIBOS_DERIVACION  = 41.24 / 24;  // SIMIO: 41,24 h ≈ 1,7183 días

    // ---- Sector requerido {PED, TIP, NEO}, independiente del origen (D16)
    public static final double[] P_SECTOR = { 0.50, 0.30, 0.20 };            // SIMIO, Assign asignacion

    // ---- Gravedad 1..5, distribución global (D16)
    public static final double[] P_GRAVEDAD = { 0.2, 0.2, 0.2, 0.2, 0.2 };  // SIMIO, Assign asignacion

    // ---- Días de internación por gravedad 1..5, determinísticos (D17)
    public static final double[] DIAS_POR_GRAVEDAD = { 1, 5, 10, 20, 30 };   // SIMIO, Assign asignacion

    // ---- SOLO PARA PRUEBAS: secuencia fija de gravedades (cíclica). Con null, se sortea con P_GRAVEDAD.
    public static int[] SECUENCIA_GRAVEDAD_PRUEBA = null;

    // ---- Corrida y experimentación
    public static double  HORIZONTE_DIAS     = 365;         // confirmado con SIMIO
    public static double  CALENTAMIENTO_DIAS = 0;           // confirmado con SIMIO
    public static int     REPLICAS           = 30;
    public static long    SEMILLA_BASE       = 20261124L;   // la de la base sintética, solo por trazabilidad
    public static boolean TRAZA              = true;        // CorridasDeProduccion la pone en false

    // ---- Estado de la ejecución (lo escribe CorridasDeProduccion)
    public static String escenarioActual = "base";
    public static int    replicaActual   = 0;
    public static long   semillaReplica() { return SEMILLA_BASE + replicaActual; }
}
```

**En el código** los campos no son `final`. Así `CorridasDeProduccion` y `PruebaDeterministica` pueden cambiarlos sin editar `Parametros`. Además, `javac` copia las constantes `static final` primitivas dentro de las clases que las usan.

### 5.2 De dónde salen los valores

`P_SECTOR`, `P_GRAVEDAD` y `DIAS_POR_GRAVEDAD` vienen del Assign `asignacion` de SIMIO (CLAUDE.md §6). Ya no hay valores provisorios. Los dos primeros **difieren de la base sintética** (`Pacientes_TP_internacion.pdf`) y se revisan en la validación con la planilla:

| Dato | SIMIO (`Parametros`) | Base sintética | De dónde sale el dato de la base |
|---|---|---|---|
| Sector PED / TIP / NEO | 50 / 30 / 20 % | 72,3 / 17,8 / 9,9 % (175 / 43 / 24) | Set de ajuste, conteo manual. TIP y NEO coinciden con la suma de "ingresos reales" de la Referencia diaria entre jul. y sep. (8 + 15 + 20 = 43; 5 + 9 + 10 = 24) |
| Gravedad 1..5 | 20 % cada una | 25,5 / 32,1 / 21,2 / 14,6 / 6,5 % (82 / 103 / 68 / 47 / 21) | Base completa (321). En el set de ajuste, por conteo manual, 65 / 79 / 50 / 34 / 14; por diferencia, el de validación queda en 17 / 24 / 18 / 13 / 7 = 79 ✓. Los pesos de generación eran 30/30/20/15/5 |
| Días por gravedad 1..5 | 1 / 5 / 10 / 20 / 30 | 1 / 5 / 10 / 20 / 30 | Hoja Criterios (supuesto "editable"): coinciden |
| Origen | No es un parámetro (D16) | Guardia 170, Consultorio 51, Derivación 21 (70,2 / 21,1 / 8,7 %) | Set de ajuste, conteo manual; los pesos de generación eran 70/20/10 |

Los conteos manuales son del **set de ajuste** (pacientes 1 a 242, ingresos entre el 01/07 y el 30/09/2026, 92 días) y se confirman con la planilla en la validación.

- **Medias entre arribos:** ya no son provisorias. Vienen de SIMIO (CLAUDE.md §6) y no modelan el horario de 08 a 18 de los consultorios.
  - Dan 2,73 llegadas/día en total, contra 2,63 del set de ajuste (242/92).
  - Reparten los orígenes 50,5 / 28,2 / 21,3 %, mientras que el conteo de arriba da 70,2 / 21,1 / 8,7 %. Como el sector y la gravedad no dependen del origen (D16), en las salidas solo influye la tasa total.

### 5.3 `LibreriaDeRutinasInternacion`

```
campo random ← new Random(Parametros.semillaReplica())   // propio de la librería, con semilla (D23)

tiempoInicial()            → 0.0                          // público y sin parámetros: lo invoca el XML
tiempoEntreArribos(origen) → media(origen) si no ARRIBOS_EXPONENCIALES
                             si no, −media(origen) · ln(1 − U)
sectorRequerido()          → discreta(P_SECTOR) + 1
gravedad()                 → si SECUENCIA_GRAVEDAD_PRUEBA ≠ nulo: el siguiente valor de la secuencia (cíclico, sin sortear)
                             si no, discreta(P_GRAVEDAD) + 1
diasInternacion(g)         → DIAS_POR_GRAVEDAD[g − 1]     // hoy no consume números aleatorios
discreta(p[])              → U ; acumular F ; devolver el primer i con U < F_i
```

Cada arribo sortea siempre en el mismo orden: próximo arribo, sector y gravedad. La cantidad de sorteos por paciente no depende de las camas, así que, con la misma semilla, todos los escenarios ven exactamente los mismos pacientes (números aleatorios comunes, D23). Si después la internación pasa a ser aleatoria, esa sincronía se pierde y convendría usar un `Random` por variable.

**Modo determinístico para verificar:** `ARRIBOS_EXPONENCIALES = false`, junto con vectores degenerados (por ejemplo `P_GRAVEDAD = {0,0,1,0,0}`), vuelve toda la corrida determinística sin agregar código. `PruebaDeterministica` tiene dos casos con una cama por sector:
- `una-gravedad`: solo gravedad 2, con el sector sorteado.
- `traslado`: gravedades en secuencia fija 1, 3, 1, 3… (`SECUENCIA_GRAVEDAD_PRUEBA = {1, 3}`, un parámetro solo para pruebas) y sector fijo en PED. Es totalmente determinística. `CorridasDeProduccion` pone la secuencia en `null`.

### 5.4 Chequeo de carga

λ total = 24/17,43 + 24/31,18 + 24/41,24 ≈ 2,73 pacientes/día (medias de SIMIO), repartido con `P_SECTOR`:

| Sector | λ (pacientes/día) | E[estadía] con la gravedad global | Carga ofrecida (camas) | Camas |
|---|---|---|---|---|
| PED | 2,73 × 0,50 ≈ 1,36 | 13,2 días | **≈ 18,0** | 12 |
| TIP | 2,73 × 0,30 ≈ 0,82 | 13,2 días | **≈ 10,8** | 4 |
| NEO | 2,73 × 0,20 ≈ 0,55 | 13,2 días | ≈ 7,2 | 10 |

E[estadía] = 0,2 · (1 + 5 + 10 + 20 + 30) = 13,2 días. La carga ofrecida supone que todos se internan. En realidad los de gravedad 5 sin cama se derivan y los de gravedad 1 se trasladan, así que la carga efectiva es menor.

**PED y TIP están sobrecargados: TIP recibe casi el triple de lo que sus camas atienden.** NEO trabaja cerca del 72 %. La cola no se estabiliza y la espera de los pacientes de gravedad 1, que tienen la menor prioridad, crece con el horizonte. Por eso las salidas 6 y 11 dependen del largo de la corrida. Las corridas de producción lo confirman: la utilización da 93,5 % en PED, 98,9 % en TIP y 65,3 % en NEO, y la cola tiene 79,9 pacientes en promedio.

La propia base no cumple su nota "Coherencia de las camas": el **20/07/2026 a las 19:26 entra el paciente 38 y PED queda con 13 internados a la vez**:

| Pacientes internados en PED en ese momento | Cantidad |
|---|---|
| 4, 5, 12, 15, 21, 23, 27, 28, 29, 32, 35, 36 | 12 |
| + 38 | 13 |

Hay que resolverlo antes de validar. Puede que la base de PED sea mayor a 12 camas o que los días por gravedad sean distintos en PED (ver §8).

---

## 6. Réplicas y corridas de producción

`ProgramaPrincipal` hace una sola corrida y no se modifica. Las réplicas las maneja una clase propia (D24):

```
CorridasDeProduccion.main():
    para cada escenario e en ESCENARIOS:              // hoy solo "base" (CAMAS = {12, 4, 10}); los demás, sin definir
        Parametros.CAMAS ← e.camas ;  Parametros.escenarioActual ← e.nombre
        para r ← 0 .. REPLICAS − 1:
            Parametros.replicaActual ← r ;  Parametros.TRAZA ← falso
            redirigir System.out a un sumidero        // la traza de des/ no se puede apagar
            ProgramaPrincipal.main(new String[0])     // relee el XML, crea todo de nuevo, corre y reporta
            restaurar System.out
        para cada salida: media, desvío s, IC 95 % = media ± t(0,975; n−1) · s / √n
                          mínimo, máximo, P2,5 y P97,5 de las réplicas
        imprimir la tabla y exportar un CSV para el informe
```

- **Dos medidas distintas por salida.** El IC 95 % es de la **media** y sirve para comparar medias. El mínimo, el máximo y los percentiles describen cuánto varía **una réplica**.
- **Cálculo de los percentiles:** interpolación lineal en la posición (n − 1)·p, el método 7 de Hyndman y Fan. Es el mismo que usa PERCENTIL.INC de Excel. Con 30 réplicas, P2,5 queda entre el 1.º y el 2.º valor ordenado y P97,5 entre el 29.º y el 30.º.
- **`resumen.csv`** agrega las columnas `minimo;maximo;p2_5;p97_5` después de `n`, así que las columnas que ya existían no se mueven.
- **`ComparacionConSimio`** corre las mismas réplicas (mismas semillas) y, para cada salida con valor de SIMIO, indica si ese valor cae dentro de [P2,5; P97,5] de DESKit, extremos incluidos.
  - Los valores de SIMIO se cargan en `VALORES_SIMIO_BASE`, en las unidades de DESKit; una salida sin dato se deja en NaN. Hoy tiene los 13 valores de 1 corrida interactiva de SIMIO de 365 días.
  - También calcula las llegadas esperadas en la ventana, T · Σ 1/media(origen) ≈ 995,95. Verifica que el IC de la media de DESKit las contenga y muestra cuánto se aparta SIMIO.
  - Este rango sirve para un resultado de SIMIO de **una sola corrida**. Si el valor de SIMIO es la media de varias réplicas, corresponde compararlo con el IC de la media.

- Cada llamada a `main` crea de nuevo el configurador, el modelo, los contadores, la librería y la FEL, porque `crearComponentesDependientes()` reasigna los campos estáticos. Nuestras clases no guardan estado estático entre corridas, salvo `Parametros` y `RegistroDeReplicas`, que lo guardan a propósito.
- `GeneradorDeReportesInternacion.run` imprime las 11 salidas y además las guarda en `RegistroDeReplicas` con la etiqueta `(escenarioActual, replicaActual)`.

---

## 7. Decisiones

| # | Decisión | Tipo | Estado |
|---|---|---|---|
| D1 | Paquete `internacion` con subpaquetes `estadodelsistema`, `eventos`, `componentespropios` y `experimentos` (patrón del ejemplo de la cátedra) | ID | Propuesta |
| D2 | Una sola clase `Sector` con tres instancias: las fichas del MD son idénticas y el MC ya las generaliza en Sector | ID | Propuesta |
| D3 | El Sector guarda la lista de sus pacientes internados, en reemplazo de la Cama excluida. Hace falta para "la cama liberada" de la remoción y para encontrar al paciente de gravedad 1 a trasladar | DM | **Cerrada** (CLAUDE.md §6) |
| D4 | Paciente suma los atributos que las rutinas usan y el MD no declara: `diasInternacion`, `tiempoInicioInternacion` y `pasoPorSemet`. `AutorizaTraslado` no se modela (D14) | DM | Propuesta (hay que agregarlos al MD) |
| D5 | TieneCama, EnEspera y Destino (tabla lateral) se reemplazan por `lifecyclePhase` con los estados del diagrama del Paciente del MC. Destino es una variable de ruteo de SIMIO | ID | Propuesta |
| D6 | `tipoEgreso` es un entero con los códigos 0–3 de la tabla lateral, no un String. El "Derivado" de la rutina del HN es el código 3 | AE | Propuesta |
| D7a | Dar alta, Trasladar, Derivar y Recibir paciente duran 0. El informe dice que la derivación es inmediata y que la cama queda libre en el mismo instante del egreso | AE | Propuesta |
| D7b | Entrar al sistema, Ingresar paciente, Encolar y Desencolar duran 0. Ningún documento lo dice | DM | **Cerrada** (CLAUDE.md §6) |
| D8 | Solo dos eventos del MD son subclases de `Evento` (`EventoArriboPaciente` y `EventoFinInternacion`), más `EventoInicioSimulacion` para el arranque. El resto son pasos, por R1, R2, R4 y R5 | ID | Propuesta (depende de D7) |
| D9 | `EventoInicioSimulacion` con salto 0 arranca los tres flujos de arribo, porque el XML admite un solo evento inicial | ID | Propuesta |
| D10 | Una única clase de arribo con el origen como parámetro: el MD tiene un solo evento "Inicio entrada al sistema" y el origen es un atributo del Paciente | ID | Propuesta |
| D11 | Clase base `EventoInternacion`: hace los casts, actualiza las áreas antes de tocar el estado y concentra las rutinas de las entidades permanentes, para que cada una se escriba una vez (R4) | ID | Propuesta |
| D12 | Cancelación lógica: el `EventoFinInternacion` de un paciente trasladado no hace nada al ejecutarse, porque `ListaDeEventos` no permite quitar eventos y `des/` no se toca | ID | Propuesta |
| D13 | Las remociones y los traslados de `revisarCamas` se ejecutan en el mismo instante, sin agendar eventos con salto 0 (el MD dice "Programar Finaliza la Remoción en t"). Da el mismo resultado y evita empates en la FEL | ID | Propuesta |
| D14 | Traslado, dentro de `revisarCamas`: si no hay camas libres y hay pacientes de gravedad 2–4 del sector en la cola, se traslada al internado de gravedad 1 con menor orden y se vuelve a revisar. No hay autorización de traslado (se eliminaron `autorizaTraslado` y `P_AUTORIZA_TRASLADO`) | DM | **Cerrada** (fuente SIMIO; CLAUDE.md §6) |
| D15 | Remoción, dentro de `revisarCamas`, que se llama después de cada alta, de cada ingreso a cama y de cada incorporación a la cola: si hay cama libre y pacientes del sector en la cola, se interna al de mayor gravedad (a igual gravedad, al de menor orden) | DM | **Cerrada** (fuente SIMIO; CLAUDE.md §6) |
| D16 | La gravedad sigue una distribución global (el MC tiene una sola entrada de probabilidad de gravedad 1 a 5). El sector no depende del origen (SIMIO lo asigna en el proceso común `arriboPacienteGeneral`) | AE | **Cerrada** (valores de SIMIO; CLAUDE.md §6) |
| D17 | Los días de internación dependen solo de la gravedad (criterios de la base y SIMIO) y son determinísticos | AE | **Cerrada** (valores de SIMIO; CLAUDE.md §6) |
| D18 | No se modelan los "2 puestos de atención SEMET" de la base: en el MC el SEMET es solo una cola | DM | **Cerrada** (CLAUDE.md §6) |
| D19 | El estado inicial es vacío, porque la base no tiene pacientes anteriores al 01/07 (aunque la Referencia diaria muestra TIP al 85,4 % ese día) | AE | **Cerrada** (CLAUDE.md §6) |
| D20 | La unidad de tiempo es el día, como en la base y los días de internación. SIMIO usa horas, así que el reporte muestra la espera también en horas | ID | Propuesta |
| D21 | El fin se configura por "cantidad" con `alcanzoHorizonte()`, para que el horizonte esté solo en `Parametros` | ID | Propuesta |
| D22 | Ventana de medición `[calentamiento, horizonte)`: se recortan las áreas y se descartan los registros fuera de ella | ID | Propuesta |
| D23 | Un único `Random` en la librería, con semilla = base + réplica, y las mismas semillas en todos los escenarios (números aleatorios comunes) | ID | Propuesta |
| D24 | Las réplicas las corre una clase propia que llama a `ProgramaPrincipal.main()` una vez por réplica y silencia la traza | ID | Propuesta |
| D25 | Los atributos-contador del MD (`Sector.cantidadPacientesInternados` y `HN.cantidadPacientesRecibidos`) quedan en las entidades y también se acumulan en los contadores, porque el reporte solo ve los contadores. La duplicación sirve como control cruzado | ID | Propuesta |
| D26 | Solo las entidades permanentes se registran con `agregarEntidad()`. `Sanatorio` implementa `mostrarEstadoEntidades()` | ID | Propuesta |
| D27 | Internados por sector = pacientes que ocupan una cama del sector dentro de la ventana, ya sea en forma directa o desde la cola | AE | Propuesta |
| D28 | "Esperaron en el SEMET" = pacientes que entraron a la cola dentro de la ventana. Incluye a los que salen en el mismo instante por un traslado y a los que siguen esperando al final (igual que `pasoPorSEMET` en SIMIO) | AE | **Cerrada** (coincide con el informe, sección d; CLAUDE.md §6) |
| D29 | El tiempo promedio de espera se calcula sobre los pacientes que salieron de la cola dentro de la ventana. Los que siguen esperando se informan aparte | AE | **Cerrada** (igual que `salidaPromedioEspera` = HoldingTime promedio de `semet` en SIMIO; CLAUDE.md §6) |
| D30 | % sin espera = ingresos directos / llegadas totales × 100 (el denominador incluye a los derivados) | AE | **Cerrada** (CLAUDE.md §6) |
| D31 | La utilización y la longitud de la cola se ponderan en el tiempo (MC: "cantidad promedio de camas ocupadas") | AE | Propuesta |
| D-EQ1…5 | Equivalencias de §2.3 | DM | **Cerrada** (CLAUDE.md §6) |

Cuando el equipo confirme una decisión, pasa a "Decisiones cerradas" en `CLAUDE.md`.

---

## 8. Ajustes que este diseño le pide al MD

- Declarar las equivalencias D-EQ1 a D-EQ5 en las dos fichas de cada par.
- **Paciente:**
  - agregar los atributos de D4;
  - agregar eventos de salida por traslado y por derivación, equivalentes a Sector · Finaliza traslado y a HN · Finaliza la recepción. El ciclo de vida de una transitoria termina con un evento primario, y hoy su ficha solo tiene el alta;
  - unificar el tipo de `tipo de egreso` (D6).
- **Sectores:** agregar el atributo "Pacientes internados" (D3) y completar las rutinas que faltan. Las de §3.3 y §3.4 pueden servir de base.
- **Cola SEMET:** completar "Eventos asociados" en sus dos rutinas. Sacar la regla de traslado de "Finalizar la Incorporación" y documentarla como revisión de camas (D14 y D15, cerradas).
- **Pediatría:** resolver la inconsistencia de la base que muestra §5.4 (13 internados a la vez con 12 camas).

## 9. Lo que sigue pendiente (no lo resuelve este diseño)

- Decidir si se modela el horario de los consultorios (las medias de SIMIO no lo hacen).
- Justificar en el informe la cantidad de réplicas (30) con algún criterio de precisión. El horizonte (365) y el calentamiento (0) ya están cerrados.
- Explicar las 3 salidas de SIMIO que caen fuera de P2,5–P97,5 de DESKit: internados en PED, derivados y utilización de TIP (CLAUDE.md §7.4). Para comparar medias con el IC hacen falta réplicas de SIMIO, no una corrida.
- Revisar en la validación `P_SECTOR` y `P_GRAVEDAD` contra la base (§5.2).
- Definir los escenarios experimentales. El objetivo habla de "alternativas de gestión y cambios en la disponibilidad de recursos". Un candidato sería permitir que un paciente de gravedad 5 sin cama desplace a uno de gravedad 1 en lugar de ser derivado, pero no figura en el MC.
- Definir el procedimiento de validación con el set de octubre (79 pacientes) y la ocupación real de NEO y TIP.
