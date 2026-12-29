package dev.pneumono.test.mixin;

import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MouseHandler.class)
public interface MouseProbe {
	@Invoker("onButton")
	void pneumono$onButton(long window, MouseButtonInfo button, int action);

	@Invoker("onMove")
	void pneumono$onMove(long window, double x, double y);
}
