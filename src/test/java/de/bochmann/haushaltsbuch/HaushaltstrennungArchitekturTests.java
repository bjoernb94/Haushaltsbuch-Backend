package de.bochmann.haushaltsbuch;

import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import de.bochmann.haushaltsbuch.haushalt.HaushaltGeloescht;
import de.bochmann.haushaltsbuch.shared.export.Exportdatei;
import de.bochmann.haushaltsbuch.shared.export.Exportquelle;
import de.bochmann.haushaltsbuch.shared.fachdaten.FachEntity;
import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltKontext;
import de.bochmann.haushaltsbuch.shared.fachdaten.OhneHaushaltstrennung;
import de.bochmann.haushaltsbuch.shared.fachdaten.WechseltHaushalt;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import org.flywaydb.core.Flyway;
import org.hibernate.annotations.TenantId;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.function.Predicate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.sql.DataSource;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Erzwingt die automatische Trennung der Haushalte ({@code docs/entwicklung.md} „Trennung der Haushalte“):
 * <ol>
 *   <li>Eine Entity mit eigener {@code haushalt_id} erbt von {@link FachEntity} oder trägt
 *   {@link OhneHaushaltstrennung}. Join-Spalten von {@code @CollectionTable}s zählen nicht: Bei {@code Haushalt}
 *   ist {@code haushalt_id} der Besitzer, nicht der Mandant.</li>
 *   <li>Eine Unterklasse von {@link FachEntity} deklariert keine eigene {@code haushalt_id} und keine
 *   {@link TenantId}.</li>
 *   <li>{@link HaushaltKontext#fuer} wird nur in {@code shared.fachdaten} oder in Klassen mit
 *   {@link WechseltHaushalt} aufgerufen (auch in deren Lambdas und inneren Klassen).</li>
 *   <li>Jede Tabelle mit Spalte {@code haushalt_id} gehört zu einer Entity nach Regel 1, außer den Tabellen in
 *   {@link #BESITZER_TABELLEN}. So fällt auch eine Tabelle ohne Entity auf, etwa nur per nativem SQL genutzt.</li>
 *   <li>Jedes Modul außer {@code haushalt}, das Haushaltsdaten hat (Entity nach Regel 1), löscht sie mit dem
 *   Haushalt: Es hat eine Methode mit {@code @EventListener} für {@link HaushaltGeloescht}
 *   ({@code docs/entwicklung.md} „Ereignisse zwischen Modulen“). Ob sie alles löscht, prüft der Modultest des
 *   Moduls.</li>
 *   <li>Jedes dieser Module liefert seine Daten für den Datenexport: Es hat eine {@link Exportquelle} als Bean
 *   ({@code docs/entwicklung.md} „Datenexport“).</li>
 * </ol>
 * Regeln 1–3, 5 und 6 lesen nur die Klassen aus {@code src/main} (ArchUnit, ohne Spring-Kontext); Tests rufen
 * {@code fuer} frei auf. Regel 4 migriert wie {@link DatenmodellExportTests} eine eigene Datenbank mit den
 * Migrationen aus {@code src/main}. Die Beispielklassen unten prüfen, dass die Regeln Verstöße auch finden; sie
 * tragen kein {@code @Entity}, sonst würde Hibernate sie in den Spring-Tests mit einlesen.
 */
class HaushaltstrennungArchitekturTests {

	private static final String SPALTE = "haushalt_id";

	private static final String FELD = "haushaltId";

	/**
	 * Tabellen, in denen {@code haushalt_id} auf den Besitzer verweist statt die Zeilen zu trennen: die
	 * {@code @CollectionTable}s von {@code Haushalt} selbst. Eine neue Tabelle hier nur mit diesem Grund eintragen.
	 */
	private static final Set<String> BESITZER_TABELLEN = Set.of("haushalt_mitglied", "haushalt_komponente");

	private static final JavaClasses KLASSEN = new ClassFileImporter()
			.withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
			.importPackages(HaushaltsbuchBackendApplication.class.getPackageName());

	static final ArchCondition<JavaClass> TRENNT_HAUSHALTE = new ArchCondition<>(
			"von FachEntity erben oder @OhneHaushaltstrennung mit Begründung tragen, wenn sie haushalt_id haben") {

		@Override
		public void check(JavaClass klasse, ConditionEvents ereignisse) {
			Optional<OhneHaushaltstrennung> ausnahme = klasse.tryGetAnnotationOfType(OhneHaushaltstrennung.class);
			if (ausnahme.isPresent() && ausnahme.get().value().isBlank()) {
				ereignisse.add(SimpleConditionEvent.violated(klasse,
						klasse.getName() + ": @OhneHaushaltstrennung braucht eine Begründung"));
			}
			if (!hatEigeneHaushaltId(klasse) || klasse.isAssignableTo(FachEntity.class) || ausnahme.isPresent()) {
				return;
			}
			ereignisse.add(SimpleConditionEvent.violated(klasse, klasse.getName() + " hat " + SPALTE
					+ ", erbt aber nicht von FachEntity und trägt kein @OhneHaushaltstrennung"));
		}

	};

	static final ArchCondition<JavaClass> KEINE_EIGENE_HAUSHALT_ID = new ArchCondition<>(
			"keine eigene haushalt_id und keine @TenantId deklarieren") {

		@Override
		public void check(JavaClass klasse, ConditionEvents ereignisse) {
			if (hatEigeneHaushaltId(klasse)) {
				ereignisse.add(SimpleConditionEvent.violated(klasse,
						klasse.getName() + " deklariert " + SPALTE + " selbst; die kommt aus FachEntity"));
			}
			boolean tenantId = klasse.getFields().stream().anyMatch(f -> f.isAnnotatedWith(TenantId.class))
					|| klasse.getMethods().stream().anyMatch(m -> m.isAnnotatedWith(TenantId.class));
			if (tenantId) {
				ereignisse.add(SimpleConditionEvent.violated(klasse,
						klasse.getName() + " deklariert eine eigene @TenantId; die kommt aus FachEntity"));
			}
		}

	};

	static final ArchCondition<JavaClass> WECHSELT_HAUSHALT_NUR_MIT_ANNOTATION = new ArchCondition<>(
			"HaushaltKontext.fuer nur aufrufen, wenn sie @WechseltHaushalt mit Begründung tragen") {

		@Override
		public void check(JavaClass klasse, ConditionEvents ereignisse) {
			if (klasse.getPackageName().equals(HaushaltKontext.class.getPackageName())) {
				return;
			}
			Optional<WechseltHaushalt> erlaubnis = erlaubnis(klasse);
			if (erlaubnis.isPresent() && erlaubnis.get().value().isBlank()) {
				ereignisse.add(SimpleConditionEvent.violated(klasse,
						klasse.getName() + ": @WechseltHaushalt braucht eine Begründung"));
			}
			if (erlaubnis.isPresent()) {
				return;
			}
			Stream.concat(klasse.getMethodCallsFromSelf().stream(), klasse.getMethodReferencesFromSelf().stream())
					.filter(zugriff -> zugriff.getTargetOwner().isEquivalentTo(HaushaltKontext.class)
							&& zugriff.getName().equals("fuer"))
					.map(JavaAccess::getDescription)
					.forEach(aufruf -> ereignisse.add(SimpleConditionEvent.violated(klasse,
							aufruf + "; die Klasse braucht @WechseltHaushalt")));
		}

	};

	private static final ArchRule ENTITIES_TRENNEN_HAUSHALTE = classes()
			.that().areAnnotatedWith(Entity.class)
			.should(TRENNT_HAUSHALTE);

	private static final ArchRule FACH_ENTITIES_OHNE_EIGENE_HAUSHALT_ID = classes()
			.that().areAssignableTo(FachEntity.class)
			.and().doNotHaveFullyQualifiedName(FachEntity.class.getName())
			.should(KEINE_EIGENE_HAUSHALT_ID);

	private static final ArchRule HAUSHALT_WECHSELN_NUR_MIT_ANNOTATION = classes()
			.should(WECHSELT_HAUSHALT_NUR_MIT_ANNOTATION);

	@Test
	void entitiesMitHaushaltIdTrennenHaushalte() {
		ENTITIES_TRENNEN_HAUSHALTE.check(KLASSEN);
	}

	@Test
	void fachEntitiesDeklarierenKeineEigeneHaushaltId() {
		FACH_ENTITIES_OHNE_EIGENE_HAUSHALT_ID.check(KLASSEN);
	}

	@Test
	void haushaltWechselnNurMitAnnotation() {
		HAUSHALT_WECHSELN_NUR_MIT_ANNOTATION.check(KLASSEN);
	}

	@Test
	void jedesModulMitHaushaltsdatenLoeschtSieMitDemHaushalt() {
		pruefeLoeschungMitHaushalt(KLASSEN, HaushaltstrennungArchitekturTests::fachmodul);
	}

	@Test
	void jedesModulMitHaushaltsdatenLiefertSieFuerDenExport() {
		pruefeExport(KLASSEN, HaushaltstrennungArchitekturTests::fachmodul);
	}

	@Test
	void jedeTabelleMitHaushaltIdGehoertZuEinerGetrenntenEntity() {
		DataSource datenbank = TestcontainersConfiguration.neueDatenbank("haushaltstrennung");
		Flyway.configure()
				.dataSource(datenbank)
				.locations("filesystem:src/main/resources/db/migration")
				.load()
				.migrate();
		Set<String> tabellen = new TreeSet<>(new JdbcTemplate(datenbank).queryForList("""
				SELECT table_name FROM information_schema.columns
				WHERE table_schema = 'public' AND column_name = ?
				""", String.class, SPALTE));
		Map<String, JavaClass> entityJeTabelle = KLASSEN.stream()
				.filter(klasse -> klasse.isAnnotatedWith(Entity.class))
				.collect(Collectors.toMap(HaushaltstrennungArchitekturTests::tabelle, Function.identity()));

		assertThat(tabellen).as("Besitzer-Tabellen mit %s", SPALTE).containsAll(BESITZER_TABELLEN);
		assertThat(tabellen).filteredOn(tabelle -> !BESITZER_TABELLEN.contains(tabelle))
				.allSatisfy(tabelle -> {
					JavaClass entity = entityJeTabelle.get(tabelle);
					assertThat(entity).as("Entity zur Tabelle %s mit %s", tabelle, SPALTE).isNotNull();
					assertThat(entity.isAssignableTo(FachEntity.class)
							|| entity.isAnnotatedWith(OhneHaushaltstrennung.class))
							.as("%s (Tabelle %s) erbt von FachEntity oder trägt @OhneHaushaltstrennung",
									entity.getName(), tabelle)
							.isTrue();
				});
	}

	@Test
	void regelnFindenVerstoesse() {
		assertThatThrownBy(() -> pruefe(TRENNT_HAUSHALTE, OhneTrennung.class, MitSpalteOhneTrennung.class))
				.hasMessageContaining(OhneTrennung.class.getName())
				.hasMessageContaining(MitSpalteOhneTrennung.class.getName());
		assertThatThrownBy(() -> pruefe(TRENNT_HAUSHALTE, AusnahmeOhneBegruendung.class))
				.hasMessageContaining("braucht eine Begründung");
		assertThatThrownBy(() -> pruefe(KEINE_EIGENE_HAUSHALT_ID, FachEntityMitHaushaltId.class))
				.hasMessageContaining("deklariert " + SPALTE + " selbst");
		assertThatThrownBy(() -> pruefe(KEINE_EIGENE_HAUSHALT_ID, FachEntityMitTenantId.class))
				.hasMessageContaining("eigene @TenantId");
		assertThatThrownBy(() -> pruefe(WECHSELT_HAUSHALT_NUR_MIT_ANNOTATION, WechseltOhneAnnotation.class,
				WechseltPerReferenz.class))
				.hasMessageContaining(WechseltOhneAnnotation.class.getName())
				.hasMessageContaining(WechseltPerReferenz.class.getName());
	}

	@Test
	void regelnLassenErlaubtesDurch() {
		assertThatCode(() -> pruefe(TRENNT_HAUSHALTE, Getrennt.class, MitAusnahme.class, OhneHaushalt.class))
				.doesNotThrowAnyException();
		assertThatCode(() -> pruefe(KEINE_EIGENE_HAUSHALT_ID, Getrennt.class)).doesNotThrowAnyException();
		assertThatCode(() -> pruefe(WECHSELT_HAUSHALT_NUR_MIT_ANNOTATION, WechseltMitAnnotation.class,
				WechseltMitAnnotation.Innen.class)).doesNotThrowAnyException();
	}

	@Test
	void loeschregelFindetModuleOhneListener() {
		assertThatThrownBy(() -> pruefeLoeschungMitHaushalt(
				new ClassFileImporter().importClasses(ModulOhneListener.Buchung.class,
						ModulOhneListener.Konto.class, ModulMitGemischterTabelle.Kategorie.class,
						ModulMitFalschemListener.Buchung.class, ModulMitFalschemListener.Loeschung.class),
				HaushaltstrennungArchitekturTests::beispielmodul))
				.hasMessageContaining("Modul ModulOhneListener hat Haushaltsdaten (Buchung, Konto), aber keinen "
						+ "@EventListener für HaushaltGeloescht")
				.hasMessageContaining("Modul ModulMitGemischterTabelle hat Haushaltsdaten (Kategorie)")
				.hasMessageContaining("Modul ModulMitFalschemListener hat Haushaltsdaten (Buchung)");
	}

	@Test
	void loeschregelLaesstModuleMitListenerDurch() {
		assertThatCode(() -> pruefeLoeschungMitHaushalt(
				new ClassFileImporter().importClasses(ModulMitListener.Buchung.class,
						ModulMitListener.Loeschung.class, ModulOhneHaushaltsdaten.Profil.class),
				HaushaltstrennungArchitekturTests::beispielmodul))
				.doesNotThrowAnyException();
	}

	@Test
	void exportregelFindetModuleOhneExportquelle() {
		assertThatThrownBy(() -> pruefeExport(
				new ClassFileImporter().importClasses(ModulMitListener.Buchung.class, ModulMitListener.Loeschung.class,
						ModulMitExportOhneBean.Buchung.class, ModulMitExportOhneBean.Export.class),
				HaushaltstrennungArchitekturTests::beispielmodul))
				.hasMessageContaining("Modul ModulMitListener hat Haushaltsdaten (Buchung), aber keine Exportquelle")
				.hasMessageContaining("Modul ModulMitExportOhneBean hat Haushaltsdaten (Buchung)");
		assertThatCode(() -> pruefeExport(
				new ClassFileImporter().importClasses(ModulMitExport.Buchung.class, ModulMitExport.Export.class,
						ModulOhneHaushaltsdaten.Profil.class),
				HaushaltstrennungArchitekturTests::beispielmodul))
				.doesNotThrowAnyException();
	}

	/** Regel 5: Jedes Modul mit Haushaltsdaten hat einen {@code @EventListener} für {@link HaushaltGeloescht}. */
	static void pruefeLoeschungMitHaushalt(JavaClasses klassen, Function<JavaClass, @Nullable String> modul) {
		pruefeModuleMitHaushaltsdaten(klassen, modul,
				klasse -> klasse.getMethods().stream().anyMatch(HaushaltstrennungArchitekturTests::loeschtMitHaushalt),
				"keinen @EventListener für HaushaltGeloescht; siehe docs/entwicklung.md, Ereignisse zwischen Modulen");
	}

	/** Regel 6: Jedes Modul mit Haushaltsdaten hat eine {@link Exportquelle} als Bean. */
	static void pruefeExport(JavaClasses klassen, Function<JavaClass, @Nullable String> modul) {
		pruefeModuleMitHaushaltsdaten(klassen, modul,
				klasse -> klasse.isAssignableTo(Exportquelle.class) && klasse.isMetaAnnotatedWith(Component.class),
				"keine Exportquelle als Bean; siehe docs/entwicklung.md, Datenexport");
	}

	/**
	 * Jedes Modul mit Haushaltsdaten hat eine Klasse, die {@code erfuellt}. Klassen, für die {@code modul}
	 * {@code null} liefert, gehören zu keinem geprüften Modul.
	 */
	private static void pruefeModuleMitHaushaltsdaten(JavaClasses klassen, Function<JavaClass, @Nullable String> modul,
			Predicate<JavaClass> erfuellt, String fehlt) {
		Map<String, Set<String>> datenJeModul = new TreeMap<>();
		Set<String> erfuellteModule = new TreeSet<>();
		for (JavaClass klasse : klassen) {
			String name = modul.apply(klasse);
			if (name == null) {
				continue;
			}
			if (hatHaushaltsdaten(klasse)) {
				datenJeModul.computeIfAbsent(name, n -> new TreeSet<>()).add(klasse.getSimpleName());
			}
			if (erfuellt.test(klasse)) {
				erfuellteModule.add(name);
			}
		}
		List<String> verstoesse = datenJeModul.entrySet().stream()
				.filter(eintrag -> !erfuellteModule.contains(eintrag.getKey()))
				.map(eintrag -> "Modul %s hat Haushaltsdaten (%s), aber %s"
						.formatted(eintrag.getKey(), String.join(", ", eintrag.getValue()), fehlt))
				.toList();
		if (!verstoesse.isEmpty()) {
			throw new AssertionError(String.join("\n", verstoesse));
		}
	}

	/** Eine Entity nach Regel 1; {@code @Entity} wird nicht verlangt, damit die Beispielklassen ohne auskommen. */
	private static boolean hatHaushaltsdaten(JavaClass klasse) {
		return !klasse.isEquivalentTo(FachEntity.class) && klasse.isAssignableTo(FachEntity.class)
				|| klasse.isAnnotatedWith(OhneHaushaltstrennung.class) && hatEigeneHaushaltId(klasse);
	}

	private static boolean loeschtMitHaushalt(JavaMethod methode) {
		return methode.isAnnotatedWith(EventListener.class)
				&& methode.getRawParameterTypes().size() == 1
				&& methode.getRawParameterTypes().get(0).isEquivalentTo(HaushaltGeloescht.class);
	}

	/**
	 * Das Modul, also das erste Paket unter dem Wurzelpaket; {@code null} für Klassen im Wurzelpaket und für
	 * {@code haushalt}, das {@link HaushaltGeloescht} veröffentlicht und den Haushalt selbst löscht.
	 */
	private static @Nullable String fachmodul(JavaClass klasse) {
		String wurzel = HaushaltsbuchBackendApplication.class.getPackageName() + ".";
		if (!klasse.getPackageName().startsWith(wurzel)) {
			return null;
		}
		String modul = klasse.getPackageName().substring(wurzel.length()).split("\\.")[0];
		return modul.equals(fachmodul(HaushaltGeloescht.class.getPackageName())) ? null : modul;
	}

	private static String fachmodul(String paket) {
		return paket.substring(paket.lastIndexOf('.') + 1);
	}

	/** In den Beispielen ist das Modul die umschließende Klasse. */
	private static @Nullable String beispielmodul(JavaClass klasse) {
		return klasse.getEnclosingClass().map(JavaClass::getSimpleName).orElse(null);
	}

	private static void pruefe(ArchCondition<JavaClass> bedingung, Class<?>... klassen) {
		classes().should(bedingung).check(new ClassFileImporter().importClasses(klassen));
	}

	private static boolean hatEigeneHaushaltId(JavaClass klasse) {
		return klasse.getFields().stream().anyMatch(HaushaltstrennungArchitekturTests::istHaushaltId);
	}

	private static boolean istHaushaltId(JavaField feld) {
		return feld.getName().equals(FELD)
				|| feld.tryGetAnnotationOfType(Column.class).map(Column::name).filter(SPALTE::equalsIgnoreCase)
				.isPresent()
				|| feld.tryGetAnnotationOfType(JoinColumn.class).map(JoinColumn::name).filter(SPALTE::equalsIgnoreCase)
				.isPresent();
	}

	/** Die Annotation der Klasse oder einer umschließenden (Lambdas liegen ohnehin in der Klasse selbst). */
	private static Optional<WechseltHaushalt> erlaubnis(JavaClass klasse) {
		Optional<WechseltHaushalt> erlaubnis = klasse.tryGetAnnotationOfType(WechseltHaushalt.class);
		if (erlaubnis.isPresent()) {
			return erlaubnis;
		}
		return klasse.getEnclosingClass().flatMap(HaushaltstrennungArchitekturTests::erlaubnis);
	}

	/** {@code @Table(name)}, sonst wie Spring Boots Namensstrategie aus dem Entity-Namen. */
	private static String tabelle(JavaClass entity) {
		String name = entity.tryGetAnnotationOfType(Table.class).map(Table::name).filter(n -> !n.isEmpty())
				.orElseGet(() -> Optional.of(entity.getAnnotationOfType(Entity.class).name())
						.filter(n -> !n.isEmpty()).orElse(entity.getSimpleName()));
		return name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
	}

	// Beispielklassen für die Regeln, bewusst ohne @Entity (siehe Klassenkommentar).

	static class OhneTrennung {

		UUID haushaltId;

	}

	static class MitSpalteOhneTrennung {

		@Column(name = "haushalt_id")
		UUID besitzer;

	}

	@OhneHaushaltstrennung(" ")
	static class AusnahmeOhneBegruendung {

		UUID haushaltId;

	}

	@OhneHaushaltstrennung("Beispiel")
	static class MitAusnahme {

		UUID haushaltId;

	}

	static class OhneHaushalt {

		UUID nutzerId;

	}

	static class Getrennt extends FachEntity {

	}

	static class FachEntityMitHaushaltId extends FachEntity {

		@Column(name = "haushalt_id", insertable = false, updatable = false)
		UUID haushalt;

	}

	static class FachEntityMitTenantId extends FachEntity {

		@TenantId
		UUID mandant;

	}

	static class WechseltOhneAnnotation {

		void arbeit() {
			HaushaltKontext.fuer(UUID.randomUUID(), () -> null);
		}

	}

	static class WechseltPerReferenz {

		void arbeit() {
			BiFunction<UUID, Supplier<Object>, Object> wechsel = HaushaltKontext::fuer;
			wechsel.apply(UUID.randomUUID(), () -> null);
		}

	}

	static class ModulOhneListener {

		static class Buchung extends FachEntity {

		}

		static class Konto extends FachEntity {

		}

	}

	static class ModulMitGemischterTabelle {

		@OhneHaushaltstrennung("Beispiel")
		static class Kategorie {

			UUID haushaltId;

		}

	}

	static class ModulMitFalschemListener {

		static class Buchung extends FachEntity {

		}

		static class Loeschung {

			@EventListener
			void haushaltGeloescht(Object ereignis) {
			}

		}

	}

	static class ModulMitListener {

		static class Buchung extends FachEntity {

		}

		static class Loeschung {

			@EventListener
			void haushaltGeloescht(HaushaltGeloescht ereignis) {
			}

		}

	}

	static class ModulMitExportOhneBean {

		static class Buchung extends FachEntity {

		}

		static class Export implements Exportquelle {

			@Override
			public List<Exportdatei> dateien(UUID haushaltId, UUID nutzerId) {
				return List.of();
			}

		}

	}

	/** Abstrakt, damit der Component-Scan der Spring-Tests das Beispiel nicht als Bean anlegt. */
	static class ModulMitExport {

		static class Buchung extends FachEntity {

		}

		@Component
		abstract static class Export implements Exportquelle {

		}

	}

	static class ModulOhneHaushaltsdaten {

		static class Profil {

			UUID nutzerId;

		}

	}

	@WechseltHaushalt("Beispiel")
	static class WechseltMitAnnotation {

		void arbeit() {
			HaushaltKontext.fuer(UUID.randomUUID(), () -> null);
		}

		class Innen {

			void arbeit() {
				HaushaltKontext.fuer(UUID.randomUUID(), () -> null);
			}

		}

	}

}
