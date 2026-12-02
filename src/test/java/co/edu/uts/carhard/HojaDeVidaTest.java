package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.Cliente;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.model.Vehiculo;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;

/** HU-21: la hoja de vida lista todas las órdenes de un vehículo ordenadas por fecha. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class HojaDeVidaTest {

	@Autowired MockMvc mvc;
	@Autowired OrdenTrabajoRepository ordenes;
	@Autowired Fixtures fx;

	private OrdenTrabajo orden(Vehiculo v, EstadoOrden estado, int hace) {
		OrdenTrabajo o = fx.ordenAsignada(v, fx.usuario(RolNombre.MECANICO), estado);
		o.setFechaIngreso(LocalDateTime.now().minusDays(hace));
		return ordenes.saveAndFlush(o);
	}

	@Test
	void vehiculoConTresOrdenesLasListaConSuEstadoFinalDeLaMasRecienteALaMasAntigua() throws Exception {
		Cliente c = fx.cliente();
		Vehiculo v = fx.vehiculo(c);
		OrdenTrabajo vieja = orden(v, EstadoOrden.ENTREGADO, 20);
		OrdenTrabajo media = orden(v, EstadoOrden.CERRADA_SIN_REPARAR, 10);
		OrdenTrabajo reciente = orden(v, EstadoOrden.EN_DIAGNOSTICO, 1);

		for (String url : new String[] { "/cliente/vehiculos/" + v.getId() + "/hoja-de-vida" }) {
			String body = Sesiones.cuerpo(mvc.perform(get(url).session(Sesiones.como(c.getUsuario()))).andExpect(status().isOk()).andReturn());
			assertThat(body).contains(v.getPlaca()).contains(vieja.getNumeroOrden()).contains(media.getNumeroOrden()).contains(reciente.getNumeroOrden())
					.contains("Entregado").contains("Cerrada sin reparar").contains("En diagnóstico");
			assertThat(body.indexOf(reciente.getNumeroOrden())).isLessThan(body.indexOf(media.getNumeroOrden()));
			assertThat(body.indexOf(media.getNumeroOrden())).isLessThan(body.indexOf(vieja.getNumeroOrden()));
			assertThat(body).contains("/cliente/ordenes/" + vieja.getId());
		}
		String recepcion = Sesiones.cuerpo(mvc.perform(get("/recepcion/vehiculos/" + v.getId() + "/hoja-de-vida").session(Sesiones.como(RolNombre.RECEPCIONISTA)))
				.andExpect(status().isOk()).andReturn());
		assertThat(recepcion).contains(v.getPlaca()).contains(c.getNombres()).contains("/recepcion/ordenes/" + reciente.getId());
		assertThat(recepcion.indexOf(reciente.getNumeroOrden())).isLessThan(recepcion.indexOf(vieja.getNumeroOrden()));
	}

	@Test
	void elClienteSoloVeSusVehiculos() throws Exception {
		Cliente yo = fx.cliente();
		Vehiculo ajeno = fx.vehiculo(fx.cliente());
		mvc.perform(get("/cliente/vehiculos/" + ajeno.getId() + "/hoja-de-vida").session(Sesiones.como(yo.getUsuario()))).andExpect(status().isForbidden());
		mvc.perform(get("/cliente/vehiculos/9999999/hoja-de-vida").session(Sesiones.como(yo.getUsuario()))).andExpect(status().isNotFound());
		mvc.perform(get("/cliente/vehiculos/abc/hoja-de-vida").session(Sesiones.como(yo.getUsuario()))).andExpect(status().isNotFound());
	}

	@Test
	void rutasYPermisosDeLaRecepcionista() throws Exception {
		Vehiculo v = fx.vehiculo(fx.cliente());
		mvc.perform(get("/recepcion/vehiculos/" + v.getId() + "/hoja-de-vida").session(Sesiones.como(RolNombre.RECEPCIONISTA))).andExpect(status().isOk());
		mvc.perform(get("/recepcion/vehiculos/9999999/hoja-de-vida").session(Sesiones.como(RolNombre.RECEPCIONISTA))).andExpect(status().isNotFound());
		mvc.perform(get("/recepcion/vehiculos/abc/hoja-de-vida").session(Sesiones.como(RolNombre.RECEPCIONISTA))).andExpect(status().isNotFound());
		mvc.perform(get("/recepcion/vehiculos/" + v.getId() + "/hoja-de-vida").session(Sesiones.como(RolNombre.MECANICO))).andExpect(status().isForbidden());
		mvc.perform(get("/recepcion/vehiculos/" + v.getId() + "/hoja-de-vida").session(Sesiones.como(RolNombre.CLIENTE))).andExpect(status().isForbidden());
		mvc.perform(get("/cliente/vehiculos/" + v.getId() + "/hoja-de-vida").session(Sesiones.como(RolNombre.RECEPCIONISTA))).andExpect(status().isForbidden());
	}

	@Test
	void vehiculoSinOrdenesMuestraMensaje() throws Exception {
		Cliente c = fx.cliente();
		Vehiculo v = fx.vehiculo(c);
		String body = Sesiones.cuerpo(mvc.perform(get("/cliente/vehiculos/" + v.getId() + "/hoja-de-vida").session(Sesiones.como(c.getUsuario())))
				.andExpect(status().isOk()).andReturn());
		assertThat(body).contains("no tiene órdenes");
	}

	@Test
	void losEnlacesExisten() throws Exception {
		Cliente c = fx.cliente();
		Vehiculo sinOrdenes = fx.vehiculo(c);
		Usuario cliente = c.getUsuario();
		String lista = Sesiones.cuerpo(mvc.perform(get("/cliente/mis-ordenes").session(Sesiones.como(cliente))).andExpect(status().isOk()).andReturn());
		assertThat(lista).contains("Mis vehículos").contains(sinOrdenes.getPlaca()).contains("/cliente/vehiculos/" + sinOrdenes.getId() + "/hoja-de-vida");
		String detalle = Sesiones.cuerpo(mvc.perform(get("/recepcion/clientes/" + c.getId()).session(Sesiones.como(RolNombre.RECEPCIONISTA))).andExpect(status().isOk()).andReturn());
		assertThat(detalle).contains("/recepcion/vehiculos/" + sinOrdenes.getId() + "/hoja-de-vida");
	}
}
