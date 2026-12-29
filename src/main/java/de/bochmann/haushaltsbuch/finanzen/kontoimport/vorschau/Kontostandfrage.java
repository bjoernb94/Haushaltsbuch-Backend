package de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszug;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszugszeitraum;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontobuchung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontoberechnung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontowerte;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontostandbestaetigung;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Die Frage nach dem Kontostand und der eingegebene Endsaldo der neuesten Datei, ein Schritt der
 * {@link Vorschauberechnung}. Gestellt wird sie nur, wenn der Import neue Buchungen bringt.
 * <ul>
 *   <li><b>Kontostand-Frage</b> (KS-3): wenn keine Datei einen Saldo hat und keiner bekannt ist. Gefragt wird nach dem
 *   Kontostand am Tag der letzten gelesenen Buchung; er wird zum eingegebenen Endsaldo der neuesten Datei.</li>
 *   <li><b>Kontostand-Vergleich</b> (KS-13): wenn ein Saldo bekannt ist und die neueste Datei keinen hat und nach ihm
 *   endet. Verglichen wird mit dem Stand laut Auszügen an ihrem letzten Tag. Pflicht ist die Antwort nur, wenn
 *   danach ein Zeitraum fehlt (KS-14). {@code JA} macht den berechneten Betrag zum eingegebenen Endsaldo, {@code NEIN}
 *   mit Betrag diesen; die Voreinstellung allein zählt nicht.</li>
 * </ul>
 */
final class Kontostandfrage {

	private Kontostandfrage() {
	}

	/**
	 * @param frage {@code null}, wenn nicht gefragt wird
	 * @param datei die neueste Datei, als Stelle in der Liste der Dateien; {@code null} genau dann, wenn nicht gefragt
	 *        wird
	 * @param eingegeben der eingegebene Endsaldo der neuesten Datei
	 */
	record Ergebnis(Vorschau.@Nullable Kontostandfrage frage, @Nullable Integer datei,
			@Nullable BigDecimal eingegeben) {

		static final Ergebnis KEINE = new Ergebnis(null, null, null);

		/** Die Frage ist gestellt, aber noch nicht beantwortet; dann gibt es keinen Kontostand danach. */
		boolean offen() {
			return frage != null && frage.art() == Kontostandfrageart.FRAGE && !frage.beantwortet();
		}

		/**
		 * Der Endsaldo der neuesten Datei, mit dem gerechnet wird: der eingegebene, solange die Frage offen ist null.
		 * {@code null}: Es zählt der Saldo der Datei.
		 */
		@Nullable BigDecimal endsaldo() {
			if (eingegeben != null) {
				return eingegeben;
			}
			return offen() ? Geld.NULL : null;
		}

		Uebernahmeplan.@Nullable EingegebenerEndsaldo fuerPlan() {
			return eingegeben == null ? null
					: new Uebernahmeplan.EingegebenerEndsaldo(Objects.requireNonNull(datei), eingegeben);
		}

	}

	/**
	 * @param einbezogen die Dateien, deren Auszug zählt
	 * @param alle alle Buchungen nach dem Import, ohne eingegebenen Endsaldo
	 * @param auszuege alle Auszüge nach dem Import, alte und neue, ohne eingegebenen Endsaldo
	 * @param mitNeuen ob der Import neue Buchungen bringt
	 */
	static Ergebnis stellen(List<Vorschaudatei> dateien, List<Integer> einbezogen, List<Kontobuchung> alle,
			List<Auszug> auszuege, @Nullable KontostandAm bekannterKontostand, Vorschauberechnung.Eingaben eingaben,
			boolean mitNeuen) {
		Optional<Integer> neueste = einbezogen.stream()
				.max(Comparator.comparing((Integer stelle) -> Vorschauberechnung.zeitraum(dateien, stelle).bis())
						.thenComparing(Comparator.naturalOrder()));
		if (neueste.isEmpty() || !mitNeuen) {
			return Ergebnis.KEINE;
		}
		int datei = neueste.get();
		LocalDate tag = Vorschauberechnung.zeitraum(dateien, datei).bis();
		BigDecimal betrag = eingaben.kontostandBetrag();
		Optional<LocalDate> letzterSaldo = letzterSaldo(auszuege, bekannterKontostand);
		if (letzterSaldo.isEmpty()) {
			return new Ergebnis(new Vorschau.Kontostandfrage(Kontostandfrageart.FRAGE, tag, null, null, null, true,
					null, betrag, betrag != null), datei, betrag);
		}
		if (dateien.get(datei).mitSaldo() || !tag.isAfter(letzterSaldo.get())) {
			return Ergebnis.KEINE;
		}
		return vergleich(datei, tag, letzterSaldo.get(), alle, auszuege, bekannterKontostand, eingaben);
	}

	private static Ergebnis vergleich(int datei, LocalDate tag, LocalDate letzterSaldo, List<Kontobuchung> alle,
			List<Auszug> auszuege, @Nullable KontostandAm bekannterKontostand, Vorschauberechnung.Eingaben eingaben) {
		Kontowerte ohneAntwort = Kontoberechnung.werte(alle, auszuege, bekannterKontostand);
		BigDecimal berechnet = Objects.requireNonNull(Kontoberechnung.standLautAuszuegen(alle, ohneAntwort, tag));
		Optional<Auszugszeitraum> luecke = ohneAntwort.fehlendeZeitraeume().stream()
				.filter(zeitraum -> zeitraum.bis().isAfter(letzterSaldo))
				.reduce((erster, zweiter) -> zweiter);
		Kontostandbestaetigung antwort = eingaben.kontostandAntwort();
		BigDecimal betrag = eingaben.kontostandBetrag();
		BigDecimal eingegeben = null;
		if (antwort == Kontostandbestaetigung.JA) {
			eingegeben = berechnet;
		}
		else if (antwort == Kontostandbestaetigung.NEIN) {
			eingegeben = betrag;
		}
		return new Ergebnis(new Vorschau.Kontostandfrage(Kontostandfrageart.VERGLEICH, tag, berechnet,
				luecke.map(Auszugszeitraum::von).orElse(null), luecke.map(Auszugszeitraum::bis).orElse(null),
				luecke.isPresent(), antwort, betrag, eingegeben != null), datei, eingegeben);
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

}
