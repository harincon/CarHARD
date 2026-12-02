package co.edu.uts.carhard.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import co.edu.uts.carhard.model.Servicio;

public interface ServicioRepository extends JpaRepository<Servicio, Long> {

	boolean existsByNombreIgnoreCase(String nombre);

	boolean existsByNombreIgnoreCaseAndIdNot(String nombre, Long id);

	List<Servicio> findByActivoTrueOrderByNombre();

	List<Servicio> findAllByOrderByNombre();
}
