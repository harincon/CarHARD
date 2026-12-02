package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.HistorialEstado;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.HistorialEstadoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;

/** HU-17: el mecánico registra notas de avance mientras repara y marca la reparación como terminada. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AvanceReparacionTest {

	@Autowired MockMvc mvc;
	@Autowired OrdenTrabajoRepository ordenes;
	@Autowired HistorialEstadoRepository historial;
	@Autowired Fixtures fx;

	private Usuario mecanico;
	private OrdenTrabajo orden;

	@BeforeEach
	void datos() {
		mecanico = fx.usuario(RolNombre.MECANICO);
		orden = fx.ordenAsignada(mecanico, EstadoOrden.EN_REPARACION);
	}

	private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder avance(OrdenTrabajo o, Usuario quien, String nota) {
		return post("/mecanico/ordenes/" + o.getId() + "/avance").session(Sesiones.como(quien)).param("nota", nota);
	}

	private List<String> notas() {
		return ordenes.findById(orden.getId()).orElseThrow().getNotasAvanceLineas();
	}

	@Test
	void agregarNotaGuardaFechaYAutor() throws Exception {
		mvc.perform(avance(orden, mecanico, "Pastillas instaladas")).andExpect(redirectedUrl("/mecanico/ordenes/" + orden.getId()))
				.andExpect(flash().attributeExists("ok"));
		assertThat(notas()).hasSize(1);
		assertThat(notas().get(0)).matches("\\d{2}/\\d{2}/\\d{4} \\d{2}:\\d{2} · .+: Pastillas instaladas")
				.contains(mecanico.getNombreCompleto());
		assertThat(ordenes.findById(orden.getId()).orElseThrow().getEstado()).isEqualTo(EstadoOrden.EN_REPARACION);
		assertThat(historial.findByOrdenIdOrderByFechaHoraAscIdAsc(orden.getId())).isEmpty();
	}

	@Test
	void variasNotasSeConservanEnOrden() throws Exception {
		mvc.perform(avance(orden, mecanico, "Primera nota"));
		mvc.perform(avance(orden, mecanico, "Segunda nota\ncon salto de línea"));
		assertThat(notas()).hasSize(2);
		assertThat(notas().get(0)).endsWith("Primera nota");
		assertThat(notas().get(1)).endsWith("Segunda nota con salto de línea");
	}

	@Test
	void notaVaciaOLargaDaErrorDeCampo() throws Exception {
		for (String nota : new String[] { "", "   ", "N".repeat(501) }) {
			mvc.perform(avance(orden, mecanico, nota)).andExpect(status().isOk()).andExpect(view().name("mecanico/ordenes/detalle"))
					.andExpect(model().attributeHasFieldErrors("avance", "nota"));
		}
		assertThat(notas()).isEmpty();
		mvc.perform(avance(orden, mecanico, "N".repeat(500))).andExpect(redirectedUrl("/mecanico/ordenes/" + orden.getId()));
		assertThat(notas()).hasSize(1);
	}

	@Test
	void notaConHtmlSeMuestraEscapada() throws Exception {
		mvc.perform(avance(orden, mecanico, "<script>alert(1)</script>"));
		String body = Sesiones.cuerpo(mvc.perform(get("/mecanico/ordenes/" + orden.getId()).session(Sesiones.como(mecanico)))
				.andExpect(status().isOk()).andReturn());
		assertThat(body).contains("&lt;script&gt;alert(1)&lt;/script&gt;").doesNotContain("<script>alert(1)");
	}

	@Test
	void elClienteVeLasNotasEnSuDetalle() throws Exception {
		mvc.perform(avance(orden, mecanico, "Pastillas instaladas"));
		Usuario cliente = orden.getVehiculo().getCliente().getUsuario();
		String body = Sesiones.cuerpo(mvc.perform(get("/cliente/ordenes/" + orden.getId()).session(Sesiones.como(cliente)))
				.andExpect(status().isOk()).andReturn());
		assertThat(body).contains("Avance de la reparación").contains("Pastillas instaladas");
	}

	@Test
	void terminarPasaAPruebaDeRuta() throws Exception {
		mvc.perform(post("/mecanico/ordenes/" + orden.getId() + "/terminar").session(Sesiones.como(mecanico)))
				.andExpect(redirectedUrl("/mecanico/ordenes/" + orden.getId())).andExpect(flash().attributeExists("ok"));
		assertThat(ordenes.findById(orden.getId()).orElseThrow().getEstado()).isEqualTo(EstadoOrden.EN_PRUEBA_DE_RUTA);
		List<HistorialEstado> h = historial.findByOrdenIdOrderByFechaHoraAscIdAsc(orden.getId());
		assertThat(h).extracting(HistorialEstado::getEstadoNuevo).containsExactly(EstadoOrden.EN_PRUEBA_DE_RUTA);
		assertThat(h.get(0).getEstadoAnterior()).isEqualTo(EstadoOrden.EN_REPARACION);
		assertThat(h.get(0).getUsuario().getId()).isEqualTo(mecanico.getId());
	}

	@Test
	void soloEnReparacionYSoloOrdenPropia() throws Exception {
		OrdenTrabajo enDiagnostico = fx.ordenAsignada(mecanico, EstadoOrden.EN_DIAGNOSTICO);
		mvc.perform(avance(enDiagnostico, mecanico, "No debería guardarse")).andExpect(flash().attributeExists("error"));
		mvc.perform(post("/mecanico/ordenes/" + enDiagnostico.getId() + "/terminar").session(Sesiones.como(mecanico)))
				.andExpect(flash().attributeExists("error"));
		assertThat(ordenes.findById(enDiagnostico.getId()).orElseThrow().getNotasAvanceLineas()).isEmpty();
		assertThat(ordenes.findById(enDiagnostico.getId()).orElseThrow().getEstado()).isEqualTo(EstadoOrden.EN_DIAGNOSTICO);

		Usuario otro = fx.usuario(RolNombre.MECANICO);
		mvc.perform(avance(orden, otro, "Intruso")).andExpect(status().isForbidden());
		mvc.perform(post("/mecanico/ordenes/" + orden.getId() + "/terminar").session(Sesiones.como(otro))).andExpect(status().isForbidden());
		assertThat(notas()).isEmpty();
		assertThat(ordenes.findById(orden.getId()).orElseThrow().getEstado()).isEqualTo(EstadoOrden.EN_REPARACION);
	}

	@Test
	void elFormularioSoloApareceEnReparacion() throws Exception {
		String enReparacion = Sesiones.cuerpo(mvc.perform(get("/mecanico/ordenes/" + orden.getId()).session(Sesiones.como(mecanico))).andReturn());
		assertThat(enReparacion).contains("/mecanico/ordenes/" + orden.getId() + "/avance").contains("/mecanico/ordenes/" + orden.getId() + "/terminar");
		OrdenTrabajo enDiagnostico = fx.ordenAsignada(mecanico, EstadoOrden.EN_DIAGNOSTICO);
		String otro = Sesiones.cuerpo(mvc.perform(get("/mecanico/ordenes/" + enDiagnostico.getId()).session(Sesiones.como(mecanico))).andReturn());
		assertThat(otro).doesNotContain("/terminar").doesNotContain("/avance");
	}
}
