package internacion.eventos;

import des.ListaDeEventos;
import internacion.componentespropios.ContadoresEstadisticosInternacion;
import internacion.componentespropios.LibreriaDeRutinasInternacion;
import internacion.estadodelsistema.Codigos;
import internacion.estadodelsistema.Paciente;
import internacion.estadodelsistema.Sanatorio;
import internacion.estadodelsistema.Sector;

/**
 * [Paciente · Inicio entrada al sistema · EP] (R1, R6). Una sola clase con el
 * origen como parámetro (D10). Su rutina programa el próximo arribo del mismo
 * origen (R3) y resuelve el Fin entrada al sistema en el mismo instante
 * (A CONFIRMAR D7b).
 */
public class EventoArriboPaciente extends EventoInternacion {

	private final int origen;

	public EventoArriboPaciente(double saltoDeTiempo, int origen) {
		super(saltoDeTiempo);
		this.origen = origen;
	}

	public int getOrigen() {
		return origen;
	}

	@Override
	protected void ejecutar(Sanatorio m, ContadoresEstadisticosInternacion c, ListaDeEventos eventos,
			LibreriaDeRutinasInternacion lib, double t) {
		// [Paciente · Inicio entrada al sistema · EP]
		eventos.agregar(new EventoArriboPaciente(lib.tiempoEntreArribos(origen), origen)); // R3

		Paciente p = new Paciente(m.nuevoOrden(), origen);
		p.setTiempoArribo(t);
		p.setSectorRequerido(lib.sectorRequerido());
		p.setGravedad(lib.gravedad());
		p.setDiasInternacion(lib.diasInternacion(p.getGravedad()));
		c.registrarLlegada(t, origen);
		traza("El MODELO registra el arribo de " + p.descripcion() + ".");

		// [Paciente · Fin entrada al sistema · EP] — A CONFIRMAR D7b: Entrar al sistema dura 0.
		Sector s = m.sector(p.getSectorRequerido());
		if (s.hayCamaLibre()) {
			ingresarEnCama(m, c, eventos, t, p, s, true);
			revisarCamas(m, c, eventos, t, s); // después de cada ingreso a cama (D14/D15 cerradas, SIMIO)
		} else if (p.getGravedad() == 5) {
			derivar(m, c, t, p, s);
		} else {
			// [Cola · Incorporar un Paciente · ES] — gravedad 1 a 4 sin cama.
			finalizarIncorporacion(m, c, t, p);
			revisarCamas(m, c, eventos, t, s); // después de cada incorporación a la cola (D14/D15 cerradas, SIMIO)
		}
	}
}
