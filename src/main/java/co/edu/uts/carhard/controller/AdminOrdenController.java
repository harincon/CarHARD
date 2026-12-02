package co.edu.uts.carhard.controller;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.repository.HistorialEstadoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;

/** HU-24: el administrador consulta y busca ordenes en solo lectura (no cambia estados ni descarga PDF). */
@Controller
@RequestMapping("/admin/ordenes")
public class AdminOrdenController {

	private final OrdenTrabajoRepository ordenes;
	private final HistorialEstadoRepository historial;

	public AdminOrdenController(OrdenTrabajoRepository ordenes, HistorialEstadoRepository historial) {
		this.ordenes = ordenes;
		this.historial = historial;
	}

	@GetMapping
	public String lista(@RequestParam(required = false) String q, Model model) {
		BusquedaOrdenes.buscar(q, ordenes, model);
		return "admin/ordenes/lista";
	}

	@GetMapping("/{id}")
	public String detalle(@PathVariable Long id, Model model) {
		OrdenTrabajo o = ordenes.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		model.addAttribute("orden", o);
		model.addAttribute("historial", historial.findByOrdenIdOrderByFechaHoraAscIdAsc(o.getId()));
		return "admin/ordenes/detalle";
	}
}
