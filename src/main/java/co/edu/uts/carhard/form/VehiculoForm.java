package co.edu.uts.carhard.form;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class VehiculoForm {

	@NotBlank(message = "Ingrese la placa")
	@Pattern(regexp = "[A-Z0-9]{5,10}", message = "Use de 5 a 10 letras o números, sin espacios")
	private String placa;

	@NotBlank(message = "Ingrese la marca")
	@Size(max = 50, message = "Máximo 50 caracteres")
	private String marca;

	@NotBlank(message = "Ingrese el modelo")
	@Size(max = 50, message = "Máximo 50 caracteres")
	private String modelo;

	@NotNull(message = "Ingrese el año")
	@Min(value = 1950, message = "El año debe ser 1950 o posterior")
	@Max(value = 2100, message = "El año no es válido")
	private Integer anio;

	@Size(max = 30, message = "Máximo 30 caracteres")
	private String color;

	@Size(max = 30, message = "Máximo 30 caracteres")
	private String vin;

	@NotNull(message = "Ingrese el kilometraje")
	@Min(value = 0, message = "El kilometraje no puede ser negativo")
	@Max(value = 5_000_000, message = "El kilometraje no es válido")
	private Integer kilometraje;

	public String getPlaca() { return placa; }
	public void setPlaca(String v) { this.placa = v == null ? null : v.trim().toUpperCase(java.util.Locale.ROOT); }
	public String getMarca() { return marca; }
	public void setMarca(String v) { this.marca = v == null ? null : v.trim(); }
	public String getModelo() { return modelo; }
	public void setModelo(String v) { this.modelo = v == null ? null : v.trim(); }
	public Integer getAnio() { return anio; }
	public void setAnio(Integer anio) { this.anio = anio; }
	public String getColor() { return color; }
	public void setColor(String v) { this.color = v == null ? null : v.trim(); }
	public String getVin() { return vin; }
	public void setVin(String v) { this.vin = v == null ? null : v.trim(); }
	public Integer getKilometraje() { return kilometraje; }
	public void setKilometraje(Integer kilometraje) { this.kilometraje = kilometraje; }
}
