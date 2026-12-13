package de.bochmann.haushaltsbuch.anmeldung.keycloak;

import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.Duration;

import static org.mockito.Mockito.when;

/**
 * Ersetzt das Lesen des Realms über die Admin API ({@link KeycloakRealm}) durch einen Mock, der vor jedem Test
 * {@link #SITZUNG_HOECHSTDAUER} liefert (wie der Realm-Import). Teil von
 * {@link de.bochmann.haushaltsbuch.IntegrationTest}; liegt hier, weil {@link KeycloakRealm} zu den Interna des Moduls gehört.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@MockitoBean(types = KeycloakRealm.class)
@ExtendWith(KeycloakRealmMock.Vorgabe.class)
public @interface KeycloakRealmMock {

	Duration SITZUNG_HOECHSTDAUER = Duration.ofHours(10);

	/** Spring setzt Mocks nach jedem Test zurück, daher vor jedem Test; ein Test kann mit {@code when(...)} abweichen. */
	class Vorgabe implements BeforeEachCallback {

		@Override
		public void beforeEach(ExtensionContext context) {
			var realm = SpringExtension.getApplicationContext(context).getBean(KeycloakRealm.class);
			when(realm.sitzungHoechstdauer()).thenReturn(SITZUNG_HOECHSTDAUER);
		}

	}

}
