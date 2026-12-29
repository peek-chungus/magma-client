package dev.pneumono.client.visual;

import java.util.function.BooleanSupplier;

import dev.pneumono.client.Modules;

/**
 * Whether Fullbright changed since the last time it was asked. BadOptimizations works out the light only when something
 * changed that it knows about, and asks the class named in fabric.mod.json about the rest. It makes one of these long before
 * the game starts, so nothing may load until it asks.
 */
public final class FullbrightChanged implements BooleanSupplier {
	private double last;

	@Override
	public boolean getAsBoolean() {
		double now = Modules.FULLBRIGHT.on() ? Modules.FULLBRIGHT.strength.get() : 0;
		if (now == last) return false;
		last = now;
		return true;
	}
}
