package de.bochmann.haushaltsbuch.shared.eingabe;

import org.springframework.boot.jackson.JacksonComponent;
import org.springframework.core.annotation.MergedAnnotations;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.BeanProperty;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.deser.jdk.StringDeserializer;
import tools.jackson.databind.deser.std.StdScalarDeserializer;

/**
 * Bereinigt alle Texte beim Lesen von JSON (ADR 0024): ohne Leerraum am Anfang und Ende, leere werden {@code null}.
 * Ausgenommen sind Felder mit {@link Unbereinigt}, auch über eine Feldregel, die es trägt (z.&nbsp;B. Datumswerte mit
 * {@code shared.zeit.Datum}, die kein Text sind). Gilt für den {@code JsonMapper} von Spring Boot, also für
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
		return feld != null && unbereinigt(feld) ? new Textbereinigung(false) : this;
	}

	/** Mit {@link Unbereinigt} oder einer Annotation, die es trägt, auch verschachtelt. */
	private static boolean unbereinigt(BeanProperty feld) {
		return feld.getMember().annotations().anyMatch(annotation -> annotation instanceof Unbereinigt
				|| MergedAnnotations.from(annotation.annotationType()).isPresent(Unbereinigt.class));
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
