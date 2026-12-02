package co.edu.uts.carhard.controller;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.Year;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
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
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import co.edu.uts.carhard.form.AvanceForm;
import co.edu.uts.carhard.form.DiagnosticoForm;
import co.edu.uts.carhard.form.LineaCotizacionForm;
import co.edu.uts.carhard.model.Cotizacion;
import co.edu.uts.carhard.model.DetalleCotizacion;
import co.edu.uts.carhard.model.Diagnostico;
import co.edu.uts.carhard.model.EstadoCotizacion;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.EstadoRevision;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.PruebaRuta;
import co.edu.uts.carhard.model.ResultadoPrueba;
import co.edu.uts.carhard.model.Repuesto;
import co.edu.uts.carhard.model.Servicio;
import co.edu.uts.carhard.model.TipoDetalle;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.CotizacionRepository;
import co.edu.uts.carhard.repository.DetalleCotizacionRepository;
import co.edu.uts.carhard.repository.DiagnosticoRepository;
import co.edu.uts.carhard.repository.HistorialEstadoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;
import co.edu.uts.carhard.repository.PruebaRutaRepository;
import co.edu.uts.carhard.repository.RepuestoRepository;
import co.edu.uts.carhard.repository.ServicioRepository;
import co.edu.uts.carhard.repository.UsuarioRepository;
import co.edu.uts.carhard.security.SesionUsuario;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

/** HU-10 a HU-12: lo que hace el mecánico con las órdenes que tiene asignadas. */
@Controller
@RequestMapping("/mecanico/ordenes")
public class MecanicoOrdenController {

	static final BigDecimal PORCENTAJE_IVA = new BigDecimal("19.00");
	private static final int FILAS_INICIALES = 3;
	private static final Logger LOG = LoggerFactory.getLogger(MecanicoOrdenController.class);
	private static final int INTENTOS_SERIAL = 3;
	/** Mayor valor que cabe en NUMERIC(12,2). */
	private static final BigDecimal MAXIMO_TOTAL = new BigDecimal("9999999999.99");
	private static final Pattern VALOR_ENTERO = Pattern.compile("[1-9][0-9]{0,9}");
	private static final String MSG_VALOR = "Escriba el valor sin puntos ni comas, por ejemplo 60000";
	private static final DateTimeFormatter FORMATO_NOTA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

	private final OrdenTrabajoRepository ordenes;
	private final HistorialEstadoRepository historial;
	private final DiagnosticoRepository diagnosticos;
	private final CotizacionRepository cotizaciones;
	private final DetalleCotizacionRepository detalles;
	private final RepuestoRepository repuestos;
	private final ServicioRepository servicios;
	private final UsuarioRepository usuarios;
	private final PruebaRutaRepository pruebas;
	private final TransactionTemplate tx;

	public MecanicoOrdenController(OrdenTrabajoRepository ordenes, HistorialEstadoRepository historial,
			DiagnosticoRepository diagnosticos, CotizacionRepository cotizaciones, DetalleCotizacionRepository detalles,
			RepuestoRepository repuestos, ServicioRepository servicios, UsuarioRepository usuarios,
			PruebaRutaRepository pruebas, TransactionTemplate tx) {
		this.tx = tx;
		this.ordenes = ordenes;
		this.historial = historial;
		this.diagnosticos = diagnosticos;
		this.cotizaciones = cotizaciones;
		this.detalles = detalles;
		this.repuestos = repuestos;
		this.servicios = servicios;
		this.usuarios = usuarios;
		this.pruebas = pruebas;
	}

	/** HU-10: solo las ordenes asignadas al mecanico de la sesion (JPQL con :idMecanico). */
	@GetMapping
	public String lista(HttpSession session, Model model) {
		model.addAttribute("ordenes", ordenes.findAsignadas(sesion(session).idUsuario()));
		return "mecanico/ordenes/lista";
	}

	@GetMapping("/{id}")
	public String detalle(@PathVariable Long id, HttpSession session, Model model) {
		OrdenTrabajo o = ordenPropia(id, sesion(session), false);
		return prepararDetalle(o, model);
	}

