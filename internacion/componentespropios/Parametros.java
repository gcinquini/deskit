package internacion.componentespropios;

/*
Todos los datos del modelo y de la corrida 
 */
public final class Parametros {

	private Parametros() {
	}


	public static int[] CAMAS = { 12, 
			4,
			10 }; 

	// ---- Tiempo entre arribos por origen 
	public static boolean ARRIBOS_EXPONENCIALES = true;
	public static double MEDIA_ARRIBOS_GUARDIA = 23.35 / 24; 
	public static double MEDIA_ARRIBOS_CONSULTORIO = 42.94 / 24; 
	public static double MEDIA_ARRIBOS_DERIVACION = 49.88 / 24; 

	
	public static double[] P_SECTOR = { 0.7016, 0.1976, 0.1008 }; 

	
	public static double[] P_GRAVEDAD = { 0.1855, 0.2863, 0.2500, 0.0847, 0.1935 };

	
	public static double[] DIAS_POR_GRAVEDAD = { 1, 5, 10, 20, 30 }; 

	// ---- SOLO PARA PRUEBAS.
	public static int[] SECUENCIA_GRAVEDAD_PRUEBA = null;


	public static double HORIZONTE_DIAS = 365; 
	public static double CALENTAMIENTO_DIAS = 0;
	public static int REPLICAS = 30;
	public static long SEMILLA_BASE = 20261124L; 
	public static boolean TRAZA = true; 


	public static String escenarioActual = "base";
	public static int replicaActual = 0;

	public static long semillaReplica() {
		return SEMILLA_BASE + replicaActual;
	}

	public static double mediaArribos(int origen) {
		switch (origen) {
		case 1:
			return MEDIA_ARRIBOS_GUARDIA;
		case 2:
			return MEDIA_ARRIBOS_CONSULTORIO;
		case 3:
			return MEDIA_ARRIBOS_DERIVACION;
		default:
			throw new IllegalArgumentException("Origen inexistente: " + origen);
		}
	}


	public static double duracionVentana() {
		return HORIZONTE_DIAS - CALENTAMIENTO_DIAS;
	}
}
