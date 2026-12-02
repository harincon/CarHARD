package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;

/** HU-24: búsqueda de órdenes por placa o número con parámetros nombrados (sin inyección SQL). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class BusquedaOrdenesTest {

	private static final String[] LISTAS = { "/recepcion/ordenes", "/admin/ordenes", "/jefe/ordenes" };
	private static final RolNombre[] ROLES = { RolNombre.RECEPCIONISTA, RolNombre.ADMIN, RolNombre.JEFE_TALLER };

	@Autowired MockMvc mvc;
	@Autowired OrdenTrabajoRepository ordenes;
	@Autowired Fixtures fx;

	private OrdenTrabajo o1;
	private OrdenTrabajo o2;

	@BeforeEach
	void datos() {
		Usuario mecanico = fx.usuario(RolNombre.MECANICO);
		o1 = fx.ordenAsignada(mecanico, EstadoOrden.EN_PRUEBA_DE_RUTA);
		o2 = fx.ordenAsignada(mecanico, EstadoOrden.EN_REVISION_TECNICA);
	}

	private String buscar(int i, String q) throws Exception {
		return Sesiones.cuerpo(mvc.perform(get(LISTAS[i]).param("q", q).session(Sesiones.como(ROLES[i]))).andExpect(status().isOk()).andReturn());
	}

	@Test
	void buscaPorPlacaExactaParcialYSinImportarMayusculas() throws Exception {
		String placa = o1.getVehiculo().getPlaca();
		for (int i = 0; i < LISTAS.length; i++) {
			for (String q : new String[] { placa.toLowerCase(), "  " + placa + " ", placa.substring(1) }) {
				String body = buscar(i, q);
				assertThat(body).as(LISTAS[i] + " q=" + q).contains(o1.getNumeroOrden()).doesNotContain(o2.getNumeroOrden());
			}
		}
	}

	@Test
	void buscaPorNumeroDeOrden() throws Exception {
		for (int i = 0; i < LISTAS.length; i++) {
			String body = buscar(i, o2.getNumeroOrden().toLowerCase());
			assertThat(body).as(LISTAS[i]).contains(o2.getNumeroOrden()).doesNotContain(o1.getNumeroOrden());
		}
	}

	@Test
	void sinCoincidenciasMuestraMensaje() throws Exception {
		for (int i = 0; i < LISTAS.length; i++) {
			assertThat(buscar(i, "ZZZ-NO-EXISTE")).contains("No se encontraron órdenes");
		}
	}

	@Test
	void textoMaliciosoSeTrataComoTexto() throws Exception {
		long antes = ordenes.count();
		for (int i = 0; i < LISTAS.length; i++) {
			for (String q : new String[] { "' OR '1'='1", "'; DROP TABLE ordenes_trabajo;--", "\" OR 1=1 --", "x') UNION SELECT * FROM usuarios --" }) {
				String body = buscar(i, q);
				assertThat(body).as(LISTAS[i] + " q=" + q).doesNotContain(o1.getNumeroOrden()).doesNotContain(o2.getNumeroOrden())
						.contains("No se encontraron órdenes");
			}
		}
		assertThat(ordenes.count()).isEqualTo(antes);
	}

	@Test
	void comodinesSonTextoLiteral() throws Exception {
		for (int i = 0; i < LISTAS.length; i++) {
			for (String q : new String[] { "%", "_", "!", "%%", "P_", "\\" }) {
				assertThat(buscar(i, q)).as(LISTAS[i] + " q=" + q).doesNotContain(o1.getNumeroOrden()).doesNotContain(o2.getNumeroOrden());
			}
		}
	}

	@Test
	void terminoLargoNoDaError() throws Exception {
		for (int i = 0; i < LISTAS.length; i++) {
			assertThat(buscar(i, "A".repeat(500))).contains("No se encontraron órdenes");
		}
	}

	@Test
	void elTerminoSeMuestraEscapado() throws Exception {
		for (int i = 0; i < LISTAS.length; i++) {
			assertThat(buscar(i, "\"><script>alert(1)</script>")).doesNotContain("<script>alert(1)");
		}
	}

	@Test
	void vacioListaTodas() throws Exception {
		for (int i = 0; i < LISTAS.length; i++) {
			assertThat(buscar(i, "")).contains(o1.getNumeroOrden()).contains(o2.getNumeroOrden());
			assertThat(Sesiones.cuerpo(mvc.perform(get(LISTAS[i]).session(Sesiones.como(ROLES[i]))).andReturn())).contains(o1.getNumeroOrden());
		}
	}

	@Test
	void permisos() throws Exception {
		for (String lista : LISTAS) {
			mvc.perform(get(lista).session(Sesiones.como(RolNombre.MECANICO))).andExpect(status().isForbidden());
			mvc.perform(get(lista).session(Sesiones.como(RolNombre.CLIENTE))).andExpect(status().isForbidden());
		}
		mvc.perform(get("/admin/ordenes").session(Sesiones.como(RolNombre.RECEPCIONISTA))).andExpect(status().isForbidden());
		mvc.perform(get("/jefe/ordenes").session(Sesiones.como(RolNombre.ADMIN))).andExpect(status().isForbidden());
		String detalle = Sesiones.cuerpo(mvc.perform(get("/admin/ordenes/" + o1.getId()).session(Sesiones.como(RolNombre.ADMIN))).andExpect(status().isOk()).andReturn());
		assertThat(detalle).contains(o1.getNumeroOrden()).contains(o1.getVehiculo().getPlaca());
		mvc.perform(get("/admin/ordenes/9999999").session(Sesiones.como(RolNombre.ADMIN))).andExpect(status().isNotFound());
		mvc.perform(get("/admin/ordenes/abc").session(Sesiones.como(RolNombre.ADMIN))).andExpect(status().isNotFound());
	}

	@Test
	void elJefeEnlazaSegunElEstadoYElMenuTieneOrdenes() throws Exception {
		String body = buscar(2, "");
		assertThat(body).contains("/jefe/pruebas-ruta/" + o1.getId()).contains("/jefe/revisiones/" + o2.getId());
		assertThat(Sesiones.cuerpo(mvc.perform(get("/inicio").session(Sesiones.como(RolNombre.ADMIN))).andReturn())).contains("/admin/ordenes");
		assertThat(Sesiones.cuerpo(mvc.perform(get("/inicio").session(Sesiones.como(RolNombre.JEFE_TALLER))).andReturn())).contains("/jefe/ordenes");
	}
}
