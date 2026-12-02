package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.LinkedHashMap;
import java.util.Map;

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

import co.edu.uts.carhard.model.Cliente;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Vehiculo;
import co.edu.uts.carhard.repository.VehiculoRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RecepcionVehiculoTest {

	@Autowired MockMvc mvc;
	@Autowired VehiculoRepository vehiculos;
	@Autowired Fixtures fx;

	private MockHttpSession recepcionista() {
		return Sesiones.como(RolNombre.RECEPCIONISTA);
	}

	private MockHttpServletRequestBuilder crear(Cliente c, String placa) {
		return crear(c, placa, Map.of());
	}

	/** Los valores de {@code cambios} reemplazan a los valores validos por defecto. */
	private MockHttpServletRequestBuilder crear(Cliente c, String placa, Map<String, String> cambios) {
		Map<String, String> campos = new LinkedHashMap<>();
		campos.put("placa", placa);
		campos.put("marca", "Chevrolet");
		campos.put("modelo", "Spark");
		campos.put("anio", "2018");
		campos.put("color", "Rojo");
		campos.put("vin", "VIN123");
		campos.put("kilometraje", "45000");
		campos.putAll(cambios);
		MockHttpServletRequestBuilder req = post("/recepcion/clientes/" + c.getId() + "/vehiculos").session(recepcionista());
		campos.forEach(req::param);
		return req;
	}

	private MockHttpServletRequestBuilder editar(Vehiculo v, String placa) {
		return post("/recepcion/vehiculos/" + v.getId()).session(recepcionista()).param("placa", placa)
				.param("marca", "Chevrolet").param("modelo", "Spark").param("anio", "2018").param("color", "Azul")
				.param("vin", "VIN123").param("kilometraje", "46000");
	}

	@Test
	void clienteConCamionetaPuedeRegistrarSegundoCarro() throws Exception {
		Cliente c = fx.cliente();
		fx.vehiculo(c);
		mvc.perform(crear(c, "XYZ789")).andExpect(redirectedUrl("/recepcion/clientes/" + c.getId()));
		assertThat(vehiculos.findByClienteIdOrderByPlaca(c.getId())).hasSize(2).extracting(Vehiculo::getPlaca).contains("XYZ789");
	}

	@Test
	void elVehiculoSiempreQuedaConElClienteDeLaUrl() throws Exception {
		Cliente c = fx.cliente();
		Cliente otro = fx.cliente();
		mvc.perform(crear(c, "XYZ789").param("idCliente", String.valueOf(otro.getId())).param("cliente", String.valueOf(otro.getId())))
				.andExpect(redirectedUrl("/recepcion/clientes/" + c.getId()));
		assertThat(vehiculos.findByClienteIdOrderByPlaca(c.getId())).hasSize(1);
		assertThat(vehiculos.findByClienteIdOrderByPlaca(otro.getId())).isEmpty();
	}

	@Test
	void placaRepetidaSeRechaza() throws Exception {
		Cliente c = fx.cliente();
		Vehiculo existente = fx.vehiculo(c);
		long antes = vehiculos.count();
		mvc.perform(crear(c, existente.getPlaca())).andExpect(status().isOk()).andExpect(view().name("recepcion/vehiculos/form"))
				.andExpect(model().attributeHasFieldErrors("form", "placa"));
		assertThat(vehiculos.count()).isEqualTo(antes);
	}

	@Test
	void placaConMinusculasYEspaciosCuentaComoRepetida() throws Exception {
		Cliente c = fx.cliente();
		mvc.perform(crear(c, "ABC123")).andExpect(redirectedUrl("/recepcion/clientes/" + c.getId()));
		long antes = vehiculos.count();
		mvc.perform(crear(fx.cliente(), " abc123 ")).andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "placa"));
		assertThat(vehiculos.count()).isEqualTo(antes);
	}

	@Test
	void editarConservandoSuPropiaPlacaFunciona() throws Exception {
		Cliente c = fx.cliente();
		Vehiculo v = fx.vehiculo(c);
		mvc.perform(editar(v, v.getPlaca().toLowerCase())).andExpect(redirectedUrl("/recepcion/clientes/" + c.getId()));
		Vehiculo recargado = vehiculos.findById(v.getId()).orElseThrow();
		assertThat(recargado.getColor()).isEqualTo("Azul");
		assertThat(recargado.getKilometraje()).isEqualTo(46000);
		assertThat(recargado.getPlaca()).isEqualTo(v.getPlaca());
		assertThat(recargado.getCliente().getId()).isEqualTo(c.getId());
	}

	@Test
	void editarPlacaAUnaDeOtroVehiculoSeRechaza() throws Exception {
		Vehiculo a = fx.vehiculo(fx.cliente());
		Vehiculo b = fx.vehiculo(fx.cliente());
		mvc.perform(editar(a, b.getPlaca())).andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "placa"));
		assertThat(vehiculos.findById(a.getId()).orElseThrow().getPlaca()).isNotEqualTo(b.getPlaca());
	}

	@Test
	void anioKilometrajeYTextosInvalidosDanErrorDeCampo() throws Exception {
		Cliente c = fx.cliente();
		long antes = vehiculos.count();
		mvc.perform(crear(c, "AAA111", Map.of("anio", "1800"))).andExpect(model().attributeHasFieldErrors("form", "anio"));
		mvc.perform(crear(c, "AAA112", Map.of("anio", "2200"))).andExpect(model().attributeHasFieldErrors("form", "anio"));
		mvc.perform(crear(c, "AAA113", Map.of("anio", "abc"))).andExpect(model().attributeHasFieldErrors("form", "anio"));
		mvc.perform(crear(c, "AAA114", Map.of("kilometraje", "-5"))).andExpect(model().attributeHasFieldErrors("form", "kilometraje"));
		mvc.perform(crear(c, "AAA115", Map.of("marca", "M".repeat(100)))).andExpect(model().attributeHasFieldErrors("form", "marca"));
		mvc.perform(crear(c, "AAA116", Map.of("modelo", "   "))).andExpect(model().attributeHasFieldErrors("form", "modelo"));
		mvc.perform(crear(c, "AAA117", Map.of("vin", "V".repeat(40)))).andExpect(model().attributeHasFieldErrors("form", "vin"));
		mvc.perform(crear(c, "AB")).andExpect(model().attributeHasFieldErrors("form", "placa"));
		mvc.perform(crear(c, "AB C 12")).andExpect(model().attributeHasFieldErrors("form", "placa"));
		assertThat(vehiculos.count()).isEqualTo(antes);
	}

	@Test
	void clienteOVehiculoInexistenteDa404() throws Exception {
		mvc.perform(get("/recepcion/clientes/9999999/vehiculos/nuevo").session(recepcionista())).andExpect(status().isNotFound());
		mvc.perform(get("/recepcion/clientes/abc/vehiculos/nuevo").session(recepcionista())).andExpect(status().isNotFound());
		mvc.perform(post("/recepcion/clientes/9999999/vehiculos").session(recepcionista()).param("placa", "AAA999")).andExpect(status().isNotFound());
		mvc.perform(get("/recepcion/vehiculos/9999999/editar").session(recepcionista())).andExpect(status().isNotFound());
		mvc.perform(get("/recepcion/vehiculos/abc/editar").session(recepcionista())).andExpect(status().isNotFound());
		mvc.perform(post("/recepcion/vehiculos/9999999").session(recepcionista()).param("placa", "AAA999")).andExpect(status().isNotFound());
	}

	@Test
	void formulariosYDetalleDelClienteMuestranLosVehiculos() throws Exception {
		Cliente c = fx.cliente();
		Vehiculo v = fx.vehiculo(c);
		mvc.perform(get("/recepcion/clientes/" + c.getId() + "/vehiculos/nuevo").session(recepcionista())).andExpect(status().isOk());
		mvc.perform(get("/recepcion/vehiculos/" + v.getId() + "/editar").session(recepcionista())).andExpect(status().isOk());
		MvcResult detalle = mvc.perform(get("/recepcion/clientes/" + c.getId()).session(recepcionista())).andExpect(status().isOk()).andReturn();
		assertThat(Sesiones.cuerpo(detalle)).contains(v.getPlaca()).contains("/vehiculos/nuevo");
	}

	@Test
	void eliminarUnVehiculoSinOrdenesLoBorra() throws Exception {
		Cliente c = fx.cliente();
		Vehiculo v = fx.vehiculo(c);
		MvcResult detalle = mvc.perform(get("/recepcion/clientes/" + c.getId()).session(recepcionista())).andReturn();
		assertThat(Sesiones.cuerpo(detalle)).contains("/recepcion/vehiculos/" + v.getId() + "/eliminar");
		mvc.perform(post("/recepcion/vehiculos/" + v.getId() + "/eliminar").session(recepcionista()))
				.andExpect(redirectedUrl("/recepcion/clientes/" + c.getId())).andExpect(flash().attributeExists("ok"));
		assertThat(vehiculos.findById(v.getId())).isEmpty();
		assertThat(vehiculos.findByClienteIdOrderByPlaca(c.getId())).isEmpty();
	}

	@Test
	void noSeEliminaUnVehiculoConOrdenes() throws Exception {
		Cliente c = fx.cliente();
		Vehiculo v = fx.vehiculo(c);
		fx.orden(v, fx.usuario(RolNombre.RECEPCIONISTA), EstadoOrden.ENTREGADO, "OT-TEST-" + Fixtures.siguiente());
		mvc.perform(post("/recepcion/vehiculos/" + v.getId() + "/eliminar").session(recepcionista()))
				.andExpect(redirectedUrl("/recepcion/clientes/" + c.getId())).andExpect(flash().attributeExists("error"));
		assertThat(vehiculos.findById(v.getId())).isPresent();
	}

	@Test
	void eliminarVehiculoInexistenteDa404YSoloLaRecepcionistaPuede() throws Exception {
		mvc.perform(post("/recepcion/vehiculos/9999999/eliminar").session(recepcionista())).andExpect(status().isNotFound());
		Vehiculo v = fx.vehiculo(fx.cliente());
		mvc.perform(post("/recepcion/vehiculos/" + v.getId() + "/eliminar").session(Sesiones.como(RolNombre.MECANICO))).andExpect(status().isForbidden());
		assertThat(vehiculos.findById(v.getId())).isPresent();
	}

	@Test
	void soloLaRecepcionistaAccedeAEstasRutas() throws Exception {
		Cliente c = fx.cliente();
		mvc.perform(get("/recepcion/clientes/" + c.getId() + "/vehiculos/nuevo").session(Sesiones.como(RolNombre.CLIENTE))).andExpect(status().isForbidden());
		mvc.perform(post("/recepcion/vehiculos/1").session(Sesiones.como(RolNombre.MECANICO))).andExpect(status().isForbidden());
	}
}
