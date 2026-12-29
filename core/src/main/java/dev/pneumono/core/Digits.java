package dev.pneumono.core;

import java.text.DecimalFormatSymbols;
import java.util.IllformedLocaleException;
import java.util.Locale;

/**
 * In some regions, like Egypt, Iran or Bangladesh, Java writes numbers with other digits than 0 to 9. VulkanMod does not expect that
 * when it writes shaders, so no graphics card understood them, and the game crashed at every start.
 */
public final class Digits {
	private Digits() {}

	/** From now on, Java writes numbers with 0 to 9. The language and everything else about the region stay as they are. */
	public static void useLatin() {
		Locale.setDefault(Locale.Category.FORMAT, latin(Locale.getDefault(Locale.Category.FORMAT)));
	}

	/** The same region, only with the digits 0 to 9. */
	static Locale latin(Locale region) {
		// The first look into Java's table of regions takes a while, and English never has other digits.
		if (region.getLanguage().equals("en") || DecimalFormatSymbols.getInstance(region).getZeroDigit() == '0') return region;
		try {
			return new Locale.Builder().setLocale(region).setUnicodeLocaleKeyword("nu", "latn").build();
		} catch (IllformedLocaleException e) {
			return Locale.ROOT;
		}
	}
}
