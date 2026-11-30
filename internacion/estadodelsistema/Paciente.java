package internacion.estadodelsistema;

import des.Entity;


public class Paciente extends Entity {

	private final int orden;
	private final int origen;
	private int sectorRequerido;
	private int gravedad;
	private double tiempoArribo;
	private double tiempoInicioEspera = -1;
	private double tiempoFinEspera = -1;
	private int tipoEgreso = Codigos.EGRESO_EN_SISTEMA;


	private double diasInternacion;
	private double tiempoInicioInternacion = -1;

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
