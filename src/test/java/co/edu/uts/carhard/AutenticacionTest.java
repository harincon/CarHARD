package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.UsuarioRepository;
import co.edu.uts.carhard.security.PasswordHasher;
import co.edu.uts.carhard.security.SesionUsuario;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AutenticacionTest {

	private static final String CLAVE = "CarHARD2026*";

	@Autowired MockMvc mvc;
	@Autowired UsuarioRepository usuarios;
	@Autowired Fixtures fx;

	private Usuario usuarioConClave(RolNombre rol, boolean activo, boolean debeCambiar) {
		Usuario u = fx.usuario(rol);
		u.setPasswordHash(PasswordHasher.hash(CLAVE));
		u.setActivo(activo);
		u.setDebeCambiarClave(debeCambiar);
		return usuarios.saveAndFlush(u);
	}

	@Test
	void loginValidoGuardaRolEnSesionYRedirigeAInicio() throws Exception {
		MvcResult r = mvc.perform(post("/login").param("nombreUsuario", "mecanico").param("password", CLAVE))
				.andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/inicio")).andReturn();
		SesionUsuario s = (SesionUsuario) r.getRequest().getSession().getAttribute(SesionUsuario.ATTR);
		assertThat(s.rol()).isEqualTo(RolNombre.MECANICO);
		assertThat(s.debeCambiarClave()).isFalse();
	}

	@Test
	void loginNormalizaMayusculasYEspaciosDelUsuario() throws Exception {
		mvc.perform(post("/login").param("nombreUsuario", "  Admin ").param("password", CLAVE))
				.andExpect(redirectedUrl("/inicio"));
	}

	@Test
	void mecanicoVeSoloSuMenu() throws Exception {
		MvcResult r = mvc.perform(get("/inicio").session(Sesiones.como(RolNombre.MECANICO)))
				.andExpect(status().isOk()).andReturn();
		String body = Sesiones.cuerpo(r);
		assertThat(body).doesNotContain("/admin/usuarios").doesNotContain("/recepcion/clientes");
	}

	@Test
	void adminVeMenuDeAdmin() throws Exception {
		MvcResult r = mvc.perform(get("/inicio").session(Sesiones.como(RolNombre.ADMIN)))
				.andExpect(status().isOk()).andReturn();
		assertThat(Sesiones.cuerpo(r)).contains("/admin/usuarios", "/admin/servicios", "/admin/repuestos");
	}

	@Test
	void recepcionistaVeSuMenu() throws Exception {
		MvcResult r = mvc.perform(get("/inicio").session(Sesiones.como(RolNombre.RECEPCIONISTA)))
				.andExpect(status().isOk()).andReturn();
		assertThat(Sesiones.cuerpo(r)).contains("/recepcion/clientes", "/recepcion/ordenes")
				.doesNotContain("/admin/usuarios");
	}

	@Test
	void clienteNoPuedeAbrirAdminUsuarios() throws Exception {
		mvc.perform(get("/admin/usuarios").session(Sesiones.como(RolNombre.CLIENTE))).andExpect(status().isForbidden());
	}

	@Test
	void sinSesionRedirigeALogin() throws Exception {
		mvc.perform(get("/inicio")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
		mvc.perform(get("/admin/usuarios")).andExpect(redirectedUrl("/login"));
	}

	@Test
	void loginInvalidoMuestraErrorSinRevelarCual() throws Exception {
		MvcResult malaClave = mvc.perform(post("/login").param("nombreUsuario", "admin").param("password", "mala"))
				.andExpect(status().isOk()).andExpect(view().name("login")).andReturn();
		MvcResult noExiste = mvc.perform(post("/login").param("nombreUsuario", "fantasma").param("password", "mala"))
				.andExpect(status().isOk()).andExpect(view().name("login")).andReturn();
		assertThat(Sesiones.cuerpo(malaClave)).contains("Credenciales inválidas");
		assertThat(Sesiones.cuerpo(noExiste)).contains("Credenciales inválidas");
		assertThat(malaClave.getRequest().getSession(false)).satisfiesAnyOf(
				s -> assertThat(s).isNull(), s -> assertThat(s.getAttribute(SesionUsuario.ATTR)).isNull());
	}

	@Test
	void usuarioInexistenteCuestaLoMismoQueUnaClaveMala() throws Exception {
		// Se toma el minimo de varias mediciones en ambos lados para que el ruido del equipo no afecte.
		String hash = PasswordHasher.hash("x");
		long costoDeUnHash = Long.MAX_VALUE;
		for (int i = 0; i < 4; i++) {
			long t = System.nanoTime();
			PasswordHasher.matches("x", hash);
			costoDeUnHash = Math.min(costoDeUnHash, System.nanoTime() - t);
		}
		long usuarioInexistente = Long.MAX_VALUE;
		for (int i = 0; i < 4; i++) {
			long t = System.nanoTime();
			mvc.perform(post("/login").param("nombreUsuario", "fantasma").param("password", "mala"));
			usuarioInexistente = Math.min(usuarioInexistente, System.nanoTime() - t);
		}

		assertThat(usuarioInexistente).as("el login de un usuario inexistente debe pagar el costo de un hash")
				.isGreaterThan(costoDeUnHash / 2);
	}

	@Test
	void usuarioInactivoNoPuedeIniciarSesion() throws Exception {
		Usuario u = usuarioConClave(RolNombre.MECANICO, false, false);
		MvcResult r = mvc.perform(post("/login").param("nombreUsuario", u.getNombreUsuario()).param("password", CLAVE))
				.andExpect(status().isOk()).andExpect(view().name("login")).andReturn();
		assertThat(Sesiones.cuerpo(r)).contains("Credenciales inválidas");
	}

	@Test
	void logoutInvalidaLaSesion() throws Exception {
		MockHttpSession sesion = Sesiones.como(RolNombre.ADMIN);
		mvc.perform(post("/logout").session(sesion)).andExpect(redirectedUrl("/login"));
		assertThat(sesion.isInvalid()).isTrue();
	}

	@Test
	void claveTemporalObligaCambiarClave() throws Exception {
		MockHttpSession sesion = Sesiones.como(usuarioConClave(RolNombre.CLIENTE, true, true));
		mvc.perform(get("/inicio").session(sesion)).andExpect(redirectedUrl("/cambiar-clave"));
		mvc.perform(get("/cambiar-clave").session(sesion)).andExpect(status().isOk());
	}

	@Test
	void cambiarClaveExitoso() throws Exception {
		Usuario u = usuarioConClave(RolNombre.CLIENTE, true, true);
		MockHttpSession sesion = Sesiones.como(u);
		mvc.perform(post("/cambiar-clave").session(sesion).param("claveNueva", "NuevaClave2026").param("confirmacion", "NuevaClave2026"))
				.andExpect(redirectedUrl("/inicio"));
		Usuario recargado = usuarios.findById(u.getId()).orElseThrow();
		assertThat(recargado.isDebeCambiarClave()).isFalse();
		assertThat(PasswordHasher.matches("NuevaClave2026", recargado.getPasswordHash())).isTrue();
		assertThat(((SesionUsuario) sesion.getAttribute(SesionUsuario.ATTR)).debeCambiarClave()).isFalse();
	}

	@Test
	void cambiarClaveRechazaCortaIgualOQueNoCoincide() throws Exception {
		Usuario u = usuarioConClave(RolNombre.CLIENTE, true, true);
		String hashAntes = u.getPasswordHash();
		MockHttpSession sesion = Sesiones.como(u);
		mvc.perform(post("/cambiar-clave").session(sesion).param("claveNueva", "corta").param("confirmacion", "corta"))
				.andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "claveNueva"));
		mvc.perform(post("/cambiar-clave").session(sesion).param("claveNueva", CLAVE).param("confirmacion", CLAVE))
				.andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "claveNueva"));
		mvc.perform(post("/cambiar-clave").session(sesion).param("claveNueva", "OtraClave2026").param("confirmacion", "Distinta2026"))
				.andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "confirmacion"));
		assertThat(usuarios.findById(u.getId()).orElseThrow().getPasswordHash()).isEqualTo(hashAntes);
	}

	@Test
	void rutaInexistenteDa404() throws Exception {
		mvc.perform(get("/no-existe").session(Sesiones.como(RolNombre.ADMIN))).andExpect(status().isNotFound());
	}
}
