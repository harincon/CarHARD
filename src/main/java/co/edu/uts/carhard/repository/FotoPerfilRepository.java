package co.edu.uts.carhard.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import co.edu.uts.carhard.model.FotoPerfil;

public interface FotoPerfilRepository extends JpaRepository<FotoPerfil, Long> {

	/** Solo la fecha de la foto (no la imagen): sirve para saber si existe y para versionar su URL. */
	@Query("select f.actualizada from FotoPerfil f where f.idUsuario = :id")
	Optional<LocalDateTime> fechaDe(@Param("id") Long id);
}
