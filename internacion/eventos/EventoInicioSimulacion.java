package internacion.eventos;

import des.ListaDeEventos;
import internacion.componentespropios.ContadoresEstadisticosInternacion;
import internacion.componentespropios.LibreriaDeRutinasInternacion;
import internacion.estadodelsistema.Codigos;
import internacion.estadodelsistema.Sanatorio;

/**
 * Evento solo de implementación (D9): el XML admite un único evento inicial y el
 * MC pide tres flujos de arribo, uno por origen. Se ejecuta en t = 0
 * (metodoTiempo = tiempoInicial) y agenda el primer arribo de cada origen.
 */
public class EventoInicioSimulacion extends EventoInternacion {

	/** Constructor que exige el ConfiguradorXML para el evento inicial. */
	public EventoInicioSimulacion(double saltoDeTiempo) {
		super(saltoDeTiempo);
	}

	@Override
	protected void ejecutar(Sanatorio m, ContadoresEstadisticosInternacion c, ListaDeEventos eventos,
			LibreriaDeRutinasInternacion lib, double t) {
		traza("El MODELO inicia los tres flujos de arribo (guardia, consultorio y derivación).");
		for (int origen = Codigos.ORIGEN_GUARDIA; origen <= Codigos.ORIGEN_DERIVACION; origen++) {
			eventos.agregar(new EventoArriboPaciente(lib.tiempoEntreArribos(origen), origen));
		}
	}
}
