package de.bochmann.haushaltsbuch.finanzen.berechnung;

import de.bochmann.haushaltsbuch.shared.geld.Geld;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Kontostand eines Bankkontos, ohne Spring und Datenbank (ADR 0014, ADR 0045): Gespeichert sind nur Buchungen, Auszüge
 * mit ihren Salden und der bekannte Kontostand, alles andere entsteht hier beim Lesen.
 * <ul>
 *   <li><b>Salden:</b> Anfangs- und Endsaldo der Auszüge, ein vom Nutzer eingegebener Endsaldo (KS-3, KS-13) und der
 *   bekannte Kontostand. Ein eingegebener Saldo zählt nicht, wenn ein Auszug am selben Tag oder später einen Saldo
 *   nennt (KS-12).</li>
 *   <li><b>Ausgleich</b> (KS-5, KS-13, KS-16): Die Auszüge werden nach Beginn durchgegangen, jeder Saldo mit dem
 *   berechneten Stand an seinem Tag verglichen: dem Saldo davor plus den Buchungen aus Auszügen dazwischen. Den
 *   Unterschied gleicht ein Ausgleich aus. Er steht am letzten Tag eines fehlenden Zeitraums dazwischen. Ohne einen
 *   steht er bei einem eingegebenen Saldo am Tag vor der Datei, sonst an der letzten Lücke zwischen den Auszügen. Ohne
 *   Lücke passt eine Datei nicht zu ihren Buchungen: am Tag des Saldos, mit der Datei, deren Endsaldo abweicht, oder der
 *   davor. Überschneiden sich Auszüge, wird der Anfangssaldo des späteren mit dem Stand an seinem Vortag verglichen;
 *   schon gesetzte Ausgleiche zählen dabei mit, damit derselbe Unterschied nicht zweimal ausgeglichen wird.</li>
 *   <li><b>Fehlende Zeiträume</b> (KS-14) zwischen zwei Auszügen: Nennen beide den Saldo an der Lücke, fehlen deren
 *   Tage, wenn die Salden abweichen. Sonst lässt sich das nicht berechnen (KS-8), und es fehlen die ganzen leeren
 *   Monate dazwischen.</li>
 *   <li><b>Anfangsbestand</b> (KS-1 bis KS-4): der neueste Saldo minus alle Buchungen aus Auszügen und Ausgleiche bis
 *   zu seinem Tag. Buchungen von Hand zählen dabei nicht, sonst hätten sie keine Wirkung auf den Kontostand (KS-10).
 *   Er steht am Tag vor der ersten Buchung und vor dem ersten Auszug, höchstens aber am Tag dieses Saldos. Fragt die
 *   erste Buchung von Hand nach dem Kontostand davor (BE-6), ist das genau ihr Vortag; dieser Tag bleibt, auch wenn
 *   sich die Buchung verschiebt (KB-7).</li>
 *   <li><b>Kontostand:</b> Anfangsbestand plus alle Buchungen und Ausgleiche.</li>
 *   <li><b>Stand</b> (KS-9): der letzte Tag mit Auszug; Buchungen von Hand danach zählen als „+ n Buchungen von
 *   Hand“.</li>
 * </ul>
 */
public final class Kontoberechnung {

	private Kontoberechnung() {
	}

