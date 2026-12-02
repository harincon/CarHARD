package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;

/** HU-10: el mecánico ve solo las órdenes asignadas a él (consulta JPQL parametrizada). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MecanicoOrdenesTest {

	@Autowired MockMvc mvc;
	@Autowired OrdenTrabajoRepository ordenes;
	@Autowired Fixtures fx;

	private OrdenTrabajo asignada(Usuario mecanico) {
		OrdenTrabajo o = fx.orden(fx.vehiculo(fx.cliente()), fx.usuario(RolNombre.RECEPCIONISTA), EstadoOrden.EN_DIAGNOSTICO,
				"OT-TEST-" + Fixtures.siguiente());
		o.setMecanico(mecanico);
		return ordenes.saveAndFlush(o);
	}

	@Test
	void mecanicoVeSoloSusOrdenes() throws Exception {
		Usuario m1 = fx.usuario(RolNombre.MECANICO);
		Usuario m2 = fx.usuario(RolNombre.MECANICO);
		OrdenTrabajo a = asignada(m1);
		OrdenTrabajo b = asignada(m1);
		OrdenTrabajo c = asignada(m2);
		MvcResult r = mvc.perform(get("/mecanico/ordenes").session(Sesiones.como(m1))).andExpect(status().isOk()).andReturn();
		assertThat(Sesiones.cuerpo(r)).contains(a.getNumeroOrden()).contains(b.getNumeroOrden()).doesNotContain(c.getNumeroOrden())
				.contains("En diagnóstico");
	}

	@Test
	void ordenDeOtroMecanicoDa403YLaPropiaSeVe() throws Exception {
		Usuario m1 = fx.usuario(RolNombre.MECANICO);
		Usuario m2 = fx.usuario(RolNombre.MECANICO);
		OrdenTrabajo propia = asignada(m1);
		OrdenTrabajo ajena = asignada(m2);
		mvc.perform(get("/mecanico/ordenes/" + ajena.getId()).session(Sesiones.como(m1))).andExpect(status().isForbidden());
		MvcResult r = mvc.perform(get("/mecanico/ordenes/" + propia.getId()).session(Sesiones.como(m1))).andExpect(status().isOk()).andReturn();
		assertThat(Sesiones.cuerpo(r)).contains(propia.getNumeroOrden()).contains(propia.getMotivoIngreso());
		mvc.perform(get("/mecanico/ordenes/9999999").session(Sesiones.como(m1))).andExpect(status().isNotFound());
	}

	@Test
	void menuDelMecanicoTieneMisOrdenes() throws Exception {
		MvcResult r = mvc.perform(get("/inicio").session(Sesiones.como(RolNombre.MECANICO))).andExpect(status().isOk()).andReturn();
		assertThat(Sesiones.cuerpo(r)).contains("/mecanico/ordenes").doesNotContain("estarán disponibles");
	}

	@Test
	void otrosRolesNoEntran() throws Exception {
		mvc.perform(get("/mecanico/ordenes").session(Sesiones.como(RolNombre.RECEPCIONISTA))).andExpect(status().isForbidden());
		mvc.perform(get("/mecanico/ordenes").session(Sesiones.como(RolNombre.CLIENTE))).andExpect(status().isForbidden());
	}
}
