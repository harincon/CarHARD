package co.edu.uts.carhard.controller;

import java.util.ArrayList;
import java.util.List;

import co.edu.uts.carhard.model.Cotizacion;
import co.edu.uts.carhard.model.DetalleCotizacion;
import co.edu.uts.carhard.model.Diagnostico;
import co.edu.uts.carhard.repository.CotizacionRepository;
import co.edu.uts.carhard.repository.DetalleCotizacionRepository;
import co.edu.uts.carhard.repository.DiagnosticoRepository;

/** Un diagnostico con su cotizacion y sus lineas, listo para mostrar en una vista. */
public record DiagnosticoVista(Diagnostico diagnostico, Cotizacion cotizacion, List<DetalleCotizacion> detalles) {

	public static DiagnosticoVista de(Diagnostico d, CotizacionRepository cotizaciones, DetalleCotizacionRepository detalles) {
		Cotizacion c = cotizaciones.findByDiagnosticoId(d.getId()).orElse(null);
		List<DetalleCotizacion> lineas = c == null ? List.of() : detalles.findByCotizacionIdOrderById(c.getId());
		return new DiagnosticoVista(d, c, lineas);
	}

	/** Todos los diagnosticos de una orden, del mas reciente al mas antiguo. */
	public static List<DiagnosticoVista> deOrden(Long idOrden, DiagnosticoRepository diagnosticos,
			CotizacionRepository cotizaciones, DetalleCotizacionRepository detalles) {
		List<DiagnosticoVista> vistas = new ArrayList<>();
		for (Diagnostico d : diagnosticos.findByOrdenIdOrderByFechaDescIdDesc(idOrden)) {
			vistas.add(de(d, cotizaciones, detalles));
		}
		return vistas;
	}
}
