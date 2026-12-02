package co.edu.uts.carhard.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import co.edu.uts.carhard.model.Vehiculo;

public interface VehiculoRepository extends JpaRepository<Vehiculo, Long> {

	boolean existsByPlaca(String placa);

	boolean existsByPlacaAndIdNot(String placa, Long id);

	List<Vehiculo> findByClienteIdOrderByPlaca(Long idCliente);

	/** Vehiculos de un cliente, identificado por su usuario. */
	List<Vehiculo> findByClienteUsuarioIdOrderByPlaca(Long idUsuario);
}
