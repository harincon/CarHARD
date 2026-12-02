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

import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;

/**
 * HU-23: dos mecanicos registran un diagnostico al mismo tiempo en ordenes distintas. Los dos calculan el
 * mismo serial siguiente; la restriccion unica detiene a uno y el controlador reintenta, de modo que ninguno
 * recibe un error 500 y los seriales quedan distintos. No es transaccional (necesita dos transacciones
 * reales), por eso limpia lo que crea.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SerialDiagnosticoConcurrenteTest {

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
		jdbc.update("delete from historial_estados where id_orden in (" + ordenes + ")");
		jdbc.update("delete from ordenes_trabajo where id_orden in (" + ordenes + ")");
		vehiculos.forEach(v -> jdbc.update("delete from vehiculos where id_vehiculo = ?", v));
		clientesCreados.forEach(c -> jdbc.update("delete from clientes where id_cliente = ?", c));
		usuariosCreados.forEach(u -> jdbc.update("delete from usuarios where id_usuario = ?", u));
	}

	private OrdenTrabajo ordenDe(Usuario mecanico) {
		var cliente = fx.cliente();
		clientesCreados.add(cliente.getId());
		usuariosCreados.add(cliente.getUsuario().getId());
		OrdenTrabajo o = fx.ordenAsignada(fx.vehiculo(cliente), mecanico, EstadoOrden.EN_DIAGNOSTICO);
		ordenesCreadas.add(o.getId());
		return o;
	}

	private int enviar(OrdenTrabajo o, MockHttpSession sesion) throws Exception {
		return mvc.perform(post("/mecanico/ordenes/" + o.getId() + "/diagnostico").session(sesion).param("hallazgos", "Falla")
				.param("lineas[0].tipo", "MANO_OBRA").param("lineas[0].descripcion", "Trabajo").param("lineas[0].valor", "1000")
				.param("lineas[0].cantidad", "1")).andReturn().getResponse().getStatus();
	}

	@Test
	void dosMecanicosAlMismoTiempoObtienenSerialesDistintos() throws Exception {
		for (int ronda = 0; ronda < RONDAS; ronda++) {
			Usuario m1 = fx.usuario(RolNombre.MECANICO);
			Usuario m2 = fx.usuario(RolNombre.MECANICO);
			usuariosCreados.add(m1.getId());
			usuariosCreados.add(m2.getId());
			OrdenTrabajo o1 = ordenDe(m1);
			OrdenTrabajo o2 = ordenDe(m2);
			MockHttpSession s1 = Sesiones.como(m1);
			MockHttpSession s2 = Sesiones.como(m2);

			ExecutorService hilos = Executors.newFixedThreadPool(2);
			CountDownLatch salida = new CountDownLatch(1);
			try {
				Future<Integer> f1 = hilos.submit(() -> { salida.await(); return enviar(o1, s1); });
				Future<Integer> f2 = hilos.submit(() -> { salida.await(); return enviar(o2, s2); });
				salida.countDown();
				assertThat(f1.get()).as("ronda " + ronda + " mecánico 1").isEqualTo(302);
				assertThat(f2.get()).as("ronda " + ronda + " mecánico 2").isEqualTo(302);
			} finally {
				hilos.shutdownNow();
			}

			for (OrdenTrabajo o : List.of(o1, o2)) {
				assertThat(jdbc.queryForObject("select estado from ordenes_trabajo where id_orden = ?", String.class, o.getId()))
						.as("ronda " + ronda).isEqualTo(EstadoOrden.EN_REVISION_TECNICA.name());
			}
			List<String> seriales = jdbc.queryForList("select serial from diagnosticos where id_orden in (?, ?)", String.class, o1.getId(), o2.getId());
			assertThat(seriales).as("ronda " + ronda).hasSize(2).doesNotHaveDuplicates();
		}
	}
}
