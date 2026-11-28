package internacion.experimentos;

import des.ProgramaPrincipal;
import internacion.componentespropios.Parametros;

/**
 * Pruebas de verificación determinísticas (Enunciado 2.e; diseño §5.3). En las
 * dos, los arribos tienen tiempo constante igual a la media de cada origen, hay
 * una cama por sector y la traza está activada.
 *
 * <ul>
 * <li>{@code una-gravedad}: solo gravedad 2. El sector se sortea con P_SECTOR y
 * la semilla de la réplica 0, así que es reproducible pero no constante.</li>
 * <li>{@code traslado}: gravedades en secuencia fija 1, 3, 1, 3… (parámetro solo
 * para pruebas SECUENCIA_GRAVEDAD_PRUEBA) y sector fijo en PED. Es totalmente
 * determinística y pasa por la regla de traslado de revisarCamas (D14).</li>
 * </ul>
 *
 * Uso, desde la raíz del repositorio:
 * {@code java -cp out internacion.experimentos.PruebaDeterministica [una-gravedad|traslado]}.
 * Sin argumento corre las dos.
 */
public final class PruebaDeterministica {

	private PruebaDeterministica() {
	}

	// Copia de los valores base, tomada antes de que los casos los modifiquen.
	private static final double[] P_SECTOR_BASE = Parametros.P_SECTOR.clone();

	public static void main(String[] args) {
		String caso = args.length > 0 ? args[0] : "todos";
		switch (caso) {
		case "una-gravedad":
			casoUnaGravedad();
			break;
		case "traslado":
			casoTraslado();
			break;
		case "todos":
			casoUnaGravedad();
			casoTraslado();
			break;
		default:
			throw new IllegalArgumentException("Caso desconocido: " + caso + " (usar una-gravedad o traslado)");
		}
	}

	private static void casoUnaGravedad() {
		configurarComun("prueba-una-gravedad");
		Parametros.P_SECTOR = P_SECTOR_BASE.clone();
		Parametros.P_GRAVEDAD = new double[] { 0, 1, 0, 0, 0 }; // solo gravedad 2 (5 días)
		ProgramaPrincipal.main(new String[0]);
	}

	private static void casoTraslado() {
		configurarComun("prueba-traslado");
		Parametros.P_SECTOR = new double[] { 1, 0, 0 }; // sector fijo: PED
		Parametros.SECUENCIA_GRAVEDAD_PRUEBA = new int[] { 1, 3 }; // P1 gravedad 1, P2 gravedad 3, P3 gravedad 1…
		ProgramaPrincipal.main(new String[0]);
	}

	private static void configurarComun(String escenario) {
		Parametros.SECUENCIA_GRAVEDAD_PRUEBA = null; // cada caso define la suya
		Parametros.ARRIBOS_EXPONENCIALES = false;
		Parametros.CAMAS = new int[] { 1, 1, 1 };
		Parametros.TRAZA = true;
		Parametros.escenarioActual = escenario;
		Parametros.replicaActual = 0;
	}
}
