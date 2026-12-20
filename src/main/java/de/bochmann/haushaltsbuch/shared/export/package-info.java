/**
 * Datenexport (ADR 0041): Jedes Modul mit Daten eines Haushalts liefert seine Dateien über
 * {@link de.bochmann.haushaltsbuch.shared.export.Exportquelle}; das Modul {@code nutzer} baut daraus das ZIP.
 */
@NamedInterface("export")
package de.bochmann.haushaltsbuch.shared.export;

import org.springframework.modulith.NamedInterface;
