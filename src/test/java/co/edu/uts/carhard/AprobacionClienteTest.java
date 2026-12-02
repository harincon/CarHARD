package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.Cliente;
import co.edu.uts.carhard.model.Cotizacion;
import co.edu.uts.carhard.model.Diagnostico;
import co.edu.uts.carhard.model.EstadoCotizacion;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.EstadoRevision;
import co.edu.uts.carhard.model.HistorialEstado;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.CotizacionRepository;
import co.edu.uts.carhard.repository.HistorialEstadoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;

/** HU-15: el cliente aprueba (pasa a reparación) o rechaza (se cierra sin reparar) la cotización. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AprobacionClienteTest {

	@Autowired MockMvc mvc;
	@Autowired OrdenTrabajoRepository ordenes;
	@Autowired CotizacionRepository cotizaciones;
	@Autowired HistorialEstadoRepository historial;
	@Autowired Fixtures fx;

	private Cliente cliente;
	private OrdenTrabajo orden;
	private Diagnostico diagnostico;

	@BeforeEach
	void datos() {
		cliente = fx.cliente();
		Usuario mecanico = fx.usuario(RolNombre.MECANICO);
		orden = fx.ordenAsignada(fx.vehiculo(cliente), mecanico, EstadoOrden.ESPERANDO_APROBACION);
		diagnostico = fx.diagnostico(orden, mecanico, EstadoRevision.APROBADO);
	}

	private Cotizacion cotizacion() {
		return cotizaciones.findByDiagnosticoId(diagnostico.getId()).orElseThrow();
	}

	private List<HistorialEstado> historialDe() {
		return historial.findByOrdenIdOrderByFechaHoraAscIdAsc(orden.getId());
	}

	@Test
	void aprobarPasaAEnReparacion() throws Exception {
		assertThat(cotizacion().getTotal()).isEqualByComparingTo("214200");
		mvc.perform(post("/cliente/ordenes/" + orden.getId() + "/aprobar").session(Sesiones.como(cliente.getUsuario())))
				.andExpect(redirectedUrl("/cliente/ordenes/" + orden.getId())).andExpect(flash().attributeExists("ok"));
		assertThat(cotizacion().getEstado()).isEqualTo(EstadoCotizacion.APROBADA);
		assertThat(cotizacion().getFechaRespuesta()).isNotNull();
		assertThat(ordenes.findById(orden.getId()).orElseThrow().getEstado()).isEqualTo(EstadoOrden.EN_REPARACION);
		List<HistorialEstado> h = historialDe();
		assertThat(h).extracting(HistorialEstado::getEstadoNuevo).containsExactly(EstadoOrden.EN_REPARACION);
		assertThat(h.get(0).getUsuario().getId()).isEqualTo(cliente.getUsuario().getId());
	}

	@Test
	void rechazarCierraSinRepararYElVehiculoPuedeVolver() throws Exception {
		mvc.perform(post("/cliente/ordenes/" + orden.getId() + "/rechazar").session(Sesiones.como(cliente.getUsuario())))
				.andExpect(redirectedUrl("/cliente/ordenes/" + orden.getId())).andExpect(flash().attributeExists("ok"));
		assertThat(cotizacion().getEstado()).isEqualTo(EstadoCotizacion.RECHAZADA);
		assertThat(cotizacion().getFechaRespuesta()).isNotNull();
		assertThat(ordenes.findById(orden.getId()).orElseThrow().getEstado()).isEqualTo(EstadoOrden.CERRADA_SIN_REPARAR);
		assertThat(historialDe()).extracting(HistorialEstado::getEstadoNuevo).containsExactly(EstadoOrden.CERRADA_SIN_REPARAR);
		assertThat(ordenes.existsByVehiculoIdAndEstadoNotIn(orden.getVehiculo().getId(), EstadoOrden.FINALES)).isFalse();
	}

	@Test
	void dobleClicNoDuplica() throws Exception {
		mvc.perform(post("/cliente/ordenes/" + orden.getId() + "/aprobar").session(Sesiones.como(cliente.getUsuario())));
		mvc.perform(post("/cliente/ordenes/" + orden.getId() + "/aprobar").session(Sesiones.como(cliente.getUsuario())))
				.andExpect(redirectedUrl("/cliente/ordenes/" + orden.getId())).andExpect(flash().attributeExists("error"));
		mvc.perform(post("/cliente/ordenes/" + orden.getId() + "/rechazar").session(Sesiones.como(cliente.getUsuario())))
				.andExpect(flash().attributeExists("error"));
		assertThat(historialDe()).hasSize(1);
		assertThat(cotizacion().getEstado()).isEqualTo(EstadoCotizacion.APROBADA);
		assertThat(ordenes.findById(orden.getId()).orElseThrow().getEstado()).isEqualTo(EstadoOrden.EN_REPARACION);
	}

	@Test
	void ordenAjenaDa403() throws Exception {
		Cliente otro = fx.cliente();
		mvc.perform(post("/cliente/ordenes/" + orden.getId() + "/aprobar").session(Sesiones.como(otro.getUsuario()))).andExpect(status().isForbidden());
		mvc.perform(post("/cliente/ordenes/" + orden.getId() + "/rechazar").session(Sesiones.como(otro.getUsuario()))).andExpect(status().isForbidden());
		assertThat(cotizacion().getEstado()).isEqualTo(EstadoCotizacion.PENDIENTE);
		assertThat(ordenes.findById(orden.getId()).orElseThrow().getEstado()).isEqualTo(EstadoOrden.ESPERANDO_APROBACION);
	}

	@Test
	void fueraDeEsperandoAprobacionSeRechaza() throws Exception {
		OrdenTrabajo enDiagnostico = fx.ordenAsignada(fx.vehiculo(cliente), fx.usuario(RolNombre.MECANICO), EstadoOrden.EN_DIAGNOSTICO);
		mvc.perform(post("/cliente/ordenes/" + enDiagnostico.getId() + "/aprobar").session(Sesiones.como(cliente.getUsuario())))
				.andExpect(redirectedUrl("/cliente/ordenes/" + enDiagnostico.getId())).andExpect(flash().attributeExists("error"));
		assertThat(ordenes.findById(enDiagnostico.getId()).orElseThrow().getEstado()).isEqualTo(EstadoOrden.EN_DIAGNOSTICO);
	}

	@Test
	void losBotonesSoloAparecenMientrasEsperaRespuesta() throws Exception {
		String antes = Sesiones.cuerpo(mvc.perform(get("/cliente/ordenes/" + orden.getId()).session(Sesiones.como(cliente.getUsuario()))).andReturn());
		assertThat(antes).contains("/cliente/ordenes/" + orden.getId() + "/aprobar").contains("/cliente/ordenes/" + orden.getId() + "/rechazar");
		mvc.perform(post("/cliente/ordenes/" + orden.getId() + "/aprobar").session(Sesiones.como(cliente.getUsuario())));
		String despues = Sesiones.cuerpo(mvc.perform(get("/cliente/ordenes/" + orden.getId()).session(Sesiones.como(cliente.getUsuario()))).andReturn());
		assertThat(despues).doesNotContain("/aprobar").contains("En reparación");
	}
}
