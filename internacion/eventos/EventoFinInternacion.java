package internacion.eventos;

import des.ListaDeEventos;
import internacion.componentespropios.ContadoresEstadisticosInternacion;
import internacion.componentespropios.LibreriaDeRutinasInternacion;
import internacion.estadodelsistema.Codigos;
import internacion.estadodelsistema.Paciente;
import internacion.estadodelsistema.Sanatorio;
import internacion.estadodelsistema.Sector;


public class EventoFinInternacion extends EventoInternacion {

	private final Paciente paciente;

	public EventoFinInternacion(double saltoDeTiempo, Paciente paciente) {
		super(saltoDeTiempo);
		this.paciente = paciente;
	}

	@Override
	protected void ejecutar(Sanatorio m, ContadoresEstadisticosInternacion c, ListaDeEventos eventos,
			LibreriaDeRutinasInternacion lib, double t) {
		if (paciente.getTipoEgreso() != Codigos.EGRESO_EN_SISTEMA) {

			traza("El MODELO ignora el fin de internación de " + paciente.getId() + ": ya egresó por "
					+ Codigos.nombreEgreso(paciente.getTipoEgreso()) + ".");
			return;
		}
		Sector s = m.sector(paciente.getSectorRequerido());

		s.egresar(paciente);
		paciente.setTipoEgreso(Codigos.EGRESO_ALTA);
		paciente.setLifecyclePhase(Codigos.FASE_SALIENDO);
		traza("El MODELO da el alta a " + paciente.descripcion() + " y libera su cama en " + s.getId() + ".");

		revisarCamas(m, c, eventos, t, s); 
	}
}
