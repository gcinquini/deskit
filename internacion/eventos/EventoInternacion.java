package internacion.eventos;

import des.ContadoresEstadisticos;
import des.EstadoDelSistema;
import des.Evento;
import des.LibreriaDeRutinas;
import des.ListaDeEventos;
import internacion.componentespropios.ContadoresEstadisticosInternacion;
import internacion.componentespropios.LibreriaDeRutinasInternacion;
import internacion.componentespropios.Parametros;
import internacion.estadodelsistema.Codigos;
import internacion.estadodelsistema.Paciente;
import internacion.estadodelsistema.Sanatorio;
import internacion.estadodelsistema.Sector;

/**
 * Plantilla común de las rutinas de evento y procedimientos compartidos (D11).
 *
 * rutinaDeEvento hace los casts y actualiza las áreas de los contadores antes de
 * tocar el estado; después delega en ejecutar(). Los procedimientos compartidos
 * son las rutinas de las entidades permanentes del MD, escritas una sola vez (R4).
 *
 * D7b (cerrada): Entrar al sistema, Ingresar paciente, Encolar y Desencolar
 * duran 0, así que su evento primario de fin se resuelve en el mismo instante,
 * dentro de la rutina que los inicia (R5). D7a: lo mismo para Dar alta,
 * Trasladar, Derivar y Recibir paciente (el informe los describe como inmediatos).
 */
public abstract class EventoInternacion extends Evento {

	protected EventoInternacion(double saltoDeTiempo) {
		super(saltoDeTiempo);
	}

	@Override
	public final void rutinaDeEvento(EstadoDelSistema modelo, ContadoresEstadisticos contadores,
			ListaDeEventos eventos, LibreriaDeRutinas libreria) {
		Sanatorio m = (Sanatorio) modelo;
		ContadoresEstadisticosInternacion c = (ContadoresEstadisticosInternacion) contadores;
		LibreriaDeRutinasInternacion lib = (LibreriaDeRutinasInternacion) libreria;
		double t = getTiempoDeOcurrencia();

		// SIEMPRE antes de cambiar el estado: el estado actual rige desde el evento anterior.
		c.actualizarAreas(t, m.ocupadasPorSector(), m.getCola().cantidadPacientes());

		ejecutar(m, c, eventos, lib, t);

		if (Parametros.TRAZA) {
			m.mostrarEstadoEntidades();
		}
	}

	protected abstract void ejecutar(Sanatorio m, ContadoresEstadisticosInternacion c, ListaDeEventos eventos,
			LibreriaDeRutinasInternacion lib, double t);

	// ------------------------------------------------------------------
	// Procedimientos compartidos (docs/diseno-deskit.md §3.4)
	// ------------------------------------------------------------------

	/**
	 * [Sector · Comienza ingreso paciente · ES] + [Sector · Finaliza ingreso paciente · EP]
	 * + [Paciente · inicio de internación · ES].
	 * D-EQ4 (cerrada): Paciente · inicio de internación ≡ Sector · Comienza ingreso.
	 */
	protected static void ingresarEnCama(Sanatorio m, ContadoresEstadisticosInternacion c, ListaDeEventos eventos,
			double t, Paciente p, Sector s, boolean directo) {
		s.ingresar(p);
		p.setTiempoInicioInternacion(t);
		p.setLifecyclePhase(Codigos.FASE_INTERNADO);
		c.registrarInternacion(t, s.getCodigo(), directo);
		traza("El MODELO interna a " + p.descripcion() + " en " + s.getId()
				+ (directo ? " (ingreso directo)" : " (desde la Cola SEMET)") + " por " + p.getDiasInternacion()
				+ " días.");
		eventos.agregar(new EventoFinInternacion(p.getDiasInternacion(), p)); // R6: "Fin de internación en t + t1"
	}

	/**
	 * [Sector · Comienza derivación · ES] ≡ [HN · Inicio de recepción · ES] (D-EQ3, cerrada);
	 * [Sector · Finalizar derivación · EP] ≡ [HN · Finaliza la recepción · EP] (D-EQ2, cerrada).
	 * Rutina del MD del Hospital de Niños.
	 */
	protected static void derivar(Sanatorio m, ContadoresEstadisticosInternacion c, double t, Paciente p, Sector s) {
		m.getHospital().recibir(p); // cantidadPacientesRecibidos++ ; tipoEgreso = DERIVACION
		p.setLifecyclePhase(Codigos.FASE_SALIENDO); // "El Paciente sale del sistema"
		c.registrarDerivacion(t, s.getCodigo());
		traza("El MODELO deriva a " + p.descripcion() + " al Hospital de Niños: " + s.getId()
				+ " no tiene camas libres.");
		// [HN · Inicio de espera · ES]: el HN queda disponible, sin cambio de estado.
	}

