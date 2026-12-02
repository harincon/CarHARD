package co.edu.uts.carhard.controller;

import java.beans.PropertyEditorSupport;
import java.io.IOException;
import java.util.regex.Pattern;

import org.springframework.beans.InvalidPropertyException;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import jakarta.servlet.http.HttpServletResponse;

/**
 * Manejo común de entradas inválidas:
 * <ul>
 * <li>un id en la URL que no es numérico se trata como "no encontrado" (404);</li>
 * <li>un índice de lista manipulado (por ejemplo {@code lineas[300]}) responde 400 y no 500;</li>
 * <li>todo texto recibido se limpia antes de validarlo (ver {@link #limpiar(String)}).</li>
 * </ul>
 */
@ControllerAdvice
public class ManejadorErrores {

	/** Caracteres de control salvo tabulación y saltos de línea (incluye NUL, que PostgreSQL rechaza). */
	private static final Pattern CONTROL = Pattern.compile("[\\p{Cc}&&[^\\t\\n\\r]]");
	/** Caracteres de formato invisibles: ancho cero, marcas de dirección, unión de palabras, etc. */
	private static final Pattern INVISIBLES = Pattern.compile("\\p{Cf}");
	/** Espacios no ASCII (espacio duro, ideográfico...) que se tratan como un espacio normal. */
	private static final Pattern ESPACIOS = Pattern.compile("[\\p{Zs}\\u2028\\u2029]");

	/**
	 * Quita los caracteres de control y los invisibles y vuelve espacio normal a los espacios especiales, para
	 * que un texto "en blanco" lo sea de verdad y que nada que PostgreSQL no admita llegue a la base.
	 */
	static String limpiar(String texto) {
		String t = CONTROL.matcher(texto).replaceAll("");
		t = INVISIBLES.matcher(t).replaceAll("");
		return ESPACIOS.matcher(t).replaceAll(" ");
	}

	@InitBinder
	public void limpiarTextos(WebDataBinder binder) {
		binder.registerCustomEditor(String.class, new PropertyEditorSupport() {
			@Override
			public void setAsText(String texto) {
				setValue(texto == null ? null : limpiar(texto));
			}

			@Override
			public String getAsText() {
				Object valor = getValue();
				return valor == null ? "" : valor.toString();
			}
		});
	}

	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	public void idInvalido(HttpServletResponse response) throws IOException {
		response.sendError(HttpServletResponse.SC_NOT_FOUND);
	}

	@ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
	public void archivoMuyGrande(HttpServletResponse response) throws IOException {
		response.sendError(HttpServletResponse.SC_BAD_REQUEST);
	}

	@ExceptionHandler(InvalidPropertyException.class)
	public void propiedadInvalida(HttpServletResponse response) throws IOException {
		response.sendError(HttpServletResponse.SC_BAD_REQUEST);
	}
}
