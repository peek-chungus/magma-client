package dev.pneumono.client.early;

import java.util.function.UnaryOperator;
import java.nio.file.Path;

/** Something in the game that remembers a path inside the world's folder. Mixins add this, so that it can be told that the folder moved. */
public interface KeepsWorldFolder {
	void pneumono$worldMoved(UnaryOperator<Path> newPath);
}
