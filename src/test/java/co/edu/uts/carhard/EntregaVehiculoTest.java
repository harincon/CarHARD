package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.HistorialEstado;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.HistorialEstadoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;

/** HU-20: la Recepcionista entrega el vehículo de una orden LISTO y queda ENTREGADO con su fecha. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class EntregaVehiculoTest {

	@Autowired MockMvc mvc;
	@Autowired OrdenTrabajoRepository ordenes;
	@Autowired HistorialEstadoRepository historial;
	@Autowired Fixtures fx;

	private Usuario recep;
	private Usuario mecanico;
	private OrdenTrabajo orden;

	@BeforeEach
	void datos() {
		recep = fx.usuario(RolNombre.RECEPCIONISTA);
		mecanico = fx.usuario(RolNombre.MECANICO);
		orden = fx.ordenAsignada(mecanico, EstadoOrden.LISTO);
	}

	private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder entregar(OrdenTrabajo o) {
		return post("/recepcion/ordenes/" + o.getId() + "/entregar").session(Sesiones.como(recep));
	}

	private OrdenTrabajo recargada(OrdenTrabajo o) {
		return ordenes.findById(o.getId()).orElseThrow();
	}

	private List<HistorialEstado> historialDe(OrdenTrabajo o) {
		return historial.findByOrdenIdOrderByFechaHoraAscIdAsc(o.getId());
	}

	@Test
	void entregarOrdenListaLaDejaEntregadaConFecha() throws Exception {
		LocalDateTime antes = LocalDateTime.now().minusSeconds(5);
		mvc.perform(entregar(orden)).andExpect(redirectedUrl("/recepcion/ordenes/" + orden.getId())).andExpect(flash().attributeExists("ok"));
		OrdenTrabajo r = recargada(orden);
		assertThat(r.getEstado()).isEqualTo(EstadoOrden.ENTREGADO);
		assertThat(r.getFechaEntrega()).isNotNull().isAfter(antes).isBefore(LocalDateTime.now().plusSeconds(5));
		List<HistorialEstado> h = historialDe(orden);
		assertThat(h).extracting(HistorialEstado::getEstadoNuevo).containsExactly(EstadoOrden.ENTREGADO);
		assertThat(h.get(0).getEstadoAnterior()).isEqualTo(EstadoOrden.LISTO);
		assertThat(h.get(0).getUsuario().getId()).isEqualTo(recep.getId());
	}

	@Test
	void soloSeEntregaLoQueEstaListo() throws Exception {
		for (EstadoOrden estado : new EstadoOrden[] { EstadoOrden.EN_PRUEBA_DE_RUTA, EstadoOrden.ENTREGADO, EstadoOrden.EN_REPARACION }) {
			OrdenTrabajo o = fx.ordenAsignada(mecanico, estado);
			mvc.perform(entregar(o)).andExpect(redirectedUrl("/recepcion/ordenes/" + o.getId())).andExpect(flash().attributeExists("error"));
			assertThat(recargada(o).getEstado()).isEqualTo(estado);
			assertThat(recargada(o).getFechaEntrega()).isNull();
			assertThat(historialDe(o)).isEmpty();
		}
	}

	@Test
	void dobleEntregaNoDuplica() throws Exception {
		mvc.perform(entregar(orden));
		mvc.perform(entregar(orden)).andExpect(flash().attributeExists("error"));
		assertThat(historialDe(orden)).hasSize(1);
	}

	@Test
	void elVehiculoPuedeAbrirOtraOrdenTrasLaEntrega() throws Exception {
		assertThat(ordenes.existsByVehiculoIdAndEstadoNotIn(orden.getVehiculo().getId(), EstadoOrden.FINALES)).isTrue();
		mvc.perform(entregar(orden));
		assertThat(ordenes.existsByVehiculoIdAndEstadoNotIn(orden.getVehiculo().getId(), EstadoOrden.FINALES)).isFalse();
	}

	@Test
	void elClienteVeSuEstadoYLaFechaDeEntrega() throws Exception {
		Usuario cliente = orden.getVehiculo().getCliente().getUsuario();
		String lista = Sesiones.cuerpo(mvc.perform(get("/cliente/mis-ordenes").session(Sesiones.como(cliente))).andReturn());
		assertThat(lista).contains("Listo para recoger");
		String listo = Sesiones.cuerpo(mvc.perform(get("/cliente/ordenes/" + orden.getId()).session(Sesiones.como(cliente))).andReturn());
		assertThat(listo).contains("listo para recoger");

		mvc.perform(entregar(orden));
		String entregado = Sesiones.cuerpo(mvc.perform(get("/cliente/ordenes/" + orden.getId()).session(Sesiones.como(cliente))).andReturn());
		assertThat(entregado).contains("Entregado el " + DateTimeFormatter.ofPattern("dd/MM/yyyy").format(LocalDateTime.now()))
				.doesNotContain("listo para recoger");
		String recepcion = Sesiones.cuerpo(mvc.perform(get("/recepcion/ordenes/" + orden.getId()).session(Sesiones.como(recep))).andReturn());
		assertThat(recepcion).contains("Fecha de entrega");
	}

	@Test
	void permisosBotonY404() throws Exception {
		mvc.perform(post("/recepcion/ordenes/" + orden.getId() + "/entregar").session(Sesiones.como(RolNombre.MECANICO))).andExpect(status().isForbidden());
		mvc.perform(post("/recepcion/ordenes/" + orden.getId() + "/entregar").session(Sesiones.como(RolNombre.CLIENTE))).andExpect(status().isForbidden());
		mvc.perform(post("/recepcion/ordenes/" + orden.getId() + "/entregar").session(Sesiones.como(RolNombre.JEFE_TALLER))).andExpect(status().isForbidden());
		assertThat(recargada(orden).getEstado()).isEqualTo(EstadoOrden.LISTO);

		String conBoton = Sesiones.cuerpo(mvc.perform(get("/recepcion/ordenes/" + orden.getId()).session(Sesiones.como(recep))).andReturn());
		assertThat(conBoton).contains("/recepcion/ordenes/" + orden.getId() + "/entregar").contains("Confirmar entrega");
		OrdenTrabajo enRuta = fx.ordenAsignada(mecanico, EstadoOrden.EN_PRUEBA_DE_RUTA);
		String sinBoton = Sesiones.cuerpo(mvc.perform(get("/recepcion/ordenes/" + enRuta.getId()).session(Sesiones.como(recep))).andReturn());
		assertThat(sinBoton).doesNotContain("/entregar");
		mvc.perform(post("/recepcion/ordenes/9999999/entregar").session(Sesiones.como(recep))).andExpect(status().isNotFound());
		mvc.perform(post("/recepcion/ordenes/abc/entregar").session(Sesiones.como(recep))).andExpect(status().isNotFound());
	}
}
