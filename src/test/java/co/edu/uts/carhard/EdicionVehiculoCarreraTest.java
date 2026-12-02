package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import co.edu.uts.carhard.model.Cliente;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.model.Vehiculo;
import co.edu.uts.carhard.repository.ClienteRepository;
import co.edu.uts.carhard.repository.UsuarioRepository;
import co.edu.uts.carhard.repository.VehiculoRepository;

/**
 * Dos ediciones simultaneas hacia la misma placa: la verificacion previa no ve el conflicto, la BD (UNIQUE)
 * lo detiene y la recepcionista ve un error de campo con el formulario completo, no un 500.
 * No es transaccional (PostgreSQL aborta la transaccion tras una violacion); limpia lo que crea.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EdicionVehiculoCarreraTest {

	@Autowired MockMvc mvc;
	@Autowired Fixtures fx;
	@Autowired TransactionTemplate tx;
	@Autowired ClienteRepository clientes;
	@Autowired UsuarioRepository usuarios;
	@MockitoSpyBean VehiculoRepository vehiculos;

	private Usuario recep;
	private Cliente c1;
	private Cliente c2;
	private Vehiculo a;
	private Vehiculo b;

	@AfterEach
	void limpiar() {
		tx.executeWithoutResult(s -> {
			if (a != null) vehiculos.deleteById(a.getId());
			if (b != null) vehiculos.deleteById(b.getId());
			if (c1 != null) { clientes.deleteById(c1.getId()); usuarios.deleteById(c1.getUsuario().getId()); }
			if (c2 != null) { clientes.deleteById(c2.getId()); usuarios.deleteById(c2.getUsuario().getId()); }
			if (recep != null) usuarios.deleteById(recep.getId());
		});
	}

	@Test
	void conflictoDePlacaAlEditarMuestraErrorDeCampoYNoUn500() throws Exception {
		recep = fx.usuario(RolNombre.RECEPCIONISTA);
		c1 = fx.cliente();
		c2 = fx.cliente();
		a = fx.vehiculo(c1);
		b = fx.vehiculo(c2);

		doReturn(false).when(vehiculos).existsByPlacaAndIdNot(anyString(), eq(a.getId()));

		MvcResult r = mvc.perform(post("/recepcion/vehiculos/" + a.getId()).session(Sesiones.como(recep)).param("placa", b.getPlaca())
				.param("marca", "Mazda").param("modelo", "3").param("anio", "2020").param("kilometraje", "1000"))
				.andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "placa")).andReturn();

		assertThat(Sesiones.cuerpo(r)).contains("Ya existe un vehículo con esa placa").contains(c1.getNombres());
	}
}
