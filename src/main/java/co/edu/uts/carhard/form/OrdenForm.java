package co.edu.uts.carhard.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class OrdenForm {

	@NotNull(message = "Seleccione un vehículo")
	private Long idVehiculo;

	@NotBlank(message = "Ingrese el motivo de ingreso")
	@Size(max = 500, message = "Máximo 500 caracteres")
	private String motivoIngreso;

	public Long getIdVehiculo() { return idVehiculo; }
	public void setIdVehiculo(Long idVehiculo) { this.idVehiculo = idVehiculo; }
	public String getMotivoIngreso() { return motivoIngreso; }
	public void setMotivoIngreso(String v) { this.motivoIngreso = v == null ? null : v.trim(); }
}
