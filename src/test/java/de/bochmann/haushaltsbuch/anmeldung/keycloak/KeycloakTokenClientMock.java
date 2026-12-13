package de.bochmann.haushaltsbuch.anmeldung.keycloak;

import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Ersetzt den Token-Endpunkt von Keycloak (Anmeldung, Erneuerung, Abmeldung) durch einen Mock.
 * Teil von {@link de.bochmann.haushaltsbuch.IntegrationTest}; liegt hier, weil
 * {@link KeycloakTokenClient} zu den Interna des Moduls gehört. Tests im Modul holen sich den Mock per
 * {@code @Autowired}, die anderer Module nutzen {@link de.bochmann.haushaltsbuch.anmeldung.GemockteAnmeldung}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@MockitoBean(types = KeycloakTokenClient.class)
public @interface KeycloakTokenClientMock {

}
