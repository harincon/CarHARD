package co.edu.uts.carhard.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import co.edu.uts.carhard.form.PerfilForm;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.FotoPerfilRepository;
import co.edu.uts.carhard.repository.UsuarioRepository;
import jakarta.validation.Valid;

/**
 * Datos personales (identificación, cargo, contacto y foto) de los usuarios del taller. Solo el Administrador los cambia;
 * cada usuario únicamente cambia su clave. Los clientes se atienden desde Recepción.
 */
@Controller
@RequestMapping("/admin/usuarios/{id}/datos")
public class AdminDatosUsuarioController {

	private static final String VISTA = "admin/usuarios/datos";

	private final UsuarioRepository usuarios;
	private final FotoPerfilRepository fotos;

	public AdminDatosUsuarioController(UsuarioRepository usuarios, FotoPerfilRepository fotos) {
		this.usuarios = usuarios;
		this.fotos = fotos;
	}

	@GetMapping
	@Transactional(readOnly = true)
	public String formulario(@PathVariable Long id, Model model) {
		Usuario u = interno(id);
		PerfilForm form = new PerfilForm();
		form.setIdentificacion(u.getIdentificacion());
		form.setCargo(u.getCargo());
		form.setTelefono(u.getTelefono());
		form.setCorreo(u.getCorreo());
		model.addAttribute("form", form);
		return vista(u, model);
	}

	@PostMapping
	@Transactional
	public String guardar(@PathVariable Long id, @Valid @ModelAttribute("form") PerfilForm form, BindingResult errores,
			Model model, RedirectAttributes flash) {
		Usuario u = interno(id);
		if (errores.hasErrors()) {
			return vista(u, model);
		}
		u.setIdentificacion(form.getIdentificacion());
		u.setCargo(form.getCargo());
		u.setTelefono(form.getTelefono());
		u.setCorreo(form.getCorreo());
		usuarios.save(u);
		flash.addFlashAttribute("ok", "Datos actualizados");
		return aDatos(id);
	}

	@PostMapping("/foto")
	@Transactional
	public String subirFoto(@PathVariable Long id, @RequestParam(name = "foto", required = false) MultipartFile archivo,
			RedirectAttributes flash) {
		interno(id);
		String error = FotosPerfil.guardar(fotos, id, archivo);
		flash.addFlashAttribute(error == null ? "ok" : "error", error == null ? "Foto actualizada" : error);
		return aDatos(id);
	}

	@PostMapping("/foto/eliminar")
	@Transactional
	public String quitarFoto(@PathVariable Long id, RedirectAttributes flash) {
		interno(id);
		FotosPerfil.quitar(fotos, id);
		flash.addFlashAttribute("ok", "Foto eliminada");
		return aDatos(id);
	}

	@GetMapping("/foto")
	@Transactional(readOnly = true)
	public ResponseEntity<byte[]> foto(@PathVariable Long id) {
		interno(id);
		return FotosPerfil.servir(fotos, id);
	}

	private String vista(Usuario u, Model model) {
		model.addAttribute("usuario", u);
		model.addAttribute("rolEtiqueta", RolNombre.valueOf(u.getRol().getNombreRol()).etiqueta());
		model.addAttribute("fotoUrl", FotosPerfil.url(fotos, u.getId(), "/admin/usuarios/" + u.getId() + "/datos/foto"));
		return VISTA;
	}

	private static String aDatos(Long id) {
		return "redirect:/admin/usuarios/" + id + "/datos";
	}

	/** Cualquier usuario del taller (incluye al Administrador); los clientes no se editan aquí. */
	private Usuario interno(Long id) {
		Usuario u = usuarios.findConRolById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (RolNombre.CLIENTE.name().equals(u.getRol().getNombreRol())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
		return u;
	}
}
