package co.edu.uts.carhard.controller;

import java.time.ZoneOffset;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import co.edu.uts.carhard.repository.FotoPerfilRepository;
import co.edu.uts.carhard.security.SesionUsuario;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/** Pone a disposición de todas las vistas los datos del usuario que muestran la barra superior y la lateral. */
@ControllerAdvice
public class DatosNavegacion {

	private final FotoPerfilRepository fotos;

	public DatosNavegacion(FotoPerfilRepository fotos) {
		this.fotos = fotos;
	}

	@ModelAttribute("nav")
	public Nav nav(HttpServletRequest request) {
		HttpSession session = request.getSession(false);
		SesionUsuario u = session == null ? null : (SesionUsuario) session.getAttribute(SesionUsuario.ATTR);
		return new Nav(u, fotos);
	}

	/** Se consulta la base solo si la vista pide la foto, y una sola vez por petición. */
	public static final class Nav {
		private final SesionUsuario usuario;
		private final FotoPerfilRepository fotos;
		private boolean consultada;
		private String foto;

		Nav(SesionUsuario usuario, FotoPerfilRepository fotos) {
			this.usuario = usuario;
			this.fotos = fotos;
		}

		/** URL de la foto del usuario (con su fecha para que el navegador la renueve al cambiarla) o null. */
		public String getFoto() {
			if (!consultada && usuario != null) {
				consultada = true;
				foto = fotos.fechaDe(usuario.idUsuario())
						.map(f -> "/perfil/foto?v=" + f.toInstant(ZoneOffset.UTC).toEpochMilli()).orElse(null);
			}
			return foto;
		}

		/** Hasta dos iniciales del nombre, para el avatar cuando no hay foto. */
		public String getIniciales() {
			if (usuario == null || usuario.nombreCompleto() == null) {
				return "?";
			}
			StringBuilder sb = new StringBuilder();
			for (String parte : usuario.nombreCompleto().trim().split("\s+")) {
				if (!parte.isEmpty() && sb.length() < 2) {
					sb.appendCodePoint(Character.toUpperCase(parte.codePointAt(0)));
				}
			}
			return sb.length() == 0 ? "?" : sb.toString();
		}
	}
}
