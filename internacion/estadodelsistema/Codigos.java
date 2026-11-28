package internacion.estadodelsistema;

/**
 * Códigos de la tabla lateral de la hoja Paciente del Modelo de Diseño y fases
 * del diagrama de estados del Paciente del Modelo Conceptual.
 * Los arreglos indexados por sector u origen usan {@code codigo - 1}.
 */
public final class Codigos {

	private Codigos() {
	}

	// Origen (tabla lateral del MD)
	public static final int ORIGEN_GUARDIA = 1;
	public static final int ORIGEN_CONSULTORIO = 2;
	public static final int ORIGEN_DERIVACION = 3;

	// Sector (tabla lateral del MD)
	public static final int SECTOR_PED = 1;
	public static final int SECTOR_TIP = 2;
	public static final int SECTOR_NEO = 3;
	public static final int CANTIDAD_SECTORES = 3;

	// Tipo de egreso (tabla lateral del MD). D6: entero en lugar de String.
	public static final int EGRESO_EN_SISTEMA = 0;
	public static final int EGRESO_ALTA = 1;
	public static final int EGRESO_TRASLADO = 2;
	public static final int EGRESO_DERIVACION = 3;

	// Fases del Paciente: estados del diagrama del MC (D5).
	public static final String FASE_INGRESANDO = "INGRESANDO";
	public static final String FASE_EN_ESPERA = "EN_ESPERA";
	public static final String FASE_INTERNADO = "INTERNADO";
	public static final String FASE_SALIENDO = "SALIENDO";

	public static String nombreSector(int codigo) {
		switch (codigo) {
		case SECTOR_PED:
			return "PED";
		case SECTOR_TIP:
			return "TIP";
		case SECTOR_NEO:
			return "NEO";
		default:
			throw new IllegalArgumentException("Sector inexistente: " + codigo);
		}
	}

	public static String nombreOrigen(int codigo) {
		switch (codigo) {
		case ORIGEN_GUARDIA:
			return "guardia";
		case ORIGEN_CONSULTORIO:
			return "consultorio";
		case ORIGEN_DERIVACION:
			return "derivación";
		default:
			throw new IllegalArgumentException("Origen inexistente: " + codigo);
		}
	}

	public static String nombreEgreso(int codigo) {
		switch (codigo) {
		case EGRESO_EN_SISTEMA:
			return "en sistema";
		case EGRESO_ALTA:
			return "alta";
		case EGRESO_TRASLADO:
			return "traslado";
		case EGRESO_DERIVACION:
			return "derivación";
		default:
			throw new IllegalArgumentException("Tipo de egreso inexistente: " + codigo);
		}
	}
}
