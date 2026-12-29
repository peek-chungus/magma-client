package dev.pneumono.client.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MinecraftServer.class)
public interface MinecraftServerAccess {
	@Mutable
	@Accessor("storageSource")
	void pneumono$setStorageSource(LevelStorageSource.LevelStorageAccess folder);
}
