package internacion.experimentos;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;

import des.ProgramaPrincipal;
import internacion.componentespropios.Parametros;

/**
 * Corridas de producción: escenarios × réplicas (D24). Llama a
 * ProgramaPrincipal.main() una vez por réplica sin modificar des/.
 *
 * ProgramaPrincipal.main() no llama a System.exit en el camino normal: termina
 * después de reporte.run(). System.exit solo aparece en los catch de
 * crearComponentesDependientes() y terminoLaSimulacion(), cuando falla el XML o
 * la reflexión. En ese caso se corta todo el lote, lo cual es correcto.
 *
 * Cada llamada a main() crea de nuevo el configurador, el modelo, los contadores,
 * la librería y la FEL. Las mismas semillas por réplica se usan en todos los
 * escenarios (números aleatorios comunes, D23).
 *
 * Ejecutar desde la raíz del repositorio (configuracion.xml es una ruta relativa).
 */
public final class CorridasDeProduccion {

	private CorridasDeProduccion() {
	}

	/** Escenarios. Hoy solo el base; los demás no están definidos (el objetivo no los enumera). */
	private static final String[] NOMBRES_ESCENARIOS = { "base" };
	private static final int[][] CAMAS_ESCENARIOS = { { 12, 4, 10 } }; // PED estimado en la base, TIP y NEO reales

	private static final Locale LOCALE_CSV = Locale.forLanguageTag("es-AR"); // coma decimal, para Excel
	private static final Path CARPETA_RESULTADOS = Paths.get("resultados");

	public static void main(String[] args) throws IOException {
		Parametros.SECUENCIA_GRAVEDAD_PRUEBA = null; // en producción la gravedad siempre se sortea
		RegistroDeReplicas.limpiar();
		PrintStream original = System.out;
		PrintStream sumidero = new PrintStream(OutputStream.nullOutputStream());

		for (int e = 0; e < NOMBRES_ESCENARIOS.length; e++) {
			Parametros.CAMAS = CAMAS_ESCENARIOS[e].clone();
			Parametros.escenarioActual = NOMBRES_ESCENARIOS[e];
			original.println("Escenario " + Parametros.escenarioActual + ": " + Parametros.REPLICAS
					+ " réplicas de " + Parametros.HORIZONTE_DIAS + " días...");
			for (int r = 0; r < Parametros.REPLICAS; r++) {
				Parametros.replicaActual = r;
				Parametros.TRAZA = false;
				System.setOut(sumidero); // la traza de des/ no se puede apagar
				try {
					ProgramaPrincipal.main(new String[0]);
				} finally {
					System.setOut(original);
				}
			}
			resumir(Parametros.escenarioActual, original);
		}
		exportarCsv(original);
	}

	private static void resumir(String escenario, PrintStream out) {
		List<RegistroDeReplicas.Resultado> lista = RegistroDeReplicas.resultadosDe(escenario);
		int fallas = 0;
		for (RegistroDeReplicas.Resultado r : lista) {
			if (!r.balancesOk) {
				fallas++;
			}
		}
		out.println();
		out.println("Resumen del escenario " + escenario + " (" + lista.size() + " réplicas; réplicas con algún balance fallido: "
				+ fallas + ")");
		out.printf("%-58s %12s %12s %27s %4s%n", "Salida", "Media", "Desvío", "IC 95 %", "n");
		for (int i = 0; i < RegistroDeReplicas.CANTIDAD_SALIDAS; i++) {
			double[] est = estadisticos(lista, i);
			out.printf("%-58s %12.4f %12.4f [%12.4f, %12.4f] %4d%n", RegistroDeReplicas.NOMBRES_SALIDAS[i], est[0],
					est[1], est[2], est[3], (int) est[4]);
		}
	}

