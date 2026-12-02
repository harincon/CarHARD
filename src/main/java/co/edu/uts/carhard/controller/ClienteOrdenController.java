package co.edu.uts.carhard.controller;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import co.edu.uts.carhard.model.Cotizacion;
import co.edu.uts.carhard.model.EstadoCotizacion;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.EstadoRevision;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.model.Vehiculo;
import co.edu.uts.carhard.repository.CotizacionRepository;
import co.edu.uts.carhard.repository.DetalleCotizacionRepository;
import co.edu.uts.carhard.repository.DiagnosticoRepository;
import co.edu.uts.carhard.repository.HistorialEstadoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;
import co.edu.uts.carhard.repository.UsuarioRepository;
import co.edu.uts.carhard.repository.VehiculoRepository;
import co.edu.uts.carhard.security.SesionUsuario;
import jakarta.servlet.http.HttpSession;

/** HU-14 y HU-15: el cliente sigue sus órdenes y responde la cotización. */
@Controller
@RequestMapping("/cliente")
public class ClienteOrdenController {

	private final OrdenTrabajoRepository ordenes;
	private final HistorialEstadoRepository historial;
	private final DiagnosticoRepository diagnosticos;
	private final CotizacionRepository cotizaciones;
	private final DetalleCotizacionRepository detalles;
	private final UsuarioRepository usuarios;
	private final VehiculoRepository vehiculos;

	public ClienteOrdenController(OrdenTrabajoRepository ordenes, HistorialEstadoRepository historial,
			DiagnosticoRepository diagnosticos, CotizacionRepository cotizaciones, DetalleCotizacionRepository detalles,
			UsuarioRepository usuarios, VehiculoRepository vehiculos) {
		this.ordenes = ordenes;
		this.historial = historial;
		this.diagnosticos = diagnosticos;
		this.cotizaciones = cotizaciones;
		this.detalles = detalles;
		this.usuarios = usuarios;
		this.vehiculos = vehiculos;
	}

	/** HU-14: solo las ordenes de los vehiculos del cliente de la sesion (JPQL con :idUsuario). */
	@GetMapping("/mis-ordenes")
	public String misOrdenes(HttpSession session, Model model) {
		model.addAttribute("ordenes", ordenes.findDelCliente(sesion(session).idUsuario()));
		model.addAttribute("vehiculos", vehiculos.findByClienteUsuarioIdOrderByPlaca(sesion(session).idUsuario()));
		return "cliente/ordenes/lista";
	}

	/** HU-21: hoja de vida de un vehiculo del cliente (el de otro cliente da 403). */
	@GetMapping("/vehiculos/{id}/hoja-de-vida")
	public String hojaDeVida(@PathVariable Long id, HttpSession session, Model model) {
		Vehiculo v = vehiculos.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (!v.getCliente().getUsuario().getId().equals(sesion(session).idUsuario())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		model.addAttribute("vehiculo", v);
		model.addAttribute("ordenes", ordenes.findByVehiculoIdOrderByFechaIngresoDesc(id));
		return "cliente/vehiculos/hoja-de-vida";
	}

	@GetMapping("/ordenes/{id}")
	public String detalle(@PathVariable Long id, HttpSession session, Model model) {
		OrdenTrabajo o = ordenDelCliente(id, sesion(session), false);
		model.addAttribute("orden", o);
		model.addAttribute("historial", historial.findByOrdenIdOrderByFechaHoraAscIdAsc(id));
		model.addAttribute("aprobado", diagnosticoAprobado(o));
		return "cliente/ordenes/detalle";
	}

	/** HU-15: el cliente aprueba la cotizacion y la orden pasa a reparacion. */
	@PostMapping("/ordenes/{id}/aprobar")
	@Transactional
	public String aprobar(@PathVariable Long id, HttpSession session, RedirectAttributes flash) {
		return responder(id, session, flash, true);
	}

	/** HU-15: el cliente rechaza la cotizacion y la orden se cierra sin reparar. */
	@PostMapping("/ordenes/{id}/rechazar")
	@Transactional
	public String rechazar(@PathVariable Long id, HttpSession session, RedirectAttributes flash) {
		return responder(id, session, flash, false);
	}

	private String responder(Long id, HttpSession session, RedirectAttributes flash, boolean aprueba) {
		SesionUsuario s = sesion(session);
		OrdenTrabajo o = ordenDelCliente(id, s, true);
		DiagnosticoVista dv = diagnosticoAprobado(o);
		if (o.getEstado() != EstadoOrden.ESPERANDO_APROBACION || dv == null || dv.cotizacion() == null
				|| dv.cotizacion().getEstado() != EstadoCotizacion.PENDIENTE) {
			flash.addFlashAttribute("error", "Esta orden no tiene una cotización pendiente de su respuesta");
			return "redirect:/cliente/ordenes/" + id;
		}
		Cotizacion c = dv.cotizacion();
		c.setEstado(aprueba ? EstadoCotizacion.APROBADA : EstadoCotizacion.RECHAZADA);
		c.setFechaRespuesta(LocalDateTime.now());
		cotizaciones.save(c);
		Usuario cliente = usuarios.getReferenceById(s.idUsuario());
		if (aprueba) {
			HistorialOrdenes.cambiarEstado(o, EstadoOrden.EN_REPARACION, cliente, "Cotización aprobada por el cliente", ordenes, historial);
			flash.addFlashAttribute("ok", "Aprobó la cotización. El taller empezará la reparación.");
		} else {
			HistorialOrdenes.cambiarEstado(o, EstadoOrden.CERRADA_SIN_REPARAR, cliente, "Cotización rechazada por el cliente", ordenes, historial);
			flash.addFlashAttribute("ok", "Rechazó la cotización. La orden quedó cerrada sin reparar.");
		}
		return "redirect:/cliente/ordenes/" + id;
	}

	/** El cliente solo ve el diagnostico que ya aprobo el jefe de taller (el mas reciente). */
	DiagnosticoVista diagnosticoAprobado(OrdenTrabajo o) {
		List<DiagnosticoVista> todos = DiagnosticoVista.deOrden(o.getId(), diagnosticos, cotizaciones, detalles);
		return todos.stream().filter(dv -> dv.diagnostico().getEstadoRevision() == EstadoRevision.APROBADO).findFirst().orElse(null);
	}

	/** La orden debe existir (404) y ser de un vehiculo del cliente de la sesion (403). */
	OrdenTrabajo ordenDelCliente(Long id, SesionUsuario s, boolean bloquear) {
		OrdenTrabajo o = (bloquear ? ordenes.findParaCambiar(id) : ordenes.findById(id))
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (!o.getVehiculo().getCliente().getUsuario().getId().equals(s.idUsuario())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		return o;
	}

	static SesionUsuario sesion(HttpSession session) {
		return (SesionUsuario) session.getAttribute(SesionUsuario.ATTR);
	}
}