	/**
	 * [Cola · Finalizar la Incorporación de un Paciente · EP] + [Paciente · inicio de espera · ES].
	 * Rutina del MD de la Cola SEMET, sin la regla de traslado: esa regla pasó a
	 * revisarCamas (D14 cerrada, SIMIO), que el llamador invoca después de incorporar.
	 * D-EQ5 (cerrada): Paciente · inicio de espera ≡ Cola · Incorporar un Paciente.
	 */
	protected static void finalizarIncorporacion(Sanatorio m, ContadoresEstadisticosInternacion c, double t,
			Paciente p) {
		// [Cola · Fin de Espera · ES]: sin cambio de estado.
		p.setTiempoInicioEspera(t);
		p.setLifecyclePhase(Codigos.FASE_EN_ESPERA);
		p.setPasoPorSemet(true);
		m.getCola().incorporar(p);
		c.registrarIngresoACola(t, p.getSectorRequerido()); // D28 (cerrada, informe SIMIO): antes de revisarCamas
		traza("El MODELO incorpora a " + p.descripcion() + " a la Cola SEMET: "
				+ Codigos.nombreSector(p.getSectorRequerido()) + " no tiene camas libres.");
		// [Cola · Inicio de Espera · ES]: sin cambio de estado.
	}

	/**
	 * D14 y D15 (cerradas, fuente SIMIO): revisión de camas de un sector. Se llama
	 * después de cada alta, de cada ingreso a cama y de cada incorporación a la cola.
	 * <ul>
	 * <li>Si hay cama libre y pacientes del sector en la cola, remueve al de mayor
	 * gravedad (a igual gravedad, al de menor orden) y lo interna.</li>
	 * <li>Si no hay camas libres y hay pacientes de gravedad 2 a 4 del sector
	 * esperando, traslada al internado de gravedad 1 con menor orden.</li>
	 * </ul>
	 * Después de cada acción vuelve a revisar. La vuelta del bucle tras una remoción
	 * es la revisión "después de cada ingreso a cama" para los ingresos desde la
	 * cola. Termina porque cada acción quita un paciente de la cola o un internado
	 * de gravedad 1.
	 */
	protected static void revisarCamas(Sanatorio m, ContadoresEstadisticosInternacion c, ListaDeEventos eventos,
			double t, Sector s) {
		while (true) {
			if (s.hayCamaLibre()) {
				if (!m.getCola().hayPacientesDelSector(s.getCodigo())) {
					return;
				}
				finalizarRemocion(m, c, eventos, t, s); // remueve e interna: se vuelve a revisar
			} else {
				if (!m.getCola().hayPacientesGravesDelSector(s.getCodigo())) {
					return;
				}
				Paciente q = s.buscarTrasladable();
				if (q == null) {
					return;
				}
				trasladar(c, t, q, s); // libera una cama: se vuelve a revisar
			}
		}
	}

	/** [Sector · Comienza traslado paciente · ES] + [Sector · Finaliza traslado paciente · EP]. */
	protected static void trasladar(ContadoresEstadisticosInternacion c, double t, Paciente q, Sector s) {
		s.egresar(q);
		q.setTipoEgreso(Codigos.EGRESO_TRASLADO);
		q.setLifecyclePhase(Codigos.FASE_SALIENDO);
		c.registrarTraslado(t, s.getCodigo());
		traza("El MODELO traslada a " + q.descripcion() + " fuera de los sectores modelados y libera su cama en "
				+ s.getId() + ".");
		// Su EventoFinInternacion sigue en la FEL y se ignora al ejecutarse (D12).
	}

	/**
	 * [Cola · Remueve un Paciente · ES] + [Cola · Finaliza la Remoción de un Paciente · EP].
	 * Rutina del MD de la Cola SEMET. Solo la invoca revisarCamas (D15 cerrada, SIMIO).
	 * Se ejecuta en el mismo instante, sin agendar un evento con salto 0 (D13).
	 */
	protected static void finalizarRemocion(Sanatorio m, ContadoresEstadisticosInternacion c, ListaDeEventos eventos,
			double t, Sector s) {
		// [Cola · Fin de Espera · ES]: sin cambio de estado.
		Paciente p = m.getCola().removerPrioritario(s.getCodigo());
		if (p == null) {
			throw new IllegalStateException("Remoción sin pacientes de " + s.getId() + " en la cola");
		}
		p.setTiempoFinEspera(t);
		double espera = t - p.getTiempoInicioEspera(); // "Tiempo de espera = t − Tiempo de inicio de espera"
		c.registrarFinEspera(t, espera); // D29 (cerrada): como el HoldingTime de semet en SIMIO, al salir de la cola
		traza("El MODELO remueve de la Cola SEMET a " + p.descripcion() + " tras esperar " + espera + " días.");
		ingresarEnCama(m, c, eventos, t, p, s, false); // "Tiempo de inicio de internación = t", "Programar Fin de internación en t + t1"
		// [Cola · Inicio de Espera · ES]: sin cambio de estado.
	}

	protected static void traza(String mensaje) {
		if (Parametros.TRAZA) {
			System.out.println("\t\t-- " + mensaje);
		}
	}
}