	/**
	 * @param buchungen alle gespeicherten Buchungen des Kontos, in beliebiger Reihenfolge; jede höchstens einmal, auch
	 *        wenn sich Auszüge überschneiden
	 * @param auszuege alle Auszüge des Kontos, auch überlappende, in beliebiger Reihenfolge
	 * @param bekannterKontostand vom Nutzer eingegeben (BE-6); ohne ihn und ohne Salden gibt es keinen Anfangsbestand
	 */
	public static Kontowerte werte(List<Kontobuchung> buchungen, List<Auszug> auszuege,
			@Nullable KontostandAm bekannterKontostand) {
		List<Auszugszeitraum> abgedeckt = zusammengefasst(auszuege.stream().map(Auszug::zeitraum).toList());
		LocalDate stand = abgedeckt.isEmpty() ? null : abgedeckt.getLast().bis();
		int vonHand = (int) buchungen.stream()
				.filter(buchung -> buchung.herkunft() == Buchungsherkunft.VON_HAND)
				.filter(buchung -> stand == null || buchung.datum().isAfter(stand))
				.count();
		List<Auszugszeitraum> fehlend = fehlendeZeitraeume(auszuege, abgedeckt);
		List<Quelle> quellen = quellen(auszuege, bekannterKontostand);
		if (quellen.isEmpty()) {
			BigDecimal kontostand = buchungen.isEmpty() ? null : summe(buchungen.stream());
			return new Kontowerte(kontostand, stand, vonHand, null, null, null, abgedeckt, List.of(), fehlend);
		}
		List<Kontobuchung> imAuszug = buchungen.stream().filter(Kontobuchung::imAuszug).toList();
		var kette = new Saldenkette(imAuszug, abgedeckt, fehlend);
		quellen.forEach(kette::pruefen);
		Stand neuester = Objects.requireNonNull(kette.stand);
		LocalDate tagDesAnfangsbestands = tagDesAnfangsbestands(buchungen, auszuege, neuester.tag());
		LocalDate ersterBuchungstag = tagDesAnfangsbestands.plusDays(1);
		if (buchungen.isEmpty() && auszuege.isEmpty()) {
			return new Kontowerte(null, stand, vonHand, null, null, ersterBuchungstag, abgedeckt, List.of(), fehlend);
		}
		List<Ausgleich> ausgleiche = kette.ausgleiche;
		BigDecimal bisZumSaldo = summe(imAuszug.stream().filter(buchung -> !buchung.datum().isAfter(neuester.tag())))
				.add(ausgleiche.stream()
						.filter(ausgleich -> !ausgleich.datum().isAfter(neuester.tag()))
						.map(Ausgleich::betrag)
						.reduce(Geld.NULL, BigDecimal::add));
		var anfangsbestand = new KontostandAm(tagDesAnfangsbestands, neuester.betrag().subtract(bisZumSaldo));
		BigDecimal kontostand = anfangsbestand.betrag()
				.add(summe(buchungen.stream()))
				.add(ausgleiche.stream().map(Ausgleich::betrag).reduce(Geld.NULL, BigDecimal::add));
		Herleitung herleitung = neuester.eingegeben() ? Herleitung.ausEingegebenemKontostand(neuester.betrag())
				: new Herleitung(Berechnungsgrund.AELTESTER_AUSZUG, null, null, null, null,
						kette.aeltester == null ? null : kette.aeltester.datei());
		return new Kontowerte(Geld.normiert(kontostand), stand, vonHand, anfangsbestand, herleitung,
				ersterBuchungstag, abgedeckt, List.copyOf(ausgleiche), fehlend);
	}

	/**
	 * Der Kontostand am Ende eines Tages, wie ihn die Auszüge ergeben: ohne Buchungen von Hand, die noch in keinem
	 * Auszug stehen (KS-13).
	 *
	 * @param werte aus {@link #werte} mit denselben {@code buchungen}
	 * @return {@code null} ohne Anfangsbestand
	 */
	public static @Nullable BigDecimal standLautAuszuegen(List<Kontobuchung> buchungen, Kontowerte werte,
			LocalDate tag) {
		KontostandAm anfangsbestand = werte.anfangsbestand();
		if (anfangsbestand == null) {
			return null;
		}
		return Geld.normiert(anfangsbestand.betrag()
				.add(summe(buchungen.stream()
						.filter(Kontobuchung::imAuszug)
						.filter(buchung -> !buchung.datum().isAfter(tag))))
				.add(werte.ausgleiche().stream()
						.filter(ausgleich -> !ausgleich.datum().isAfter(tag))
						.map(Ausgleich::betrag)
						.reduce(Geld.NULL, BigDecimal::add)));
	}

	/**
	 * Die Buchungen von Hand, um die der Kontostand vom {@linkplain #standLautAuszuegen Kontostand laut Auszügen} am
	 * Stand abweicht, getrennt nach bis zum Stand und danach (KS-9).
	 *
	 * @return {@code null} ohne Buchungen von Hand
	 */
	public static @Nullable AbweichungVomAuszug abweichungVomAuszug(List<Kontobuchung> buchungen, LocalDate stand) {
		List<Kontobuchung> vonHand = buchungen.stream()
				.filter(buchung -> buchung.herkunft() == Buchungsherkunft.VON_HAND)
				.toList();
		if (vonHand.isEmpty()) {
			return null;
		}
		List<Kontobuchung> danach = vonHand.stream().filter(buchung -> buchung.datum().isAfter(stand)).toList();
		List<Kontobuchung> bisDahin = vonHand.stream().filter(buchung -> !buchung.datum().isAfter(stand)).toList();
		return new AbweichungVomAuszug(bisDahin.isEmpty() ? null : Geld.normiert(summe(bisDahin.stream())),
				danach.isEmpty() ? null : Geld.normiert(summe(danach.stream())));
	}

