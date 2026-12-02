package co.edu.uts.carhard.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import co.edu.uts.carhard.model.Usuario;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

	Optional<Usuario> findByNombreUsuario(String nombreUsuario);

	boolean existsByNombreUsuario(String nombreUsuario);

	/** Usuario con su rol ya cargado (lo usa el interceptor para revalidar la sesion). */
	@Query("select u from Usuario u join fetch u.rol where u.id = :id")
	Optional<Usuario> findConRolById(@Param("id") Long id);

	/** Usuarios activos de un rol (por ejemplo, los mecanicos que se pueden asignar). */
	@Query("select u from Usuario u where u.rol.nombreRol = :rol and u.activo = true order by u.nombreCompleto")
	List<Usuario> findActivosPorRol(@Param("rol") String rol);

	@Query("select u from Usuario u where u.rol.nombreRol <> :excluido order by u.nombreCompleto")
	List<Usuario> findInternos(@Param("excluido") String excluido);
}
