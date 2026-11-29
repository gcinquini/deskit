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
 * Corrida de validación con el criterio 75/25 del grupo: el 75 % de los
 * pacientes se usó para el ajuste y el 25 % restante (82 pacientes) se compara
 * acá. Reemplaza a la validación cronológica contra octubre, que quedó sin
 * efecto.
 *
 * No toca el experimento principal: cambia el horizonte y la ventana solo
 * mientras corre y los restaura al terminar. No escribe replicas.csv ni
 * resumen.csv.
 *
 * Horizonte 2928 h (122 días, 01/07 a 31/10), arranque vacío (D19) y las mismas
 * 30 réplicas y semillas que CorridasDeProduccion. Como el 25 % se sorteó sobre
 * todo el período, la ventana de medición es el horizonte completo [0, 122)
 * días. Con calentamiento 0, el reporte verifica los balances B1–B3 en cada
 * réplica.
 *
 * Medidas por réplica (cocientes de conteos en la ventana):
 * <ul>
 * <li>% de derivados al HN sobre llegadas;</li>
 * <li>% de traslados (siempre de gravedad 1, D14) sobre llegadas;</li>
 * <li>proporción de internados (ingresos a cama, D27) de PED, TIP y NEO sobre
 * el total de internados.</li>
 * </ul>
 * Al cierre, los pacientes que siguen en la cola cuentan como llegadas pero no
 * como internados ni derivados, y los traslados posteriores a 122 días no se
 * cuentan.
 *
 * El valor real es una sola muestra, así que se compara con el rango
 * P2,5–P97,5 de las réplicas, no con el IC de la media. Ese rango sale de unas
 * 250 llegadas por réplica y la muestra real tiene 82 pacientes: el criterio es
 * más estricto que el ruido de muestreo del valor real.
 *
 * Uso, desde la raíz del repositorio:
 * {@code java -cp out internacion.experimentos.CorridaDeValidacion}. Escribe
 * resultados/validacion.csv.
 */
public final class CorridaDeValidacion {

	private CorridaDeValidacion() {
	}

	static final String ESCENARIO = "validacion-75-25";
	static final double HORIZONTE_HORAS = 2928; // 01/07 00:00 + 122 días = 31/10 00:00

	/** Una medida de validación: cómo se obtiene de cada réplica y su valor real (25 % de validación). */
	private record Medida(String nombre, ToDoubleFunction<RegistroDeReplicas.Resultado> valor, double real) {
	}

	/** Valores reales del 25 % de validación (82 pacientes), informados por el grupo. */
	private static final Medida[] MEDIDAS = { //
			new Medida("% de derivados al HN sobre llegadas",
					r -> 100 * cociente(r.salidas[3], llegadas(r)), 3.7),
			new Medida("% de traslados de gravedad 1 sobre llegadas",
					r -> 100 * cociente(r.salidas[RegistroDeReplicas.AUX_TRASLADOS], llegadas(r)), 4.9),
			new Medida("Proporción de internados en Pediatría", r -> cociente(r.salidas[0], internados(r)), 0.734),
			new Medida("Proporción de internados en Terapia Intensiva", r -> cociente(r.salidas[1], internados(r)),
					0.165),
			new Medida("Proporción de internados en Neonatología", r -> cociente(r.salidas[2], internados(r)), 0.101) };

	private static double llegadas(RegistroDeReplicas.Resultado r) {
		return r.salidas[RegistroDeReplicas.AUX_LLEGADAS];
	}

	private static double internados(RegistroDeReplicas.Resultado r) {
		return r.salidas[0] + r.salidas[1] + r.salidas[2];
	}

	/** a / b, o NaN si b = 0 (la réplica queda fuera de esa medida). */
	private static double cociente(double a, double b) {
		return b == 0 ? Double.NaN : a / b;
	}

