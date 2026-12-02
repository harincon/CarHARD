package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import co.edu.uts.carhard.model.Cliente;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.model.Vehiculo;

/**
 * Varias recepcionistas abren ordenes al mismo tiempo para vehículos distintos: todas calculan el mismo
 * número siguiente; la restricción única detiene a las demás y el controlador reintenta. Ninguna debe fallar.
 * No es transaccional (necesita transacciones reales), por eso limpia lo que crea.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NumeroOrdenConcurrenteTest {

	private static final int RONDAS = 4;
	private static final int SIMULTANEAS = 5;

	@Autowired MockMvc mvc;
	@Autowired Fixtures fx;
	@Autowired JdbcTemplate jdbc;

	private final List<Long> vehiculos = new ArrayList<>();
	private final List<Long> clientes = new ArrayList<>();
	private final List<Long> usuarios = new ArrayList<>();

	@AfterEach
	void limpiar() {
		if (vehiculos.isEmpty()) {
			return;
		}
		String ids = vehiculos.stream().map(String::valueOf).collect(Collectors.joining(","));
		usuarios.addAll(jdbc.queryForList("select distinct id_recepcionista from ordenes_trabajo where id_vehiculo in (" + ids + ")", Long.class));
		jdbc.update("delete from historial_estados where id_orden in (select id_orden from ordenes_trabajo where id_vehiculo in (" + ids + "))");
		jdbc.update("delete from ordenes_trabajo where id_vehiculo in (" + ids + ")");
		vehiculos.forEach(v -> jdbc.update("delete from vehiculos where id_vehiculo = ?", v));
		clientes.forEach(c -> jdbc.update("delete from clientes where id_cliente = ?", c));
		usuarios.forEach(u -> jdbc.update("delete from usuarios where id_usuario = ?", u));
	}

	@Test
	void abrirOrdenesAlMismoTiempoNoFalla() throws Exception {
		Usuario recepcionista = fx.usuario(RolNombre.RECEPCIONISTA);
		usuarios.add(recepcionista.getId());
		for (int ronda = 0; ronda < RONDAS; ronda++) {
			List<Callable<Integer>> envios = new ArrayList<>();
			for (int i = 0; i < SIMULTANEAS; i++) {
				Cliente c = fx.cliente();
				clientes.add(c.getId());
				usuarios.add(c.getUsuario().getId());
				Vehiculo v = fx.vehiculo(c);
				vehiculos.add(v.getId());
				var sesion = Sesiones.como(recepcionista);
				envios.add(() -> mvc.perform(post("/recepcion/ordenes").session(sesion).param("idVehiculo", String.valueOf(v.getId()))
						.param("motivoIngreso", "Revisión simultánea")).andReturn().getResponse().getStatus());
			}
			ExecutorService hilos = Executors.newFixedThreadPool(SIMULTANEAS);
			CountDownLatch salida = new CountDownLatch(1);
			try {
				List<Future<Integer>> resultados = new ArrayList<>();
				for (Callable<Integer> e : envios) {
					resultados.add(hilos.submit(() -> { salida.await(); return e.call(); }));
				}
				salida.countDown();
				for (Future<Integer> f : resultados) {
					assertThat(f.get()).as("ronda " + ronda + ": toda apertura debe terminar en redirección").isEqualTo(302);
				}
			} finally {
				hilos.shutdownNow();
			}
		}
		assertThat(jdbc.queryForObject("select count(*) from ordenes_trabajo where id_vehiculo in (" + vehiculos.stream().map(String::valueOf).collect(Collectors.joining(",")) + ")", Long.class))
				.isEqualTo((long) RONDAS * SIMULTANEAS);
	}
}
