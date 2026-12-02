package co.edu.uts.carhard.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "roles")
public class Rol {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_rol")
	private Long id;

	@Column(name = "nombre_rol", nullable = false, unique = true, length = 30)
	private String nombreRol;

	@Column(length = 200)
	private String descripcion;

	public Long getId() { return id; }
	public void setId(Long id) { this.id = id; }
	public String getNombreRol() { return nombreRol; }
	public void setNombreRol(String nombreRol) { this.nombreRol = nombreRol; }
	public String getDescripcion() { return descripcion; }
	public void setDescripcion(String descripcion) { this.descripcion = descripcion; }
}
