package co.edu.uts.carhard.controller;

import java.time.LocalDateTime;
import java.time.Year;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import co.edu.uts.carhard.form.AsignarForm;
import co.edu.uts.carhard.form.OrdenForm;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.HistorialEstado;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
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
import jakarta.validation.Valid;

@Controller
@RequestMapping("/recepcion/ordenes")
public class RecepcionOrdenController {

	private static final String VISTA_FORM = "recepcion/ordenes/form";
	private static final String MSG_ACTIVA = "El vehículo ya tiene una orden activa";
	private static final Logger LOG = LoggerFactory.getLogger(RecepcionOrdenController.class);
	/** En cada vuelta al menos una apertura simultánea gana el número, así que N a la vez necesitan hasta N intentos. */
	private static final int INTENTOS_NUMERO = 10;

	private final OrdenTrabajoRepository ordenes;
	private final VehiculoRepository vehiculos;
	private final UsuarioRepository usuarios;
	private final HistorialEstadoRepository historial;
	private final TransactionTemplate tx;
	private final DiagnosticoRepository diagnosticos;
	private final CotizacionRepository cotizaciones;
	private final DetalleCotizacionRepository detalles;

	public RecepcionOrdenController(OrdenTrabajoRepository ordenes, VehiculoRepository vehiculos,
			UsuarioRepository usuarios, HistorialEstadoRepository historial, TransactionTemplate tx,
			DiagnosticoRepository diagnosticos, CotizacionRepository cotizaciones, DetalleCotizacionRepository detalles) {
		this.ordenes = ordenes;
		this.vehiculos = vehiculos;
		this.usuarios = usuarios;
		this.historial = historial;
		this.tx = tx;
		this.diagnosticos = diagnosticos;
		this.cotizaciones = cotizaciones;
		this.detalles = detalles;
	}

	@GetMapping
	public String lista(@RequestParam(required = false) String q, Model model) {
		BusquedaOrdenes.buscar(q, ordenes, model);
		return "recepcion/ordenes/lista";
	}

	/** HU-16: detalle de la orden con su historial de estados. */
	@GetMapping("/{id}")
	public String detalle(@PathVariable Long id, Model model) {
		model.addAttribute("asignar", new AsignarForm());
		return prepararDetalle(buscar(id), model);
	}

	/** HU-09: asigna una orden RECIBIDA a un mecanico activo y la pasa a EN_DIAGNOSTICO. */
	@PostMapping("/{id}/asignar")
	@Transactional
	public String asignar(@PathVariable Long id, @Valid @ModelAttribute("asignar") AsignarForm form,
			BindingResult errores, Model model, HttpSession session, RedirectAttributes flash) {
		OrdenTrabajo o = buscarParaCambiar(id);
		if (o.getEstado() != EstadoOrden.RECIBIDO) {
			flash.addFlashAttribute("error", "Solo se puede asignar una orden en estado Recibido");
			return "redirect:/recepcion/ordenes/" + id;
		}
		Usuario mecanico = null;
		if (!errores.hasFieldErrors("idMecanico")) {
			mecanico = usuarios.findActivosPorRol(RolNombre.MECANICO.name()).stream()
					.filter(u -> u.getId().equals(form.getIdMecanico())).findFirst().orElse(null);
			if (mecanico == null) {
				errores.rejectValue("idMecanico", "invalido", "Seleccione un mecánico activo");
			}
		}
		if (errores.hasErrors()) {
			return prepararDetalle(o, model);
		}
		Long idUsuario = ((SesionUsuario) session.getAttribute(SesionUsuario.ATTR)).idUsuario();
		o.setMecanico(mecanico);
		HistorialOrdenes.cambiarEstado(o, EstadoOrden.EN_DIAGNOSTICO, usuarios.getReferenceById(idUsuario),
				"Asignada a " + mecanico.getNombreCompleto(), ordenes, historial);
		flash.addFlashAttribute("ok", "Orden asignada a " + mecanico.getNombreCompleto());
		return "redirect:/recepcion/ordenes/" + id;
	}

	/** HU-20: la recepcionista entrega el vehiculo de una orden LISTO; queda ENTREGADO con su fecha. */
	@PostMapping("/{id}/entregar")
	@Transactional
	public String entregar(@PathVariable Long id, HttpSession session, RedirectAttributes flash) {
		OrdenTrabajo o = buscarParaCambiar(id);
		if (o.getEstado() != EstadoOrden.LISTO) {
			flash.addFlashAttribute("error", "Solo se entrega una orden en estado Listo");
			return "redirect:/recepcion/ordenes/" + id;
		}
		Long idUsuario = ((SesionUsuario) session.getAttribute(SesionUsuario.ATTR)).idUsuario();
		o.setFechaEntrega(LocalDateTime.now());
		HistorialOrdenes.cambiarEstado(o, EstadoOrden.ENTREGADO, usuarios.getReferenceById(idUsuario),
				"Vehículo entregado al cliente", ordenes, historial);
		flash.addFlashAttribute("ok", "Vehículo entregado. La orden " + o.getNumeroOrden() + " quedó cerrada.");
		return "redirect:/recepcion/ordenes/" + id;
	}

