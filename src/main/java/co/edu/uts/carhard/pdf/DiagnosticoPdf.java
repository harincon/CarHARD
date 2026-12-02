package co.edu.uts.carhard.pdf;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.format.DateTimeFormatter;

import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.FontFactory;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;

import co.edu.uts.carhard.controller.DiagnosticoVista;
import co.edu.uts.carhard.model.Cliente;
import co.edu.uts.carhard.model.Cotizacion;
import co.edu.uts.carhard.model.DetalleCotizacion;
import co.edu.uts.carhard.model.Diagnostico;
import co.edu.uts.carhard.model.OrdenTrabajo;
import co.edu.uts.carhard.model.Vehiculo;

/**
 * HU-18: arma con OpenPDF el PDF de un diagnostico (serial, cliente, vehiculo, falla, hallazgos,
 * cotizacion y espacio de firmas). Es una utilidad estatica: no es un bean ni una capa Service.
 */
public final class DiagnosticoPdf {

	private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
	private static final Font TITULO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, Font.NORMAL);
	private static final Font SUBTITULO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13, Font.NORMAL);
	private static final Font SECCION = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, Font.NORMAL);
	private static final Font NORMAL = FontFactory.getFont(FontFactory.HELVETICA, 10, Font.NORMAL);
	private static final Font NEGRITA = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Font.NORMAL);

	private DiagnosticoPdf() {
	}

	/**
	 * @param paraCliente si es true no se incluye la observacion interna del jefe de taller
	 */
	public static byte[] generar(OrdenTrabajo orden, DiagnosticoVista dv, boolean paraCliente) {
		ByteArrayOutputStream salida = new ByteArrayOutputStream();
		Document doc = new Document(PageSize.LETTER, 48, 48, 48, 48);
		try {
			PdfWriter.getInstance(doc, salida);
			doc.open();
			Diagnostico d = dv.diagnostico();

			doc.add(new Paragraph("CarHARD - Taller automotriz", TITULO));
			Paragraph sub = new Paragraph("DIAGNÓSTICO TÉCNICO " + d.getSerial(), SUBTITULO);
			sub.setSpacingBefore(4);
			doc.add(sub);
			doc.add(new Paragraph("Fecha: " + FECHA.format(d.getFecha()) + "   ·   Orden de trabajo: " + orden.getNumeroOrden(), NORMAL));

			Vehiculo v = orden.getVehiculo();
			Cliente c = v.getCliente();
			doc.add(seccion("Datos del cliente"));
			doc.add(datos(new String[][] {
					{ "Nombre", c.getNombres() }, { "Documento", c.getDocumento() }, { "Teléfono", texto(c.getTelefono()) } }));
			doc.add(seccion("Datos del vehículo"));
			doc.add(datos(new String[][] {
					{ "Placa", v.getPlaca() }, { "Marca y modelo", v.getMarca() + " " + v.getModelo() },
					{ "Año", String.valueOf(v.getAnio()) }, { "Color", texto(v.getColor()) },
					{ "Kilometraje", String.valueOf(v.getKilometraje()) } }));

			doc.add(seccion("Falla reportada"));
			doc.add(new Paragraph(orden.getMotivoIngreso(), NORMAL));
			doc.add(seccion("Hallazgos del diagnóstico"));
			doc.add(new Paragraph(d.getHallazgos(), NORMAL));
			if (!paraCliente && d.getObservacionJefe() != null && !d.getObservacionJefe().isBlank()) {
				doc.add(seccion("Observación del jefe de taller"));
				doc.add(new Paragraph(d.getObservacionJefe(), NORMAL));
			}

			if (dv.cotizacion() != null) {
				doc.add(seccion("Cotización"));
				doc.add(tablaCotizacion(dv));
			}
			doc.add(firmas());
		} catch (DocumentException e) {
			throw new IllegalStateException("No se pudo generar el PDF del diagnóstico", e);
		} finally {
			doc.close();
		}
		return salida.toByteArray();
	}

	private static Paragraph seccion(String titulo) {
		Paragraph p = new Paragraph(titulo, SECCION);
		p.setSpacingBefore(12);
		p.setSpacingAfter(4);
		return p;
	}

	private static PdfPTable datos(String[][] filas) throws DocumentException {
		PdfPTable t = new PdfPTable(2);
		t.setWidthPercentage(100);
		t.setWidths(new float[] { 28, 72 });
		for (String[] f : filas) {
			t.addCell(celda(f[0], NEGRITA, Rectangle.NO_BORDER, Element.ALIGN_LEFT));
			t.addCell(celda(f[1], NORMAL, Rectangle.NO_BORDER, Element.ALIGN_LEFT));
		}
		return t;
	}

	private static PdfPTable tablaCotizacion(DiagnosticoVista dv) throws DocumentException {
		PdfPTable t = new PdfPTable(5);
		t.setWidthPercentage(100);
		t.setWidths(new float[] { 16, 40, 10, 17, 17 });
		for (String h : new String[] { "Tipo", "Descripción", "Cant.", "Valor unitario", "Total" }) {
			t.addCell(celda(h, NEGRITA, Rectangle.BOX, Element.ALIGN_LEFT));
		}
		for (DetalleCotizacion l : dv.detalles()) {
			t.addCell(celda(etiquetaTipo(l), NORMAL, Rectangle.BOX, Element.ALIGN_LEFT));
			t.addCell(celda(l.getDescripcion(), NORMAL, Rectangle.BOX, Element.ALIGN_LEFT));
			t.addCell(celda(String.valueOf(l.getCantidad()), NORMAL, Rectangle.BOX, Element.ALIGN_RIGHT));
			t.addCell(celda(dinero(l.getValorUnitario()), NORMAL, Rectangle.BOX, Element.ALIGN_RIGHT));
			t.addCell(celda(dinero(l.totalLinea()), NORMAL, Rectangle.BOX, Element.ALIGN_RIGHT));
		}
		Cotizacion c = dv.cotizacion();
		totalizar(t, "Subtotal", dinero(c.getSubtotal()), NORMAL);
		totalizar(t, "IVA (" + c.getPorcentajeIva().stripTrailingZeros().toPlainString() + " %)", dinero(c.getTotal().subtract(c.getSubtotal())), NORMAL);
		totalizar(t, "Total", dinero(c.getTotal()), NEGRITA);
		return t;
	}

	private static void totalizar(PdfPTable t, String etiqueta, String valor, Font fuente) {
		PdfPCell vacio = celda("", fuente, Rectangle.NO_BORDER, Element.ALIGN_RIGHT);
		vacio.setColspan(3);
		t.addCell(vacio);
		t.addCell(celda(etiqueta, fuente, Rectangle.BOX, Element.ALIGN_RIGHT));
		t.addCell(celda(valor, fuente, Rectangle.BOX, Element.ALIGN_RIGHT));
	}

	/** Tres espacios para firmar: mecanico, jefe de taller y cliente. */
	private static PdfPTable firmas() throws DocumentException {
		PdfPTable t = new PdfPTable(5);
		t.setWidthPercentage(100);
		t.setWidths(new float[] { 30, 5, 30, 5, 30 });
		t.setSpacingBefore(70);
		String[] titulos = { "Firma del mecánico", "", "Firma del jefe de taller", "", "Firma del cliente" };
		for (String titulo : titulos) {
			if (titulo.isEmpty()) {
				t.addCell(celda("", NORMAL, Rectangle.NO_BORDER, Element.ALIGN_CENTER));
			} else {
				t.addCell(celda(titulo, NORMAL, Rectangle.TOP, Element.ALIGN_CENTER));
			}
		}
		return t;
	}

	private static PdfPCell celda(String texto, Font fuente, int borde, int alineacion) {
		PdfPCell c = new PdfPCell(new Phrase(texto, fuente));
		c.setBorder(borde);
		c.setHorizontalAlignment(alineacion);
		c.setPadding(4);
		return c;
	}

	private static String etiquetaTipo(DetalleCotizacion l) {
		return switch (l.getTipo()) {
			case REPUESTO -> "Repuesto";
			case SERVICIO -> "Servicio";
			case MANO_OBRA -> "Mano de obra";
		};
	}

	/** Pesos colombianos con punto como separador de miles, por ejemplo $214.200. */
	static String dinero(BigDecimal valor) {
		DecimalFormatSymbols simbolos = new DecimalFormatSymbols();
		simbolos.setGroupingSeparator('.');
		simbolos.setDecimalSeparator(',');
		return "$" + new DecimalFormat("#,##0", simbolos).format(valor);
	}

	private static String texto(String valor) {
		return valor == null || valor.isBlank() ? "-" : valor;
	}
}
