package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.Cliente;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.HistorialEstado;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.Repuesto;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.model.Vehiculo;
import co.edu.uts.carhard.repository.HistorialEstadoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;
import co.edu.uts.carhard.repository.RepuestoRepository;

/** HU-16 de punta a punta: cada paso del flujo, hecho por su rol, deja su registro en el historial. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class FlujoOrdenTest {

	@Autowired MockMvc mvc;
	@Autowired OrdenTrabajoRepository ordenes;
	@Autowired HistorialEstadoRepository historial;
	@Autowired RepuestoRepository repuestos;
	@Autowired Fixtures fx;

	private Usuario recep;
	private Usuario mecanico;
	private Usuario jefe;
	private Cliente cliente;
	private OrdenTrabajo orden;

	@BeforeEach
	void abrirYAsignar() throws Exception {
		recep = fx.usuario(RolNombre.RECEPCIONISTA);
		mecanico = fx.usuario(RolNombre.MECANICO);
		jefe = fx.usuario(RolNombre.JEFE_TALLER);
		cliente = fx.cliente();
		Vehiculo v = fx.vehiculo(cliente);
		mvc.perform(post("/recepcion/ordenes").session(Sesiones.como(recep)).param("idVehiculo", String.valueOf(v.getId()))
				.param("motivoIngreso", "Suena raro al frenar")).andExpect(redirectedUrl("/recepcion/ordenes"));
		orden = ordenes.findAll().stream().filter(o -> o.getVehiculo().getId().equals(v.getId())).findFirst().orElseThrow();
		mvc.perform(post("/recepcion/ordenes/" + orden.getId() + "/asignar").session(Sesiones.como(recep))
				.param("idMecanico", String.valueOf(mecanico.getId()))).andExpect(redirectedUrl("/recepcion/ordenes/" + orden.getId()));
	}

	private void diagnosticar(String hallazgos) throws Exception {
		Repuesto pastillas = repuestos.findAll().stream().filter(r -> r.getCodigo().equals("REP-001")).findFirst().orElseThrow();
		mvc.perform(post("/mecanico/ordenes/" + orden.getId() + "/diagnostico").session(Sesiones.como(mecanico)).param("hallazgos", hallazgos)
				.param("lineas[0].tipo", "REPUESTO").param("lineas[0].idRepuesto", String.valueOf(pastillas.getId())).param("lineas[0].cantidad", "1")
				.param("lineas[1].tipo", "MANO_OBRA").param("lineas[1].descripcion", "Mano de obra frenos").param("lineas[1].valor", "60000")
				.param("lineas[1].cantidad", "1")).andExpect(redirectedUrl("/mecanico/ordenes/" + orden.getId()));
	}

	private void aprobarJefe() throws Exception {
		mvc.perform(post("/jefe/revisiones/" + orden.getId() + "/aprobar").session(Sesiones.como(jefe))).andExpect(redirectedUrl("/jefe/revisiones"));
	}

	private List<EstadoOrden> nuevos() {
		return historial.findByOrdenIdOrderByFechaHoraAscIdAsc(orden.getId()).stream().map(HistorialEstado::getEstadoNuevo).toList();
	}

	@Test
	void flujoAprobadoRegistraElHistorialCompleto() throws Exception {
		diagnosticar("Pastillas gastadas");
		aprobarJefe();
		mvc.perform(post("/cliente/ordenes/" + orden.getId() + "/aprobar").session(Sesiones.como(cliente.getUsuario())))
				.andExpect(redirectedUrl("/cliente/ordenes/" + orden.getId()));

		List<HistorialEstado> h = historial.findByOrdenIdOrderByFechaHoraAscIdAsc(orden.getId());
		assertThat(h).extracting(HistorialEstado::getEstadoAnterior).containsExactly(null, EstadoOrden.RECIBIDO, EstadoOrden.EN_DIAGNOSTICO,
				EstadoOrden.EN_REVISION_TECNICA, EstadoOrden.ESPERANDO_APROBACION);
		assertThat(nuevos()).containsExactly(EstadoOrden.RECIBIDO, EstadoOrden.EN_DIAGNOSTICO, EstadoOrden.EN_REVISION_TECNICA,
				EstadoOrden.ESPERANDO_APROBACION, EstadoOrden.EN_REPARACION);
		assertThat(h).extracting(x -> x.getUsuario().getId()).containsExactly(recep.getId(), recep.getId(), mecanico.getId(), jefe.getId(),
				cliente.getUsuario().getId());

		String detalle = Sesiones.cuerpo(mvc.perform(get("/recepcion/ordenes/" + orden.getId()).session(Sesiones.como(recep)))
				.andExpect(status().isOk()).andReturn());
		assertThat(detalle).contains("En reparación").contains("Cotización aprobada por el cliente");
	}

	@Test
	void flujoConDevolucionYRechazo() throws Exception {
		diagnosticar("Primer diagnóstico");
		mvc.perform(post("/jefe/revisiones/" + orden.getId() + "/devolver").session(Sesiones.como(jefe)).param("observacion", "Revise los discos"))
				.andExpect(redirectedUrl("/jefe/revisiones"));
		diagnosticar("Discos y pastillas");
		aprobarJefe();
		mvc.perform(post("/cliente/ordenes/" + orden.getId() + "/rechazar").session(Sesiones.como(cliente.getUsuario())))
				.andExpect(redirectedUrl("/cliente/ordenes/" + orden.getId()));

		assertThat(nuevos()).containsExactlyElementsOf(Arrays.asList(EstadoOrden.RECIBIDO, EstadoOrden.EN_DIAGNOSTICO,
				EstadoOrden.EN_REVISION_TECNICA, EstadoOrden.EN_DIAGNOSTICO, EstadoOrden.EN_REVISION_TECNICA,
				EstadoOrden.ESPERANDO_APROBACION, EstadoOrden.CERRADA_SIN_REPARAR));
		assertThat(ordenes.findById(orden.getId()).orElseThrow().getEstado()).isEqualTo(EstadoOrden.CERRADA_SIN_REPARAR);
	}
}
