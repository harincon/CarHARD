package co.edu.uts.carhard.controller;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import co.edu.uts.carhard.form.ClienteForm;
import co.edu.uts.carhard.model.Cliente;
import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.model.Usuario;
import co.edu.uts.carhard.repository.ClienteRepository;
import co.edu.uts.carhard.repository.FotoPerfilRepository;
import co.edu.uts.carhard.repository.RolRepository;
import co.edu.uts.carhard.repository.UsuarioRepository;
import co.edu.uts.carhard.repository.VehiculoRepository;
import co.edu.uts.carhard.security.PasswordHasher;
import jakarta.validation.Valid;

@Controller
@RequestMapping("/recepcion/clientes")
public class RecepcionClienteController {

	private final ClienteRepository clientes;
	private final UsuarioRepository usuarios;
	private final RolRepository roles;
	private final VehiculoRepository vehiculos;
	private final TransactionTemplate tx;
	private final FotoPerfilRepository fotos;

	public RecepcionClienteController(ClienteRepository clientes, UsuarioRepository usuarios, RolRepository roles,
			VehiculoRepository vehiculos, TransactionTemplate tx, FotoPerfilRepository fotos) {
		this.clientes = clientes;
		this.usuarios = usuarios;
		this.roles = roles;
		this.vehiculos = vehiculos;
		this.tx = tx;
		this.fotos = fotos;
	}

	@GetMapping
	public String lista(Model model) {
		model.addAttribute("clientes", clientes.findAllByOrderByNombres());
		return "recepcion/clientes/lista";
	}

	@GetMapping("/nuevo")
	public String nuevo(Model model) {
		model.addAttribute("form", new ClienteForm());
		return "recepcion/clientes/form";
	}

	/** Crea el Cliente y su Usuario (rol CLIENTE) en una sola transaccion; la clave temporal se muestra una vez. */
	@PostMapping
	public String registrar(@Valid @ModelAttribute("form") ClienteForm form, BindingResult errores,
			RedirectAttributes flash) {
		if (!errores.hasFieldErrors("documento")) {
			if (clientes.existsByDocumento(form.getDocumento())) {
				errores.rejectValue("documento", "duplicado", "Ya existe un cliente con ese documento");
			} else if (usuarios.existsByNombreUsuario(nombreUsuarioDe(form.getDocumento()))) {
				errores.rejectValue("documento", "usuarioExistente", "Ya existe un usuario con ese documento");
			}
		}
		if (errores.hasErrors()) {
			return "recepcion/clientes/form";
		}
		String clave = PasswordHasher.generarClaveTemporal();
		Cliente c;
		try {
			c = tx.execute(status -> crear(form, clave));
		} catch (DataIntegrityViolationException e) {
			// Doble envio: las verificaciones previas no vieron al primero, pero los UNIQUE de la BD si.
			errores.rejectValue("documento", "duplicado", "Ya existe un cliente con ese documento");
			return "recepcion/clientes/form";
		}
		flash.addFlashAttribute("ok", "Cliente registrado. Entregue estas credenciales: se muestran una sola vez.");
		flash.addFlashAttribute("usuarioNuevo", c.getUsuario().getNombreUsuario());
		flash.addFlashAttribute("claveTemporal", clave);
		return "redirect:/recepcion/clientes/" + c.getId();
	}

	private Cliente crear(ClienteForm form, String clave) {
		Usuario u = new Usuario();
		u.setNombreCompleto(form.getNombres());
		u.setNombreUsuario(nombreUsuarioDe(form.getDocumento()));
		u.setPasswordHash(PasswordHasher.hash(clave));
		u.setCorreo(form.getCorreo());
		u.setActivo(true);
		u.setDebeCambiarClave(true);
		u.setRol(roles.findByNombreRol(RolNombre.CLIENTE.name()).orElseThrow());
		usuarios.saveAndFlush(u);

		Cliente c = new Cliente();
		c.setDocumento(form.getDocumento());
		c.setNombres(form.getNombres());
		c.setTelefono(form.getTelefono());
		c.setDireccion(form.getDireccion());
		c.setUsuario(u);
		return clientes.saveAndFlush(c);
	}

