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
import co.edu.uts.carhard.model.PruebaRuta;
import co.edu.uts.carhard.model.ResultadoPrueba;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.HistorialEstadoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;
import co.edu.uts.carhard.repository.PruebaRutaRepository;

/** HU-19: el Jefe de Taller aprueba la prueba de ruta (LISTO) o la devuelve con observación (EN_REPARACION). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PruebaRutaTest {

	@Autowired MockMvc mvc;
	@Autowired OrdenTrabajoRepository ordenes;
	@Autowired PruebaRutaRepository pruebas;
	@Autowired HistorialEstadoRepository historial;
	@Autowired Fixtures fx;

	private Usuario jefe;
	private Usuario mecanico;
	private OrdenTrabajo orden;

	@BeforeEach
	void datos() {
		jefe = fx.usuario(RolNombre.JEFE_TALLER);
		mecanico = fx.usuario(RolNombre.MECANICO);
		orden = fx.ordenAsignada(mecanico, EstadoOrden.EN_PRUEBA_DE_RUTA);
	}

	private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder aprobar(OrdenTrabajo o, String obs) {
		return post("/jefe/pruebas-ruta/" + o.getId() + "/aprobar").session(Sesiones.como(jefe)).param("observaciones", obs);
	}

	private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder devolver(OrdenTrabajo o, String obs) {
		return post("/jefe/pruebas-ruta/" + o.getId() + "/devolver").session(Sesiones.como(jefe)).param("observacion", obs);
	}

	private List<HistorialEstado> historialDe(OrdenTrabajo o) {
		return historial.findByOrdenIdOrderByFechaHoraAscIdAsc(o.getId());
	}

	private EstadoOrden estado(OrdenTrabajo o) {
		return ordenes.findById(o.getId()).orElseThrow().getEstado();
	}

	@Test
	void aprobarPasaAListo() throws Exception {
		mvc.perform(aprobar(orden, "")).andExpect(redirectedUrl("/jefe/pruebas-ruta")).andExpect(flash().attributeExists("ok"));
		PruebaRuta p = pruebas.findByOrdenIdOrderByFechaDescIdDesc(orden.getId()).get(0);
		assertThat(p.getResultado()).isEqualTo(ResultadoPrueba.APROBADA);
		assertThat(p.getJefe().getId()).isEqualTo(jefe.getId());
		assertThat(p.getFecha()).isNotNull();
		assertThat(estado(orden)).isEqualTo(EstadoOrden.LISTO);
		List<HistorialEstado> h = historialDe(orden);
		assertThat(h).extracting(HistorialEstado::getEstadoNuevo).containsExactly(EstadoOrden.LISTO);
		assertThat(h.get(0).getEstadoAnterior()).isEqualTo(EstadoOrden.EN_PRUEBA_DE_RUTA);
		assertThat(h.get(0).getUsuario().getId()).isEqualTo(jefe.getId());
	}

	@Test
	void devolverConObservacionRegresaAReparacionYElMecanicoLaVe() throws Exception {
		mvc.perform(devolver(orden, "El carro frena de lado")).andExpect(redirectedUrl("/jefe/pruebas-ruta"))
				.andExpect(flash().attributeExists("ok"));
		PruebaRuta p = pruebas.findByOrdenIdOrderByFechaDescIdDesc(orden.getId()).get(0);
		assertThat(p.getResultado()).isEqualTo(ResultadoPrueba.DEVUELTA);
		assertThat(p.getObservaciones()).isEqualTo("El carro frena de lado");
		assertThat(estado(orden)).isEqualTo(EstadoOrden.EN_REPARACION);
		assertThat(historialDe(orden)).extracting(HistorialEstado::getEstadoNuevo).containsExactly(EstadoOrden.EN_REPARACION);

		String body = Sesiones.cuerpo(mvc.perform(get("/mecanico/ordenes/" + orden.getId()).session(Sesiones.como(mecanico)))
				.andExpect(status().isOk()).andReturn());
		assertThat(body).contains("Observación de la prueba de ruta").contains("El carro frena de lado");
	}

	@Test
	void devolverSinObservacionDaErrorDeValidacion() throws Exception {
		for (String obs : new String[] { "", "   " }) {
			mvc.perform(devolver(orden, obs)).andExpect(status().isOk()).andExpect(view().name("jefe/pruebas-ruta/detalle"))
					.andExpect(model().attributeHasFieldErrors("devolucion", "observacion"));
		}
		assertThat(estado(orden)).isEqualTo(EstadoOrden.EN_PRUEBA_DE_RUTA);
		assertThat(pruebas.findByOrdenIdOrderByFechaDescIdDesc(orden.getId())).isEmpty();
		assertThat(historialDe(orden)).isEmpty();
	}

	@Test
	void observacionDeQuinientosCaracteresSeGuardaYLaDeQuinientosUnaDaError() throws Exception {
		String larga = "O".repeat(500);
		mvc.perform(aprobar(orden, larga)).andExpect(redirectedUrl("/jefe/pruebas-ruta"));
		assertThat(pruebas.findByOrdenIdOrderByFechaDescIdDesc(orden.getId()).get(0).getObservaciones()).isEqualTo(larga);
		assertThat(historialDe(orden).get(0).getNota()).doesNotContain("OOOOOOOOOO");

		OrdenTrabajo otra = fx.ordenAsignada(mecanico, EstadoOrden.EN_PRUEBA_DE_RUTA);
		mvc.perform(devolver(otra, larga)).andExpect(redirectedUrl("/jefe/pruebas-ruta"));
		assertThat(historialDe(otra).get(0).getNota()).doesNotContain("OOOOOOOOOO");

		OrdenTrabajo tercera = fx.ordenAsignada(mecanico, EstadoOrden.EN_PRUEBA_DE_RUTA);
		mvc.perform(aprobar(tercera, "O".repeat(501))).andExpect(status().isOk())
				.andExpect(model().attributeHasFieldErrors("prueba", "observaciones"));
		mvc.perform(devolver(tercera, "O".repeat(501))).andExpect(status().isOk())
				.andExpect(model().attributeHasFieldErrors("devolucion", "observacion"));
		assertThat(estado(tercera)).isEqualTo(EstadoOrden.EN_PRUEBA_DE_RUTA);
	}

	@Test
	void elClienteNoVeLaObservacionInterna() throws Exception {
		mvc.perform(devolver(orden, "Texto interno del jefe"));
		Usuario cliente = orden.getVehiculo().getCliente().getUsuario();
		String body = Sesiones.cuerpo(mvc.perform(get("/cliente/ordenes/" + orden.getId()).session(Sesiones.como(cliente)))
				.andExpect(status().isOk()).andReturn());
		assertThat(body).doesNotContain("Texto interno del jefe").contains("Prueba de ruta devuelta");
	}

	@Test
	void noSeRevisaDosVeces() throws Exception {
		mvc.perform(aprobar(orden, ""));
		mvc.perform(aprobar(orden, "")).andExpect(redirectedUrl("/jefe/pruebas-ruta/" + orden.getId())).andExpect(flash().attributeExists("error"));
		mvc.perform(devolver(orden, "Tarde")).andExpect(redirectedUrl("/jefe/pruebas-ruta/" + orden.getId())).andExpect(flash().attributeExists("error"));
		assertThat(historialDe(orden)).hasSize(1);
		assertThat(pruebas.findByOrdenIdOrderByFechaDescIdDesc(orden.getId())).hasSize(1);
		assertThat(estado(orden)).isEqualTo(EstadoOrden.LISTO);
	}

	@Test
	void listaSoloMuestraOrdenesEnPruebaDeRutaYElDetalleSusDatos() throws Exception {
		OrdenTrabajo enDiagnostico = fx.ordenAsignada(mecanico, EstadoOrden.EN_DIAGNOSTICO);
		String lista = Sesiones.cuerpo(mvc.perform(get("/jefe/pruebas-ruta").session(Sesiones.como(jefe))).andExpect(status().isOk()).andReturn());
		assertThat(lista).contains(orden.getNumeroOrden()).doesNotContain(enDiagnostico.getNumeroOrden());
		String detalle = Sesiones.cuerpo(mvc.perform(get("/jefe/pruebas-ruta/" + orden.getId()).session(Sesiones.como(jefe)))
				.andExpect(status().isOk()).andReturn());
		assertThat(detalle).contains(orden.getNumeroOrden()).contains("/aprobar").contains("/devolver");
		mvc.perform(get("/jefe/pruebas-ruta/9999999").session(Sesiones.como(jefe))).andExpect(status().isNotFound());
		mvc.perform(get("/jefe/pruebas-ruta/abc").session(Sesiones.como(jefe))).andExpect(status().isNotFound());
	}

	@Test
	void permisosYMenu() throws Exception {
		mvc.perform(get("/jefe/pruebas-ruta").session(Sesiones.como(RolNombre.MECANICO))).andExpect(status().isForbidden());
		mvc.perform(get("/jefe/pruebas-ruta").session(Sesiones.como(RolNombre.CLIENTE))).andExpect(status().isForbidden());
		mvc.perform(post("/jefe/pruebas-ruta/" + orden.getId() + "/aprobar").session(Sesiones.como(RolNombre.RECEPCIONISTA))).andExpect(status().isForbidden());
		assertThat(estado(orden)).isEqualTo(EstadoOrden.EN_PRUEBA_DE_RUTA);
		String inicio = Sesiones.cuerpo(mvc.perform(get("/inicio").session(Sesiones.como(jefe))).andReturn());
		assertThat(inicio).contains("/jefe/pruebas-ruta");
	}
}
