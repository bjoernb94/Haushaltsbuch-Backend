package de.bochmann.haushaltsbuch.shared.mail;

/**
 * Anhang einer {@link Mail}, vollständig im Speicher.
 *
 * @param typ MIME-Typ, z.&nbsp;B. {@code application/zip}
 */
public record Anhang(String dateiname, String typ, byte[] inhalt) {

	/** Ohne Inhalt, damit er nicht ins Log gerät. */
	@Override
	public String toString() {
		return "Anhang[typ=%s, bytes=%d]".formatted(typ, inhalt.length);
	}

}
