package internacion.estadodelsistema;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import des.Entity;

/**
 * Entidad permanente Sector (fichas Pediatría, Terapia Intensiva y Neonatología
 * del MD). Una sola clase con tres instancias (D2): las fichas son idénticas y
 * el MC las generaliza en Sector.
 */
public class Sector extends Entity {

	private final int codigo;
	private final int cantidadCamas;
	private int camasDisponibles;
	private int camasOcupadas;
	/** Acumulado del MD. También se acumula en los contadores (D25). */
	private int cantidadPacientesInternados;

	// A CONFIRMAR D3: lista de internados en orden de ingreso. Reemplaza a la Cama
	// excluida; la necesitan la remoción ("cama liberada") y el traslado.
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

	/** Sector · Comienza ingreso (ES) + Finaliza ingreso (EP). */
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

	/** Libera la cama de un paciente internado (alta o traslado). */
	public void egresar(Paciente p) {
		if (!internados.remove(p)) {
			throw new IllegalStateException("Egreso de un paciente no internado en " + getId() + ": " + p.getId());
		}
		camasOcupadas--;
		camasDisponibles++;
		verificarInvariantes();
	}

	/**
	 * Paciente de gravedad 1 autorizado a trasladarse.
	 * A CONFIRMAR D14: si hay varios, el de internación más antigua (el primero de
	 * la lista, que está en orden de ingreso).
	 */
	public Paciente buscarTrasladable() {
		for (Paciente p : internados) {
			if (p.getGravedad() == 1 && p.isAutorizaTraslado()) {
				return p;
			}
		}
		return null;
	}

	/** Función del MD: valor instantáneo, se usa en la traza. La salida del MC está ponderada en el tiempo (D31). */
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
