package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Ausgleich;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszug;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszugszeitraum;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Herleitung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontobuchung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontoberechnung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontowerte;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontostandantwort;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Was ein Import am Konto ändern würde (Spec „Import prüfen“), ohne Spring und Datenbank; geändert wird nichts.
 * Gerechnet wird mit der {@link Kontoberechnung}: einmal mit dem Konto, wie es ist, einmal mit den gelesenen Dateien
 * dazu. Bis zu den Dubletten (#324) gilt eine einfache Regel: Eine Buchung zählt nicht neu, wenn ihr Tag schon in
 * einem Auszug des Kontos liegt oder in einer Datei, die früher beginnt; sie gilt dann als schon vorhanden.
 * <ul>
 *   <li><b>Kontostand-Frage</b> (KS-3): wenn keine Datei einen Saldo hat und keiner bekannt ist. Gefragt wird nach dem
 *   Kontostand am Tag der letzten gelesenen Buchung; er wird zum eingegebenen Endsaldo der neuesten Datei.</li>
 *   <li><b>Kontostand-Vergleich</b> (KS-13): wenn ein Saldo bekannt ist und die neueste Datei keinen hat und nach ihm
 *   endet. Verglichen wird mit dem Stand laut Auszügen an ihrem letzten Tag. Pflicht ist die Antwort nur, wenn
 *   danach ein Zeitraum fehlt (KS-14). {@code JA} macht den berechneten Betrag zum eingegebenen Endsaldo, {@code NEIN}
 *   mit Betrag diesen; die Voreinstellung allein zählt nicht.</li>
 *   <li><b>Automatisch ergänzt:</b> ein Anfangsbestand, der neu ist oder sich ändert, mit dem bisherigen, und jeder
 *   neue Ausgleich.</li>
 *   <li><b>Ausgelassene Dateien</b> (PR-2): Den fehlenden Zeitraum bekommt eine nur, wenn genau eine Datei ausgelassen
 *   ist und genau ein Zeitraum neu fehlt; sonst ist nicht zu erkennen, welcher zu welcher Datei gehört.</li>
 *   <li><b>Gelesene Dateien nach Jahren:</b> nach dem letzten Tag einer Datei, ausgelassene nach ihrem fehlenden
 *   Zeitraum, neuestes Jahr zuerst; Dateien ohne Tag zuletzt.</li>
 * </ul>
 */
final class Vorschauberechnung {

	private Vorschauberechnung() {
	}

	/**
	 * @param buchungen alle gespeicherten Buchungen des Kontos
	 * @param auszuege die Auszüge des Kontos aus übernommenen Importen
	 * @param bekannterKontostand der gespeicherte, wenn es einen gibt
	 * @param dateien alle Dateien des Imports in der Reihenfolge des Hochladens
	 * @param antwort gespeicherte Antwort auf den Kontostand-Vergleich
	 * @param betrag gespeicherter eingegebener Kontostand
	 */
	static Vorschau berechnen(List<Kontobuchung> buchungen, List<Auszug> auszuege,
			@Nullable KontostandAm bekannterKontostand, List<Vorschaudatei> dateien,
			@Nullable Kontostandantwort antwort, @Nullable BigDecimal betrag) {
		Kontowerte vorher = Kontoberechnung.werte(buchungen, auszuege, bekannterKontostand);
		List<Integer> mitZeitraum = IntStream.range(0, dateien.size()).boxed()
				.filter(stelle -> dateien.get(stelle).zeitraum().isPresent())
				.sorted(Comparator.comparing((Integer stelle) -> zeitraum(dateien, stelle).von())
						.thenComparing(stelle -> zeitraum(dateien, stelle).bis())
						.thenComparing(Comparator.naturalOrder()))
				.toList();

		List<Auszugszeitraum> abgedeckt = new ArrayList<>(auszuege.stream().map(Auszug::zeitraum).toList());
		List<Kontobuchung> neue = new ArrayList<>();
		int schonVorhanden = 0;
		List<Auszug> neueAuszuege = new ArrayList<>();
		for (int stelle : mitZeitraum) {
			Vorschaudatei datei = dateien.get(stelle);
			for (Vorschaudatei.Zeile zeile : datei.zeilen()) {
				if (abgedeckt.stream().anyMatch(zeitraum -> enthaelt(zeitraum, zeile.datum()))) {
					schonVorhanden++;
				}
				else {
					neue.add(new Kontobuchung(zeile.datum(), zeile.betrag(), Buchungsherkunft.IMPORT));
				}
			}
			Auszugszeitraum zeitraum = zeitraum(dateien, stelle);
			abgedeckt.add(zeitraum);
			neueAuszuege.add(new Auszug(datei.name(), zeitraum.von(), zeitraum.bis(), datei.anfangssaldo(),
					datei.endsaldo(), false));
		}
		List<Kontobuchung> alle = Stream.concat(buchungen.stream(), neue.stream()).toList();
		List<Auszug> alleAuszuege = Stream.concat(auszuege.stream(), neueAuszuege.stream()).toList();

		Optional<Integer> neueste = mitZeitraum.stream()
				.max(Comparator.comparing((Integer stelle) -> zeitraum(dateien, stelle).bis())
						.thenComparing(Comparator.naturalOrder()));
		Vorschau.Kontostandfrage frage = null;
		BigDecimal eingegeben = null;
		if (neueste.isPresent() && !neue.isEmpty()) {
			Vorschaudatei datei = dateien.get(neueste.get());
			LocalDate tag = zeitraum(dateien, neueste.get()).bis();
			Optional<LocalDate> letzterSaldo = letzterSaldo(alleAuszuege, bekannterKontostand);
			if (letzterSaldo.isEmpty()) {
				eingegeben = betrag;
				frage = new Vorschau.Kontostandfrage(Kontostandfrageart.FRAGE, tag, null, null, null, true, null,
						betrag, betrag != null);
			}
			else if (datei.anfangssaldo() == null && datei.endsaldo() == null && tag.isAfter(letzterSaldo.get())) {
				Kontowerte ohneAntwort = Kontoberechnung.werte(alle, alleAuszuege, bekannterKontostand);
				BigDecimal berechnet = Objects.requireNonNull(Kontoberechnung.standLautAuszuegen(alle, ohneAntwort,
						tag));
				Optional<Auszugszeitraum> luecke = ohneAntwort.fehlendeZeitraeume().stream()
						.filter(zeitraum -> zeitraum.bis().isAfter(letzterSaldo.get()))
						.reduce((erster, zweiter) -> zweiter);
				if (antwort == Kontostandantwort.JA) {
					eingegeben = berechnet;
				}
				else if (antwort == Kontostandantwort.NEIN) {
					eingegeben = betrag;
				}
				frage = new Vorschau.Kontostandfrage(Kontostandfrageart.VERGLEICH, tag, berechnet,
						luecke.map(Auszugszeitraum::von).orElse(null), luecke.map(Auszugszeitraum::bis).orElse(null),
						luecke.isPresent(), antwort, betrag, eingegeben != null);
			}
		}
		boolean offen = frage != null && frage.art() == Kontostandfrageart.FRAGE && !frage.beantwortet();
		List<Auszug> mitEingabe = alleAuszuege;
		if (eingegeben != null || offen) {
			mitEingabe = mitEingegebenemEndsaldo(alleAuszuege, auszuege.size() + mitZeitraum.indexOf(neueste.get()),
					eingegeben == null ? Geld.NULL : eingegeben);
		}
		Kontowerte nachher = Kontoberechnung.werte(alle, mitEingabe, bekannterKontostand);

		List<Vorschau.Ausgelassen> ausgelassen = ausgelassen(dateien, vorher, nachher);
		return new Vorschau(neue.size(), schonVorhanden,
				mitZeitraum.stream().map(stelle -> zeitraum(dateien, stelle).von()).min(Comparator.naturalOrder())
						.orElse(null),
				neueste.map(stelle -> zeitraum(dateien, stelle).bis()).orElse(null),
				offen ? null : nachher.kontostand(),
				(int) dateien.stream().filter(datei -> datei.ergebnis().gelesen()).count(), dateien.size(), frage,
				ausgelassen, ergaenzt(vorher, nachher, offen), jahre(dateien, ausgelassen));
	}

	private static Auszugszeitraum zeitraum(List<Vorschaudatei> dateien, int stelle) {
		return dateien.get(stelle).zeitraum().orElseThrow();
	}

	private static boolean enthaelt(Auszugszeitraum zeitraum, LocalDate tag) {
		return !tag.isBefore(zeitraum.von()) && !tag.isAfter(zeitraum.bis());
	}

	/** Der Tag des neuesten Saldos, auch eines eingegebenen, oder des bekannten Kontostands. */
	private static Optional<LocalDate> letzterSaldo(List<Auszug> auszuege, @Nullable KontostandAm bekannt) {
		return Stream.concat(Stream.ofNullable(bekannt).map(KontostandAm::datum), auszuege.stream()
						.flatMap(auszug -> Stream.of(
								auszug.anfangssaldo() == null ? null : auszug.von().minusDays(1),
								auszug.endsaldo() == null ? null : auszug.bis())))
				.filter(Objects::nonNull)
				.max(Comparator.naturalOrder());
	}

	private static List<Auszug> mitEingegebenemEndsaldo(List<Auszug> auszuege, int stelle, BigDecimal betrag) {
		List<Auszug> ergebnis = new ArrayList<>(auszuege);
		ergebnis.set(stelle, auszuege.get(stelle).mitEingegebenemEndsaldo(betrag));
		return ergebnis;
	}

	/**
	 * Der Anfangsbestand, wenn er neu ist oder sich ändert, und die neuen Ausgleiche. Solange die Kontostand-Frage
	 * offen ist, steht der Anfangsbestand mit seinem Tag, aber ohne Betrag da.
	 */
	private static List<Vorschau.Ergaenzt> ergaenzt(Kontowerte vorher, Kontowerte nachher, boolean offen) {
		List<Vorschau.Ergaenzt> ergaenzt = new ArrayList<>();
		KontostandAm anfangsbestand = nachher.anfangsbestand();
		if (offen && anfangsbestand != null) {
			ergaenzt.add(new Vorschau.Ergaenzt(Buchungsherkunft.ANFANGSBESTAND, anfangsbestand.datum(), null,
					Herleitung.ausEingegebenemKontostand(null), vorher.anfangsbestand()));
		}
		else if (anfangsbestand != null && !anfangsbestand.equals(vorher.anfangsbestand())) {
			ergaenzt.add(new Vorschau.Ergaenzt(Buchungsherkunft.ANFANGSBESTAND, anfangsbestand.datum(),
					anfangsbestand.betrag(), Objects.requireNonNull(nachher.anfangsbestandHerleitung()),
					vorher.anfangsbestand()));
		}
		if (offen) {
			return ergaenzt;
		}
		List<Ausgleich> bisherige = new ArrayList<>(vorher.ausgleiche());
		for (Ausgleich ausgleich : nachher.ausgleiche()) {
			if (!bisherige.remove(ausgleich)) {
				ergaenzt.add(new Vorschau.Ergaenzt(Buchungsherkunft.AUSGLEICH, ausgleich.datum(), ausgleich.betrag(),
						ausgleich.herleitung(), null));
			}
		}
		return ergaenzt;
	}

	private static List<Vorschau.Ausgelassen> ausgelassen(List<Vorschaudatei> dateien, Kontowerte vorher,
			Kontowerte nachher) {
		List<Integer> stellen = IntStream.range(0, dateien.size()).boxed()
				.filter(stelle -> !dateien.get(stelle).ergebnis().gelesen())
				.toList();
		List<Auszugszeitraum> neuFehlend = nachher.fehlendeZeitraeume().stream()
				.filter(zeitraum -> !vorher.fehlendeZeitraeume().contains(zeitraum))
				.toList();
		Auszugszeitraum fehlt = stellen.size() == 1 && neuFehlend.size() == 1 ? neuFehlend.getFirst() : null;
		return stellen.stream()
				.map(stelle -> new Vorschau.Ausgelassen(stelle, dateien.get(stelle).ergebnis(),
						fehlt == null ? null : fehlt.von(), fehlt == null ? null : fehlt.bis()))
				.toList();
	}

	private static List<Vorschau.Jahr> jahre(List<Vorschaudatei> dateien, List<Vorschau.Ausgelassen> ausgelassen) {
		Map<Integer, Vorschau.Ausgelassen> ausgelasseneJeStelle = new TreeMap<>();
		ausgelassen.forEach(datei -> ausgelasseneJeStelle.put(datei.datei(), datei));
		TreeMap<Integer, List<Vorschau.Jahresdatei>> jeJahr = new TreeMap<>(Comparator.reverseOrder());
		List<Vorschau.Jahresdatei> ohneJahr = new ArrayList<>();
		for (int stelle = 0; stelle < dateien.size(); stelle++) {
			Vorschaudatei datei = dateien.get(stelle);
			Vorschau.Ausgelassen ausgelasseneDatei = ausgelasseneJeStelle.get(stelle);
			LocalDate tag = ausgelasseneDatei == null
					? datei.zeitraum().map(Auszugszeitraum::bis).orElse(null)
					: ausgelasseneDatei.fehltBis();
			var eintrag = new Vorschau.Jahresdatei(stelle, datei.zeilen().size(), datei.ergebnis());
			if (tag == null) {
				ohneJahr.add(eintrag);
			}
			else {
				jeJahr.computeIfAbsent(tag.getYear(), jahr -> new ArrayList<>()).add(eintrag);
			}
		}
		List<Vorschau.Jahr> jahre = new ArrayList<>();
		jeJahr.forEach((jahr, eintraege) -> jahre.add(jahr(jahr, eintraege, dateien)));
		if (!ohneJahr.isEmpty()) {
			jahre.add(jahr(null, ohneJahr, dateien));
		}
		return jahre;
	}

	/** In der Anzahl der Dateien zählen ausgelassene nicht mit. */
	private static Vorschau.Jahr jahr(@Nullable Integer jahr, List<Vorschau.Jahresdatei> eintraege,
			List<Vorschaudatei> dateien) {
		int gelesen = (int) eintraege.stream().filter(eintrag -> dateien.get(eintrag.datei()).ergebnis().gelesen())
				.count();
		int buchungen = eintraege.stream().mapToInt(Vorschau.Jahresdatei::buchungen).sum();
		return new Vorschau.Jahr(jahr, gelesen, buchungen, eintraege);
	}

}
