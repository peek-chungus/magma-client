package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.DebugText;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.gui.components.debug.DebugFact;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Consumer;

/** Puts the lines of the F3 screen together once per tick, not in every frame. */
@Mixin(DebugScreenOverlay.class)
abstract class DebugTextMixin {
	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/debug/DebugScreenEntry;display(Lnet/minecraft/client/gui/components/debug/DebugScreenDisplayer;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/chunk/LevelChunk;)V"), require = 0)
	private void pneumono$write(DebugScreenEntry entry, DebugScreenDisplayer screen, Level level, LevelChunk client, LevelChunk server, Operation<Void> ask) {
		DebugText.write(entry, screen, level, DebugTextMixin::pneumono$finish, to -> ask.call(entry, to, level, client, server));
	}

	/** The words of a fact come from something that the screen calls. This calls it now, and gives the same finished text to the screen each time. */
	@Unique
	@SuppressWarnings("unchecked")
	private static Object pneumono$finish(Object words) {
		if (!(words instanceof Consumer<?> write)) return words;
		DebugFact fact = new DebugFact();
		((Consumer<DebugFact>) write).accept(fact);
		if (!(fact.result() instanceof MutableComponent text)) return words;
		return (Consumer<DebugFact>) to -> ((DebugFactAccess) to).pneumono$text(text);
	}
}
