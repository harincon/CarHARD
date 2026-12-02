package co.edu.uts.carhard.controller;

import java.util.List;
import java.util.Locale;

import org.springframework.ui.Model;

import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;

/**
 * HU-24: busqueda de ordenes por placa o numero, compartida por recepcion, jefe y administrador.
 * Utilidad estatica (no es un bean ni una capa Service). El texto nunca se concatena a la consulta:
 * se normaliza y viaja como parametro nombrado; los comodines de LIKE se escapan con '!'.
 */
public final class BusquedaOrdenes {

	/** Largo maximo del termino; lo que exceda se descarta (ninguna placa ni numero es mas largo). */
	static final int MAX = 50;

	private BusquedaOrdenes() {
	}

	/** Mayusculas, sin espacios en los extremos, maximo 50 caracteres. Null y blanco quedan en "". */
	static String normalizar(String q) {
		if (q == null) {
			return "";
		}
		String t = q.strip().toUpperCase(Locale.ROOT);
		return t.length() > MAX ? t.substring(0, MAX) : t;
	}

	/** Patron LIKE "contiene" con %, _ y el propio escape tratados como texto literal. */
	static String patron(String normalizado) {
		String escapado = normalizado.replace("!", "!!").replace("%", "!%").replace("_", "!_");
		return "%" + escapado + "%";
	}

	/** Deja en el modelo "ordenes" y "q"; con termino vacio lista todas, de la mas reciente a la mas antigua. */
	static void buscar(String q, OrdenTrabajoRepository ordenes, Model model) {
		String termino = normalizar(q);
		List<OrdenTrabajo> encontradas = termino.isEmpty() ? ordenes.findAllByOrderByFechaIngresoDesc()
				: ordenes.buscar(patron(termino), patron(termino));
		model.addAttribute("ordenes", encontradas);
		model.addAttribute("q", termino);
	}
}
