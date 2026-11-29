package internacion.componentespropios;

import des.ContadoresEstadisticos;
import des.GeneradorDeReportes;
import internacion.estadodelsistema.Codigos;
import internacion.experimentos.RegistroDeReplicas;

/**
 * Calcula e imprime las 11 salidas del MC, los auxiliares y los balances de
 * verificación (docs/diseno-deskit.md §4). Además deja en RegistroDeReplicas las
 * salidas de la réplica junto con dos auxiliares (traslados y llegadas totales).
 */
public class GeneradorDeReportesInternacion extends GeneradorDeReportes {

	@Override
	public void run(ContadoresEstadisticos contadores) {
		ContadoresEstadisticosInternacion c = (ContadoresEstadisticosInternacion) contadores;
		double T = Parametros.duracionVentana();

		int[] internados = c.getInternados();
		double[] areaOcupadas = c.getAreaOcupadas();

		double[] salidas = new double[RegistroDeReplicas.CANTIDAD_SALIDAS];
		salidas[0] = internados[0]; // 1. internados PED (D27)
		salidas[1] = internados[1]; // 2. internados TIP
		salidas[2] = internados[2]; // 3. internados NEO
		salidas[3] = c.getDerivados(); // 4. derivados al HN
		salidas[4] = c.getIngresosACola(); // 5. esperaron en el SEMET — D28 (cerrada, informe SIMIO)
		salidas[5] = c.getEsperasFinalizadas() == 0 ? Double.NaN // 6. espera media en días — D29 (cerrada, SIMIO)
				: c.getSumaEsperas() / c.getEsperasFinalizadas();
		salidas[6] = c.getLlegadas() == 0 ? Double.NaN // 7. % sin espera — D30 (cerrada)
				: 100.0 * c.getInternadosDirectos() / c.getLlegadas();
		for (int s = 0; s < Codigos.CANTIDAD_SECTORES; s++) { // 8–10. utilización ponderada en el tiempo (D31)
			int camas = Parametros.CAMAS[s];
			salidas[7 + s] = camas == 0 ? Double.NaN : 100.0 * areaOcupadas[s] / (camas * T);
		}
		salidas[10] = c.getAreaCola() / T; // 11. longitud promedio de la cola (D31)
		salidas[RegistroDeReplicas.AUX_TRASLADOS] = suma(c.getTraslados()); // auxiliar: traslados de los 3 sectores
		salidas[RegistroDeReplicas.AUX_LLEGADAS] = c.getLlegadas(); // auxiliar: todas las llegadas

		int[] porOrigen = c.getLlegadasPorOrigen();
		double[] llegadasPorOrigen = { porOrigen[0], porOrigen[1], porOrigen[2] }; // auxiliar para la validación

		boolean balancesOk = imprimir(c, salidas, T);
		RegistroDeReplicas.registrar(Parametros.escenarioActual, Parametros.replicaActual, salidas, llegadasPorOrigen,
				balancesOk);
	}

