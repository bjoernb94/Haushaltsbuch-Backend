package de.bochmann.haushaltsbuch.shared.fehler;

import jakarta.validation.metadata.ConstraintDescriptor;

import java.lang.annotation.Annotation;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * Die {@code parameter} einer Feldregel, aus denen die SPA ihren Text bildet: gleich im Feldfehler
 * ({@link FehlerBehandlung}) und in der OpenAPI ({@code x-regeln}), damit sie vorab dasselbe prüft wie das Backend.
 * <ul>
 *   <li>Regeln von Bean Validation: nur gesetzte Attribute, z.&nbsp;B. {@code min} bei {@code @Size(min = 8)};
 *   Standardwerte wie {@code max = Integer.MAX_VALUE} sagen nichts.</li>
 *   <li>Eigene Regeln: alle Attribute, denn ihre Standardwerte sind die Regel, z.&nbsp;B. {@code von} und {@code bis}
 *   bei {@code PlausiblesDatum}.</li>
 * </ul>
 */
public final class Regelparameter {

	/** Attribute jeder Constraint-Annotation, die für die Anzeige keine Rolle spielen. */
	private static final Set<String> KEINE_PARAMETER = Set.of("message", "groups", "payload");

	private static final String EIGENE = "de.bochmann.haushaltsbuch.";

	private Regelparameter() {
	}

	/** Name der Regel, wie er als {@code code} im Feldfehler steht, z.&nbsp;B. {@code Size}. */
	public static String code(ConstraintDescriptor<?> constraint) {
		return constraint.getAnnotation().annotationType().getSimpleName();
	}

	public static Map<String, Object> parameter(ConstraintDescriptor<?> constraint) {
		boolean eigene = constraint.getAnnotation().annotationType().getName().startsWith(EIGENE);
		Map<String, Object> parameter = new TreeMap<>();
		constraint.getAttributes().forEach((name, wert) -> {
			if (!KEINE_PARAMETER.contains(name)
					&& (eigene || !Objects.deepEquals(wert, standardwert(constraint.getAnnotation(), name)))) {
				parameter.put(name, wert);
			}
		});
		return parameter;
	}

	private static Object standardwert(Annotation annotation, String attribut) {
		try {
			return annotation.annotationType().getMethod(attribut).getDefaultValue();
		}
		catch (NoSuchMethodException e) {
			return null;
		}
	}

}
