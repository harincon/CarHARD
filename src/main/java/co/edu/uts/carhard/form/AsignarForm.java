package co.edu.uts.carhard.form;

import jakarta.validation.constraints.NotNull;

public class AsignarForm {

	@NotNull(message = "Seleccione un mecánico")
	private Long idMecanico;

	public Long getIdMecanico() { return idMecanico; }
	public void setIdMecanico(Long idMecanico) { this.idMecanico = idMecanico; }
}
