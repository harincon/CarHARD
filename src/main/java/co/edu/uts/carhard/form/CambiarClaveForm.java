package co.edu.uts.carhard.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class CambiarClaveForm {

	@NotBlank(message = "Ingrese la nueva clave")
	@Size(min = 8, max = 72, message = "La clave debe tener entre 8 y 72 caracteres")
	private String claveNueva;

	@NotBlank(message = "Confirme la nueva clave")
	private String confirmacion;

	public String getClaveNueva() { return claveNueva; }
	public void setClaveNueva(String claveNueva) { this.claveNueva = claveNueva; }
	public String getConfirmacion() { return confirmacion; }
	public void setConfirmacion(String confirmacion) { this.confirmacion = confirmacion; }
}