	/**
	 * HU-11 y HU-12: registra el diagnostico (serial DX-AAAA-NNNN) con su cotizacion, copiando los precios
	 * del catalogo, y pasa la orden a EN_REVISION_TECNICA. Todo en una sola transaccion.
	 */
	@PostMapping("/{id}/diagnostico")
	public String diagnosticar(@PathVariable Long id, @Valid @ModelAttribute("diagnostico") DiagnosticoForm form,
			BindingResult errores, HttpSession session, Model model, RedirectAttributes flash) {
		SesionUsuario s = sesion(session);
		for (int intento = 1; intento <= INTENTOS_SERIAL; intento++) {
			try {
				return tx.execute(status -> registrarDiagnostico(id, form, errores, s, model, flash));
			} catch (DataIntegrityViolationException e) {
				// Otro mecanico tomo el mismo serial al mismo tiempo (indice unico): se recalcula en una transaccion nueva.
				LOG.warn("Diagnóstico de la orden {}: intento {} de {} rechazado por la base de datos", id, intento, INTENTOS_SERIAL, e);
			}
		}
		errores.reject("diagnosticoNoRegistrado", "No se pudo registrar el diagnóstico; intente de nuevo");
		return prepararDetalle(ordenPropia(id, s, false), model);
	}

	/** Una sola transaccion: bloquea la orden, valida, crea diagnostico y cotizacion y cambia el estado. */
	private String registrarDiagnostico(Long id, DiagnosticoForm form, BindingResult errores, SesionUsuario s,
			Model model, RedirectAttributes flash) {
		OrdenTrabajo o = ordenPropia(id, s, true);
		if (o.getEstado() != EstadoOrden.EN_DIAGNOSTICO) {
			flash.addFlashAttribute("error", "Solo se registra el diagnóstico de una orden en diagnóstico");
			return "redirect:/mecanico/ordenes/" + id;
		}
		List<DetalleCotizacion> lineas = validarLineas(form, errores);
		if (errores.hasErrors()) {
			return prepararDetalle(o, model);
		}
		Usuario mecanico = usuarios.getReferenceById(s.idUsuario());
		LocalDateTime ahora = LocalDateTime.now();

		Diagnostico d = new Diagnostico();
		d.setSerial(siguienteSerial());
		d.setHallazgos(form.getHallazgos());
		d.setFecha(ahora);
		d.setEstadoRevision(EstadoRevision.PENDIENTE);
		d.setOrden(o);
		d.setMecanico(mecanico);
		diagnosticos.save(d);

		Cotizacion c = armarCotizacion(lineas);
		c.setDiagnostico(d);
		cotizaciones.save(c);
		for (DetalleCotizacion l : lineas) {
			l.setCotizacion(c);
			detalles.save(l);
		}

		HistorialOrdenes.cambiarEstado(o, EstadoOrden.EN_REVISION_TECNICA, mecanico,
				"Diagnóstico " + d.getSerial() + " enviado a revisión", ordenes, historial);
		flash.addFlashAttribute("ok", "Diagnóstico " + d.getSerial() + " enviado a revisión técnica");
		return "redirect:/mecanico/ordenes/" + id;
	}

	/** HU-17: agrega una nota de avance (con fecha y autor) mientras la orden esta en reparacion. */
	@PostMapping("/{id}/avance")
	@Transactional
	public String avance(@PathVariable Long id, @Valid @ModelAttribute("avance") AvanceForm form, BindingResult errores,
			HttpSession session, Model model, RedirectAttributes flash) {
		SesionUsuario s = sesion(session);
		OrdenTrabajo o = ordenPropia(id, s, true);
		if (o.getEstado() != EstadoOrden.EN_REPARACION) {
			flash.addFlashAttribute("error", "Solo se registra avance en una orden en reparación");
			return "redirect:/mecanico/ordenes/" + id;
		}
		if (errores.hasErrors()) {
			return prepararDetalle(o, model);
		}
		String autor = usuarios.findById(s.idUsuario()).orElseThrow().getNombreCompleto();
		String nota = form.getNota().replaceAll("\\s*\\R\\s*", " ");
		String linea = FORMATO_NOTA.format(LocalDateTime.now()) + " · " + autor + ": " + nota;
		String previas = o.getNotasAvance();
		o.setNotasAvance(previas == null || previas.isBlank() ? linea : previas + "\n" + linea);
		ordenes.save(o);
		flash.addFlashAttribute("ok", "Nota de avance registrada");
		return "redirect:/mecanico/ordenes/" + id;
	}

