package internacion.componentespropios;

import java.util.Random;

import des.LibreriaDeRutinas;

/**
 * Librería de rutinas con su propio Random y semilla (D23).
 *
 * Cada arribo sortea siempre en el mismo orden: próximo arribo, sector, gravedad
 * y autorización de traslado. La cantidad de sorteos por paciente no depende de
 * las camas, así que, con la misma semilla, todos los escenarios ven los mismos
 * pacientes (números aleatorios comunes).
 */
public class LibreriaDeRutinasInternacion extends LibreriaDeRutinas {

	private final Random random;

	public LibreriaDeRutinasInternacion() {
		super();
		this.random = new Random(Parametros.semillaReplica());
	}

	/** Lo invoca el XML para el EventoInicioSimulacion. Debe ser público y sin parámetros. */
	public double tiempoInicial() {
		return 0.0;
	}

	public double tiempoEntreArribos(int origen) {
		double media = Parametros.mediaArribos(origen);
		if (!Parametros.ARRIBOS_EXPONENCIALES) {
			return media;
		}
		return -media * Math.log(1.0 - random.nextDouble()); // PROVISORIO: exponencial sin ajustar
	}

	/** Código de sector 1..3. */
	public int sectorRequerido() {
		return discreta(Parametros.P_SECTOR) + 1;
	}

	/** Gravedad 1..5. */
	public int gravedad() {
		return discreta(Parametros.P_GRAVEDAD) + 1;
	}

	/** Determinístico por gravedad (D17): hoy no consume números aleatorios. */
	public double diasInternacion(int gravedad) {
		return Parametros.DIAS_POR_GRAVEDAD[gravedad - 1];
	}

	/** Se sortea para todos los pacientes, para mantener la sincronía entre escenarios. A CONFIRMAR D14. */
	public boolean autorizaTraslado() {
		return random.nextDouble() < Parametros.P_AUTORIZA_TRASLADO;
	}

	/** Transformada inversa de una distribución discreta. Devuelve el índice 0..n-1. */
	private int discreta(double[] p) {
		double u = random.nextDouble();
		double acumulada = 0.0;
		for (int i = 0; i < p.length; i++) {
			acumulada += p[i];
			if (u < acumulada) {
				return i;
			}
		}
		// Solo por redondeo (la suma da apenas menos que 1): último valor con probabilidad positiva.
		for (int i = p.length - 1; i >= 0; i--) {
			if (p[i] > 0) {
				return i;
			}
		}
		throw new IllegalStateException("Vector de probabilidades sin valores positivos");
	}
}
