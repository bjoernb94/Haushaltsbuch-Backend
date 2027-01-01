package de.bochmann.haushaltsbuch.kategorien;

import de.bochmann.haushaltsbuch.shared.fehler.KonfliktException;
import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import de.bochmann.haushaltsbuch.shared.fehler.WirdVerwendetException;
import org.hibernate.exception.ConstraintViolationException;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Kategorien des Katalogs anlegen, ändern, auch ausblenden, und löschen (KT-2 bis KT-9); alle Mitglieder dürfen das
 * (HK-1). Die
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

	static final String UNBEKANNT = "Unbekannt";

	static final String ERSATZ_PASST_NICHT = "ErsatzPasstNicht";

	private static final String NAME_EINDEUTIG = "kategorie_name_eindeutig";

	private final KategorieRepository repository;

	private final Kategorien kategorien;

	private final ApplicationEventPublisher ereignisse;

	private final TransactionTemplate transaktion;

	KategorieService(KategorieRepository repository, Kategorien kategorien, ApplicationEventPublisher ereignisse,
			PlatformTransactionManager transaktionen) {
		this.repository = repository;
		this.kategorien = kategorien;
		this.ereignisse = ereignisse;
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
	 * Löscht endgültig, auch die letzte Kategorie. Eine unbenutzte geht ohne Ersatz (KT-8); eine benutzte braucht
	 * {@code ersatzId}, und alle Module stellen in derselben Transaktion auf den Ersatz um ({@link KategorieErsetzt}),
	 * auch was der Nutzer nicht sieht (KT-9, HK-5). Ein mitgeschickter Ersatz wird immer geprüft, auch wenn die
	 * Kategorie inzwischen unbenutzt ist.
	 * <p>
	 * Die Kategorie ist exklusiv gesperrt ({@link KategorieRepository#findZumAendern}): Wer sie gleichzeitig zuordnet,
	 * wartet und findet sie danach nicht mehr; umgekehrt zählt das Löschen erst die gespeicherten Zuordnungen. Der
	 * Ersatz ist gemeinsam gesperrt ({@link KategorieRepository#findGesperrt}), damit ihn niemand gleichzeitig löscht
	 * oder ihm die Verwendung nimmt. Gesperrt wird in der Reihenfolge der IDs: Ersetzen zwei gleichzeitig X durch Y und
	 * Y durch X, wartet der zweite, statt in einen Deadlock zu laufen, und findet seinen Ersatz danach nicht mehr.
	 *
	 * @param ersatzId die Kategorie, die an die Stelle der gelöschten tritt; {@code null} ohne Ersatz
	 * @throws NichtGefundenException wenn die Kategorie unbekannt ist oder einem anderen Haushalt gehört
	 * @throws KonfliktException wenn {@code version} veraltet ist
	 * @throws WirdVerwendetException wenn die Kategorie benutzt ist und {@code ersatzId} fehlt
	 * @throws UngueltigeEingabeException an {@code ersatzId}: {@value #UNBEKANNT}, wenn der Ersatz unbekannt ist,
	 *         einem anderen Haushalt gehört oder ausgeblendet ist; {@value #ERSATZ_PASST_NICHT}, wenn er die Kategorie
	 *         selbst ist, eine andere Art hat oder eine gebrauchte Verwendung fehlt
	 */
	void loeschen(UUID id, long version, @Nullable UUID ersatzId, UUID nutzerId) {
		transaktion.executeWithoutResult(status -> {
			Optional<Kategorie> gefunden;
			Optional<Kategorie> ersatz;
			if (ersatzId == null || ersatzId.equals(id)) {
				gefunden = repository.findZumAendern(id);
				ersatz = gefunden;
			}
			else if (id.compareTo(ersatzId) < 0) {
				gefunden = repository.findZumAendern(id);
				ersatz = repository.findGesperrt(ersatzId);
			}
			else {
				ersatz = repository.findGesperrt(ersatzId);
				gefunden = repository.findZumAendern(id);
			}
			Kategorie kategorie = gefunden
					.orElseThrow(() -> new NichtGefundenException("Category %s not found.".formatted(id)));
			kategorie.versionPruefen(version);
			var nutzung = kategorien.nutzung(nutzerId).getOrDefault(id, Kategorienutzung.Nutzung.KEINE);
			if (ersatzId == null) {
				if (nutzung.benutzt()) {
					throw new WirdVerwendetException("Category %s is in use and needs a replacement.".formatted(id));
				}
			}
			else {
				ersatzPruefen(kategorie, ersatz, nutzung);
				ereignisse.publishEvent(new KategorieErsetzt(id, ersatzId));
			}
			repository.delete(kategorie);
		});
	}

	/**
	 * @param gesperrt die gesperrte Ersatzkategorie; leer, wenn sie unbekannt ist oder einem anderen Haushalt gehört
	 */
	private static void ersatzPruefen(Kategorie kategorie, Optional<Kategorie> gesperrt,
			Kategorienutzung.Nutzung nutzung) {
		Kategorie ersatz = gesperrt.orElse(null);
		if (ersatz != kategorie && (ersatz == null || ersatz.isAusgeblendet())) {
			throw new UngueltigeEingabeException("ersatzId", UNBEKANNT,
					"Replacement for category %s not found or hidden.".formatted(kategorie.getId()));
		}
		if (ersatz == kategorie || ersatz.getArt() != kategorie.getArt()
				|| (nutzung.fuerVertraegeGebraucht() && !ersatz.isFuerVertraege())
				|| (nutzung.fuerBuchungenGebraucht() && !ersatz.isFuerBuchungen())) {
			throw new UngueltigeEingabeException("ersatzId", ERSATZ_PASST_NICHT,
					"Category %s does not fit as replacement for category %s.".formatted(ersatz.getId(),
							kategorie.getId()));
		}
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
