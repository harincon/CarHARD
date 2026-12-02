package co.edu.uts.carhard.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class LoginForm {

	@NotBlank(message = "Ingrese su usuario")
	@Size(max = 40, message = "Máximo 40 caracteres")
	private String nombreUsuario;

	@NotBlank(message = "Ingrese su clave")
	@Size(max = 72, message = "Máximo 72 caracteres")
	private String password;

	public String getNombreUsuario() { return nombreUsuario; }
	public void setNombreUsuario(String nombreUsuario) { this.nombreUsuario = nombreUsuario; }
	public String getPassword() { return password; }
	public void setPassword(String password) { this.password = password; }
}
