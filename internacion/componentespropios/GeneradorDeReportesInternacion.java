package internacion.componentespropios;

import des.ContadoresEstadisticos;
import des.GeneradorDeReportes;
import internacion.estadodelsistema.Codigos;


public class GeneradorDeReportesInternacion extends GeneradorDeReportes {

	private static final String[] NOMBRES_SALIDAS = { "Pacientes internados en Pediatría",
			"Pacientes internados en Terapia Intensiva Pediátrica", "Pacientes internados en Neonatología",
			"Pacientes derivados al Hospital de Niños", "Pacientes que esperaron en el SEMET",
			"Tiempo promedio de espera en el SEMET (días)", "% de pacientes que consiguen cama sin espera",
			"% de utilización de camas en Pediatría", "% de utilización de camas en Terapia Intensiva",
			"% de utilización de camas en Neonatología", "Longitud promedio de la cola" };

	@Override
	public void run(ContadoresEstadisticos contadores) {
		ContadoresEstadisticosInternacion c = (ContadoresEstadisticosInternacion) contadores;
		double T = Parametros.duracionVentana();

		int[] internados = c.getInternados();
		double[] areaOcupadas = c.getAreaOcupadas();

		double[] salidas = new double[NOMBRES_SALIDAS.length];
		salidas[0] = internados[0]; // internados PED
		salidas[1] = internados[1]; // internados TIP
		salidas[2] = internados[2]; // internados NEO
		salidas[3] = c.getDerivados(); // derivados al HN
		salidas[4] = c.getIngresosACola(); //esperaron en el SEMET
		salidas[5] = c.getEsperasFinalizadas() == 0 ? Double.NaN
				: c.getSumaEsperas() / c.getEsperasFinalizadas();
		salidas[6] = c.getLlegadas() == 0 ? Double.NaN
				: 100.0 * c.getInternadosDirectos() / c.getLlegadas();
		for (int s = 0; s < Codigos.CANTIDAD_SECTORES; s++) {
			int camas = Parametros.CAMAS[s];
			salidas[7 + s] = camas == 0 ? Double.NaN : 100.0 * areaOcupadas[s] / (camas * T);
		}
		salidas[10] = c.getAreaCola() / T; // longitud promedio de la cola

		imprimir(salidas);
	}

	private void imprimir(double[] salidas) {
		System.out.printf("***GENERADOR DE REPORTES *** semilla=%d | horizonte=%.0f días | camas PED %d, TIP %d, NEO %d%n",
				Parametros.SEMILLA_BASE, Parametros.HORIZONTE_DIAS, Parametros.CAMAS[0], Parametros.CAMAS[1],
				Parametros.CAMAS[2]);
		for (int i = 0; i < NOMBRES_SALIDAS.length; i++) {
			System.out.printf("%2d. %-58s %s%n", i + 1, NOMBRES_SALIDAS[i], formatear(salidas[i]));
		}
	}

	private static String formatear(double x) {
		return Double.isNaN(x) ? "sin datos" : String.format("%.4f", x);
	}
}
