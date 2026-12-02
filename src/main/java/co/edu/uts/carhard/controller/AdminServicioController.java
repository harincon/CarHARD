package co.edu.uts.carhard.controller;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import co.edu.uts.carhard.form.ServicioForm;
import co.edu.uts.carhard.model.Servicio;
import co.edu.uts.carhard.repository.ServicioRepository;
import jakarta.validation.Valid;

@Controller
@RequestMapping("/admin/servicios")
public class AdminServicioController {

	private static final String LISTA = "redirect:/admin/servicios";
	private static final String VISTA_FORM = "admin/servicios/form";
	private static final String MSG_DUPLICADO = "Ya existe un servicio con ese nombre";

	private final ServicioRepository servicios;

	public AdminServicioController(ServicioRepository servicios) {
		this.servicios = servicios;
	}

	@GetMapping
	public String lista(Model model) {
		model.addAttribute("servicios", servicios.findAllByOrderByNombre());
		return "admin/servicios/lista";
	}

	@GetMapping("/nuevo")
	public String nuevo(Model model) {
		model.addAttribute("form", new ServicioForm());
		return formulario(model, null);
	}

	@PostMapping
	public String crear(@Valid @ModelAttribute("form") ServicioForm form, BindingResult errores, Model model,
			RedirectAttributes flash) {
		if (!errores.hasFieldErrors("nombre") && servicios.existsByNombreIgnoreCase(form.getNombre())) {
			errores.rejectValue("nombre", "duplicado", MSG_DUPLICADO);
		}
		if (errores.hasErrors()) {
			return formulario(model, null);
		}
		Servicio s = new Servicio();
		copiar(form, s);
		try {
			servicios.saveAndFlush(s);
		} catch (DataIntegrityViolationException e) {
			errores.rejectValue("nombre", "duplicado", MSG_DUPLICADO);
			return formulario(model, null);
		}
		flash.addFlashAttribute("ok", "Servicio creado: " + s.getNombre());
		return LISTA;
	}

	@GetMapping("/{id}/editar")
	public String editar(@PathVariable Long id, Model model) {
		Servicio s = buscar(id);
		ServicioForm form = new ServicioForm();
		form.setNombre(s.getNombre());
		form.setDescripcion(s.getDescripcion());
		form.setPrecioBase(s.getPrecioBase());
		model.addAttribute("form", form);
		return formulario(model, id);
	}

	@PostMapping("/{id}")
	public String actualizar(@PathVariable Long id, @Valid @ModelAttribute("form") ServicioForm form,
			BindingResult errores, Model model, RedirectAttributes flash) {
		Servicio s = buscar(id);
		if (!errores.hasFieldErrors("nombre") && servicios.existsByNombreIgnoreCaseAndIdNot(form.getNombre(), id)) {
			errores.rejectValue("nombre", "duplicado", MSG_DUPLICADO);
		}
		if (errores.hasErrors()) {
			return formulario(model, id);
		}
		copiar(form, s);
		try {
			servicios.saveAndFlush(s);
		} catch (DataIntegrityViolationException e) {
			errores.rejectValue("nombre", "duplicado", MSG_DUPLICADO);
			return formulario(model, id);
		}
		flash.addFlashAttribute("ok", "Servicio actualizado");
		return LISTA;
	}

	@PostMapping("/{id}/inactivar")
	public String inactivar(@PathVariable Long id, RedirectAttributes flash) {
		cambiarEstado(id, false);
		flash.addFlashAttribute("ok", "Servicio inactivado");
		return LISTA;
	}

	@PostMapping("/{id}/activar")
	public String activar(@PathVariable Long id, RedirectAttributes flash) {
		cambiarEstado(id, true);
		flash.addFlashAttribute("ok", "Servicio activado");
		return LISTA;
	}

	private void cambiarEstado(Long id, boolean activo) {
		Servicio s = buscar(id);
		s.setActivo(activo);
		servicios.save(s);
	}

	private void copiar(ServicioForm form, Servicio s) {
		s.setNombre(form.getNombre());
		s.setDescripcion(form.getDescripcion());
		s.setPrecioBase(form.getPrecioBase());
	}

	private Servicio buscar(Long id) {
		return servicios.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
	}

	private String formulario(Model model, Long id) {
		model.addAttribute("modoEdicion", id != null);
		model.addAttribute("accion", id == null ? "/admin/servicios" : "/admin/servicios/" + id);
		return VISTA_FORM;
	}
}
