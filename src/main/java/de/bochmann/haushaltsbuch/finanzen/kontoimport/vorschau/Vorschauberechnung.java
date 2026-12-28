package de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau;

import de.bochmann.haushaltsbuch.finanzen.bank.Dateiformat;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Ausgleich;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszug;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszugszeitraum;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Herleitung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontobuchung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontoberechnung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontowerte;
import de.bochmann.haushaltsbuch.finanzen.buchung.Auszugsbuchung;
import de.bochmann.haushaltsbuch.finanzen.buchung.Bestandsbuchung;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiauswahl;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dublettenauswahl;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontostandantwort;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.NichtGefundenAuswahl;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Was ein Import am Konto ändern würde (Spec „Import prüfen“), ohne Spring und Datenbank; geändert wird nichts.
 * Gerechnet wird mit der {@link Kontoberechnung}: einmal mit dem Konto, wie es ist, einmal so, wie es nach dem Import
 * wäre.
 * <ul>
 *   <li><b>Dubletten</b> (PR-3, PR-4, PR-11) sucht der {@link Dublettenabgleich}; hier zählt die Auswahl. Eine
 *   zusammengeführte Dublette wird keine neue Buchung und zählt unter „schon vorhanden“; ist ihr Gegenstück eine
 *   Buchung von Hand, steht die danach im Auszug, am Tag der Zeile. „Beide behalten“ macht sie zu einer neuen
 *   Buchung. Eine Datei nur aus Dubletten von Buchungen aus Auszügen ist voreingestellt ausgelassen; dann zählen
 *   weder ihre Zeilen noch ihr Zeitraum und Saldo, ihre Zeilen gelten als schon vorhanden. Ausgelassen wird nur eine
 *   solche Datei.</li>
 *   <li><b>Nicht gefundene Buchungen</b> (PR-10, KS-11): Buchungen von Hand, die danach noch in keinem Auszug stehen,
 *   an einem Tag, den ein Auszug abdeckt, alte oder neue. Gelöschte zählen nicht mehr. Steht ihre Dublette auf
 *   „Beide behalten“, fehlt sie hier: Darüber hat der Nutzer schon entschieden.</li>
 *   <li><b>Kontostand laut Auszug</b> (PR-10): am letzten Tag mit Auszug nach dem Import, ohne Buchungen von Hand,
 *   die in keinem Auszug stehen; für den Info-Knopf, wenn er vom Kontostand danach abweicht.</li>
 *   <li><b>Abweichung vom Auszug</b> (PR-10): der Unterschied und wie viele Buchungen von Hand ohne Auszug außer
 *   den nicht gefundenen dazu gehören. <b>Kontostand bleibt:</b> Die Dateien enden vor dem bisherigen Stand, und der
 *   Kontostand ändert sich nicht.</li>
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
public final class Vorschauberechnung {

	private Vorschauberechnung() {
	}

	/**
	 * Die gespeicherten Eingaben, Dateien als Stelle in der Liste der Dateien. Eingaben zu Dateien, Zeilen und
	 * Buchungen, die es nicht gibt oder die keine Auswahl haben, zählen nicht.
	 *
	 * @param kontostandAntwort gespeicherte Antwort auf den Kontostand-Vergleich
	 * @param kontostandBetrag gespeicherter eingegebener Kontostand
	 */
	public record Eingaben(@Nullable Kontostandantwort kontostandAntwort, @Nullable BigDecimal kontostandBetrag,
			List<Dateieingabe> dateien, List<NichtGefundenEingabe> nichtGefunden) {

		static final Eingaben KEINE = new Eingaben(null, null, List.of(), List.of());

		public Eingaben {
			dateien = List.copyOf(dateien);
			nichtGefunden = List.copyOf(nichtGefunden);
		}

	}

	/** @param auswahl {@code null}: die Voreinstellung */
	public record Dateieingabe(int datei, @Nullable Dateiauswahl auswahl, List<Vorschau.Einzeln> einzeln) {

		public Dateieingabe {
			einzeln = List.copyOf(einzeln);
		}

	}

	public record NichtGefundenEingabe(UUID buchung, NichtGefundenAuswahl auswahl) {
	}

