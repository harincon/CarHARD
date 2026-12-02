package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.EstadoRevision;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.model.Diagnostico;
import co.edu.uts.carhard.repository.DiagnosticoRepository;

/** HU-18: descarga del PDF de diagnóstico generado con OpenPDF. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DiagnosticoPdfTest {

	@Autowired MockMvc mvc;
	@Autowired DiagnosticoRepository diagnosticos;
	@Autowired Fixtures fx;

	private Usuario mecanico;
	private OrdenTrabajo orden;
	private Usuario cliente;

	@BeforeEach
	void datos() {
		mecanico = fx.usuario(RolNombre.MECANICO);
		orden = fx.ordenAsignada(mecanico, EstadoOrden.ESPERANDO_APROBACION);
		cliente = orden.getVehiculo().getCliente().getUsuario();
	}

	private String url(OrdenTrabajo o) {
		return "/ordenes/" + o.getId() + "/diagnostico.pdf";
	}

	private MvcResult pdf(OrdenTrabajo o, MockHttpSession sesion) throws Exception {
		return mvc.perform(get(url(o)).session(sesion)).andExpect(status().isOk()).andReturn();
	}

	private String texto(MvcResult r) throws Exception {
		byte[] bytes = r.getResponse().getContentAsByteArray();
		PdfReader reader = new PdfReader(bytes);
		PdfTextExtractor extractor = new PdfTextExtractor(reader);
		StringBuilder sb = new StringBuilder();
		for (int i = 1; i <= reader.getNumberOfPages(); i++) {
			sb.append(extractor.getTextFromPage(i)).append('\n');
		}
		reader.close();
		return sb.toString();
	}

	@Test
	void descargaElPdfDelDiagnosticoAprobado() throws Exception {
		Diagnostico d = fx.diagnostico(orden, mecanico, EstadoRevision.APROBADO);
		MvcResult r = pdf(orden, Sesiones.como(cliente));
		assertThat(r.getResponse().getContentType()).startsWith("application/pdf");
		assertThat(r.getResponse().getHeader("Content-Disposition")).contains("attachment").contains("filename=\"Diagnostico_" + d.getSerial() + ".pdf\"");
		byte[] bytes = r.getResponse().getContentAsByteArray();
		assertThat(new String(bytes, 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");
		assertThat(bytes.length).isGreaterThan(1000);
	}

	@Test
	void elPdfTraeLosDatosPedidos() throws Exception {
		Diagnostico d = fx.diagnostico(orden, mecanico, EstadoRevision.APROBADO);
		String t = texto(pdf(orden, Sesiones.como(mecanico)));
		assertThat(t).contains("DIAGNÓSTICO").contains(d.getSerial())
				.contains(orden.getVehiculo().getCliente().getNombres()).contains(orden.getVehiculo().getCliente().getDocumento())
				.contains(orden.getVehiculo().getPlaca()).contains("Mazda")
				.contains("Motivo de prueba").contains("Pastillas delanteras gastadas")
				.contains("Pastillas de freno").contains("Mano de obra frenos")
				.contains("180.000").contains("34.200").contains("214.200")
				.contains("Firma del mecánico").contains("Firma del jefe de taller").contains("Firma del cliente");
	}

	@Test
	void elClienteSoloRecibeElDiagnosticoAprobado() throws Exception {
		Diagnostico d = fx.diagnostico(orden, mecanico, EstadoRevision.PENDIENTE);
		mvc.perform(get(url(orden)).session(Sesiones.como(cliente))).andExpect(status().isNotFound());
		d.setEstadoRevision(EstadoRevision.APROBADO);
		diagnosticos.saveAndFlush(d);
		pdf(orden, Sesiones.como(cliente));
		Usuario otro = fx.cliente().getUsuario();
		mvc.perform(get(url(orden)).session(Sesiones.como(otro))).andExpect(status().isForbidden());
	}

	@Test
	void laObservacionInternaDelJefeSoloVaEnElPdfDelPersonal() throws Exception {
		OrdenTrabajo devuelta = fx.ordenAsignada(mecanico, EstadoOrden.EN_DIAGNOSTICO);
		Diagnostico d = fx.diagnostico(devuelta, mecanico, EstadoRevision.DEVUELTO);
		d.setObservacionJefe("Texto interno del jefe");
		diagnosticos.saveAndFlush(d);
		assertThat(texto(pdf(devuelta, Sesiones.como(mecanico)))).contains("Texto interno del jefe");
		assertThat(texto(pdf(devuelta, Sesiones.como(RolNombre.JEFE_TALLER)))).contains("Texto interno del jefe");
		mvc.perform(get(url(devuelta)).session(Sesiones.como(devuelta.getVehiculo().getCliente().getUsuario()))).andExpect(status().isNotFound());

		fx.diagnostico(orden, mecanico, EstadoRevision.APROBADO);
		assertThat(texto(pdf(orden, Sesiones.como(cliente)))).doesNotContain("Texto interno del jefe").doesNotContain("Observación del jefe");
	}

	@Test
	void elPersonalRecibeElDiagnosticoMasReciente() throws Exception {
		Diagnostico viejo = fx.diagnostico(orden, mecanico, EstadoRevision.DEVUELTO);
		Diagnostico nuevo = fx.diagnostico(orden, mecanico, EstadoRevision.PENDIENTE);
		for (MockHttpSession s : new MockHttpSession[] { Sesiones.como(mecanico), Sesiones.como(RolNombre.JEFE_TALLER), Sesiones.como(RolNombre.RECEPCIONISTA) }) {
			String t = texto(pdf(orden, s));
			assertThat(t).contains(nuevo.getSerial()).doesNotContain(viejo.getSerial());
		}
	}

	@Test
	void permisosPorRol() throws Exception {
		fx.diagnostico(orden, mecanico, EstadoRevision.APROBADO);
		Usuario otroMecanico = fx.usuario(RolNombre.MECANICO);
		mvc.perform(get(url(orden)).session(Sesiones.como(otroMecanico))).andExpect(status().isForbidden());
		mvc.perform(get(url(orden)).session(Sesiones.como(RolNombre.ADMIN))).andExpect(status().isForbidden());
		mvc.perform(get(url(orden))).andExpect(redirectedUrl("/login"));
		pdf(orden, Sesiones.como(mecanico));
		pdf(orden, Sesiones.como(RolNombre.JEFE_TALLER));
		pdf(orden, Sesiones.como(RolNombre.RECEPCIONISTA));
	}

	@Test
	void ordenSinDiagnosticoOInexistenteDa404() throws Exception {
		mvc.perform(get(url(orden)).session(Sesiones.como(mecanico))).andExpect(status().isNotFound());
		mvc.perform(get("/ordenes/9999999/diagnostico.pdf").session(Sesiones.como(RolNombre.JEFE_TALLER))).andExpect(status().isNotFound());
		mvc.perform(get("/ordenes/abc/diagnostico.pdf").session(Sesiones.como(RolNombre.JEFE_TALLER))).andExpect(status().isNotFound());
	}

	@Test
	void losBotonesAparecenSegunElRol() throws Exception {
		String enlace = "/ordenes/" + orden.getId() + "/diagnostico.pdf";
		assertThat(Sesiones.cuerpo(mvc.perform(get("/mecanico/ordenes/" + orden.getId()).session(Sesiones.como(mecanico))).andReturn())).doesNotContain(enlace);
		Diagnostico d = fx.diagnostico(orden, mecanico, EstadoRevision.PENDIENTE);
		assertThat(Sesiones.cuerpo(mvc.perform(get("/mecanico/ordenes/" + orden.getId()).session(Sesiones.como(mecanico))).andReturn())).contains(enlace).contains("Descargar PDF");
		assertThat(Sesiones.cuerpo(mvc.perform(get("/jefe/revisiones/" + orden.getId()).session(Sesiones.como(RolNombre.JEFE_TALLER))).andReturn())).contains(enlace);
		assertThat(Sesiones.cuerpo(mvc.perform(get("/recepcion/ordenes/" + orden.getId()).session(Sesiones.como(RolNombre.RECEPCIONISTA))).andReturn())).contains(enlace);
		assertThat(Sesiones.cuerpo(mvc.perform(get("/cliente/ordenes/" + orden.getId()).session(Sesiones.como(cliente))).andReturn())).doesNotContain(enlace);
		d.setEstadoRevision(EstadoRevision.APROBADO);
		diagnosticos.saveAndFlush(d);
		assertThat(Sesiones.cuerpo(mvc.perform(get("/cliente/ordenes/" + orden.getId()).session(Sesiones.como(cliente))).andReturn())).contains(enlace);
	}
}
