package internacion.experimentos;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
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
 * Por salida informa dos cosas distintas:
 * <ul>
 * <li>el IC 95 % de la media (t de Student), para comparar medias;</li>
 * <li>el mínimo, el máximo y los percentiles 2,5 % y 97,5 % de las réplicas,
 * que describen cuánto varía una réplica individual (los usa
 * ComparacionConSimio).</li>
 * </ul>
 *
 * Ejecutar desde la raíz del repositorio (configuracion.xml es una ruta relativa).
 */
public final class CorridasDeProduccion {

	private CorridasDeProduccion() {
	}

	/** Escenarios. Hoy solo el base; los demás no están definidos (el objetivo no los enumera). */
	static final String[] NOMBRES_ESCENARIOS = { "base" };
	static final int[][] CAMAS_ESCENARIOS = { { 12, 4, 10 } }; // PED estimado en la base, TIP y NEO reales

	static final Locale LOCALE_CSV = Locale.forLanguageTag("es-AR"); // coma decimal, para Excel
	static final Path CARPETA_RESULTADOS = Paths.get("resultados");

	public static void main(String[] args) throws IOException {
		RegistroDeReplicas.limpiar();
		PrintStream out = System.out;
		for (int e = 0; e < NOMBRES_ESCENARIOS.length; e++) {
			List<RegistroDeReplicas.Resultado> lista = correrEscenario(NOMBRES_ESCENARIOS[e], CAMAS_ESCENARIOS[e], out);
			imprimirResumen(NOMBRES_ESCENARIOS[e], lista, out);
		}
		exportarCsv(out);
	}

	/**
	 * Corre las REPLICAS de un escenario con la traza silenciada y devuelve sus
	 * resultados. Los registra en RegistroDeReplicas, que no se limpia acá.
	 */
	static List<RegistroDeReplicas.Resultado> correrEscenario(String nombre, int[] camas, PrintStream out) {
		Parametros.SECUENCIA_GRAVEDAD_PRUEBA = null; // en producción la gravedad siempre se sortea
		Parametros.CAMAS = camas.clone();
		Parametros.escenarioActual = nombre;
		out.println("Escenario " + nombre + ": " + Parametros.REPLICAS + " réplicas de " + Parametros.HORIZONTE_DIAS
				+ " días...");
		PrintStream original = System.out;
		PrintStream sumidero = new PrintStream(OutputStream.nullOutputStream());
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
		return RegistroDeReplicas.resultadosDe(nombre);
	}

	/** Estadísticos de una salida sobre las réplicas de un escenario. Ignoran los NaN (réplicas sin datos). */
	static final class Resumen {
		final int n;
		final double media;
		final double desvio;
		final double icInf; // IC 95 % de la media
		final double icSup;
		final double minimo;
		final double maximo;
		final double p025; // percentil 2,5 % de las réplicas
		final double p975; // percentil 97,5 % de las réplicas

		private Resumen(double[] ordenados) {
			n = ordenados.length;
			if (n == 0) {
				media = desvio = icInf = icSup = minimo = maximo = p025 = p975 = Double.NaN;
				return;
			}
			double suma = 0.0;
			for (double x : ordenados) {
				suma += x;
			}
			media = suma / n;
			double sc = 0.0;
			for (double x : ordenados) {
				sc += (x - media) * (x - media);
			}
			desvio = n > 1 ? Math.sqrt(sc / (n - 1)) : Double.NaN;
			double semiancho = n > 1 ? tStudent975(n - 1) * desvio / Math.sqrt(n) : Double.NaN;
			icInf = media - semiancho;
			icSup = media + semiancho;
			minimo = ordenados[0];
			maximo = ordenados[n - 1];
			p025 = percentil(ordenados, 0.025);
			p975 = percentil(ordenados, 0.975);
		}
	}

