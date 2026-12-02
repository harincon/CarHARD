package co.edu.uts.carhard.controller;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Iterator;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import co.edu.uts.carhard.model.FotoPerfil;
import co.edu.uts.carhard.repository.FotoPerfilRepository;

/**
 * Manejo de la foto de perfil que usan los controladores donde el taller edita los datos de una persona
 * (Administrador: usuarios internos; Recepción: clientes). Cada quien ve su propia foto en {@code /perfil/foto}.
 */
final class FotosPerfil {

	static final long MAX_BYTES = 4L * 1024 * 1024;
	/** Lado de la foto guardada: basta para el avatar y mantiene la tabla pequeña. */
	private static final int LADO = 256;
	/** Se descarta una imagen con demasiados pixeles antes de decodificarla (evita agotar la memoria). */
	private static final long MAX_PIXELES = 25_000_000L;

	private FotosPerfil() {
	}

	/** Guarda la foto (reemplaza la anterior). Devuelve el mensaje de error, o null si quedó guardada. */
	static String guardar(FotoPerfilRepository fotos, Long idUsuario, MultipartFile archivo) {
		if (archivo == null || archivo.isEmpty()) {
			return "Seleccione una imagen";
		}
		if (archivo.getSize() > MAX_BYTES) {
			return "La imagen supera los 4 MB";
		}
		byte[] jpeg;
		try {
			jpeg = reducir(archivo.getBytes());
		} catch (IOException | RuntimeException e) {
			jpeg = null;
		}
		if (jpeg == null) {
			return "El archivo no es una imagen válida (use JPG, PNG o GIF)";
		}
		FotoPerfil f = fotos.findById(idUsuario).orElseGet(() -> {
			FotoPerfil nueva = new FotoPerfil();
			nueva.setIdUsuario(idUsuario);
			return nueva;
		});
		f.setContenido(jpeg);
		f.setActualizada(LocalDateTime.now());
		fotos.save(f);
		return null;
	}

	static void quitar(FotoPerfilRepository fotos, Long idUsuario) {
		fotos.findById(idUsuario).ifPresent(fotos::delete);
	}

	/** La imagen como respuesta HTTP; 404 si la persona no tiene foto. */
	static ResponseEntity<byte[]> servir(FotoPerfilRepository fotos, Long idUsuario) {
		FotoPerfil f = fotos.findById(idUsuario).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).cacheControl(CacheControl.noCache().cachePrivate())
				.header("X-Content-Type-Options", "nosniff").body(f.getContenido());
	}

	/** Dirección de la foto con su fecha (para que el navegador la renueve al cambiarla), o null si no hay foto. */
	static String url(FotoPerfilRepository fotos, Long idUsuario, String ruta) {
		return fotos.fechaDe(idUsuario).map(f -> ruta + "?v=" + f.toInstant(ZoneOffset.UTC).toEpochMilli()).orElse(null);
	}

	/** Devuelve la imagen recortada al centro, de LADO x LADO, en JPEG; null si no es una imagen legible. */
	static byte[] reducir(byte[] original) throws IOException {
		try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(original))) {
			Iterator<ImageReader> lectores = ImageIO.getImageReaders(in);
			if (!lectores.hasNext()) {
				return null;
			}
			ImageReader lector = lectores.next();
			try {
				lector.setInput(in);
				if ((long) lector.getWidth(0) * lector.getHeight(0) > MAX_PIXELES) {
					return null;
				}
				BufferedImage img = lector.read(0);
				int lado = Math.min(img.getWidth(), img.getHeight());
				BufferedImage recorte = img.getSubimage((img.getWidth() - lado) / 2, (img.getHeight() - lado) / 2, lado, lado);
				BufferedImage salida = new BufferedImage(LADO, LADO, BufferedImage.TYPE_INT_RGB);
				Graphics2D g = salida.createGraphics();
				try {
					g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
					g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
					g.setColor(Color.WHITE);
					g.fillRect(0, 0, LADO, LADO);
					g.drawImage(recorte, 0, 0, LADO, LADO, null);
				} finally {
					g.dispose();
				}
				return aJpeg(salida);
			} finally {
				lector.dispose();
			}
		}
	}

	private static byte[] aJpeg(BufferedImage img) throws IOException {
		ImageWriter escritor = ImageIO.getImageWritersByFormatName("jpeg").next();
		ImageWriteParam param = escritor.getDefaultWriteParam();
		param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
		param.setCompressionQuality(0.85f);
		ByteArrayOutputStream salida = new ByteArrayOutputStream();
		try (var out = ImageIO.createImageOutputStream(salida)) {
			escritor.setOutput(out);
			escritor.write(null, new IIOImage(img, null, null), param);
		} finally {
			escritor.dispose();
		}
		return salida.toByteArray();
	}
}
