package internacion.estadodelsistema;

import des.Entity;

/**
 * Entidad permanente Hospital de Niños (ficha del MD). Siempre tiene lugar
 * (suposición 1 del MC).
 */
public class HospitalDeNinos extends Entity {

	/** Atributo del MD. También se acumula en los contadores (D25). */
	private int cantidadPacientesRecibidos;

	public HospitalDeNinos() {
		super("HospitalDeNinos");
		this.cantidadPacientesRecibidos = 0;
	}

	/** Rutina del MD "Finaliza la recepción": suma uno y registra el egreso por derivación. */
	public void recibir(Paciente p) {
		cantidadPacientesRecibidos++;
		p.setTipoEgreso(Codigos.EGRESO_DERIVACION); // "Derivado" (D6)
	}

	/** Función del MD "Cantidad de pacientes derivados". */
	public int cantidadPacientesDerivados() {
		return cantidadPacientesRecibidos;
	}

	@Override
	public void showState() {
		System.out.println("Hospital ID: " + getId() + " | Pacientes recibidos: " + cantidadPacientesRecibidos);
	}
}
