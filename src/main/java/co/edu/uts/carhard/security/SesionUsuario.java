package co.edu.uts.carhard.security;

import java.io.Serializable;

import co.edu.uts.carhard.model.RolNombre;

/** Datos del usuario autenticado que se guardan en la sesion HTTP. */
public record SesionUsuario(Long idUsuario, String nombreCompleto, RolNombre rol, boolean debeCambiarClave)
		implements Serializable {

	public static final String ATTR = "usuario";
}
