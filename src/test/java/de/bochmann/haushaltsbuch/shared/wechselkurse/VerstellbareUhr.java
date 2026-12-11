package de.bochmann.haushaltsbuch.shared.wechselkurse;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Uhr in Europe/Berlin, die ein Test auf eine Ortszeit stellt. */
class VerstellbareUhr extends Clock {

	private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");

	private Instant jetzt;

	VerstellbareUhr(String ortszeit) {
		stellen(ortszeit);
	}

	/** @param ortszeit z.&nbsp;B. {@code 2026-12-09T16:00} */
	void stellen(String ortszeit) {
		jetzt = LocalDateTime.parse(ortszeit).atZone(BERLIN).toInstant();
	}

	@Override
	public ZoneId getZone() {
		return BERLIN;
	}

	@Override
	public Clock withZone(ZoneId zone) {
		throw new UnsupportedOperationException();
	}

	@Override
	public Instant instant() {
		return jetzt;
	}

}
