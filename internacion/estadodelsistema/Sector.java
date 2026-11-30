package internacion.estadodelsistema;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import des.Entity;


public class Sector extends Entity {

	private final int codigo;
	private final int cantidadCamas;
	private int camasDisponibles;
	private int camasOcupadas;

	private int cantidadPacientesInternados;


	private final List<Paciente> internados = new ArrayList<>();

	public Sector(int codigo, int cantidadCamas) {
		super(Codigos.nombreSector(codigo));
		if (cantidadCamas < 0) {
			throw new IllegalArgumentException("Cantidad de camas negativa en " + Codigos.nombreSector(codigo));
		}
		this.codigo = codigo;
		this.cantidadCamas = cantidadCamas;
		this.camasDisponibles = cantidadCamas;
		this.camasOcupadas = 0;
		this.cantidadPacientesInternados = 0;
	}

	public int getCodigo() {
		return codigo;
	}

	public int getCantidadCamas() {
		return cantidadCamas;
	}

	public int getCamasDisponibles() {
		return camasDisponibles;
	}

	public int getCamasOcupadas() {
		return camasOcupadas;
	}

	public int getCantidadPacientesInternados() {
		return cantidadPacientesInternados;
	}

	public List<Paciente> getInternados() {
		return Collections.unmodifiableList(internados);
	}

	public boolean hayCamaLibre() {
		return camasDisponibles > 0;
	}

	// Sector · Comienza ingreso  + Finaliza ingreso
	public void ingresar(Paciente p) {
		if (!hayCamaLibre()) {
			throw new IllegalStateException("Ingreso sin cama libre en " + getId() + ": " + p.getId());
		}
		camasDisponibles--;
		camasOcupadas++;
		cantidadPacientesInternados++;
		internados.add(p);
		verificarInvariantes();
	}

	// Libera la cama de un paciente internado (alta o traslado).
	public void egresar(Paciente p) {
		if (!internados.remove(p)) {
			throw new IllegalStateException("Egreso de un paciente no internado en " + getId() + ": " + p.getId());
		}
		camasOcupadas--;
		camasDisponibles++;
		verificarInvariantes();
	}


	public Paciente buscarTrasladable() {
		Paciente elegido = null;
		for (Paciente p : internados) {
			if (p.getGravedad() == 1 && (elegido == null || p.getOrden() < elegido.getOrden())) {
				elegido = p;
			}
		}
		return elegido;
	}

	
	public double porcentajeUtilizacion() {
		return cantidadCamas == 0 ? 0.0 : 100.0 * camasOcupadas / cantidadCamas;
	}

	private void verificarInvariantes() {
		if (camasDisponibles + camasOcupadas != cantidadCamas || camasOcupadas != internados.size()
				|| camasDisponibles < 0) {
			throw new IllegalStateException("Invariante violada en " + getId() + ": disponibles=" + camasDisponibles
					+ ", ocupadas=" + camasOcupadas + ", internados=" + internados.size() + ", camas=" + cantidadCamas);
		}
	}

	@Override
	public void showState() {
		System.out.println("Sector ID: " + getId() + " | Camas: " + cantidadCamas + " | Ocupadas: " + camasOcupadas
				+ " | Disponibles: " + camasDisponibles + " | Internados acumulados: " + cantidadPacientesInternados
				+ " | Utilización instantánea: " + String.format("%.1f", porcentajeUtilizacion()) + "%");
	}
}
