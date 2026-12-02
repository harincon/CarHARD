package co.edu.uts.carhard.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import co.edu.uts.carhard.repository.OrdenTrabajoRepository;

/** HU-24: el jefe de taller busca cualquier orden por placa o numero y abre su detalle. */
@Controller
@RequestMapping("/jefe/ordenes")
public class JefeOrdenController {

	private final OrdenTrabajoRepository ordenes;

	public JefeOrdenController(OrdenTrabajoRepository ordenes) {
		this.ordenes = ordenes;
	}

	@GetMapping
	public String lista(@RequestParam(required = false) String q, Model model) {
		BusquedaOrdenes.buscar(q, ordenes, model);
		return "jefe/ordenes/lista";
	}
}
