package co.edu.uts.carhard.controller;

import java.util.List;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

import co.edu.uts.carhard.model.EstadoRevision;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.pdf.DiagnosticoPdf;
import co.edu.uts.carhard.repository.CotizacionRepository;
import co.edu.uts.carhard.repository.DetalleCotizacionRepository;
import co.edu.uts.carhard.repository.DiagnosticoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;
import co.edu.uts.carhard.security.SesionUsuario;
import jakarta.servlet.http.HttpSession;

/**
 * HU-18: descarga del PDF de diagnostico (unica API externa: OpenPDF). La ruta no tiene prefijo de rol;
 * la autorizacion se hace aqui: mecanico (su orden), jefe y recepcionista (cualquiera), cliente (su orden y
 * solo el diagnostico aprobado). El Admin no descarga PDF.
 */
@Controller
public class DiagnosticoPdfController {

	private final OrdenTrabajoRepository ordenes;
	private final DiagnosticoRepository diagnosticos;
	private final CotizacionRepository cotizaciones;
	private final DetalleCotizacionRepository detalles;

	public DiagnosticoPdfController(OrdenTrabajoRepository ordenes, DiagnosticoRepository diagnosticos,
			CotizacionRepository cotizaciones, DetalleCotizacionRepository detalles) {
		this.ordenes = ordenes;
		this.diagnosticos = diagnosticos;
		this.cotizaciones = cotizaciones;
		this.detalles = detalles;
	}

	@GetMapping("/ordenes/{id}/diagnostico.pdf")
	public ResponseEntity<byte[]> descargar(@PathVariable Long id, HttpSession session) {
		SesionUsuario s = (SesionUsuario) session.getAttribute(SesionUsuario.ATTR);
		OrdenTrabajo orden = ordenes.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		boolean esCliente = s.rol() == RolNombre.CLIENTE;
		if (!autorizado(s, orden)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		List<DiagnosticoVista> todos = DiagnosticoVista.deOrden(id, diagnosticos, cotizaciones, detalles);
		DiagnosticoVista elegido = todos.stream()
				.filter(dv -> !esCliente || dv.diagnostico().getEstadoRevision() == EstadoRevision.APROBADO)
				.findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

		byte[] pdf = DiagnosticoPdf.generar(orden, elegido, esCliente);
		ContentDisposition adjunto = ContentDisposition.attachment().filename("Diagnostico_" + elegido.diagnostico().getSerial() + ".pdf").build();
		return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, adjunto.toString())
				.contentType(MediaType.APPLICATION_PDF).body(pdf);
	}

	private boolean autorizado(SesionUsuario s, OrdenTrabajo orden) {
		return switch (s.rol()) {
			case JEFE_TALLER, RECEPCIONISTA -> true;
			case MECANICO -> orden.getMecanico() != null && orden.getMecanico().getId().equals(s.idUsuario());
			case CLIENTE -> orden.getVehiculo().getCliente().getUsuario().getId().equals(s.idUsuario());
			case ADMIN -> false;
		};
	}
}
