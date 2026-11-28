package internacion.componentespropios;

import des.ContadoresEstadisticos;
import internacion.estadodelsistema.Codigos;

/**
 * Acumuladores de las 11 salidas del MC y auxiliares de verificación
 * (docs/diseno-deskit.md §4).
 *
 * Ventana de medición [CALENTAMIENTO_DIAS, HORIZONTE_DIAS) (D22): los registros
 * fuera de la ventana se ignoran y las áreas se recortan a ella. Así no cuenta
 * el evento que cruza el horizonte (DESKit lo ejecuta antes de evaluar el fin)
 * y las áreas quedan cerradas en H aunque el reporte no reciba el reloj.
 */
public class ContadoresEstadisticosInternacion extends ContadoresEstadisticos {

	private static final int S = Codigos.CANTIDAD_SECTORES;

	// ---- Salidas del MC
	private int[] internados; // 1–3 (D27)
	private int derivados; // 4
	private int ingresosACola; // 5 — D28 (cerrada, informe SIMIO): se cuenta al entrar a la cola
	private double sumaEsperas; // 6 — D29 (cerrada, SIMIO): esperas de los que salieron de la cola
	private int esperasFinalizadas; // 6
	private int internadosDirectos; // 7 — D30 (cerrada)
	private int llegadas; // 7 — D30 (cerrada): denominador = todas las llegadas, incluidos los derivados
	private double[] areaOcupadas; // 8–10 (D31): ∫ camas ocupadas dt
	private double areaCola; // 11 (D31): ∫ largo de la cola dt

	// ---- Auxiliares de verificación
	private int[] llegadasPorOrigen;
	private int[] altas;
	private int[] traslados;
	private int[] derivadosPorSector;
	private int[] ingresosAColaPorSector;
	private int maxCola;
	private int[] ultimasOcupadas; // estado en H
	private int ultimoLargoCola; // estado en H
	private double tUltimo;

	@Override
	public void inicializar() {
		internados = new int[S];
		derivados = 0;
		ingresosACola = 0;
		sumaEsperas = 0.0;
		esperasFinalizadas = 0;
		internadosDirectos = 0;
		llegadas = 0;
		areaOcupadas = new double[S];
		areaCola = 0.0;
		llegadasPorOrigen = new int[3];
		altas = new int[S];
		traslados = new int[S];
		derivadosPorSector = new int[S];
		ingresosAColaPorSector = new int[S];
		maxCola = 0;
		ultimasOcupadas = new int[S];
		ultimoLargoCola = 0;
		tUltimo = 0.0;
	}

	private boolean enVentana(double t) {
		return t >= Parametros.CALENTAMIENTO_DIAS && t < Parametros.HORIZONTE_DIAS;
	}

	/**
	 * Se llama al comienzo de cada rutina, antes de cambiar el estado, con el
	 * estado vigente desde el evento anterior.
	 */
	public void actualizarAreas(double t, int[] ocupadas, int largoCola) {
		double a = Math.max(tUltimo, Parametros.CALENTAMIENTO_DIAS);
		double b = Math.min(t, Parametros.HORIZONTE_DIAS);
		if (b > a) {
			double dt = b - a;
			for (int s = 0; s < S; s++) {
				areaOcupadas[s] += ocupadas[s] * dt;
			}
			areaCola += largoCola * dt;
			maxCola = Math.max(maxCola, largoCola);
		}
		ultimasOcupadas = ocupadas.clone();
		ultimoLargoCola = largoCola;
		tUltimo = t;
	}

	/** Lo invoca el motor por reflexión (condicionFin tipo cantidad, valor 1). D21. */
	public int alcanzoHorizonte() {
		return tUltimo >= Parametros.HORIZONTE_DIAS ? 1 : 0;
	}

	public void registrarLlegada(double t, int origen) {
		if (enVentana(t)) {
			llegadas++;
			llegadasPorOrigen[origen - 1]++;
		}
	}

	public void registrarInternacion(double t, int sector, boolean directo) {
		if (enVentana(t)) {
			internados[sector - 1]++;
			if (directo) {
				internadosDirectos++;
			}
		}
	}

	public void registrarDerivacion(double t, int sector) {
		if (enVentana(t)) {
			derivados++;
			derivadosPorSector[sector - 1]++;
		}
	}

	public void registrarIngresoACola(double t, int sector) {
		if (enVentana(t)) {
			ingresosACola++;
			ingresosAColaPorSector[sector - 1]++;
		}
	}

	public void registrarFinEspera(double t, double espera) {
		if (enVentana(t)) {
			sumaEsperas += espera;
			esperasFinalizadas++;
		}
	}

	public void registrarAlta(double t, int sector) {
		if (enVentana(t)) {
			altas[sector - 1]++;
		}
	}

	public void registrarTraslado(double t, int sector) {
		if (enVentana(t)) {
			traslados[sector - 1]++;
		}
	}

	// ---- Getters (los arreglos se devuelven copiados)
	public int[] getInternados() {
		return internados.clone();
	}

	public int getDerivados() {
		return derivados;
	}

	public int getIngresosACola() {
		return ingresosACola;
	}

	public double getSumaEsperas() {
		return sumaEsperas;
	}

	public int getEsperasFinalizadas() {
		return esperasFinalizadas;
	}

	public int getInternadosDirectos() {
		return internadosDirectos;
	}

	public int getLlegadas() {
		return llegadas;
	}

	public double[] getAreaOcupadas() {
		return areaOcupadas.clone();
	}

	public double getAreaCola() {
		return areaCola;
	}

	public int[] getLlegadasPorOrigen() {
		return llegadasPorOrigen.clone();
	}

	public int[] getAltas() {
		return altas.clone();
	}

	public int[] getTraslados() {
		return traslados.clone();
	}

	public int[] getDerivadosPorSector() {
		return derivadosPorSector.clone();
	}

	public int[] getIngresosAColaPorSector() {
		return ingresosAColaPorSector.clone();
	}

	public int getMaxCola() {
		return maxCola;
	}

	public int[] getUltimasOcupadas() {
		return ultimasOcupadas.clone();
	}

	public int getUltimoLargoCola() {
		return ultimoLargoCola;
	}

	public double getTUltimo() {
		return tUltimo;
	}
}
