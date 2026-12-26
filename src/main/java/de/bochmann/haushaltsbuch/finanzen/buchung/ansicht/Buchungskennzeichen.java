package de.bochmann.haushaltsbuch.finanzen.buchung.ansicht;

/** Das Label einer Buchung in der Liste (KO-4); Buchungen aus einem Auszug haben keins. */
public enum Buchungskennzeichen {

	/** Von Hand, an einem Tag ohne Auszug, z.&nbsp;B. nach dem letzten. */
	VON_HAND_ERFASST,

	/** Von Hand, an einem Tag, den ein Auszug abdeckt, ohne darin zu stehen. */
	NOCH_NICHT_IM_AUSZUG,

	/** Anfangsbestand oder Ausgleich. */
	AUTOMATISCH_BERECHNET

}
