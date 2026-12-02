package co.edu.uts.carhard.controller;

import java.time.LocalDateTime;

import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.HistorialEstado;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.HistorialEstadoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;

/**
 * HU-16: unico punto donde cambia el estado de una orden, para que cada cambio quede en el historial.
 * Es una utilidad estatica que usan los controladores (no es un bean ni una capa Service).
 */
public final class HistorialOrdenes {

	private HistorialOrdenes() {
	}

	public static void cambiarEstado(OrdenTrabajo orden, EstadoOrden nuevo, Usuario usuario, String nota,
			OrdenTrabajoRepository ordenes, HistorialEstadoRepository historial) {
		EstadoOrden anterior = orden.getEstado();
		orden.setEstado(nuevo);
		ordenes.save(orden);

		HistorialEstado h = new HistorialEstado();
		h.setEstadoAnterior(anterior);
		h.setEstadoNuevo(nuevo);
		h.setFechaHora(LocalDateTime.now());
		h.setNota(nota);
		h.setOrden(orden);
		h.setUsuario(usuario);
		historial.save(h);
	}
}
