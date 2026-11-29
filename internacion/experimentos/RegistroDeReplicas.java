package internacion.experimentos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Acumula las salidas de cada réplica. Lo escribe GeneradorDeReportesInternacion
 * y lo lee CorridasDeProduccion. Su estado estático persiste entre las llamadas
 * a ProgramaPrincipal.main(), a propósito (D24).
 */
public final class RegistroDeReplicas {

	private RegistroDeReplicas() {
	}

	/**
	 * Las 11 salidas del MC y, al final, dos auxiliares que no son salidas del MC
	 * pero sirven para comparar con SIMIO: traslados totales y llegadas totales.
	 */
	public static final String[] NOMBRES_SALIDAS = { "Pacientes internados en Pediatría",
			"Pacientes internados en Terapia Intensiva Pediátrica", "Pacientes internados en Neonatología",
			"Pacientes derivados al Hospital de Niños", "Pacientes que esperaron en el SEMET",
			"Tiempo promedio de espera en el SEMET (días)", "% de pacientes que consiguen cama sin espera",
			"% de utilización de camas en Pediatría", "% de utilización de camas en Terapia Intensiva",
			"% de utilización de camas en Neonatología", "Longitud promedio de la cola", //
			"Traslados (auxiliar)", "Llegadas totales (auxiliar)" };

	/** Salidas del MC: los índices 0..10. */
	public static final int CANTIDAD_SALIDAS_MC = 11;
	/** Índices de las auxiliares. */
	public static final int AUX_TRASLADOS = 11;
	public static final int AUX_LLEGADAS = 12;

	public static final int CANTIDAD_SALIDAS = NOMBRES_SALIDAS.length;

	public static final class Resultado {
		public final String escenario;
		public final int replica;
		public final double[] salidas;
		/**
		 * Llegadas en la ventana por origen (guardia, consultorio, derivación). Va
		 * aparte de las salidas para no cambiar las columnas de replicas.csv; la
		 * usa CorridaDeValidacion.
		 */
		public final double[] llegadasPorOrigen;
		public final boolean balancesOk;

		Resultado(String escenario, int replica, double[] salidas, double[] llegadasPorOrigen, boolean balancesOk) {
			this.escenario = escenario;
			this.replica = replica;
			this.salidas = salidas.clone();
			this.llegadasPorOrigen = llegadasPorOrigen.clone();
			this.balancesOk = balancesOk;
		}
	}

	private static final List<Resultado> resultados = new ArrayList<>();

	public static void registrar(String escenario, int replica, double[] salidas, double[] llegadasPorOrigen,
			boolean balancesOk) {
		resultados.add(new Resultado(escenario, replica, salidas, llegadasPorOrigen, balancesOk));
	}

	public static List<Resultado> resultadosDe(String escenario) {
		List<Resultado> lista = new ArrayList<>();
		for (Resultado r : resultados) {
			if (r.escenario.equals(escenario)) {
				lista.add(r);
			}
		}
		return lista;
	}

	public static List<Resultado> todos() {
		return Collections.unmodifiableList(resultados);
	}

	public static void limpiar() {
		resultados.clear();
	}
}
