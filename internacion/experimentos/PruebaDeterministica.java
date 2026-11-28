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
 * <li>{@code traslado}: gravedades 1 y 3 (50 % cada una, con la misma semilla) y
 * sector fijo en PED. Pasa por la regla de traslado de revisarCamas (D14).</li>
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
		Parametros.P_GRAVEDAD = new double[] { 0.5, 0, 0.5, 0, 0 }; // gravedades 1 y 3
		ProgramaPrincipal.main(new String[0]);
	}

	private static void configurarComun(String escenario) {
		Parametros.ARRIBOS_EXPONENCIALES = false;
		Parametros.CAMAS = new int[] { 1, 1, 1 };
		Parametros.TRAZA = true;
		Parametros.escenarioActual = escenario;
		Parametros.replicaActual = 0;
	}
}
