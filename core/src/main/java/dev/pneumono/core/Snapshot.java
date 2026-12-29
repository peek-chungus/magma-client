package dev.pneumono.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** What one change did to the switches, settings and HUD positions, so that it can be undone. */
public final class Snapshot {
	private static final class Value<T> {
		private final Supplier<T> get;
		private final Consumer<T> set;
		private final T before;
		private T after;

		private Value(Supplier<T> get, Consumer<T> set) {
			this.get = get;
			this.set = set;
			before = get.get();
		}

		/** Whether the change touched it. */
		private boolean changed() {
			after = get.get();
			return !Objects.equals(before, after);
		}

		private void restore() {
			if (Objects.equals(get.get(), after)) set.accept(before);
		}
	}

	private record Place(HudPosition.Anchor h, HudPosition.Anchor v, int dx, int dy, boolean picked) {}

	private final List<Value<?>> values = new ArrayList<>();

	private Snapshot() {}

	/** Runs the change and remembers what it changed. */
	public static Snapshot of(List<? extends Module> modules, Runnable change) {
		Snapshot snapshot = new Snapshot();
		for (Module m : modules) {
			snapshot.keep(m.enabled);
			m.settings().forEach(snapshot::keep);
			if (m instanceof HudModule hud) {
				HudPosition p = hud.position;
				snapshot.values.add(new Value<>(() -> new Place(p.h(), p.v(), p.dx(), p.dy(), !p.isDefault()), to -> p.load(to.h, to.v, to.dx, to.dy, to.picked)));
			}
		}
		change.run();
		snapshot.values.removeIf(value -> !value.changed());
		return snapshot;
	}

	private <T> void keep(Setting<T> setting) {
		values.add(new Value<>(setting::get, setting::set));
	}

	public boolean isEmpty() {
		return values.isEmpty();
	}

	/** Takes the change back. What the player picked since then stays. */
	public void restore() {
		values.forEach(Value::restore);
	}

	/** Puts one feature's settings and place back to how they came. Its switch stays. */
	public static void reset(Module m) {
		m.settings().forEach(Setting::reset);
		if (m instanceof HudModule hud) hud.position.reset();
	}
}
