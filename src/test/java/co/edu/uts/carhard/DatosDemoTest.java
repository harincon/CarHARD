package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.Cotizacion;
import co.edu.uts.carhard.model.Diagnostico;
import co.edu.uts.carhard.model.EstadoCotizacion;
import co.edu.uts.carhard.model.PruebaRuta;
import co.edu.uts.carhard.model.ResultadoPrueba;
import co.edu.uts.carhard.repository.PruebaRutaRepository;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.EstadoRevision;
import co.edu.uts.carhard.model.HistorialEstado;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.repository.CotizacionRepository;
import co.edu.uts.carhard.repository.DetalleCotizacionRepository;
import co.edu.uts.carhard.repository.DiagnosticoRepository;
import co.edu.uts.carhard.repository.HistorialEstadoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;
import co.edu.uts.carhard.repository.UsuarioRepository;
import co.edu.uts.carhard.security.PasswordHasher;

/** Datos de demostración de data-demo.sql (ningún dato se carga desde Java). */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class DatosDemoTest {

	@Autowired DataSource dataSource;
	@Autowired JdbcTemplate jdbc;
	@Autowired OrdenTrabajoRepository ordenes;
	@Autowired DiagnosticoRepository diagnosticos;
	@Autowired CotizacionRepository cotizaciones;
	@Autowired DetalleCotizacionRepository detalles;
	@Autowired HistorialEstadoRepository historial;
	@Autowired UsuarioRepository usuarios;
	@Autowired PruebaRutaRepository pruebas;
	@Autowired Fixtures fx;
	@Autowired co.edu.uts.carhard.repository.VehiculoRepository vehiculos;

	private void cargarDemo() {
		new ResourceDatabasePopulator(new ClassPathResource("sql/data-demo.sql")).execute(dataSource);
	}

	private OrdenTrabajo orden(String numero) {
		return ordenes.findAll().stream().filter(o -> o.getNumeroOrden().equals(numero)).findFirst().orElseThrow();
	}

	@Test
	void elPerfilDePruebasNoCargaLaDemo() {
		assertThat(ordenes.findAll()).noneMatch(o -> o.getNumeroOrden().equals("OT-2026-0004"));
		assertThat(usuarios.findByNombreUsuario("mecanico2")).isEmpty();
	}

	@Test
	void demoCreaLasOrdenesEnSusEstados() {
		cargarDemo();
		Map<String, EstadoOrden> esperado = Map.of(
				"OT-2026-0001", EstadoOrden.RECIBIDO,
				"OT-2026-0002", EstadoOrden.EN_DIAGNOSTICO,
				"OT-2026-0003", EstadoOrden.EN_DIAGNOSTICO,
				"OT-2026-0004", EstadoOrden.ESPERANDO_APROBACION);
		esperado.forEach((numero, estado) -> {
			OrdenTrabajo o = orden(numero);
			assertThat(o.getEstado()).as(numero).isEqualTo(estado);
			assertThat(o.getVehiculo().getPlaca()).startsWith("DEM");
			var h = historial.findByOrdenIdOrderByFechaHoraAscIdAsc(o.getId());
			assertThat(h).as(numero).isNotEmpty();
			assertThat(h.get(0).getEstadoAnterior()).isNull();
			assertThat(h.get(h.size() - 1).getEstadoNuevo()).isEqualTo(estado);
		});
		assertThat(orden("OT-2026-0001").getMecanico()).isNull();
		assertThat(orden("OT-2026-0002").getMecanico().getNombreUsuario()).isEqualTo("mecanico");
		assertThat(orden("OT-2026-0003").getMecanico().getNombreUsuario()).isEqualTo("mecanico2");
		assertThat(orden("OT-2026-0003").getVehiculo().getCliente().getDocumento()).isEqualTo("1000000002");
		assertThat(historial.findByOrdenIdOrderByFechaHoraAscIdAsc(orden("OT-2026-0004").getId()))
				.extracting(HistorialEstado::getEstadoNuevo).containsExactly(EstadoOrden.RECIBIDO, EstadoOrden.EN_DIAGNOSTICO,
						EstadoOrden.EN_REVISION_TECNICA, EstadoOrden.ESPERANDO_APROBACION);

		Diagnostico d = diagnosticos.findByOrdenIdOrderByFechaDescIdDesc(orden("OT-2026-0004").getId()).get(0);
		assertThat(d.getSerial()).isEqualTo("DX-2026-0001");
		assertThat(d.getEstadoRevision()).isEqualTo(EstadoRevision.APROBADO);
		assertThat(d.getJefe().getNombreUsuario()).isEqualTo("jefe");
		Cotizacion c = cotizaciones.findByDiagnosticoId(d.getId()).orElseThrow();
		assertThat(c.getSubtotal()).isEqualByComparingTo("180000");
		assertThat(c.getTotal()).isEqualByComparingTo("214200");
		assertThat(detalles.findByCotizacionIdOrderById(c.getId())).hasSize(2);
	}

	@Test
	void losUsuariosDemoEntranConLaClaveDeSiempre() {
		cargarDemo();
		for (String u : new String[] { "mecanico2", "cliente.dos" }) {
			assertThat(PasswordHasher.matches("CarHARD2026*", usuarios.findByNombreUsuario(u).orElseThrow().getPasswordHash())).as(u).isTrue();
		}
	}

	@Test
	void elReinicioDejaLaDemoComoRecienCargada() {
		cargarDemo();
		String conteoDemo = "select (select count(*) from ordenes_trabajo o join vehiculos v on v.id_vehiculo = o.id_vehiculo where v.placa like 'DEM%')"
				+ " || '-' || (select count(*) from historial_estados h join ordenes_trabajo o on o.id_orden = h.id_orden join vehiculos v on v.id_vehiculo = o.id_vehiculo where v.placa like 'DEM%')"
				+ " || '-' || (select count(*) from diagnosticos d join ordenes_trabajo o on o.id_orden = d.id_orden join vehiculos v on v.id_vehiculo = o.id_vehiculo where v.placa like 'DEM%')";
		String recienCargada = jdbc.queryForObject(conteoDemo, String.class);

		// Un ensayo de la demo: se asigna la 0001, se diagnostica la 0002 y el cliente aprueba la 0004.
		jdbc.update("update ordenes_trabajo set estado = 'EN_DIAGNOSTICO', id_mecanico = (select id_usuario from usuarios where nombre_usuario = 'mecanico')"
				+ " where numero_orden = 'OT-2026-0001'");
		jdbc.update("update ordenes_trabajo set estado = 'EN_REPARACION' where numero_orden = 'OT-2026-0004'");
		jdbc.update("insert into historial_estados (estado_anterior, estado_nuevo, fecha_hora, nota, id_orden, id_usuario)"
				+ " select 'ESPERANDO_APROBACION', 'EN_REPARACION', now(), 'ensayo', o.id_orden, u.id_usuario from ordenes_trabajo o, usuarios u"
				+ " where o.numero_orden = 'OT-2026-0004' and u.nombre_usuario = 'cliente.demo'");
		jdbc.update("insert into diagnosticos (serial, hallazgos, fecha, estado_revision, id_orden, id_mecanico)"
				+ " select 'DX-2026-0099', 'ensayo', now(), 'PENDIENTE', o.id_orden, u.id_usuario from ordenes_trabajo o, usuarios u"
				+ " where o.numero_orden = 'OT-2026-0002' and u.nombre_usuario = 'mecanico'");
		assertThat(jdbc.queryForObject(conteoDemo, String.class)).isNotEqualTo(recienCargada);

		new ResourceDatabasePopulator(new ClassPathResource("sql/demo-reset.sql")).execute(dataSource);
		cargarDemo();

		assertThat(jdbc.queryForObject(conteoDemo, String.class)).isEqualTo(recienCargada);
		assertThat(orden("OT-2026-0001").getEstado()).isEqualTo(EstadoOrden.RECIBIDO);
		assertThat(orden("OT-2026-0001").getMecanico()).isNull();
		assertThat(orden("OT-2026-0004").getEstado()).isEqualTo(EstadoOrden.ESPERANDO_APROBACION);
		assertThat(usuarios.findByNombreUsuario("mecanico2")).isPresent();
	}

	@Test
	void demoEsIdempotente() {
		cargarDemo();
		String conteo = "select (select count(*) from usuarios) || '-' || (select count(*) from clientes) || '-' || (select count(*) from vehiculos)"
				+ " || '-' || (select count(*) from ordenes_trabajo) || '-' || (select count(*) from historial_estados)"
				+ " || '-' || (select count(*) from diagnosticos) || '-' || (select count(*) from cotizaciones) || '-' || (select count(*) from detalles_cotizacion) || '-' || (select count(*) from pruebas_ruta)";
		String antes = jdbc.queryForObject(conteo, String.class);
		cargarDemo();
		assertThat(jdbc.queryForObject(conteo, String.class)).isEqualTo(antes);
	}

	@Test
	void demoCreaLasOrdenesDelFlujoCompleto() {
		cargarDemo();
		Map<String, EstadoOrden> esperado = Map.of(
				"OT-2026-0001", EstadoOrden.RECIBIDO,
				"OT-2026-0002", EstadoOrden.EN_DIAGNOSTICO,
				"OT-2026-0003", EstadoOrden.EN_DIAGNOSTICO,
				"OT-2026-0004", EstadoOrden.ESPERANDO_APROBACION,
				"OT-2026-0005", EstadoOrden.EN_REPARACION,
				"OT-2026-0006", EstadoOrden.EN_PRUEBA_DE_RUTA,
				"OT-2026-0007", EstadoOrden.LISTO,
				"OT-2026-0008", EstadoOrden.ENTREGADO,
				"OT-2026-0009", EstadoOrden.ENTREGADO);
		esperado.forEach((numero, estado) -> {
			OrdenTrabajo o = orden(numero);
			assertThat(o.getEstado()).as(numero).isEqualTo(estado);
			assertThat(o.getVehiculo().getPlaca()).startsWith("DEM");
			var h = historial.findByOrdenIdOrderByFechaHoraAscIdAsc(o.getId());
			assertThat(h).as(numero).isNotEmpty();
			assertThat(h.get(0).getEstadoAnterior()).as(numero).isNull();
			assertThat(h.get(0).getEstadoNuevo()).as(numero).isEqualTo(EstadoOrden.RECIBIDO);
			assertThat(h.get(h.size() - 1).getEstadoNuevo()).as(numero).isEqualTo(estado);
			for (int i = 1; i < h.size(); i++) {
				assertThat(h.get(i).getEstadoAnterior()).as(numero + " cadena").isEqualTo(h.get(i - 1).getEstadoNuevo());
			}
		});

		assertThat(orden("OT-2026-0005").getMecanico().getNombreUsuario()).isEqualTo("mecanico");
		assertThat(orden("OT-2026-0006").getMecanico().getNombreUsuario()).isEqualTo("mecanico2");
		assertThat(orden("OT-2026-0007").getMecanico().getNombreUsuario()).isEqualTo("mecanico");
		assertThat(orden("OT-2026-0005").getVehiculo().getPlaca()).isEqualTo("DEM005");
		assertThat(orden("OT-2026-0005").getVehiculo().getCliente().getDocumento()).isEqualTo("1000000001");
		assertThat(orden("OT-2026-0006").getVehiculo().getCliente().getDocumento()).isEqualTo("1000000002");
		assertThat(orden("OT-2026-0005").getNotasAvanceLineas()).hasSize(2);
		assertThat(orden("OT-2026-0008").getFechaEntrega()).isNotNull();
		assertThat(orden("OT-2026-0009").getFechaEntrega()).isNotNull();
		assertThat(orden("OT-2026-0007").getFechaEntrega()).isNull();

		// Hoja de vida: el Mazda DEM002 tiene tres órdenes (la activa y dos entregadas).
		Long idDem002 = orden("OT-2026-0002").getVehiculo().getId();
		assertThat(ordenes.findByVehiculoIdOrderByFechaIngresoDesc(idDem002)).extracting(OrdenTrabajo::getNumeroOrden)
				.containsExactly("OT-2026-0002", "OT-2026-0009", "OT-2026-0008");

		// Diagnósticos aprobados DX-2026-0002..0006, cada uno con su cotización aprobada y sus líneas.
		for (String numero : new String[] { "OT-2026-0005", "OT-2026-0006", "OT-2026-0007", "OT-2026-0008", "OT-2026-0009" }) {
			Diagnostico d = diagnosticos.findByOrdenIdOrderByFechaDescIdDesc(orden(numero).getId()).get(0);
			assertThat(d.getEstadoRevision()).as(numero).isEqualTo(EstadoRevision.APROBADO);
			Cotizacion c = cotizaciones.findByDiagnosticoId(d.getId()).orElseThrow();
			assertThat(c.getEstado()).as(numero).isEqualTo(EstadoCotizacion.APROBADA);
			assertThat(c.getFechaRespuesta()).as(numero).isNotNull();
			assertThat(detalles.findByCotizacionIdOrderById(c.getId())).as(numero).isNotEmpty();
			assertThat(c.getTotal()).as(numero).isEqualByComparingTo(c.getSubtotal().multiply(new java.math.BigDecimal("1.19")));
		}
		assertThat(jdbc.queryForList("select serial from diagnosticos where serial like 'DX-2026-%' order by serial", String.class))
				.contains("DX-2026-0001", "DX-2026-0002", "DX-2026-0003", "DX-2026-0004", "DX-2026-0005", "DX-2026-0006");

		// Las órdenes listas o entregadas pasaron la prueba de ruta.
		for (String numero : new String[] { "OT-2026-0007", "OT-2026-0008", "OT-2026-0009" }) {
			assertThat(pruebas.findByOrdenIdOrderByFechaDescIdDesc(orden(numero).getId())).as(numero)
					.extracting(PruebaRuta::getResultado).containsExactly(ResultadoPrueba.APROBADA);
		}
		assertThat(pruebas.findByOrdenIdOrderByFechaDescIdDesc(orden("OT-2026-0006").getId())).isEmpty();
	}

	@Test
	void elDashboardDeLaDemoTieneValorDelMes() {
		java.math.BigDecimal antes = valorAprobadoDelMes();
		cargarDemo();
		// 214.200 + 124.950 + 168.980 + 124.950 + 133.280: las cinco cotizaciones aprobadas caen en el mes en curso.
		assertThat(valorAprobadoDelMes().subtract(antes)).isEqualByComparingTo("766360");
	}

	private java.math.BigDecimal valorAprobadoDelMes() {
		java.time.LocalDateTime desde = java.time.LocalDate.now().withDayOfMonth(1).atStartOfDay();
		return cotizaciones.sumarTotalPorEstadoEntre(EstadoCotizacion.APROBADA, desde, desde.plusMonths(1));
	}

	@Test
	void unaOrdenPropiaConNumeroDeLaDemoNoSeTocaNiRompeLaCarga() {
		// Base usada antes de esta version: una orden creada desde la interfaz sobre DEM004 ya tiene el numero OT-2026-0005.
		var mecanico = fx.usuario(co.edu.uts.carhard.model.RolNombre.MECANICO);
		var vehiculoDem004 = fx.vehiculo(fx.cliente());
		vehiculoDem004.setPlaca("DEM004");
		vehiculos.saveAndFlush(vehiculoDem004);
		OrdenTrabajo propia = fx.orden(vehiculoDem004, fx.usuario(co.edu.uts.carhard.model.RolNombre.RECEPCIONISTA),
				EstadoOrden.RECIBIDO, "OT-2026-0005");
		propia.setMecanico(mecanico);
		ordenes.saveAndFlush(propia);

		cargarDemo();

		OrdenTrabajo despues = orden("OT-2026-0005");
		assertThat(despues.getId()).isEqualTo(propia.getId());
		assertThat(despues.getEstado()).isEqualTo(EstadoOrden.RECIBIDO);
		assertThat(despues.getNotasAvance()).isNull();
		assertThat(diagnosticos.findByOrdenIdOrderByFechaDescIdDesc(propia.getId())).isEmpty();
		assertThat(historial.findByOrdenIdOrderByFechaHoraAscIdAsc(propia.getId())).isEmpty();
	}
}
