package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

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
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.model.Vehiculo;
import co.edu.uts.carhard.repository.ClienteRepository;
import co.edu.uts.carhard.repository.HistorialEstadoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;
import co.edu.uts.carhard.repository.UsuarioRepository;
import co.edu.uts.carhard.repository.VehiculoRepository;

/**
 * Prueba la defensa final de "una sola orden activa por vehiculo": el indice unico parcial de la BD.
 * No es transaccional porque PostgreSQL aborta la transaccion tras una violacion; limpia lo que crea.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AperturaOrdenCarreraTest {

	@Autowired MockMvc mvc;
	@Autowired Fixtures fx;
	@Autowired TransactionTemplate tx;
	@Autowired HistorialEstadoRepository historial;
	@Autowired VehiculoRepository vehiculos;
	@Autowired ClienteRepository clientes;
	@Autowired UsuarioRepository usuarios;
	@MockitoSpyBean OrdenTrabajoRepository ordenes;

	private Usuario recep;
	private Cliente cliente;
	private Vehiculo vehiculo;

	@AfterEach
	void limpiar() {
		if (vehiculo == null) {
			return;
		}
		tx.executeWithoutResult(s -> {
			List<OrdenTrabajo> propias = ordenes.findAll().stream().filter(o -> o.getVehiculo().getId().equals(vehiculo.getId())).toList();
			propias.forEach(o -> historial.deleteAll(historial.findByOrdenIdOrderByFechaHoraAscIdAsc(o.getId())));
			ordenes.deleteAll(propias);
			vehiculos.deleteById(vehiculo.getId());
			clientes.deleteById(cliente.getId());
			usuarios.deleteById(cliente.getUsuario().getId());
			usuarios.deleteById(recep.getId());
		});
	}

	@Test
	void violacionDelIndiceUnicoSeMuestraComoMensajeAmable() throws Exception {
		recep = fx.usuario(RolNombre.RECEPCIONISTA);
		cliente = fx.cliente();
		vehiculo = fx.vehiculo(cliente);
		fx.orden(vehiculo, recep, EstadoOrden.RECIBIDO, "OT-TEST-" + Fixtures.siguiente());
		long antes = ordenes.count();

		// La verificacion previa "no ve" la orden activa (simula la carrera): el indice unico debe detener el INSERT.
		// La segunda consulta (tras capturar el error) si la ve, como ocurriria en la realidad.
		doReturn(false, true).when(ordenes).existsByVehiculoIdAndEstadoNotIn(eq(vehiculo.getId()), any());

		MvcResult r = mvc.perform(post("/recepcion/ordenes").session(Sesiones.como(recep)).param("idVehiculo", String.valueOf(vehiculo.getId()))
				.param("motivoIngreso", "Doble clic")).andExpect(status().isOk())
				.andExpect(model().attributeHasFieldErrors("form", "idVehiculo")).andReturn();

		assertThat(Sesiones.cuerpo(r)).contains(RecepcionOrdenTest.ACTIVA);
		assertThat(ordenes.count()).isEqualTo(antes);
	}
}
