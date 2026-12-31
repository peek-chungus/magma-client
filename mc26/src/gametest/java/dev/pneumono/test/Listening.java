package dev.pneumono.test;

import net.minecraft.client.sounds.SoundEventListener;

import java.util.function.Consumer;

/** Tells the name of every sound that the game plays. */
final class Listening {
	private Listening() {}

	static SoundEventListener to(Consumer<String> names) {
		return (sound, set, range, looping) -> names.accept(sound.getIdentifier().toString());
	}
}