	static Resumen resumir(List<RegistroDeReplicas.Resultado> lista, int salida) {
		double[] valores = new double[lista.size()];
		for (int i = 0; i < valores.length; i++) {
			valores[i] = lista.get(i).salidas[salida];
		}
		return resumir(valores);
	}

	/** Estadísticos de un valor por réplica, en cualquier orden. Ignora los NaN. */
	static Resumen resumir(double[] valoresPorReplica) {
		double[] valores = new double[valoresPorReplica.length];
		int n = 0;
		for (double x : valoresPorReplica) {
			if (!Double.isNaN(x)) {
				valores[n++] = x;
			}
		}
		double[] ordenados = Arrays.copyOf(valores, n);
		Arrays.sort(ordenados);
		return new Resumen(ordenados);
	}

	/**
	 * Percentil p (entre 0 y 1) de valores ya ordenados, con interpolación lineal
	 * entre estadísticos de orden en la posición (n − 1)·p. Es el método 7 de
	 * Hyndman y Fan, el mismo de PERCENTIL.INC de Excel, así que la cuenta se puede
	 * repetir en la planilla. Con 30 réplicas, P2,5 queda entre el 1.º y el 2.º
	 * valor y P97,5 entre el 29.º y el 30.º.
	 */
	static double percentil(double[] ordenados, double p) {
		int n = ordenados.length;
		if (n == 0) {
			return Double.NaN;
		}
		double h = (n - 1) * p;
		int i = (int) Math.floor(h);
		if (i >= n - 1) {
			return ordenados[n - 1];
		}
		return ordenados[i] + (h - i) * (ordenados[i + 1] - ordenados[i]);
	}

	private static void imprimirResumen(String escenario, List<RegistroDeReplicas.Resultado> lista, PrintStream out) {
		int fallas = 0;
		for (RegistroDeReplicas.Resultado r : lista) {
			if (!r.balancesOk) {
				fallas++;
			}
		}
		out.println();
		out.println("Resumen del escenario " + escenario + " (" + lista.size() + " réplicas; réplicas con algún balance fallido: "
				+ fallas + ")");
		out.printf("%-52s %10s %10s %24s %10s %10s %10s %10s %4s%n", "Salida", "Media", "Desvío", "IC 95 % de la media",
				"Mínimo", "Máximo", "P2,5", "P97,5", "n");
		for (int i = 0; i < RegistroDeReplicas.CANTIDAD_SALIDAS; i++) {
			Resumen r = resumir(lista, i);
			out.printf("%-52s %10.4f %10.4f [%10.4f, %10.4f] %10.4f %10.4f %10.4f %10.4f %4d%n",
					RegistroDeReplicas.NOMBRES_SALIDAS[i], r.media, r.desvio, r.icInf, r.icSup, r.minimo, r.maximo, r.p025,
					r.p975, r.n);
		}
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

		// Las columnas nuevas van después de n, para no mover las que ya existían.
		Path resumen = CARPETA_RESULTADOS.resolve("resumen.csv");
		try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(resumen, StandardCharsets.UTF_8))) {
			w.println("escenario;salida;media;desvio;ic95_inf;ic95_sup;n;minimo;maximo;p2_5;p97_5");
			for (String escenario : NOMBRES_ESCENARIOS) {
				List<RegistroDeReplicas.Resultado> lista = RegistroDeReplicas.resultadosDe(escenario);
				for (int i = 0; i < RegistroDeReplicas.CANTIDAD_SALIDAS; i++) {
					Resumen r = resumir(lista, i);
					w.println(String.format(LOCALE_CSV, "%s;%s;%.6f;%.6f;%.6f;%.6f;%d;%.6f;%.6f;%.6f;%.6f", escenario,
							RegistroDeReplicas.NOMBRES_SALIDAS[i], r.media, r.desvio, r.icInf, r.icSup, r.n, r.minimo,
							r.maximo, r.p025, r.p975));
				}
			}
		}
		out.println();
		out.println("CSV exportados: " + replicas.toAbsolutePath() + " y " + resumen.toAbsolutePath());
	}
}
