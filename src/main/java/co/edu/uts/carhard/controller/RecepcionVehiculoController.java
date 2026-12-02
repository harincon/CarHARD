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
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import co.edu.uts.carhard.form.VehiculoForm;
import co.edu.uts.carhard.model.Cliente;
import co.edu.uts.carhard.model.Vehiculo;
import co.edu.uts.carhard.repository.ClienteRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;
import co.edu.uts.carhard.repository.VehiculoRepository;
import jakarta.validation.Valid;

@Controller
public class RecepcionVehiculoController {

	private static final String VISTA_FORM = "recepcion/vehiculos/form";
	private static final String MSG_PLACA = "Ya existe un vehículo con esa placa";

	private final VehiculoRepository vehiculos;
	private final ClienteRepository clientes;
	private final OrdenTrabajoRepository ordenes;

	public RecepcionVehiculoController(VehiculoRepository vehiculos, ClienteRepository clientes,
			OrdenTrabajoRepository ordenes) {
		this.vehiculos = vehiculos;
		this.clientes = clientes;
		this.ordenes = ordenes;
	}

	@GetMapping("/recepcion/clientes/{idCliente}/vehiculos/nuevo")
	public String nuevo(@PathVariable Long idCliente, Model model) {
		Cliente c = cliente(idCliente);
		model.addAttribute("form", new VehiculoForm());
		return formulario(model, c, false, "/recepcion/clientes/" + c.getId() + "/vehiculos");
	}

	@PostMapping("/recepcion/clientes/{idCliente}/vehiculos")
	public String crear(@PathVariable Long idCliente, @Valid @ModelAttribute("form") VehiculoForm form,
			BindingResult errores, Model model, RedirectAttributes flash) {
		Cliente c = cliente(idCliente);
		String accion = "/recepcion/clientes/" + c.getId() + "/vehiculos";
		if (!errores.hasFieldErrors("placa") && vehiculos.existsByPlaca(form.getPlaca())) {
			errores.rejectValue("placa", "duplicada", MSG_PLACA);
		}
		if (errores.hasErrors()) {
			return formulario(model, c, false, accion);
		}
		Vehiculo v = new Vehiculo();
		v.setCliente(c);
		copiar(form, v);
		try {
			vehiculos.saveAndFlush(v);
		} catch (DataIntegrityViolationException e) {
			errores.rejectValue("placa", "duplicada", MSG_PLACA);
			return formulario(model, c, false, accion);
		}
		flash.addFlashAttribute("ok", "Vehículo registrado: " + v.getPlaca());
		return "redirect:/recepcion/clientes/" + c.getId();
	}

	@GetMapping("/recepcion/vehiculos/{id}/editar")
	public String editar(@PathVariable Long id, Model model) {
		Vehiculo v = vehiculo(id);
		VehiculoForm form = new VehiculoForm();
		form.setPlaca(v.getPlaca());
		form.setMarca(v.getMarca());
		form.setModelo(v.getModelo());
		form.setAnio(v.getAnio());
		form.setColor(v.getColor());
		form.setVin(v.getVin());
		form.setKilometraje(v.getKilometraje());
		model.addAttribute("form", form);
		return formulario(model, v.getCliente(), true, "/recepcion/vehiculos/" + id);
	}

	@PostMapping("/recepcion/vehiculos/{id}")
	public String actualizar(@PathVariable Long id, @Valid @ModelAttribute("form") VehiculoForm form,
			BindingResult errores, Model model, RedirectAttributes flash) {
		Vehiculo v = vehiculo(id);
		Long idCliente = v.getCliente().getId();
		String accion = "/recepcion/vehiculos/" + id;
		if (!errores.hasFieldErrors("placa") && vehiculos.existsByPlacaAndIdNot(form.getPlaca(), id)) {
			errores.rejectValue("placa", "duplicada", MSG_PLACA);
		}
		if (errores.hasErrors()) {
			return formulario(model, v.getCliente(), true, accion);
		}
		copiar(form, v);
		try {
			vehiculos.saveAndFlush(v);
		} catch (DataIntegrityViolationException e) {
			// Tras el rollback la sesion de JPA queda limpia: el cliente se vuelve a leer por su id.
			errores.rejectValue("placa", "duplicada", MSG_PLACA);
			return formulario(model, cliente(idCliente), true, accion);
		}
		flash.addFlashAttribute("ok", "Vehículo actualizado: " + v.getPlaca());
		return "redirect:/recepcion/clientes/" + idCliente;
	}

	/** Elimina solo vehiculos sin ordenes: la hoja de vida de un vehiculo con ordenes se conserva. */
	@PostMapping("/recepcion/vehiculos/{id}/eliminar")
	public String eliminar(@PathVariable Long id, RedirectAttributes flash) {
		Vehiculo v = vehiculo(id);
		Long idCliente = v.getCliente().getId();
		String placa = v.getPlaca();
		if (ordenes.existsByVehiculoId(id)) {
			flash.addFlashAttribute("error", "No se puede eliminar el vehículo " + placa + ": tiene órdenes de trabajo");
		} else {
			try {
				vehiculos.delete(v);
				flash.addFlashAttribute("ok", "Vehículo eliminado: " + placa);
			} catch (DataIntegrityViolationException e) {
				flash.addFlashAttribute("error", "No se puede eliminar el vehículo " + placa + ": tiene órdenes de trabajo");
			}
		}
		return "redirect:/recepcion/clientes/" + idCliente;
	}

	/** HU-21: todas las ordenes del vehiculo, de la mas reciente a la mas antigua. */
	@GetMapping("/recepcion/vehiculos/{id}/hoja-de-vida")
	public String hojaDeVida(@PathVariable Long id, Model model) {
		Vehiculo v = vehiculo(id);
		model.addAttribute("vehiculo", v);
		model.addAttribute("ordenes", ordenes.findByVehiculoIdOrderByFechaIngresoDesc(id));
		return "recepcion/vehiculos/hoja-de-vida";
	}

	private void copiar(VehiculoForm form, Vehiculo v) {
		v.setPlaca(form.getPlaca());
		v.setMarca(form.getMarca());
		v.setModelo(form.getModelo());
		v.setAnio(form.getAnio());
		v.setColor(form.getColor());
		v.setVin(form.getVin());
		v.setKilometraje(form.getKilometraje());
	}

	private Cliente cliente(Long id) {
		return clientes.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
	}

	private Vehiculo vehiculo(Long id) {
		return vehiculos.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
	}

	private String formulario(Model model, Cliente cliente, boolean edicion, String accion) {
		model.addAttribute("cliente", cliente);
		model.addAttribute("modoEdicion", edicion);
		model.addAttribute("accion", accion);
		return VISTA_FORM;
	}
}