	public static void main(String[] args) throws IOException {
		PrintStream out = System.out;
		double horizonteOriginal = Parametros.HORIZONTE_DIAS;
		double calentamientoOriginal = Parametros.CALENTAMIENTO_DIAS;
		RegistroDeReplicas.limpiar();
		List<RegistroDeReplicas.Resultado> lista;
		double llegadasEsperadas = 0.0;
		try {
			Parametros.HORIZONTE_DIAS = HORIZONTE_HORAS / 24; // 122 días
			Parametros.CALENTAMIENTO_DIAS = 0; // ventana = horizonte completo
			for (int origen = 1; origen <= 3; origen++) {
				llegadasEsperadas += Parametros.duracionVentana() / Parametros.mediaArribos(origen);
			}
			out.printf("Validación 75/25: horizonte %.0f h (%.0f días), ventana [0, %.0f) h, arranque vacío%n",
					HORIZONTE_HORAS, Parametros.HORIZONTE_DIAS, HORIZONTE_HORAS);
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

		imprimir(lista, resumenes, resultados, llegadasEsperadas, out);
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

	private static void imprimir(List<RegistroDeReplicas.Resultado> lista, CorridasDeProduccion.Resumen[] resumenes,
			String[] resultados, double llegadasEsperadas, PrintStream out) {
		int fallas = 0;
		for (RegistroDeReplicas.Resultado r : lista) {
			if (!r.balancesOk) {
				fallas++;
			}
		}
		out.println();
		out.println("Validación 75/25 (" + lista.size() + " réplicas; réplicas con algún balance fallido: " + fallas
				+ "): ¿el valor real cae entre P2,5 y P97,5?");
		out.printf("%-46s %9s %22s %9s %9s %9s %3s  %s%n", "Medida", "Media", "IC 95 % de la media", "P2,5", "P97,5",
				"Real", "n", "Resultado");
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
			out.printf("%-46s %9.4f [%9.4f, %9.4f] %9.4f %9.4f %9.3f %3d  %s%n", MEDIDAS[m].nombre(), r.media, r.icInf,
					r.icSup, r.p025, r.p975, real, r.n, resultados[m]);
		}
		out.println("Medidas comparadas: " + comparadas + "; dentro: " + (comparadas - fuera) + "; fuera: " + fuera);

		// Verificación del generador de arribos: el IC de la media debería contener al esperado.
		double[] llegadas = new double[lista.size()];
		for (int i = 0; i < llegadas.length; i++) {
			llegadas[i] = llegadas(lista.get(i));
		}
		CorridasDeProduccion.Resumen r = CorridasDeProduccion.resumir(llegadas);
		boolean contiene = r.icInf <= llegadasEsperadas && llegadasEsperadas <= r.icSup;
		out.printf("%nLlegadas en 122 días: esperadas %.2f; DESKit media %.2f, IC 95 %% [%.2f, %.2f] -> %s%n",
				llegadasEsperadas, r.media, r.icInf, r.icSup, contiene ? "contiene" : "NO contiene");
	}

	private static void exportarCsv(CorridasDeProduccion.Resumen[] resumenes, String[] resultados, PrintStream out)
			throws IOException {
		Files.createDirectories(CorridasDeProduccion.CARPETA_RESULTADOS);
		Path archivo = CorridasDeProduccion.CARPETA_RESULTADOS.resolve("validacion.csv");
		try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(archivo, StandardCharsets.UTF_8))) {
			w.println("medida;media;ic95_inf;ic95_sup;p2_5;p97_5;n;real_validacion;resultado");
			for (int m = 0; m < MEDIDAS.length; m++) {
				CorridasDeProduccion.Resumen r = resumenes[m];
				double real = MEDIDAS[m].real();
				w.println(String.format(CorridasDeProduccion.LOCALE_CSV, "%s;%.6f;%.6f;%.6f;%.6f;%.6f;%d;%s;%s",
						MEDIDAS[m].nombre(), r.media, r.icInf, r.icSup, r.p025, r.p975, r.n,
						Double.isNaN(real) ? "" : String.format(CorridasDeProduccion.LOCALE_CSV, "%.3f", real),
						resultados[m]));
			}
		}
		out.println();
		out.println("CSV exportado: " + archivo.toAbsolutePath());
	}
}
