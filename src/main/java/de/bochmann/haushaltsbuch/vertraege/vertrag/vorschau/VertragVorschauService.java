package de.bochmann.haushaltsbuch.vertraege.vertrag.vorschau;

import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltKontext;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import de.bochmann.haushaltsbuch.vertraege.berechnung.Vertragsberechnung;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Vertragsregeln;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;

/**
 * Die Vorschau des Vertragsformulars: rechnet, ohne zu speichern, und liest keine gespeicherten Verträge. Was die
 * SPA zum gespeicherten Vertrag braucht (z.&nbsp;B. die verbleibenden Unterbrechungen), schickt sie mit.
 */
@Service
public class VertragVorschauService {

	private final Clock clock;

	private final HaushaltKontext haushaltKontext;

	VertragVorschauService(Clock clock, HaushaltKontext haushaltKontext) {
		this.clock = clock;
		this.haushaltKontext = haushaltKontext;
	}

	/**
	 * Die berechneten Werte zu den Formularwerten; dieselbe Berechnung wie für gespeicherte Verträge, mit den Preisen,
	 * wie sie nach dem Speichern wären (samt den Stufen, die das Speichern anlegt). Ohne {@code waehrung} in der Währung
	 * des Haushalts, mit der das Formular einen neuen Vertrag vorbelegt.
	 *
	 * @throws UngueltigeEingabeException bei Verstößen gegen die {@link Vertragsregeln} wie beim Speichern, mit den
	 *         Positionen in der Anfrage
	 */
	public VertragVorschauAntwort vorschau(VertragVorschauAnfrage formular) {
		var anfrage = formular.waehrung() != null ? formular
				: formular.mitWaehrung(haushaltKontext.waehrung().name());
		var verstoesse = Vertragsregeln.pruefe(anfrage.regeldaten());
		if (!verstoesse.isEmpty()) {
			throw new UngueltigeEingabeException(verstoesse, "Contract preview violates the contract rules: %s"
					.formatted(verstoesse.stream().map(verstoss -> verstoss.feld() + " " + verstoss.code()).toList()));
		}
		var berechnung = new Vertragsberechnung(LocalDate.now(clock));
		var grundlage = berechnung.wieGespeichert(anfrage.grundlage());
		return VertragVorschauAntwort.aus(berechnung.werte(grundlage), grundlage, anfrage);
	}

}
