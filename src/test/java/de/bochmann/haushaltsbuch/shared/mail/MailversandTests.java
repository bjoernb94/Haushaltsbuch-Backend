package de.bochmann.haushaltsbuch.shared.mail;

import com.fasterxml.jackson.annotation.JsonProperty;
import de.bochmann.haushaltsbuch.ComposeImages;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * Mailversand mit der echten {@code application.yml} gegen Mailpit im Testcontainer (Image aus {@code compose.yaml}).
 * Nur die Beans für den Versand statt eines weiteren Kontexts der ganzen Anwendung.
 */
class MailversandTests {

	private static final String EMPFAENGER = "erika@example.org";

	private static final GenericContainer<?> MAILPIT = new GenericContainer<>(ComposeImages.ausEntwicklung("mailpit"))
			.withExposedPorts(1025, 8025)
			.waitingFor(Wait.forHttp("/readyz").forPort(8025));

	private static RestClient api;

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
			.withInitializer(new ConfigDataApplicationContextInitializer())
			.withConfiguration(AutoConfigurations.of(PropertyPlaceholderAutoConfiguration.class,
					MailSenderAutoConfiguration.class))
			.withUserConfiguration(MailConfig.class);

	private final ApplicationContextRunner dev = runner.withPropertyValues("spring.profiles.active=dev");

