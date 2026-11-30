package internacion.componentespropios;

import java.util.Random;

import des.LibreriaDeRutinas;


public class LibreriaDeRutinasInternacion extends LibreriaDeRutinas {

	private final Random random;

	public LibreriaDeRutinasInternacion() {
		super();
		this.random = new Random(Parametros.SEMILLA_BASE);
	}

	public double tiempoInicial() {
		return 0.0;
	}

	public double tiempoEntreArribos(int origen) {
		double media = Parametros.mediaArribos(origen);
		return -media * Math.log(1.0 - random.nextDouble()); 
	}

	public int sectorRequerido() {
		return discreta(Parametros.P_SECTOR) + 1;
	}


	public int gravedad() {
		return discreta(Parametros.P_GRAVEDAD) + 1;
	}


	public double diasInternacion(int gravedad) {
		return Parametros.DIAS_POR_GRAVEDAD[gravedad - 1];
	}

	private int discreta(double[] p) {
		double u = random.nextDouble();
		double acumulada = 0.0;
		for (int i = 0; i < p.length; i++) {
			acumulada += p[i];
			if (u < acumulada) {
				return i;
			}
		}

		for (int i = p.length - 1; i >= 0; i--) {
			if (p[i] > 0) {
				return i;
			}
		}
		throw new IllegalStateException("Vector de probabilidades sin valores positivos");
	}
}
