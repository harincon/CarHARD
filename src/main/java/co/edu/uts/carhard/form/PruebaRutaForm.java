package co.edu.uts.carhard.form;

import jakarta.validation.constraints.Size;

/** HU-19: observaciones opcionales al aprobar la prueba de ruta. */
public class PruebaRutaForm {

	@Size(max = 500, message = "Máximo 500 caracteres")
	private String observaciones;

	public String getObservaciones() { return observaciones; }
	public void setObservaciones(String v) { this.observaciones = v == null ? null : v.trim(); }
}
