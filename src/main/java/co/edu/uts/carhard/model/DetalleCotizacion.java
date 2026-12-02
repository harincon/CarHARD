package co.edu.uts.carhard.model;

import java.math.BigDecimal;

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
@Table(name = "detalles_cotizacion")
public class DetalleCotizacion {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_detalle")
	private Long id;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private TipoDetalle tipo;

	@Column(nullable = false, length = 200)
	private String descripcion;

	@Column(nullable = false)
	private int cantidad;

	@Column(name = "valor_unitario", nullable = false, precision = 12, scale = 2)
	private BigDecimal valorUnitario;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "id_cotizacion", nullable = false)
	private Cotizacion cotizacion;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "id_repuesto")
	private Repuesto repuesto;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "id_servicio")
	private Servicio servicio;

	public Long getId() { return id; }
	public void setId(Long id) { this.id = id; }
	public TipoDetalle getTipo() { return tipo; }
	public void setTipo(TipoDetalle tipo) { this.tipo = tipo; }
	public String getDescripcion() { return descripcion; }
	public void setDescripcion(String descripcion) { this.descripcion = descripcion; }
	public int getCantidad() { return cantidad; }
	public void setCantidad(int cantidad) { this.cantidad = cantidad; }
	public BigDecimal getValorUnitario() { return valorUnitario; }
	public void setValorUnitario(BigDecimal valorUnitario) { this.valorUnitario = valorUnitario; }
	public Cotizacion getCotizacion() { return cotizacion; }
	public void setCotizacion(Cotizacion cotizacion) { this.cotizacion = cotizacion; }
	public Repuesto getRepuesto() { return repuesto; }
	public void setRepuesto(Repuesto repuesto) { this.repuesto = repuesto; }
	public Servicio getServicio() { return servicio; }
	public void setServicio(Servicio servicio) { this.servicio = servicio; }

	/** Valor unitario por cantidad (para mostrar en la cotizacion). */
	public BigDecimal totalLinea() { return valorUnitario.multiply(BigDecimal.valueOf(cantidad)); }
}
