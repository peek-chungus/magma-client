package dev.pneumono.core.tune;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A rough guess at how strong a graphics card is, from its name. The driver's own type is only used for names it does not know. */
public enum GpuPower {
	WEAK, MODEST, GOOD, FAST;

	private static final Pattern NVIDIA_RTX = Pattern.compile("\\brtx (?:pro )?(a?\\d{3,4})");
	private static final Pattern NVIDIA_GTX = Pattern.compile("\\bgtx (?:titan|(\\d{3,4}))");
	private static final Pattern RADEON_RX = Pattern.compile("\\brx (?:vega|(\\d{3,4}))");
	private static final Pattern RADEON_MOBILE = Pattern.compile("\\b(?:radeon )?(\\d{3})m\\b");
	private static final Pattern RADEON_BIG_MOBILE = Pattern.compile("\\b80[456]0s\\b");
	private static final Pattern RADEON_PRO = Pattern.compile("\\bradeon pro (?:vega|w?5[3-7]00|w[67]\\d00)");
	private static final Pattern INTEL_ARC_CARD = Pattern.compile("\\barc (?:pro )?[ab](\\d)\\d{1,2}m?\\b");
	private static final Pattern APPLE = Pattern.compile("\\bapple m\\d+( pro| max| ultra)?");

	public static GpuPower of(String gpu, Hardware.GpuType type) {
		String name = gpu.toLowerCase(Locale.ROOT).replaceAll("\\((r|tm|c)\\)|[®™©]", " ").replaceAll("[\\s/,()-]+", " ").strip();
		if (type == Hardware.GpuType.SOFTWARE || has(name, "llvmpipe", "lavapipe", "softpipe", "swiftshader", "basic render", "gdi generic")) return WEAK;

		Matcher m = APPLE.matcher(name);
		if (m.find()) return m.group(1) == null ? GOOD : FAST;

		m = NVIDIA_RTX.matcher(name);
		if (m.find()) return m.group(1).matches("[2-9]050|a?[1-9]\\d\\d|a[12]000") ? GOOD : FAST;
		m = NVIDIA_GTX.matcher(name);
		if (m.find()) {
			int model = m.group(1) == null ? 980 : Integer.parseInt(m.group(1));
			return model == 970 || model == 980 || model >= 1050 ? GOOD : MODEST;
		}
		if (has(name, "geforce mx")) return MODEST;
		if (has(name, "geforce", "nvidia nvs")) return WEAK;
		if (has(name, "nvidia", "quadro", "nouveau")) return MODEST;

		m = INTEL_ARC_CARD.matcher(name);
		if (m.find()) return m.group(1).equals("3") ? MODEST : GOOD;
		if (has(name, "intel arc", "iris xe")) return MODEST;
		if (has(name, "intel")) return WEAK;

		m = RADEON_RX.matcher(name);
		if (m.find()) {
			if (m.group(1) == null) return name.matches(".*\\brx vega (?:56|64).*") ? GOOD : MODEST;
			int model = Integer.parseInt(m.group(1));
			if (model >= 9000) return model % 100 >= 60 ? FAST : GOOD;
			if (model >= 1000) return model % 1000 >= 600 ? FAST : GOOD;
			return model % 100 >= 70 ? GOOD : MODEST;
		}
		if (RADEON_BIG_MOBILE.matcher(name).find() || RADEON_PRO.matcher(name).find()) return GOOD;
		if (has(name, "radeon", "amd")) {
			m = RADEON_MOBILE.matcher(name);
			if (m.find()) return Integer.parseInt(m.group(1)) >= 660 ? MODEST : WEAK;
			if (name.matches(".*\\b(?:hd|r[2-9]|vega [23]) .*|.*\\b(?:hd|r[2-9]|vega [23])$")) return WEAK;
			return MODEST;
		}
		return type == Hardware.GpuType.INTEGRATED ? WEAK : MODEST;
	}

	private static boolean has(String name, String... parts) {
		for (String part : parts) {
			if (name.contains(part)) return true;
		}
		return false;
	}
}
