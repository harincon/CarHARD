package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import co.edu.uts.carhard.model.Cliente;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.EstadoRevision;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;

/**
 * HU-16 con peticiones simultáneas: un doble clic real (dos POST a la vez sobre la misma orden)
 * debe dejar un solo cambio de estado en el historial. No es transaccional (dos hilos con commits
 * reales); borra todo lo que crea.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TransicionesConcurrentesTest {

	private static final int RONDAS = 6;

	@Autowired MockMvc mvc;
	@Autowired Fixtures fx;
	@Autowired JdbcTemplate jdbc;

	private final List<Long> ordenesCreadas = new ArrayList<>();
	private final List<Long> usuariosCreados = new ArrayList<>();
	private final List<Long> clientesCreados = new ArrayList<>();

	@AfterEach
	void limpiar() {
		if (ordenesCreadas.isEmpty()) {
			return;
		}
		String ordenes = ordenesCreadas.stream().map(String::valueOf).collect(Collectors.joining(","));
		List<Long> vehiculos = jdbc.queryForList("select id_vehiculo from ordenes_trabajo where id_orden in (" + ordenes + ")", Long.class);
		usuariosCreados.addAll(jdbc.queryForList("select id_recepcionista from ordenes_trabajo where id_orden in (" + ordenes + ")", Long.class));
		jdbc.update("delete from detalles_cotizacion where id_cotizacion in (select c.id_cotizacion from cotizaciones c join diagnosticos d"
				+ " on d.id_diagnostico = c.id_diagnostico where d.id_orden in (" + ordenes + "))");
		jdbc.update("delete from cotizaciones where id_diagnostico in (select id_diagnostico from diagnosticos where id_orden in (" + ordenes + "))");
		jdbc.update("delete from diagnosticos where id_orden in (" + ordenes + ")");
		jdbc.update("delete from pruebas_ruta where id_orden in (" + ordenes + ")");
		jdbc.update("delete from historial_estados where id_orden in (" + ordenes + ")");
		jdbc.update("delete from ordenes_trabajo where id_orden in (" + ordenes + ")");
		vehiculos.forEach(v -> jdbc.update("delete from vehiculos where id_vehiculo = ?", v));
		clientesCreados.forEach(c -> jdbc.update("delete from clientes where id_cliente = ?", c));
		usuariosCreados.forEach(u -> jdbc.update("delete from usuarios where id_usuario = ?", u));
	}

	private Cliente cliente() {
		Cliente c = fx.cliente();
		clientesCreados.add(c.getId());
		usuariosCreados.add(c.getUsuario().getId());
		return c;
	}

	private Usuario usuario(RolNombre rol) {
		Usuario u = fx.usuario(rol);
		usuariosCreados.add(u.getId());
		return u;
	}

	/** Lanza la misma peticion dos veces exactamente al mismo tiempo. */
	private void dobleClic(MockHttpServletRequestBuilder a, MockHttpServletRequestBuilder b) throws Exception {
		ExecutorService hilos = Executors.newFixedThreadPool(2);
		CountDownLatch salida = new CountDownLatch(1);
		try {
			Future<?> f1 = hilos.submit(() -> { salida.await(); return mvc.perform(a).andReturn(); });
			Future<?> f2 = hilos.submit(() -> { salida.await(); return mvc.perform(b).andReturn(); });
			salida.countDown();
			f1.get();
			f2.get();
		} finally {
			hilos.shutdownNow();
		}
	}

	private long cambiosHacia(OrdenTrabajo o, EstadoOrden estado) {
		return jdbc.queryForObject("select count(*) from historial_estados where id_orden = ? and estado_nuevo = ?", Long.class,
				o.getId(), estado.name());
	}

	@Test
	void dobleClicDelClienteAlAprobarDejaUnSoloCambio() throws Exception {
		Cliente c = cliente();
		Usuario mecanico = usuario(RolNombre.MECANICO);
		MockHttpSession sesion = Sesiones.como(c.getUsuario());
		for (int i = 0; i < RONDAS; i++) {
			OrdenTrabajo o = fx.ordenAsignada(fx.vehiculo(c), mecanico, EstadoOrden.ESPERANDO_APROBACION);
			ordenesCreadas.add(o.getId());
			fx.diagnostico(o, mecanico, EstadoRevision.APROBADO);
			dobleClic(post("/cliente/ordenes/" + o.getId() + "/aprobar").session(sesion),
					post("/cliente/ordenes/" + o.getId() + "/aprobar").session(sesion));
			assertThat(cambiosHacia(o, EstadoOrden.EN_REPARACION)).as("ronda " + i).isEqualTo(1);
		}
	}

	@Test
	void aprobarYRechazarALaVezDejaUnSoloCambio() throws Exception {
		Cliente c = cliente();
		Usuario mecanico = usuario(RolNombre.MECANICO);
		MockHttpSession sesion = Sesiones.como(c.getUsuario());
		for (int i = 0; i < RONDAS; i++) {
			OrdenTrabajo o = fx.ordenAsignada(fx.vehiculo(c), mecanico, EstadoOrden.ESPERANDO_APROBACION);
			ordenesCreadas.add(o.getId());
			fx.diagnostico(o, mecanico, EstadoRevision.APROBADO);
			dobleClic(post("/cliente/ordenes/" + o.getId() + "/aprobar").session(sesion),
					post("/cliente/ordenes/" + o.getId() + "/rechazar").session(sesion));
			long total = jdbc.queryForObject("select count(*) from historial_estados where id_orden = ?", Long.class, o.getId());
			assertThat(total).as("ronda " + i).isEqualTo(1);
		}
	}

	@Test
	void dobleClicDeTerminarLaReparacionDejaUnSoloCambio() throws Exception {
		Cliente c = cliente();
		Usuario mecanico = usuario(RolNombre.MECANICO);
		MockHttpSession sesion = Sesiones.como(mecanico);
		for (int i = 0; i < RONDAS; i++) {
			OrdenTrabajo o = fx.ordenAsignada(fx.vehiculo(c), mecanico, EstadoOrden.EN_REPARACION);
			ordenesCreadas.add(o.getId());
			dobleClic(post("/mecanico/ordenes/" + o.getId() + "/terminar").session(sesion),
					post("/mecanico/ordenes/" + o.getId() + "/terminar").session(sesion));
			assertThat(cambiosHacia(o, EstadoOrden.EN_PRUEBA_DE_RUTA)).as("ronda " + i).isEqualTo(1);
		}
	}

	@Test
	void dobleClicDeEntregaDejaUnSoloCambio() throws Exception {
		Cliente c = cliente();
		Usuario mecanico = usuario(RolNombre.MECANICO);
		Usuario recep = usuario(RolNombre.RECEPCIONISTA);
		MockHttpSession sesion = Sesiones.como(recep);
		for (int i = 0; i < RONDAS; i++) {
			OrdenTrabajo o = fx.ordenAsignada(fx.vehiculo(c), mecanico, EstadoOrden.LISTO);
			ordenesCreadas.add(o.getId());
			dobleClic(post("/recepcion/ordenes/" + o.getId() + "/entregar").session(sesion),
					post("/recepcion/ordenes/" + o.getId() + "/entregar").session(sesion));
			assertThat(cambiosHacia(o, EstadoOrden.ENTREGADO)).as("ronda " + i).isEqualTo(1);
		}
	}

	@Test
	void dosAprobacionesDePruebaDeRutaALaVezDejanUnSoloCambio() throws Exception {
		Cliente c = cliente();
		Usuario mecanico = usuario(RolNombre.MECANICO);
		Usuario jefe = usuario(RolNombre.JEFE_TALLER);
		MockHttpSession sesion = Sesiones.como(jefe);
		for (int i = 0; i < RONDAS; i++) {
			OrdenTrabajo o = fx.ordenAsignada(fx.vehiculo(c), mecanico, EstadoOrden.EN_PRUEBA_DE_RUTA);
			ordenesCreadas.add(o.getId());
			dobleClic(post("/jefe/pruebas-ruta/" + o.getId() + "/aprobar").session(sesion),
					post("/jefe/pruebas-ruta/" + o.getId() + "/aprobar").session(sesion));
			assertThat(cambiosHacia(o, EstadoOrden.LISTO)).as("ronda " + i).isEqualTo(1);
			long pruebasHechas = jdbc.queryForObject("select count(*) from pruebas_ruta where id_orden = ?", Long.class, o.getId());
			assertThat(pruebasHechas).as("pruebas de ruta, ronda " + i).isEqualTo(1);
		}
	}

	@Test
	void dosAprobacionesDelJefeALaVezDejanUnSoloCambio() throws Exception {
		Usuario mecanico = usuario(RolNombre.MECANICO);
		Usuario jefe = usuario(RolNombre.JEFE_TALLER);
		Cliente c = cliente();
		MockHttpSession sesion = Sesiones.como(jefe);
		for (int i = 0; i < RONDAS; i++) {
			OrdenTrabajo o = fx.ordenAsignada(fx.vehiculo(c), mecanico, EstadoOrden.EN_REVISION_TECNICA);
			ordenesCreadas.add(o.getId());
			fx.diagnostico(o, mecanico, EstadoRevision.PENDIENTE);
			dobleClic(post("/jefe/revisiones/" + o.getId() + "/aprobar").session(sesion),
					post("/jefe/revisiones/" + o.getId() + "/aprobar").session(sesion));
			assertThat(cambiosHacia(o, EstadoOrden.ESPERANDO_APROBACION)).as("ronda " + i).isEqualTo(1);
		}
	}
}
