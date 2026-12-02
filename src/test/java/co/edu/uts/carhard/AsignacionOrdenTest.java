package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.HistorialEstado;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.HistorialEstadoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;
import co.edu.uts.carhard.repository.UsuarioRepository;

/** HU-09: la Recepcionista asigna una orden RECIBIDA a un mecánico activo. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AsignacionOrdenTest {

	@Autowired MockMvc mvc;
	@Autowired OrdenTrabajoRepository ordenes;
	@Autowired HistorialEstadoRepository historial;
	@Autowired UsuarioRepository usuarios;
	@Autowired Fixtures fx;

	private Usuario recep;
	private Usuario mecanico;

	@BeforeEach
	void datos() {
		recep = fx.usuario(RolNombre.RECEPCIONISTA);
		mecanico = usuarios.findByNombreUsuario("mecanico").orElseThrow();
	}

	private MockHttpSession sesion() {
		return Sesiones.como(recep);
	}

	private OrdenTrabajo orden(EstadoOrden estado) {
		return fx.orden(fx.vehiculo(fx.cliente()), recep, estado, "OT-TEST-" + Fixtures.siguiente());
	}

	@Test
	void asignarOrdenRecibidaPasaAEnDiagnostico() throws Exception {
		OrdenTrabajo o = orden(EstadoOrden.RECIBIDO);
		mvc.perform(post("/recepcion/ordenes/" + o.getId() + "/asignar").session(sesion()).param("idMecanico", String.valueOf(mecanico.getId())))
				.andExpect(redirectedUrl("/recepcion/ordenes/" + o.getId())).andExpect(flash().attributeExists("ok"));
		OrdenTrabajo r = ordenes.findById(o.getId()).orElseThrow();
		assertThat(r.getEstado()).isEqualTo(EstadoOrden.EN_DIAGNOSTICO);
		assertThat(r.getMecanico().getId()).isEqualTo(mecanico.getId());
		List<HistorialEstado> h = historial.findByOrdenIdOrderByFechaHoraAscIdAsc(o.getId());
		assertThat(h).hasSize(1);
		assertThat(h.get(0).getEstadoAnterior()).isEqualTo(EstadoOrden.RECIBIDO);
		assertThat(h.get(0).getEstadoNuevo()).isEqualTo(EstadoOrden.EN_DIAGNOSTICO);
		assertThat(h.get(0).getUsuario().getId()).isEqualTo(recep.getId());
	}

	@Test
	void noSePuedeAsignarUnaOrdenQueNoEstaRecibida() throws Exception {
		OrdenTrabajo o = orden(EstadoOrden.EN_DIAGNOSTICO);
		mvc.perform(post("/recepcion/ordenes/" + o.getId() + "/asignar").session(sesion()).param("idMecanico", String.valueOf(mecanico.getId())))
				.andExpect(redirectedUrl("/recepcion/ordenes/" + o.getId())).andExpect(flash().attributeExists("error"));
		assertThat(ordenes.findById(o.getId()).orElseThrow().getMecanico()).isNull();
		assertThat(historial.findByOrdenIdOrderByFechaHoraAscIdAsc(o.getId())).isEmpty();
	}

	@Test
	void mecanicoInvalidoSeRechaza() throws Exception {
		OrdenTrabajo o = orden(EstadoOrden.RECIBIDO);
		Usuario cliente = fx.usuario(RolNombre.CLIENTE);
		Usuario inactivo = fx.usuario(RolNombre.MECANICO);
		inactivo.setActivo(false);
		usuarios.saveAndFlush(inactivo);
		for (String id : new String[] { String.valueOf(cliente.getId()), String.valueOf(inactivo.getId()), "9999999", "", "abc" }) {
			mvc.perform(post("/recepcion/ordenes/" + o.getId() + "/asignar").session(sesion()).param("idMecanico", id))
					.andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("asignar", "idMecanico"));
		}
		OrdenTrabajo r = ordenes.findById(o.getId()).orElseThrow();
		assertThat(r.getEstado()).isEqualTo(EstadoOrden.RECIBIDO);
		assertThat(r.getMecanico()).isNull();
	}

	@Test
	void elDetalleMuestraElSelectorSoloConMecanicosActivos() throws Exception {
		OrdenTrabajo o = orden(EstadoOrden.RECIBIDO);
		Usuario inactivo = fx.usuario(RolNombre.MECANICO);
		inactivo.setActivo(false);
		inactivo.setNombreCompleto("Mecanico Retirado");
		usuarios.saveAndFlush(inactivo);
		MvcResult r = mvc.perform(get("/recepcion/ordenes/" + o.getId()).session(sesion())).andExpect(status().isOk()).andReturn();
		assertThat(Sesiones.cuerpo(r)).contains("/recepcion/ordenes/" + o.getId() + "/asignar")
				.contains("Mecanico de prueba").doesNotContain("Mecanico Retirado");
	}

	@Test
	void ordenInexistenteDa404() throws Exception {
		mvc.perform(post("/recepcion/ordenes/9999999/asignar").session(sesion()).param("idMecanico", String.valueOf(mecanico.getId())))
				.andExpect(status().isNotFound());
	}
}
