package co.edu.uts.carhard.model;

import java.math.BigDecimal;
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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "cotizaciones")
public class Cotizacion {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_cotizacion")
	private Long id;

	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal subtotal;

	@Column(name = "porcentaje_iva", nullable = false, precision = 5, scale = 2)
	private BigDecimal porcentajeIva;

	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal total;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private EstadoCotizacion estado;

	@Column(name = "fecha_respuesta")
	private LocalDateTime fechaRespuesta;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "id_diagnostico", nullable = false, unique = true)
	private Diagnostico diagnostico;

	public Long getId() { return id; }
	public void setId(Long id) { this.id = id; }
	public BigDecimal getSubtotal() { return subtotal; }
	public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }
	public BigDecimal getPorcentajeIva() { return porcentajeIva; }
	public void setPorcentajeIva(BigDecimal porcentajeIva) { this.porcentajeIva = porcentajeIva; }
	public BigDecimal getTotal() { return total; }
	public void setTotal(BigDecimal total) { this.total = total; }
	public EstadoCotizacion getEstado() { return estado; }
	public void setEstado(EstadoCotizacion estado) { this.estado = estado; }
	public LocalDateTime getFechaRespuesta() { return fechaRespuesta; }
	public void setFechaRespuesta(LocalDateTime fechaRespuesta) { this.fechaRespuesta = fechaRespuesta; }
	public Diagnostico getDiagnostico() { return diagnostico; }
	public void setDiagnostico(Diagnostico diagnostico) { this.diagnostico = diagnostico; }
}
