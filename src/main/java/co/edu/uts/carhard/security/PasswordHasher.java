package co.edu.uts.carhard.security;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Hash de claves con PBKDF2 (libreria estandar de Java, sin dependencias nuevas).
 * Formato almacenado: pbkdf2$iteraciones$salBase64$hashBase64
 */
public final class PasswordHasher {

	private static final String ALGORITMO = "PBKDF2WithHmacSHA256";
	private static final int ITERACIONES = 120_000;
	private static final int BYTES_SAL = 16;
	private static final int BITS_HASH = 256;
	private static final String ALFABETO = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
	private static final SecureRandom RANDOM = new SecureRandom();

	private PasswordHasher() {
	}

	public static String hash(String plano) {
		byte[] sal = new byte[BYTES_SAL];
		RANDOM.nextBytes(sal);
		byte[] hash = derivar(plano, sal, ITERACIONES);
		return "pbkdf2$" + ITERACIONES + "$" + Base64.getEncoder().encodeToString(sal) + "$"
				+ Base64.getEncoder().encodeToString(hash);
	}

	public static boolean matches(String plano, String almacenado) {
		if (plano == null || almacenado == null) {
			return false;
		}
		String[] partes = almacenado.split("\\$");
		if (partes.length != 4 || !partes[0].equals("pbkdf2")) {
			return false;
		}
		try {
			int iteraciones = Integer.parseInt(partes[1]);
			byte[] sal = Base64.getDecoder().decode(partes[2]);
			byte[] esperado = Base64.getDecoder().decode(partes[3]);
			byte[] calculado = derivar(plano, sal, iteraciones);
			return MessageDigest.isEqual(esperado, calculado);
		} catch (IllegalArgumentException e) {
			return false;
		}
	}

	/** Clave temporal de 10 caracteres alfanumericos. */
	public static String generarClaveTemporal() {
		StringBuilder sb = new StringBuilder(10);
		for (int i = 0; i < 10; i++) {
			sb.append(ALFABETO.charAt(RANDOM.nextInt(ALFABETO.length())));
		}
		return sb.toString();
	}

	private static byte[] derivar(String plano, byte[] sal, int iteraciones) {
		try {
			PBEKeySpec spec = new PBEKeySpec(plano.toCharArray(), sal, iteraciones, BITS_HASH);
			return SecretKeyFactory.getInstance(ALGORITMO).generateSecret(spec).getEncoded();
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException("No se pudo calcular el hash de la clave", e);
		}
	}
}
