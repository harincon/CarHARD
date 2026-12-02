package co.edu.uts.carhard.repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import co.edu.uts.carhard.model.Cotizacion;
import co.edu.uts.carhard.model.EstadoCotizacion;

public interface CotizacionRepository extends JpaRepository<Cotizacion, Long> {

	Optional<Cotizacion> findByDiagnosticoId(Long idDiagnostico);

	/** HU-22: suma del total de las cotizaciones en un estado respondidas en [desde, hasta); 0 si no hay. */
	@Query("select coalesce(sum(c.total), 0) from Cotizacion c where c.estado = :estado "
			+ "and c.fechaRespuesta >= :desde and c.fechaRespuesta < :hasta")
	BigDecimal sumarTotalPorEstadoEntre(@Param("estado") EstadoCotizacion estado,
			@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);
}
