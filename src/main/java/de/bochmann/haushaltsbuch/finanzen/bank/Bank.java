package de.bochmann.haushaltsbuch.finanzen.bank;

import org.jspecify.annotations.Nullable;

import java.text.Collator;
import java.util.Comparator;
import java.util.Locale;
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

	/**
	 * Namen von Banken und Konten alphabetisch, ohne Groß-/Kleinschreibung und Akzente, „Ärzte“ also bei A;
	 * {@code compare} des Collators ist synchronisiert.
	 */
	public static final Comparator<String> NAMEN;

	/** Banken nach {@link #NAMEN}. */
	public static final Comparator<Bank> ALPHABETISCH;

	static {
		Collator collator = Collator.getInstance(Locale.GERMAN);
		collator.setStrength(Collator.PRIMARY);
		NAMEN = collator::compare;
		ALPHABETISCH = Comparator.comparing(Bank::name, NAMEN);
	}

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

	/**
	 * Wonach Konten zur selben Bank gehören: bekannte Banken nach Schlüssel, andere nach Name ohne Groß- und
	 * Kleinschreibung.
	 */
	public String gruppe() {
		return bekannt() ? "katalog:" + schluessel : "name:" + name.toLowerCase(Locale.GERMAN);
	}

}
