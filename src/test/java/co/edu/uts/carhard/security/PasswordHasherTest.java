package co.edu.uts.carhard.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PasswordHasherTest {

	@Test
	void hashNoEsLaClavePlana() {
		String h = PasswordHasher.hash("x");
		assertThat(h).isNotEqualTo("x").startsWith("pbkdf2$");
	}

	@Test
	void matchesAceptaLaClaveCorrecta() {
		String h = PasswordHasher.hash("Clave123");
		assertThat(PasswordHasher.matches("Clave123", h)).isTrue();
		assertThat(PasswordHasher.matches("otra", h)).isFalse();
	}

	@Test
	void dosHashDeLaMismaClaveDifieren() {
		assertThat(PasswordHasher.hash("Clave123")).isNotEqualTo(PasswordHasher.hash("Clave123"));
	}

	@Test
	void almacenadoMalformadoDevuelveFalse() {
		assertThat(PasswordHasher.matches("x", "basura")).isFalse();
		assertThat(PasswordHasher.matches("x", null)).isFalse();
		assertThat(PasswordHasher.matches(null, PasswordHasher.hash("x"))).isFalse();
		assertThat(PasswordHasher.matches("x", "pbkdf2$abc$!!$??")).isFalse();
	}

	@Test
	void claveTemporalTiene10AlfanumericosYDifiere() {
		String a = PasswordHasher.generarClaveTemporal();
		String b = PasswordHasher.generarClaveTemporal();
		assertThat(a).matches("[A-Za-z0-9]{10}");
		assertThat(b).matches("[A-Za-z0-9]{10}");
		assertThat(a).isNotEqualTo(b);
	}
}
