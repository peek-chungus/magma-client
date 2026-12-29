package dev.pneumono.core;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class DigitsTest {
	@Test
	void numbersLookTheSameInEveryRegion() {
		assertNotEquals("1234567890", String.format(Locale.of("ar", "EG"), "%d", 1234567890));
		for (Locale region : Locale.getAvailableLocales()) assertEquals("1234567890", String.format(Digits.latin(region), "%d", 1234567890), region.toString());
	}

	@Test
	void mostRegionsStayAsTheyAre() {
		for (Locale region : new Locale[] {Locale.US, Locale.GERMANY, Locale.of("tr", "TR"), Locale.of("ar", "AE")}) assertSame(region, Digits.latin(region));
	}

	@Test
	void everythingElseStays() {
		Locale egypt = Digits.latin(Locale.of("ar", "EG"));
		assertEquals("ar", egypt.getLanguage());
		assertEquals("EG", egypt.getCountry());
	}
}