	private boolean imprimir(ContadoresEstadisticosInternacion c, double[] salidas, double T) {
		System.out.println("------------------------------------------------------");
		System.out.println("***GENERADOR DE REPORTES *** escenario=" + Parametros.escenarioActual + " réplica="
				+ Parametros.replicaActual + " semilla=" + Parametros.semillaReplica());
		System.out.println("------------------------------------------------------");
		System.out.printf("Ventana de medición: [%.2f, %.2f) días (T = %.2f). Último evento en t = %.4f%n",
				Parametros.CALENTAMIENTO_DIAS, Parametros.HORIZONTE_DIAS, T, c.getTUltimo());
		System.out.printf("Camas: PED %d, TIP %d, NEO %d%n", Parametros.CAMAS[0], Parametros.CAMAS[1],
				Parametros.CAMAS[2]);
		System.out.println();
		for (int i = 0; i < RegistroDeReplicas.CANTIDAD_SALIDAS_MC; i++) {
			System.out.printf("%2d. %-58s %s%n", i + 1, RegistroDeReplicas.NOMBRES_SALIDAS[i], formatear(salidas[i]));
		}
		System.out.printf("    (espera media en horas, para comparar con SIMIO: %s)%n", formatear(salidas[5] * 24));

		int[] porOrigen = c.getLlegadasPorOrigen();
		System.out.println();
		System.out.println("Auxiliares:");
		System.out.printf("  Llegadas: %d (guardia %d, consultorio %d, derivación %d)%n", c.getLlegadas(), porOrigen[0],
				porOrigen[1], porOrigen[2]);
		System.out.printf("  Internados directos: %d | Esperas finalizadas: %d | Máximo de la cola: %d%n",
				c.getInternadosDirectos(), c.getEsperasFinalizadas(), c.getMaxCola());
		System.out.println("  Por sector       PED  TIP  NEO");
		imprimirFila("  Altas          ", c.getAltas());
		imprimirFila("  Traslados      ", c.getTraslados());
		imprimirFila("  Derivados      ", c.getDerivadosPorSector());
		imprimirFila("  Ingresos a cola", c.getIngresosAColaPorSector());
		imprimirFila("  Ocupadas en H  ", c.getUltimasOcupadas());
		System.out.printf("  En cola en H: %d%n", c.getUltimoLargoCola());

		return imprimirBalances(c);
	}

	private boolean imprimirBalances(ContadoresEstadisticosInternacion c) {
		System.out.println();
		if (Parametros.CALENTAMIENTO_DIAS != 0) {
			System.out.println("Balances (§4.3): no aplican con calentamiento distinto de 0.");
			return true;
		}
		int sumaInternados = suma(c.getInternados());
		int sumaAltas = suma(c.getAltas());
		int sumaTraslados = suma(c.getTraslados());
		int sumaOcupadas = suma(c.getUltimasOcupadas());

		boolean b1 = c.getLlegadas() == c.getInternadosDirectos() + c.getIngresosACola() + c.getDerivados();
		boolean b2 = sumaInternados == sumaAltas + sumaTraslados + sumaOcupadas;
		boolean b3 = c.getIngresosACola() == c.getEsperasFinalizadas() + c.getUltimoLargoCola();

		System.out.println("Balances (§4.3):");
		System.out.printf("  B1 llegadas = directos + ingresos a cola + derivados: %d = %d + %d + %d  -> %s%n",
				c.getLlegadas(), c.getInternadosDirectos(), c.getIngresosACola(), c.getDerivados(), ok(b1));
		System.out.printf("  B2 Σ internados = Σ altas + Σ traslados + Σ ocupadas en H: %d = %d + %d + %d  -> %s%n",
				sumaInternados, sumaAltas, sumaTraslados, sumaOcupadas, ok(b2));
		System.out.printf("  B3 ingresos a cola = esperas finalizadas + en cola en H: %d = %d + %d  -> %s%n",
				c.getIngresosACola(), c.getEsperasFinalizadas(), c.getUltimoLargoCola(), ok(b3));
		System.out.printf("  B4 derivados = %d: comparar con 'Pacientes recibidos' del HospitalDeNinos en la traza"
				+ " (+1 si el último evento, fuera de la ventana, fue una derivación)%n", c.getDerivados());

		boolean todos = b1 && b2 && b3;
		if (!todos) {
			System.err.println("ATENCIÓN: falla un balance en escenario=" + Parametros.escenarioActual + " réplica="
					+ Parametros.replicaActual);
		}
		return todos;
	}

	private static void imprimirFila(String etiqueta, int[] v) {
		System.out.printf("%s %4d %4d %4d%n", etiqueta, v[0], v[1], v[2]);
	}

	private static int suma(int[] v) {
		int s = 0;
		for (int x : v) {
			s += x;
		}
		return s;
	}

	private static String ok(boolean b) {
		return b ? "OK" : "FALLA";
	}

	private static String formatear(double x) {
		return Double.isNaN(x) ? "sin datos" : String.format("%.4f", x);
	}
}
