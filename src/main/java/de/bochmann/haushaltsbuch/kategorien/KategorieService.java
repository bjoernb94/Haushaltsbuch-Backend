package de.bochmann.haushaltsbuch.kategorien;

import de.bochmann.haushaltsbuch.shared.fehler.KonfliktException;
import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Kategorien des Katalogs anlegen und ändern, auch ausblenden (KT-2 bis KT-7); alle Mitglieder dürfen das (HK-1). Die
 * Trennung der Haushalte übernimmt {@code FachEntity}. Lesen: {@link Kategorien}.
 * <p>
 * Die Methoden tragen kein {@code @Transactional}, sondern öffnen die Transaktion selbst: Legen zwei gleichzeitig
 * denselben Namen an, verletzt der zweite {@code kategorie_name_eindeutig} erst beim Schreiben, und das wird hier
 * außerhalb der Transaktion zum Feldfehler statt zu 409 {@code KONFLIKT}.
 */
@Service
class KategorieService {

	/** Höchstzahl der Kategorien eines Haushalts, ausgeblendete eingeschlossen. */
	static final int HOECHSTENS = 100;

	static final String NAME_VERGEBEN = "NameVergeben";

	static final String VERWENDUNG_GEBRAUCHT = "VerwendungGebraucht";

	private static final String NAME_EINDEUTIG = "kategorie_name_eindeutig";

	private final KategorieRepository repository;

	private final Kategorien kategorien;

	private final TransactionTemplate transaktion;

	KategorieService(KategorieRepository repository, Kategorien kategorien,
			PlatformTransactionManager transaktionen) {
		this.repository = repository;
		this.kategorien = kategorien;
		this.transaktion = new TransactionTemplate(transaktionen);
	}

	/**
	 * Legt eine eigene Kategorie an, nicht ausgeblendet.
	 *
	 * @throws ZuVieleKategorienException wenn der Haushalt schon {@value #HOECHSTENS} hat
	 * @throws UngueltigeEingabeException mit {@value #NAME_VERGEBEN} an {@code name}, auch wenn ihn gleichzeitig jemand
	 *         anderes vergibt, und bei Verstößen gegen die {@link Kategorieregeln}
	 */
	KategorieAntwort anlegen(KategorieAnfrage anfrage) {
		return mitEindeutigemNamen(() -> transaktion.execute(status -> {
			if (repository.count() >= HOECHSTENS) {
				throw new ZuVieleKategorienException();
			}
			List<Verstoss> verstoesse = new ArrayList<>();
			if (repository.nameVergeben(anfrage.name())) {
				verstoesse.add(new Verstoss("name", NAME_VERGEBEN));
			}
			var kategorie = mitVerstoessen(verstoesse, () -> new Kategorie(Kategoriefelder.aus(anfrage)));
			repository.saveAndFlush(kategorie);
			return KategorieAntwort.aus(kategorie, Kategorienutzung.Nutzung.KEINE);
		}));
	}

	/**
	 * Ersetzt alle Angaben. Eine Verwendung lässt sich nicht abwählen, solange Buchungen, Regeln oder Verträge sie
	 * brauchen, auch solche, die der Nutzer nicht sieht (KT-5). Die Art ändert sich ohne Rückfrage; die stellt die SPA
	 * mit {@code nutzung} (KT-4), ebenso den Hinweis auf Regeln beim Ausblenden (KT-7).
	 *
	 * @throws NichtGefundenException wenn die Kategorie unbekannt ist oder einem anderen Haushalt gehört
	 * @throws KonfliktException wenn {@code version} veraltet ist
	 * @throws UngueltigeEingabeException wie beim Anlegen, dazu {@value #VERWENDUNG_GEBRAUCHT} an
	 *         {@code fuerBuchungen} oder {@code fuerVertraege} und {@code SchluesselPasstNicht} (siehe
	 *         {@link Kategorie#setzen})
	 */
	KategorieAntwort aendern(UUID id, KategorieAenderung aenderung, UUID nutzerId) {
		return mitEindeutigemNamen(() -> transaktion.execute(status -> {
			Kategorie kategorie = repository.findZumAendern(id)
					.orElseThrow(() -> new NichtGefundenException("Category %s not found.".formatted(id)));
			kategorie.versionPruefen(aenderung.version());
			var nutzung = kategorien.nutzung(nutzerId).getOrDefault(id, Kategorienutzung.Nutzung.KEINE);
			// Vor dem Ändern abfragen: Danach schriebe Hibernate den neuen Namen vor der Abfrage.
			List<Verstoss> verstoesse = new ArrayList<>();
			if (aenderung.name() != null && repository.nameVergebenAusser(aenderung.name(), id)) {
				verstoesse.add(new Verstoss("name", NAME_VERGEBEN));
			}
			if (!aenderung.fuerBuchungen() && nutzung.fuerBuchungenGebraucht()) {
				verstoesse.add(new Verstoss("fuerBuchungen", VERWENDUNG_GEBRAUCHT));
			}
			if (!aenderung.fuerVertraege() && nutzung.fuerVertraegeGebraucht()) {
				verstoesse.add(new Verstoss("fuerVertraege", VERWENDUNG_GEBRAUCHT));
			}
			mitVerstoessen(verstoesse, () -> {
				kategorie.setzen(Kategoriefelder.aus(aenderung));
				return kategorie;
			});
			// Hibernate erhöht die Version erst beim Schreiben; die Antwort braucht schon die neue.
			repository.flush();
			return KategorieAntwort.aus(kategorie, nutzung);
		}));
	}

	/**
	 * Führt {@code setzen} aus und meldet dessen Verstöße zusammen mit denen, die der Service schon gefunden hat.
	 */
	private static Kategorie mitVerstoessen(List<Verstoss> vorher, Supplier<Kategorie> setzen) {
		Kategorie kategorie;
		try {
			kategorie = setzen.get();
		}
		catch (UngueltigeEingabeException e) {
			if (vorher.isEmpty()) {
				throw e;
			}
			throw new UngueltigeEingabeException(Stream.concat(vorher.stream(), e.getVerstoesse().stream()).toList(),
					e.getMessage());
		}
		if (!vorher.isEmpty()) {
			throw new UngueltigeEingabeException(vorher, "Category violates its rules: %s".formatted(
					vorher.stream().map(verstoss -> verstoss.feld() + " " + verstoss.code()).toList()));
		}
		return kategorie;
	}

	/**
	 * Macht aus dem verletzten {@value #NAME_EINDEUTIG} den Feldfehler {@value #NAME_VERGEBEN}: Zwei haben
	 * gleichzeitig denselben Namen vergeben, die Prüfung vorher sah den anderen noch nicht.
	 */
	private static KategorieAntwort mitEindeutigemNamen(Supplier<KategorieAntwort> speichern) {
		try {
			return Objects.requireNonNull(speichern.get());
		}
		catch (DataIntegrityViolationException e) {
			for (Throwable ursache = e; ursache != null; ursache = ursache.getCause()) {
				if (ursache instanceof ConstraintViolationException regel
						&& NAME_EINDEUTIG.equals(regel.getConstraintName())) {
					throw new UngueltigeEingabeException("name", NAME_VERGEBEN,
							"Category name was taken in the meantime.");
				}
			}
			throw e;
		}
	}

}
