package co.edu.uts.carhard.form;

import co.edu.uts.carhard.model.TipoDetalle;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * Una linea de la cotizacion. Para REPUESTO y SERVICIO solo se usa el id del catalogo y la cantidad:
 * la descripcion y el precio se copian del catalogo (HU-12). Para MANO_OBRA el mecanico escribe ambos.
 * <p>
 * "descripcion" y "valor" llegan como texto y solo se validan cuando la fila es MANO_OBRA (en el
 * controlador): en las demas filas el formulario oculta esos campos, y un error ahi no se veria.
 */
public class LineaCotizacionForm {

	private TipoDetalle tipo;

	private Long idRepuesto;

	private Long idServicio;

	private String descripcion;

	private String valor;

	@Min(value = 1, message = "La cantidad debe ser al menos 1")
	@Max(value = 999, message = "La cantidad es demasiado grande")
	private Integer cantidad;

	public TipoDetalle getTipo() { return tipo; }
	public void setTipo(TipoDetalle tipo) { this.tipo = tipo; }
	public Long getIdRepuesto() { return idRepuesto; }
	public void setIdRepuesto(Long idRepuesto) { this.idRepuesto = idRepuesto; }
	public Long getIdServicio() { return idServicio; }
	public void setIdServicio(Long idServicio) { this.idServicio = idServicio; }
	public String getDescripcion() { return descripcion; }
	public void setDescripcion(String v) { this.descripcion = v == null ? null : v.trim(); }
	public String getValor() { return valor; }
	public void setValor(String v) { this.valor = v == null ? null : v.trim(); }
	public Integer getCantidad() { return cantidad; }
	public void setCantidad(Integer cantidad) { this.cantidad = cantidad; }
}
