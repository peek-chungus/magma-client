package dev.pneumono.test;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.WeatherEffectRenderer.ColumnInstance;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

final class Rain {
	private Rain() {}

	/** The rain and the snow around a place, at a time. */
	static List<List<ColumnInstance>> find(Minecraft mc, Vec3 eyes, long ticks, float partial) {
		var data = mc.level.getLevelData();
		long now = data.getGameTime();
		WeatherRenderState state = new WeatherRenderState();
		data.setGameTime(ticks);
		mc.levelRenderer.weatherEffectRenderer().extractRenderState(mc.level, partial, eyes, state);
		data.setGameTime(now);
		return List.of(state.rainColumns, state.snowColumns);
	}
}
