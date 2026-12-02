package de.bochmann.haushaltsbuch.shared.eingabe;

import org.springframework.boot.jackson.JacksonComponent;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.BeanProperty;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.deser.jdk.StringDeserializer;
import tools.jackson.databind.deser.std.StdScalarDeserializer;

/**
 * Bereinigt alle Texte beim Lesen von JSON (ADR 0024): ohne Leerraum am Anfang und Ende, leere werden {@code null}.
 * Ausgenommen sind Felder mit {@link Unbereinigt}. Gilt für den {@code JsonMapper} von Spring Boot, also für
 * Request-Bodys.
 */
@JacksonComponent
class Textbereinigung extends StdScalarDeserializer<String> {

	Textbereinigung() {
		super(String.class);
	}

	@Override
	public ValueDeserializer<?> createContextual(DeserializationContext context, BeanProperty feld) {
		return feld != null && feld.getAnnotation(Unbereinigt.class) != null ? StringDeserializer.instance : this;
	}

	@Override
	public String deserialize(JsonParser parser, DeserializationContext context) {
		String text = StringDeserializer.instance.deserialize(parser, context);
		return text == null || text.isBlank() ? null : text.strip();
	}

}
