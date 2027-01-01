package de.bochmann.haushaltsbuch;

import de.bochmann.haushaltsbuch.shared.wechselkurse.FesteKurse;
import org.junit.jupiter.api.TestInstance;
import org.springframework.context.annotation.Import;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Test der Fachlogik eines Moduls (Services, Repositories): startet nur das Modul der Testklasse
 * ({@link ApplicationModuleTest}) und {@code shared}, mit Profil {@code dev} und PostgreSQL per
 * Testcontainers. Jedes Modul bekommt einen eigenen Spring-Kontext. Ebenso eingebunden ist der Kategorienkatalog
 * ({@code kategorien}), den mehrere Fachmodule mit echten Daten brauchen; ein Mock müsste in jedem Test den Katalog
 * nachbilden. Den Katalog eines Testhaushalts legt {@link TestKategorien#katalogAnlegen} an.
 * <p>
 * {@code shared} ist ausdrücklich eingebunden: Spring Modulith entfernt sonst alle Beans außerhalb
 * des getesteten Moduls, auch Konfiguration aus {@code shared} wie {@code FachdatenConfig}
 * (Auditing, Trennung der Haushalte) und das {@code Clock}-Bean. Beans anderer Module fehlen
 * weiterhin; braucht das Modul welche, schlägt der Start fehl, dann mit {@code @MockitoBean}
 * ersetzen. Fachmodule nutzen {@link FachmodulTest}, das die Schnittstelle von {@code shared}
 * ersetzt, die das Modul {@code haushalt} implementiert. Statt der EZB liefert {@link FesteKurse} die Wechselkurse.
 * <p>
 * {@code @ApplicationModuleTest} setzt (über {@code @ModuleSlicing}) {@code @TestInstance(PER_CLASS)}, dann
 * teilen sich alle Tests einer Klasse eine Instanz und damit ihre Felder (#59). Hier steht deshalb wieder
 * der Standard von JUnit, eine Instanz je Testmethode wie bei {@link IntegrationTest}; JUnit findet die
 * Annotation hier vor der aus Spring Modulith.
 * <p>
 * Der Health-Indikator {@code keycloak} der Gruppe {@code systemstatus} kommt aus dem Modul {@code anmeldung}, das hier
 * fehlt; deshalb prüft Boot die Mitglieder der Gruppe nicht ({@code validate-group-membership}).
 * <p>
 * Web- und Security-Tests (MockMvc, Filterkette) laufen dagegen mit {@link IntegrationTest}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ApplicationModuleTest(extraIncludes = {"shared", "kategorien"})
@TestInstance(TestInstance.Lifecycle.PER_METHOD)
@ActiveProfiles("dev")
@TestPropertySource(properties = {"management.endpoint.health.validate-group-membership=false",
		"haushaltsbuch.export.zeitplan=-", "haushaltsbuch.kontoimport.zeitplan=-",
		"haushaltsbuch.kontoimport.verfall-zeitplan=-"})
@Import({TestcontainersConfiguration.class, FesteKurse.class})
public @interface ModuleTest {

}
