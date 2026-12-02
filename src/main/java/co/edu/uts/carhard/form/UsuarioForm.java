package co.edu.uts.carhard.form;

import co.edu.uts.carhard.model.RolNombre;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class UsuarioForm {

	@NotBlank(message = "Ingrese el nombre completo")
	@Size(max = 120, message = "Máximo 120 caracteres")
	private String nombreCompleto;

	@NotBlank(message = "Ingrese el nombre de usuario")
	@Size(min = 4, max = 40, message = "Debe tener entre 4 y 40 caracteres")
	@Pattern(regexp = "[a-z0-9._-]*", message = "Use solo letras, números, punto, guion o guion bajo")
	private String nombreUsuario;

	@NotNull(message = "Seleccione un rol")
	private RolNombre rol;

	@Size(min = 8, max = 72, message = "La clave debe tener entre 8 y 72 caracteres")
	private String password;

	public String getNombreCompleto() { return nombreCompleto; }
	public void setNombreCompleto(String v) { this.nombreCompleto = v == null ? null : v.trim(); }
	public String getNombreUsuario() { return nombreUsuario; }
	public void setNombreUsuario(String v) { this.nombreUsuario = v == null ? null : v.trim().toLowerCase(java.util.Locale.ROOT); }
	public RolNombre getRol() { return rol; }
	public void setRol(RolNombre rol) { this.rol = rol; }
	public String getPassword() { return password; }
	public void setPassword(String password) { this.password = password; }
}
