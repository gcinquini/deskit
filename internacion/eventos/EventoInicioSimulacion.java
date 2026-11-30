package internacion.eventos;

import des.ListaDeEventos;
import internacion.componentespropios.ContadoresEstadisticosInternacion;
import internacion.componentespropios.LibreriaDeRutinasInternacion;
import internacion.estadodelsistema.Codigos;
import internacion.estadodelsistema.Sanatorio;


public class EventoInicioSimulacion extends EventoInternacion {

	// Constructor que exige el ConfiguradorXML para el evento inicial.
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
