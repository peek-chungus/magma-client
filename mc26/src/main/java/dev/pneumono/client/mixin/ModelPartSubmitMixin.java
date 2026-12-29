package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pneumono.client.Modules;
import dev.pneumono.client.platform.PartModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Function;

/** Keeps the wrapper around a single model part, such as a decorated pot's, instead of building it for every frame. */
@Mixin(OrderedSubmitNodeCollector.class)
interface ModelPartSubmitMixin {
	@WrapOperation(method = "submitModelPart(Lnet/minecraft/client/model/geom/ModelPart;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IILnet/minecraft/client/renderer/texture/UvMapping;II)V", at = @At(value = "NEW", target = "(Lnet/minecraft/client/model/geom/ModelPart;Ljava/util/function/Function;)Lnet/minecraft/client/model/Model$Simple;"), require = 0)
	private Model.Simple pneumono$reuse(ModelPart part, Function<Identifier, RenderType> type, Operation<Model.Simple> create, @Local(argsOnly = true) RenderType renderType) {
		if (!Modules.FAST_DRAWING.on()) return create.call(part, type);
		PartModel kept = (PartModel) (Object) part;
		Model.Simple model = kept.pneumono$model();
		if (model == null || !(model.renderType() instanceof PartModel.Fixed fixed) || fixed.type() != renderType) {
			model = create.call(part, new PartModel.Fixed(renderType));
			kept.pneumono$model(model);
		}
		return model;
	}
}
