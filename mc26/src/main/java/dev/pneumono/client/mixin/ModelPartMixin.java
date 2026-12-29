package dev.pneumono.client.mixin;

import dev.pneumono.client.platform.PartModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ModelPart.class)
abstract class ModelPartMixin implements PartModel {
	@Unique private Model.Simple pneumono$model;

	@Override
	public Model.Simple pneumono$model() {
		return pneumono$model;
	}

	@Override
	public void pneumono$model(Model.Simple model) {
		pneumono$model = model;
	}
}
