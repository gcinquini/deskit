package internacion.experimentos;

import java.io.PrintStream;
import java.util.List;

import internacion.componentespropios.Parametros;

/**
 * Comparación DESKit–SIMIO por salida. Para cada salida que tiene valor de
 * SIMIO, indica si cae entre los percentiles 2,5 % y 97,5 % de las réplicas de
 * DESKit (extremos incluidos).
 *
 * El rango P2,5–P97,5 describe cuánto varía una réplica individual, no la
 * media. Sirve para comparar un resultado de SIMIO de una sola corrida. Si el
 * valor de SIMIO es la media de varias réplicas, hay que compararlo con el IC
 * 95 % de la media que informa CorridasDeProduccion.
 *
 * Corre las mismas réplicas que CorridasDeProduccion (mismas semillas), así que
 * los percentiles coinciden con los de resultados/resumen.csv. No escribe CSV.
 *
 * Uso, desde la raíz del repositorio:
 * {@code java -cp out internacion.experimentos.ComparacionConSimio}.
 */
public final class ComparacionConSimio {

	private ComparacionConSimio() {
	}

	/**
	 * Valores de SIMIO del escenario base (camas 12 / 4 / 10): 1 corrida
	 * interactiva de 365 días. Por ser una sola corrida, se comparan con el rango
	 * P2,5–P97,5 de las réplicas y no con el IC de la media.
	 *
	 * Están en las unidades de DESKit (espera en días, porcentajes de 0 a 100) y en
	 * el orden de RegistroDeReplicas.NOMBRES_SALIDAS. NaN = sin dato de SIMIO.
	 */
	static final double[] VALORES_SIMIO_BASE = { //
			380, // 1. internados en Pediatría
			97, // 2. internados en Terapia Intensiva
			208, // 3. internados en Neonatología
			117, // 4. derivados al Hospital de Niños
			521, // 5. esperaron en el SEMET
			277.62 / 24, // 6. espera: salidaPromedioEspera = 277,62 h (HoldingTime promedio de semet), pasada a días
			33.886, // 7. % sin espera
			91.21, // 8. % de utilización en Pediatría
			99.84, // 9. % de utilización en Terapia Intensiva
			65.39, // 10. % de utilización en Neonatología
			70.33, // 11. longitud promedio de la cola
			22, // auxiliar: traslados (sink trasladoTipo1)
			965 }; // auxiliar: llegadas totales

	private static final int SALIDA_ESPERA = 5; // índice de la salida 6, que SIMIO informa en horas

	public static void main(String[] args) {
		RegistroDeReplicas.limpiar();
		List<RegistroDeReplicas.Resultado> lista = CorridasDeProduccion.correrEscenario(
				CorridasDeProduccion.NOMBRES_ESCENARIOS[0], CorridasDeProduccion.CAMAS_ESCENARIOS[0], System.out);
		comparar(lista, VALORES_SIMIO_BASE, System.out);
	}

	/** Imprime la comparación salida por salida. Devuelve cuántas salidas con dato de SIMIO quedan fuera. */
	static int comparar(List<RegistroDeReplicas.Resultado> lista, double[] valoresSimio, PrintStream out) {
		if (valoresSimio.length != RegistroDeReplicas.CANTIDAD_SALIDAS) {
			throw new IllegalArgumentException("Se esperaban " + RegistroDeReplicas.CANTIDAD_SALIDAS
					+ " valores de SIMIO y hay " + valoresSimio.length);
		}
		out.println();
		out.println("Comparación con SIMIO: ¿el valor de SIMIO cae entre P2,5 y P97,5 de las " + lista.size()
				+ " réplicas de DESKit?");
		out.printf("%-52s %12s %12s %12s  %s%n", "Salida", "SIMIO", "P2,5 DESKit", "P97,5 DESKit", "Resultado");
		int conDato = 0;
		int fuera = 0;
		for (int i = 0; i < RegistroDeReplicas.CANTIDAD_SALIDAS; i++) {
			CorridasDeProduccion.Resumen r = CorridasDeProduccion.resumir(lista, i);
			double simio = valoresSimio[i];
			String resultado = veredicto(simio, r);
			if (!Double.isNaN(simio)) {
				conDato++;
				if (resultado.startsWith("FUERA")) {
					fuera++;
				}
			}
			out.printf("%-52s %12s %12.4f %12.4f  %s%n", RegistroDeReplicas.NOMBRES_SALIDAS[i],
					Double.isNaN(simio) ? "—" : String.format("%.4f", simio), r.p025, r.p975, resultado);
		}
		double esperaSimio = valoresSimio[SALIDA_ESPERA];
		if (!Double.isNaN(esperaSimio)) {
			CorridasDeProduccion.Resumen r = CorridasDeProduccion.resumir(lista, SALIDA_ESPERA);
			out.printf("Salida 6 en horas: SIMIO %.2f h; P2,5–P97,5 de DESKit = [%.2f, %.2f] h%n", esperaSimio * 24,
					r.p025 * 24, r.p975 * 24);
		}
		imprimirLlegadasEsperadas(lista, valoresSimio[RegistroDeReplicas.AUX_LLEGADAS], out);
		out.println("Salidas con dato de SIMIO: " + conDato + "; dentro: " + (conDato - fuera) + "; fuera: " + fuera);
		return fuera;
	}

	/**
	 * Llegadas esperadas en la ventana = T · Σ 1/media(origen), calculadas con los
	 * parámetros. Verifica el generador de arribos de DESKit (la media de las
	 * réplicas debería contenerlo en su IC) y ubica el valor de SIMIO.
	 */
	private static void imprimirLlegadasEsperadas(List<RegistroDeReplicas.Resultado> lista, double llegadasSimio,
			PrintStream out) {
		double tasa = 0.0;
		for (int origen = 1; origen <= 3; origen++) {
			tasa += 1.0 / Parametros.mediaArribos(origen);
		}
		double esperadas = Parametros.duracionVentana() * tasa;
		CorridasDeProduccion.Resumen r = CorridasDeProduccion.resumir(lista, RegistroDeReplicas.AUX_LLEGADAS);
		boolean contiene = r.icInf <= esperadas && esperadas <= r.icSup;
		out.printf("Llegadas esperadas = %.0f días × %.4f/día = %.2f. DESKit: media %.2f, IC 95 %% [%.2f, %.2f]"
				+ " (%s al esperado). SIMIO: %s (%s del esperado)%n", Parametros.duracionVentana(), tasa, esperadas,
				r.media, r.icInf, r.icSup, contiene ? "contiene" : "NO contiene",
				Double.isNaN(llegadasSimio) ? "sin dato" : String.format("%.0f", llegadasSimio),
				Double.isNaN(llegadasSimio) ? "—" : String.format("%+.1f %%", 100 * (llegadasSimio / esperadas - 1)));
	}

	/** "dentro" si P2,5 ≤ valor ≤ P97,5; si no, "FUERA" con el lado. */
	static String veredicto(double valorSimio, CorridasDeProduccion.Resumen r) {
		if (Double.isNaN(valorSimio)) {
			return "sin dato de SIMIO";
		}
		if (r.n == 0) {
			return "sin datos de DESKit";
		}
		if (valorSimio < r.p025) {
			return "FUERA (por debajo)";
		}
		if (valorSimio > r.p975) {
			return "FUERA (por encima)";
		}
		return "dentro";
	}
}
