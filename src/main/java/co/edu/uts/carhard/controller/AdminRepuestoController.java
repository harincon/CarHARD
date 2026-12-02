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

import co.edu.uts.carhard.form.RepuestoForm;
import co.edu.uts.carhard.model.Repuesto;
import co.edu.uts.carhard.repository.RepuestoRepository;
import jakarta.validation.Valid;

@Controller
@RequestMapping("/admin/repuestos")
public class AdminRepuestoController {

	private static final String LISTA = "redirect:/admin/repuestos";
	private static final String VISTA_FORM = "admin/repuestos/form";
	private static final String MSG_DUPLICADO = "El código ya existe";

	private final RepuestoRepository repuestos;

	public AdminRepuestoController(RepuestoRepository repuestos) {
		this.repuestos = repuestos;
	}

	@GetMapping
	public String lista(Model model) {
		model.addAttribute("repuestos", repuestos.findAllByOrderByNombre());
		return "admin/repuestos/lista";
	}

	@GetMapping("/nuevo")
	public String nuevo(Model model) {
		model.addAttribute("form", new RepuestoForm());
		return formulario(model, null);
	}

	@PostMapping
	public String crear(@Valid @ModelAttribute("form") RepuestoForm form, BindingResult errores, Model model,
			RedirectAttributes flash) {
		if (!errores.hasFieldErrors("codigo") && repuestos.existsByCodigo(form.getCodigo())) {
			errores.rejectValue("codigo", "duplicado", MSG_DUPLICADO);
		}
		if (errores.hasErrors()) {
			return formulario(model, null);
		}
		Repuesto r = new Repuesto();
		copiar(form, r);
		try {
			repuestos.saveAndFlush(r);
		} catch (DataIntegrityViolationException e) {
			errores.rejectValue("codigo", "duplicado", MSG_DUPLICADO);
			return formulario(model, null);
		}
		flash.addFlashAttribute("ok", "Repuesto creado: " + r.getCodigo());
		return LISTA;
	}

	@GetMapping("/{id}/editar")
	public String editar(@PathVariable Long id, Model model) {
		Repuesto r = buscar(id);
		RepuestoForm form = new RepuestoForm();
		form.setCodigo(r.getCodigo());
		form.setNombre(r.getNombre());
		form.setPrecioUnitario(r.getPrecioUnitario());
		form.setStock(r.getStock());
		model.addAttribute("form", form);
		return formulario(model, id);
	}

	@PostMapping("/{id}")
	public String actualizar(@PathVariable Long id, @Valid @ModelAttribute("form") RepuestoForm form,
			BindingResult errores, Model model, RedirectAttributes flash) {
		Repuesto r = buscar(id);
		if (!errores.hasFieldErrors("codigo") && repuestos.existsByCodigoAndIdNot(form.getCodigo(), id)) {
			errores.rejectValue("codigo", "duplicado", MSG_DUPLICADO);
		}
		if (errores.hasErrors()) {
			return formulario(model, id);
		}
		copiar(form, r);
		try {
			repuestos.saveAndFlush(r);
		} catch (DataIntegrityViolationException e) {
			errores.rejectValue("codigo", "duplicado", MSG_DUPLICADO);
			return formulario(model, id);
		}
		flash.addFlashAttribute("ok", "Repuesto actualizado");
		return LISTA;
	}

	@PostMapping("/{id}/inactivar")
	public String inactivar(@PathVariable Long id, RedirectAttributes flash) {
		cambiarEstado(id, false);
		flash.addFlashAttribute("ok", "Repuesto inactivado");
		return LISTA;
	}

	@PostMapping("/{id}/activar")
	public String activar(@PathVariable Long id, RedirectAttributes flash) {
		cambiarEstado(id, true);
		flash.addFlashAttribute("ok", "Repuesto activado");
		return LISTA;
	}

	private void cambiarEstado(Long id, boolean activo) {
		Repuesto r = buscar(id);
		r.setActivo(activo);
		repuestos.save(r);
	}

	private void copiar(RepuestoForm form, Repuesto r) {
		r.setCodigo(form.getCodigo());
		r.setNombre(form.getNombre());
		r.setPrecioUnitario(form.getPrecioUnitario());
		r.setStock(form.getStock());
	}

	private Repuesto buscar(Long id) {
		return repuestos.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
	}

	private String formulario(Model model, Long id) {
		model.addAttribute("modoEdicion", id != null);
		model.addAttribute("accion", id == null ? "/admin/repuestos" : "/admin/repuestos/" + id);
		return VISTA_FORM;
	}
}
