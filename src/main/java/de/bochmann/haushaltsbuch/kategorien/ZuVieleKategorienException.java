package de.bochmann.haushaltsbuch.kategorien;

/** Der Haushalt hat schon {@value KategorieService#HOECHSTENS} Kategorien: 409 {@code ZU_VIELE_KATEGORIEN}. */
class ZuVieleKategorienException extends RuntimeException {

	ZuVieleKategorienException() {
		super("The household already has %d categories.".formatted(KategorieService.HOECHSTENS));
	}

}
