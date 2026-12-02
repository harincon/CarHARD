package co.edu.uts.carhard.form;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public class ServicioForm {

	@NotBlank(message = "Ingrese el nombre del servicio")
	@Size(max = 100, message = "Máximo 100 caracteres")
	private String nombre;

	@Size(max = 300, message = "Máximo 300 caracteres")
	private String descripcion;

	@NotNull(message = "Ingrese el precio base")
	@Positive(message = "El precio debe ser mayor que cero")
	@Digits(integer = 10, fraction = 2, message = "Máximo 10 enteros y 2 decimales")
	private BigDecimal precioBase;

	public String getNombre() { return nombre; }
	public void setNombre(String v) { this.nombre = v == null ? null : v.trim(); }
	public String getDescripcion() { return descripcion; }
	public void setDescripcion(String v) { this.descripcion = v == null ? null : v.trim(); }
	public BigDecimal getPrecioBase() { return precioBase; }
	public void setPrecioBase(BigDecimal precioBase) { this.precioBase = precioBase; }
}
