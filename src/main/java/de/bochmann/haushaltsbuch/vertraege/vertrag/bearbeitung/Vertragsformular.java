package de.bochmann.haushaltsbuch.vertraege.vertrag.bearbeitung;

import de.bochmann.haushaltsbuch.vertraege.vertrag.Vertragsangaben;

import java.util.List;

/**
 * Die Felder der Dialoge „Vertrag anlegen“ ({@link VertragAnfrage}) und „Vertrag bearbeiten“
 * ({@link VertragAenderung}), als {@link Vertragsangaben} für den Vertrag.
 * <p>
 * {@code public}, obwohl nur dieses Paket es nutzt: Es engt die Typen von {@code preise}, {@code einmalkosten} und
 * {@code preissteigerung} auf die Anfragen ein. Ohne das beschreibt springdoc (ab 3.2.1, swagger-core 3) diese Felder
 * mit den Typen des öffentlichen {@code regeln.Berechnungsangaben}, also als leere Schemas {@code Preisangabe} usw.
 */
public interface Vertragsformular extends Vertragsangaben {

	@Override
	List<VertragPreisAnfrage> preise();

	@Override
	List<VertragEinmalkostenAnfrage> einmalkosten();

	@Override
	VertragPreissteigerungAnfrage preissteigerung();

}
