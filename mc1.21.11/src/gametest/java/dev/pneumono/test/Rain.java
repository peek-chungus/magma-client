package dev.pneumono.test;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.WeatherEffectRenderer.ColumnInstance;
import net.minecraft.client.renderer.state.WeatherRenderState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

final class Rain {
	private Rain() {}

	/** The rain and the snow around a place, at a time. */
	static List<List<ColumnInstance>> find(Minecraft mc, Vec3 eyes, long ticks, float partial) {
		WeatherRenderState state = new WeatherRenderState();
		new WeatherEffectRenderer().extractRenderState(mc.level, (int) ticks, partial, eyes, state);
		return List.of(state.rainColumns, state.snowColumns);
	}
}
