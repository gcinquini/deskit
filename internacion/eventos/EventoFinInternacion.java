package internacion.eventos;

import des.ListaDeEventos;
import internacion.componentespropios.ContadoresEstadisticosInternacion;
import internacion.componentespropios.LibreriaDeRutinasInternacion;
import internacion.estadodelsistema.Codigos;
import internacion.estadodelsistema.Paciente;
import internacion.estadodelsistema.Sanatorio;
import internacion.estadodelsistema.Sector;

/**
 * [Paciente · Fin de internación · EP] ≡ [Sector · Finaliza egreso paciente · EP]
 * (A CONFIRMAR D-EQ1). Rutina única (R4), con la lógica del Sector. Se agenda en
 * t + días de internación (R6).
 */
public class EventoFinInternacion extends EventoInternacion {

	private final Paciente paciente;

	public EventoFinInternacion(double saltoDeTiempo, Paciente paciente) {
		super(saltoDeTiempo);
		this.paciente = paciente;
	}

	public Paciente getPaciente() {
		return paciente;
	}

	@Override
	protected void ejecutar(Sanatorio m, ContadoresEstadisticosInternacion c, ListaDeEventos eventos,
			LibreriaDeRutinasInternacion lib, double t) {
		if (paciente.getTipoEgreso() != Codigos.EGRESO_EN_SISTEMA) {
			// D12: evento obsoleto. El paciente ya fue trasladado y ListaDeEventos no permite quitar eventos.
			traza("El MODELO ignora el fin de internación de " + paciente.getId() + ": ya egresó por "
					+ Codigos.nombreEgreso(paciente.getTipoEgreso()) + ".");
			return;
		}
		Sector s = m.sector(paciente.getSectorRequerido());

		// [Sector · Comienza egreso paciente · ES] + [Sector · Finaliza egreso paciente · EP] (D7a: Dar alta dura 0)
		s.egresar(paciente);
		paciente.setTipoEgreso(Codigos.EGRESO_ALTA);
		paciente.setLifecyclePhase(Codigos.FASE_SALIENDO);
		c.registrarAlta(t, s.getCodigo());
		traza("El MODELO da el alta a " + paciente.descripcion() + " y libera su cama en " + s.getId() + ".");

		// A CONFIRMAR D15: el alta dispara la remoción si hay pacientes de este sector esperando.
		if (m.getCola().hayPacientesDelSector(s.getCodigo())) {
			finalizarRemocion(m, c, eventos, t, s);
		}
	}
}
