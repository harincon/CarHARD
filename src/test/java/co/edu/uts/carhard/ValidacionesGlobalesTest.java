package co.edu.uts.carhard;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.annotation.Transactional;

import co.edu.uts.carhard.model.Cliente;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.EstadoRevision;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.model.Vehiculo;
import co.edu.uts.carhard.repository.ClienteRepository;
import co.edu.uts.carhard.repository.UsuarioRepository;

/**
 * HU-23: ninguna ruta de la aplicacion responde con error 500 (ni lanza una excepcion) ante datos basura:
 * parametros vacios, texto donde va un numero, textos de 10.000 caracteres, negativos, scripts, numeros
 * enormes e identificadores que no existen o no son numeros. Es un recorrido de todas las rutas por rol.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ValidacionesGlobalesTest {

	/** rol, metodo y ruta; {id} se reemplaza por cada identificador de prueba. */
	private static final String[] RUTAS = {
			"ADMIN GET /admin/usuarios", "ADMIN GET /admin/usuarios/nuevo", "ADMIN POST /admin/usuarios",
			"ADMIN GET /admin/usuarios/{id}/editar", "ADMIN POST /admin/usuarios/{id}", "ADMIN POST /admin/usuarios/{id}/inactivar",
			"ADMIN POST /admin/usuarios/{id}/activar",
			"ADMIN GET /admin/servicios", "ADMIN GET /admin/servicios/nuevo", "ADMIN POST /admin/servicios",
			"ADMIN GET /admin/servicios/{id}/editar", "ADMIN POST /admin/servicios/{id}", "ADMIN POST /admin/servicios/{id}/inactivar",
			"ADMIN POST /admin/servicios/{id}/activar",
			"ADMIN GET /admin/repuestos", "ADMIN GET /admin/repuestos/nuevo", "ADMIN POST /admin/repuestos",
			"ADMIN GET /admin/repuestos/{id}/editar", "ADMIN POST /admin/repuestos/{id}", "ADMIN POST /admin/repuestos/{id}/inactivar",
			"ADMIN POST /admin/repuestos/{id}/activar",
			"ADMIN GET /admin/ordenes", "ADMIN GET /admin/ordenes/{id}", "ADMIN GET /admin/dashboard",

			"RECEPCIONISTA GET /recepcion/clientes", "RECEPCIONISTA GET /recepcion/clientes/nuevo", "RECEPCIONISTA POST /recepcion/clientes",
			"RECEPCIONISTA GET /recepcion/clientes/{id}", "RECEPCIONISTA GET /recepcion/clientes/{id}/editar",
			"RECEPCIONISTA POST /recepcion/clientes/{id}", "RECEPCIONISTA POST /recepcion/clientes/{id}/restablecer-clave",
			"RECEPCIONISTA GET /recepcion/clientes/{id}/vehiculos/nuevo", "RECEPCIONISTA POST /recepcion/clientes/{id}/vehiculos",
			"RECEPCIONISTA GET /recepcion/vehiculos/{id}/editar", "RECEPCIONISTA POST /recepcion/vehiculos/{id}",
			"RECEPCIONISTA POST /recepcion/vehiculos/{id}/eliminar", "RECEPCIONISTA GET /recepcion/vehiculos/{id}/hoja-de-vida",
			"RECEPCIONISTA GET /recepcion/ordenes", "RECEPCIONISTA GET /recepcion/ordenes/{id}", "RECEPCIONISTA GET /recepcion/ordenes/nueva",
			"RECEPCIONISTA POST /recepcion/ordenes", "RECEPCIONISTA POST /recepcion/ordenes/{id}/asignar",
			"RECEPCIONISTA POST /recepcion/ordenes/{id}/entregar",

			"MECANICO GET /mecanico/ordenes", "MECANICO GET /mecanico/ordenes/{id}", "MECANICO POST /mecanico/ordenes/{id}/diagnostico",
			"MECANICO POST /mecanico/ordenes/{id}/avance", "MECANICO POST /mecanico/ordenes/{id}/terminar",

			"JEFE_TALLER GET /jefe/revisiones", "JEFE_TALLER GET /jefe/revisiones/{id}", "JEFE_TALLER POST /jefe/revisiones/{id}/aprobar",
			"JEFE_TALLER POST /jefe/revisiones/{id}/devolver",
			"JEFE_TALLER GET /jefe/pruebas-ruta", "JEFE_TALLER GET /jefe/pruebas-ruta/{id}", "JEFE_TALLER POST /jefe/pruebas-ruta/{id}/aprobar",
			"JEFE_TALLER POST /jefe/pruebas-ruta/{id}/devolver", "JEFE_TALLER GET /jefe/ordenes",

			"CLIENTE GET /cliente/mis-ordenes", "CLIENTE GET /cliente/vehiculos/{id}/hoja-de-vida", "CLIENTE GET /cliente/ordenes/{id}",
			"CLIENTE POST /cliente/ordenes/{id}/aprobar", "CLIENTE POST /cliente/ordenes/{id}/rechazar",

			"JEFE_TALLER GET /ordenes/{id}/diagnostico.pdf", "RECEPCIONISTA GET /ordenes/{id}/diagnostico.pdf",
			"MECANICO GET /ordenes/{id}/diagnostico.pdf", "CLIENTE GET /ordenes/{id}/diagnostico.pdf", "ADMIN GET /ordenes/{id}/diagnostico.pdf",
			"ADMIN GET /inicio", "CLIENTE GET /inicio", "ADMIN GET /cambiar-clave", "ADMIN POST /cambiar-clave", "MECANICO POST /cambiar-clave",
			"ADMIN POST /logout" };

	/** Todos los nombres de campo de los formularios de la aplicacion. */
	private static final String[] CAMPOS = { "q", "nombreCompleto", "nombreUsuario", "rol", "password", "claveNueva", "confirmacion",
			"documento", "nombres", "telefono", "direccion", "placa", "marca", "modelo", "anio", "color", "vin", "kilometraje",
			"idVehiculo", "motivoIngreso", "idMecanico", "observacion", "observaciones", "nota", "hallazgos", "codigo", "nombre",
			"descripcion", "precioUnitario", "precioBase", "stock", "lineas[0].tipo", "lineas[0].idRepuesto", "lineas[0].idServicio",
			"lineas[0].descripcion", "lineas[0].valor", "lineas[0].cantidad", "lineas[1].tipo", "lineas[1].valor", "lineas[1].cantidad" };

	private static final String[] BASURA = { "", "abc", "A".repeat(10_000), "-1", "<script>alert(1)</script>", "99999999999999999999999999", "x\u0000y", "​ " };

	@Autowired MockMvc mvc;
	@Autowired Fixtures fx;
	@Autowired UsuarioRepository usuarios;
	@Autowired ClienteRepository clientes;

	@Test
	void ningunaRutaDa5xxConDatosInvalidos() throws Exception {
		Usuario mecanico = usuarios.findByNombreUsuario("mecanico").orElseThrow();
		Cliente cliente = clientes.findByUsuarioId(usuarios.findByNombreUsuario("cliente.demo").orElseThrow().getId()).orElseThrow();
		Vehiculo vehiculo = fx.vehiculo(cliente);
		OrdenTrabajo enDiagnostico = fx.ordenAsignada(vehiculo, mecanico, EstadoOrden.EN_DIAGNOSTICO);
		OrdenTrabajo conCotizacion = fx.ordenAsignada(fx.vehiculo(cliente), mecanico, EstadoOrden.ESPERANDO_APROBACION);
		fx.diagnostico(conCotizacion, mecanico, EstadoRevision.APROBADO);
		OrdenTrabajo enRevision = fx.ordenAsignada(fx.vehiculo(cliente), mecanico, EstadoOrden.EN_REVISION_TECNICA);
		fx.diagnostico(enRevision, mecanico, EstadoRevision.PENDIENTE);
		OrdenTrabajo enReparacion = fx.ordenAsignada(fx.vehiculo(cliente), mecanico, EstadoOrden.EN_REPARACION);
		OrdenTrabajo enPrueba = fx.ordenAsignada(fx.vehiculo(cliente), mecanico, EstadoOrden.EN_PRUEBA_DE_RUTA);
		Usuario otro = fx.usuario(RolNombre.MECANICO);

		String[] ids = { String.valueOf(enDiagnostico.getId()), String.valueOf(conCotizacion.getId()), String.valueOf(enRevision.getId()),
				String.valueOf(enReparacion.getId()), String.valueOf(enPrueba.getId()), String.valueOf(vehiculo.getId()),
				String.valueOf(cliente.getId()), String.valueOf(otro.getId()), "abc", "-1", "99999999999999999999" };

		List<String> fallos = new ArrayList<>();
		int peticiones = 0;
		java.util.Map<Integer, Integer> estados = new java.util.TreeMap<>();
		for (String ruta : RUTAS) {
			String[] partes = ruta.split(" ");
			RolNombre rol = RolNombre.valueOf(partes[0]);
			HttpMethod metodo = HttpMethod.valueOf(partes[1]);
			String[] idsDeLaRuta = partes[2].contains("{id}") ? ids : new String[] { "" };
			String[] basura = metodo == HttpMethod.GET ? new String[] { "", BASURA[2] } : BASURA;
			for (String id : idsDeLaRuta) {
				for (String valor : basura) {
					MockHttpServletRequestBuilder peticion = MockMvcRequestBuilders.request(metodo, partes[2].replace("{id}", id)).session(Sesiones.como(rol));
					for (String campo : CAMPOS) {
						peticion.param(campo, valor);
					}
					peticiones++;
					try {
						int estado = mvc.perform(peticion).andReturn().getResponse().getStatus();
						estados.merge(estado, 1, Integer::sum);
						if (estado >= 500) {
							fallos.add(ruta + " id=" + id + " valor=" + resumen(valor) + " -> HTTP " + estado);
						}
					} catch (Exception e) {
						fallos.add(ruta + " id=" + id + " valor=" + resumen(valor) + " -> " + e.getClass().getSimpleName() + ": "
								+ (e.getCause() != null ? e.getCause() : e).toString().replace('\n', ' '));
					}
				}
			}
		}
		// La prueba no es vacia: una buena parte de las peticiones llega de verdad a los controladores.
		assertThat(estados.getOrDefault(200, 0)).isGreaterThan(100);
		assertThat(estados.getOrDefault(302, 0)).isGreaterThan(100);
		assertThat(peticiones).isGreaterThan(1000);
		assertThat(fallos).as("rutas que responden 5xx o lanzan excepción (%d peticiones)", peticiones).isEmpty();
	}

	@Test
	void elLoginTampocoDa5xx() throws Exception {
		List<String> fallos = new ArrayList<>();
		for (String valor : BASURA) {
			try {
				int estado = mvc.perform(MockMvcRequestBuilders.post("/login").param("nombreUsuario", valor).param("password", valor)).andReturn().getResponse().getStatus();
				if (estado >= 500) {
					fallos.add("login valor=" + resumen(valor) + " -> HTTP " + estado);
				}
			} catch (Exception e) {
				fallos.add("login valor=" + resumen(valor) + " -> " + e);
			}
		}
		assertThat(fallos).isEmpty();
	}

	private static String resumen(String valor) {
		return valor.length() > 20 ? valor.substring(0, 20) + "…(" + valor.length() + ")" : "'" + valor + "'";
	}
}
