package co.edu.uts.carhard.controller;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.TextStyle;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import co.edu.uts.carhard.model.EstadoCotizacion;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.repository.CotizacionRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;

/** HU-22: panel del administrador con conteos por estado y por mecanico y el valor aprobado del mes. */
@Controller
public class AdminDashboardController {

	private static final Locale ES = Locale.forLanguageTag("es-CO");

	private final OrdenTrabajoRepository ordenes;
	private final CotizacionRepository cotizaciones;

	public AdminDashboardController(OrdenTrabajoRepository ordenes, CotizacionRepository cotizaciones) {
		this.ordenes = ordenes;
		this.cotizaciones = cotizaciones;
	}

	@GetMapping("/admin/dashboard")
	public String dashboard(Model model) {
		Map<EstadoOrden, Long> conteos = new EnumMap<>(EstadoOrden.class);
		for (Object[] fila : ordenes.contarPorEstado()) {
			conteos.put((EstadoOrden) fila[0], (Long) fila[1]);
		}
		// Los nueve estados siempre aparecen, con 0 si no hay ordenes, en el orden del ciclo de vida.
		Map<EstadoOrden, Long> porEstado = new LinkedHashMap<>();
		long total = 0;
		for (EstadoOrden e : EstadoOrden.values()) {
			long n = conteos.getOrDefault(e, 0L);
			porEstado.put(e, n);
			total += n;
		}

		LocalDate hoy = LocalDate.now();
		LocalDateTime desde = hoy.withDayOfMonth(1).atStartOfDay();
		LocalDateTime hasta = desde.plusMonths(1);
		model.addAttribute("total", total);
		model.addAttribute("porEstado", porEstado);
		model.addAttribute("porMecanico", ordenes.contarPorMecanico());
		model.addAttribute("valorMes", cotizaciones.sumarTotalPorEstadoEntre(EstadoCotizacion.APROBADA, desde, hasta));
		model.addAttribute("mes", hoy.getMonth().getDisplayName(TextStyle.FULL, ES) + " " + hoy.getYear());
		return "admin/dashboard";
	}
}
