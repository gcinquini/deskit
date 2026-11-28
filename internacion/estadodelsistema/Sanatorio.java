package internacion.estadodelsistema;

import des.Entity;
import des.EstadoDelSistema;
import internacion.componentespropios.Parametros;

/**
 * Estado del sistema: los tres sectores, la Cola SEMET y el Hospital de Niños.
 * Solo cambia el estado; las rutinas de evento agendan los eventos y actualizan
 * los contadores.
 */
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
		// D19 (confirmada con SIMIO): estado inicial vacío, sin pacientes internados ni en cola.
		// D26: solo se registran las entidades permanentes; los pacientes viven en la cola y en los sectores.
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

	/** No existe en des/ (D26): muestra el estado de las entidades permanentes. */
	public void mostrarEstadoEntidades() {
		for (Entity e : getEntidades()) {
			e.showState();
		}
	}
}
