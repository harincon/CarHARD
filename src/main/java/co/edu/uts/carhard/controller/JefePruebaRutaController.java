package co.edu.uts.carhard.controller;

import java.time.LocalDateTime;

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

import co.edu.uts.carhard.form.ObservacionForm;
import co.edu.uts.carhard.form.PruebaRutaForm;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.PruebaRuta;
import co.edu.uts.carhard.model.ResultadoPrueba;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.HistorialEstadoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;
import co.edu.uts.carhard.repository.PruebaRutaRepository;
import co.edu.uts.carhard.repository.UsuarioRepository;
import co.edu.uts.carhard.security.SesionUsuario;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

/** HU-19: el Jefe de Taller prueba el vehiculo antes de entregarlo: lo aprueba (LISTO) o lo devuelve a reparacion. */
@Controller
@RequestMapping("/jefe/pruebas-ruta")
public class JefePruebaRutaController {

	private static final String SIN_PRUEBA = "Esta orden no está en prueba de ruta";

	private final OrdenTrabajoRepository ordenes;
	private final PruebaRutaRepository pruebas;
	private final HistorialEstadoRepository historial;
	private final UsuarioRepository usuarios;

	public JefePruebaRutaController(OrdenTrabajoRepository ordenes, PruebaRutaRepository pruebas,
			HistorialEstadoRepository historial, UsuarioRepository usuarios) {
		this.ordenes = ordenes;
		this.pruebas = pruebas;
		this.historial = historial;
		this.usuarios = usuarios;
	}

	@GetMapping
	public String lista(Model model) {
		model.addAttribute("ordenes", ordenes.findByEstadoOrderByFechaIngreso(EstadoOrden.EN_PRUEBA_DE_RUTA));
		return "jefe/pruebas-ruta/lista";
	}

	@GetMapping("/{id}")
	public String detalle(@PathVariable Long id, Model model) {
		return prepararDetalle(buscar(id), model);
	}

	@PostMapping("/{id}/aprobar")
	@Transactional
	public String aprobar(@PathVariable Long id, @Valid @ModelAttribute("prueba") PruebaRutaForm form, BindingResult errores,
			HttpSession session, Model model, RedirectAttributes flash) {
		OrdenTrabajo o = buscarParaCambiar(id);
		if (o.getEstado() != EstadoOrden.EN_PRUEBA_DE_RUTA) {
			flash.addFlashAttribute("error", SIN_PRUEBA);
			return "redirect:/jefe/pruebas-ruta/" + id;
		}
		if (errores.hasErrors()) {
			return prepararDetalle(o, model);
		}
		Usuario jefe = jefe(session);
		String obs = form.getObservaciones() == null || form.getObservaciones().isBlank() ? null : form.getObservaciones();
		guardarPrueba(o, jefe, ResultadoPrueba.APROBADA, obs);
		HistorialOrdenes.cambiarEstado(o, EstadoOrden.LISTO, jefe, "Prueba de ruta aprobada; el vehículo está listo para entrega",
				ordenes, historial);
		flash.addFlashAttribute("ok", "Prueba de ruta aprobada. La orden " + o.getNumeroOrden() + " está lista para entrega.");
		return "redirect:/jefe/pruebas-ruta";
	}

	@PostMapping("/{id}/devolver")
	@Transactional
	public String devolver(@PathVariable Long id, @Valid @ModelAttribute("devolucion") ObservacionForm form, BindingResult errores,
			HttpSession session, Model model, RedirectAttributes flash) {
		OrdenTrabajo o = buscarParaCambiar(id);
		if (o.getEstado() != EstadoOrden.EN_PRUEBA_DE_RUTA) {
			flash.addFlashAttribute("error", SIN_PRUEBA);
			return "redirect:/jefe/pruebas-ruta/" + id;
		}
		if (errores.hasErrors()) {
			return prepararDetalle(o, model);
		}
		Usuario jefe = jefe(session);
		guardarPrueba(o, jefe, ResultadoPrueba.DEVUELTA, form.getObservacion());
		// La observacion queda en la prueba de ruta (la ve el mecanico); el historial, que ve el cliente, no la repite.
		HistorialOrdenes.cambiarEstado(o, EstadoOrden.EN_REPARACION, jefe, "Prueba de ruta devuelta; el vehículo regresa a reparación",
				ordenes, historial);
		flash.addFlashAttribute("ok", "Prueba de ruta devuelta. La orden " + o.getNumeroOrden() + " regresó a reparación.");
		return "redirect:/jefe/pruebas-ruta";
	}

	private void guardarPrueba(OrdenTrabajo o, Usuario jefe, ResultadoPrueba resultado, String observaciones) {
		PruebaRuta p = new PruebaRuta();
		p.setResultado(resultado);
		p.setObservaciones(observaciones);
		p.setFecha(LocalDateTime.now());
		p.setOrden(o);
		p.setJefe(jefe);
		pruebas.save(p);
	}

	private String prepararDetalle(OrdenTrabajo o, Model model) {
		if (!model.containsAttribute("prueba")) {
			model.addAttribute("prueba", new PruebaRutaForm());
		}
		if (!model.containsAttribute("devolucion")) {
			model.addAttribute("devolucion", new ObservacionForm());
		}
		model.addAttribute("orden", o);
		model.addAttribute("historial", historial.findByOrdenIdOrderByFechaHoraAscIdAsc(o.getId()));
		model.addAttribute("enPrueba", o.getEstado() == EstadoOrden.EN_PRUEBA_DE_RUTA);
		return "jefe/pruebas-ruta/detalle";
	}

	private OrdenTrabajo buscar(Long id) {
		return ordenes.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
	}

	/** Lectura con bloqueo de fila: dos peticiones simultaneas sobre la orden se atienden una tras otra. */
	private OrdenTrabajo buscarParaCambiar(Long id) {
		return ordenes.findParaCambiar(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
	}

	private Usuario jefe(HttpSession session) {
		return usuarios.getReferenceById(((SesionUsuario) session.getAttribute(SesionUsuario.ATTR)).idUsuario());
	}
}
