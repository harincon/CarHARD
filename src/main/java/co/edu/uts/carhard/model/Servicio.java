package co.edu.uts.carhard.model;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "servicios")
public class Servicio {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_servicio")
	private Long id;

	@Column(nullable = false, unique = true, length = 100)
	private String nombre;

	@Column(length = 300)
	private String descripcion;

	@Column(name = "precio_base", nullable = false, precision = 12, scale = 2)
	private BigDecimal precioBase;

	@Column(nullable = false)
	private boolean activo = true;

	public Long getId() { return id; }
	public void setId(Long id) { this.id = id; }
	public String getNombre() { return nombre; }
	public void setNombre(String nombre) { this.nombre = nombre; }
	public String getDescripcion() { return descripcion; }
	public void setDescripcion(String descripcion) { this.descripcion = descripcion; }
	public BigDecimal getPrecioBase() { return precioBase; }
	public void setPrecioBase(BigDecimal precioBase) { this.precioBase = precioBase; }
	public boolean isActivo() { return activo; }
	public void setActivo(boolean activo) { this.activo = activo; }
}
