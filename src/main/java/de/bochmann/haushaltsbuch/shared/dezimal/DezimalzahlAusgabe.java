package de.bochmann.haushaltsbuch.shared.dezimal;

import org.springframework.boot.jackson.JacksonComponent;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ser.std.StdSerializer;

import java.math.BigDecimal;

/**
 * Schreibt jeden {@code BigDecimal} als Dezimal-String in kanonischer Form ({@link Dezimalzahlen#MUSTER}, ADR 0037):
 * {@code "1234.50"} statt {@code 1234.5}, ohne Exponent, mit den Nachkommastellen des Werts. Welche das sind, legt
 * der Ersteller der Antwort fest, bei Beträgen die der Währung ({@code shared.geld.Geld.fuerAusgabe}). Gilt
 * für den {@code JsonMapper} von Spring Boot, also für Response-Bodys.
 */
@JacksonComponent
class DezimalzahlAusgabe extends StdSerializer<BigDecimal> {

	DezimalzahlAusgabe() {
		super(BigDecimal.class);
	}

	@Override
	public void serialize(BigDecimal wert, JsonGenerator generator, SerializationContext context) {
		generator.writeString(wert.toPlainString());
	}

}
