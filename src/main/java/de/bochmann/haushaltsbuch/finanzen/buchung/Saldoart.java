package de.bochmann.haushaltsbuch.finanzen.buchung;

/** Welcher Saldo eines Kontoauszugs ein {@link Saldo} ist. */
enum Saldoart {

	/** Kontostand am Ende des Tags vor dem ersten Tag des Auszugs. */
	ANFANGSSALDO,

	/** Kontostand am Ende des letzten Tags des Auszugs. */
	ENDSALDO

}
