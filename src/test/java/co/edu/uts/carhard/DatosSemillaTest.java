package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.ClienteRepository;
import co.edu.uts.carhard.repository.UsuarioRepository;
import co.edu.uts.carhard.security.PasswordHasher;

/**
 * Ningun dato se carga desde Java; todos los datos de prueba viven en los scripts SQL.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class DatosSemillaTest {

	private static final Map<String, String> SEMILLA = Map.of(
			"admin", "ADMIN",
			"recepcionista", "RECEPCIONISTA",
			"mecanico", "MECANICO",
			"jefe", "JEFE_TALLER",
			"cliente.demo", "CLIENTE");

	@Autowired ApplicationContext contexto;
	@Autowired DataSource dataSource;
	@Autowired JdbcTemplate jdbc;
	@Autowired UsuarioRepository usuarios;
	@Autowired ClienteRepository clientes;

	private void ejecutarDataSql() {
		new ResourceDatabasePopulator(new ClassPathResource("sql/data.sql")).execute(dataSource);
	}

	@Test
	void ningunComponenteDeLaAplicacionCargaDatosDesdeJava() {
		assertThat(contexto.getBeansOfType(CommandLineRunner.class).values())
				.noneMatch(b -> b.getClass().getName().startsWith("co.edu.uts.carhard"));
		assertThat(contexto.getBeansOfType(ApplicationRunner.class).values())
				.noneMatch(b -> b.getClass().getName().startsWith("co.edu.uts.carhard"));
	}

	@Test
	void dataSqlCreaLosUsuariosDemoConSuClaveYElClienteDemo() {
		// Se borran dentro de la transaccion de la prueba (se revierte al final) para ver que el script los crea.
		jdbc.update("delete from clientes where documento = '1000000001'");
		jdbc.update("delete from usuarios where nombre_usuario in ('admin','recepcionista','mecanico','jefe','cliente.demo')");
		assertThat(usuarios.findByNombreUsuario("admin")).isEmpty();

		ejecutarDataSql();

		SEMILLA.forEach((nombre, rol) -> {
			Usuario u = usuarios.findByNombreUsuario(nombre).orElseThrow();
			assertThat(u.getRol().getNombreRol()).isEqualTo(rol);
			assertThat(u.isActivo()).isTrue();
			assertThat(u.isDebeCambiarClave()).isFalse();
			assertThat(u.getPasswordHash()).isNotEqualTo("CarHARD2026*");
			assertThat(PasswordHasher.matches("CarHARD2026*", u.getPasswordHash())).as(nombre).isTrue();
		});
		Usuario demo = usuarios.findByNombreUsuario("cliente.demo").orElseThrow();
		assertThat(clientes.findByUsuarioId(demo.getId())).hasValueSatisfying(c -> assertThat(c.getDocumento()).isEqualTo("1000000001"));
	}

	@Test
	void ejecutarDataSqlDosVecesNoDuplicaNada() {
		ejecutarDataSql();
		long usuariosAntes = usuarios.count();
		long clientesAntes = clientes.count();
		Long rolesAntes = jdbc.queryForObject("select count(*) from roles", Long.class);
		ejecutarDataSql();
		assertThat(usuarios.count()).isEqualTo(usuariosAntes);
		assertThat(clientes.count()).isEqualTo(clientesAntes);
		assertThat(jdbc.queryForObject("select count(*) from roles", Long.class)).isEqualTo(rolesAntes);
	}
}
