package de.bochmann.haushaltsbuch.finanzen.bank;

import org.jspecify.annotations.Nullable;

import java.util.Objects;

/**
 * Bank eines Bankkontos: eine bekannte aus dem Bankkatalog ({@link Banken}) mit {@code schluessel} und Anzeigename oder
 * eine andere, die nur ihr eingegebener Name kennzeichnet. Bedeutung: {@code docs/api/finanzen.md}, Abschnitt
 * „Banken“.
 *
 * @param schluessel Name der Konstante im Bankkatalog, z.&nbsp;B. {@code ING}; {@code null} bei einer anderen Bank
 * @param name Anzeigename aus dem Katalog oder der eingegebene Name
 */
public record Bank(@Nullable String schluessel, String name) {

	public Bank {
		Objects.requireNonNull(name, "name");
	}

	/** Eine Bank, die nicht im Katalog steht. */
	public static Bank andere(String name) {
		return new Bank(null, name);
	}

	/** Ob sie im Bankkatalog steht. */
	public boolean bekannt() {
		return schluessel != null;
	}

}
