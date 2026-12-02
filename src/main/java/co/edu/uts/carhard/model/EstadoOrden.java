package co.edu.uts.carhard.model;

import java.util.EnumSet;
import java.util.Set;

public enum EstadoOrden {
	RECIBIDO("Recibido"),
	EN_DIAGNOSTICO("En diagnóstico"),
	EN_REVISION_TECNICA("Revisión técnica"),
	ESPERANDO_APROBACION("Esperando aprobación"),
	EN_REPARACION("En reparación"),
	EN_PRUEBA_DE_RUTA("Prueba de ruta"),
	LISTO("Listo"),
	ENTREGADO("Entregado"),
	CERRADA_SIN_REPARAR("Cerrada sin reparar");

	/** Estados en los que la orden ya no esta activa. */
	public static final Set<EstadoOrden> FINALES = EnumSet.of(ENTREGADO, CERRADA_SIN_REPARAR);

	private final String etiqueta;

	EstadoOrden(String etiqueta) {
		this.etiqueta = etiqueta;
	}

	/** Nombre de la fase para mostrar en pantalla. */
	public String etiqueta() {
		return etiqueta;
	}
}
