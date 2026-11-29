package internacion.experimentos;

import java.io.IOException;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.ToDoubleFunction;

import internacion.componentespropios.Parametros;

/**
 * Corrida de validación contra octubre de 2026 (set de validación 01/10–30/10).
 * No toca el experimento principal: cambia el horizonte y la ventana solo
 * mientras corre y los restaura al terminar. No escribe replicas.csv ni
 * resumen.csv.
 *
 * Horizonte 2928 h (122 días) desde el 01/07, arranque vacío (D19), mismas 30
 * réplicas y semillas que CorridasDeProduccion. Los contadores miden solo en la
 * ventana [2208, 2928) h = [92, 122) días, que es octubre. Como la cantidad de
 * sorteos por paciente no depende del horizonte, cada réplica reproduce los
 * primeros 122 días de la réplica de producción con la misma semilla.
 *
 * Medidas:
 * <ul>
 * <li>llegadas por origen, internados por sector (ingresos a cama en la ventana,
 * D27), derivados al HN y traslados (siempre de gravedad 1, D14): se cuentan
 * los eventos con t dentro de la ventana;</li>
 * <li>% de utilización por sector: ∫ camas ocupadas dt sobre la ventana /
 * (camas × 30 días) × 100. Incluye a los pacientes que entraron antes de 2208 h,
 * porque la integral se hace sobre el estado de las camas.</li>
 * </ul>
 *
 * Octubre es una sola realización, así que cada valor real se compara con el
 * rango P2,5–P97,5 de las réplicas (mismo criterio que ComparacionConSimio), no
 * con el IC de la media.
 *
 * Uso, desde la raíz del repositorio:
 * {@code java -cp out internacion.experimentos.CorridaDeValidacion}. Escribe
 * resultados/validacion.csv.
 */
public final class CorridaDeValidacion {

	private CorridaDeValidacion() {
	}

	static final String ESCENARIO = "validacion-octubre";
	static final double HORIZONTE_HORAS = 2928; // 01/07 00:00 + 122 días = 31/10 00:00
	static final double INICIO_VENTANA_HORAS = 2208; // 01/07 00:00 + 92 días = 01/10 00:00

	/** Una medida de validación: cómo se obtiene de cada réplica y su valor real de octubre (NaN = no se compara). */
	private record Medida(String nombre, ToDoubleFunction<RegistroDeReplicas.Resultado> valor, double real) {
	}

	/** Valores reales de octubre (set de validación), informados por el grupo. TIP no se compara. */
	private static final Medida[] MEDIDAS = { //
			new Medida("Llegadas por guardia", r -> r.llegadasPorOrigen[0], 41),
			new Medida("Llegadas por consultorio", r -> r.llegadasPorOrigen[1], 20),
			new Medida("Llegadas por derivación", r -> r.llegadasPorOrigen[2], 20),
			new Medida("Internados en Pediatría", r -> r.salidas[0], 57),
			new Medida("Internados en Terapia Intensiva", r -> r.salidas[1], 13),
			new Medida("Internados en Neonatología", r -> r.salidas[2], 9),
			new Medida("Derivados al Hospital de Niños", r -> r.salidas[3], 2),
			new Medida("Traslados de gravedad 1", r -> r.salidas[RegistroDeReplicas.AUX_TRASLADOS], 2),
			new Medida("% de utilización de camas en Pediatría", r -> r.salidas[7], 68.9),
			new Medida("% de utilización de camas en Terapia Intensiva", r -> r.salidas[8], Double.NaN),
			new Medida("% de utilización de camas en Neonatología", r -> r.salidas[9], 26.0) };

	public static void main(String[] args) throws IOException {
		PrintStream out = System.out;
		double horizonteOriginal = Parametros.HORIZONTE_DIAS;
		double calentamientoOriginal = Parametros.CALENTAMIENTO_DIAS;
		RegistroDeReplicas.limpiar();
		List<RegistroDeReplicas.Resultado> lista;
		double[] llegadasEsperadas = new double[3];
		try {
			Parametros.HORIZONTE_DIAS = HORIZONTE_HORAS / 24; // 122 días
			Parametros.CALENTAMIENTO_DIAS = INICIO_VENTANA_HORAS / 24; // 92 días
			for (int origen = 1; origen <= 3; origen++) {
				llegadasEsperadas[origen - 1] = Parametros.duracionVentana() / Parametros.mediaArribos(origen);
			}
			out.printf("Validación: horizonte %.0f h (%.0f días), ventana [%.0f, %.0f) h = [%.0f, %.0f) días%n",
					HORIZONTE_HORAS, Parametros.HORIZONTE_DIAS, INICIO_VENTANA_HORAS, HORIZONTE_HORAS,
					Parametros.CALENTAMIENTO_DIAS, Parametros.HORIZONTE_DIAS);
			lista = CorridasDeProduccion.correrEscenario(ESCENARIO, CorridasDeProduccion.CAMAS_ESCENARIOS[0], out);
		} finally {
			Parametros.HORIZONTE_DIAS = horizonteOriginal;
			Parametros.CALENTAMIENTO_DIAS = calentamientoOriginal;
		}

		CorridasDeProduccion.Resumen[] resumenes = new CorridasDeProduccion.Resumen[MEDIDAS.length];
		String[] resultados = new String[MEDIDAS.length];
		for (int m = 0; m < MEDIDAS.length; m++) {
			double[] valores = new double[lista.size()];
			for (int i = 0; i < valores.length; i++) {
				valores[i] = MEDIDAS[m].valor().applyAsDouble(lista.get(i));
			}
			resumenes[m] = CorridasDeProduccion.resumir(valores);
			resultados[m] = veredicto(MEDIDAS[m].real(), resumenes[m]);
		}

		imprimir(lista.size(), resumenes, resultados, llegadasEsperadas, out);
		exportarCsv(resumenes, resultados, out);
	}