	/** {media, desvío, límite inferior, límite superior, n}. Ignora los NaN (réplicas sin datos). */
	private static double[] estadisticos(List<RegistroDeReplicas.Resultado> lista, int salida) {
		int n = 0;
		double suma = 0.0;
		for (RegistroDeReplicas.Resultado r : lista) {
			double x = r.salidas[salida];
			if (!Double.isNaN(x)) {
				suma += x;
				n++;
			}
		}
		if (n == 0) {
			return new double[] { Double.NaN, Double.NaN, Double.NaN, Double.NaN, 0 };
		}
		double media = suma / n;
		double sc = 0.0;
		for (RegistroDeReplicas.Resultado r : lista) {
			double x = r.salidas[salida];
			if (!Double.isNaN(x)) {
				sc += (x - media) * (x - media);
			}
		}
		double desvio = n > 1 ? Math.sqrt(sc / (n - 1)) : Double.NaN;
		double semiancho = n > 1 ? tStudent975(n - 1) * desvio / Math.sqrt(n) : Double.NaN;
		return new double[] { media, desvio, media - semiancho, media + semiancho, n };
	}

	/**
	 * Cuantil 0,975 de la t de Student. Tabla para 1 a 30 grados de libertad. Para
	 * más grados se usa el valor tabulado inmediato inferior (40, 60, 120), que es
	 * conservador, y 1,96 por encima de 120.
	 */
	static double tStudent975(int gl) {
		final double[] tabla = { 12.706, 4.303, 3.182, 2.776, 2.571, 2.447, 2.365, 2.306, 2.262, 2.228, 2.201,
				2.179, 2.160, 2.145, 2.131, 2.120, 2.110, 2.101, 2.093, 2.086, 2.080, 2.074, 2.069, 2.064, 2.060,
				2.056, 2.052, 2.048, 2.045, 2.042 };
		if (gl < 1) {
			throw new IllegalArgumentException("Grados de libertad inválidos: " + gl);
		}
		if (gl <= 30) {
			return tabla[gl - 1];
		}
		if (gl < 40) {
			return 2.042;
		}
		if (gl < 60) {
			return 2.021;
		}
		if (gl < 120) {
			return 2.000;
		}
		return 1.960;
	}

	private static void exportarCsv(PrintStream out) throws IOException {
		Files.createDirectories(CARPETA_RESULTADOS);

		Path replicas = CARPETA_RESULTADOS.resolve("replicas.csv");
		try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(replicas, StandardCharsets.UTF_8))) {
			StringBuilder encabezado = new StringBuilder("escenario;replica;semilla;balances_ok");
			for (String nombre : RegistroDeReplicas.NOMBRES_SALIDAS) {
				encabezado.append(';').append(nombre);
			}
			w.println(encabezado);
			for (RegistroDeReplicas.Resultado r : RegistroDeReplicas.todos()) {
				StringBuilder fila = new StringBuilder();
				fila.append(r.escenario).append(';').append(r.replica).append(';')
						.append(Parametros.SEMILLA_BASE + r.replica).append(';').append(r.balancesOk ? "si" : "no");
				for (double x : r.salidas) {
					fila.append(';').append(Double.isNaN(x) ? "" : String.format(LOCALE_CSV, "%.6f", x));
				}
				w.println(fila);
			}
		}

		Path resumen = CARPETA_RESULTADOS.resolve("resumen.csv");
		try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(resumen, StandardCharsets.UTF_8))) {
			w.println("escenario;salida;media;desvio;ic95_inf;ic95_sup;n");
			for (String escenario : NOMBRES_ESCENARIOS) {
				List<RegistroDeReplicas.Resultado> lista = RegistroDeReplicas.resultadosDe(escenario);
				for (int i = 0; i < RegistroDeReplicas.CANTIDAD_SALIDAS; i++) {
					double[] est = estadisticos(lista, i);
					w.println(String.format(LOCALE_CSV, "%s;%s;%.6f;%.6f;%.6f;%.6f;%d", escenario,
							RegistroDeReplicas.NOMBRES_SALIDAS[i], est[0], est[1], est[2], est[3], (int) est[4]));
				}
			}
		}
		out.println();
		out.println("CSV exportados: " + replicas.toAbsolutePath() + " y " + resumen.toAbsolutePath());
	}
}
