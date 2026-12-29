package dev.pneumono.core;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Menu search: names first, then other words for a feature, then its settings and description. */
public final class Search {
	private static final int NO_MATCH = Integer.MAX_VALUE;

	private static final Pattern SIGNS = Pattern.compile("[^\\p{L}\\p{N}]+");
	private static final Pattern HYPHEN = Pattern.compile("(?<=\\p{L})-(?=\\p{L})");

	private Search() {}

	/** The words are what a player may call a feature, starting with its short label. */
	public static List<Module> find(List<Module> modules, String query, Function<Module, String> words) {
		if (query.isBlank()) return modules;
		String q = plain(query);
		if (q.isEmpty()) return List.of();
		List<Module> found = modules.stream().filter(m -> score(m, words.apply(m), q) < NO_MATCH)
				.sorted(Comparator.comparingInt(m -> score(m, words.apply(m), q))).toList();
		// Letters in order match a lot by accident, so they only help when nothing else does.
		return found.isEmpty() ? modules.stream().filter(m -> inOrder(plain(m.name), q)).toList() : found;
	}

	private static int score(Module m, String words, String q) {
		String name = plain(m.name);
		String other = plain(words);
		if (name.startsWith(q) || other.startsWith(q)) return 0;
		if (name.contains(q)) return 1;
		if (matches(words, q)) return 2;
		StringBuilder everything = new StringBuilder(m.name).append(' ').append(words).append(' ').append(m.description);
		for (Setting<?> s : m.settings()) {
			if (matches(s.name, q)) return 3;
			everything.append(' ').append(s.name);
		}
		if (plain(m.description).contains(q)) return 4;
		return matches(everything.toString(), q) ? 5 : NO_MATCH;
	}

	/** Whether every word of the query starts a word of the text. "Auto-tune" is found by "auto tune" and "autotune" too. */
	public static boolean matches(String text, String query) {
		String q = plain(query);
		if (q.isEmpty()) return false;
		String spaced = " " + plain(text) + " " + plain(HYPHEN.matcher(text).replaceAll(""));
		for (String word : q.split(" ")) if (!spaced.contains(" " + word)) return false;
		return true;
	}

	/** Small letters and digits, with one space for everything between them. */
	private static String plain(String text) {
		return SIGNS.matcher(text.toLowerCase(Locale.ROOT)).replaceAll(" ").strip();
	}

	private static boolean inOrder(String name, String q) {
		int i = 0;
		for (int c = 0; c < name.length() && i < q.length(); c++) if (name.charAt(c) == q.charAt(i)) i++;
		return i == q.length();
	}
}
