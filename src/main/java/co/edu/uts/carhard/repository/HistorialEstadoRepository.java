package co.edu.uts.carhard.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import co.edu.uts.carhard.model.HistorialEstado;

public interface HistorialEstadoRepository extends JpaRepository<HistorialEstado, Long> {

	List<HistorialEstado> findByOrdenIdOrderByFechaHoraAscIdAsc(Long idOrden);
}