	private String prepararDetalle(OrdenTrabajo o, Model model) {
		model.addAttribute("orden", o);
		model.addAttribute("historial", historial.findByOrdenIdOrderByFechaHoraAscIdAsc(o.getId()));
		model.addAttribute("mecanicos", usuarios.findActivosPorRol(RolNombre.MECANICO.name()));
		model.addAttribute("diagnosticos", DiagnosticoVista.deOrden(o.getId(), diagnosticos, cotizaciones, detalles));
		return "recepcion/ordenes/detalle";
	}

	/** Lectura con bloqueo de fila para las acciones que cambian el estado (ver findParaCambiar). */
	private OrdenTrabajo buscarParaCambiar(Long id) {
		return ordenes.findParaCambiar(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
	}

	private OrdenTrabajo buscar(Long id) {
		return ordenes.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
	}

	@GetMapping("/nueva")
	public String nueva(Model model) {
		model.addAttribute("form", new OrdenForm());
		return formulario(model);
	}

	@PostMapping
	public String abrir(@Valid @ModelAttribute("form") OrdenForm form, BindingResult errores, Model model,
			HttpSession session, RedirectAttributes flash) {
		Vehiculo vehiculo = null;
		if (!errores.hasFieldErrors("idVehiculo")) {
			vehiculo = vehiculos.findById(form.getIdVehiculo()).orElse(null);
			if (vehiculo == null) {
				errores.rejectValue("idVehiculo", "noExiste", "Seleccione un vehículo válido");
			} else if (ordenes.existsByVehiculoIdAndEstadoNotIn(vehiculo.getId(), EstadoOrden.FINALES)) {
				errores.rejectValue("idVehiculo", "ordenActiva", MSG_ACTIVA);
			}
		}
		if (errores.hasErrors()) {
			return formulario(model);
		}
		Long idRecepcionista = ((SesionUsuario) session.getAttribute(SesionUsuario.ATTR)).idUsuario();
		Vehiculo elegido = vehiculo;
		for (int intento = 1; intento <= INTENTOS_NUMERO; intento++) {
			try {
				OrdenTrabajo creada = tx.execute(status -> crear(elegido, form.getMotivoIngreso(), idRecepcionista));
				flash.addFlashAttribute("ok", "Orden abierta: " + creada.getNumeroOrden());
				return "redirect:/recepcion/ordenes";
			} catch (DataIntegrityViolationException e) {
				// Dos causas posibles: el indice unico parcial detuvo una apertura simultanea para el mismo vehiculo
				// (no se reintenta) o otra recepcionista tomo el mismo numero a la vez (se recalcula y se reintenta).
				if (ordenes.existsByVehiculoIdAndEstadoNotIn(elegido.getId(), EstadoOrden.FINALES)) {
					errores.rejectValue("idVehiculo", "conflicto", MSG_ACTIVA);
					return formulario(model);
				}
				LOG.warn("Apertura de orden: intento {} de {} rechazado por la base de datos", intento, INTENTOS_NUMERO, e);
			}
		}
		errores.rejectValue("idVehiculo", "conflicto", "No se pudo abrir la orden. Intente de nuevo");
		return formulario(model);
	}

	private OrdenTrabajo crear(Vehiculo vehiculo, String motivo, Long idRecepcionista) {
		var recepcionista = usuarios.getReferenceById(idRecepcionista);
		OrdenTrabajo o = new OrdenTrabajo();
		o.setNumeroOrden(siguienteNumero());
		o.setMotivoIngreso(motivo);
		o.setFechaIngreso(LocalDateTime.now());
		o.setEstado(EstadoOrden.RECIBIDO);
		o.setVehiculo(vehiculo);
		o.setRecepcionista(recepcionista);
		ordenes.saveAndFlush(o);

		HistorialEstado h = new HistorialEstado();
		h.setEstadoAnterior(null);
		h.setEstadoNuevo(EstadoOrden.RECIBIDO);
		h.setFechaHora(o.getFechaIngreso());
		h.setNota("Orden abierta");
		h.setOrden(o);
		h.setUsuario(recepcionista);
		historial.save(h);
		return o;
	}

	/** OT-AAAA-NNNN: el maximo existente del anio actual + 1 (la restriccion UNIQUE protege las carreras). */
	private String siguienteNumero() {
		String prefijo = "OT-" + Year.now().getValue() + "-";
		int siguiente = ordenes.ultimosNumeros(prefijo + "%", PageRequest.of(0, 1)).stream().findFirst()
				.map(n -> Integer.parseInt(n.substring(prefijo.length())) + 1).orElse(1);
		return prefijo + String.format("%04d", siguiente);
	}

	private String formulario(Model model) {
		model.addAttribute("vehiculos", vehiculos.findAll(Sort.by("placa")));
		return VISTA_FORM;
	}
}
