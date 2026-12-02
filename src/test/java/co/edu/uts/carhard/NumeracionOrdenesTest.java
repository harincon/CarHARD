package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.time.Year;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.Diagnostico;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.EstadoRevision;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.DiagnosticoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;

/** El consecutivo OT-AAAA-NNNN y DX-AAAA-NNNN sigue creciendo después de 9999 (no se compara como texto). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class NumeracionOrdenesTest {

	@Autowired MockMvc mvc;
	@Autowired OrdenTrabajoRepository ordenes;
	@Autowired DiagnosticoRepository diagnosticos;
	@Autowired Fixtures fx;

	private final String anio = String.valueOf(Year.now().getValue());

	private void abrir(Long idVehiculo) throws Exception {
		mvc.perform(post("/recepcion/ordenes").session(Sesiones.como(RolNombre.RECEPCIONISTA)).param("idVehiculo", String.valueOf(idVehiculo))
				.param("motivoIngreso", "Revisión")).andExpect(redirectedUrl("/recepcion/ordenes"));
	}

	@Test
	void lasOrdenesSiguenDespuesDeLaNumero9999() throws Exception {
		fx.orden(fx.vehiculo(fx.cliente()), fx.usuario(RolNombre.RECEPCIONISTA), EstadoOrden.ENTREGADO, "OT-" + anio + "-9999");
		var v1 = fx.vehiculo(fx.cliente());
		var v2 = fx.vehiculo(fx.cliente());
		abrir(v1.getId());
		abrir(v2.getId());
		assertThat(ordenes.findByVehiculoIdOrderByFechaIngresoDesc(v1.getId())).extracting(OrdenTrabajo::getNumeroOrden).containsExactly("OT-" + anio + "-10000");
		assertThat(ordenes.findByVehiculoIdOrderByFechaIngresoDesc(v2.getId())).extracting(OrdenTrabajo::getNumeroOrden).containsExactly("OT-" + anio + "-10001");
	}

	@Test
	void losDiagnosticosSiguenDespuesDelSerial9999() throws Exception {
		Usuario mecanico = fx.usuario(RolNombre.MECANICO);
		OrdenTrabajo previa = fx.ordenAsignada(mecanico, EstadoOrden.ENTREGADO);
		Diagnostico d = new Diagnostico();
		d.setSerial("DX-" + anio + "-9999");
		d.setHallazgos("previo");
		d.setFecha(LocalDateTime.now());
		d.setEstadoRevision(EstadoRevision.APROBADO);
		d.setOrden(previa);
		d.setMecanico(mecanico);
		diagnosticos.saveAndFlush(d);

		for (String esperado : new String[] { "10000", "10001" }) {
			OrdenTrabajo o = fx.ordenAsignada(mecanico, EstadoOrden.EN_DIAGNOSTICO);
			mvc.perform(post("/mecanico/ordenes/" + o.getId() + "/diagnostico").session(Sesiones.como(mecanico)).param("hallazgos", "Falla")
					.param("lineas[0].tipo", "MANO_OBRA").param("lineas[0].descripcion", "Trabajo").param("lineas[0].valor", "1000")
					.param("lineas[0].cantidad", "1")).andExpect(status().is3xxRedirection());
			assertThat(diagnosticos.findByOrdenIdOrderByFechaDescIdDesc(o.getId())).extracting(Diagnostico::getSerial).containsExactly("DX-" + anio + "-" + esperado);
		}
	}
}
