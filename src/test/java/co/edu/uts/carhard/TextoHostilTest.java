package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;

/**
 * Caracteres que PostgreSQL no admite (NUL) o que no se ven (ancho cero, espacio duro): se limpian al
 * recibirlos, de modo que nunca llegan a la base ni dejan campos "vacíos" que parecen llenos.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TextoHostilTest {

	@Autowired MockMvc mvc;
	@Autowired OrdenTrabajoRepository ordenes;
	@Autowired Fixtures fx;

	@Test
	void elByteNulNoRompeElLoginNiLaBusqueda() throws Exception {
		mvc.perform(post("/login").param("nombreUsuario", "ad\u0000min").param("password", "x")).andExpect(status().isOk());
		for (String lista : new String[] { "/recepcion/ordenes", "/jefe/ordenes", "/admin/ordenes" }) {
			RolNombre rol = lista.startsWith("/jefe") ? RolNombre.JEFE_TALLER : lista.startsWith("/admin") ? RolNombre.ADMIN : RolNombre.RECEPCIONISTA;
			mvc.perform(get(lista).param("q", "\u0000").session(Sesiones.como(rol))).andExpect(status().isOk());
			mvc.perform(get(lista).param("q", "x\u0000y").session(Sesiones.como(rol))).andExpect(status().isOk());
		}
	}

	@Test
	void elByteNulSeQuitaDeLasNotasYNoDa500() throws Exception {
		Usuario mecanico = fx.usuario(RolNombre.MECANICO);
		OrdenTrabajo o = fx.ordenAsignada(mecanico, EstadoOrden.EN_REPARACION);
		mvc.perform(post("/mecanico/ordenes/" + o.getId() + "/avance").session(Sesiones.como(mecanico)).param("nota", "Cambio\u0000 de aceite"))
				.andExpect(status().is3xxRedirection());
		assertThat(ordenes.findById(o.getId()).orElseThrow().getNotasAvance()).contains("Cambio de aceite").doesNotContain("\u0000");
	}

	@Test
	void elByteNulEnUnFormularioDeCatalogoSeLimpia() throws Exception {
		mvc.perform(post("/admin/servicios").session(Sesiones.como(RolNombre.ADMIN)).param("nombre", "Servicio\u0000 limpio " + Fixtures.siguiente())
				.param("precioBase", "100")).andExpect(status().is3xxRedirection());
	}

	@Test
	void unNombreSoloDeCaracteresInvisiblesSeRechaza() throws Exception {
		for (String invisible : new String[] { "​​", " 　", "​  ", "⁠" }) {
			mvc.perform(post("/recepcion/clientes").session(Sesiones.como(RolNombre.RECEPCIONISTA)).param("documento", "QA" + Fixtures.siguiente())
					.param("nombres", invisible)).andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "nombres"));
		}
	}

	@Test
	void laBusquedaIgnoraElEspacioDuroAlInicio() throws Exception {
		OrdenTrabajo o = fx.ordenAsignada(fx.usuario(RolNombre.MECANICO), EstadoOrden.EN_DIAGNOSTICO);
		String cuerpo = Sesiones.cuerpo(mvc.perform(get("/recepcion/ordenes").param("q", " " + o.getVehiculo().getPlaca() + "​")
				.session(Sesiones.como(RolNombre.RECEPCIONISTA))).andExpect(status().isOk()).andReturn());
		assertThat(cuerpo).contains(o.getNumeroOrden());
	}

	@Test
	void losAcentosYLaEnieSeConservan() throws Exception {
		Usuario mecanico = fx.usuario(RolNombre.MECANICO);
		OrdenTrabajo o = fx.ordenAsignada(mecanico, EstadoOrden.EN_REPARACION);
		mvc.perform(post("/mecanico/ordenes/" + o.getId() + "/avance").session(Sesiones.como(mecanico)).param("nota", "Revisión del año: ñandú y niño"));
		assertThat(ordenes.findById(o.getId()).orElseThrow().getNotasAvance()).contains("Revisión del año: ñandú y niño");
	}
}
