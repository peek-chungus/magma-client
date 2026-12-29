package dev.pneumono.client.mixin;

import com.mojang.blaze3d.audio.Channel;
import net.minecraft.client.sounds.ChannelAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChannelAccess.ChannelHandle.class)
interface ChannelHandleAccess {
	@Accessor("channel")
	void pneumono$setChannel(Channel channel);

	@Accessor("stopped")
	void pneumono$setStopped(boolean stopped);
}
