package dev.pneumono.client.platform;

import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.rendertype.RenderType;

import java.util.function.Function;

/** Added to every model part: the wrapper that the game would otherwise build each time it draws the part by itself. */
public interface PartModel {
	Model.Simple pneumono$model();

	void pneumono$model(Model.Simple model);

	/** Always answers the same type, and can be asked which one that is. */
	record Fixed(RenderType type) implements Function<net.minecraft.resources.Identifier, RenderType> {
		@Override
		public RenderType apply(net.minecraft.resources.Identifier texture) {
			return type;
		}
	}
}
