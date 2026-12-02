package co.edu.uts.carhard.form;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Datos de perfil que edita cada usuario (el nombre y el rol los administra el taller). */
public class PerfilForm {

	@Pattern(regexp = "[A-Za-z0-9.-]{5,20}", message = "De 5 a 20 caracteres: letras, números, punto o guion")
	private String identificacion;

	@Size(max = 60, message = "Máximo 60 caracteres")
	private String cargo;

	@Pattern(regexp = "[0-9+() -]{7,20}", message = "Teléfono no válido (7 a 20 dígitos)")
	private String telefono;

	@Size(max = 120, message = "Máximo 120 caracteres")
	@Email(message = "Correo no válido")
	private String correo;

	/** Un campo en blanco se guarda como "sin dato". */
	private static String vacioANulo(String v) {
		return v == null || v.isBlank() ? null : v.trim();
	}

	public String getIdentificacion() { return identificacion; }
	public void setIdentificacion(String v) { this.identificacion = vacioANulo(v); }
	public String getCargo() { return cargo; }
	public void setCargo(String v) { this.cargo = vacioANulo(v); }
	public String getTelefono() { return telefono; }
	public void setTelefono(String v) { this.telefono = vacioANulo(v); }
	public String getCorreo() { return correo; }
	public void setCorreo(String v) { this.correo = vacioANulo(v); }
}
