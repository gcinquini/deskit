package internacion.componentespropios;

/**
 * Todos los datos del modelo y de la corrida (docs/diseno-deskit.md §5.1).
 *
 * Unidad de tiempo: días (D20). Los arreglos por sector se indexan con
 * {@code codigo - 1} (PED, TIP, NEO) y los de gravedad con {@code gravedad - 1}.
 *
 * Los campos no son final para que CorridasDeProduccion y las pruebas de
 * verificación puedan modificarlos sin editar este archivo (además, javac copia
 * las constantes static final primitivas dentro de las clases que las usan).
 *
 * Valores provisorios (P_SECTOR y P_GRAVEDAD): conteos manuales del set de
 * ajuste (pacientes 1 a 242, 01/07 a 30/09/2026, 92 días) de
 * Pacientes_TP_internacion.pdf. Hay que verificarlos con la planilla (§5.2 del
 * diseño). Los valores marcados "SIMIO" o "confirmado con SIMIO" están cerrados
 * (CLAUDE.md §6).
 */
public final class Parametros {

	private Parametros() {
	}

	// ---- Capacidades (factores experimentales del MC). CorridasDeProduccion las cambia por escenario.
	public static int[] CAMAS = { 12, // PED — PROVISORIO (en la base figura como "estimado")
			4, // TIP — real (reporte del sanatorio)
			10 }; // NEO — real (reporte del sanatorio)

	// ---- Tiempo entre arribos por origen (MC: "tiempo entre arribos según origen"). Media en días.
	// Exponencial con las medias de SIMIO, que están en horas: se dividen por 24.
	public static boolean ARRIBOS_EXPONENCIALES = true; // SIMIO
	public static double MEDIA_ARRIBOS_GUARDIA = 17.43 / 24; // SIMIO: 17,43 h ≈ 0,7263 días
	public static double MEDIA_ARRIBOS_CONSULTORIO = 31.18 / 24; // SIMIO: 31,18 h ≈ 1,2992 días
	public static double MEDIA_ARRIBOS_DERIVACION = 41.24 / 24; // SIMIO: 41,24 h ≈ 1,7183 días

	// ---- Sector requerido {PED, TIP, NEO}, independiente del origen (D16)
	public static double[] P_SECTOR = { 175 / 242.0, 43 / 242.0, 24 / 242.0 }; // PROVISORIO

	// ---- Gravedad 1..5, distribución global (D16)
	public static double[] P_GRAVEDAD = { 65 / 242.0, 79 / 242.0, 50 / 242.0, 34 / 242.0, 14 / 242.0 }; // PROVISORIO

	// ---- Días de internación por gravedad 1..5, determinísticos (D17)
	public static double[] DIAS_POR_GRAVEDAD = { 1, 5, 10, 20, 30 }; // PROVISORIO (supuesto "editable" de la base)

	// ---- Corrida y experimentación
	public static double HORIZONTE_DIAS = 365; // confirmado con SIMIO
	public static double CALENTAMIENTO_DIAS = 0; // confirmado con SIMIO
	public static int REPLICAS = 30; // PROVISORIO
	public static long SEMILLA_BASE = 20261124L; // PROVISORIO (la de la base sintética, solo por trazabilidad)
	public static boolean TRAZA = true; // CorridasDeProduccion la pone en false

	// ---- Estado de la ejecución (lo escribe CorridasDeProduccion)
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

	/** Longitud de la ventana de medición (D22). */
	public static double duracionVentana() {
		return HORIZONTE_DIAS - CALENTAMIENTO_DIAS;
	}
}
