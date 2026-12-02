package co.edu.uts.carhard.config;

import org.springframework.web.servlet.HandlerInterceptor;

import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.UsuarioRepository;
import co.edu.uts.carhard.security.SesionUsuario;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Protege las rutas con la sesion HTTP.
 * Con {@code rolRequerido == null} exige sesion, la revalida contra la BD en cada peticion (un usuario
 * inactivado, eliminado o con otro rol pierde el acceso de inmediato) y aplica el cambio de clave pendiente.
 * Con un rol exige ademas ese rol y responde 403 en caso contrario.
 */
public class AuthInterceptor implements HandlerInterceptor {

	private final RolNombre rolRequerido;
	private final UsuarioRepository usuarios;

	public AuthInterceptor(RolNombre rolRequerido, UsuarioRepository usuarios) {
		this.rolRequerido = rolRequerido;
		this.usuarios = usuarios;
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
			throws Exception {
		HttpSession session = request.getSession(false);
		SesionUsuario usuario = session == null ? null : (SesionUsuario) session.getAttribute(SesionUsuario.ATTR);
		String contexto = request.getContextPath();
		if (usuario == null) {
			response.sendRedirect(contexto + "/login");
			return false;
		}
		if (rolRequerido == null) {
			usuario = revalidar(session, usuario);
			if (usuario == null) {
				response.sendRedirect(contexto + "/login");
				return false;
			}
			String ruta = request.getRequestURI().substring(contexto.length());
			boolean permitida = ruta.equals("/cambiar-clave") || ruta.equals("/logout");
			if (usuario.debeCambiarClave() && !permitida) {
				response.sendRedirect(contexto + "/cambiar-clave");
				return false;
			}
			return true;
		}
		if (usuario.rol() != rolRequerido) {
			response.sendError(HttpServletResponse.SC_FORBIDDEN);
			return false;
		}
		return true;
	}

	/** Devuelve la sesion al dia con la BD, o null (y la invalida) si el usuario ya no puede entrar. */
	private SesionUsuario revalidar(HttpSession session, SesionUsuario enSesion) {
		Usuario actual = usuarios.findConRolById(enSesion.idUsuario()).filter(Usuario::isActivo).orElse(null);
		if (actual == null) {
			session.invalidate();
			return null;
		}
		RolNombre rol = RolNombre.valueOf(actual.getRol().getNombreRol());
		if (rol == enSesion.rol() && actual.isDebeCambiarClave() == enSesion.debeCambiarClave()) {
			return enSesion;
		}
		SesionUsuario refrescada = new SesionUsuario(actual.getId(), actual.getNombreCompleto(), rol,
				actual.isDebeCambiarClave());
		session.setAttribute(SesionUsuario.ATTR, refrescada);
		return refrescada;
	}
}
