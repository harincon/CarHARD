package co.edu.uts.carhard.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "pruebas_ruta")
public class PruebaRuta {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_prueba")
	private Long id;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ResultadoPrueba resultado;

	@Column(length = 500)
	private String observaciones;

	@Column(nullable = false)
	private LocalDateTime fecha;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "id_orden", nullable = false)
	private OrdenTrabajo orden;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "id_jefe", nullable = false)
	private Usuario jefe;

	public Long getId() { return id; }
	public void setId(Long id) { this.id = id; }
	public ResultadoPrueba getResultado() { return resultado; }
	public void setResultado(ResultadoPrueba resultado) { this.resultado = resultado; }
	public String getObservaciones() { return observaciones; }
	public void setObservaciones(String observaciones) { this.observaciones = observaciones; }
	public LocalDateTime getFecha() { return fecha; }
	public void setFecha(LocalDateTime fecha) { this.fecha = fecha; }
	public OrdenTrabajo getOrden() { return orden; }
	public void setOrden(OrdenTrabajo orden) { this.orden = orden; }
	public Usuario getJefe() { return jefe; }
	public void setJefe(Usuario jefe) { this.jefe = jefe; }
}
