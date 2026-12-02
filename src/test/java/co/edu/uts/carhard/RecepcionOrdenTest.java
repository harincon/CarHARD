package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.Year;
import java.util.List;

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

import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.HistorialEstado;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.model.Vehiculo;
import co.edu.uts.carhard.repository.HistorialEstadoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RecepcionOrdenTest {

	static final String ACTIVA = "El vehículo ya tiene una orden activa";

	@Autowired MockMvc mvc;
	@Autowired OrdenTrabajoRepository ordenes;
	@Autowired HistorialEstadoRepository historial;
	@Autowired Fixtures fx;

	private Usuario recep;
	private MockHttpSession sesion() {
		if (recep == null) {
			recep = fx.usuario(RolNombre.RECEPCIONISTA);
		}
		return Sesiones.como(recep);
	}

	private MockHttpServletRequestBuilder abrir(Object idVehiculo, String motivo) {
		return post("/recepcion/ordenes").session(sesion()).param("idVehiculo", String.valueOf(idVehiculo)).param("motivoIngreso", motivo);
	}

	private String prefijo() {
		return "OT-" + Year.now().getValue() + "-";
	}

	@Test
	void abrirOrdenCreaNumeroOtAnioNnnnEnRecibido() throws Exception {
		Vehiculo v = fx.vehiculo(fx.cliente());
		mvc.perform(abrir(v.getId(), "Suena raro al frenar")).andExpect(redirectedUrl("/recepcion/ordenes"));
		OrdenTrabajo o = ordenes.findAll().stream().filter(x -> x.getVehiculo().getId().equals(v.getId())).findFirst().orElseThrow();
		assertThat(o.getNumeroOrden()).isEqualTo(prefijo() + "0001");
		assertThat(o.getEstado()).isEqualTo(EstadoOrden.RECIBIDO);
		assertThat(o.getMotivoIngreso()).isEqualTo("Suena raro al frenar");
		assertThat(o.getRecepcionista().getId()).isEqualTo(recep.getId());
		assertThat(o.getMecanico()).isNull();
		assertThat(o.getFechaIngreso()).isNotNull();
		assertThat(o.getFechaEntrega()).isNull();
	}

	@Test
	void abrirOrdenRegistraElHistorialInicial() throws Exception {
		Vehiculo v = fx.vehiculo(fx.cliente());
		mvc.perform(abrir(v.getId(), "Falla el motor"));
		OrdenTrabajo o = ordenes.findAll().get(0);
		List<HistorialEstado> h = historial.findByOrdenIdOrderByFechaHoraAscIdAsc(o.getId());
		assertThat(h).hasSize(1);
		assertThat(h.get(0).getEstadoAnterior()).isNull();
		assertThat(h.get(0).getEstadoNuevo()).isEqualTo(EstadoOrden.RECIBIDO);
		assertThat(h.get(0).getUsuario().getId()).isEqualTo(recep.getId());
		assertThat(h.get(0).getFechaHora()).isNotNull();
	}

	@Test
	void segundaOrdenDeOtroVehiculoIncrementaElNumero() throws Exception {
		mvc.perform(abrir(fx.vehiculo(fx.cliente()).getId(), "Uno"));
		mvc.perform(abrir(fx.vehiculo(fx.cliente()).getId(), "Dos"));
		assertThat(ordenes.findAll()).extracting(OrdenTrabajo::getNumeroOrden).containsExactlyInAnyOrder(prefijo() + "0001", prefijo() + "0002");
	}

	@Test
	void laNumeracionContinuaDelMaximoDelAnioEIgnoraOtrosAnios() throws Exception {
		Vehiculo viejo = fx.vehiculo(fx.cliente());
		Usuario r = fx.usuario(RolNombre.RECEPCIONISTA);
		fx.orden(viejo, r, EstadoOrden.ENTREGADO, prefijo() + "0009");
		fx.orden(fx.vehiculo(fx.cliente()), r, EstadoOrden.ENTREGADO, "OT-1999-0500");
		mvc.perform(abrir(fx.vehiculo(fx.cliente()).getId(), "Nueva"));
		assertThat(ordenes.findAll()).extracting(OrdenTrabajo::getNumeroOrden).contains(prefijo() + "0010");
	}

	@Test
	void segundaOrdenParaElMismoVehiculoSeBloquea() throws Exception {
		Vehiculo v = fx.vehiculo(fx.cliente());
		mvc.perform(abrir(v.getId(), "Primera")).andExpect(redirectedUrl("/recepcion/ordenes"));
		long antes = ordenes.count();
		MvcResult r = mvc.perform(abrir(v.getId(), "Segunda")).andExpect(status().isOk()).andExpect(view().name("recepcion/ordenes/form"))
				.andExpect(model().attributeHasFieldErrors("form", "idVehiculo")).andReturn();
		assertThat(Sesiones.cuerpo(r)).contains(ACTIVA);
		assertThat(ordenes.count()).isEqualTo(antes);
	}

	@Test
	void vehiculoConOrdenEntregadaPermiteNuevaOrden() throws Exception {
		Vehiculo v = fx.vehiculo(fx.cliente());
		fx.orden(v, fx.usuario(RolNombre.RECEPCIONISTA), EstadoOrden.ENTREGADO, prefijo() + "0001");
		mvc.perform(abrir(v.getId(), "Otra vez")).andExpect(redirectedUrl("/recepcion/ordenes"));
		assertThat(ordenes.findAll()).hasSize(2);
	}

	@Test
	void vehiculoConOrdenCerradaSinRepararPermiteNuevaOrden() throws Exception {
		Vehiculo v = fx.vehiculo(fx.cliente());
		fx.orden(v, fx.usuario(RolNombre.RECEPCIONISTA), EstadoOrden.CERRADA_SIN_REPARAR, prefijo() + "0001");
		mvc.perform(abrir(v.getId(), "Reconsideró")).andExpect(redirectedUrl("/recepcion/ordenes"));
		assertThat(ordenes.findAll()).hasSize(2);
	}

	@Test
	void motivoVacioOSoloEspaciosDaError() throws Exception {
		Vehiculo v = fx.vehiculo(fx.cliente());
		mvc.perform(abrir(v.getId(), "")).andExpect(model().attributeHasFieldErrors("form", "motivoIngreso"));
		mvc.perform(abrir(v.getId(), "     ")).andExpect(model().attributeHasFieldErrors("form", "motivoIngreso"));
		assertThat(ordenes.count()).isZero();
	}

	@Test
	void motivoDe600CaracteresDaErrorDeCampo() throws Exception {
		Vehiculo v = fx.vehiculo(fx.cliente());
		mvc.perform(abrir(v.getId(), "M".repeat(600))).andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "motivoIngreso"));
		mvc.perform(abrir(v.getId(), "M".repeat(500))).andExpect(redirectedUrl("/recepcion/ordenes"));
	}

	@Test
	void vehiculoInexistenteOCorrompidoDaErrorDeCampoNoMas500() throws Exception {
		mvc.perform(abrir(9999999, "Motivo")).andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "idVehiculo"));
		mvc.perform(abrir("abc", "Motivo")).andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "idVehiculo"));
		mvc.perform(post("/recepcion/ordenes").session(sesion()).param("motivoIngreso", "Motivo")).andExpect(model().attributeHasFieldErrors("form", "idVehiculo"));
		assertThat(ordenes.count()).isZero();
	}

	@Test
	void listaYFormularioSeRenderizan() throws Exception {
		Vehiculo v = fx.vehiculo(fx.cliente());
		mvc.perform(abrir(v.getId(), "Para la lista"));
		MvcResult lista = mvc.perform(get("/recepcion/ordenes").session(sesion())).andExpect(status().isOk()).andReturn();
		assertThat(Sesiones.cuerpo(lista)).contains(prefijo() + "0001").contains(v.getPlaca()).contains("Recibido");
		Vehiculo otro = fx.vehiculo(fx.cliente());
		MvcResult form = mvc.perform(get("/recepcion/ordenes/nueva").session(sesion())).andExpect(status().isOk()).andReturn();
		assertThat(Sesiones.cuerpo(form)).contains(otro.getPlaca()).contains(otro.getCliente().getNombres());
	}

	@Test
	void soloLaRecepcionistaAccedeAEstasRutas() throws Exception {
		mvc.perform(get("/recepcion/ordenes").session(Sesiones.como(RolNombre.MECANICO))).andExpect(status().isForbidden());
		mvc.perform(post("/recepcion/ordenes").session(Sesiones.como(RolNombre.CLIENTE)).param("idVehiculo", "1").param("motivoIngreso", "x"))
				.andExpect(status().isForbidden());
	}
}
