package dev.pneumono.client.mixin;

import dev.pneumono.client.early.EarlyFolder;
import dev.pneumono.client.early.KeepsWorldFolder;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.Path;
import java.util.function.UnaryOperator;

/** Where structure blocks save and load. */
@Mixin(StructureTemplateManager.class)
abstract class StructureTemplateManagerMixin implements KeepsWorldFolder {
	@Shadow @Final @Mutable private Path generatedDir;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void pneumono$track(CallbackInfo info) {
		EarlyFolder.track(this, generatedDir);
	}

	@Override
	public void pneumono$worldMoved(UnaryOperator<Path> newPath) {
		generatedDir = newPath.apply(generatedDir);
	}
}
