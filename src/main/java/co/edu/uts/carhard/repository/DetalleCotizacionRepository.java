package co.edu.uts.carhard.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import co.edu.uts.carhard.model.DetalleCotizacion;

public interface DetalleCotizacionRepository extends JpaRepository<DetalleCotizacion, Long> {

	List<DetalleCotizacion> findByCotizacionIdOrderById(Long idCotizacion);
}
