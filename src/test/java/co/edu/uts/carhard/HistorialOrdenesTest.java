package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.controller.HistorialOrdenes;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.HistorialEstado;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.model.Vehiculo;
import co.edu.uts.carhard.repository.HistorialEstadoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;

/** HU-16: cada cambio de estado deja rastro y el detalle de la orden muestra el historial. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class HistorialOrdenesTest {

	@Autowired MockMvc mvc;
	@Autowired OrdenTrabajoRepository ordenes;
	@Autowired HistorialEstadoRepository historial;
	@Autowired Fixtures fx;

	@Test
	void etiquetasEnEspanolParaTodosLosEstados() {
		assertThat(EstadoOrden.EN_REVISION_TECNICA.etiqueta()).isEqualTo("Revisión técnica");
		assertThat(EstadoOrden.ESPERANDO_APROBACION.etiqueta()).isEqualTo("Esperando aprobación");
		assertThat(EstadoOrden.CERRADA_SIN_REPARAR.etiqueta()).isEqualTo("Cerrada sin reparar");
		for (EstadoOrden e : EstadoOrden.values()) {
			assertThat(e.etiqueta()).as(e.name()).isNotBlank();
		}
	}

	@Test
	void cambiarEstadoGuardaYRegistraHistorial() {
		Usuario recep = fx.usuario(RolNombre.RECEPCIONISTA);
		OrdenTrabajo o = fx.orden(fx.vehiculo(fx.cliente()), recep, EstadoOrden.RECIBIDO, "OT-TEST-" + Fixtures.siguiente());

		HistorialOrdenes.cambiarEstado(o, EstadoOrden.EN_DIAGNOSTICO, recep, "Asignada", ordenes, historial);

		assertThat(ordenes.findById(o.getId()).orElseThrow().getEstado()).isEqualTo(EstadoOrden.EN_DIAGNOSTICO);
		List<HistorialEstado> h = historial.findByOrdenIdOrderByFechaHoraAscIdAsc(o.getId());
		assertThat(h).hasSize(1);
		assertThat(h.get(0).getEstadoAnterior()).isEqualTo(EstadoOrden.RECIBIDO);
		assertThat(h.get(0).getEstadoNuevo()).isEqualTo(EstadoOrden.EN_DIAGNOSTICO);
		assertThat(h.get(0).getUsuario().getId()).isEqualTo(recep.getId());
		assertThat(h.get(0).getNota()).isEqualTo("Asignada");
		assertThat(h.get(0).getFechaHora()).isNotNull();
	}

	@Test
	void detalleDeLaOrdenMuestraElHistorialCronologico() throws Exception {
		Usuario recep = fx.usuario(RolNombre.RECEPCIONISTA);
		Vehiculo v = fx.vehiculo(fx.cliente());
		mvc.perform(post("/recepcion/ordenes").session(Sesiones.como(recep)).param("idVehiculo", String.valueOf(v.getId()))
				.param("motivoIngreso", "Suena raro al frenar"));
		OrdenTrabajo o = ordenes.findAll().stream().filter(x -> x.getVehiculo().getId().equals(v.getId())).findFirst().orElseThrow();
		HistorialOrdenes.cambiarEstado(o, EstadoOrden.EN_DIAGNOSTICO, recep, "Asignada a un mecánico", ordenes, historial);

		MvcResult r = mvc.perform(get("/recepcion/ordenes/" + o.getId()).session(Sesiones.como(recep))).andExpect(status().isOk()).andReturn();
		String body = Sesiones.cuerpo(r);
		assertThat(body).contains(o.getNumeroOrden()).contains("Suena raro al frenar").contains("Historial");
		int recibido = body.indexOf("Orden abierta");
		int asignada = body.indexOf("Asignada a un mecánico");
		assertThat(recibido).isPositive();
		assertThat(asignada).isGreaterThan(recibido);
	}

	@Test
	void detalleDeOrdenInexistenteDa404() throws Exception {
		mvc.perform(get("/recepcion/ordenes/9999999").session(Sesiones.como(RolNombre.RECEPCIONISTA))).andExpect(status().isNotFound());
		mvc.perform(get("/recepcion/ordenes/abc").session(Sesiones.como(RolNombre.RECEPCIONISTA))).andExpect(status().isNotFound());
	}

	@Test
	void listaEnlazaAlDetalle() throws Exception {
		Usuario recep = fx.usuario(RolNombre.RECEPCIONISTA);
		OrdenTrabajo o = fx.orden(fx.vehiculo(fx.cliente()), recep, EstadoOrden.RECIBIDO, "OT-TEST-" + Fixtures.siguiente());
		MvcResult r = mvc.perform(get("/recepcion/ordenes").session(Sesiones.como(recep))).andExpect(status().isOk()).andReturn();
		assertThat(Sesiones.cuerpo(r)).contains("/recepcion/ordenes/" + o.getId());
	}
}
