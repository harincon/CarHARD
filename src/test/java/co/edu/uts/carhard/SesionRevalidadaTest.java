package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.Environment;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.RolRepository;
import co.edu.uts.carhard.repository.UsuarioRepository;
import co.edu.uts.carhard.security.SesionUsuario;

/** La sesion se revalida contra la BD en cada peticion: inactivar o cambiar el rol tiene efecto inmediato. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SesionRevalidadaTest {

	@Autowired MockMvc mvc;
	@Autowired UsuarioRepository usuarios;
	@Autowired RolRepository roles;
	@Autowired Environment env;
	@Autowired Fixtures fx;

	@Test
	void sesionDeUnUsuarioInactivadoSeInvalidaEnLaSiguientePeticion() throws Exception {
		Usuario u = fx.usuario(RolNombre.MECANICO);
		MockHttpSession sesion = Sesiones.como(u);
		mvc.perform(get("/inicio").session(sesion)).andExpect(status().isOk());

		u.setActivo(false);
		usuarios.saveAndFlush(u);

		mvc.perform(get("/inicio").session(sesion)).andExpect(redirectedUrl("/login"));
		assertThat(sesion.isInvalid()).isTrue();
	}

	@Test
	void sesionDeUnUsuarioEliminadoOInexistenteSeInvalida() throws Exception {
		MockHttpSession sesion = Sesiones.como(987654321L, RolNombre.ADMIN, false);
		mvc.perform(get("/inicio").session(sesion)).andExpect(redirectedUrl("/login"));
		assertThat(sesion.isInvalid()).isTrue();
	}

	@Test
	void elCambioDeRolSeAplicaDeInmediato() throws Exception {
		Usuario u = fx.usuario(RolNombre.RECEPCIONISTA);
		MockHttpSession sesion = Sesiones.como(u);
		mvc.perform(get("/recepcion/clientes").session(sesion)).andExpect(status().isOk());

		u.setRol(roles.findByNombreRol("MECANICO").orElseThrow());
		usuarios.saveAndFlush(u);

		mvc.perform(get("/recepcion/clientes").session(sesion)).andExpect(status().isForbidden());
		assertThat(((SesionUsuario) sesion.getAttribute(SesionUsuario.ATTR)).rol()).isEqualTo(RolNombre.MECANICO);
	}

	@Test
	void unaClaveRestablecidaObligaACambiarlaEnLaSesionYaAbierta() throws Exception {
		Usuario u = fx.usuario(RolNombre.CLIENTE);
		MockHttpSession sesion = Sesiones.como(u);
		mvc.perform(get("/inicio").session(sesion)).andExpect(status().isOk());

		u.setDebeCambiarClave(true);
		usuarios.saveAndFlush(u);

		mvc.perform(get("/inicio").session(sesion)).andExpect(redirectedUrl("/cambiar-clave"));
	}

	@Test
	void laCookieDeSesionNoSeEnviaEnPeticionesEntreSitios() {
		assertThat(env.getProperty("server.servlet.session.cookie.same-site")).isEqualToIgnoringCase("strict");
		assertThat(env.getProperty("server.servlet.session.cookie.http-only", "true")).isEqualTo("true");
	}
}