	/** HU-17: la reparacion termino; la orden pasa a prueba de ruta. */
	@PostMapping("/{id}/terminar")
	@Transactional
	public String terminar(@PathVariable Long id, HttpSession session, RedirectAttributes flash) {
		SesionUsuario s = sesion(session);
		OrdenTrabajo o = ordenPropia(id, s, true);
		if (o.getEstado() != EstadoOrden.EN_REPARACION) {
			flash.addFlashAttribute("error", "Solo se termina la reparación de una orden en reparación");
			return "redirect:/mecanico/ordenes/" + id;
		}
		HistorialOrdenes.cambiarEstado(o, EstadoOrden.EN_PRUEBA_DE_RUTA, usuarios.getReferenceById(s.idUsuario()),
				"Reparación terminada; pasa a prueba de ruta", ordenes, historial);
		flash.addFlashAttribute("ok", "Reparación terminada. La orden pasó a prueba de ruta.");
		return "redirect:/mecanico/ordenes/" + id;
	}

	/**
	 * Convierte las filas del formulario en lineas de cotizacion. Las filas sin tipo se ignoran.
	 * Repuestos y servicios deben estar activos en el catalogo y su precio se copia de alli.
	 */
	private List<DetalleCotizacion> validarLineas(DiagnosticoForm form, BindingResult errores) {
		List<DetalleCotizacion> lineas = new ArrayList<>();
		List<LineaCotizacionForm> filas = form.getLineas() == null ? List.of() : form.getLineas();
		for (int i = 0; i < filas.size(); i++) {
			LineaCotizacionForm f = filas.get(i);
			if (f == null || f.getTipo() == null) {
				continue;
			}
			String campo = "lineas[" + i + "].";
			if (f.getCantidad() == null) {
				errores.rejectValue(campo + "cantidad", "requerida", "Ingrese la cantidad");
				continue;
			}
			if (errores.hasFieldErrors(campo + "cantidad") || errores.hasFieldErrors(campo + "valor")
					|| errores.hasFieldErrors(campo + "descripcion")) {
				continue;
			}
			DetalleCotizacion l = new DetalleCotizacion();
			l.setTipo(f.getTipo());
			l.setCantidad(f.getCantidad());
			if (f.getTipo() == TipoDetalle.REPUESTO) {
				Repuesto r = f.getIdRepuesto() == null ? null : repuestos.findById(f.getIdRepuesto()).filter(Repuesto::isActivo).orElse(null);
				if (r == null) {
					errores.rejectValue(campo + "idRepuesto", "invalido", "Seleccione un repuesto activo del catálogo");
					continue;
				}
				l.setRepuesto(r);
				l.setDescripcion(r.getNombre());
				l.setValorUnitario(r.getPrecioUnitario());
			} else if (f.getTipo() == TipoDetalle.SERVICIO) {
				Servicio sv = f.getIdServicio() == null ? null : servicios.findById(f.getIdServicio()).filter(Servicio::isActivo).orElse(null);
				if (sv == null) {
					errores.rejectValue(campo + "idServicio", "invalido", "Seleccione un servicio activo del catálogo");
					continue;
				}
				l.setServicio(sv);
				l.setDescripcion(sv.getNombre());
				l.setValorUnitario(sv.getPrecioBase());
			} else {
				// Solo la mano de obra usa estos dos campos; en las demas filas estan ocultos y se ignoran.
				if (f.getDescripcion() == null || f.getDescripcion().isBlank()) {
					errores.rejectValue(campo + "descripcion", "requerida", "Describa la mano de obra");
					continue;
				}
				if (f.getDescripcion().length() > 200) {
					errores.rejectValue(campo + "descripcion", "larga", "Máximo 200 caracteres");
					continue;
				}
				if (f.getValor() == null || f.getValor().isBlank()) {
					errores.rejectValue(campo + "valor", "requerido", "Ingrese el valor de la mano de obra");
					continue;
				}
				if (!VALOR_ENTERO.matcher(f.getValor()).matches()) {
					errores.rejectValue(campo + "valor", "formato", MSG_VALOR);
					continue;
				}
				l.setDescripcion(f.getDescripcion());
				l.setValorUnitario(new BigDecimal(f.getValor()));
			}
			lineas.add(l);
		}
		if (lineas.isEmpty() && !errores.hasErrors()) {
			errores.reject("lineasVacias", "Agregue al menos un repuesto, servicio o mano de obra a la cotización");
		}
		if (!lineas.isEmpty() && !errores.hasErrors()) {
			Cotizacion c = armarCotizacion(lineas);
			if (c.getSubtotal().compareTo(MAXIMO_TOTAL) > 0 || c.getTotal().compareTo(MAXIMO_TOTAL) > 0) {
				errores.reject("totalExcedido", "El total de la cotización (con IVA) no puede superar $9.999.999.999");
			}
		}
		return lineas;
	}

