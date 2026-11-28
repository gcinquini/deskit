package internacion.estadodelsistema;

import java.util.Iterator;
import java.util.LinkedList;
import java.util.ListIterator;

import des.Entity;

/**
 * Entidad permanente Cola SEMET (ficha Cola SEMET del MD). Una única cola para
 * los tres sectores, sin límite de tamaño, ordenada por gravedad descendente y,
 * a igual gravedad, por orden de llegada (suposiciones 3 y 4 del MC).
 *
 * D18 (cerrada): el SEMET es solo una cola; no tiene puestos de atención.
 */
public class ColaSemet extends Entity {

	private final LinkedList<Paciente> pacientesEnCola = new LinkedList<>();

	public ColaSemet() {
		super("SEMET");
	}

	/** Función del MD "Cantidad de Paciente". */
	public int cantidadPacientes() {
		return pacientesEnCola.size();
	}

	/** Ubica al paciente en la posición que le corresponde según su gravedad. */
	public void incorporar(Paciente p) {
		ListIterator<Paciente> it = pacientesEnCola.listIterator();
		while (it.hasNext()) {
			Paciente q = it.next();
			boolean pVaAntes = p.getGravedad() > q.getGravedad()
					|| (p.getGravedad() == q.getGravedad() && p.getOrden() < q.getOrden());
			if (pVaAntes) {
				it.previous();
				it.add(p);
				return;
			}
		}
		pacientesEnCola.addLast(p);
	}

	/**
	 * Quita al paciente de mayor gravedad que requiere el sector (a igual
	 * gravedad, el que llegó primero). Como la lista está ordenada, es el primero
	 * de ese sector.
	 */
	public Paciente removerPrioritario(int sector) {
		Iterator<Paciente> it = pacientesEnCola.iterator();
		while (it.hasNext()) {
			Paciente p = it.next();
			if (p.getSectorRequerido() == sector) {
				it.remove();
				return p;
			}
		}
		return null;
	}

	public boolean hayPacientesDelSector(int sector) {
		for (Paciente p : pacientesEnCola) {
			if (p.getSectorRequerido() == sector) {
				return true;
			}
		}
		return false;
	}

	/** Hay pacientes de gravedad 2 a 4 del sector esperando (condición de traslado, D14). */
	public boolean hayPacientesGravesDelSector(int sector) {
		for (Paciente p : pacientesEnCola) {
			if (p.getSectorRequerido() == sector && p.getGravedad() >= 2 && p.getGravedad() <= 4) {
				return true;
			}
		}
		return false;
	}

	public int cantidadPacientesDelSector(int sector) {
		int n = 0;
		for (Paciente p : pacientesEnCola) {
			if (p.getSectorRequerido() == sector) {
				n++;
			}
		}
		return n;
	}

	@Override
	public void showState() {
		System.out.println("Cola ID: " + getId() + " | Pacientes en espera: " + cantidadPacientes() + " (PED: "
				+ cantidadPacientesDelSector(Codigos.SECTOR_PED) + ", TIP: "
				+ cantidadPacientesDelSector(Codigos.SECTOR_TIP) + ", NEO: "
				+ cantidadPacientesDelSector(Codigos.SECTOR_NEO) + ")");
	}
}