	/** "dentro" si P2,5 ≤ real ≤ P97,5; si no, "FUERA" con el lado. */
	static String veredicto(double real, CorridasDeProduccion.Resumen r) {
		if (Double.isNaN(real)) {
			return "no se compara";
		}
		if (r.n == 0) {
			return "sin datos de DESKit";
		}
		if (real < r.p025) {
			return "FUERA (por debajo)";
		}
		if (real > r.p975) {
			return "FUERA (por encima)";
		}
		return "dentro";
	}

	private static void imprimir(int replicas, CorridasDeProduccion.Resumen[] resumenes, String[] resultados,
			double[] llegadasEsperadas, PrintStream out) {
		out.println();
		out.println("Validación contra octubre (" + replicas + " réplicas): ¿el valor real cae entre P2,5 y P97,5?");
		out.printf("%-48s %9s %22s %9s %9s %9s  %s%n", "Medida", "Media", "IC 95 % de la media", "P2,5", "P97,5",
				"Real oct", "Resultado");
		int comparadas = 0;
		int fuera = 0;
		for (int m = 0; m < MEDIDAS.length; m++) {
			CorridasDeProduccion.Resumen r = resumenes[m];
			double real = MEDIDAS[m].real();
			if (!Double.isNaN(real)) {
				comparadas++;
				if (resultados[m].startsWith("FUERA")) {
					fuera++;
				}
			}
			out.printf("%-48s %9.3f [%9.3f, %9.3f] %9.3f %9.3f %9s  %s%n", MEDIDAS[m].nombre(), r.media, r.icInf,
					r.icSup, r.p025, r.p975, Double.isNaN(real) ? "—" : String.format("%.1f", real), resultados[m]);
		}
		out.println("Medidas comparadas: " + comparadas + "; dentro: " + (comparadas - fuera) + "; fuera: " + fuera);

		// Verificación del generador de arribos en la ventana: el IC de la media debería contener al esperado.
		out.println();
		out.println("Llegadas esperadas en la ventana (30 días / media entre arribos):");
		for (int o = 0; o < 3; o++) {
			CorridasDeProduccion.Resumen r = resumenes[o];
			boolean contiene = r.icInf <= llegadasEsperadas[o] && llegadasEsperadas[o] <= r.icSup;
			out.printf("  %-26s esperadas %7.3f; IC 95 %% [%7.3f, %7.3f] -> %s%n", MEDIDAS[o].nombre(),
					llegadasEsperadas[o], r.icInf, r.icSup, contiene ? "contiene" : "NO contiene");
		}
	}

	private static void exportarCsv(CorridasDeProduccion.Resumen[] resumenes, String[] resultados, PrintStream out)
			throws IOException {
		Files.createDirectories(CorridasDeProduccion.CARPETA_RESULTADOS);
		Path archivo = CorridasDeProduccion.CARPETA_RESULTADOS.resolve("validacion.csv");
		try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(archivo, StandardCharsets.UTF_8))) {
			w.println("medida;media;ic95_inf;ic95_sup;p2_5;p97_5;n;real_octubre;resultado");
			for (int m = 0; m < MEDIDAS.length; m++) {
				CorridasDeProduccion.Resumen r = resumenes[m];
				double real = MEDIDAS[m].real();
				w.println(String.format(CorridasDeProduccion.LOCALE_CSV, "%s;%.6f;%.6f;%.6f;%.6f;%.6f;%d;%s;%s",
						MEDIDAS[m].nombre(), r.media, r.icInf, r.icSup, r.p025, r.p975, r.n,
						Double.isNaN(real) ? "" : String.format(CorridasDeProduccion.LOCALE_CSV, "%.1f", real),
						resultados[m]));
			}
		}
		out.println();
		out.println("CSV exportado: " + archivo.toAbsolutePath());
	}
}