	/**
	 * Ein Auszug mit Saldo oder der bekannte Kontostand, als Auszug über seinen Tag ohne Anfangssaldo.
	 *
	 * @param endsaldoEingegeben ob der Endsaldo vom Nutzer stammt
	 * @param auszug {@code null} beim bekannten Kontostand
	 */
	private record Quelle(LocalDate von, LocalDate bis, @Nullable BigDecimal anfangssaldo,
			@Nullable BigDecimal endsaldo, boolean endsaldoEingegeben, @Nullable Auszug auszug) {
	}

	/**
	 * Die Quellen mit Saldo nach Beginn sortiert, ohne eingegebene Salden, die ein Auszug ersetzt: einer mit Saldo am
	 * selben Tag oder später (KS-12).
	 */
	private static List<Quelle> quellen(List<Auszug> auszuege, @Nullable KontostandAm bekannterKontostand) {
		Optional<LocalDate> letzterAusAuszug = auszuege.stream()
				.flatMap(auszug -> Stream.of(
						auszug.anfangssaldo() == null ? null : auszug.von().minusDays(1),
						auszug.endsaldo() == null || auszug.endsaldoEingegeben() ? null : auszug.bis()))
				.filter(Objects::nonNull)
				.max(Comparator.naturalOrder());
		Predicate<LocalDate> ersetzt = tag -> letzterAusAuszug.filter(letzter -> !letzter.isBefore(tag)).isPresent();
		List<Quelle> quellen = new ArrayList<>();
		for (Auszug auszug : auszuege) {
			BigDecimal endsaldo = auszug.endsaldoEingegeben() && ersetzt.test(auszug.bis()) ? null : auszug.endsaldo();
			if (auszug.anfangssaldo() != null || endsaldo != null) {
				quellen.add(new Quelle(auszug.von(), auszug.bis(), auszug.anfangssaldo(), endsaldo,
						auszug.endsaldoEingegeben(), auszug));
			}
		}
		if (bekannterKontostand != null && !ersetzt.test(bekannterKontostand.datum())) {
			quellen.add(new Quelle(bekannterKontostand.datum(), bekannterKontostand.datum(), null,
					bekannterKontostand.betrag(), true, null));
		}
		quellen.sort(Comparator.comparing(Quelle::von).thenComparing(Quelle::bis));
		return quellen;
	}

	/**
	 * Der Kontostand am Ende von {@code tag}, wie ihn die Salden bis hierher ergeben.
	 *
	 * @param auszug der Auszug, aus dem der letzte Saldo stammt; {@code null} beim bekannten Kontostand
	 */
	private record Stand(LocalDate tag, BigDecimal betrag, @Nullable Auszug auszug, boolean eingegeben) {
	}

	/**
	 * Geht die Quellen nach Beginn durch und vergleicht jeden Saldo mit dem Stand davor plus den Buchungen dazwischen.
	 * Liegt der Saldo vor dem Stand, weil sich Auszüge überschneiden, wird zurückgerechnet; der Ausgleich steht dann
	 * an seinem Tag, und es geht mit dem Stand weiter, den er ergibt.
	 */
	private static final class Saldenkette {

		private final List<Kontobuchung> imAuszug;

		private final List<Auszugszeitraum> abgedeckt;

		private final List<Auszugszeitraum> fehlend;

		private final List<Ausgleich> ausgleiche = new ArrayList<>();

		private @Nullable Stand stand;

		/** Der erste Auszug mit Saldo, für den Anfangsbestand (KS-2). */
		private @Nullable Auszug aeltester;

		Saldenkette(List<Kontobuchung> imAuszug, List<Auszugszeitraum> abgedeckt, List<Auszugszeitraum> fehlend) {
			this.imAuszug = imAuszug;
			this.abgedeckt = abgedeckt;
			this.fehlend = fehlend;
		}

		void pruefen(Quelle quelle) {
			if (quelle.anfangssaldo() != null) {
				saldo(quelle.von().minusDays(1), quelle.anfangssaldo(), false, false, quelle);
			}
			if (quelle.endsaldo() != null) {
				saldo(quelle.bis(), quelle.endsaldo(), true, quelle.endsaldoEingegeben(), quelle);
			}
		}

