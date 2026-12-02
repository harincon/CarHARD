package co.edu.uts.carhard.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "usuarios")
public class Usuario {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_usuario")
	private Long id;

	@Column(name = "nombre_completo", nullable = false, length = 120)
	private String nombreCompleto;

	@Column(name = "nombre_usuario", nullable = false, unique = true, length = 40)
	private String nombreUsuario;

	@Column(name = "password_hash", nullable = false, length = 255)
	private String passwordHash;

	@Column(nullable = false)
	private boolean activo = true;

	@Column(name = "debe_cambiar_clave", nullable = false)
	private boolean debeCambiarClave;

	@Column(length = 20)
	private String identificacion;

	@Column(length = 60)
	private String cargo;

	@Column(length = 20)
	private String telefono;

	@Column(length = 120)
	private String correo;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "id_rol", nullable = false)
	private Rol rol;

	public Long getId() { return id; }
	public void setId(Long id) { this.id = id; }
	public String getNombreCompleto() { return nombreCompleto; }
	public void setNombreCompleto(String nombreCompleto) { this.nombreCompleto = nombreCompleto; }
	public String getNombreUsuario() { return nombreUsuario; }
	public void setNombreUsuario(String nombreUsuario) { this.nombreUsuario = nombreUsuario; }
	public String getPasswordHash() { return passwordHash; }
	public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
	public boolean isActivo() { return activo; }
	public void setActivo(boolean activo) { this.activo = activo; }
	public boolean isDebeCambiarClave() { return debeCambiarClave; }
	public void setDebeCambiarClave(boolean debeCambiarClave) { this.debeCambiarClave = debeCambiarClave; }
	public String getIdentificacion() { return identificacion; }
	public void setIdentificacion(String identificacion) { this.identificacion = identificacion; }
	public String getCargo() { return cargo; }
	public void setCargo(String cargo) { this.cargo = cargo; }
	public String getTelefono() { return telefono; }
	public void setTelefono(String telefono) { this.telefono = telefono; }
	public String getCorreo() { return correo; }
	public void setCorreo(String correo) { this.correo = correo; }
	public Rol getRol() { return rol; }
	public void setRol(Rol rol) { this.rol = rol; }
}
