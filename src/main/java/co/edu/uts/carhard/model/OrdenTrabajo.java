package co.edu.uts.carhard.model;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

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
@Table(name = "ordenes_trabajo")
public class OrdenTrabajo {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_orden")
	private Long id;

	@Column(name = "numero_orden", nullable = false, unique = true, length = 20)
	private String numeroOrden;

	@Column(name = "motivo_ingreso", nullable = false, length = 500)
	private String motivoIngreso;

	@Column(name = "fecha_ingreso", nullable = false)
	private LocalDateTime fechaIngreso;

	@Column(name = "fecha_entrega")
	private LocalDateTime fechaEntrega;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private EstadoOrden estado;

	@Column(name = "notas_avance", columnDefinition = "text")
	private String notasAvance;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "id_vehiculo", nullable = false)
	private Vehiculo vehiculo;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "id_recepcionista", nullable = false)
	private Usuario recepcionista;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "id_mecanico")
	private Usuario mecanico;

	public Long getId() { return id; }
	public void setId(Long id) { this.id = id; }
	public String getNumeroOrden() { return numeroOrden; }
	public void setNumeroOrden(String numeroOrden) { this.numeroOrden = numeroOrden; }
	public String getMotivoIngreso() { return motivoIngreso; }
	public void setMotivoIngreso(String motivoIngreso) { this.motivoIngreso = motivoIngreso; }
	public LocalDateTime getFechaIngreso() { return fechaIngreso; }
	public void setFechaIngreso(LocalDateTime fechaIngreso) { this.fechaIngreso = fechaIngreso; }
	public LocalDateTime getFechaEntrega() { return fechaEntrega; }
	public void setFechaEntrega(LocalDateTime fechaEntrega) { this.fechaEntrega = fechaEntrega; }
	public EstadoOrden getEstado() { return estado; }
	public void setEstado(EstadoOrden estado) { this.estado = estado; }
	public String getNotasAvance() { return notasAvance; }
	public void setNotasAvance(String notasAvance) { this.notasAvance = notasAvance; }
	public Vehiculo getVehiculo() { return vehiculo; }
	public void setVehiculo(Vehiculo vehiculo) { this.vehiculo = vehiculo; }
	public Usuario getRecepcionista() { return recepcionista; }
	public void setRecepcionista(Usuario recepcionista) { this.recepcionista = recepcionista; }
	public Usuario getMecanico() { return mecanico; }
	public void setMecanico(Usuario mecanico) { this.mecanico = mecanico; }

	/** Notas de avance, una por linea y en el orden en que se escribieron. */
	public List<String> getNotasAvanceLineas() {
		if (notasAvance == null || notasAvance.isBlank()) {
			return List.of();
		}
		return Arrays.stream(notasAvance.split("\\R")).filter(l -> !l.isBlank()).toList();
	}
}