		private void saldo(LocalDate tag, BigDecimal betrag, boolean endsaldo, boolean eingegeben, Quelle quelle) {
			Stand davor = stand;
			if (davor == null) {
				stand = new Stand(tag, betrag, quelle.auszug(), eingegeben);
				aeltester = quelle.auszug();
				return;
			}
			boolean vorwaerts = !tag.isBefore(davor.tag());
			BigDecimal erwartet = vorwaerts
					? davor.betrag().add(veraenderung(davor.tag(), tag))
					: davor.betrag().subtract(veraenderung(tag, davor.tag()));
			BigDecimal unterschied = betrag.subtract(erwartet);
			if (unterschied.signum() != 0) {
				ausgleiche.add(tag.isAfter(davor.tag())
						? ausgleich(davor, tag, betrag, unterschied, endsaldo, eingegeben, quelle)
						: new Ausgleich(tag, unterschied, unvollstaendig(endsaldo ? quelle.auszug() : davor.auszug())));
			}
			stand = vorwaerts ? new Stand(tag, betrag, quelle.auszug(), eingegeben)
					: new Stand(davor.tag(), davor.betrag().add(unterschied), davor.auszug(), davor.eingegeben());
		}

		/**
		 * Was sich nach {@code nach} bis einschließlich {@code bis} ändert: die Buchungen aus Auszügen und die schon
		 * gesetzten Ausgleiche. Ohne die Ausgleiche fände das Rückwärtsrechnen bei überlappenden Auszügen denselben
		 * Unterschied noch einmal, mit umgekehrtem Vorzeichen.
		 */
		private BigDecimal veraenderung(LocalDate nach, LocalDate bis) {
			return summe(imAuszug.stream()
					.filter(buchung -> buchung.datum().isAfter(nach))
					.filter(buchung -> !buchung.datum().isAfter(bis)))
					.add(ausgleiche.stream()
							.filter(ausgleich -> ausgleich.datum().isAfter(nach))
							.filter(ausgleich -> !ausgleich.datum().isAfter(bis))
							.map(Ausgleich::betrag)
							.reduce(Geld.NULL, BigDecimal::add));
		}

		/** Ein Ausgleich zwischen {@code davor} und einem späteren Saldo. */
		private Ausgleich ausgleich(Stand davor, LocalDate tag, BigDecimal saldo, BigDecimal betrag, boolean endsaldo,
				boolean eingegeben, Quelle quelle) {
			Optional<Auszugszeitraum> luecke = letzterZwischen(fehlend, davor.tag(), tag);
			if (luecke.isPresent()) {
				Auszugszeitraum zeitraum = luecke.get();
				Herleitung herleitung = eingegeben
						? new Herleitung(Berechnungsgrund.EINGEGEBENER_KONTOSTAND, zeitraum.von(), zeitraum.bis(),
								null, null, null)
						: new Herleitung(Berechnungsgrund.FEHLENDE_AUSZUEGE, zeitraum.von(), zeitraum.bis(),
								davor.betrag(), saldo, null);
				return new Ausgleich(zeitraum.bis(), betrag, herleitung);
			}
			if (eingegeben) {
				LocalDate amTag = quelle.von().minusDays(1);
				if (!amTag.isAfter(davor.tag())) {
					amTag = davor.tag().plusDays(1);
				}
				return new Ausgleich(amTag.isAfter(tag) ? tag : amTag, betrag,
						Herleitung.ausEingegebenemKontostand(null));
			}
			Optional<Auszugszeitraum> ohneAuszug = letzterZwischen(luecken(abgedeckt), davor.tag(), tag);
			if (ohneAuszug.isPresent()) {
				Auszugszeitraum zeitraum = ohneAuszug.get();
				return new Ausgleich(zeitraum.bis(), betrag, new Herleitung(Berechnungsgrund.FEHLENDE_AUSZUEGE,
						zeitraum.von(), zeitraum.bis(), davor.betrag(), saldo, null));
			}
			return new Ausgleich(tag, betrag, unvollstaendig(endsaldo ? quelle.auszug() : davor.auszug()));
		}

		private static Herleitung unvollstaendig(@Nullable Auszug auszug) {
			return new Herleitung(Berechnungsgrund.UNVOLLSTAENDIGER_AUSZUG, null, null, null, null,
					auszug == null ? null : auszug.datei());
		}

	}

