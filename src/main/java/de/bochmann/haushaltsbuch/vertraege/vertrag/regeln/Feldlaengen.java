package de.bochmann.haushaltsbuch.vertraege.vertrag.regeln;

/**
 * Höchstlängen ({@code @Size(max = …)}) der Texte und Listen des Vertrags, an einer Stelle für Anlegen, Ändern und
 * Vorschau. Die Preise haben ihre eigene Grenze ({@link Preisangabe#HOECHSTENS}). Ob alle Anfragen die Grenzen gleich
 * prüfen, hält {@code VertragAnfragenTests} fest.
 */
public final class Feldlaengen {

	/** {@code anbieter}. */
	public static final int ANBIETER = 200;

	/** {@code bezeichnung} des Vertrags und der Einmalkosten. */
	public static final int BEZEICHNUNG = 200;

	public static final int VERTRAGSNUMMER = 100;

	public static final int NOTIZ = 1000;

	/** Einträge in {@code einmalkosten}. */
	public static final int EINMALKOSTEN = 100;

	/** Einträge in {@code unterbrechungen} (nur in der Vorschau, beim Ändern {@code unterbrechungIds}). */
	public static final int UNTERBRECHUNGEN = 100;

	private Feldlaengen() {
	}

}
