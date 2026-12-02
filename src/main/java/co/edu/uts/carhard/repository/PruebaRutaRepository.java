package co.edu.uts.carhard.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import co.edu.uts.carhard.model.PruebaRuta;

public interface PruebaRutaRepository extends JpaRepository<PruebaRuta, Long> {

	/** Pruebas de ruta de una orden, de la mas reciente a la mas antigua. */
	List<PruebaRuta> findByOrdenIdOrderByFechaDescIdDesc(Long idOrden);
}
