package internacion.estadodelsistema;

import des.Entity;

public class HospitalDeNinos extends Entity {


	private int cantidadPacientesRecibidos;

	public HospitalDeNinos() {
		super("HospitalDeNinos");
		this.cantidadPacientesRecibidos = 0;
	}


	public void recibir(Paciente p) {
		cantidadPacientesRecibidos++;
		p.setTipoEgreso(Codigos.EGRESO_DERIVACION); 
	}

	public int cantidadPacientesDerivados() {
		return cantidadPacientesRecibidos;
	}

	@Override
	public void showState() {
		System.out.println("Hospital ID: " + getId() + " | Pacientes recibidos: " + cantidadPacientesRecibidos);
	}
}
