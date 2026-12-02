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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.Cliente;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.ClienteRepository;
import co.edu.uts.carhard.repository.UsuarioRepository;
import co.edu.uts.carhard.security.PasswordHasher;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RecepcionClienteTest {

	@Autowired MockMvc mvc;
	@Autowired ClienteRepository clientes;
	@Autowired UsuarioRepository usuarios;
	@Autowired Fixtures fx;

	private MockHttpSession recepcionista() {
		return Sesiones.como(RolNombre.RECEPCIONISTA);
	}

	private MockHttpServletRequestBuilder registrar(String documento, String nombres) {
		return post("/recepcion/clientes").session(recepcionista()).param("documento", documento).param("nombres", nombres)
				.param("telefono", "3001112233").param("direccion", "Calle 1");
	}

	private MvcResult registrarOk(String documento) throws Exception {
		return mvc.perform(registrar(documento, "Ana Gómez")).andExpect(status().is3xxRedirection()).andReturn();
	}

	@Test
	void registrarClienteCreaClienteYUsuarioClienteConClaveTemporal() throws Exception {
		MvcResult r = registrarOk("ABC12345");
		String clave = (String) r.getFlashMap().get("claveTemporal");
		assertThat(clave).matches("[A-Za-z0-9]{10}");
		assertThat(r.getFlashMap().get("usuarioNuevo")).isEqualTo("abc12345");

		Cliente c = clientes.findAll().stream().filter(x -> x.getDocumento().equals("ABC12345")).findFirst().orElseThrow();
		assertThat(r.getResponse().getRedirectedUrl()).isEqualTo("/recepcion/clientes/" + c.getId());
		Usuario u = c.getUsuario();
		assertThat(u.getNombreUsuario()).isEqualTo("abc12345");
		assertThat(u.getRol().getNombreRol()).isEqualTo("CLIENTE");
		assertThat(u.getPasswordHash()).isNotEqualTo(clave);
		assertThat(PasswordHasher.matches(clave, u.getPasswordHash())).isTrue();
		assertThat(u.isDebeCambiarClave()).isTrue();
		assertThat(u.isActivo()).isTrue();
	}

	@Test
	void claveTemporalSoloSeMuestraConElFlashYNoDespues() throws Exception {
		MvcResult r = registrarOk("ABC12345");
		String clave = (String) r.getFlashMap().get("claveTemporal");
		String url = r.getResponse().getRedirectedUrl();
		MvcResult conFlash = mvc.perform(get(url).session(recepcionista()).flashAttr("claveTemporal", clave).flashAttr("usuarioNuevo", "abc12345"))
				.andExpect(status().isOk()).andReturn();
		assertThat(Sesiones.cuerpo(conFlash)).contains(clave);
		MvcResult sinFlash = mvc.perform(get(url).session(recepcionista())).andExpect(status().isOk()).andReturn();
		assertThat(Sesiones.cuerpo(sinFlash)).doesNotContain(clave).contains("Ana Gómez");
	}

	@Test
	void documentoRepetidoBloqueaElRegistro() throws Exception {
		registrarOk("ABC12345");
		long usuariosAntes = usuarios.count();
		long clientesAntes = clientes.count();
		mvc.perform(registrar("ABC12345", "Otra Persona")).andExpect(status().isOk()).andExpect(view().name("recepcion/clientes/form"))
				.andExpect(model().attributeHasFieldErrors("form", "documento"));
		assertThat(usuarios.count()).isEqualTo(usuariosAntes);
		assertThat(clientes.count()).isEqualTo(clientesAntes);
	}

	@Test
	void documentoConEspaciosYMinusculasSeNormalizaYCuentaComoRepetido() throws Exception {
		registrarOk("ABC12345");
		mvc.perform(registrar("  abc12345 ", "Otra Persona")).andExpect(status().isOk())
				.andExpect(model().attributeHasFieldErrors("form", "documento"));
		MvcResult r = registrarOk("  xyz98765 ");
		assertThat(clientes.existsByDocumento("XYZ98765")).isTrue();
		assertThat(r.getFlashMap().get("usuarioNuevo")).isEqualTo("xyz98765");
	}

	@Test
	void documentoQueChocaConUnUsuarioExistenteNoDejaClienteHuerfano() throws Exception {
		long clientesAntes = clientes.count();
		long usuariosAntes = usuarios.count();
		mvc.perform(registrar("admin", "Intruso")).andExpect(status().isOk())
				.andExpect(model().attributeHasFieldErrors("form", "documento"));
		assertThat(clientes.count()).isEqualTo(clientesAntes);
		assertThat(usuarios.count()).isEqualTo(usuariosAntes);
	}

	@Test
	void validacionDeCamposVaciosLargosOInvalidos() throws Exception {
		long antes = clientes.count();
		mvc.perform(registrar("ABC12345", "")).andExpect(model().attributeHasFieldErrors("form", "nombres"));
		mvc.perform(registrar("ABC12345", "   ")).andExpect(model().attributeHasFieldErrors("form", "nombres"));
		mvc.perform(registrar("ABC12345", "N".repeat(200))).andExpect(model().attributeHasFieldErrors("form", "nombres"));
		mvc.perform(registrar("12", "Corto")).andExpect(model().attributeHasFieldErrors("form", "documento"));
		mvc.perform(registrar("AB C!12345", "Raro")).andExpect(model().attributeHasFieldErrors("form", "documento"));
		mvc.perform(registrar("D".repeat(30), "Largo")).andExpect(model().attributeHasFieldErrors("form", "documento"));
		mvc.perform(post("/recepcion/clientes").session(recepcionista()).param("documento", "ABC12345").param("nombres", "Ana")
				.param("telefono", "9".repeat(50))).andExpect(model().attributeHasFieldErrors("form", "telefono"));
		assertThat(clientes.count()).isEqualTo(antes);
	}

	@Test
	void restablecerClaveGeneraNuevaTemporalYObligaCambio() throws Exception {
		MvcResult r = registrarOk("ABC12345");
		String claveVieja = (String) r.getFlashMap().get("claveTemporal");
		Cliente c = clientes.findAll().stream().filter(x -> x.getDocumento().equals("ABC12345")).findFirst().orElseThrow();
		Usuario u = c.getUsuario();
		u.setDebeCambiarClave(false);
		usuarios.saveAndFlush(u);

		MvcResult re = mvc.perform(post("/recepcion/clientes/" + c.getId() + "/restablecer-clave").session(recepcionista()))
				.andExpect(redirectedUrl("/recepcion/clientes/" + c.getId())).andReturn();
		String claveNueva = (String) re.getFlashMap().get("claveTemporal");
		assertThat(claveNueva).matches("[A-Za-z0-9]{10}").isNotEqualTo(claveVieja);
		Usuario recargado = usuarios.findById(u.getId()).orElseThrow();
		assertThat(PasswordHasher.matches(claveNueva, recargado.getPasswordHash())).isTrue();
		assertThat(PasswordHasher.matches(claveVieja, recargado.getPasswordHash())).isFalse();
		assertThat(recargado.isDebeCambiarClave()).isTrue();
	}

	@Test
	void clienteNuevoPuedeIniciarSesionYDebeCambiarClave() throws Exception {
		MvcResult r = registrarOk("ABC12345");
		String clave = (String) r.getFlashMap().get("claveTemporal");
		MvcResult login = mvc.perform(post("/login").param("nombreUsuario", "ABC12345").param("password", clave))
				.andExpect(redirectedUrl("/inicio")).andReturn();
		MockHttpSession sesion = (MockHttpSession) login.getRequest().getSession();
		mvc.perform(get("/inicio").session(sesion)).andExpect(redirectedUrl("/cambiar-clave"));
	}

	@Test
	void soloLaRecepcionistaAccedeAEstasRutas() throws Exception {
		mvc.perform(get("/recepcion/clientes").session(Sesiones.como(RolNombre.ADMIN))).andExpect(status().isForbidden());
		mvc.perform(post("/recepcion/clientes").session(Sesiones.como(RolNombre.CLIENTE)).param("documento", "ABC12345").param("nombres", "x"))
				.andExpect(status().isForbidden());
	}

	@Test
	void listaFormularioYDetalleSeRenderizan() throws Exception {
		Cliente c = fx.cliente();
		MvcResult lista = mvc.perform(get("/recepcion/clientes").session(recepcionista())).andExpect(status().isOk()).andReturn();
		assertThat(Sesiones.cuerpo(lista)).contains(c.getDocumento());
		mvc.perform(get("/recepcion/clientes/nuevo").session(recepcionista())).andExpect(status().isOk());
		mvc.perform(get("/recepcion/clientes/" + c.getId()).session(recepcionista())).andExpect(status().isOk());
	}

	@Test
	void editarClienteCambiaDatosPeroNoElDocumento() throws Exception {
		registrarOk("ABC12345");
		Cliente c = clientes.findAll().stream().filter(x -> x.getDocumento().equals("ABC12345")).findFirst().orElseThrow();
		mvc.perform(post("/recepcion/clientes/" + c.getId()).session(recepcionista()).param("documento", "OTRO99999")
				.param("nombres", "Ana María Gómez").param("telefono", "3110000000").param("direccion", "Carrera 5"))
				.andExpect(redirectedUrl("/recepcion/clientes/" + c.getId()));
		Cliente r = clientes.findById(c.getId()).orElseThrow();
		assertThat(r.getNombres()).isEqualTo("Ana María Gómez");
		assertThat(r.getTelefono()).isEqualTo("3110000000");
		assertThat(r.getDireccion()).isEqualTo("Carrera 5");
		assertThat(r.getDocumento()).isEqualTo("ABC12345");
		assertThat(r.getUsuario().getNombreCompleto()).isEqualTo("Ana María Gómez");
		assertThat(r.getUsuario().getNombreUsuario()).isEqualTo("abc12345");
		assertThat(clientes.existsByDocumento("OTRO99999")).isFalse();
	}

	@Test
	void editarClienteValidaLosCampos() throws Exception {
		registrarOk("ABC12345");
		Cliente c = clientes.findAll().stream().filter(x -> x.getDocumento().equals("ABC12345")).findFirst().orElseThrow();
		mvc.perform(post("/recepcion/clientes/" + c.getId()).session(recepcionista()).param("nombres", "   "))
				.andExpect(status().isOk()).andExpect(view().name("recepcion/clientes/form"))
				.andExpect(model().attributeHasFieldErrors("form", "nombres"));
		mvc.perform(post("/recepcion/clientes/" + c.getId()).session(recepcionista()).param("nombres", "N".repeat(200)))
				.andExpect(model().attributeHasFieldErrors("form", "nombres"));
		mvc.perform(post("/recepcion/clientes/" + c.getId()).session(recepcionista()).param("nombres", "Ana").param("telefono", "9".repeat(50)))
				.andExpect(model().attributeHasFieldErrors("form", "telefono"));
		assertThat(clientes.findById(c.getId()).orElseThrow().getNombres()).isEqualTo("Ana Gómez");
	}

	@Test
	void formularioDeEdicionMuestraLosDatosActuales() throws Exception {
		registrarOk("ABC12345");
		Cliente c = clientes.findAll().stream().filter(x -> x.getDocumento().equals("ABC12345")).findFirst().orElseThrow();
		MvcResult r = mvc.perform(get("/recepcion/clientes/" + c.getId() + "/editar").session(recepcionista())).andExpect(status().isOk()).andReturn();
		assertThat(Sesiones.cuerpo(r)).contains("value=\"3001112233\"").contains("value=\"Calle 1\"")
				.contains("readonly=\"readonly\" name=\"documento\" value=\"ABC12345\"")
				.contains("action=\"/recepcion/clientes/" + c.getId() + "\"");
		MvcResult detalle = mvc.perform(get("/recepcion/clientes/" + c.getId()).session(recepcionista())).andReturn();
		assertThat(Sesiones.cuerpo(detalle)).contains("/recepcion/clientes/" + c.getId() + "/editar");
	}

	@Test
	void editarClienteInexistenteDa404() throws Exception {
		mvc.perform(get("/recepcion/clientes/9999999/editar").session(recepcionista())).andExpect(status().isNotFound());
		mvc.perform(get("/recepcion/clientes/abc/editar").session(recepcionista())).andExpect(status().isNotFound());
		mvc.perform(post("/recepcion/clientes/9999999").session(recepcionista()).param("nombres", "x")).andExpect(status().isNotFound());
	}

	@Test
	void idInexistenteOCorrompidoDa404() throws Exception {
		mvc.perform(get("/recepcion/clientes/9999999").session(recepcionista())).andExpect(status().isNotFound());
		mvc.perform(get("/recepcion/clientes/abc").session(recepcionista())).andExpect(status().isNotFound());
		mvc.perform(post("/recepcion/clientes/9999999/restablecer-clave").session(recepcionista())).andExpect(status().isNotFound());
	}
}
