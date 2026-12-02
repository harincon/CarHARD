package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.UsuarioRepository;
import co.edu.uts.carhard.security.PasswordHasher;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminUsuarioTest {

	@Autowired MockMvc mvc;
	@Autowired UsuarioRepository usuarios;
	@Autowired Fixtures fx;

	private MockHttpSession admin() {
		return Sesiones.como(usuarios.findByNombreUsuario("admin").orElseThrow());
	}

	private MockHttpServletRequestBuilder crear(String nombreCompleto, String nombreUsuario, String rol, String password) {
		return post("/admin/usuarios").session(admin()).param("nombreCompleto", nombreCompleto)
				.param("nombreUsuario", nombreUsuario).param("rol", rol).param("password", password);
	}

	@Test
	void crearMecanicoValidoSePersisteConClaveEnHash() throws Exception {
		mvc.perform(crear("Pedro Pérez", "pedro.perez", "MECANICO", "Clave12345"))
				.andExpect(redirectedUrl("/admin/usuarios"));
		Usuario u = usuarios.findByNombreUsuario("pedro.perez").orElseThrow();
		assertThat(u.getNombreCompleto()).isEqualTo("Pedro Pérez");
		assertThat(u.getRol().getNombreRol()).isEqualTo("MECANICO");
		assertThat(u.getPasswordHash()).isNotEqualTo("Clave12345");
		assertThat(PasswordHasher.matches("Clave12345", u.getPasswordHash())).isTrue();
		assertThat(u.isDebeCambiarClave()).isTrue();
		assertThat(u.isActivo()).isTrue();
	}

	@Test
	void nombreUsuarioDuplicadoMuestraErrorEnElCampo() throws Exception {
		mvc.perform(crear("Pedro Pérez", "pedro.perez", "MECANICO", "Clave12345")).andExpect(redirectedUrl("/admin/usuarios"));
		long antes = usuarios.count();
		mvc.perform(crear("Otro Pedro", "  PEDRO.PEREZ ", "JEFE_TALLER", "Clave12345"))
				.andExpect(status().isOk()).andExpect(view().name("admin/usuarios/form"))
				.andExpect(model().attributeHasFieldErrors("form", "nombreUsuario"));
		assertThat(usuarios.count()).isEqualTo(antes);
	}

	@Test
	void rolClienteOAdminEnElFormularioSeRechaza() throws Exception {
		long antes = usuarios.count();
		for (String rol : new String[] { "CLIENTE", "ADMIN" }) {
			mvc.perform(crear("Intruso", "intruso." + rol.toLowerCase(), rol, "Clave12345"))
					.andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "rol"));
		}
		assertThat(usuarios.count()).isEqualTo(antes);
	}

	@Test
	void claveObligatoriaYMinimoOchoCaracteres() throws Exception {
		mvc.perform(crear("Sin Clave", "sin.clave", "MECANICO", ""))
				.andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "password"));
		mvc.perform(post("/admin/usuarios").session(admin()).param("nombreCompleto", "Sin Param").param("nombreUsuario", "sin.param").param("rol", "MECANICO"))
				.andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "password"));
		assertThat(usuarios.existsByNombreUsuario("sin.clave")).isFalse();
		assertThat(usuarios.existsByNombreUsuario("sin.param")).isFalse();
	}

	@Test
	void nombreCompletoDe200CaracteresDaErrorDeCampo() throws Exception {
		mvc.perform(crear("A".repeat(200), "largo.nombre", "MECANICO", "Clave12345"))
				.andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "nombreCompleto"));
		assertThat(usuarios.existsByNombreUsuario("largo.nombre")).isFalse();
	}

	@Test
	void soloEspaciosEnElNombreDaError() throws Exception {
		mvc.perform(crear("     ", "solo.espacios", "MECANICO", "Clave12345"))
				.andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "nombreCompleto"));
		assertThat(usuarios.existsByNombreUsuario("solo.espacios")).isFalse();
	}

	@Test
	void listaMuestraInternosYNoClientes() throws Exception {
		MvcResult r = mvc.perform(get("/admin/usuarios").session(admin())).andExpect(status().isOk()).andReturn();
		assertThat(Sesiones.cuerpo(r)).contains("mecanico").doesNotContain("cliente.demo");
	}

	@Test
	void editarCambiaNombreYRol() throws Exception {
		Usuario u = fx.usuario(RolNombre.MECANICO);
		mvc.perform(post("/admin/usuarios/" + u.getId()).session(admin()).param("nombreCompleto", "Nombre Nuevo")
				.param("nombreUsuario", u.getNombreUsuario()).param("rol", "JEFE_TALLER"))
				.andExpect(redirectedUrl("/admin/usuarios"));
		Usuario recargado = usuarios.findById(u.getId()).orElseThrow();
		assertThat(recargado.getNombreCompleto()).isEqualTo("Nombre Nuevo");
		assertThat(recargado.getRol().getNombreRol()).isEqualTo("JEFE_TALLER");
		assertThat(recargado.getPasswordHash()).isEqualTo("hash");
	}

	@Test
	void inactivarImpideIniciarSesionYReactivarLoPermite() throws Exception {
		Usuario u = fx.usuario(RolNombre.MECANICO);
		u.setPasswordHash(PasswordHasher.hash("Clave12345"));
		usuarios.saveAndFlush(u);

		mvc.perform(post("/admin/usuarios/" + u.getId() + "/inactivar").session(admin())).andExpect(redirectedUrl("/admin/usuarios"));
		assertThat(usuarios.findById(u.getId()).orElseThrow().isActivo()).isFalse();
		mvc.perform(post("/login").param("nombreUsuario", u.getNombreUsuario()).param("password", "Clave12345"))
				.andExpect(status().isOk()).andExpect(view().name("login"));

		mvc.perform(post("/admin/usuarios/" + u.getId() + "/activar").session(admin())).andExpect(redirectedUrl("/admin/usuarios"));
		mvc.perform(post("/login").param("nombreUsuario", u.getNombreUsuario()).param("password", "Clave12345"))
				.andExpect(redirectedUrl("/inicio"));
	}

	@Test
	void adminNoPuedeInactivarseASiMismo() throws Exception {
		Usuario yo = usuarios.findByNombreUsuario("admin").orElseThrow();
		mvc.perform(post("/admin/usuarios/" + yo.getId() + "/inactivar").session(admin()))
				.andExpect(redirectedUrl("/admin/usuarios")).andExpect(flash().attributeExists("error"));
		assertThat(usuarios.findById(yo.getId()).orElseThrow().isActivo()).isTrue();
	}

	@Test
	void idInexistenteOCorrompidoDa404() throws Exception {
		mvc.perform(get("/admin/usuarios/9999999/editar").session(admin())).andExpect(status().isNotFound());
		mvc.perform(get("/admin/usuarios/abc/editar").session(admin())).andExpect(status().isNotFound());
		mvc.perform(post("/admin/usuarios/9999999/inactivar").session(admin())).andExpect(status().isNotFound());
	}

	@Test
	void formulariosDeNuevoYEditarSeRenderizan() throws Exception {
		Usuario u = fx.usuario(RolNombre.RECEPCIONISTA);
		MvcResult nuevo = mvc.perform(get("/admin/usuarios/nuevo").session(admin())).andExpect(status().isOk()).andReturn();
		assertThat(Sesiones.cuerpo(nuevo)).contains("Clave inicial");
		MvcResult edit = mvc.perform(get("/admin/usuarios/" + u.getId() + "/editar").session(admin())).andExpect(status().isOk()).andReturn();
		assertThat(Sesiones.cuerpo(edit)).contains(u.getNombreUsuario()).doesNotContain("Clave inicial");
	}

	@Test
	void clientesYAdministradoresNoSeEditanDesdeEstaPantalla() throws Exception {
		Usuario cliente = usuarios.findByNombreUsuario("cliente.demo").orElseThrow();
		Usuario adminUsuario = usuarios.findByNombreUsuario("admin").orElseThrow();
		mvc.perform(get("/admin/usuarios/" + cliente.getId() + "/editar").session(admin())).andExpect(status().isNotFound());
		mvc.perform(post("/admin/usuarios/" + cliente.getId() + "/inactivar").session(admin())).andExpect(status().isNotFound());
		mvc.perform(get("/admin/usuarios/" + adminUsuario.getId() + "/editar").session(admin())).andExpect(status().isNotFound());
	}

	@Test
	void noSeInactivaNiSeCambiaElRolDeUnMecanicoConOrdenesActivas() throws Exception {
		Usuario mecanico = fx.usuario(RolNombre.MECANICO);
		fx.ordenAsignada(mecanico, co.edu.uts.carhard.model.EstadoOrden.EN_DIAGNOSTICO);

		mvc.perform(post("/admin/usuarios/" + mecanico.getId() + "/inactivar").session(admin()))
				.andExpect(redirectedUrl("/admin/usuarios")).andExpect(flash().attributeExists("error"));
		assertThat(usuarios.findById(mecanico.getId()).orElseThrow().isActivo()).isTrue();

		mvc.perform(post("/admin/usuarios/" + mecanico.getId()).session(admin()).param("nombreCompleto", mecanico.getNombreCompleto()).param("nombreUsuario", mecanico.getNombreUsuario())
				.param("rol", "RECEPCIONISTA")).andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "rol"));
		assertThat(usuarios.findById(mecanico.getId()).orElseThrow().getRol().getNombreRol()).isEqualTo("MECANICO");
	}

	@Test
	void unMecanicoSinOrdenesActivasSiSePuedeInactivarYSuOrdenEntregadaNoCuenta() throws Exception {
		Usuario libre = fx.usuario(RolNombre.MECANICO);
		mvc.perform(post("/admin/usuarios/" + libre.getId() + "/inactivar").session(admin())).andExpect(flash().attributeExists("ok"));
		assertThat(usuarios.findById(libre.getId()).orElseThrow().isActivo()).isFalse();

		Usuario conEntregada = fx.usuario(RolNombre.MECANICO);
		fx.ordenAsignada(conEntregada, co.edu.uts.carhard.model.EstadoOrden.ENTREGADO);
		mvc.perform(post("/admin/usuarios/" + conEntregada.getId() + "/inactivar").session(admin())).andExpect(flash().attributeExists("ok"));
		assertThat(usuarios.findById(conEntregada.getId()).orElseThrow().isActivo()).isFalse();
	}
}
