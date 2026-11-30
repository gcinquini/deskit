package internacion.estadodelsistema;

import des.Entity;
import des.EstadoDelSistema;
import internacion.componentespropios.Parametros;


public class Sanatorio extends EstadoDelSistema {

	private Sector[] sectores;
	private ColaSemet cola;
	private HospitalDeNinos hospital;
	private int proximoOrden;

	@Override
	public void inicializar() {
		sectores = new Sector[Codigos.CANTIDAD_SECTORES];
		for (int codigo = 1; codigo <= Codigos.CANTIDAD_SECTORES; codigo++) {
			sectores[codigo - 1] = new Sector(codigo, Parametros.CAMAS[codigo - 1]);
			agregarEntidad(sectores[codigo - 1]);
		}
		cola = new ColaSemet();
		agregarEntidad(cola);
		hospital = new HospitalDeNinos();
		agregarEntidad(hospital);
		proximoOrden = 0;
	}

	public int nuevoOrden() {
		return ++proximoOrden;
	}

	public Sector sector(int codigo) {
		return sectores[codigo - 1];
	}

	public ColaSemet getCola() {
		return cola;
	}

	public HospitalDeNinos getHospital() {
		return hospital;
	}

	public int[] ocupadasPorSector() {
		int[] ocupadas = new int[Codigos.CANTIDAD_SECTORES];
		for (int i = 0; i < Codigos.CANTIDAD_SECTORES; i++) {
			ocupadas[i] = sectores[i].getCamasOcupadas();
		}
		return ocupadas;
	}


	public void mostrarEstadoEntidades() {
		for (Entity e : getEntidades()) {
			e.showState();
		}
	}
}
