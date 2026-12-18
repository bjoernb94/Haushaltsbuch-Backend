package de.bochmann.haushaltsbuch.shared.eingabe;

import org.springframework.boot.jackson.JacksonComponent;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.BeanProperty;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.deser.jdk.StringDeserializer;
import tools.jackson.databind.deser.std.StdScalarDeserializer;

/**
 * Bereinigt alle Texte beim Lesen von JSON (ADR 0024): ohne Leerraum am Anfang und Ende, leere werden {@code null}.
 * Ausgenommen sind Felder mit {@link Unbereinigt}. Gilt für den {@code JsonMapper} von Spring Boot, also für
 * Request-Bodys.
 * <p>
 * Ein Text ist immer ein JSON-String: Eine Zahl oder ein Wahrheitswert in einem Textfeld macht die Anfrage unlesbar
 * ({@code ANFRAGE_UNGUELTIG}), statt still zum Text zu werden. Wichtig für Dezimalwerte, die als Dezimal-String kommen
 * müssen (ADR 0037): {@code 12.5} statt {@code "12.50"} wäre sonst wieder eine Gleitkommazahl.
 */
@JacksonComponent
class Textbereinigung extends StdScalarDeserializer<String> {

	private final boolean bereinigen;

	Textbereinigung() {
		this(true);
	}

	private Textbereinigung(boolean bereinigen) {
		super(String.class);
		this.bereinigen = bereinigen;
	}

	@Override
	public ValueDeserializer<?> createContextual(DeserializationContext context, BeanProperty feld) {
		return feld != null && feld.getAnnotation(Unbereinigt.class) != null ? new Textbereinigung(false) : this;
	}

	@Override
	public String deserialize(JsonParser parser, DeserializationContext context) {
		JsonToken token = parser.currentToken();
		if (token.isNumeric() || token.isBoolean()) {
			return (String) context.handleUnexpectedToken(String.class, parser);
		}
		String text = StringDeserializer.instance.deserialize(parser, context);
		if (!bereinigen) {
			return text;
		}
		return text == null || text.isBlank() ? null : text.strip();
	}

}
