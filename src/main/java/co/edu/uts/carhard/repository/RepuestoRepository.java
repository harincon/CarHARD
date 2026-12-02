package co.edu.uts.carhard.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import co.edu.uts.carhard.model.Repuesto;

public interface RepuestoRepository extends JpaRepository<Repuesto, Long> {

	boolean existsByCodigo(String codigo);

	boolean existsByCodigoAndIdNot(String codigo, Long id);

	List<Repuesto> findByActivoTrueOrderByNombre();

	List<Repuesto> findAllByOrderByNombre();
}
