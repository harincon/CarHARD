package co.edu.uts.carhard.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** HU-17: una nota de avance de la reparación. */
public class AvanceForm {

	@NotBlank(message = "Escriba la nota de avance")
	@Size(max = 500, message = "Máximo 500 caracteres")
	private String nota;

	public String getNota() { return nota; }
	public void setNota(String v) { this.nota = v == null ? null : v.trim(); }
}
