package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;
import java.time.Year;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.Cotizacion;
import co.edu.uts.carhard.model.DetalleCotizacion;
import co.edu.uts.carhard.model.Diagnostico;
import co.edu.uts.carhard.model.EstadoCotizacion;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.EstadoRevision;
import co.edu.uts.carhard.model.HistorialEstado;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.Repuesto;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.TipoDetalle;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.CotizacionRepository;
import co.edu.uts.carhard.repository.DetalleCotizacionRepository;
import co.edu.uts.carhard.repository.DiagnosticoRepository;
import co.edu.uts.carhard.repository.HistorialEstadoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;
import co.edu.uts.carhard.repository.RepuestoRepository;

/** HU-11 y HU-12: el mecánico registra el diagnóstico con su cotización y la orden pasa a revisión técnica. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DiagnosticoCotizacionTest {

	@Autowired MockMvc mvc;
	@Autowired OrdenTrabajoRepository ordenes;
	@Autowired DiagnosticoRepository diagnosticos;
	@Autowired CotizacionRepository cotizaciones;
	@Autowired DetalleCotizacionRepository detalles;
	@Autowired HistorialEstadoRepository historial;
	@Autowired RepuestoRepository repuestos;
	@Autowired Fixtures fx;

	private Usuario mecanico;
	private OrdenTrabajo orden;
	private Repuesto pastillas;

	@BeforeEach
	void datos() {
		mecanico = fx.usuario(RolNombre.MECANICO);
		orden = ordenAsignada(mecanico, EstadoOrden.EN_DIAGNOSTICO);
		pastillas = repuestos.findAll().stream().filter(r -> r.getCodigo().equals("REP-001")).findFirst().orElseThrow();
	}

	private OrdenTrabajo ordenAsignada(Usuario m, EstadoOrden estado) {
		OrdenTrabajo o = fx.orden(fx.vehiculo(fx.cliente()), fx.usuario(RolNombre.RECEPCIONISTA), estado, "OT-TEST-" + Fixtures.siguiente());
		o.setMecanico(m);
		return ordenes.saveAndFlush(o);
	}

	private MockHttpServletRequestBuilder enviar(OrdenTrabajo o, String hallazgos) {
		return post("/mecanico/ordenes/" + o.getId() + "/diagnostico").session(Sesiones.como(mecanico)).param("hallazgos", hallazgos);
	}

	/** Cotización del ejemplo de la especificación: pastillas $120.000 x1 + mano de obra $60.000. */
	private MockHttpServletRequestBuilder ejemploFrenos(OrdenTrabajo o) {
		return enviar(o, "Pastillas delanteras gastadas al 90 %")
				.param("lineas[0].tipo", "REPUESTO").param("lineas[0].idRepuesto", String.valueOf(pastillas.getId())).param("lineas[0].cantidad", "1")
				.param("lineas[1].tipo", "MANO_OBRA").param("lineas[1].descripcion", "Mano de obra frenos").param("lineas[1].valor", "60000")
				.param("lineas[1].cantidad", "1");
	}

	private List<Diagnostico> diagnosticosDe(OrdenTrabajo o) {
		return diagnosticos.findByOrdenIdOrderByFechaDescIdDesc(o.getId());
	}

	@Test
	void registrarDiagnosticoCreaSerialYPasaARevision() throws Exception {
		mvc.perform(ejemploFrenos(orden)).andExpect(redirectedUrl("/mecanico/ordenes/" + orden.getId())).andExpect(flash().attributeExists("ok"));
		Diagnostico d = diagnosticosDe(orden).get(0);
		assertThat(d.getSerial()).isEqualTo("DX-" + Year.now().getValue() + "-0001");
		assertThat(d.getEstadoRevision()).isEqualTo(EstadoRevision.PENDIENTE);
		assertThat(d.getHallazgos()).isEqualTo("Pastillas delanteras gastadas al 90 %");
		assertThat(d.getMecanico().getId()).isEqualTo(mecanico.getId());
		assertThat(ordenes.findById(orden.getId()).orElseThrow().getEstado()).isEqualTo(EstadoOrden.EN_REVISION_TECNICA);
		List<HistorialEstado> h = historial.findByOrdenIdOrderByFechaHoraAscIdAsc(orden.getId());
		assertThat(h).extracting(HistorialEstado::getEstadoNuevo).containsExactly(EstadoOrden.EN_REVISION_TECNICA);
		assertThat(h.get(0).getEstadoAnterior()).isEqualTo(EstadoOrden.EN_DIAGNOSTICO);
	}

	@Test
	void cotizacionCopiaPreciosYCalculaIva() throws Exception {
		mvc.perform(ejemploFrenos(orden));
		Cotizacion c = cotizaciones.findByDiagnosticoId(diagnosticosDe(orden).get(0).getId()).orElseThrow();
		assertThat(c.getSubtotal()).isEqualByComparingTo("180000");
		assertThat(c.getPorcentajeIva()).isEqualByComparingTo("19");
		assertThat(c.getTotal().subtract(c.getSubtotal())).isEqualByComparingTo("34200");
		assertThat(c.getTotal()).isEqualByComparingTo("214200");
		assertThat(c.getEstado()).isEqualTo(EstadoCotizacion.PENDIENTE);
		List<DetalleCotizacion> ds = detalles.findByCotizacionIdOrderById(c.getId());
		assertThat(ds).hasSize(2);
		assertThat(ds.get(0).getTipo()).isEqualTo(TipoDetalle.REPUESTO);
		assertThat(ds.get(0).getDescripcion()).isEqualTo("Pastillas de freno");
		assertThat(ds.get(0).getValorUnitario()).isEqualByComparingTo("120000");
		assertThat(ds.get(0).getRepuesto().getId()).isEqualTo(pastillas.getId());
		assertThat(ds.get(1).getTipo()).isEqualTo(TipoDetalle.MANO_OBRA);
		assertThat(ds.get(1).getValorUnitario()).isEqualByComparingTo("60000");
	}

	@Test
	void elPrecioEnviadoPorElFormularioSeIgnora() throws Exception {
		mvc.perform(enviar(orden, "Frenos").param("lineas[0].tipo", "REPUESTO").param("lineas[0].idRepuesto", String.valueOf(pastillas.getId()))
				.param("lineas[0].valor", "1").param("lineas[0].cantidad", "2"));
		Cotizacion c = cotizaciones.findByDiagnosticoId(diagnosticosDe(orden).get(0).getId()).orElseThrow();
		assertThat(detalles.findByCotizacionIdOrderById(c.getId()).get(0).getValorUnitario()).isEqualByComparingTo("120000");
		assertThat(c.getSubtotal()).isEqualByComparingTo("240000");
	}

	@Test
	void lineasInvalidasSeRechazan() throws Exception {
		Repuesto inactivo = new Repuesto();
		inactivo.setCodigo("REP-INACT-" + Fixtures.siguiente());
		inactivo.setNombre("Repuesto descontinuado");
		inactivo.setPrecioUnitario(new BigDecimal("1000"));
		inactivo.setStock(1);
		inactivo.setActivo(false);
		repuestos.saveAndFlush(inactivo);

		List<MockHttpServletRequestBuilder> casos = List.of(
				enviar(orden, "Sin líneas"),
				enviar(orden, "Repuesto inactivo").param("lineas[0].tipo", "REPUESTO").param("lineas[0].idRepuesto", String.valueOf(inactivo.getId())).param("lineas[0].cantidad", "1"),
				enviar(orden, "Servicio inexistente").param("lineas[0].tipo", "SERVICIO").param("lineas[0].idServicio", "9999999").param("lineas[0].cantidad", "1"),
				enviar(orden, "Cantidad cero").param("lineas[0].tipo", "REPUESTO").param("lineas[0].idRepuesto", String.valueOf(pastillas.getId())).param("lineas[0].cantidad", "0"),
				enviar(orden, "Cantidad negativa").param("lineas[0].tipo", "REPUESTO").param("lineas[0].idRepuesto", String.valueOf(pastillas.getId())).param("lineas[0].cantidad", "-2"),
				enviar(orden, "Mano de obra sin valor").param("lineas[0].tipo", "MANO_OBRA").param("lineas[0].descripcion", "Trabajo").param("lineas[0].cantidad", "1"),
				enviar(orden, "Mano de obra sin descripción").param("lineas[0].tipo", "MANO_OBRA").param("lineas[0].valor", "5000").param("lineas[0].cantidad", "1"));
		for (MockHttpServletRequestBuilder caso : casos) {
			mvc.perform(caso).andExpect(status().isOk()).andExpect(view().name("mecanico/ordenes/detalle"))
					.andExpect(model().attributeHasErrors("diagnostico"));
		}
		assertThat(diagnosticosDe(orden)).isEmpty();
		assertThat(ordenes.findById(orden.getId()).orElseThrow().getEstado()).isEqualTo(EstadoOrden.EN_DIAGNOSTICO);
	}

	@Test
	void hallazgosVaciosOLargosSeRechazan() throws Exception {
		for (String hallazgos : new String[] { "   ", "H".repeat(4001) }) {
			mvc.perform(enviar(orden, hallazgos).param("lineas[0].tipo", "REPUESTO").param("lineas[0].idRepuesto", String.valueOf(pastillas.getId()))
					.param("lineas[0].cantidad", "1")).andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("diagnostico", "hallazgos"));
		}
		assertThat(diagnosticosDe(orden)).isEmpty();
	}

	@Test
	void soloEnDiagnosticoYSoloOrdenPropia() throws Exception {
		OrdenTrabajo enRevision = ordenAsignada(mecanico, EstadoOrden.EN_REVISION_TECNICA);
		mvc.perform(ejemploFrenos(enRevision)).andExpect(redirectedUrl("/mecanico/ordenes/" + enRevision.getId())).andExpect(flash().attributeExists("error"));
		assertThat(diagnosticosDe(enRevision)).isEmpty();

		OrdenTrabajo ajena = ordenAsignada(fx.usuario(RolNombre.MECANICO), EstadoOrden.EN_DIAGNOSTICO);
		mvc.perform(ejemploFrenos(ajena)).andExpect(status().isForbidden());
		assertThat(diagnosticosDe(ajena)).isEmpty();
	}

	@Test
	void filasVaciasDelFormularioSeIgnoran() throws Exception {
		mvc.perform(enviar(orden, "Una sola línea").param("lineas[0].tipo", "").param("lineas[0].cantidad", "")
				.param("lineas[1].tipo", "REPUESTO").param("lineas[1].idRepuesto", String.valueOf(pastillas.getId())).param("lineas[1].cantidad", "1")
				.param("lineas[2].tipo", "").param("lineas[2].cantidad", "1")).andExpect(redirectedUrl("/mecanico/ordenes/" + orden.getId()));
		Cotizacion c = cotizaciones.findByDiagnosticoId(diagnosticosDe(orden).get(0).getId()).orElseThrow();
		assertThat(detalles.findByCotizacionIdOrderById(c.getId())).hasSize(1);
	}

	@Test
	void elFormularioSeMuestraSoloEnDiagnostico() throws Exception {
		String body = Sesiones.cuerpo(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
				.get("/mecanico/ordenes/" + orden.getId()).session(Sesiones.como(mecanico))).andExpect(status().isOk()).andReturn());
		assertThat(body).contains("/mecanico/ordenes/" + orden.getId() + "/diagnostico").contains("Pastillas de freno").contains("Enviar a revisión técnica");
	}

	// ---- HU-23: validaciones sin errores 500 ----

	@Test
	void unaManoDeObraEnormeDaErrorGlobalNoUn500() throws Exception {
		// 9.999.999.999 x 999: el subtotal no cabe en NUMERIC(12,2).
		mvc.perform(enviar(orden, "Total enorme").param("lineas[0].tipo", "MANO_OBRA").param("lineas[0].descripcion", "Trabajo")
				.param("lineas[0].valor", "9999999999").param("lineas[0].cantidad", "999"))
				.andExpect(status().isOk()).andExpect(view().name("mecanico/ordenes/detalle")).andExpect(model().attributeHasErrors("diagnostico"));
		// El subtotal cabe, pero con el IVA el total ya no cabe.
		mvc.perform(enviar(orden, "Total con IVA enorme").param("lineas[0].tipo", "MANO_OBRA").param("lineas[0].descripcion", "Trabajo")
				.param("lineas[0].valor", "9000000000").param("lineas[0].cantidad", "1"))
				.andExpect(status().isOk()).andExpect(model().attributeHasErrors("diagnostico"));
		assertThat(diagnosticosDe(orden)).isEmpty();
	}

	@Test
	void camposOcultosInvalidosNoBloquean() throws Exception {
		// Fila de repuesto con valor y descripcion basura en los campos que el formulario oculta.
		mvc.perform(enviar(orden, "Frenos").param("lineas[0].tipo", "REPUESTO").param("lineas[0].idRepuesto", String.valueOf(pastillas.getId()))
				.param("lineas[0].cantidad", "1").param("lineas[0].valor", "60.000").param("lineas[0].descripcion", "D".repeat(300)))
				.andExpect(redirectedUrl("/mecanico/ordenes/" + orden.getId()));
		assertThat(diagnosticosDe(orden)).hasSize(1);

		OrdenTrabajo otra = ordenAsignada(mecanico, EstadoOrden.EN_DIAGNOSTICO);
		mvc.perform(enviar(otra, "Frenos").param("lineas[0].tipo", "REPUESTO").param("lineas[0].idRepuesto", String.valueOf(pastillas.getId()))
				.param("lineas[0].cantidad", "1").param("lineas[0].valor", "abc"))
				.andExpect(redirectedUrl("/mecanico/ordenes/" + otra.getId()));
	}

	@Test
	void elValorDeLaManoDeObraDebeIrSinPuntosNiComas() throws Exception {
		for (String valor : new String[] { "60.000", "60,000", "abc", "-5", "0" }) {
			String cuerpo = Sesiones.cuerpo(mvc.perform(enviar(orden, "Frenos").param("lineas[0].tipo", "MANO_OBRA").param("lineas[0].descripcion", "Trabajo")
					.param("lineas[0].valor", valor).param("lineas[0].cantidad", "1"))
					.andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("diagnostico", "lineas[0].valor")).andReturn());
			assertThat(cuerpo).as("valor " + valor).contains("sin puntos ni comas");
		}
		assertThat(diagnosticosDe(orden)).isEmpty();
	}

	@Test
	void elFormularioSinFilasVuelveConTres() throws Exception {
		mvc.perform(enviar(orden, "Sin líneas")).andExpect(status().isOk()).andExpect(model().attributeHasErrors("diagnostico"))
				.andExpect(result -> assertThat(((co.edu.uts.carhard.form.DiagnosticoForm) result.getModelAndView().getModel().get("diagnostico")).getLineas())
						.hasSizeGreaterThanOrEqualTo(3));
	}

	@Test
	void indicesDeLineaManipuladosNoDan500() throws Exception {
		for (String indice : new String[] { "300", "-1", "99999999999", "abc" }) {
			int estado = mvc.perform(enviar(orden, "x").param("lineas[" + indice + "].tipo", "MANO_OBRA")).andReturn().getResponse().getStatus();
			assertThat(estado).as("lineas[" + indice + "]").isLessThan(500);
		}
		assertThat(diagnosticosDe(orden)).isEmpty();
	}
}
