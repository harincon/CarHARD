package co.edu.uts.carhard.controller;

import java.util.EnumSet;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import co.edu.uts.carhard.form.UsuarioForm;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;
import co.edu.uts.carhard.repository.RolRepository;
import co.edu.uts.carhard.repository.UsuarioRepository;
import co.edu.uts.carhard.security.PasswordHasher;
import co.edu.uts.carhard.security.SesionUsuario;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

@Controller
@RequestMapping("/admin/usuarios")
public class AdminUsuarioController {

	private static final Set<RolNombre> ROLES_INTERNOS = EnumSet.of(RolNombre.RECEPCIONISTA, RolNombre.MECANICO,
			RolNombre.JEFE_TALLER);
	private static final String LISTA = "redirect:/admin/usuarios";
	private static final String VISTA_FORM = "admin/usuarios/form";

	private final UsuarioRepository usuarios;
	private final RolRepository roles;

	private static final String MSG_ORDENES_ACTIVAS =
			"Tiene órdenes activas asignadas; deben terminar (o cerrarse) antes de inactivarlo o cambiarle el rol";

	private final OrdenTrabajoRepository ordenes;

	public AdminUsuarioController(UsuarioRepository usuarios, RolRepository roles, OrdenTrabajoRepository ordenes) {
		this.usuarios = usuarios;
		this.roles = roles;
		this.ordenes = ordenes;
	}

	/** Un mecánico con órdenes no finalizadas no puede inactivarse ni cambiar de rol: nadie más podría atenderlas. */
	private boolean tieneOrdenesActivas(Usuario u) {
		return ordenes.existsByMecanicoIdAndEstadoNotIn(u.getId(), EstadoOrden.FINALES);
	}

	@GetMapping
	public String lista(Model model) {
		model.addAttribute("usuarios", usuarios.findInternos(RolNombre.CLIENTE.name()));
		return "admin/usuarios/lista";
	}

	@GetMapping("/nuevo")
	public String nuevo(Model model) {
		model.addAttribute("form", new UsuarioForm());
		return formulario(model, false, null);
	}

	@PostMapping
	public String crear(@Valid @ModelAttribute("form") UsuarioForm form, BindingResult errores, Model model,
			RedirectAttributes flash) {
		validarRol(form, errores);
		if (!errores.hasFieldErrors("password") && (form.getPassword() == null || form.getPassword().isBlank())) {
			errores.rejectValue("password", "requerida", "Ingrese la clave inicial");
		}
		if (!errores.hasFieldErrors("nombreUsuario") && usuarios.existsByNombreUsuario(form.getNombreUsuario())) {
			errores.rejectValue("nombreUsuario", "duplicado", "Ya existe un usuario con ese nombre");
		}
		if (errores.hasErrors()) {
			return formulario(model, false, null);
		}
		Usuario u = new Usuario();
		u.setNombreCompleto(form.getNombreCompleto());
		u.setNombreUsuario(form.getNombreUsuario());
		u.setPasswordHash(PasswordHasher.hash(form.getPassword()));
		u.setActivo(true);
		u.setDebeCambiarClave(true);
		u.setRol(roles.findByNombreRol(form.getRol().name()).orElseThrow());
		try {
			usuarios.saveAndFlush(u);
		} catch (DataIntegrityViolationException e) {
			errores.rejectValue("nombreUsuario", "duplicado", "Ya existe un usuario con ese nombre");
			return formulario(model, false, null);
		}
		flash.addFlashAttribute("ok", "Usuario creado: " + u.getNombreUsuario());
		return LISTA;
	}

	@GetMapping("/{id}/editar")
	public String editar(@PathVariable Long id, Model model) {
		Usuario u = editable(id);
		UsuarioForm form = new UsuarioForm();
		form.setNombreCompleto(u.getNombreCompleto());
		form.setNombreUsuario(u.getNombreUsuario());
		form.setRol(RolNombre.valueOf(u.getRol().getNombreRol()));
		model.addAttribute("form", form);
		return formulario(model, true, id);
	}

	@PostMapping("/{id}")
	@Transactional
	public String actualizar(@PathVariable Long id, @Valid @ModelAttribute("form") UsuarioForm form,
			BindingResult errores, Model model, RedirectAttributes flash) {
		Usuario u = editable(id);
		validarRol(form, errores);
		if (errores.hasFieldErrors("nombreCompleto") || errores.hasFieldErrors("rol")) {
			return formulario(model, true, id);
		}
		if (form.getRol() != RolNombre.MECANICO && tieneOrdenesActivas(u)) {
			errores.rejectValue("rol", "ordenesActivas", MSG_ORDENES_ACTIVAS);
			return formulario(model, true, id);
		}
		u.setNombreCompleto(form.getNombreCompleto());
		u.setRol(roles.findByNombreRol(form.getRol().name()).orElseThrow());
		usuarios.save(u);
		flash.addFlashAttribute("ok", "Usuario actualizado");
		return LISTA;
	}

	@PostMapping("/{id}/inactivar")
	@Transactional
	public String inactivar(@PathVariable Long id, HttpSession session, RedirectAttributes flash) {
		Usuario u = interno(id);
		SesionUsuario yo = (SesionUsuario) session.getAttribute(SesionUsuario.ATTR);
		if (u.getId().equals(yo.idUsuario())) {
			flash.addFlashAttribute("error", "No puede inactivar su propio usuario");
			return LISTA;
		}
		if (tieneOrdenesActivas(u)) {
			flash.addFlashAttribute("error", MSG_ORDENES_ACTIVAS);
			return LISTA;
		}
		u.setActivo(false);
		usuarios.save(u);
		flash.addFlashAttribute("ok", "Usuario inactivado: " + u.getNombreUsuario());
		return LISTA;
	}

	@PostMapping("/{id}/activar")
	@Transactional
	public String activar(@PathVariable Long id, RedirectAttributes flash) {
		Usuario u = interno(id);
		u.setActivo(true);
		usuarios.save(u);
		flash.addFlashAttribute("ok", "Usuario activado: " + u.getNombreUsuario());
		return LISTA;
	}

	private String formulario(Model model, boolean edicion, Long id) {
		model.addAttribute("roles", ROLES_INTERNOS);
		model.addAttribute("modoEdicion", edicion);
		model.addAttribute("accion", edicion ? "/admin/usuarios/" + id : "/admin/usuarios");
		return VISTA_FORM;
	}

	private void validarRol(UsuarioForm form, BindingResult errores) {
		if (form.getRol() != null && !ROLES_INTERNOS.contains(form.getRol())) {
			errores.rejectValue("rol", "invalido", "Rol no permitido");
		}
	}

	/** Cualquier usuario interno (incluye ADMIN); los clientes se gestionan desde Recepcion. */
	private Usuario interno(Long id) {
		Usuario u = usuarios.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (RolNombre.CLIENTE.name().equals(u.getRol().getNombreRol())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
		return u;
	}

	/** Solo Recepcionista, Mecanico y Jefe de Taller se editan aqui. */
	private Usuario editable(Long id) {
		Usuario u = interno(id);
		if (RolNombre.ADMIN.name().equals(u.getRol().getNombreRol())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
		return u;
	}
}