	/** Die Vorschau und was die Übernahme danach speichert. */
	public record Berechnung(Vorschau vorschau, Uebernahmeplan plan) {
	}

	/**
	 * @param buchungen alle gespeicherten Buchungen des Kontos, in der Reihenfolge, in der sie angelegt wurden
	 * @param auszuege die Auszüge des Kontos aus übernommenen Importen mit ihren Salden
	 * @param bekannterKontostand der Kontostand vor der ersten Buchung (BE-6), wenn es ihn gibt
	 * @param dateien alle Dateien des Imports in der Reihenfolge des Hochladens
	 */
	static Vorschau berechnen(List<Bestandsbuchung> buchungen, List<Auszug> auszuege,
			@Nullable KontostandAm bekannterKontostand, List<Vorschaudatei> dateien, Eingaben eingaben) {
		return mitPlan(buchungen, auszuege, bekannterKontostand, dateien, eingaben).vorschau();
	}

	/** Wie {@link #berechnen}, mit dem Plan für die Übernahme aus derselben Rechnung. */
	public static Berechnung mitPlan(List<Bestandsbuchung> buchungen, List<Auszug> auszuege,
			@Nullable KontostandAm bekannterKontostand, List<Vorschaudatei> dateien, Eingaben eingaben) {
		Kontowerte vorher = Kontoberechnung.werte(buchungen.stream().map(Bestandsbuchung::kontobuchung).toList(),
				auszuege, bekannterKontostand);
		List<Integer> mitZeitraum = IntStream.range(0, dateien.size()).boxed()
				.filter(stelle -> dateien.get(stelle).zeitraum().isPresent())
				.sorted(Comparator.comparing((Integer stelle) -> zeitraum(dateien, stelle).von())
						.thenComparing(stelle -> zeitraum(dateien, stelle).bis())
						.thenComparing(Comparator.naturalOrder()))
				.toList();
		Dublettenabgleich.Ergebnis abgleich = Dublettenabgleich.abgleichen(buchungen, dateien);
		Map<Integer, Dateieingabe> eingabeJeDatei = new HashMap<>();
		eingaben.dateien().forEach(eingabe -> eingabeJeDatei.put(eingabe.datei(), eingabe));
		Map<Integer, Dateiauswahl> auswahlJeDatei = new HashMap<>();
		for (int stelle : mitZeitraum) {
			Dateieingabe eingabe = eingabeJeDatei.get(stelle);
			auswahlJeDatei.put(stelle, auswahl(nurDubletten(dateien, abgleich, stelle),
					eingabe == null ? null : eingabe.auswahl()));
		}
		List<Integer> einbezogen = mitZeitraum.stream()
				.filter(stelle -> auswahlJeDatei.get(stelle) != Dateiauswahl.AUSLASSEN)
				.toList();

		List<Kontobuchung> neue = new ArrayList<>();
		int schonVorhanden = 0;
		Map<Integer, LocalDate> zusammengefuehrt = new HashMap<>();
		// Buchungen von Hand, deren Dublette „Beide behalten“ ist: Der Nutzer hat über sie schon entschieden.
		Set<Integer> beideBehalten = new HashSet<>();
		List<Vorschaudatei.Zeile> neueZeilen = new ArrayList<>();
		List<List<Integer>> neueInDateien = new ArrayList<>();
		Map<Dublettenabgleich.Stelle, Integer> neueJeStelle = new HashMap<>();
		List<Uebernahmeplan.Zusammenfuehrung> zusammenfuehrungen = new ArrayList<>();
		List<Uebernahmeplan.Zuordnung> zuordnungen = new ArrayList<>();
		for (int stelle : abgleich.rangfolge()) {
			List<Vorschaudatei.Zeile> zeilen = dateien.get(stelle).zeilen();
			if (auswahlJeDatei.get(stelle) == Dateiauswahl.AUSLASSEN) {
				schonVorhanden += zeilen.size();
				continue;
			}
			for (int position = 0; position < zeilen.size(); position++) {
				Vorschaudatei.Zeile zeile = zeilen.get(position);
				Optional<Dublettenabgleich.Dublette> dublette = abgleich.zu(stelle, position);
				if (dublette.isPresent() && einzelauswahl(eingabeJeDatei.get(stelle), auswahlJeDatei.get(stelle),
						position) == Dublettenauswahl.ZUSAMMENFUEHREN) {
					schonVorhanden++;
					Dublettenabgleich.Gegenstueck gegenstueck = dublette.get().gegenstueck();
					Integer buchung = gegenstueck.buchung();
					if (buchung == null) {
						// Das Gegenstück ist eine Zeile einer Datei weiter vorne ohne Treffer, also eine neue Buchung.
						Integer neu = neueJeStelle.get(Objects.requireNonNull(gegenstueck.zeile()));
						Objects.requireNonNull(neu, "A matching line of an earlier file is a new booking.");
						neueInDateien.get(neu).add(stelle);
					}
					else if (buchungen.get(buchung).herkunft() == Buchungsherkunft.VON_HAND
							&& !zusammengefuehrt.containsKey(buchung)) {
						zusammengefuehrt.put(buchung, zeile.datum());
						zusammenfuehrungen.add(new Uebernahmeplan.Zusammenfuehrung(buchungen.get(buchung).id(),
								auszugsbuchung(zeile), stelle));
					}
					else {
						zuordnungen.add(new Uebernahmeplan.Zuordnung(buchungen.get(buchung).id(), stelle));
					}
				}
				else {
					dublette.map(d -> d.gegenstueck().buchung())
							.filter(buchung -> buchungen.get(buchung).herkunft() == Buchungsherkunft.VON_HAND)
							.ifPresent(beideBehalten::add);
					neue.add(new Kontobuchung(zeile.datum(), zeile.betrag(), Buchungsherkunft.IMPORT));
					neueJeStelle.put(new Dublettenabgleich.Stelle(stelle, position), neueZeilen.size());
					neueZeilen.add(zeile);
					neueInDateien.add(new ArrayList<>(List.of(stelle)));
				}
			}
		}
		List<Auszug> neueAuszuege = einbezogen.stream()
				.map(stelle -> {
					Vorschaudatei datei = dateien.get(stelle);
					Auszugszeitraum zeitraum = zeitraum(dateien, stelle);
					return new Auszug(datei.name(), zeitraum.von(), zeitraum.bis(), datei.anfangssaldo(),
							datei.endsaldo(), false, datei.format() == Dateiformat.CSV);
				})
				.toList();
		List<Auszug> alleAuszuege = Stream.concat(auszuege.stream(), neueAuszuege.stream()).toList();

		List<Vorschau.NichtGefunden> nichtGefunden = nichtGefunden(buchungen, zusammengefuehrt, beideBehalten,
				alleAuszuege, eingaben.nichtGefunden());
		Set<UUID> geloescht = nichtGefunden.stream()
				.filter(buchung -> buchung.auswahl() == NichtGefundenAuswahl.LOESCHEN)
				.map(Vorschau.NichtGefunden::buchung)
				.collect(Collectors.toSet());
		List<Kontobuchung> alle = new ArrayList<>();
		for (int stelle = 0; stelle < buchungen.size(); stelle++) {
			Bestandsbuchung buchung = buchungen.get(stelle);
			LocalDate tag = zusammengefuehrt.get(stelle);
			if (tag != null) {
				alle.add(new Kontobuchung(tag, buchung.betrag(), Buchungsherkunft.IMPORT));
			}
			else if (!geloescht.contains(buchung.id())) {
				alle.add(buchung.kontobuchung());
			}
		}
		alle.addAll(neue);

		Optional<Integer> neueste = einbezogen.stream()
				.max(Comparator.comparing((Integer stelle) -> zeitraum(dateien, stelle).bis())
						.thenComparing(Comparator.naturalOrder()));
		Vorschau.Kontostandfrage frage = null;
		BigDecimal eingegeben = null;
		BigDecimal betrag = eingaben.kontostandBetrag();
		Kontostandantwort antwort = eingaben.kontostandAntwort();
		if (neueste.isPresent() && !neue.isEmpty()) {
			Vorschaudatei datei = dateien.get(neueste.get());
			LocalDate tag = zeitraum(dateien, neueste.get()).bis();
			Optional<LocalDate> letzterSaldo = letzterSaldo(alleAuszuege, bekannterKontostand);
			if (letzterSaldo.isEmpty()) {
				eingegeben = betrag;
				frage = new Vorschau.Kontostandfrage(Kontostandfrageart.FRAGE, tag, null, null, null, true, null,
						betrag, betrag != null);
			}
			else if (!datei.mitSaldo() && tag.isAfter(letzterSaldo.get())) {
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
			mitEingabe = mitEingegebenemEndsaldo(alleAuszuege, auszuege.size() + einbezogen.indexOf(neueste.get()),
					eingegeben == null ? Geld.NULL : eingegeben);
		}
		Kontowerte nachher = Kontoberechnung.werte(alle, mitEingabe, bekannterKontostand);

		LocalDate stand = nachher.stand();
		BigDecimal lautAuszug = offen || stand == null ? null
				: Kontoberechnung.standLautAuszuegen(alle, nachher, stand);
		BigDecimal danach = offen ? null : nachher.kontostand();
		LocalDate bis = mitZeitraum.stream().map(stelle -> zeitraum(dateien, stelle).bis())
				.max(Comparator.naturalOrder()).orElse(null);

		List<Vorschau.Ausgelassen> ausgelassen = ausgelassen(dateien, vorher, nachher);
		Uebernahmeplan plan = new Uebernahmeplan(
				IntStream.range(0, neueZeilen.size())
						.mapToObj(neu -> new Uebernahmeplan.NeueBuchung(auszugsbuchung(neueZeilen.get(neu)),
								neueInDateien.get(neu)))
						.toList(),
				zusammenfuehrungen, zuordnungen, geloescht,
				einbezogen.stream()
						.map(stelle -> new Uebernahmeplan.Auszugsdatei(stelle, zeitraum(dateien, stelle),
								dateien.get(stelle).anfangssaldo(), dateien.get(stelle).endsaldo()))
						.toList(),
				eingegeben == null ? null : new Uebernahmeplan.EingegebenerEndsaldo(neueste.orElseThrow(),
						eingegeben),
				mitZeitraum.stream().filter(stelle -> auswahlJeDatei.get(stelle) == Dateiauswahl.AUSLASSEN).toList());
		Vorschau vorschau = new Vorschau(neue.size(), schonVorhanden,
				mitZeitraum.stream().map(stelle -> zeitraum(dateien, stelle).von()).min(Comparator.naturalOrder())
						.orElse(null),
				bis, danach, stand, lautAuszug, abweichung(alle, danach, lautAuszug, nichtGefunden),
				kontostandBleibt(vorher, danach, bis),
				(int) dateien.stream().filter(datei -> datei.ergebnis().gelesen()).count(), dateien.size(), frage,
				ausgelassen, dubletten(buchungen, dateien, abgleich, auswahlJeDatei, eingabeJeDatei), nichtGefunden,
				ergaenzt(vorher, nachher, offen), jahre(dateien, ausgelassen));
		return new Berechnung(vorschau, plan);
	}

	/**
	 * Was der Info-Knopf an „Kontostand danach“ nennt (PR-10): den Unterschied zum Stand laut Auszug und wie viele
	 * Buchungen von Hand dazu gehören, die nicht unter „nicht gefunden“ stehen (nach dem Stand oder an Tagen ohne
	 * Auszug). {@code null} ohne Unterschied.
	 */
	private static Vorschau.@Nullable AbweichungVomAuszug abweichung(List<Kontobuchung> alle,
			@Nullable BigDecimal danach, @Nullable BigDecimal lautAuszug, List<Vorschau.NichtGefunden> nichtGefunden) {
		if (danach == null || lautAuszug == null) {
			return null;
		}
		BigDecimal betrag = Geld.normiert(danach.subtract(lautAuszug));
		if (betrag.signum() == 0) {
			return null;
		}
		long vonHand = alle.stream().filter(buchung -> buchung.herkunft() == Buchungsherkunft.VON_HAND).count();
		long behalten = nichtGefunden.stream()
				.filter(buchung -> buchung.auswahl() == NichtGefundenAuswahl.BEHALTEN)
				.count();
		return new Vorschau.AbweichungVomAuszug(betrag, (int) (vonHand - behalten));
	}

	/**
	 * Der heutige Kontostand bleibt, weil die Dateien vor dem bisherigen Stand enden: Das Konto hatte einen
	 * Kontostand, und nach dem Import ist er derselbe.
	 */
	private static boolean kontostandBleibt(Kontowerte vorher, @Nullable BigDecimal danach, @Nullable LocalDate bis) {
		BigDecimal bisher = vorher.kontostand();
		LocalDate bisherStand = vorher.stand();
		return danach != null && bisher != null && bis != null && bisherStand != null && bis.isBefore(bisherStand)
				&& danach.compareTo(bisher) == 0;
	}

	private static Auszugsbuchung auszugsbuchung(Vorschaudatei.Zeile zeile) {
		return new Auszugsbuchung(zeile.datum(), zeile.betrag(), zeile.name(), zeile.verwendungszweck());
	}

	/**
	 * Die Auswahl einer Datei: voreingestellt „Auslassen“, wenn sie nur aus Dubletten besteht (PR-11), sonst
	 * „Zusammenführen“ (PR-4). „Auslassen“ gilt nur für eine solche Datei.
	 */
	private static Dateiauswahl auswahl(boolean nurDubletten, @Nullable Dateiauswahl gespeichert) {
		if (gespeichert == null) {
			return nurDubletten ? Dateiauswahl.AUSLASSEN : Dateiauswahl.ZUSAMMENFUEHREN;
		}
		return gespeichert == Dateiauswahl.AUSLASSEN && !nurDubletten ? Dateiauswahl.ZUSAMMENFUEHREN : gespeichert;
	}

	/**
	 * Ob alle Buchungen der Datei schon in einem Auszug stehen, im Konto oder in einer anderen Datei (PR-11). Treffer
	 * mit Buchungen von Hand zählen nicht: Erst die Datei bringt sie in einen Auszug.
	 */
	private static boolean nurDubletten(List<Vorschaudatei> dateien, Dublettenabgleich.Ergebnis abgleich,
			int stelle) {
		int zeilen = dateien.get(stelle).zeilen().size();
		return zeilen > 0 && IntStream.range(0, zeilen).allMatch(position -> abgleich.zu(stelle, position)
				.filter(dublette -> dublette.treffer() != Treffer.UNSICHER_VON_HAND)
				.isPresent());
	}

	/** Die einzeln gewählte Auswahl einer Dublette, sonst die ihrer Datei. */
	private static Dublettenauswahl einzelauswahl(@Nullable Dateieingabe eingabe, Dateiauswahl dateiauswahl,
			int position) {
		if (eingabe != null) {
			for (Vorschau.Einzeln einzeln : eingabe.einzeln()) {
				if (einzeln.position() == position) {
					return einzeln.auswahl();
				}
			}
		}
		return dateiauswahl == Dateiauswahl.BEIDE_BEHALTEN ? Dublettenauswahl.BEIDE_BEHALTEN
				: Dublettenauswahl.ZUSAMMENFUEHREN;
	}

	/** Je Datei mit Dubletten, in der Reihenfolge des Hochladens. */
	private static List<Vorschau.Dateidubletten> dubletten(List<Bestandsbuchung> buchungen,
			List<Vorschaudatei> dateien, Dublettenabgleich.Ergebnis abgleich, Map<Integer, Dateiauswahl> auswahlJeDatei,
			Map<Integer, Dateieingabe> eingabeJeDatei) {
		List<Vorschau.Dateidubletten> ergebnis = new ArrayList<>();
		for (int stelle = 0; stelle < dateien.size(); stelle++) {
			Vorschaudatei datei = dateien.get(stelle);
			Dateiauswahl auswahl = auswahlJeDatei.get(stelle);
			Dateieingabe eingabe = eingabeJeDatei.get(stelle);
			List<Vorschau.Dublette> eintraege = new ArrayList<>();
			for (int position = 0; position < datei.zeilen().size(); position++) {
				Optional<Dublettenabgleich.Dublette> dublette = abgleich.zu(stelle, position);
				if (dublette.isPresent()) {
					Vorschaudatei.Zeile zeile = datei.zeilen().get(position);
					eintraege.add(new Vorschau.Dublette(position, zeile.datum(), zeile.betrag(), zeile.name(),
							zeile.verwendungszweck(), dublette.get().treffer(), einzelauswahl(eingabe, auswahl,
									position), gegenstueck(dublette.get().gegenstueck(), buchungen, dateien)));
				}
			}
			if (eintraege.isEmpty()) {
				continue;
			}
			Set<Integer> mitDublette = eintraege.stream().map(Vorschau.Dublette::position).collect(Collectors.toSet());
			Map<Integer, Vorschau.Einzeln> einzeln = new TreeMap<>();
			if (eingabe != null) {
				eingabe.einzeln().stream()
						.filter(gewaehlt -> mitDublette.contains(gewaehlt.position()))
						.forEach(gewaehlt -> einzeln.putIfAbsent(gewaehlt.position(), gewaehlt));
			}
			Dublettenauswahl fuerAlle = auswahl == Dateiauswahl.BEIDE_BEHALTEN ? Dublettenauswahl.BEIDE_BEHALTEN
					: Dublettenauswahl.ZUSAMMENFUEHREN;
			boolean einzelnGewaehlt = auswahl != Dateiauswahl.AUSLASSEN && einzeln.values().stream()
					.anyMatch(gewaehlt -> gewaehlt.auswahl() != fuerAlle);
			ergebnis.add(new Vorschau.Dateidubletten(stelle, datei.zeilen().size(), eintraege.size(), auswahl,
					nurDubletten(dateien, abgleich, stelle), einzelnGewaehlt, List.copyOf(einzeln.values()),
					eintraege));
		}
		return ergebnis;
	}

	private static Vorschau.Gegenstueck gegenstueck(Dublettenabgleich.Gegenstueck gegenstueck,
			List<Bestandsbuchung> buchungen, List<Vorschaudatei> dateien) {
		Integer stelle = gegenstueck.buchung();
		if (stelle != null) {
			Bestandsbuchung buchung = buchungen.get(stelle);
			return new Vorschau.Gegenstueck(buchung.id(), buchung.herkunft(), null, null, buchung.datum(),
					buchung.name(), buchung.nameLautBank(), buchung.verwendungszweck());
		}
		Dublettenabgleich.Stelle zeile = Objects.requireNonNull(gegenstueck.zeile());
		Vorschaudatei.Zeile gelesen = dateien.get(zeile.datei()).zeilen().get(zeile.position());
		return new Vorschau.Gegenstueck(null, null, zeile.datei(), zeile.position(), gelesen.datum(), null,
				gelesen.name(), gelesen.verwendungszweck());
	}

	/**
	 * Buchungen von Hand, die nach dem Import in keinem Auszug stehen, an einem Tag mit Auszug; nach Tag, dann in der
	 * Reihenfolge, in der sie angelegt wurden. Ohne die mit einer Dublette auf „Beide behalten“: Jede Buchung von Hand
	 * bekommt in einem Import nur eine Frage, und „Beide behalten“ behält sie schon.
	 */
	private static List<Vorschau.NichtGefunden> nichtGefunden(List<Bestandsbuchung> buchungen,
			Map<Integer, LocalDate> zusammengefuehrt, Set<Integer> beideBehalten, List<Auszug> auszuege,
			List<NichtGefundenEingabe> eingaben) {
		Map<UUID, NichtGefundenAuswahl> auswahl = new HashMap<>();
		eingaben.forEach(eingabe -> auswahl.put(eingabe.buchung(), eingabe.auswahl()));
		List<Vorschau.NichtGefunden> ergebnis = new ArrayList<>();
		for (int stelle = 0; stelle < buchungen.size(); stelle++) {
			Bestandsbuchung buchung = buchungen.get(stelle);
			if (buchung.herkunft() != Buchungsherkunft.VON_HAND || zusammengefuehrt.containsKey(stelle)
					|| beideBehalten.contains(stelle) || auszuege.stream().noneMatch(auszug -> enthaelt(auszug.zeitraum(), buchung.datum()))) {
				continue;
			}
			ergebnis.add(new Vorschau.NichtGefunden(buchung.id(), buchung.datum(), buchung.betrag(), buchung.name(),
					buchung.verwendungszweck(), auswahl.getOrDefault(buchung.id(), NichtGefundenAuswahl.BEHALTEN)));
		}
		ergebnis.sort(Comparator.comparing(Vorschau.NichtGefunden::datum));
		return ergebnis;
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
