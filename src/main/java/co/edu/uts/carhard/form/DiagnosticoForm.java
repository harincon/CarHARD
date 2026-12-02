package co.edu.uts.carhard.form;

import java.util.ArrayList;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** HU-11 y HU-12: hallazgos del diagnostico y lineas de la cotizacion, enviados juntos. */
public class DiagnosticoForm {

	@NotBlank(message = "Escriba los hallazgos del diagnóstico")
	@Size(max = 4000, message = "Máximo 4000 caracteres")
	private String hallazgos;

	@Valid
	private List<LineaCotizacionForm> lineas = new ArrayList<>();

	/** Formulario vacio con algunas filas listas para llenar. */
	public static DiagnosticoForm conFilasVacias(int filas) {
		DiagnosticoForm f = new DiagnosticoForm();
		for (int i = 0; i < filas; i++) {
			LineaCotizacionForm l = new LineaCotizacionForm();
			l.setCantidad(1);
			f.lineas.add(l);
		}
		return f;
	}

	/** Agrega filas vacias hasta tener al menos "minimo" (el formulario vuelve siempre con filas para llenar). */
	public void completarFilas(int minimo) {
		if (lineas == null) {
			lineas = new ArrayList<>();
		}
		while (lineas.size() < minimo) {
			LineaCotizacionForm l = new LineaCotizacionForm();
			l.setCantidad(1);
			lineas.add(l);
		}
	}

	public String getHallazgos() { return hallazgos; }
	public void setHallazgos(String v) { this.hallazgos = v == null ? null : v.trim(); }
	public List<LineaCotizacionForm> getLineas() { return lineas; }
	public void setLineas(List<LineaCotizacionForm> lineas) { this.lineas = lineas; }
}
