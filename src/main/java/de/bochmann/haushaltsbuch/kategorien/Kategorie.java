package de.bochmann.haushaltsbuch.kategorien;

import de.bochmann.haushaltsbuch.shared.fachdaten.FachEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import org.jspecify.annotations.Nullable;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Eine Kategorie im Katalog eines Haushalts. Standardkategorien haben einen {@code schluessel}, den die SPA übersetzt,
 * eigene einen {@code name}; sonst verhalten sich beide gleich. Die Standardkategorien eines neuen Haushalts legt
 * {@link KatalogAnlage} per JDBC an, eigene und jede Änderung laufen über {@link #setzen} mit den
 * {@link Kategorieregeln}. Was die Datenbank braucht (Name frei, Verwendung nicht gebraucht), prüft
 * {@link KategorieService}; die Datenbank sichert die Regeln der Tabelle zusätzlich.
 */
@Entity
@Table(name = "kategorie")
class Kategorie extends FachEntity {

	static final int NAME_LAENGE = 100;

	static final String SCHLUESSEL_PASST_NICHT = "SchluesselPasstNicht";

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

	@Column(name = "name", length = NAME_LAENGE)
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

	/** Eine eigene Kategorie; {@code felder} ohne Schlüssel. */
	Kategorie(Kategoriefelder felder) {
		setzen(felder);
	}

	/**
	 * Übernimmt alle Angaben und prüft sie sofort. Ein Schlüssel darf nur bleiben, wie er ist: Neue Standardkategorien
	 * gibt es nicht, und ein eigener Name ersetzt den Schlüssel endgültig (KT-2).
	 *
	 * @throws UngueltigeEingabeException mit {@value #SCHLUESSEL_PASST_NICHT} an {@code schluessel}, wenn er nicht
	 *         der gespeicherte ist, und allen Verstößen gegen die {@link Kategorieregeln}
	 */
	void setzen(Kategoriefelder felder) {
		List<Verstoss> verstoesse = new ArrayList<>();
		if (felder.schluessel() != null && felder.schluessel() != schluessel) {
			verstoesse.add(new Verstoss("schluessel", SCHLUESSEL_PASST_NICHT));
		}
		this.schluessel = felder.schluessel();
		this.name = felder.name();
		this.art = felder.art();
		this.fuerBuchungen = felder.fuerBuchungen();
		this.fuerVertraege = felder.fuerVertraege();
		this.farbe = felder.farbe();
		this.ausgeblendet = felder.ausgeblendet();
		verstoesse.addAll(regelverstoesse());
		if (!verstoesse.isEmpty()) {
			// Nur Felder und Codes, keine Werte: Die Meldung landet womöglich im Log.
			throw new UngueltigeEingabeException(verstoesse, "Category %s violates its rules: %s".formatted(getId(),
					verstoesse.stream().map(verstoss -> verstoss.feld() + " " + verstoss.code()).toList()));
		}
	}

	@Override
	protected List<Verstoss> regelverstoesse() {
		return Kategorieregeln.pruefe(schluessel, name, art, fuerBuchungen, fuerVertraege);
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
