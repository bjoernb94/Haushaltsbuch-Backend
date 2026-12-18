/**
 * Dezimalwerte in der API als Dezimal-String (ADR 0037): die Feldregel {@code @Dezimalzahl} für Anfragen, die Regeln
 * für Zahlen an Strings und die Ausgabe von {@code BigDecimal} in Antworten. Für alle Dezimalwerte, nicht nur Beträge;
 * was nur für Geld gilt (Stellen der Währung, {@code Preisbetrag}), steht in {@code shared.geld}.
 */
@NamedInterface("dezimal")
package de.bochmann.haushaltsbuch.shared.dezimal;

import org.springframework.modulith.NamedInterface;
