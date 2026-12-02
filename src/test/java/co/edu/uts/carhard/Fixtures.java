package co.edu.uts.carhard;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.stereotype.Component;

import co.edu.uts.carhard.model.Cliente;
import co.edu.uts.carhard.model.Cotizacion;
import co.edu.uts.carhard.model.DetalleCotizacion;
import co.edu.uts.carhard.model.Diagnostico;
import co.edu.uts.carhard.model.EstadoCotizacion;
import co.edu.uts.carhard.model.EstadoOrden;
import co.edu.uts.carhard.model.EstadoRevision;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.Repuesto;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.TipoDetalle;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.model.Vehiculo;
import co.edu.uts.carhard.repository.ClienteRepository;
import co.edu.uts.carhard.repository.CotizacionRepository;
import co.edu.uts.carhard.repository.DetalleCotizacionRepository;
import co.edu.uts.carhard.repository.DiagnosticoRepository;
import co.edu.uts.carhard.repository.OrdenTrabajoRepository;
import co.edu.uts.carhard.repository.RepuestoRepository;
import co.edu.uts.carhard.repository.RolRepository;
import co.edu.uts.carhard.repository.UsuarioRepository;
import co.edu.uts.carhard.repository.VehiculoRepository;

/** Datos temporales para las pruebas automáticas (se revierten al terminar cada prueba). */
@Component
public class Fixtures {

	private static final AtomicInteger SEQ = new AtomicInteger(java.util.concurrent.ThreadLocalRandom.current().nextInt(100_000, 900_000));

	private final RolRepository roles;
	private final UsuarioRepository usuarios;
	private final ClienteRepository clientes;
	private final VehiculoRepository vehiculos;
	private final OrdenTrabajoRepository ordenes;
	private final DiagnosticoRepository diagnosticos;
	private final CotizacionRepository cotizaciones;
	private final DetalleCotizacionRepository detalles;
	private final RepuestoRepository repuestos;

	public Fixtures(RolRepository roles, UsuarioRepository usuarios, ClienteRepository clientes,
			VehiculoRepository vehiculos, OrdenTrabajoRepository ordenes, DiagnosticoRepository diagnosticos,
			CotizacionRepository cotizaciones, DetalleCotizacionRepository detalles, RepuestoRepository repuestos) {
		this.roles = roles;
		this.usuarios = usuarios;
		this.clientes = clientes;
		this.vehiculos = vehiculos;
		this.ordenes = ordenes;
		this.diagnosticos = diagnosticos;
		this.cotizaciones = cotizaciones;
		this.detalles = detalles;
		this.repuestos = repuestos;
		Sesiones.usuarios = usuarios;
	}

	public static int siguiente() {
		return SEQ.incrementAndGet();
	}

	public Usuario usuario(RolNombre rol) {
		int n = siguiente();
		Usuario u = new Usuario();
		u.setNombreCompleto("Usuario de prueba " + n);
		u.setNombreUsuario("u" + n);
		u.setPasswordHash("hash");
		u.setActivo(true);
		u.setDebeCambiarClave(false);
		u.setRol(roles.findByNombreRol(rol.name()).orElseThrow());
		return usuarios.save(u);
	}

	public Cliente cliente() {
		int n = siguiente();
		Usuario u = usuario(RolNombre.CLIENTE);
		Cliente c = new Cliente();
		c.setDocumento("DOC" + n);
		c.setNombres("Cliente de prueba " + n);
		c.setUsuario(u);
		return clientes.save(c);
	}

	public Vehiculo vehiculo(Cliente cliente) {
		int n = siguiente();
		Vehiculo v = new Vehiculo();
		v.setPlaca("PL" + n);
		v.setMarca("Mazda");
		v.setModelo("3");
		v.setAnio(2020);
		v.setKilometraje(1000);
		v.setCliente(cliente);
		return vehiculos.save(v);
	}

	public OrdenTrabajo orden(Vehiculo vehiculo, Usuario recepcionista, EstadoOrden estado, String numero) {
		OrdenTrabajo o = new OrdenTrabajo();
		o.setNumeroOrden(numero);
		o.setMotivoIngreso("Motivo de prueba");
		o.setFechaIngreso(LocalDateTime.now());
		o.setEstado(estado);
		o.setVehiculo(vehiculo);
		o.setRecepcionista(recepcionista);
		return ordenes.saveAndFlush(o);
	}

	/** Orden de un vehiculo nuevo (o del vehiculo dado) asignada a un mecanico, en el estado indicado. */
	public OrdenTrabajo ordenAsignada(Vehiculo vehiculo, Usuario mecanico, EstadoOrden estado) {
		OrdenTrabajo o = orden(vehiculo, usuario(RolNombre.RECEPCIONISTA), estado, "OT-TEST-" + siguiente());
		o.setMecanico(mecanico);
		return ordenes.saveAndFlush(o);
	}

	public OrdenTrabajo ordenAsignada(Usuario mecanico, EstadoOrden estado) {
		return ordenAsignada(vehiculo(cliente()), mecanico, estado);
	}

	/**
	 * Diagnostico con la cotizacion del ejemplo de la especificacion:
	 * Pastillas de freno $120.000 x1 + mano de obra $60.000 = subtotal 180.000, IVA 34.200, total 214.200.
	 */
	public Diagnostico diagnostico(OrdenTrabajo orden, Usuario mecanico, EstadoRevision estado) {
		Diagnostico d = new Diagnostico();
		d.setSerial("DX-TEST-" + siguiente());
		d.setHallazgos("Pastillas delanteras gastadas");
		d.setFecha(LocalDateTime.now());
		d.setEstadoRevision(estado);
		d.setOrden(orden);
		d.setMecanico(mecanico);
		diagnosticos.save(d);

		Cotizacion c = new Cotizacion();
		c.setSubtotal(new BigDecimal("180000.00"));
		c.setPorcentajeIva(new BigDecimal("19.00"));
		c.setTotal(new BigDecimal("214200.00"));
		c.setEstado(EstadoCotizacion.PENDIENTE);
		c.setDiagnostico(d);
		cotizaciones.save(c);

		Repuesto pastillas = repuestos.findAll().stream().filter(r -> r.getCodigo().equals("REP-001")).findFirst().orElseThrow();
		DetalleCotizacion r = new DetalleCotizacion();
		r.setTipo(TipoDetalle.REPUESTO);
		r.setDescripcion(pastillas.getNombre());
		r.setCantidad(1);
		r.setValorUnitario(new BigDecimal("120000.00"));
		r.setRepuesto(pastillas);
		r.setCotizacion(c);
		detalles.save(r);
		DetalleCotizacion m = new DetalleCotizacion();
		m.setTipo(TipoDetalle.MANO_OBRA);
		m.setDescripcion("Mano de obra frenos");
		m.setCantidad(1);
		m.setValorUnitario(new BigDecimal("60000.00"));
		m.setCotizacion(c);
		detalles.saveAndFlush(m);
		return d;
	}
}
