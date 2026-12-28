package de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt;

import de.bochmann.haushaltsbuch.finanzen.berechnung.AbweichungVomAuszug;
import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontowerte;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Monatsbilanz;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * Was die Buchungen eines Bankkontos für seine Antworten ergeben ({@link Buchungsabfrage}).
 *
 * @param werte Kontostand, Stand, Anfangsbestand und Grenzen aus {@code finanzen.berechnung.Kontoberechnung}
 * @param anzahlBuchungen gespeicherte Buchungen, ohne Anfangsbestand und Ausgleich
 * @param eingegebenerKontostand der neueste Saldo, wenn der Nutzer ihn eingegeben hat (BE-6, KS-3, KS-13); einer aus
 *        einem Auszug fehlt hier, er lässt sich nicht korrigieren (KB-7)
 * @param kontostandLautAuszug Kontostand am Stand, wie ihn die Auszüge ergeben (KS-9); {@code null} ohne Stand
 * @param abweichungVomAuszug die Buchungen von Hand, die {@code kontostandLautAuszug} vom Kontostand trennen;
 *        {@code null} ohne {@code kontostandLautAuszug} oder ohne Buchungen von Hand
 * @param abgedeckteMonate je Monat, den die Auszüge ganz abdecken ({@code finanzen.berechnung.Monatsabdeckung}), was
 *        in ihm gebucht ist; aufsteigend, leer ohne Auszüge
 */
public record Kontoauswertung(Kontowerte werte, long anzahlBuchungen, @Nullable KontostandAm eingegebenerKontostand,
		@Nullable KontostandAm kontostandLautAuszug, @Nullable AbweichungVomAuszug abweichungVomAuszug,
		List<Monatsbilanz> abgedeckteMonate) {

	/** Ein Konto ohne Buchungen und ohne Salden. */
	public static final Kontoauswertung LEER = new Kontoauswertung(Kontowerte.LEER, 0, null, null, null, List.of());

	public Kontoauswertung {
		Objects.requireNonNull(werte, "werte");
		abgedeckteMonate = List.copyOf(abgedeckteMonate);
	}

	/** Der letzte Monat, den die Auszüge ganz abdecken (KO-8); {@code null} ohne einen (KO-9). */
	public @Nullable Monatsbilanz letzterAbgedeckterMonat() {
		return abgedeckteMonate.isEmpty() ? null : abgedeckteMonate.getLast();
	}

	/** Ob das Konto Buchungen hat, also einen Kontostand; sonst zählt es in keiner Summe (FÜ-8). */
	public boolean hatBuchungen() {
		return werte.kontostand() != null;
	}

}
