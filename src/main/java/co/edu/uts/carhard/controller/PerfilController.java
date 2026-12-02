package co.edu.uts.carhard.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.server.ResponseStatusException;

import co.edu.uts.carhard.model.Cliente;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.ClienteRepository;
import co.edu.uts.carhard.repository.FotoPerfilRepository;
import co.edu.uts.carhard.repository.UsuarioRepository;
import co.edu.uts.carhard.security.SesionUsuario;
import jakarta.servlet.http.HttpSession;

/**
 * Inicio: muestra (solo lectura) los datos de quien ingresó. Esos datos los cambia el Administrador (usuarios internos)
 * o Recepción (clientes); cada persona solo cambia su clave.
 */
@Controller
public class PerfilController {

	private final UsuarioRepository usuarios;
	private final ClienteRepository clientes;
	private final FotoPerfilRepository fotos;

	public PerfilController(UsuarioRepository usuarios, ClienteRepository clientes, FotoPerfilRepository fotos) {
		this.usuarios = usuarios;
		this.clientes = clientes;
		this.fotos = fotos;
	}

	@GetMapping("/inicio")
	@Transactional(readOnly = true)
	public String inicio(HttpSession session, Model model) {
		Long id = idSesion(session);
		Usuario u = usuarios.findConRolById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		RolNombre rol = RolNombre.valueOf(u.getRol().getNombreRol());
		boolean cliente = rol == RolNombre.CLIENTE;
		String identificacion = u.getIdentificacion();
		String telefono = u.getTelefono();
		if (cliente) {
			// Los datos de un cliente son los que registró Recepción en su ficha.
			Cliente c = clientes.findByUsuarioId(id).orElse(null);
			identificacion = c == null ? null : c.getDocumento();
			telefono = c == null ? null : c.getTelefono();
			model.addAttribute("direccion", c == null ? null : c.getDireccion());
		}
		model.addAttribute("perfil", u);
		model.addAttribute("rolEtiqueta", rol.etiqueta());
		model.addAttribute("identificacion", identificacion);
		model.addAttribute("telefono", telefono);
		model.addAttribute("cargo", u.getCargo() != null ? u.getCargo() : rol.etiqueta());
		model.addAttribute("tieneFoto", fotos.existsById(id));
		model.addAttribute("esCliente", cliente);
		return "inicio";
	}

	/** La foto de quien tiene la sesión iniciada (se muestra en la barra superior y en Inicio). */
	@GetMapping("/perfil/foto")
	@Transactional(readOnly = true)
	public ResponseEntity<byte[]> foto(HttpSession session) {
		return FotosPerfil.servir(fotos, idSesion(session));
	}

	private Long idSesion(HttpSession session) {
		return ((SesionUsuario) session.getAttribute(SesionUsuario.ATTR)).idUsuario();
	}
}
