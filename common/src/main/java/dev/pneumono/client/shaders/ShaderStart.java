package dev.pneumono.client.shaders;

import dev.pneumono.core.OnDemandMod;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.slf4j.LoggerFactory;

import java.io.IOException;

/**
 * Runs before anything of the game. Asking for the shader mod counts for one start, and {@link Shaders} asks again when the
 * game closes normally with shaders on. So if the shader mod breaks the game, the next start works again.
 */
public final class ShaderStart implements PreLaunchEntrypoint {
	@Override
	public void onPreLaunch() {
		try {
			ModSwap.loadWithoutShaders(new OnDemandMod(FabricLoader.getInstance().getGameDir()));
		} catch (IOException e) {
			// Not the client's own logger, because its class would load the game too early.
			LoggerFactory.getLogger("pneumono").warn("Could not reset the shader mod for the next start", e);
		}
	}
}
