package internacion.experimentos;

import java.util.List;

import internacion.componentespropios.Parametros;

/**
 * Prueba de independencia de semilla (técnica de verificación de la cátedra).
 * Corre el escenario base con tres juegos de semillas que no se superponen y
 * compara la media de cada salida del juego de producción con la de los otros
 * dos.
 *
 * Para cada par informa el IC 95 % de la diferencia de medias (Welch, varianzas
 * distintas). Si contiene al 0, no hay evidencia de que los resultados dependan
 * del juego de semillas. Con 13 salidas × 2 comparaciones al 95 %, se esperan
 * alrededor de 1,3 rechazos solo por azar.
 *
 * No modifica resultados/: los CSV de producción siguen siendo los de
 * CorridasDeProduccion.
 *
 * Uso, desde la raíz del repositorio:
 * {@code java -cp out internacion.experimentos.PruebaIndependenciaSemilla}.
 */
public final class PruebaIndependenciaSemilla {

	private PruebaIndependenciaSemilla() {
	}

	/**
	 * Desplazamientos de la semilla base. El 0 es el juego de producción
	 * (semillas 20261124 a 20261153); los otros dos empiezan 1000 y 2000 más
	 * adelante, así que no comparten ninguna semilla con él.
	 */
	static final long[] DESPLAZAMIENTOS = { 0, 1000, 2000 };

	public static void main(String[] args) {
		long semillaOriginal = Parametros.SEMILLA_BASE;
		RegistroDeReplicas.limpiar();
		@SuppressWarnings("unchecked")
		List<RegistroDeReplicas.Resultado>[] juegos = new List[DESPLAZAMIENTOS.length];
		long[] bases = new long[DESPLAZAMIENTOS.length];
		try {
			for (int j = 0; j < DESPLAZAMIENTOS.length; j++) {
				bases[j] = semillaOriginal + DESPLAZAMIENTOS[j];
				Parametros.SEMILLA_BASE = bases[j];
				juegos[j] = CorridasDeProduccion.correrEscenario("semillas-" + bases[j],
						CorridasDeProduccion.CAMAS_ESCENARIOS[0], System.out);
			}
		} finally {
			Parametros.SEMILLA_BASE = semillaOriginal;
		}

		int rechazos = 0;
		int pruebas = 0;
		for (int j = 1; j < DESPLAZAMIENTOS.length; j++) {
			System.out.println();
			System.out.printf("Semillas %d–%d (producción) vs %d–%d: IC 95 %% de la diferencia de medias (Welch)%n",
					bases[0], bases[0] + Parametros.REPLICAS - 1, bases[j], bases[j] + Parametros.REPLICAS - 1);
			System.out.printf("%-52s %10s %10s %24s  %s%n", "Salida", "Media A", "Media B", "IC de A − B", "Resultado");
			for (int i = 0; i < RegistroDeReplicas.CANTIDAD_SALIDAS; i++) {
				CorridasDeProduccion.Resumen a = CorridasDeProduccion.resumir(juegos[0], i);
				CorridasDeProduccion.Resumen b = CorridasDeProduccion.resumir(juegos[j], i);
				double[] ic = icDiferenciaWelch(a, b);
				boolean contieneCero = ic[0] <= 0 && 0 <= ic[1];
				pruebas++;
				if (!contieneCero) {
					rechazos++;
				}
				System.out.printf("%-52s %10.4f %10.4f [%10.4f, %10.4f]  %s%n", RegistroDeReplicas.NOMBRES_SALIDAS[i],
						a.media, b.media, ic[0], ic[1], contieneCero ? "contiene al 0" : "NO contiene al 0");
			}
		}
		System.out.println();
		System.out.println("Comparaciones: " + pruebas + "; IC que no contienen al 0: " + rechazos
				+ " (esperables por azar: " + String.format("%.1f", 0.05 * pruebas) + ")");
	}

	/** {límite inferior, límite superior} del IC 95 % de media(a) − media(b), con grados de libertad de Welch. */
	static double[] icDiferenciaWelch(CorridasDeProduccion.Resumen a, CorridasDeProduccion.Resumen b) {
		double va = a.desvio * a.desvio / a.n;
		double vb = b.desvio * b.desvio / b.n;
		double error = Math.sqrt(va + vb);
		double diferencia = a.media - b.media;
		if (error == 0) {
			return new double[] { diferencia, diferencia };
		}
		double gl = (va + vb) * (va + vb) / (va * va / (a.n - 1) + vb * vb / (b.n - 1));
		double t = CorridasDeProduccion.tStudent975((int) Math.floor(gl));
		return new double[] { diferencia - t * error, diferencia + t * error };
	}
}
