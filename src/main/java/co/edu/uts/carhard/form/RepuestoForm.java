package co.edu.uts.carhard.form;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public class RepuestoForm {

	@NotBlank(message = "Ingrese el código")
	@Size(max = 30, message = "Máximo 30 caracteres")
	@Pattern(regexp = "[A-Z0-9._-]*", message = "Use solo letras, números, punto, guion o guion bajo")
	private String codigo;

	@NotBlank(message = "Ingrese el nombre del repuesto")
	@Size(max = 100, message = "Máximo 100 caracteres")
	private String nombre;

	@NotNull(message = "Ingrese el precio unitario")
	@Positive(message = "El precio debe ser mayor que cero")
	@Digits(integer = 10, fraction = 2, message = "Máximo 10 enteros y 2 decimales")
	private BigDecimal precioUnitario;

	@NotNull(message = "Ingrese el stock")
	@Min(value = 0, message = "El stock no puede ser negativo")
	@Max(value = 1_000_000, message = "El stock es demasiado grande")
	private Integer stock;

	public String getCodigo() { return codigo; }
	public void setCodigo(String v) { this.codigo = v == null ? null : v.trim().toUpperCase(java.util.Locale.ROOT); }
	public String getNombre() { return nombre; }
	public void setNombre(String v) { this.nombre = v == null ? null : v.trim(); }
	public BigDecimal getPrecioUnitario() { return precioUnitario; }
	public void setPrecioUnitario(BigDecimal precioUnitario) { this.precioUnitario = precioUnitario; }
	public Integer getStock() { return stock; }
	public void setStock(Integer stock) { this.stock = stock; }
}
