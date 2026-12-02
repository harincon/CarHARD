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
@Table(name = "diagnosticos")
public class Diagnostico {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_diagnostico")
	private Long id;

	@Column(nullable = false, unique = true, length = 20)
	private String serial;

	@Column(nullable = false, columnDefinition = "text")
	private String hallazgos;

	@Column(nullable = false)
	private LocalDateTime fecha;

	@Enumerated(EnumType.STRING)
	@Column(name = "estado_revision", nullable = false, length = 20)
	private EstadoRevision estadoRevision;

	@Column(name = "observacion_jefe", length = 500)
	private String observacionJefe;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "id_orden", nullable = false)
	private OrdenTrabajo orden;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "id_mecanico", nullable = false)
	private Usuario mecanico;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "id_jefe")
	private Usuario jefe;

	public Long getId() { return id; }
	public void setId(Long id) { this.id = id; }
	public String getSerial() { return serial; }
	public void setSerial(String serial) { this.serial = serial; }
	public String getHallazgos() { return hallazgos; }
	public void setHallazgos(String hallazgos) { this.hallazgos = hallazgos; }
	public LocalDateTime getFecha() { return fecha; }
	public void setFecha(LocalDateTime fecha) { this.fecha = fecha; }
	public EstadoRevision getEstadoRevision() { return estadoRevision; }
	public void setEstadoRevision(EstadoRevision estadoRevision) { this.estadoRevision = estadoRevision; }
	public String getObservacionJefe() { return observacionJefe; }
	public void setObservacionJefe(String observacionJefe) { this.observacionJefe = observacionJefe; }
	public OrdenTrabajo getOrden() { return orden; }
	public void setOrden(OrdenTrabajo orden) { this.orden = orden; }
	public Usuario getMecanico() { return mecanico; }
	public void setMecanico(Usuario mecanico) { this.mecanico = mecanico; }
	public Usuario getJefe() { return jefe; }
	public void setJefe(Usuario jefe) { this.jefe = jefe; }
}
