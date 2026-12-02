package co.edu.uts.carhard.repository;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import co.edu.uts.carhard.model.Diagnostico;

public interface DiagnosticoRepository extends JpaRepository<Diagnostico, Long> {

	/**
	 * Seriales del año que empiezan por el patron (ej. "DX-2026-%"), del mayor al menor. Se ordena primero por
	 * largo y luego por texto para que DX-2026-10000 quede por encima de DX-2026-9999. Se usa la primera fila.
	 */
	@Query("select d.serial from Diagnostico d where d.serial like :patron order by length(d.serial) desc, d.serial desc")
	List<String> ultimosSeriales(@Param("patron") String patron, Pageable pagina);

	/** Diagnosticos de una orden, del mas reciente al mas antiguo. */
	List<Diagnostico> findByOrdenIdOrderByFechaDescIdDesc(Long idOrden);
}
