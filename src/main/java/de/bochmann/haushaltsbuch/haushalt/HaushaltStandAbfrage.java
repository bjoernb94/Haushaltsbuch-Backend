package de.bochmann.haushaltsbuch.haushalt;

import de.bochmann.haushaltsbuch.anmeldung.KomponentenAbfrage;
import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltAbfrage;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Liefert der Security-Konfiguration die Komponenten ({@link KomponentenAbfrage}) und dem {@code HaushaltKontext} ID und
 * Währung ({@link HaushaltAbfrage}) des Haushalts, dem ein Nutzer angehört. Beide teilen sich einen Speicher: Eine
 * Anfrage liest den {@link HaushaltStand} je Nutzer nur einmal (#251), obwohl die Security-Konfiguration, Hibernate (bei
 * jeder Session) und Summen ihn getrennt erfragen. Je Nutzer, weil sich die Anmeldung in einer Anfrage ändern kann
 * (Registrierung, Anmeldung).
 * <p>
 * Gemerkt wird nur für die Dauer einer Anfrage, damit Änderungen ab der nächsten greifen, und ohne Anfrage
 * (z.&nbsp;B. Jobs mit {@code HaushaltKontext.fuer}) gar nicht. Ändert eine Anfrage den Haushalt, verwirft
 * {@link HaushaltService} den Speicher mit {@link #vergessen()}.
 */
@Component
class HaushaltStandAbfrage implements KomponentenAbfrage, HaushaltAbfrage {

	private static final String ATTRIBUT = HaushaltStandAbfrage.class.getName();

	private final HaushaltStandLeser leser;

	HaushaltStandAbfrage(HaushaltStandLeser leser) {
		this.leser = leser;
	}

	@Override
	public Set<Komponente> komponentenVon(UUID nutzerId) {
		return stand(nutzerId).map(HaushaltStand::komponenten).orElse(Set.of());
	}

	@Override
	public Optional<UUID> haushaltVon(UUID nutzerId) {
		return stand(nutzerId).map(HaushaltStand::id);
	}

	@Override
	public Optional<Waehrung> waehrungVon(UUID haushaltId) {
		return gemerkt()
				.flatMap(gemerkt -> gemerkt.values().stream()
						.flatMap(Optional::stream)
						.filter(stand -> stand.id().equals(haushaltId))
						.findAny())
				.map(HaushaltStand::waehrung)
				.or(() -> leser.waehrungLesen(haushaltId));
	}

	/** Verwirft, was sich die laufende Anfrage gemerkt hat; ohne Anfrage passiert nichts. */
	void vergessen() {
		RequestAttributes anfrage = RequestContextHolder.getRequestAttributes();
		if (anfrage != null) {
			anfrage.removeAttribute(ATTRIBUT, RequestAttributes.SCOPE_REQUEST);
		}
	}

	private Optional<HaushaltStand> stand(UUID nutzerId) {
		RequestAttributes anfrage = RequestContextHolder.getRequestAttributes();
		if (anfrage == null) {
			return leser.lesen(nutzerId);
		}
		@SuppressWarnings("unchecked")
		var gemerkt = (Map<UUID, Optional<HaushaltStand>>) anfrage.getAttribute(ATTRIBUT, RequestAttributes.SCOPE_REQUEST);
		if (gemerkt == null) {
			gemerkt = new HashMap<>();
			anfrage.setAttribute(ATTRIBUT, gemerkt, RequestAttributes.SCOPE_REQUEST);
		}
		return Objects.requireNonNull(gemerkt.computeIfAbsent(nutzerId, leser::lesen));
	}

	@SuppressWarnings("unchecked")
	private static Optional<Map<UUID, Optional<HaushaltStand>>> gemerkt() {
		return Optional.ofNullable(RequestContextHolder.getRequestAttributes())
				.map(anfrage -> (Map<UUID, Optional<HaushaltStand>>) anfrage.getAttribute(ATTRIBUT,
						RequestAttributes.SCOPE_REQUEST));
	}

}
