package internacion.estadodelsistema;

import des.Entity;

/**
 * Entidad transitoria Paciente (ficha Paciente del MD).
 * La fase del ciclo de vida (lifecyclePhase de Entity) toma los estados del
 * diagrama del Paciente del MC (D5).
 */
public class Paciente extends Entity {

	/** Correlativo de llegada. Resuelve empates por orden de llegada (tabla lateral del MD). */
	private final int orden;
	private final int origen;
	private int sectorRequerido;
	private int gravedad;
	private double tiempoArribo;
	private double tiempoInicioEspera = -1;
	private double tiempoFinEspera = -1;
	private int tipoEgreso = Codigos.EGRESO_EN_SISTEMA;

	// D4: atributos que usan las rutinas del MD y que el MD no declara.
	private double diasInternacion;
	private double tiempoInicioInternacion = -1;
	private boolean autorizaTraslado;
	private boolean pasoPorSemet;

	public Paciente(int orden, int origen) {
		super("P" + orden, Codigos.FASE_INGRESANDO);
		this.orden = orden;
		this.origen = origen;
	}

	public int getOrden() {
		return orden;
	}

	public int getOrigen() {
		return origen;
	}

	public int getSectorRequerido() {
		return sectorRequerido;
	}

	public void setSectorRequerido(int sectorRequerido) {
		this.sectorRequerido = sectorRequerido;
	}

	public int getGravedad() {
		return gravedad;
	}

	public void setGravedad(int gravedad) {
		this.gravedad = gravedad;
	}

	public double getTiempoArribo() {
		return tiempoArribo;
	}

	public void setTiempoArribo(double tiempoArribo) {
		this.tiempoArribo = tiempoArribo;
	}

	public double getTiempoInicioEspera() {
		return tiempoInicioEspera;
	}

	public void setTiempoInicioEspera(double tiempoInicioEspera) {
		this.tiempoInicioEspera = tiempoInicioEspera;
	}

	public double getTiempoFinEspera() {
		return tiempoFinEspera;
	}

	public void setTiempoFinEspera(double tiempoFinEspera) {
		this.tiempoFinEspera = tiempoFinEspera;
	}

	public int getTipoEgreso() {
		return tipoEgreso;
	}

	public void setTipoEgreso(int tipoEgreso) {
		this.tipoEgreso = tipoEgreso;
	}

	public double getDiasInternacion() {
		return diasInternacion;
	}

	public void setDiasInternacion(double diasInternacion) {
		this.diasInternacion = diasInternacion;
	}

	public double getTiempoInicioInternacion() {
		return tiempoInicioInternacion;
	}

	public void setTiempoInicioInternacion(double tiempoInicioInternacion) {
		this.tiempoInicioInternacion = tiempoInicioInternacion;
	}

	public boolean isAutorizaTraslado() {
		return autorizaTraslado;
	}

	public void setAutorizaTraslado(boolean autorizaTraslado) {
		this.autorizaTraslado = autorizaTraslado;
	}

	public boolean isPasoPorSemet() {
		return pasoPorSemet;
	}

	public void setPasoPorSemet(boolean pasoPorSemet) {
		this.pasoPorSemet = pasoPorSemet;
	}

	/** Texto corto para la traza. */
	public String descripcion() {
		return getId() + " (" + Codigos.nombreOrigen(origen) + ", " + Codigos.nombreSector(sectorRequerido)
				+ ", gravedad " + gravedad + ")";
	}

	@Override
	public void showState() {
		System.out.println("Paciente ID: " + getId() + " | Fase: " + getLifecyclePhase() + " | Origen: "
				+ Codigos.nombreOrigen(origen) + " | Sector: " + Codigos.nombreSector(sectorRequerido)
				+ " | Gravedad: " + gravedad + " | Egreso: " + Codigos.nombreEgreso(tipoEgreso));
	}
}
