package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.Cotizacion;
import co.edu.uts.carhard.model.Diagnostico;
import co.edu.uts.carhard.model.EstadoCotizacion;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.EstadoRevision;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.CotizacionRepository;

/** HU-22: dashboard del administrador (conteos por estado y por mecánico, valor aprobado del mes). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DashboardAdminTest {

	@Autowired MockMvc mvc;
	@Autowired CotizacionRepository cotizaciones;
	@Autowired Fixtures fx;

	private String pagina() throws Exception {
		return Sesiones.cuerpo(mvc.perform(get("/admin/dashboard").session(Sesiones.como(RolNombre.ADMIN))).andExpect(status().isOk()).andReturn());
	}

	/** Valor numérico del atributo data-<atributo> de la etiqueta que lleva data-<clave>="<valor>". */
	private static long dato(String html, String clave, String valor, String atributo) {
		Matcher tag = Pattern.compile("<[^>]*data-" + clave + "=\"" + Pattern.quote(valor) + "\"[^>]*>").matcher(html);
		assertThat(tag.find()).as("etiqueta con data-" + clave + "=" + valor).isTrue();
		Matcher n = Pattern.compile("data-" + atributo + "=\"(\\d+)\"").matcher(tag.group());
		assertThat(n.find()).as("data-" + atributo + " en " + tag.group()).isTrue();
		return Long.parseLong(n.group(1));
	}

	private long conteo(String html, EstadoOrden e) {
		return dato(html, "estado", e.name(), "conteo");
	}

	private long valorMes(String html) {
		Matcher m = Pattern.compile("data-valor-mes=\"(\\d+)\"").matcher(html);
		assertThat(m.find()).isTrue();
		return Long.parseLong(m.group(1));
	}

	/** Cotización con el total y estado indicados, respondida en la fecha dada. */
	private void cotizacion(Usuario mecanico, String total, EstadoCotizacion estado, LocalDateTime respuesta) {
		OrdenTrabajo o = fx.ordenAsignada(mecanico, EstadoOrden.EN_REPARACION);
		Diagnostico d = fx.diagnostico(o, mecanico, EstadoRevision.APROBADO);
		Cotizacion c = cotizaciones.findByDiagnosticoId(d.getId()).orElseThrow();
		c.setTotal(new BigDecimal(total));
		c.setEstado(estado);
		c.setFechaRespuesta(respuesta);
		cotizaciones.saveAndFlush(c);
	}

	@Test
	void cadaEstadoMuestraSuConteoExacto() throws Exception {
		String antes = pagina();
		for (EstadoOrden e : EstadoOrden.values()) {
			assertThat(antes).as("tarjeta de " + e).contains("data-estado=\"" + e.name() + "\"");
		}
		long recibidos = conteo(antes, EstadoOrden.RECIBIDO);
		long listos = conteo(antes, EstadoOrden.LISTO);
		long total = dato(antes, "total", "ordenes", "conteo");

		Usuario mecanico = fx.usuario(RolNombre.MECANICO);
		fx.ordenAsignada(mecanico, EstadoOrden.RECIBIDO);
		fx.ordenAsignada(mecanico, EstadoOrden.RECIBIDO);
		fx.ordenAsignada(mecanico, EstadoOrden.LISTO);

		String despues = pagina();
		assertThat(conteo(despues, EstadoOrden.RECIBIDO)).isEqualTo(recibidos + 2);
		assertThat(conteo(despues, EstadoOrden.LISTO)).isEqualTo(listos + 1);
		assertThat(dato(despues, "total", "ordenes", "conteo")).isEqualTo(total + 3);
		assertThat(conteo(despues, EstadoOrden.ENTREGADO)).isEqualTo(conteo(antes, EstadoOrden.ENTREGADO));
	}

	@Test
	void porMecanicoMuestraLasOrdenesAsignadas() throws Exception {
		Usuario mecanico = fx.usuario(RolNombre.MECANICO);
		for (int i = 0; i < 3; i++) {
			fx.ordenAsignada(mecanico, EstadoOrden.EN_DIAGNOSTICO);
		}
		assertThat(dato(pagina(), "mecanico", mecanico.getNombreCompleto(), "conteo")).isEqualTo(3);
	}

	@Test
	void elValorDelMesSumaSoloAprobadasDelMes() throws Exception {
		long antes = valorMes(pagina());
		Usuario mecanico = fx.usuario(RolNombre.MECANICO);
		LocalDateTime ahora = LocalDateTime.now();
		cotizacion(mecanico, "214200.00", EstadoCotizacion.APROBADA, ahora);
		cotizacion(mecanico, "100000.00", EstadoCotizacion.APROBADA, ahora);
		cotizacion(mecanico, "999999.00", EstadoCotizacion.APROBADA, ahora.minusMonths(1));
		cotizacion(mecanico, "888888.00", EstadoCotizacion.PENDIENTE, null);
		cotizacion(mecanico, "777777.00", EstadoCotizacion.RECHAZADA, ahora);

		String despues = pagina();
		assertThat(valorMes(despues)).isEqualTo(antes + 314200);
		assertThat(despues).contains("$" + String.format(java.util.Locale.ROOT, "%,d", antes + 314200).replace(',', '.'));
	}

	@Test
	void losTotalesNoCambianConDatosDeOtroMes() throws Exception {
		long antes = valorMes(pagina());
		Usuario mecanico = fx.usuario(RolNombre.MECANICO);
		cotizacion(mecanico, "500000.00", EstadoCotizacion.APROBADA, LocalDateTime.now().minusMonths(2));
		cotizacion(mecanico, "500000.00", EstadoCotizacion.APROBADA, LocalDateTime.now().plusMonths(1));
		assertThat(valorMes(pagina())).isEqualTo(antes);
	}

	@Test
	void soloElAdmin() throws Exception {
		for (RolNombre rol : new RolNombre[] { RolNombre.RECEPCIONISTA, RolNombre.JEFE_TALLER, RolNombre.MECANICO, RolNombre.CLIENTE }) {
			mvc.perform(get("/admin/dashboard").session(Sesiones.como(rol))).andExpect(status().isForbidden());
		}
		mvc.perform(get("/admin/dashboard")).andExpect(status().is3xxRedirection());
	}

	@Test
	void menuYTarjeta() throws Exception {
		String inicio = Sesiones.cuerpo(mvc.perform(get("/inicio").session(Sesiones.como(RolNombre.ADMIN))).andReturn());
		assertThat(inicio).contains("/admin/dashboard").contains("Dashboard");
		assertThat(Sesiones.cuerpo(mvc.perform(get("/inicio").session(Sesiones.como(RolNombre.JEFE_TALLER))).andReturn())).doesNotContain("/admin/dashboard");
	}
}
