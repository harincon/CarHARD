package co.edu.uts.carhard.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** HU-13 y HU-19: observación obligatoria al devolver un diagnóstico o una prueba de ruta. */
public class ObservacionForm {

	@NotBlank(message = "Escriba el motivo de la devolución")
	@Size(max = 500, message = "Máximo 500 caracteres")
	private String observacion;

	public String getObservacion() { return observacion; }
	public void setObservacion(String v) { this.observacion = v == null ? null : v.trim(); }
}
