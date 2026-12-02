package co.edu.uts.carhard.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Foto de perfil de un usuario, ya reducida a JPEG cuadrado (ver PerfilController). */
@Entity
@Table(name = "fotos_perfil")
public class FotoPerfil {

	@Id
	@Column(name = "id_usuario")
	private Long idUsuario;

	@Column(nullable = false)
	private byte[] contenido;

	@Column(nullable = false)
	private LocalDateTime actualizada;

	public Long getIdUsuario() { return idUsuario; }
	public void setIdUsuario(Long idUsuario) { this.idUsuario = idUsuario; }
	public byte[] getContenido() { return contenido; }
	public void setContenido(byte[] contenido) { this.contenido = contenido; }
	public LocalDateTime getActualizada() { return actualizada; }
	public void setActualizada(LocalDateTime actualizada) { this.actualizada = actualizada; }
}
