package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.Year;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.Diagnostico;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.EstadoRevision;
import co.edu.uts.carhard.model.HistorialEstado;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.Repuesto;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.DiagnosticoRepository;
import co.edu.uts.carhard.repository.HistorialEstadoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;
import co.edu.uts.carhard.repository.RepuestoRepository;

/** HU-13: el Jefe de Taller aprueba el diagnóstico o lo devuelve con una observación obligatoria. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RevisionJefeTest {

	@Autowired MockMvc mvc;
	@Autowired OrdenTrabajoRepository ordenes;
	@Autowired DiagnosticoRepository diagnosticos;
	@Autowired HistorialEstadoRepository historial;
	@Autowired RepuestoRepository repuestos;
	@Autowired Fixtures fx;

	private Usuario jefe;
	private Usuario mecanico;
	private OrdenTrabajo orden;
	private Diagnostico diagnostico;

	@BeforeEach
	void datos() {
		jefe = fx.usuario(RolNombre.JEFE_TALLER);
		mecanico = fx.usuario(RolNombre.MECANICO);
		orden = fx.ordenAsignada(mecanico, EstadoOrden.EN_REVISION_TECNICA);
		diagnostico = fx.diagnostico(orden, mecanico, EstadoRevision.PENDIENTE);
	}

	private List<HistorialEstado> historialDe(OrdenTrabajo o) {
		return historial.findByOrdenIdOrderByFechaHoraAscIdAsc(o.getId());
	}

	@Test
	void aprobarPasaAEsperandoAprobacion() throws Exception {
		mvc.perform(post("/jefe/revisiones/" + orden.getId() + "/aprobar").session(Sesiones.como(jefe)))
				.andExpect(redirectedUrl("/jefe/revisiones")).andExpect(flash().attributeExists("ok"));
		Diagnostico d = diagnosticos.findById(diagnostico.getId()).orElseThrow();
		assertThat(d.getEstadoRevision()).isEqualTo(EstadoRevision.APROBADO);
		assertThat(d.getJefe().getId()).isEqualTo(jefe.getId());
		assertThat(ordenes.findById(orden.getId()).orElseThrow().getEstado()).isEqualTo(EstadoOrden.ESPERANDO_APROBACION);
		assertThat(historialDe(orden)).extracting(HistorialEstado::getEstadoNuevo).containsExactly(EstadoOrden.ESPERANDO_APROBACION);
	}

	@Test
	void devolverSinObservacionDaErrorDeValidacion() throws Exception {
		for (String obs : new String[] { "", "   " }) {
			mvc.perform(post("/jefe/revisiones/" + orden.getId() + "/devolver").session(Sesiones.como(jefe)).param("observacion", obs))
					.andExpect(status().isOk()).andExpect(view().name("jefe/revisiones/detalle"))
					.andExpect(model().attributeHasFieldErrors("devolucion", "observacion"));
		}
		assertThat(diagnosticos.findById(diagnostico.getId()).orElseThrow().getEstadoRevision()).isEqualTo(EstadoRevision.PENDIENTE);
		assertThat(ordenes.findById(orden.getId()).orElseThrow().getEstado()).isEqualTo(EstadoOrden.EN_REVISION_TECNICA);
		assertThat(historialDe(orden)).isEmpty();
	}

	@Test
	void devolverConObservacionRegresaADiagnosticoYElMecanicoLaVe() throws Exception {
		mvc.perform(post("/jefe/revisiones/" + orden.getId() + "/devolver").session(Sesiones.como(jefe)).param("observacion", "Falta revisar los discos"))
				.andExpect(redirectedUrl("/jefe/revisiones")).andExpect(flash().attributeExists("ok"));
		Diagnostico d = diagnosticos.findById(diagnostico.getId()).orElseThrow();
		assertThat(d.getEstadoRevision()).isEqualTo(EstadoRevision.DEVUELTO);
		assertThat(d.getObservacionJefe()).isEqualTo("Falta revisar los discos");
		assertThat(d.getJefe().getId()).isEqualTo(jefe.getId());
		assertThat(ordenes.findById(orden.getId()).orElseThrow().getEstado()).isEqualTo(EstadoOrden.EN_DIAGNOSTICO);
		List<HistorialEstado> h = historialDe(orden);
		assertThat(h).extracting(HistorialEstado::getEstadoNuevo).containsExactly(EstadoOrden.EN_DIAGNOSTICO);
		assertThat(h.get(0).getNota()).contains(diagnostico.getSerial()).doesNotContain("Falta revisar los discos");

		String body = Sesiones.cuerpo(mvc.perform(get("/mecanico/ordenes/" + orden.getId()).session(Sesiones.como(mecanico)))
				.andExpect(status().isOk()).andReturn());
		assertThat(body).contains("Falta revisar los discos").contains("Enviar a revisión técnica");
	}

	@Test
	void reenvioTrasDevolucionCreaDiagnosticoNuevoYConservaElDevuelto() throws Exception {
		mvc.perform(post("/jefe/revisiones/" + orden.getId() + "/devolver").session(Sesiones.como(jefe)).param("observacion", "Falta revisar los discos"));
		Repuesto pastillas = repuestos.findAll().stream().filter(r -> r.getCodigo().equals("REP-001")).findFirst().orElseThrow();
		mvc.perform(post("/mecanico/ordenes/" + orden.getId() + "/diagnostico").session(Sesiones.como(mecanico))
				.param("hallazgos", "Discos rayados además de las pastillas")
				.param("lineas[0].tipo", "REPUESTO").param("lineas[0].idRepuesto", String.valueOf(pastillas.getId())).param("lineas[0].cantidad", "2"))
				.andExpect(redirectedUrl("/mecanico/ordenes/" + orden.getId()));
		List<Diagnostico> ds = diagnosticos.findByOrdenIdOrderByFechaDescIdDesc(orden.getId());
		assertThat(ds).hasSize(2);
		assertThat(ds.get(0).getEstadoRevision()).isEqualTo(EstadoRevision.PENDIENTE);
		assertThat(ds.get(0).getSerial()).startsWith("DX-" + Year.now().getValue() + "-");
		assertThat(ds.get(1).getId()).isEqualTo(diagnostico.getId());
		assertThat(ds.get(1).getEstadoRevision()).isEqualTo(EstadoRevision.DEVUELTO);
		assertThat(ds.get(1).getObservacionJefe()).isEqualTo("Falta revisar los discos");
		assertThat(ordenes.findById(orden.getId()).orElseThrow().getEstado()).isEqualTo(EstadoOrden.EN_REVISION_TECNICA);
	}

	@Test
	void observacionDeQuinientosCaracteresSeGuardaSinError() throws Exception {
		String larga = "O".repeat(500);
		mvc.perform(post("/jefe/revisiones/" + orden.getId() + "/devolver").session(Sesiones.como(jefe)).param("observacion", larga))
				.andExpect(redirectedUrl("/jefe/revisiones"));
		assertThat(historialDe(orden)).hasSize(1);
		assertThat(diagnosticos.findById(diagnostico.getId()).orElseThrow().getObservacionJefe()).isEqualTo(larga);
		String form = Sesiones.cuerpo(mvc.perform(get("/jefe/revisiones/" + fx.diagnostico(fx.ordenAsignada(mecanico, EstadoOrden.EN_REVISION_TECNICA),
				mecanico, EstadoRevision.PENDIENTE).getOrden().getId()).session(Sesiones.como(jefe))).andReturn());
		assertThat(form).contains("maxlength=\"500\"");
	}

	@Test
	void elClienteNoVeLaObservacionInternaDelJefe() throws Exception {
		mvc.perform(post("/jefe/revisiones/" + orden.getId() + "/devolver").session(Sesiones.como(jefe)).param("observacion", "El mecánico se equivocó de pieza"));
		Usuario cliente = orden.getVehiculo().getCliente().getUsuario();
		String body = Sesiones.cuerpo(mvc.perform(get("/cliente/ordenes/" + orden.getId()).session(Sesiones.como(cliente)))
				.andExpect(status().isOk()).andReturn());
		assertThat(body).doesNotContain("El mecánico se equivocó de pieza").doesNotContain("se equivoc");
	}

	@Test
	void noSeRevisaDosVeces() throws Exception {
		mvc.perform(post("/jefe/revisiones/" + orden.getId() + "/aprobar").session(Sesiones.como(jefe)));
		mvc.perform(post("/jefe/revisiones/" + orden.getId() + "/aprobar").session(Sesiones.como(jefe)))
				.andExpect(redirectedUrl("/jefe/revisiones/" + orden.getId())).andExpect(flash().attributeExists("error"));
		mvc.perform(post("/jefe/revisiones/" + orden.getId() + "/devolver").session(Sesiones.como(jefe)).param("observacion", "Tarde"))
				.andExpect(redirectedUrl("/jefe/revisiones/" + orden.getId())).andExpect(flash().attributeExists("error"));
		assertThat(historialDe(orden)).hasSize(1);
		assertThat(diagnosticos.findById(diagnostico.getId()).orElseThrow().getEstadoRevision()).isEqualTo(EstadoRevision.APROBADO);
	}

	@Test
	void listaSoloMuestraOrdenesEnRevisionYElDetalleLaCotizacion() throws Exception {
		OrdenTrabajo enDiagnostico = fx.ordenAsignada(mecanico, EstadoOrden.EN_DIAGNOSTICO);
		String lista = Sesiones.cuerpo(mvc.perform(get("/jefe/revisiones").session(Sesiones.como(jefe))).andExpect(status().isOk()).andReturn());
		assertThat(lista).contains(orden.getNumeroOrden()).doesNotContain(enDiagnostico.getNumeroOrden());
		String detalle = Sesiones.cuerpo(mvc.perform(get("/jefe/revisiones/" + orden.getId()).session(Sesiones.como(jefe)))
				.andExpect(status().isOk()).andReturn());
		assertThat(detalle).contains("Pastillas delanteras gastadas").contains("214.200").contains("/aprobar").contains("/devolver");
		mvc.perform(get("/jefe/revisiones/9999999").session(Sesiones.como(jefe))).andExpect(status().isNotFound());
	}

	@Test
	void menuDelJefeYPermisos() throws Exception {
		String inicio = Sesiones.cuerpo(mvc.perform(get("/inicio").session(Sesiones.como(RolNombre.JEFE_TALLER))).andReturn());
		assertThat(inicio).contains("/jefe/revisiones").doesNotContain("estarán disponibles");
		mvc.perform(get("/jefe/revisiones").session(Sesiones.como(RolNombre.MECANICO))).andExpect(status().isForbidden());
		mvc.perform(post("/jefe/revisiones/" + orden.getId() + "/aprobar").session(Sesiones.como(RolNombre.CLIENTE))).andExpect(status().isForbidden());
		assertThat(ordenes.findById(orden.getId()).orElseThrow().getEstado()).isEqualTo(EstadoOrden.EN_REVISION_TECNICA);
	}
}
