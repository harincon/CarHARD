package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.Cliente;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.Repuesto;
import co.edu.uts.carhard.model.Rol;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Servicio;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.model.Vehiculo;
import co.edu.uts.carhard.repository.RepuestoRepository;
import co.edu.uts.carhard.repository.RolRepository;
import co.edu.uts.carhard.repository.ServicioRepository;
import co.edu.uts.carhard.repository.VehiculoRepository;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class EsquemaTest {

	@Autowired RolRepository roles;
	@Autowired ServicioRepository servicios;
	@Autowired RepuestoRepository repuestos;
	@Autowired VehiculoRepository vehiculos;
	@Autowired Fixtures fx;
	@Autowired javax.sql.DataSource dataSource;

	@Test
	void rolesSemillaSonExactamenteCinco() {
		Set<String> nombres = roles.findAll().stream().map(Rol::getNombreRol).collect(Collectors.toSet());
		assertThat(nombres).containsExactlyInAnyOrder("ADMIN", "RECEPCIONISTA", "MECANICO", "JEFE_TALLER", "CLIENTE");
	}

	@Test
	void catalogosSemillaExisten() {
		Servicio aceite = servicios.findAll().stream().filter(s -> s.getNombre().equals("Cambio de aceite")).findFirst().orElseThrow();
		assertThat(aceite.getPrecioBase()).isEqualByComparingTo(new BigDecimal("80000"));
		Repuesto pastillas = repuestos.findAll().stream().filter(r -> r.getCodigo().equals("REP-001")).findFirst().orElseThrow();
		assertThat(pastillas.getNombre()).isEqualTo("Pastillas de freno");
		assertThat(pastillas.getPrecioUnitario()).isEqualByComparingTo(new BigDecimal("120000"));
		assertThat(pastillas.getStock()).isEqualTo(10);
	}

	@Test
	void elCatalogoSemillaNoResucitaDespuesDeRenombrar() {
		Servicio frenos = servicios.findAll().stream().filter(s -> s.getNombre().equals("Frenos")).findFirst().orElseThrow();
		frenos.setNombre("Frenos delanteros");
		servicios.saveAndFlush(frenos);
		Repuesto pastillas = repuestos.findAll().stream().filter(r -> r.getCodigo().equals("REP-001")).findFirst().orElseThrow();
		pastillas.setCodigo("REP-001-X");
		repuestos.saveAndFlush(pastillas);
		long servicios0 = servicios.count();
		long repuestos0 = repuestos.count();

		new ResourceDatabasePopulator(new ClassPathResource("sql/data.sql")).execute(dataSource);

		assertThat(servicios.count()).isEqualTo(servicios0);
		assertThat(repuestos.count()).isEqualTo(repuestos0);
		assertThat(servicios.findAll()).extracting(Servicio::getNombre).doesNotContain("Frenos");
		assertThat(repuestos.findAll()).extracting(Repuesto::getCodigo).doesNotContain("REP-001");
		assertThat(roles.count()).isEqualTo(5);
	}

	@Test
	void placaDuplicadaViolaUnicidad() {
		Cliente c = fx.cliente();
		Vehiculo v1 = fx.vehiculo(c);
		Vehiculo v2 = new Vehiculo();
		v2.setPlaca(v1.getPlaca());
		v2.setMarca("Kia");
		v2.setModelo("Rio");
		v2.setAnio(2019);
		v2.setKilometraje(0);
		v2.setCliente(c);
		assertThatThrownBy(() -> vehiculos.saveAndFlush(v2)).isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void soloUnaOrdenActivaPorVehiculo() {
		Usuario recep = fx.usuario(RolNombre.RECEPCIONISTA);
		Vehiculo v = fx.vehiculo(fx.cliente());
		fx.orden(v, recep, EstadoOrden.RECIBIDO, "OT-TEST-" + Fixtures.siguiente());
		assertThatThrownBy(() -> fx.orden(v, recep, EstadoOrden.RECIBIDO, "OT-TEST-" + Fixtures.siguiente()))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void ordenEntregadaPermiteNuevaOrdenActiva() {
		Usuario recep = fx.usuario(RolNombre.RECEPCIONISTA);
		Vehiculo v = fx.vehiculo(fx.cliente());
		fx.orden(v, recep, EstadoOrden.ENTREGADO, "OT-TEST-" + Fixtures.siguiente());
		assertThatCode(() -> fx.orden(v, recep, EstadoOrden.RECIBIDO, "OT-TEST-" + Fixtures.siguiente()))
				.doesNotThrowAnyException();
	}
}
