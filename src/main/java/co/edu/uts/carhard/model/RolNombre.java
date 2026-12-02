package co.edu.uts.carhard.model;

public enum RolNombre {
	ADMIN("Administrador"), RECEPCIONISTA("Recepcionista"), MECANICO("Mecánico"), JEFE_TALLER("Jefe de taller"), CLIENTE("Cliente");

	private final String etiqueta;

	RolNombre(String etiqueta) {
		this.etiqueta = etiqueta;
	}

	/** Nombre para mostrar al usuario (el nombre del enum se usa para la lógica y la base de datos). */
	public String etiqueta() {
		return etiqueta;
	}
}
