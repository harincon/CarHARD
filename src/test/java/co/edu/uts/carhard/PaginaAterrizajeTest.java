package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.RolNombre;

/** HU-00: pagina de aterrizaje publica en "/"; el resto del sitio sigue protegido. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PaginaAterrizajeTest {

	@Autowired MockMvc mvc;

	@Test
	void unVisitanteSinSesionVeLaPortadaConElBotonIngresar() throws Exception {
		MvcResult r = mvc.perform(get("/")).andExpect(status().isOk()).andExpect(view().name("index")).andReturn();
		String body = Sesiones.cuerpo(r);
		assertThat(body).contains("CarHARD").contains("href=\"/login\"").contains("Ingresar")
				.contains("Cómo funciona")
				.contains("Administrador").contains("Recepcionista").contains("Mecánico").contains("Jefe de Taller").contains("Cliente")
				.doesNotContain("Ir a mi panel");
	}

	@Test
	void laPortadaExplicaElCicloDeVidaDeLaOrden() throws Exception {
		String body = Sesiones.cuerpo(mvc.perform(get("/")).andReturn());
		assertThat(body).contains("Recibido").contains("En diagnóstico").contains("Revisión técnica").contains("Esperando aprobación")
				.contains("En reparación").contains("Prueba de ruta").contains("Listo").contains("Entregado");
	}

	@Test
	void conSesionLaPortadaOfreceIrAlPanel() throws Exception {
		MvcResult r = mvc.perform(get("/").session(Sesiones.como(RolNombre.RECEPCIONISTA))).andExpect(status().isOk()).andReturn();
		assertThat(Sesiones.cuerpo(r)).contains("Ir a mi panel").contains("href=\"/inicio\"");
	}

	@Test
	void elEncabezadoUsaLaFotoDelTallerYSeVeSinSesion() throws Exception {
		String body = Sesiones.cuerpo(mvc.perform(get("/")).andReturn());
		assertThat(body).contains("/img/taller.jpg");
		MvcResult foto = mvc.perform(get("/img/taller.jpg")).andExpect(status().isOk()).andReturn();
		assertThat(foto.getResponse().getContentType()).startsWith("image/jpeg");
		assertThat(foto.getResponse().getContentAsByteArray().length).isBetween(50_000, 700_000);
	}

	@Test
	void lasDemasRutasSiguenProtegidas() throws Exception {
		mvc.perform(get("/inicio")).andExpect(redirectedUrl("/login"));
		mvc.perform(get("/admin/usuarios")).andExpect(redirectedUrl("/login"));
		mvc.perform(get("/recepcion/ordenes")).andExpect(redirectedUrl("/login"));
	}

	@Test
	void elLoginTieneUnEnlaceDeRegresoALaPortada() throws Exception {
		MvcResult r = mvc.perform(get("/login")).andExpect(status().isOk()).andReturn();
		assertThat(Sesiones.cuerpo(r)).contains("href=\"/\"");
	}
}
