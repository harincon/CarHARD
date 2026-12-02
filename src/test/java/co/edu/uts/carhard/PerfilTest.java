package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.Cliente;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.FotoPerfilRepository;
import co.edu.uts.carhard.repository.UsuarioRepository;

/**
 * Inicio con los datos de quien ingresó (solo lectura), menú lateral por rol y flecha de volver. Los datos personales
 * los cambia el Administrador (usuarios del taller) o Recepción (clientes); cada persona solo cambia su clave.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PerfilTest {

	@Autowired MockMvc mvc;
	@Autowired UsuarioRepository usuarios;
	@Autowired FotoPerfilRepository fotos;
	@Autowired Fixtures fx;

	private MockHttpSession como(RolNombre rol) {
		return Sesiones.como(rol);
	}

	private Usuario semilla(String nombreUsuario) {
		return usuarios.findByNombreUsuario(nombreUsuario).orElseThrow();
	}

	private static byte[] imagen(String formato, int ancho, int alto) throws Exception {
		BufferedImage img = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
		for (int x = 0; x < ancho; x++) {
			for (int y = 0; y < alto; y++) {
				img.setRGB(x, y, x < ancho / 2 ? 0xFF0000 : 0x0000FF);
			}
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(img, formato, out);
		return out.toByteArray();
	}

	private static String rutaDatos(Usuario u) {
		return "/admin/usuarios/" + u.getId() + "/datos";
	}

	private MvcResult subirComoAdmin(Usuario u, String nombre, String tipo, byte[] datos) throws Exception {
		return mvc.perform(multipart(rutaDatos(u) + "/foto").file(new MockMultipartFile("foto", nombre, tipo, datos))
				.session(como(RolNombre.ADMIN))).andReturn();
	}

	// ---------- Inicio: solo muestra los datos ----------

	@Test
	void inicioMuestraLosDatosYNoOfreceEditarNiAccesos() throws Exception {
		String html = Sesiones.cuerpo(mvc.perform(get("/inicio").session(como(RolNombre.ADMIN))).andExpect(status().isOk())
				.andExpect(view().name("inicio")).andReturn());
		assertThat(html).contains("Administrador del taller").contains("Datos personales").contains("Sin registrar");
		assertThat(html).doesNotContain("Editar mi perfil").doesNotContain("Accesos").doesNotContain("Guardar cambios")
				.doesNotContain("href=\"/perfil\"").doesNotContain("<form th:action");
		// El cargo, si no se ha registrado, es el nombre del rol
		assertThat(html).contains("Administrador");
	}

	@Test
	void inicioMuestraLosDatosGuardadosDelUsuario() throws Exception {
		Usuario u = semilla("mecanico");
		u.setCargo("Mecánico de motor");
		u.setIdentificacion("1098111222");
		u.setTelefono("3103334455");
		u.setCorreo("mecanico@carhard.test");
		usuarios.saveAndFlush(u);
		String html = Sesiones.cuerpo(mvc.perform(get("/inicio").session(Sesiones.como(u))).andExpect(status().isOk()).andReturn());
		assertThat(html).contains("Mecánico de motor").contains("1098111222").contains("3103334455")
				.contains("mecanico@carhard.test");
	}

	@Test
	void clienteVeSuDocumentoTelefonoYDireccionDeLaFichaDeCliente() throws Exception {
		String html = Sesiones.cuerpo(mvc.perform(get("/inicio").session(como(RolNombre.CLIENTE))).andReturn());
		assertThat(html).contains("1000000001").contains("3000000000").contains("Recepción");
	}

	@Test
	void sinSesionLasRutasDeInicioYFotoVanAlLogin() throws Exception {
		for (String ruta : new String[] { "/inicio", "/perfil/foto" }) {
			mvc.perform(get(ruta)).andExpect(redirectedUrl("/login"));
		}
	}

	@Test
	void yaNoExisteLaEdicionDelPropioPerfil() throws Exception {
		MockHttpSession s = como(RolNombre.MECANICO);
		mvc.perform(get("/perfil").session(s)).andExpect(status().isNotFound());
		for (String ruta : new String[] { "/perfil", "/perfil/foto", "/perfil/foto/eliminar" }) {
			int estado = mvc.perform(post(ruta).session(s).param("cargo", "Jefe")).andReturn().getResponse().getStatus();
			assertThat(estado).as("POST %s", ruta).isIn(404, 405);
		}
		assertThat(semilla("mecanico").getCargo()).isNull();
	}

	@Test
	void conClaveTemporalElInicioExigeCambiarlaPrimero() throws Exception {
		Usuario u = semilla("mecanico");
		u.setDebeCambiarClave(true);
		usuarios.saveAndFlush(u);
		mvc.perform(get("/inicio").session(Sesiones.como(u))).andExpect(redirectedUrl("/cambiar-clave"));
	}

	// ---------- Menú lateral, tema y flecha de volver ----------

	@Test
	void cadaRolVeSuMenuLateralYElBotonDeTema() throws Exception {
		Object[][] casos = {
				{ RolNombre.ADMIN, new String[] { "/admin/dashboard", "/admin/ordenes", "/admin/usuarios", "/admin/servicios", "/admin/repuestos" }, "/mecanico/ordenes" },
				{ RolNombre.RECEPCIONISTA, new String[] { "/recepcion/clientes", "/recepcion/ordenes" }, "/admin/usuarios" },
				{ RolNombre.MECANICO, new String[] { "/mecanico/ordenes" }, "/jefe/revisiones" },
				{ RolNombre.JEFE_TALLER, new String[] { "/jefe/revisiones", "/jefe/pruebas-ruta", "/jefe/ordenes" }, "/mecanico/ordenes" },
				{ RolNombre.CLIENTE, new String[] { "/cliente/mis-ordenes" }, "/admin/dashboard" } };
		for (Object[] caso : casos) {
			String html = Sesiones.cuerpo(mvc.perform(get("/inicio").session(como((RolNombre) caso[0]))).andReturn());
			assertThat(html).as("rol %s", caso[0]).contains("id=\"menuLateral\"").contains("data-ch-tema")
					.contains("data-ch-colapsar").contains("href=\"/cambiar-clave\"").contains("href=\"/inicio\"")
					.contains("carhard.css").contains("carhard.js").doesNotContain("Mi perfil");
			for (String enlace : (String[]) caso[1]) {
				assertThat(html).as("rol %s enlace %s", caso[0], enlace).contains("class=\"ch-item\" href=\"" + enlace + "\"");
			}
			assertThat(html).as("rol %s no ve el menú de otro", caso[0]).doesNotContain("class=\"ch-item\" href=\"" + caso[2] + "\"");
		}
	}

	@Test
	void ingresoYPaginasInternasCargaElTemaYYaNoUsanLaBarraDeTextoVieja() throws Exception {
		String login = Sesiones.cuerpo(mvc.perform(get("/login")).andReturn());
		assertThat(login).contains("data-ch-tema").contains("carhard.js");
		String lista = Sesiones.cuerpo(mvc.perform(get("/admin/usuarios").session(como(RolNombre.ADMIN))).andReturn());
		assertThat(lista).contains("ch-sb").doesNotContain("navbar-dark").doesNotContain("bg-white");
	}

	@Test
	void elVolverEstaArribaComoFlechaYNoAbajoComoTexto() throws Exception {
		Usuario mecanico = semilla("mecanico");
		OrdenTrabajo o = fx.ordenAsignada(mecanico, EstadoOrden.EN_DIAGNOSTICO);
		String[][] paginas = {
				{ "/mecanico/ordenes/" + o.getId(), "MECANICO", "/mecanico/ordenes" },
				{ "/recepcion/ordenes/" + o.getId(), "RECEPCIONISTA", "/recepcion/ordenes" },
				{ "/admin/ordenes/" + o.getId(), "ADMIN", "/admin/ordenes" } };
		for (String[] p : paginas) {
			String html = Sesiones.cuerpo(mvc.perform(get(p[0]).session(como(RolNombre.valueOf(p[1])))).andExpect(status().isOk()).andReturn());
			assertThat(html).as(p[0]).contains("class=\"ch-volver\" href=\"" + p[2] + "\"").doesNotContain("btn btn-link");
			assertThat(html.indexOf("ch-volver")).as("%s: la flecha va antes del título", p[0]).isLessThan(html.indexOf("<h1"));
		}
		Cliente c = fx.cliente();
		String detalle = Sesiones.cuerpo(mvc.perform(get("/recepcion/clientes/" + c.getId()).session(como(RolNombre.RECEPCIONISTA))).andReturn());
		assertThat(detalle).contains("class=\"ch-volver\" href=\"/recepcion/clientes\"").doesNotContain("Volver a clientes</a>");
	}

	// ---------- Administrador: datos de los usuarios del taller ----------

	@Test
	void soloElAdministradorEntraALosDatosDeUnUsuario() throws Exception {
		Usuario mecanico = semilla("mecanico");
		for (RolNombre rol : new RolNombre[] { RolNombre.RECEPCIONISTA, RolNombre.MECANICO, RolNombre.JEFE_TALLER, RolNombre.CLIENTE }) {
			MockHttpSession s = como(rol);
			mvc.perform(get(rutaDatos(mecanico)).session(s)).andExpect(status().isForbidden());
			mvc.perform(post(rutaDatos(mecanico)).session(s).param("cargo", "Jefe")).andExpect(status().isForbidden());
			mvc.perform(multipart(rutaDatos(mecanico) + "/foto").file(new MockMultipartFile("foto", "a.png", "image/png", new byte[] { 1 })).session(s))
					.andExpect(status().isForbidden());
			mvc.perform(post(rutaDatos(mecanico) + "/foto/eliminar").session(s)).andExpect(status().isForbidden());
		}
		assertThat(semilla("mecanico").getCargo()).isNull();
		mvc.perform(get(rutaDatos(mecanico))).andExpect(redirectedUrl("/login"));
	}

	@Test
	void elAdministradorVeElFormularioConLosDatosActuales() throws Exception {
		Usuario u = semilla("jefe");
		u.setCargo("Jefe de calidad");
		usuarios.saveAndFlush(u);
		mvc.perform(get(rutaDatos(u)).session(como(RolNombre.ADMIN))).andExpect(status().isOk()).andExpect(view().name("admin/usuarios/datos"))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("Jefe de calidad")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("class=\"ch-volver\" href=\"/admin/usuarios\"")));
		// También puede completar sus propios datos
		mvc.perform(get(rutaDatos(semilla("admin"))).session(como(RolNombre.ADMIN))).andExpect(status().isOk());
	}

	@Test
	void usuarioInexistenteOClienteDa404() throws Exception {
		MockHttpSession admin = como(RolNombre.ADMIN);
		mvc.perform(get("/admin/usuarios/9999999/datos").session(admin)).andExpect(status().isNotFound());
		mvc.perform(get("/admin/usuarios/abc/datos").session(admin)).andExpect(status().isNotFound());
		Usuario cliente = semilla("cliente.demo");
		mvc.perform(get(rutaDatos(cliente)).session(admin)).andExpect(status().isNotFound());
		mvc.perform(post(rutaDatos(cliente)).session(admin).param("cargo", "x")).andExpect(status().isNotFound());
		mvc.perform(get(rutaDatos(cliente) + "/foto").session(admin)).andExpect(status().isNotFound());
	}

	@Test
	void elAdministradorGuardaLosDatosYLosBlancosQuedanVacios() throws Exception {
		Usuario u = semilla("recepcionista");
		MockHttpSession admin = como(RolNombre.ADMIN);
		mvc.perform(post(rutaDatos(u)).session(admin).param("identificacion", "  1098765432 ").param("cargo", "Asesora de servicio")
				.param("telefono", "310 222 3344").param("correo", "ana@carhard.test")).andExpect(redirectedUrl(rutaDatos(u)));
		Usuario g = semilla("recepcionista");
		assertThat(g.getIdentificacion()).isEqualTo("1098765432");
		assertThat(g.getCargo()).isEqualTo("Asesora de servicio");
		assertThat(g.getTelefono()).isEqualTo("310 222 3344");
		assertThat(g.getCorreo()).isEqualTo("ana@carhard.test");

		mvc.perform(post(rutaDatos(u)).session(admin).param("identificacion", "").param("cargo", "   ").param("telefono", "")
				.param("correo", "")).andExpect(redirectedUrl(rutaDatos(u)));
		Usuario v = semilla("recepcionista");
		assertThat(v.getIdentificacion()).isNull();
		assertThat(v.getCargo()).isNull();
		assertThat(v.getTelefono()).isNull();
		assertThat(v.getCorreo()).isNull();
	}

	@Test
	void datosInvalidosVuelvenAlFormularioSinGuardar() throws Exception {
		Usuario u = semilla("recepcionista");
		for (String[] malo : new String[][] { { "identificacion", "ab" }, { "identificacion", "12 34 56" },
				{ "identificacion", "x".repeat(21) }, { "telefono", "abc" }, { "telefono", "123" }, { "correo", "no-es-correo" },
				{ "cargo", "c".repeat(61) } }) {
			mvc.perform(post(rutaDatos(u)).session(como(RolNombre.ADMIN)).param(malo[0], malo[1])).andExpect(status().isOk())
					.andExpect(view().name("admin/usuarios/datos")).andExpect(model().attributeHasFieldErrors("form", malo[0]));
		}
		assertThat(semilla("recepcionista").getIdentificacion()).isNull();
	}

	@Test
	void elFormularioDeDatosNoCambiaClaveNombreNiRol() throws Exception {
		Usuario u = semilla("mecanico");
		String hash = u.getPasswordHash();
		mvc.perform(post(rutaDatos(u)).session(como(RolNombre.ADMIN)).param("cargo", "X").param("passwordHash", "hack")
				.param("nombreCompleto", "Otro Nombre").param("rol", "ADMIN")).andExpect(redirectedUrl(rutaDatos(u)));
		Usuario g = semilla("mecanico");
		assertThat(g.getPasswordHash()).isEqualTo(hash);
		assertThat(g.getNombreCompleto()).isEqualTo("Mecanico de prueba");
		assertThat(g.getRol().getNombreRol()).isEqualTo("MECANICO");
	}

	@Test
	void textoConCaracteresDeControlSeLimpiaAntesDeGuardar() throws Exception {
		Usuario u = semilla("mecanico");
		mvc.perform(post(rutaDatos(u)).session(como(RolNombre.ADMIN)).param("cargo", "Mecá\u0000nico​"))
				.andExpect(redirectedUrl(rutaDatos(u)));
		assertThat(semilla("mecanico").getCargo()).isEqualTo("Mecánico");
	}

	@Test
	void laListaDeUsuariosOfreceElBotonDatos() throws Exception {
		String html = Sesiones.cuerpo(mvc.perform(get("/admin/usuarios").session(como(RolNombre.ADMIN))).andReturn());
		assertThat(html).contains(rutaDatos(semilla("mecanico"))).contains(rutaDatos(semilla("admin")));
	}

	// ---------- Administrador: foto de los usuarios del taller ----------

	@Test
	void fotoPngRectangularSeGuardaComoJpegCuadradoDe256YLaVeLaPersona() throws Exception {
		Usuario u = semilla("mecanico");
		MvcResult r = subirComoAdmin(u, "mia.png", "image/png", imagen("png", 600, 300));
		assertThat(r.getResponse().getRedirectedUrl()).isEqualTo(rutaDatos(u));
		assertThat(r.getFlashMap().get("ok")).isEqualTo("Foto actualizada");

		for (String ruta : new String[] { "/perfil/foto" }) {
			MvcResult foto = mvc.perform(get(ruta).session(Sesiones.como(u))).andExpect(status().isOk())
					.andExpect(content().contentType("image/jpeg")).andReturn();
			assertThat(foto.getResponse().getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
			BufferedImage img = ImageIO.read(new ByteArrayInputStream(foto.getResponse().getContentAsByteArray()));
			assertThat(img.getWidth()).isEqualTo(256);
			assertThat(img.getHeight()).isEqualTo(256);
		}
		assertThat(Sesiones.cuerpo(mvc.perform(get("/inicio").session(Sesiones.como(u))).andReturn())).contains("/perfil/foto?v=");
		// El administrador la ve en la página de datos
		mvc.perform(get(rutaDatos(u) + "/foto").session(como(RolNombre.ADMIN))).andExpect(status().isOk()).andExpect(content().contentType("image/jpeg"));
		assertThat(Sesiones.cuerpo(mvc.perform(get(rutaDatos(u)).session(como(RolNombre.ADMIN))).andReturn())).contains(rutaDatos(u) + "/foto?v=");
	}

	@Test
	void cadaUsuarioVeSoloSuPropiaFoto() throws Exception {
		subirComoAdmin(semilla("mecanico"), "a.png", "image/png", imagen("png", 100, 100));
		mvc.perform(get("/perfil/foto").session(como(RolNombre.JEFE_TALLER))).andExpect(status().isNotFound());
		mvc.perform(get("/perfil/foto").param("id", String.valueOf(semilla("mecanico").getId())).session(como(RolNombre.JEFE_TALLER)))
				.andExpect(status().isNotFound());
		mvc.perform(get(rutaDatos(semilla("mecanico")) + "/foto").session(como(RolNombre.MECANICO))).andExpect(status().isForbidden());
	}

	@Test
	void subirOtraFotoReemplazaLaAnterior() throws Exception {
		Usuario u = semilla("mecanico");
		subirComoAdmin(u, "a.png", "image/png", imagen("png", 100, 100));
		subirComoAdmin(u, "b.jpg", "image/jpeg", imagen("jpg", 120, 80));
		assertThat(fotos.count()).isEqualTo(1);
	}

	@Test
	void unArchivoQueNoEsImagenSeRechazaAunqueDigaSerPng() throws Exception {
		Usuario u = semilla("mecanico");
		MvcResult r = subirComoAdmin(u, "falsa.png", "image/png", "<html><script>alert(1)</script></html>".getBytes());
		assertThat(r.getFlashMap().get("error")).asString().contains("no es una imagen válida");
		assertThat(fotos.count()).isZero();
		mvc.perform(get(rutaDatos(u) + "/foto").session(como(RolNombre.ADMIN))).andExpect(status().isNotFound());
	}

	@Test
	void archivoVacioOMuyGrandeSeRechazaConMensaje() throws Exception {
		Usuario u = semilla("mecanico");
		assertThat(subirComoAdmin(u, "x.png", "image/png", new byte[0]).getFlashMap().get("error")).isEqualTo("Seleccione una imagen");
		assertThat(subirComoAdmin(u, "x.png", "image/png", new byte[4 * 1024 * 1024 + 1]).getFlashMap().get("error"))
				.isEqualTo("La imagen supera los 4 MB");
		assertThat(mvc.perform(multipart(rutaDatos(u) + "/foto").session(como(RolNombre.ADMIN))).andReturn().getFlashMap().get("error"))
				.isEqualTo("Seleccione una imagen");
		assertThat(fotos.count()).isZero();
	}

	@Test
	void imagenConTransparenciaSeAplanaSobreBlanco() throws Exception {
		BufferedImage img = new BufferedImage(50, 50, BufferedImage.TYPE_INT_ARGB);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(img, "png", out);
		Usuario u = semilla("mecanico");
		subirComoAdmin(u, "t.png", "image/png", out.toByteArray());
		byte[] jpeg = mvc.perform(get("/perfil/foto").session(Sesiones.como(u))).andReturn().getResponse().getContentAsByteArray();
		int rgb = ImageIO.read(new ByteArrayInputStream(jpeg)).getRGB(128, 128);
		assertThat((rgb >> 16) & 0xFF).isGreaterThan(240);
	}

	@Test
	void imagenGiganteEnPixelesSeRechazaSinAgotarMemoria() throws Exception {
		// 6000 x 6000 = 36 millones de pixeles, comprimidos en pocos KB: supera el limite y se descarta sin decodificar
		BufferedImage img = new BufferedImage(6000, 6000, BufferedImage.TYPE_BYTE_BINARY);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(img, "png", out);
		MvcResult r = subirComoAdmin(semilla("mecanico"), "grande.png", "image/png", out.toByteArray());
		assertThat(r.getFlashMap().get("error")).asString().contains("no es una imagen válida");
		assertThat(fotos.count()).isZero();
	}

	@Test
	void quitarLaFotoLaBorraYSinFotoNoHayEnlaceDeFoto() throws Exception {
		Usuario u = semilla("mecanico");
		subirComoAdmin(u, "a.png", "image/png", imagen("png", 100, 100));
		assertThat(fotos.count()).isEqualTo(1);
		mvc.perform(post(rutaDatos(u) + "/foto/eliminar").session(como(RolNombre.ADMIN))).andExpect(redirectedUrl(rutaDatos(u)));
		assertThat(fotos.count()).isZero();
		assertThat(Sesiones.cuerpo(mvc.perform(get("/inicio").session(Sesiones.como(u))).andReturn())).doesNotContain("/perfil/foto?v=");
		mvc.perform(post(rutaDatos(u) + "/foto/eliminar").session(como(RolNombre.ADMIN))).andExpect(redirectedUrl(rutaDatos(u)));
	}

	// ---------- Recepción: datos y foto de los clientes ----------

	private static String rutaCliente(Cliente c) {
		return "/recepcion/clientes/" + c.getId();
	}

	@Test
	void recepcionEditaElCorreoDelClienteYLoVeEnSuInicio() throws Exception {
		Cliente c = fx.cliente();
		c.setTelefono("3001112233");
		mvc.perform(post(rutaCliente(c)).session(como(RolNombre.RECEPCIONISTA)).param("nombres", c.getNombres())
				.param("telefono", "3001112233").param("direccion", "Calle 1").param("correo", "cliente@correo.co"))
				.andExpect(redirectedUrl(rutaCliente(c)));
		assertThat(usuarios.findById(c.getUsuario().getId()).orElseThrow().getCorreo()).isEqualTo("cliente@correo.co");
		String inicio = Sesiones.cuerpo(mvc.perform(get("/inicio").session(Sesiones.como(c.getUsuario()))).andReturn());
		assertThat(inicio).contains("cliente@correo.co").contains("Calle 1").contains("3001112233").contains(c.getDocumento());
	}

	@Test
	void correoInvalidoDelClienteVuelveAlFormulario() throws Exception {
		Cliente c = fx.cliente();
		mvc.perform(post(rutaCliente(c)).session(como(RolNombre.RECEPCIONISTA)).param("nombres", c.getNombres()).param("correo", "malo"))
				.andExpect(status().isOk()).andExpect(view().name("recepcion/clientes/form"))
				.andExpect(model().attributeHasFieldErrors("form", "correo"));
	}

	@Test
	void recepcionSubeYQuitaLaFotoDeUnCliente() throws Exception {
		Cliente c = fx.cliente();
		MockHttpSession rec = como(RolNombre.RECEPCIONISTA);
		MvcResult r = mvc.perform(multipart(rutaCliente(c) + "/foto").file(new MockMultipartFile("foto", "c.png", "image/png", imagen("png", 300, 200))).session(rec))
				.andReturn();
		assertThat(r.getResponse().getRedirectedUrl()).isEqualTo(rutaCliente(c) + "/editar");
		assertThat(r.getFlashMap().get("ok")).isEqualTo("Foto actualizada");
		mvc.perform(get(rutaCliente(c) + "/foto").session(rec)).andExpect(status().isOk()).andExpect(content().contentType("image/jpeg"));
		assertThat(Sesiones.cuerpo(mvc.perform(get("/inicio").session(Sesiones.como(c.getUsuario()))).andReturn())).contains("/perfil/foto?v=");
		assertThat(Sesiones.cuerpo(mvc.perform(get(rutaCliente(c) + "/editar").session(rec)).andReturn())).contains(rutaCliente(c) + "/foto?v=");

		mvc.perform(post(rutaCliente(c) + "/foto/eliminar").session(rec)).andExpect(redirectedUrl(rutaCliente(c) + "/editar"));
		mvc.perform(get(rutaCliente(c) + "/foto").session(rec)).andExpect(status().isNotFound());
		assertThat(fotos.count()).isZero();
	}

	@Test
	void fotoDeClienteConArchivoFalsoSeRechaza() throws Exception {
		Cliente c = fx.cliente();
		MvcResult r = mvc.perform(multipart(rutaCliente(c) + "/foto").file(new MockMultipartFile("foto", "c.png", "image/png", "no soy imagen".getBytes()))
				.session(como(RolNombre.RECEPCIONISTA))).andReturn();
		assertThat(r.getFlashMap().get("error")).asString().contains("no es una imagen válida");
		assertThat(fotos.count()).isZero();
	}

	@Test
	void soloRecepcionGestionaLaFotoYElCorreoDeLosClientes() throws Exception {
		Cliente c = fx.cliente();
		for (RolNombre rol : new RolNombre[] { RolNombre.ADMIN, RolNombre.MECANICO, RolNombre.JEFE_TALLER, RolNombre.CLIENTE }) {
			MockHttpSession s = como(rol);
			mvc.perform(get(rutaCliente(c) + "/foto").session(s)).andExpect(status().isForbidden());
			mvc.perform(post(rutaCliente(c) + "/foto/eliminar").session(s)).andExpect(status().isForbidden());
			mvc.perform(multipart(rutaCliente(c) + "/foto").file(new MockMultipartFile("foto", "c.png", "image/png", new byte[] { 1 })).session(s))
					.andExpect(status().isForbidden());
			mvc.perform(post(rutaCliente(c)).session(s).param("nombres", "X").param("correo", "a@b.co")).andExpect(status().isForbidden());
		}
		mvc.perform(get("/recepcion/clientes/9999999/foto").session(como(RolNombre.RECEPCIONISTA))).andExpect(status().isNotFound());
	}
}