	/** Der letzte der Zeiträume, soweit er nach {@code nach} und bis {@code bis} liegt. */
	private static Optional<Auszugszeitraum> letzterZwischen(List<Auszugszeitraum> zeitraeume, LocalDate nach,
			LocalDate bis) {
		Auszugszeitraum letzter = null;
		for (Auszugszeitraum zeitraum : zeitraeume) {
			LocalDate von = zeitraum.von().isAfter(nach) ? zeitraum.von() : nach.plusDays(1);
			LocalDate ende = zeitraum.bis().isBefore(bis) ? zeitraum.bis() : bis;
			if (!ende.isBefore(von)) {
				letzter = new Auszugszeitraum(von, ende);
			}
		}
		return Optional.ofNullable(letzter);
	}

	/** Die Tage zwischen den abgedeckten Zeiträumen. */
	private static List<Auszugszeitraum> luecken(List<Auszugszeitraum> abgedeckt) {
		List<Auszugszeitraum> luecken = new ArrayList<>();
		for (int i = 1; i < abgedeckt.size(); i++) {
			luecken.add(new Auszugszeitraum(abgedeckt.get(i - 1).bis().plusDays(1),
					abgedeckt.get(i).von().minusDays(1)));
		}
		return luecken;
	}

	private static List<Auszugszeitraum> fehlendeZeitraeume(List<Auszug> auszuege, List<Auszugszeitraum> abgedeckt) {
		List<Auszugszeitraum> fehlend = new ArrayList<>();
		for (int i = 1; i < abgedeckt.size(); i++) {
			LocalDate ende = abgedeckt.get(i - 1).bis();
			LocalDate anfang = abgedeckt.get(i).von();
			Optional<BigDecimal> endsaldo = auszuege.stream()
					.filter(auszug -> auszug.bis().equals(ende) && auszug.endsaldo() != null)
					.map(Auszug::endsaldo)
					.findFirst();
			Optional<BigDecimal> anfangssaldo = auszuege.stream()
					.filter(auszug -> auszug.von().equals(anfang) && auszug.anfangssaldo() != null)
					.map(Auszug::anfangssaldo)
					.findFirst();
			if (endsaldo.isPresent() && anfangssaldo.isPresent()) {
				if (endsaldo.get().compareTo(anfangssaldo.get()) != 0) {
					fehlend.add(new Auszugszeitraum(ende.plusDays(1), anfang.minusDays(1)));
				}
			}
			else {
				YearMonth erster = YearMonth.from(ende).plusMonths(1);
				YearMonth letzter = YearMonth.from(anfang).minusMonths(1);
				if (!letzter.isBefore(erster)) {
					fehlend.add(new Auszugszeitraum(erster.atDay(1), letzter.atEndOfMonth()));
				}
			}
		}
		return fehlend;
	}

	private static LocalDate tagDesAnfangsbestands(List<Kontobuchung> buchungen, List<Auszug> auszuege,
			LocalDate tagDesSaldos) {
		Stream<LocalDate> ersteTage = Stream.concat(buchungen.stream().map(Kontobuchung::datum),
				auszuege.stream().map(Auszug::von));
		return Stream.concat(Stream.of(tagDesSaldos), ersteTage.map(tag -> tag.minusDays(1)))
				.min(Comparator.naturalOrder())
				.orElseThrow();
	}

	private static BigDecimal summe(Stream<Kontobuchung> buchungen) {
		return buchungen.map(Kontobuchung::betrag).reduce(Geld.NULL, BigDecimal::add);
	}

	/** Sortiert; überlappende und aneinandergrenzende Zeiträume werden einer. */
	private static List<Auszugszeitraum> zusammengefasst(List<Auszugszeitraum> auszuege) {
		List<Auszugszeitraum> sortiert = auszuege.stream()
				.sorted(Comparator.comparing(Auszugszeitraum::von).thenComparing(Auszugszeitraum::bis))
				.toList();
		List<Auszugszeitraum> zusammen = new ArrayList<>();
		for (Auszugszeitraum zeitraum : sortiert) {
			if (!zusammen.isEmpty() && !zeitraum.von().isAfter(zusammen.getLast().bis().plusDays(1))) {
				Auszugszeitraum letzter = zusammen.removeLast();
				LocalDate bis = zeitraum.bis().isAfter(letzter.bis()) ? zeitraum.bis() : letzter.bis();
				zusammen.add(new Auszugszeitraum(letzter.von(), bis));
			}
			else {
				zusammen.add(zeitraum);
			}
		}
		return List.copyOf(zusammen);
	}

}
