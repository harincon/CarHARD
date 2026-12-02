package co.edu.uts.carhard.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class ClienteForm {

	@NotBlank(message = "Ingrese el documento")
	@Pattern(regexp = "[A-Z0-9]{5,20}", message = "Use de 5 a 20 letras o números, sin espacios")
	private String documento;

	@NotBlank(message = "Ingrese el nombre del cliente")
	@Size(max = 120, message = "Máximo 120 caracteres")
	private String nombres;

	@Size(max = 20, message = "Máximo 20 caracteres")
	private String telefono;

	@Size(max = 200, message = "Máximo 200 caracteres")
	private String direccion;

	@Size(max = 120, message = "Máximo 120 caracteres")
	@jakarta.validation.constraints.Email(message = "Correo no válido")
	private String correo;

	public String getDocumento() { return documento; }
	public void setDocumento(String v) { this.documento = v == null ? null : v.trim().toUpperCase(java.util.Locale.ROOT); }
	public String getNombres() { return nombres; }
	public void setNombres(String v) { this.nombres = v == null ? null : v.trim(); }
	public String getTelefono() { return telefono; }
	public void setTelefono(String v) { this.telefono = v == null ? null : v.trim(); }
	public String getDireccion() { return direccion; }
	public void setDireccion(String v) { this.direccion = v == null ? null : v.trim(); }
	public String getCorreo() { return correo; }
	public void setCorreo(String v) { this.correo = v == null || v.isBlank() ? null : v.trim(); }
}
