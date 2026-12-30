package de.bochmann.haushaltsbuch.vertraege.berechnung.preis;

/**
 * Wie ein Eintrag der {@link Preisliste} zum {@link Preisberechnung#aktuellerPreis aktuellen Preis} steht: in den
 * gespeicherten {@link Preiszeile Preiszeilen} und in den {@link Anzeigezeile Anzeigezeilen}.
 */
public enum Preiszeilenart {

	/** Vor dem aktuellen Eintrag. */
	FRUEHER,

	/**
	 * Der Eintrag des aktuellen Preises; genau einer. Ist der aktuelle Preis eine errechnete Stufe, in den
	 * {@link Preiszeile Preiszeilen} der gespeicherte Eintrag, auf dem sie aufbaut, in den
	 * {@link Anzeigezeile Anzeigezeilen} die Stufe selbst.
	 */
	AKTUELL,

	/** Nach dem aktuellen Eintrag, gilt noch innerhalb der Vertragszeit. */
	ANGEKUENDIGT

}
