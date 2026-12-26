package de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt;

/**
 * Zustand eines Kontoimports; Bedeutung und Übergänge: {@code docs/api/finanzen.md}, Abschnitt „Kontoimport“. Liegt
 * hier und nicht beim Kontoimport, weil das Bankkonto seinen offenen Import mit Zustand nennt ({@link Importabfrage}).
 */
public enum Importzustand {

	/** Dateien werden hochgeladen; auch nach einer Datei eines anderen Kontos (LE-4). */
	HOCHLADEN,

	/** Der Job liest die Dateien. */
	LESEN,

	/** Gelesen, die Vorschau wartet auf die Prüfung. */
	PRUEFEN,

	/** Das Lesen ist an etwas anderem als einer Datei gescheitert, auch nach den Wiederholungen. */
	FEHLGESCHLAGEN,

	/** Bestätigt; die Buchungen stehen im Konto. */
	UEBERNOMMEN;

	/** Noch nicht übernommen: Davon gibt es höchstens einen je Konto (LE-5). */
	public boolean offen() {
		return this != UEBERNOMMEN;
	}

}
