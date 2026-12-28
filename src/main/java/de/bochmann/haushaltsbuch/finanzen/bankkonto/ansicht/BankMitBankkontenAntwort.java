package de.bochmann.haushaltsbuch.finanzen.bankkonto.ansicht;

import de.bochmann.haushaltsbuch.finanzen.bank.BankAntwort;
import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Eine Bank mit ihren sichtbaren Bankkonten und der Zwischensumme für die Finanzübersicht (FÜ-1, FÜ-4). Reihenfolge
 * und Zwischensumme: {@code docs/api/finanzen.md}, Abschnitt „Bankkonten auflisten“.
 */
record BankMitBankkontenAntwort(BankAntwort bank, @Nullable Betrag zwischensumme, List<BankkontoAntwort> bankkonten) {
}
