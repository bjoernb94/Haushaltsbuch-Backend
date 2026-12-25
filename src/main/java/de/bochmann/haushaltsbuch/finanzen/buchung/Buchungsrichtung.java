package de.bochmann.haushaltsbuch.finanzen.buchung;

/**
 * Ob eine Buchung Geld vom Konto nimmt oder bringt. Bestimmt allein das Vorzeichen, der Betrag wird ohne eingegeben
 * (BE-4); gespeichert ist der Betrag mit Vorzeichen.
 */
enum Buchungsrichtung {

	AUSGABE,

	EINNAHME

}
