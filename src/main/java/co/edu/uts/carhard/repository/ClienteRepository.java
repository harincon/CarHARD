package co.edu.uts.carhard.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import co.edu.uts.carhard.model.Cliente;

public interface ClienteRepository extends JpaRepository<Cliente, Long> {

	boolean existsByDocumento(String documento);

	Optional<Cliente> findByUsuarioId(Long idUsuario);

	List<Cliente> findAllByOrderByNombres();
}
