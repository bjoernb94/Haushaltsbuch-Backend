package de.bochmann.haushaltsbuch.vertraege.vertrag;

import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Berechnungsangaben;

import java.util.UUID;

/**
 * Die Angaben zu einem Vertrag, aus denen er sich setzt ({@link Vertrag#setzen}), beim Anlegen wie beim Ändern
 * ({@code bearbeitung.Vertragsformular}). Bedeutung der Felder: {@code docs/api/vertraege.md}, Abschnitt „Vertrag
 * anlegen“; die für die Berechnung erbt es von {@link Berechnungsangaben}. Preise, Einmalkosten und Preissteigerung
 * baut der Vertrag selbst aus den Angaben ({@link VertragPreis#aus} usw.).
 */
public interface Vertragsangaben extends Berechnungsangaben {

	String anbieter();

	String bezeichnung();

	UUID kategorieId();

	String vertragsnummer();

	String waehrung();

	Zahlungsweg zahlungsweg();

	String anteilProzent();

	String preisgarantieBis();

	Boolean erinnerungSonderkuendigung();

	String notiz();

}
