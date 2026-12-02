package co.edu.uts.carhard.controller;

import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import co.edu.uts.carhard.form.CambiarClaveForm;
import co.edu.uts.carhard.form.LoginForm;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.UsuarioRepository;
import co.edu.uts.carhard.security.PasswordHasher;
import co.edu.uts.carhard.security.SesionUsuario;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

@Controller
public class LoginController {

	static final String ERROR_CREDENCIALES = "Credenciales inválidas";
	private static final String HASH_FICTICIO = PasswordHasher.hash("clave-que-no-pertenece-a-nadie");

	private final UsuarioRepository usuarios;

	public LoginController(UsuarioRepository usuarios) {
		this.usuarios = usuarios;
	}

	/** HU-00: pagina de aterrizaje publica (no exige sesion). */
	@GetMapping("/")
	public String raiz() {
		return "index";
	}

	@GetMapping("/login")
	public String formulario(HttpSession session, Model model) {
		if (session.getAttribute(SesionUsuario.ATTR) != null) {
			return "redirect:/inicio";
		}
		model.addAttribute("form", new LoginForm());
		return "login";
	}

	@PostMapping("/login")
	@Transactional(readOnly = true)
	public String iniciarSesion(@Valid @ModelAttribute("form") LoginForm form, BindingResult errores,
			HttpServletRequest request, Model model) {
		if (errores.hasErrors()) {
			return "login";
		}
		String nombre = form.getNombreUsuario().trim().toLowerCase(java.util.Locale.ROOT);
		Usuario usuario = usuarios.findByNombreUsuario(nombre).orElse(null);
		// Siempre se calcula un hash (aunque el usuario no exista) para que el tiempo de respuesta no delate si existe.
		boolean claveCorrecta = PasswordHasher.matches(form.getPassword(),
				usuario == null ? HASH_FICTICIO : usuario.getPasswordHash());
		if (usuario == null || !usuario.isActivo() || !claveCorrecta) {
			model.addAttribute("error", ERROR_CREDENCIALES);
			return "login";
		}
		if (request.getSession(false) != null) {
			request.changeSessionId();
		}
		request.getSession(true).setAttribute(SesionUsuario.ATTR, new SesionUsuario(usuario.getId(),
				usuario.getNombreCompleto(), RolNombre.valueOf(usuario.getRol().getNombreRol()),
				usuario.isDebeCambiarClave()));
		return "redirect:/inicio";
	}

	@PostMapping("/logout")
	public String cerrarSesion(HttpSession session) {
		session.invalidate();
		return "redirect:/login";
	}

	@GetMapping("/cambiar-clave")
	public String formularioCambioClave(Model model) {
		model.addAttribute("form", new CambiarClaveForm());
		return "cambiar-clave";
	}

	@PostMapping("/cambiar-clave")
	@Transactional
	public String cambiarClave(@Valid @ModelAttribute("form") CambiarClaveForm form, BindingResult errores,
			HttpSession session, RedirectAttributes flash) {
		SesionUsuario actual = (SesionUsuario) session.getAttribute(SesionUsuario.ATTR);
		Usuario usuario = usuarios.findById(actual.idUsuario()).orElse(null);
		if (usuario == null) {
			session.invalidate();
			return "redirect:/login";
		}
		if (!errores.hasFieldErrors("claveNueva") && !errores.hasFieldErrors("confirmacion")
				&& !form.getClaveNueva().equals(form.getConfirmacion())) {
			errores.rejectValue("confirmacion", "noCoincide", "Las claves no coinciden");
		}
		if (!errores.hasFieldErrors("claveNueva")
				&& PasswordHasher.matches(form.getClaveNueva(), usuario.getPasswordHash())) {
			errores.rejectValue("claveNueva", "igual", "La nueva clave debe ser distinta de la actual");
		}
		if (errores.hasErrors()) {
			return "cambiar-clave";
		}
		usuario.setPasswordHash(PasswordHasher.hash(form.getClaveNueva()));
		usuario.setDebeCambiarClave(false);
		usuarios.save(usuario);
		session.setAttribute(SesionUsuario.ATTR,
				new SesionUsuario(actual.idUsuario(), actual.nombreCompleto(), actual.rol(), false));
		flash.addFlashAttribute("ok", "Clave actualizada");
		return "redirect:/inicio";
	}
}
