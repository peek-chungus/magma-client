package dev.pneumono.client.early;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Tells the loading screen how far the world is. That only exists once the player pressed Create, so it catches up then. */
final class LoadRelay implements LevelLoadListener {
	private final List<Consumer<LevelLoadListener>> missed = new ArrayList<>();
	private Consumer<LevelLoadListener> missedFocus;
	private LevelLoadListener listener;

	void connect(LevelLoadListener listener) {
		if (missedFocus != null) missedFocus.accept(listener);
		missed.forEach(call -> call.accept(listener));
		missed.clear();
		missedFocus = null;
		this.listener = listener;
	}

	private void tell(Consumer<LevelLoadListener> call) {
		if (listener != null) call.accept(listener);
		else missed.add(call);
	}

	@Override
	public void start(Stage stage, int totalChunks) {
		tell(to -> to.start(stage, totalChunks));
	}

	@Override
	public void update(Stage stage, int currentChunks, int totalChunks) {
		if (listener != null) listener.update(stage, currentChunks, totalChunks);
	}

	@Override
	public void finish(Stage stage) {
		tell(to -> to.finish(stage));
	}

	@Override
	public void updateFocus(ResourceKey<Level> dimension, ChunkPos chunk) {
		if (listener != null) listener.updateFocus(dimension, chunk);
		else missedFocus = to -> to.updateFocus(dimension, chunk);
	}
}
