package co.edu.uts.carhard;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;

import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.UsuarioRepository;
import co.edu.uts.carhard.security.SesionUsuario;

/**
 * Ayudas de prueba para simular usuarios con sesion iniciada. Como la sesion se revalida contra la BD,
 * los usuarios deben existir: {@link #como(RolNombre)} usa los usuarios semilla.
 */
public final class Sesiones {

	/** Lo asigna {@link Fixtures} al crearse en el contexto de pruebas. */
	static UsuarioRepository usuarios;

	private static final Map<RolNombre, String> SEMILLA = Map.of(
			RolNombre.ADMIN, "admin",
			RolNombre.RECEPCIONISTA, "recepcionista",
			RolNombre.MECANICO, "mecanico",
			RolNombre.JEFE_TALLER, "jefe",
			RolNombre.CLIENTE, "cliente.demo");

	private Sesiones() {
	}

	public static MockHttpSession como(RolNombre rol) {
		return como(usuarios.findByNombreUsuario(SEMILLA.get(rol)).orElseThrow());
	}

	public static MockHttpSession como(Usuario u) {
		return como(u.getId(), RolNombre.valueOf(u.getRol().getNombreRol()), u.isDebeCambiarClave());
	}

	public static MockHttpSession como(Long id, RolNombre rol, boolean debeCambiarClave) {
		MockHttpSession s = new MockHttpSession();
		s.setAttribute(SesionUsuario.ATTR, new SesionUsuario(id, "Usuario de prueba", rol, debeCambiarClave));
		return s;
	}

	public static String cuerpo(MvcResult r) throws Exception {
		return r.getResponse().getContentAsString(StandardCharsets.UTF_8);
	}
}
