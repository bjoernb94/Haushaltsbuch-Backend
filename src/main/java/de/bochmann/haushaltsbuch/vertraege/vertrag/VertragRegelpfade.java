package de.bochmann.haushaltsbuch.vertraege.vertrag;

import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Vertragsregeln;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Ordnet die Verstöße gegen die {@link Vertragsregeln} der Anfrage zu, die gespeichert hat (ADR 0024,
 * {@code docs/entwicklung.md} „Aggregatregeln“). Die Regeln melden Pfade im Vertrag, also in den sortierten Listen
 * samt automatisch angelegter Stufen; die SPA braucht die Position in ihrer Anfrage.
 */
final class VertragRegelpfade {

	/** Ein Feld eines Listeneintrags, z.&nbsp;B. {@code preise[2].betrag.waehrung}. */
	private static final Pattern LISTENFELD = Pattern.compile("(\\w+)\\[(\\d+)]\\.(.+)");

	private VertragRegelpfade() {
	}

	/**
	 * Beim Anlegen und Ändern: Preise über {@code gueltigAb}, Einmalkosten über alle ihre Angaben, bei Wiederholungen
	 * das k-te Vorkommen im Vertrag als k-tes in der Anfrage. Eine Stufe, die erst dieses Speichern anlegt, hat keine
	 * Zeile in der Anfrage; ihr Verstoß hängt am auslösenden Feld ({@code beginn} bzw. dem Betrag der
	 * Preissteigerung), sonst an keinem. Gespeicherte Unterbrechungen schickt die Anfrage nur als IDs mit, ihre
	 * Verstöße hängen an keinem Feld.
	 */
	static UngueltigeEingabeException inAnfrage(UngueltigeEingabeException fehler, Vertrag vertrag,
			Vertragsangaben anfrage) {
		var preise = vertrag.getPreise().stream().map(VertragPreis::gueltigAb).toList();
		var angefragtePreise = anfrage.preise().stream().map(VertragPreisAnfrage::gueltigAb).toList();
		var einmalkosten = vertrag.getEinmalkosten();
		var angefragteEinmalkosten = anfrage.einmalkosten().stream().map(VertragEinmalkostenAnfrage::einmalkosten)
				.toList();
		return zugeordnet(fehler, verstoss -> {
			var listenfeld = LISTENFELD.matcher(String.valueOf(verstoss.feld()));
			if (!listenfeld.matches()) {
				return verstoss.feld();
			}
			int index = Integer.parseInt(listenfeld.group(2));
			String rest = listenfeld.group(3);
			return switch (listenfeld.group(1)) {
				case "preise" -> {
					int inAnfrage = gleicherEintrag(preise, index, angefragtePreise);
					yield inAnfrage >= 0 ? Verstoss.pfad("preise", inAnfrage, rest) : ausloeserEinerStufe(verstoss);
				}
				case "einmalkosten" -> {
					int inAnfrage = gleicherEintrag(einmalkosten, index, angefragteEinmalkosten);
					yield inAnfrage >= 0 ? Verstoss.pfad("einmalkosten", inAnfrage, rest) : null;
				}
				default -> null;
			};
		});
	}

	/**
	 * Bei der Wiederaufnahme: Die Anfrage hat keine Listen. Ein Verstoß am neuen Preis ab {@code datum} hängt an
	 * {@code betrag} (bzw. {@code betrag.waehrung}), einer an der neuen Unterbrechung an {@code datum}, einer am
	 * Laufzeitende an {@code laufzeitende}; alle übrigen betreffen gespeicherte Angaben, die die Wiederaufnahme nicht
	 * ändert (Altdaten), und hängen an keinem Feld.
	 */
	static UngueltigeEingabeException inWiederaufnahme(UngueltigeEingabeException fehler, Vertrag vertrag,
			VertragWiederaufnahme wiederaufnahme) {
		var preise = vertrag.getPreise();
		return zugeordnet(fehler, verstoss -> {
			if ("laufzeitende".equals(verstoss.feld())) {
				return "laufzeitende";
			}
			var listenfeld = LISTENFELD.matcher(String.valueOf(verstoss.feld()));
			if (!listenfeld.matches()) {
				return null;
			}
			return switch (listenfeld.group(1)) {
				case "preise" -> {
					var preis = preise.get(Integer.parseInt(listenfeld.group(2)));
					boolean neu = wiederaufnahme.betrag() != null && !preis.automatisch()
							&& preis.gueltigAb().equals(wiederaufnahme.datum());
					yield !neu ? null : listenfeld.group(3).equals("betrag.waehrung") ? "betrag.waehrung" : "betrag";
				}
				case "unterbrechungen" -> "datum";
				default -> null;
			};
		});
	}

	/** Das Feld, das eine automatisch angelegte Stufe ausgelöst hat; {@code null}, wenn keines passt. */
	private static @Nullable String ausloeserEinerStufe(Verstoss verstoss) {
		return switch (verstoss.code()) {
			case "PreisNichtVorBeginn", "ErsterPreisAbBeginn" -> "beginn";
			case "GleicheWaehrung" -> "preissteigerung.betrag.waehrung";
			default -> null;
		};
	}

	/**
	 * Der Index des Eintrags {@code index} aus {@code vertrag} in {@code anfrage}: bei gleichen Einträgen das k-te
	 * Vorkommen als k-tes; -1, wenn die Anfrage ihn nicht hat.
	 */
	private static <T> int gleicherEintrag(List<T> vertrag, int index, List<T> anfrage) {
		T eintrag = vertrag.get(index);
		long davor = vertrag.subList(0, index).stream().filter(eintrag::equals).count();
		for (int i = 0; i < anfrage.size(); i++) {
			if (eintrag.equals(anfrage.get(i)) && davor-- == 0) {
				return i;
			}
		}
		return -1;
	}

	/** Dieselben Verstöße mit den Feldern der Anfrage; gleiche fallen zusammen (z.&nbsp;B. zwei an einem Feld). */
	private static UngueltigeEingabeException zugeordnet(UngueltigeEingabeException fehler,
			Function<Verstoss, @Nullable String> feld) {
		return new UngueltigeEingabeException(fehler.getVerstoesse().stream()
				.map(verstoss -> new Verstoss(feld.apply(verstoss), verstoss.code(), verstoss.parameter()))
				.distinct().toList(), fehler.getMessage());
	}

}
