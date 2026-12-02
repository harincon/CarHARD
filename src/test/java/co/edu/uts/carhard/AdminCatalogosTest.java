package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.Repuesto;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Servicio;
import co.edu.uts.carhard.repository.RepuestoRepository;
import co.edu.uts.carhard.repository.ServicioRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminCatalogosTest {

	@Autowired MockMvc mvc;
	@Autowired ServicioRepository servicios;
	@Autowired RepuestoRepository repuestos;

	private MockHttpSession admin() {
		return Sesiones.como(RolNombre.ADMIN);
	}

	private MockHttpServletRequestBuilder crearServicio(String nombre, String precio) {
		return post("/admin/servicios").session(admin()).param("nombre", nombre).param("descripcion", "Detalle").param("precioBase", precio);
	}

	private MockHttpServletRequestBuilder crearRepuesto(String codigo, String nombre, String precio, String stock) {
		return post("/admin/repuestos").session(admin()).param("codigo", codigo).param("nombre", nombre)
				.param("precioUnitario", precio).param("stock", stock);
	}

	// ---------- Servicios (HU-03) ----------

	@Test
	void crearServicioNuevoQuedaActivoConSuPrecioBase() throws Exception {
		mvc.perform(crearServicio("Revisión eléctrica", "90000")).andExpect(redirectedUrl("/admin/servicios"));
		Servicio s = servicios.findAll().stream().filter(x -> x.getNombre().equals("Revisión eléctrica")).findFirst().orElseThrow();
		assertThat(s.isActivo()).isTrue();
		assertThat(s.getPrecioBase()).isEqualByComparingTo(new BigDecimal("90000"));
	}

	@Test
	void servicioDesactivadoNoApareceEnActivosYSePuedeReactivar() throws Exception {
		mvc.perform(crearServicio("Revisión eléctrica", "90000"));
		Servicio s = servicios.findAll().stream().filter(x -> x.getNombre().equals("Revisión eléctrica")).findFirst().orElseThrow();
		assertThat(servicios.findByActivoTrueOrderByNombre()).extracting(Servicio::getNombre).contains("Revisión eléctrica");

		mvc.perform(post("/admin/servicios/" + s.getId() + "/inactivar").session(admin())).andExpect(redirectedUrl("/admin/servicios"));
		assertThat(servicios.findByActivoTrueOrderByNombre()).extracting(Servicio::getNombre).doesNotContain("Revisión eléctrica");
		assertThat(servicios.findById(s.getId())).isPresent();

		mvc.perform(post("/admin/servicios/" + s.getId() + "/activar").session(admin())).andExpect(redirectedUrl("/admin/servicios"));
		assertThat(servicios.findByActivoTrueOrderByNombre()).extracting(Servicio::getNombre).contains("Revisión eléctrica");
	}

	@Test
	void servicioDuplicadoOPrecioInvalidoDaErrorDeCampo() throws Exception {
		long antes = servicios.count();
		mvc.perform(crearServicio("  CAMBIO DE ACEITE ", "80000")).andExpect(status().isOk())
				.andExpect(view().name("admin/servicios/form")).andExpect(model().attributeHasFieldErrors("form", "nombre"));
		for (String precio : new String[] { "0", "-5", "abc", "99999999999", "10.505" }) {
			mvc.perform(crearServicio("Servicio " + precio, precio)).andExpect(status().isOk())
					.andExpect(model().attributeHasFieldErrors("form", "precioBase"));
		}
		assertThat(servicios.count()).isEqualTo(antes);
	}

	@Test
	void editarServicioCambiaPrecioYNoPermiteNombreDeOtro() throws Exception {
		Servicio s = servicios.findAll().stream().filter(x -> x.getNombre().equals("Frenos")).findFirst().orElseThrow();
		mvc.perform(post("/admin/servicios/" + s.getId()).session(admin()).param("nombre", "Frenos").param("descripcion", "x").param("precioBase", "65000"))
				.andExpect(redirectedUrl("/admin/servicios"));
		assertThat(servicios.findById(s.getId()).orElseThrow().getPrecioBase()).isEqualByComparingTo(new BigDecimal("65000"));
		mvc.perform(post("/admin/servicios/" + s.getId()).session(admin()).param("nombre", "cambio de aceite").param("precioBase", "65000"))
				.andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "nombre"));
	}

	@Test
	void servicioConNombreMasLargoQueLaColumnaDaErrorDeCampo() throws Exception {
		mvc.perform(crearServicio("S".repeat(150), "1000")).andExpect(status().isOk())
				.andExpect(model().attributeHasFieldErrors("form", "nombre"));
	}

	// ---------- Repuestos (HU-04) ----------

	@Test
	void crearRepuestoPastillasA120000Stock10() throws Exception {
		mvc.perform(crearRepuesto("rep-100 ", "Pastillas de freno", "120000", "10")).andExpect(redirectedUrl("/admin/repuestos"));
		Repuesto r = repuestos.findAll().stream().filter(x -> x.getCodigo().equals("REP-100")).findFirst().orElseThrow();
		assertThat(r.getPrecioUnitario()).isEqualByComparingTo(new BigDecimal("120000"));
		assertThat(r.getStock()).isEqualTo(10);
		assertThat(r.isActivo()).isTrue();
	}

	@Test
	void repuestoConCodigoRepetidoMuestraErrorDeAlerta() throws Exception {
		mvc.perform(crearRepuesto("REP-100", "Pastillas de freno", "120000", "10"));
		long antes = repuestos.count();
		MvcResult r = mvc.perform(crearRepuesto("rep-100 ", "Otras pastillas", "100000", "5")).andExpect(status().isOk())
				.andExpect(model().attributeHasFieldErrors("form", "codigo")).andReturn();
		assertThat(Sesiones.cuerpo(r)).contains("El código ya existe");
		assertThat(repuestos.count()).isEqualTo(antes);
	}

	@Test
	void repuestoConStockOPrecioInvalidosDaError() throws Exception {
		mvc.perform(crearRepuesto("REP-200", "Filtro", "50000", "-1")).andExpect(model().attributeHasFieldErrors("form", "stock"));
		mvc.perform(crearRepuesto("REP-201", "Filtro", "-1", "5")).andExpect(model().attributeHasFieldErrors("form", "precioUnitario"));
		mvc.perform(crearRepuesto("REP-202", "Filtro", "0", "5")).andExpect(model().attributeHasFieldErrors("form", "precioUnitario"));
		mvc.perform(crearRepuesto("REP-203", "Filtro", "5", "abc")).andExpect(model().attributeHasFieldErrors("form", "stock"));
		mvc.perform(crearRepuesto("REP 204!", "Filtro", "5", "5")).andExpect(model().attributeHasFieldErrors("form", "codigo"));
		assertThat(repuestos.existsByCodigo("REP-200")).isFalse();
		assertThat(repuestos.existsByCodigo("REP-203")).isFalse();
	}

	@Test
	void repuestoConNombreMasLargoQueLaColumnaDaErrorDeCampo() throws Exception {
		mvc.perform(crearRepuesto("REP-300", "N".repeat(150), "5000", "5")).andExpect(status().isOk())
				.andExpect(model().attributeHasFieldErrors("form", "nombre"));
		mvc.perform(crearRepuesto("C".repeat(40), "Filtro", "5000", "5")).andExpect(status().isOk())
				.andExpect(model().attributeHasFieldErrors("form", "codigo"));
	}

	@Test
	void editarYDesactivarRepuesto() throws Exception {
		Repuesto r = repuestos.findAll().stream().filter(x -> x.getCodigo().equals("REP-001")).findFirst().orElseThrow();
		mvc.perform(post("/admin/repuestos/" + r.getId()).session(admin()).param("codigo", "REP-001").param("nombre", "Pastillas cerámicas")
				.param("precioUnitario", "130000").param("stock", "8")).andExpect(redirectedUrl("/admin/repuestos"));
		Repuesto editado = repuestos.findById(r.getId()).orElseThrow();
		assertThat(editado.getNombre()).isEqualTo("Pastillas cerámicas");
		assertThat(editado.getStock()).isEqualTo(8);
		mvc.perform(post("/admin/repuestos/" + r.getId()).session(admin()).param("codigo", "rep-002").param("nombre", "x")
				.param("precioUnitario", "1").param("stock", "1")).andExpect(status().isOk())
				.andExpect(model().attributeHasFieldErrors("form", "codigo"));
		mvc.perform(post("/admin/repuestos/" + r.getId() + "/inactivar").session(admin())).andExpect(redirectedUrl("/admin/repuestos"));
		assertThat(repuestos.findByActivoTrueOrderByNombre()).extracting(Repuesto::getCodigo).doesNotContain("REP-001");
	}

	// ---------- Comunes ----------

	@Test
	void idInexistenteOCorrompidoDa404() throws Exception {
		for (String base : new String[] { "/admin/servicios/", "/admin/repuestos/" }) {
			mvc.perform(get(base + "9999999/editar").session(admin())).andExpect(status().isNotFound());
			mvc.perform(get(base + "abc/editar").session(admin())).andExpect(status().isNotFound());
			mvc.perform(post(base + "9999999/inactivar").session(admin())).andExpect(status().isNotFound());
			mvc.perform(post(base + "9999999").session(admin()).param("nombre", "x").param("codigo", "X1").param("precioBase", "1")
					.param("precioUnitario", "1").param("stock", "1")).andExpect(status().isNotFound());
		}
	}

	@Test
	void listasYFormulariosSeRenderizan() throws Exception {
		Servicio s = servicios.findAll().get(0);
		Repuesto r = repuestos.findAll().get(0);
		for (String url : new String[] { "/admin/servicios", "/admin/servicios/nuevo", "/admin/servicios/" + s.getId() + "/editar",
				"/admin/repuestos", "/admin/repuestos/nuevo", "/admin/repuestos/" + r.getId() + "/editar" }) {
			mvc.perform(get(url).session(admin())).andExpect(status().isOk());
		}
		MvcResult lista = mvc.perform(get("/admin/repuestos").session(admin())).andReturn();
		assertThat(Sesiones.cuerpo(lista)).contains("REP-001");
	}

	@Test
	void soloElAdminAccedeALosCatalogos() throws Exception {
		mvc.perform(get("/admin/servicios").session(Sesiones.como(RolNombre.RECEPCIONISTA))).andExpect(status().isForbidden());
		mvc.perform(get("/admin/repuestos").session(Sesiones.como(RolNombre.MECANICO))).andExpect(status().isForbidden());
	}
}
