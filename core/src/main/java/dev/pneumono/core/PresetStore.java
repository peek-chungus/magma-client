package dev.pneumono.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;

/** The player's saved HUD presets, by name, and the layouts that Undo goes back to, in one small file. */
public final class PresetStore {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	/** No preset can have this name. Its value is an object, which older clients skip. */
	private static final String UNDO = "";
	private static final int MAX_UNDO = 10;
	private final Path file;
	private final Map<String, HudPreset> presets = new LinkedHashMap<>();
	/** Entries this version cannot read, such as presets of a newer client. They are written back as they were. */
	private final Map<String, JsonElement> unreadable = new LinkedHashMap<>();
	private final Deque<HudPreset> undo = new ArrayDeque<>();

	public PresetStore(Path file) {
		this.file = file;
	}

	/** Reads the file, skipping entries that are not valid. A file it cannot read at all is kept as a backup. */
	public void load() throws IOException {
		presets.clear();
		unreadable.clear();
		undo.clear();
		if (!Files.exists(file)) return;
		JsonObject root;
		try {
			root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
		} catch (IOException | RuntimeException e) {
			Files.copy(file, file.resolveSibling(file.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
			throw new IOException("presets unreadable, kept a backup", e);
		}
		for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
			try {
				if (entry.getKey().equals(UNDO)) {
					for (JsonElement code : entry.getValue().getAsJsonObject().getAsJsonArray("undo")) if (undo.size() < MAX_UNDO) undo.addLast(HudPreset.parse(code.getAsString()));
					continue;
				}
				presets.put(entry.getKey(), HudPreset.parse(entry.getValue().getAsString()));
			} catch (RuntimeException e) {
				// One damaged preset should not cost the player the others.
				if (!entry.getKey().equals(UNDO)) unreadable.put(entry.getKey(), entry.getValue());
			}
		}
	}

	public Map<String, HudPreset> all() {
		return new LinkedHashMap<>(presets);
	}

	public void put(String name, HudPreset preset) throws IOException {
		presets.put(name, preset);
		save();
	}

	public void remove(String name) throws IOException {
		presets.remove(name);
		save();
	}

	/** Remembers the layout that is about to be replaced, also after a restart. */
	public void remember(HudPreset replaced) throws IOException {
		undo.addFirst(replaced);
		if (undo.size() > MAX_UNDO) undo.removeLast();
		save();
	}

	/** Whether there is a layout to go back to that differs from this one. */
	public boolean canUndo(HudPreset now) {
		return undo.stream().anyMatch(p -> p.changes(now));
	}

	/** Takes back the newest remembered layout that differs from this one, or null when there is none. */
	public HudPreset undo(HudPreset now) throws IOException {
		if (!canUndo(now)) return null;
		HudPreset back = undo.removeFirst();
		while (!back.changes(now)) back = undo.removeFirst();
		save();
		return back;
	}

	private void save() throws IOException {
		JsonObject root = new JsonObject();
		unreadable.forEach(root::add);
		presets.forEach((name, preset) -> root.addProperty(name, preset.code()));
		if (!undo.isEmpty()) {
			JsonArray codes = new JsonArray();
			for (HudPreset p : undo) codes.add(p.code());
			JsonObject last = new JsonObject();
			last.add("undo", codes);
			root.add(UNDO, last);
		}
		Files.createDirectories(file.toAbsolutePath().getParent());
		Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
		Files.write(tmp, GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
		Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
	}
}