	@GetMapping("/{id}")
	public String detalle(@PathVariable Long id, Model model) {
		model.addAttribute("cliente", buscar(id));
		model.addAttribute("vehiculos", vehiculos.findByClienteIdOrderByPlaca(id));
		return "recepcion/clientes/detalle";
	}

	@GetMapping("/{id}/editar")
	public String editar(@PathVariable Long id, Model model) {
		Cliente c = buscar(id);
		ClienteForm form = new ClienteForm();
		form.setDocumento(c.getDocumento());
		form.setNombres(c.getNombres());
		form.setTelefono(c.getTelefono());
		form.setDireccion(c.getDireccion());
		form.setCorreo(c.getUsuario().getCorreo());
		model.addAttribute("form", form);
		model.addAttribute("idEdicion", id);
		model.addAttribute("fotoUrl", fotoUrl(c));
		return "recepcion/clientes/form";
	}

	/** Corrige nombres, telefono y direccion; el documento (que es el usuario de ingreso) no se puede cambiar. */
	@PostMapping("/{id}")
	@Transactional
	public String actualizar(@PathVariable Long id, @Valid @ModelAttribute("form") ClienteForm form,
			BindingResult errores, Model model, RedirectAttributes flash) {
		Cliente c = buscar(id);
		if (errores.hasFieldErrors("nombres") || errores.hasFieldErrors("telefono") || errores.hasFieldErrors("direccion")
				|| errores.hasFieldErrors("correo")) {
			form.setDocumento(c.getDocumento());
			model.addAttribute("idEdicion", id);
			model.addAttribute("fotoUrl", fotoUrl(c));
			return "recepcion/clientes/form";
		}
		c.setNombres(form.getNombres());
		c.setTelefono(form.getTelefono());
		c.setDireccion(form.getDireccion());
		c.getUsuario().setNombreCompleto(form.getNombres());
		c.getUsuario().setCorreo(form.getCorreo());
		clientes.save(c);
		flash.addFlashAttribute("ok", "Datos del cliente actualizados");
		return "redirect:/recepcion/clientes/" + id;
	}

	@PostMapping("/{id}/foto")
	@Transactional
	public String subirFoto(@PathVariable Long id, @RequestParam(name = "foto", required = false) MultipartFile archivo,
			RedirectAttributes flash) {
		String error = FotosPerfil.guardar(fotos, buscar(id).getUsuario().getId(), archivo);
		flash.addFlashAttribute(error == null ? "ok" : "error", error == null ? "Foto actualizada" : error);
		return "redirect:/recepcion/clientes/" + id + "/editar";
	}

	@PostMapping("/{id}/foto/eliminar")
	@Transactional
	public String quitarFoto(@PathVariable Long id, RedirectAttributes flash) {
		FotosPerfil.quitar(fotos, buscar(id).getUsuario().getId());
		flash.addFlashAttribute("ok", "Foto eliminada");
		return "redirect:/recepcion/clientes/" + id + "/editar";
	}

	@GetMapping("/{id}/foto")
	@Transactional(readOnly = true)
	public ResponseEntity<byte[]> foto(@PathVariable Long id) {
		return FotosPerfil.servir(fotos, buscar(id).getUsuario().getId());
	}

	private String fotoUrl(Cliente c) {
		return FotosPerfil.url(fotos, c.getUsuario().getId(), "/recepcion/clientes/" + c.getId() + "/foto");
	}

	@PostMapping("/{id}/restablecer-clave")
	@Transactional
	public String restablecerClave(@PathVariable Long id, RedirectAttributes flash) {
		Cliente c = buscar(id);
		String clave = PasswordHasher.generarClaveTemporal();
		Usuario u = c.getUsuario();
		u.setPasswordHash(PasswordHasher.hash(clave));
		u.setDebeCambiarClave(true);
		usuarios.save(u);
		flash.addFlashAttribute("ok", "Clave restablecida. Entregue la nueva clave temporal: se muestra una sola vez.");
		flash.addFlashAttribute("usuarioNuevo", u.getNombreUsuario());
		flash.addFlashAttribute("claveTemporal", clave);
		return "redirect:/recepcion/clientes/" + id;
	}

	private Cliente buscar(Long id) {
		return clientes.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
	}

	private static String nombreUsuarioDe(String documento) {
		return documento.toLowerCase(java.util.Locale.ROOT);
	}
}