	/** Cotizacion en estado PENDIENTE con subtotal, IVA 19 % y total de las lineas (aun sin diagnostico). */
	private static Cotizacion armarCotizacion(List<DetalleCotizacion> lineas) {
		BigDecimal subtotal = BigDecimal.ZERO;
		for (DetalleCotizacion l : lineas) {
			subtotal = subtotal.add(l.totalLinea());
		}
		BigDecimal iva = subtotal.multiply(PORCENTAJE_IVA).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
		Cotizacion c = new Cotizacion();
		c.setSubtotal(subtotal.setScale(2, RoundingMode.HALF_UP));
		c.setPorcentajeIva(PORCENTAJE_IVA);
		c.setTotal(subtotal.add(iva).setScale(2, RoundingMode.HALF_UP));
		c.setEstado(EstadoCotizacion.PENDIENTE);
		return c;
	}

	private String siguienteSerial() {
		String prefijo = "DX-" + Year.now().getValue() + "-";
		int siguiente = diagnosticos.ultimosSeriales(prefijo + "%", PageRequest.of(0, 1)).stream().findFirst()
				.map(s -> Integer.parseInt(s.substring(prefijo.length())) + 1).orElse(1);
		return prefijo + String.format("%04d", siguiente);
	}

	private String prepararDetalle(OrdenTrabajo o, Model model) {
		if (!model.containsAttribute("diagnostico")) {
			model.addAttribute("diagnostico", DiagnosticoForm.conFilasVacias(FILAS_INICIALES));
		} else if (model.getAttribute("diagnostico") instanceof DiagnosticoForm f) {
			f.completarFilas(FILAS_INICIALES);
		}
		if (!model.containsAttribute("avance")) {
			model.addAttribute("avance", new AvanceForm());
		}
		model.addAttribute("orden", o);
		model.addAttribute("pruebaDevuelta", o.getEstado() == EstadoOrden.EN_REPARACION ? ultimaPruebaDevuelta(o.getId()) : null);
		model.addAttribute("historial", historial.findByOrdenIdOrderByFechaHoraAscIdAsc(o.getId()));
		model.addAttribute("diagnosticos", DiagnosticoVista.deOrden(o.getId(), diagnosticos, cotizaciones, detalles));
		model.addAttribute("repuestos", repuestos.findByActivoTrueOrderByNombre());
		model.addAttribute("servicios", servicios.findByActivoTrueOrderByNombre());
		model.addAttribute("tipos", TipoDetalle.values());
		return "mecanico/ordenes/detalle";
	}

	/** La ultima prueba de ruta de la orden, solo si fue devuelta (el mecanico debe ver la observacion). */
	private PruebaRuta ultimaPruebaDevuelta(Long idOrden) {
		return pruebas.findByOrdenIdOrderByFechaDescIdDesc(idOrden).stream().findFirst()
				.filter(p -> p.getResultado() == ResultadoPrueba.DEVUELTA).orElse(null);
	}

	/** La orden debe existir (404) y estar asignada al mecanico de la sesion (403). */
	private OrdenTrabajo ordenPropia(Long id, SesionUsuario s, boolean bloquear) {
		OrdenTrabajo o = (bloquear ? ordenes.findParaCambiar(id) : ordenes.findById(id))
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (o.getMecanico() == null || !o.getMecanico().getId().equals(s.idUsuario())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		return o;
	}

	private static SesionUsuario sesion(HttpSession session) {
		return (SesionUsuario) session.getAttribute(SesionUsuario.ATTR);
	}
}
