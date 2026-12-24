package de.bochmann.haushaltsbuch.finanzen.bankkonto;

/** Art eines Bankkontos (KA-2); nur bei Girokonten gibt es keinen Zinssatz (KA-11). */
public enum Kontotyp {

	GIROKONTO,

	TAGESGELD,

	FESTGELD,

	SPARKONTO

}
