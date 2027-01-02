package de.bochmann.haushaltsbuch.kategorien;

import java.util.Map;
import java.util.UUID;

/**
 * Wie oft ein Fachmodul die Kategorien des aktuellen Haushalts nutzt; jedes Modul, das Kategorien zuordnet, setzt sie
 * um. So zählt der Katalog ohne Abhängigkeit zu den Modulen, die ihn nutzen. {@link Kategorien} zählt die Beiträge
 * zusammen, für {@code nutzung} in der Antwort (KT-4, KT-7, AN-2) und für die Prüfungen beim Ändern (KT-5) und
 * Löschen (KT-9). Wer die Schnittstelle umsetzt, hört auch auf {@link KategorieErsetzt}.
 */
public interface Kategorienutzung {

	/**
	 * @param nutzerId der angemeldete Nutzer: Gezählt wird nur, was er sieht (HK-4)
	 * @return je genutzter Kategorie ihre Nutzung; ungenutzte fehlen
	 */
	Map<UUID, Nutzung> nutzung(UUID nutzerId);

	/**
	 * Die Nutzung einer Kategorie.
	 *
	 * @param buchungen Buchungen in Konten, die der Nutzer sieht
	 * @param vertraege Verträge; die sieht jedes Mitglied
	 * @param regeln Regeln, die der Nutzer sieht
	 * @param weitereNichtSichtbare ob es außerdem Buchungen oder Regeln gibt, die der Nutzer nicht sieht
	 */
	record Nutzung(long buchungen, long vertraege, long regeln, boolean weitereNichtSichtbare) {

		public static final Nutzung KEINE = new Nutzung(0, 0, 0, false);

		/** Verträge, die die Kategorie nutzen. */
		public static Nutzung vertraege(long anzahl) {
			return new Nutzung(0, anzahl, 0, false);
		}

		/**
		 * Buchungen, die die Kategorie nutzen.
		 *
		 * @param sichtbare Anzahl in Konten, die der Nutzer sieht
		 * @param weitereNichtSichtbare ob es außerdem welche in Konten gibt, die er nicht sieht
		 */
		public static Nutzung buchungen(long sichtbare, boolean weitereNichtSichtbare) {
			return new Nutzung(sichtbare, 0, 0, weitereNichtSichtbare);
		}

		Nutzung plus(Nutzung andere) {
			return new Nutzung(buchungen + andere.buchungen, vertraege + andere.vertraege, regeln + andere.regeln,
					weitereNichtSichtbare || andere.weitereNichtSichtbare);
		}

		/** Ob Buchungen oder Regeln die Kategorie brauchen, auch solche, die der Nutzer nicht sieht (KT-5). */
		boolean fuerBuchungenGebraucht() {
			return buchungen > 0 || regeln > 0 || weitereNichtSichtbare;
		}

		/** Ob Verträge die Kategorie brauchen (KT-5). */
		boolean fuerVertraegeGebraucht() {
			return vertraege > 0;
		}

		/** Ob irgendetwas die Kategorie nutzt; dann braucht das Löschen einen Ersatz (KT-9). */
		boolean benutzt() {
			return fuerBuchungenGebraucht() || fuerVertraegeGebraucht();
		}

	}

}
