package dev.pneumono.core.tune;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Remembers what auto-tune and low-end mode changed, so either can be undone, also after a restart. Low-end mode sits on
 * top of auto-tune: turning it off brings the tuned settings back. Undo leaves alone any setting the player changed since,
 * and any whose saved value makes no sense, because the file can be edited or come from another game version.
 */
public final class TuneHistory {
	public enum Layer { AUTO, LOW_END }

	public record Change(String before, String after) {}

	private final Path file;
	private final SettingStore store;
	private final Map<Layer, Map<String, Change>> layers = new EnumMap<>(Layer.class);
	private boolean asked;

	public TuneHistory(Path file, SettingStore store) {
		this.file = file;
		this.store = store;
	}

	/** Whether the first launch question was already shown. */
	public boolean asked() {
		return asked;
	}

	public void setAsked() {
		asked = true;
	}

	public boolean active(Layer layer) {
		return layers.containsKey(layer);
	}

	/** Undoes this layer if it was active, then applies it again with the wanted values. */
	public void apply(Layer layer, Map<String, String> wanted) {
		undo(layer);
		Map<String, Change> changes = new LinkedHashMap<>();
		String preset = store.get(SettingStore.PRESET);
		wanted.forEach((id, value) -> {
			String before = store.get(id);
			if (before == null || before.equals(value)) return;
			store.set(id, value);
			String after = store.get(id);
			if (!before.equals(after)) changes.put(id, new Change(before, after));
		});
		// Last, because undo goes in this order and changing any other setting would switch the preset to Custom again.
		String presetNow = store.get(SettingStore.PRESET);
		if (preset != null && !preset.equals(presetNow)) changes.put(SettingStore.PRESET, new Change(preset, presetNow));
		layers.put(layer, changes);
	}

	/** Undoes a layer and every layer on top of it. */
	public void undo(Layer layer) {
		Layer[] all = Layer.values();
		for (int i = all.length - 1; i >= layer.ordinal(); i--) {
			Map<String, Change> changes = layers.remove(all[i]);
			if (changes == null) continue;
			changes.forEach((id, change) -> {
				if (change.after.equals(store.get(id)) && store.accepts(id, change.before)) store.set(id, change.before);
			});
		}
	}

	/** Every setting that undoing all layers would change: what it would go back to, and what it is now. */
	public Map<String, Change> changes() {
		Map<String, Change> total = new LinkedHashMap<>();
		for (Map<String, Change> changes : layers.values()) {
			for (String id : changes.keySet()) {
				String now = store.get(id);
				if (now != null) total.put(id, new Change(undone(id, now), now));
			}
		}
		total.values().removeIf(c -> c.before.equals(c.after));
		return total;
	}

	private String undone(String id, String value) {
		Layer[] all = Layer.values();
		for (int i = all.length - 1; i >= 0; i--) {
			Change change = layers.getOrDefault(all[i], Map.of()).get(id);
			if (change != null && change.after.equals(value) && store.accepts(id, change.before)) value = change.before;
		}
		return value;
	}

	/** Reads the saved history. When the file is damaged it keeps a backup, uses what still makes sense, and throws. */
	public void load() throws IOException {
		if (!Files.exists(file)) return;
		RuntimeException damage = null;
		try {
			JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
			for (Layer layer : Layer.values()) {
				if (!(root.get(layer.name()) instanceof JsonObject saved)) continue;
				Map<String, Change> changes = new LinkedHashMap<>();
				for (Map.Entry<String, JsonElement> e : saved.entrySet()) {
					try {
						JsonArray pair = e.getValue().getAsJsonArray();
						changes.put(e.getKey(), new Change(pair.get(0).getAsString(), pair.get(1).getAsString()));
					} catch (RuntimeException bad) {
						damage = bad;
					}
				}
				if (!changes.isEmpty() || saved.isEmpty()) layers.put(layer, changes);
			}
			asked = root.get("asked").getAsBoolean();
		} catch (IOException | RuntimeException e) {
			Files.copy(file, broken(), StandardCopyOption.REPLACE_EXISTING);
			throw new IOException("damaged " + file, e);
		}
		if (damage != null) {
			Files.copy(file, broken(), StandardCopyOption.REPLACE_EXISTING);
			throw new IOException("damaged entry in " + file, damage);
		}
	}

	private Path broken() {
		return file.resolveSibling(file.getFileName() + ".broken");
	}

	public void save() throws IOException {
		JsonObject root = new JsonObject();
		root.addProperty("asked", asked);
		layers.forEach((layer, changes) -> {
			JsonObject out = new JsonObject();
			changes.forEach((id, change) -> {
				JsonArray pair = new JsonArray();
				pair.add(change.before);
				pair.add(change.after);
				out.add(id, pair);
			});
			root.add(layer.name(), out);
		});
		Files.createDirectories(file.toAbsolutePath().getParent());
		Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(tmp, new GsonBuilder().setPrettyPrinting().create().toJson(root));
		try {
			Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (AtomicMoveNotSupportedException e) {
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		}
	}
}
