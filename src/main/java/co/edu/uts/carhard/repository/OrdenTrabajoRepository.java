package co.edu.uts.carhard.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import co.edu.uts.carhard.model.EstadoOrden;
import jakarta.persistence.LockModeType;
import co.edu.uts.carhard.model.OrdenTrabajo;

public interface OrdenTrabajoRepository extends JpaRepository<OrdenTrabajo, Long> {

	boolean existsByVehiculoId(Long idVehiculo);

	boolean existsByVehiculoIdAndEstadoNotIn(Long idVehiculo, Collection<EstadoOrden> estados);

	/**
	 * Numeros de orden que empiezan por el patron (ej. "OT-2026-%"), del mayor al menor: primero por largo y luego
	 * por texto, para que OT-2026-10000 quede por encima de OT-2026-9999. Se usa la primera fila.
	 */
	@Query("select o.numeroOrden from OrdenTrabajo o where o.numeroOrden like :patron order by length(o.numeroOrden) desc, o.numeroOrden desc")
	List<String> ultimosNumeros(@Param("patron") String patron, Pageable pagina);

	/** Cuantas ordenes no finalizadas tiene asignadas un mecanico (para no dejarlas sin responsable). */
	boolean existsByMecanicoIdAndEstadoNotIn(Long idMecanico, Collection<EstadoOrden> estados);

	List<OrdenTrabajo> findAllByOrderByFechaIngresoDesc();

	/** HU-22: cantidad de ordenes por estado; cada fila es {EstadoOrden, Long}. */
	@Query("select o.estado, count(o) from OrdenTrabajo o group by o.estado")
	List<Object[]> contarPorEstado();

	/** HU-22: ordenes asignadas por mecanico, de mas a menos; cada fila es {String nombre, Long}. */
	@Query("select o.mecanico.nombreCompleto, count(o) from OrdenTrabajo o where o.mecanico is not null "
			+ "group by o.mecanico.id, o.mecanico.nombreCompleto order by count(o) desc, o.mecanico.nombreCompleto")
	List<Object[]> contarPorMecanico();

	/**
	 * HU-24: busqueda por placa o numero de orden. Los patrones llegan ya normalizados (mayusculas y con los
	 * comodines escapados con '!', ver BusquedaOrdenes); ambos valores van como parametros nombrados.
	 */
	@Query("select o from OrdenTrabajo o where upper(o.vehiculo.placa) like :placa escape '!' "
			+ "or upper(o.numeroOrden) like :numero escape '!' order by o.fechaIngreso desc")
	List<OrdenTrabajo> buscar(@Param("placa") String placa, @Param("numero") String numero);

	/** HU-21: hoja de vida de un vehiculo, de la orden mas reciente a la mas antigua. */
	List<OrdenTrabajo> findByVehiculoIdOrderByFechaIngresoDesc(Long idVehiculo);

	/**
	 * Lee la orden bloqueando su fila (SELECT ... FOR UPDATE) hasta el fin de la transaccion: dos peticiones
	 * simultaneas sobre la misma orden (doble clic, dos usuarios) se atienden una tras otra (HU-16).
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select o from OrdenTrabajo o where o.id = :id")
	Optional<OrdenTrabajo> findParaCambiar(@Param("id") Long id);

	/** HU-13: ordenes en un estado, de la mas antigua a la mas reciente. */
	List<OrdenTrabajo> findByEstadoOrderByFechaIngreso(EstadoOrden estado);

	/** HU-10: ordenes asignadas a un mecanico. */
	@Query("select o from OrdenTrabajo o where o.mecanico.id = :idMecanico order by o.fechaIngreso desc")
	List<OrdenTrabajo> findAsignadas(@Param("idMecanico") Long idMecanico);

	/** HU-14: ordenes de los vehiculos de un cliente, identificado por su usuario. */
	@Query("select o from OrdenTrabajo o where o.vehiculo.cliente.usuario.id = :idUsuario order by o.fechaIngreso desc")
	List<OrdenTrabajo> findDelCliente(@Param("idUsuario") Long idUsuario);
}
