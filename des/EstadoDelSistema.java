package des;

/**
 * Colección de variables de estado necesarias para describir el sistema en un
 * momento particular.
 * 
 * @Objective Colección de variables de estado necesarias para describir el
 *            sistema en un punto en el tiempo.
 * @role Extension Point
 * @xmlBinding {@code <modelo>}
 */
public abstract class EstadoDelSistema {

	/**
	 * Constructor por defecto.
	 */
	public EstadoDelSistema() {
	}

	/**
	 * Inicializa las variables de estado al inicio de la simulación
	 * 
	 * @Objective Configurar el estado inicial del modelo.
	 * @simulationPhase Inicialización.
	 */
	public abstract void inicializar();

}
