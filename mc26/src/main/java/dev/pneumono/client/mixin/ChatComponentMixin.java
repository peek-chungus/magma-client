package dev.pneumono.client.mixin;

import dev.pneumono.client.Modules;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(ChatComponent.class)
abstract class ChatComponentMixin {
	@ModifyConstant(method = {"addMessageToDisplayQueue", "addMessageToQueue"}, constant = @Constant(intValue = 100))
	private int pneumono$history(int lines) {
		return Modules.SIDEBAR_AND_CHAT.chatLines(lines);
	}
}
