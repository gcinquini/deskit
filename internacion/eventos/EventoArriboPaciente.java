package internacion.eventos;

import des.ListaDeEventos;
import internacion.componentespropios.ContadoresEstadisticosInternacion;
import internacion.componentespropios.LibreriaDeRutinasInternacion;
import internacion.estadodelsistema.Paciente;
import internacion.estadodelsistema.Sanatorio;
import internacion.estadodelsistema.Sector;

public class EventoArriboPaciente extends EventoInternacion {

	private final int origen;

	public EventoArriboPaciente(double saltoDeTiempo, int origen) {
		super(saltoDeTiempo);
		this.origen = origen;
	}

	@Override
	protected void ejecutar(Sanatorio m, ContadoresEstadisticosInternacion c, ListaDeEventos eventos,
			LibreriaDeRutinasInternacion lib, double t) {
	
		eventos.agregar(new EventoArriboPaciente(lib.tiempoEntreArribos(origen), origen)); // R3

		Paciente p = new Paciente(m.nuevoOrden(), origen);
		p.setTiempoArribo(t);
		p.setSectorRequerido(lib.sectorRequerido());
		p.setGravedad(lib.gravedad());
		p.setDiasInternacion(lib.diasInternacion(p.getGravedad()));
		c.registrarLlegada(t);
		traza("El MODELO registra el arribo de " + p.descripcion() + ".");


		Sector s = m.sector(p.getSectorRequerido());
		if (s.hayCamaLibre()) {
			ingresarEnCama(m, c, eventos, t, p, s, true);
			revisarCamas(m, c, eventos, t, s);
		} else if (p.getGravedad() == 5) {
			derivar(m, c, t, p, s);
		} else {

			finalizarIncorporacion(m, c, t, p);
			revisarCamas(m, c, eventos, t, s); 
		}
	}
}
