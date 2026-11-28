package internacion.experimentos;

import des.ProgramaPrincipal;
import internacion.componentespropios.Parametros;

/**
 * Prueba de verificación determinística (Enunciado 2.e; diseño §5.3).
 * Arribos con tiempo constante igual a la media de cada origen, una sola
 * gravedad, una cama por sector y traza activada.
 *
 * El sector se sigue sorteando con P_SECTOR y la semilla de la réplica 0: es
 * reproducible, pero no es constante. Ejecutar desde la raíz del repositorio.
 */
public final class PruebaDeterministica {

	private PruebaDeterministica() {
	}

	public static void main(String[] args) {
		Parametros.ARRIBOS_EXPONENCIALES = false;
		Parametros.P_GRAVEDAD = new double[] { 0, 1, 0, 0, 0 }; // solo gravedad 2 (5 días)
		Parametros.CAMAS = new int[] { 1, 1, 1 };
		Parametros.TRAZA = true;
		Parametros.escenarioActual = "prueba-determinística";
		Parametros.replicaActual = 0;
		ProgramaPrincipal.main(args);
	}
}
