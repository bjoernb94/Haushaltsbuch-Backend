package de.bochmann.haushaltsbuch.finanzen.bankkonto.ansicht;

import de.bochmann.haushaltsbuch.finanzen.bank.BankAntwort;
import java.util.List;

/**
 * Eine Bank mit ihren sichtbaren Bankkonten für die Finanzübersicht (FÜ-1). Reihenfolge:
 * {@code docs/api/finanzen.md}, Abschnitt „Bankkonten auflisten“.
 */
record BankMitBankkontenAntwort(BankAntwort bank, List<BankkontoAntwort> bankkonten) {
}
