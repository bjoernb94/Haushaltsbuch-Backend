package de.bochmann.haushaltsbuch.kategorien;

import de.bochmann.haushaltsbuch.shared.fachdaten.FachEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

import java.text.Collator;
import java.util.Comparator;
import java.util.Locale;
import java.util.UUID;

/**
 * Eine Kategorie im Katalog eines Haushalts. Standardkategorien haben einen {@code schluessel}, den die SPA übersetzt,
 * eigene einen {@code name}; sonst verhalten sich beide gleich. Angelegt werden bisher nur die Standardkategorien, per
 * JDBC ({@link KatalogAnlage}); Anlegen und Ändern über die Entity mit ihren Aggregatregeln kommen mit #34. Die Regeln
 * der Tabelle (genau eins von Schlüssel und Name, mindestens eine Verwendung, Verträge nur bei Ausgaben, Name und
 * Schlüssel je Haushalt eindeutig) sichert schon die Datenbank.
 */
@Entity
@Table(name = "kategorie")
class Kategorie extends FachEntity {

	/** Ohne Groß-/Kleinschreibung und Akzente; {@code compare} ist synchronisiert. */
	private static final Collator NAME = Collator.getInstance(Locale.GERMAN);

	static {
		NAME.setStrength(Collator.PRIMARY);
	}

	/**
	 * Reihenfolge im Katalog: nach Art, darin die Standardkategorien in der Reihenfolge ihrer Schlüssel, dann die
	 * eigenen nach Namen, zuletzt nach ID (fest bei gleichen Namen).
	 */
	static final Comparator<Kategorie> REIHENFOLGE = Comparator.comparing(Kategorie::getArt)
			.thenComparing(Kategorie::getSchluessel, Comparator.nullsLast(Comparator.naturalOrder()))
			.thenComparing(Kategorie::getName, Comparator.nullsFirst(NAME::compare))
			.thenComparing(Kategorie::getId);

	@Column(name = "schluessel", length = 40)
	@Enumerated(EnumType.STRING)
	private KategorieSchluessel schluessel;

	@Column(name = "name", length = 100)
	private String name;

	@Column(name = "art", nullable = false, length = 40)
	@Enumerated(EnumType.STRING)
	private Kategorieart art;

	@Column(name = "fuer_buchungen", nullable = false)
	private boolean fuerBuchungen;

	@Column(name = "fuer_vertraege", nullable = false)
	private boolean fuerVertraege;

	@Column(name = "farbe", nullable = false, length = 40)
	@Enumerated(EnumType.STRING)
	private Kategoriefarbe farbe;

	@Column(name = "ausgeblendet", nullable = false)
	private boolean ausgeblendet;

	/** Vorbereitet für Unterkategorien, noch ungenutzt. */
	@Column(name = "oberkategorie_id")
	private UUID oberkategorieId;

	protected Kategorie() {
	}

	@Nullable
	KategorieSchluessel getSchluessel() {
		return schluessel;
	}

	@Nullable
	String getName() {
		return name;
	}

	Kategorieart getArt() {
		return art;
	}

	boolean isFuerBuchungen() {
		return fuerBuchungen;
	}

	boolean isFuerVertraege() {
		return fuerVertraege;
	}

	Kategoriefarbe getFarbe() {
		return farbe;
	}

	boolean isAusgeblendet() {
		return ausgeblendet;
	}

	@Nullable
	UUID getOberkategorieId() {
		return oberkategorieId;
	}

}
