package co.edu.uts.carhard.controller;

import java.util.Optional;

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
import co.edu.uts.carhard.model.Diagnostico;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.EstadoRevision;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.CotizacionRepository;
import co.edu.uts.carhard.repository.DetalleCotizacionRepository;
import co.edu.uts.carhard.repository.DiagnosticoRepository;
import co.edu.uts.carhard.repository.HistorialEstadoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;
import co.edu.uts.carhard.repository.UsuarioRepository;
import co.edu.uts.carhard.security.SesionUsuario;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

/** HU-13: el Jefe de Taller revisa los diagnósticos antes de que el cliente vea la cotización. */
@Controller
@RequestMapping("/jefe/revisiones")
public class JefeRevisionController {

	private static final String SIN_REVISION = "Esta orden no tiene un diagnóstico pendiente de revisión";

	private final OrdenTrabajoRepository ordenes;
	private final DiagnosticoRepository diagnosticos;
	private final CotizacionRepository cotizaciones;
	private final DetalleCotizacionRepository detalles;
	private final HistorialEstadoRepository historial;
	private final UsuarioRepository usuarios;

	public JefeRevisionController(OrdenTrabajoRepository ordenes, DiagnosticoRepository diagnosticos,
			CotizacionRepository cotizaciones, DetalleCotizacionRepository detalles, HistorialEstadoRepository historial,
			UsuarioRepository usuarios) {
		this.ordenes = ordenes;
		this.diagnosticos = diagnosticos;
		this.cotizaciones = cotizaciones;
		this.detalles = detalles;
		this.historial = historial;
		this.usuarios = usuarios;
	}

	@GetMapping
	public String lista(Model model) {
		model.addAttribute("ordenes", ordenes.findByEstadoOrderByFechaIngreso(EstadoOrden.EN_REVISION_TECNICA));
		return "jefe/revisiones/lista";
	}

	@GetMapping("/{id}")
	public String detalle(@PathVariable Long id, Model model) {
		model.addAttribute("devolucion", new ObservacionForm());
		return prepararDetalle(buscar(id), model);
	}

	@PostMapping("/{id}/aprobar")
	@Transactional
	public String aprobar(@PathVariable Long id, HttpSession session, RedirectAttributes flash) {
		OrdenTrabajo o = buscarParaCambiar(id);
		Optional<Diagnostico> pendiente = pendiente(o);
		if (pendiente.isEmpty()) {
			flash.addFlashAttribute("error", SIN_REVISION);
			return "redirect:/jefe/revisiones/" + id;
		}
		Usuario jefe = jefe(session);
		Diagnostico d = pendiente.get();
		d.setEstadoRevision(EstadoRevision.APROBADO);
		d.setJefe(jefe);
		diagnosticos.save(d);
		HistorialOrdenes.cambiarEstado(o, EstadoOrden.ESPERANDO_APROBACION, jefe,
				"Diagnóstico " + d.getSerial() + " aprobado; cotización enviada al cliente", ordenes, historial);
		flash.addFlashAttribute("ok", "Diagnóstico " + d.getSerial() + " aprobado. El cliente ya puede ver la cotización.");
		return "redirect:/jefe/revisiones";
	}

	@PostMapping("/{id}/devolver")
	@Transactional
	public String devolver(@PathVariable Long id, @Valid @ModelAttribute("devolucion") ObservacionForm form,
			BindingResult errores, HttpSession session, Model model, RedirectAttributes flash) {
		OrdenTrabajo o = buscarParaCambiar(id);
		Optional<Diagnostico> pendiente = pendiente(o);
		if (pendiente.isEmpty()) {
			flash.addFlashAttribute("error", SIN_REVISION);
			return "redirect:/jefe/revisiones/" + id;
		}
		if (errores.hasErrors()) {
			return prepararDetalle(o, model);
		}
		Usuario jefe = jefe(session);
		Diagnostico d = pendiente.get();
		d.setEstadoRevision(EstadoRevision.DEVUELTO);
		d.setObservacionJefe(form.getObservacion());
		d.setJefe(jefe);
		diagnosticos.save(d);
		// La observacion queda en el diagnostico; el historial (que ve el cliente) no repite la critica interna.
		HistorialOrdenes.cambiarEstado(o, EstadoOrden.EN_DIAGNOSTICO, jefe,
				"Diagnóstico " + d.getSerial() + " devuelto al mecánico para corrección", ordenes, historial);
		flash.addFlashAttribute("ok", "Diagnóstico " + d.getSerial() + " devuelto al mecánico.");
		return "redirect:/jefe/revisiones";
	}

	/** Diagnostico mas reciente en PENDIENTE, solo si la orden esta en revision tecnica. */
	private Optional<Diagnostico> pendiente(OrdenTrabajo o) {
		if (o.getEstado() != EstadoOrden.EN_REVISION_TECNICA) {
			return Optional.empty();
		}
		return diagnosticos.findByOrdenIdOrderByFechaDescIdDesc(o.getId()).stream()
				.filter(d -> d.getEstadoRevision() == EstadoRevision.PENDIENTE).findFirst();
	}

	private String prepararDetalle(OrdenTrabajo o, Model model) {
		model.addAttribute("orden", o);
		model.addAttribute("historial", historial.findByOrdenIdOrderByFechaHoraAscIdAsc(o.getId()));
		model.addAttribute("diagnosticos", DiagnosticoVista.deOrden(o.getId(), diagnosticos, cotizaciones, detalles));
		model.addAttribute("enRevision", pendiente(o).isPresent());
		return "jefe/revisiones/detalle";
	}

	/** Lectura con bloqueo de fila para las acciones que cambian el estado (ver findParaCambiar). */
	private OrdenTrabajo buscarParaCambiar(Long id) {
		return ordenes.findParaCambiar(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
	}

	private OrdenTrabajo buscar(Long id) {
		return ordenes.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
	}

	private Usuario jefe(HttpSession session) {
		return usuarios.getReferenceById(((SesionUsuario) session.getAttribute(SesionUsuario.ATTR)).idUsuario());
	}
}