	@BeforeAll
	static void mailpitStarten() {
		MAILPIT.start();
		api = RestClient.create("http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(8025) + "/api/v1");
	}

	@BeforeEach
	void postfachLeeren() {
		api.delete().uri("/messages").retrieve().toBodilessEntity();
	}

	@Test
	void verschicktAufDeutschMitAnhang() {
		// Binär wie ein ZIP: Bei Texten (text/*) ändert der Versand die Zeilenenden in CRLF.
		byte[] inhalt = {'P', 'K', 3, 4, 0, '\n', '\r', -1};

		senden(mailpit(), mail(EMPFAENGER, Locale.GERMAN, "Erika Müller",
				List.of(new Anhang("übersicht.zip", "application/zip", inhalt))));

		Nachricht nachricht = einzigeNachricht();
		assertThat(nachricht.betreff()).isEqualTo("Testmail für Erika Müller");
		assertThat(nachricht.text().replace("\r\n", "\n"))
				.startsWith("Hallo Erika Müller,\n\ndiese Mail prüft den Versand: äöüß €.");
		assertThat(nachricht.html()).contains("<p>Hallo Erika Müller,</p>", "äöüß €");
		assertThat(nachricht.von()).isEqualTo(new Adresse("Haushaltsbuch", "haushaltsbuch@example.org"));
		assertThat(nachricht.an()).extracting(Adresse::adresse).containsExactly(EMPFAENGER);
		assertThat(nachricht.anhaenge()).singleElement().satisfies(anhang -> {
			assertThat(anhang.dateiname()).isEqualTo("übersicht.zip");
			assertThat(anhang.typ()).isEqualTo("application/zip");
			assertThat(api.get().uri("/message/{id}/part/{teil}", nachricht.id(), anhang.teil())
					.retrieve().body(byte[].class)).isEqualTo(inhalt);
		});
	}

	@Test
	void verschicktAufEnglischOhneAnhang() {
		senden(mailpit(), mail(EMPFAENGER, Locale.ENGLISH, "Erika", List.of()));

		Nachricht nachricht = einzigeNachricht();
		assertThat(nachricht.betreff()).isEqualTo("Test mail for Erika");
		assertThat(nachricht.text()).startsWith("Hello Erika,");
		assertThat(nachricht.anhaenge()).isEmpty();
	}

	/** Die Mail mit dem Datenexport, wie sie ankommt: Textfassung, HTML mit eingebettetem Logo und der Anhang. */
	@Test
	void datenexportMitLogoUndAnhang() {
		senden(mailpit(), new Mail(EMPFAENGER, "datenexport", Locale.GERMAN,
				Map.of("vorname", "Erika", "dateiname", "haushaltsbuch-export-2026-12-20.zip"),
				List.of(new Anhang("haushaltsbuch-export-2026-12-20.zip", "application/zip", new byte[]{'P', 'K'}))));

		Nachricht nachricht = einzigeNachricht();
		assertThat(nachricht.betreff()).isEqualTo("Dein Datenexport aus dem Haushaltsbuch");
		assertThat(nachricht.text()).contains("Hallo Erika,", "haushaltsbuch-export-2026-12-20.zip");
		assertThat(nachricht.html()).contains("Hallo Erika,", "cid:logo").doesNotContain("http://", "https://");
		assertThat(nachricht.eingebettet()).singleElement()
				.satisfies(logo -> assertThat(logo.typ()).isEqualTo("image/png"));
		assertThat(nachricht.anhaenge()).singleElement()
				.satisfies(anhang -> assertThat(anhang.typ()).isEqualTo("application/zip"));
	}

	@Test
	void schicktOhneStarttlsNichtsWennEsPflichtIst() {
		scheitert(mailpit().withPropertyValues("spring.mail.properties.mail.smtp.starttls.required=true"), EMPFAENGER);

		assertThat(postfach().nachrichten()).isEmpty();
	}

	@Test
	void prodVerschicktAnMailpitOhneStarttlsPflicht() {
		senden(prod().withPropertyValues("MAIL_HOST=" + MAILPIT.getHost(), "MAIL_PORT=" + MAILPIT.getMappedPort(1025),
				"MAIL_STARTTLS_PFLICHT=false"), mail(EMPFAENGER, Locale.GERMAN, "Erika", List.of()));

		assertThat(einzigeNachricht().von().adresse()).isEqualTo("absender@example.org");
	}

	@ParameterizedTest
	@ValueSource(strings = {"geheim@@example.org", "geheim@example.org, zweite@example.org"})
	void ungueltigeAdresseStehtNichtInDerMeldung(String adresse) {
		scheitert(mailpit(), adresse);
	}

	@Test
	void mailserverNichtErreichbar() throws IOException {
		int port;
		try (ServerSocket frei = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
			port = frei.getLocalPort();
		}
		scheitert(dev.withPropertyValues("MAIL_PORT=" + port), EMPFAENGER);
	}

	/** Der Server nimmt die Verbindung an, antwortet aber nie. */
	@Test
	void mailserverHaengt() throws IOException {
		try (ServerSocket stumm = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
			assertTimeoutPreemptively(Duration.ofSeconds(8), () -> scheitert(dev.withPropertyValues(
					"MAIL_HOST=" + stumm.getInetAddress().getHostAddress(), "MAIL_PORT=" + stumm.getLocalPort(),
					"spring.mail.properties.mail.smtp.timeout=200"), EMPFAENGER));
		}
	}

	@Test
	void alleTimeoutsSindGesetzt() {
		dev.run(context -> assertThat(Stream.of("connectiontimeout", "timeout", "writetimeout")
				.map(name -> context.getEnvironment().getProperty("spring.mail.properties.mail.smtp." + name)))
				.containsExactly("5000", "10000", "10000"));
	}

	@Test
	void prodStartetMitAllenAngaben() {
		prod().run(context -> assertThat(context).hasSingleBean(Mailversand.class));
	}

	@ParameterizedTest
	@ValueSource(strings = {"MAIL_HOST", "MAIL_PORT", "MAIL_USERNAME", "MAIL_PASSWORD", "MAIL_ABSENDER",
			"MAIL_STARTTLS_PFLICHT"})
	void prodStartetNichtOhne(String variable) {
		runner.withPropertyValues("spring.profiles.active=prod")
				.withPropertyValues(prodAngaben().filter(angabe -> !angabe.startsWith(variable + "="))
						.toArray(String[]::new))
				.run(context -> assertThat(context).hasFailed().getFailure()
						.hasStackTraceContaining(variable));
	}

	/**
	 * Von Hand, im Build übersprungen: schickt eine Mail wie das Backend im Profil {@code dev}, also an Mailpit aus
	 * {@code compose.yaml} (docs/betrieb.md, Mailversand).
	 */
	@Test
	@EnabledIfEnvironmentVariable(named = "MAIL_HANDTEST_AN", matches = ".+")
	void handtest() {
		senden(dev, mail(System.getenv("MAIL_HANDTEST_AN"), Locale.GERMAN, "Handtest",
				List.of(new Anhang("test.txt", "text/plain", "Testanhang".getBytes(StandardCharsets.UTF_8)))));
	}

	private ApplicationContextRunner mailpit() {
		return dev.withPropertyValues("MAIL_HOST=" + MAILPIT.getHost(), "MAIL_PORT=" + MAILPIT.getMappedPort(1025));
	}

	private ApplicationContextRunner prod() {
		return runner.withPropertyValues("spring.profiles.active=prod")
				.withPropertyValues(prodAngaben().toArray(String[]::new));
	}

	private static Stream<String> prodAngaben() {
		return Stream.of("MAIL_HOST=smtp.example.org", "MAIL_PORT=587", "MAIL_USERNAME=benutzer", "MAIL_PASSWORD=geheim",
				"MAIL_ABSENDER=absender@example.org", "MAIL_STARTTLS_PFLICHT=true");
	}

	private static Mail mail(String empfaenger, Locale sprache, String name, List<Anhang> anhaenge) {
		return new Mail(empfaenger, "versandtest", sprache, Map.of("name", name), anhaenge);
	}

	private static void senden(ApplicationContextRunner kontext, Mail mail) {
		kontext.run(context -> context.getBean(Mailversand.class).senden(mail));
	}

	/** Der Versand scheitert, und weder Meldung noch Stacktrace nennen eine Adresse. */
	private static void scheitert(ApplicationContextRunner kontext, String empfaenger) {
		kontext.run(context -> {
			Mailversand mailversand = context.getBean(Mailversand.class);
			assertThatThrownBy(() -> mailversand.senden(mail(empfaenger, Locale.GERMAN, "Erika", List.of())))
					.isInstanceOf(MailNichtVersendetException.class)
					.hasNoCause()
					.hasMessageStartingWith("Mail could not be sent: ")
					.hasMessageNotContaining("@");
		});
	}

	private static Postfach postfach() {
		return api.get().uri("/messages").retrieve().body(Postfach.class);
	}

	private static Nachricht einzigeNachricht() {
		List<Eintrag> nachrichten = postfach().nachrichten();
		assertThat(nachrichten).hasSize(1);
		return api.get().uri("/message/{id}", nachrichten.getFirst().id()).retrieve().body(Nachricht.class);
	}

	private record Postfach(@JsonProperty("messages") List<Eintrag> nachrichten) {
	}

	private record Eintrag(@JsonProperty("ID") String id) {
	}

	private record Nachricht(@JsonProperty("ID") String id, @JsonProperty("Subject") String betreff,
			@JsonProperty("Text") String text, @JsonProperty("HTML") String html, @JsonProperty("From") Adresse von,
			@JsonProperty("To") List<Adresse> an, @JsonProperty("Attachments") List<Teil> anhaenge,
			@JsonProperty("Inline") List<Teil> eingebettet) {
	}

	private record Adresse(@JsonProperty("Name") String name, @JsonProperty("Address") String adresse) {
	}

	private record Teil(@JsonProperty("PartID") String teil, @JsonProperty("FileName") String dateiname,
			@JsonProperty("ContentType") String typ) {
	}

}
