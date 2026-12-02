package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.Cliente;
import co.edu.uts.carhard.model.Diagnostico;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.EstadoRevision;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.DiagnosticoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;

/** HU-14: el cliente ve solo las órdenes de sus vehículos y la fase en que van. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ClienteOrdenesTest {

	@Autowired MockMvc mvc;
	@Autowired OrdenTrabajoRepository ordenes;
	@Autowired DiagnosticoRepository diagnosticos;
	@Autowired Fixtures fx;

	private OrdenTrabajo ordenDe(Cliente c, EstadoOrden estado) {
		return fx.ordenAsignada(fx.vehiculo(c), fx.usuario(RolNombre.MECANICO), estado);
	}

	@Test
	void clienteConDosVehiculosVeLaFaseDeCadaOrden() throws Exception {
		Cliente c = fx.cliente();
		OrdenTrabajo o1 = ordenDe(c, EstadoOrden.RECIBIDO);
		OrdenTrabajo o2 = ordenDe(c, EstadoOrden.EN_DIAGNOSTICO);
		OrdenTrabajo ajena = ordenDe(fx.cliente(), EstadoOrden.RECIBIDO);
		String body = Sesiones.cuerpo(mvc.perform(get("/cliente/mis-ordenes").session(Sesiones.como(c.getUsuario())))
				.andExpect(status().isOk()).andReturn());
		assertThat(body).contains(o1.getNumeroOrden()).contains(o2.getNumeroOrden()).doesNotContain(ajena.getNumeroOrden())
				.contains("Recibido").contains("En diagnóstico").contains(o1.getVehiculo().getPlaca());
	}

	@Test
	void ordenAjenaPorUrlDa403YLaPropiaSeVe() throws Exception {
		Cliente c = fx.cliente();
		OrdenTrabajo propia = ordenDe(c, EstadoOrden.EN_DIAGNOSTICO);
		OrdenTrabajo ajena = ordenDe(fx.cliente(), EstadoOrden.EN_DIAGNOSTICO);
		mvc.perform(get("/cliente/ordenes/" + ajena.getId()).session(Sesiones.como(c.getUsuario()))).andExpect(status().isForbidden());
		String body = Sesiones.cuerpo(mvc.perform(get("/cliente/ordenes/" + propia.getId()).session(Sesiones.como(c.getUsuario())))
				.andExpect(status().isOk()).andReturn());
		assertThat(body).contains(propia.getNumeroOrden()).contains("En diagnóstico");
		mvc.perform(get("/cliente/ordenes/9999999").session(Sesiones.como(c.getUsuario()))).andExpect(status().isNotFound());
	}

	@Test
	void noVeLaCotizacionAntesDeQueElJefeLaApruebe() throws Exception {
		Cliente c = fx.cliente();
		Usuario mecanico = fx.usuario(RolNombre.MECANICO);
		OrdenTrabajo o = fx.ordenAsignada(fx.vehiculo(c), mecanico, EstadoOrden.EN_REVISION_TECNICA);
		Diagnostico d = fx.diagnostico(o, mecanico, EstadoRevision.PENDIENTE);
		String antes = Sesiones.cuerpo(mvc.perform(get("/cliente/ordenes/" + o.getId()).session(Sesiones.como(c.getUsuario()))).andReturn());
		assertThat(antes).doesNotContain("214.200").doesNotContain("Pastillas delanteras gastadas");

		d.setEstadoRevision(EstadoRevision.APROBADO);
		diagnosticos.saveAndFlush(d);
		o.setEstado(EstadoOrden.ESPERANDO_APROBACION);
		ordenes.saveAndFlush(o);
		String despues = Sesiones.cuerpo(mvc.perform(get("/cliente/ordenes/" + o.getId()).session(Sesiones.como(c.getUsuario()))).andReturn());
		assertThat(despues).contains("214.200").contains("Pastillas delanteras gastadas").contains("Esperando aprobación");
	}

	@Test
	void menuDelClienteYOtrosRolesNoEntran() throws Exception {
		String inicio = Sesiones.cuerpo(mvc.perform(get("/inicio").session(Sesiones.como(RolNombre.CLIENTE))).andReturn());
		assertThat(inicio).contains("/cliente/mis-ordenes").doesNotContain("estarán disponibles");
		mvc.perform(get("/cliente/mis-ordenes").session(Sesiones.como(RolNombre.RECEPCIONISTA))).andExpect(status().isForbidden());
		mvc.perform(get("/cliente/mis-ordenes").session(Sesiones.como(RolNombre.MECANICO))).andExpect(status().isForbidden());
	}
}
