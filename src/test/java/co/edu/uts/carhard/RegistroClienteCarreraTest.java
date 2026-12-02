package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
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

import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.ClienteRepository;
import co.edu.uts.carhard.repository.UsuarioRepository;

/**
 * Doble envio del formulario de registro de cliente: las verificaciones previas no ven al primero,
 * la BD (UNIQUE) detiene al segundo y la recepcionista ve un error de campo, no un 500.
 * No es transaccional (PostgreSQL aborta la transaccion tras una violacion); limpia lo que crea.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RegistroClienteCarreraTest {

	private static final String DOCUMENTO = "CARRERA9001";

	@Autowired MockMvc mvc;
	@Autowired Fixtures fx;
	@Autowired TransactionTemplate tx;
	@MockitoSpyBean ClienteRepository clientes;
	@MockitoSpyBean UsuarioRepository usuarios;

	private Usuario recep;

	@AfterEach
	void limpiar() {
		tx.executeWithoutResult(s -> {
			clientes.findAll().stream().filter(c -> DOCUMENTO.equals(c.getDocumento())).forEach(clientes::delete);
			usuarios.findByNombreUsuario(DOCUMENTO.toLowerCase()).ifPresent(usuarios::delete);
			if (recep != null) {
				usuarios.deleteById(recep.getId());
			}
		});
	}

	@Test
	void dobleEnvioMuestraErrorDeCampoYNoUn500() throws Exception {
		recep = fx.usuario(RolNombre.RECEPCIONISTA);
		mvc.perform(post("/recepcion/clientes").session(Sesiones.como(recep)).param("documento", DOCUMENTO).param("nombres", "Ana Doble"))
				.andExpect(status().is3xxRedirection());
		long clientesAntes = clientes.count();
		long usuariosAntes = usuarios.count();

		// Simula la carrera: las verificaciones previas del segundo envio no ven al primero.
		doReturn(false).when(clientes).existsByDocumento(anyString());
		doReturn(false).when(usuarios).existsByNombreUsuario(anyString());

		MvcResult r = mvc.perform(post("/recepcion/clientes").session(Sesiones.como(recep)).param("documento", DOCUMENTO).param("nombres", "Ana Doble"))
				.andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "documento")).andReturn();

		assertThat(Sesiones.cuerpo(r)).contains("Ya existe un cliente con ese documento");
		assertThat(clientes.count()).isEqualTo(clientesAntes);
		assertThat(usuarios.count()).isEqualTo(usuariosAntes);
	}
}
