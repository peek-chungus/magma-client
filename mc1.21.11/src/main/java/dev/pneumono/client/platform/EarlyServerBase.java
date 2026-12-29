package dev.pneumono.client.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.WorldStem;
import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelStorageSource;

/** The parts of the game's singleplayer server that differ between Minecraft versions. */
public abstract class EarlyServerBase extends IntegratedServer {
	/** The game rules are already in the world's settings here. */
	protected EarlyServerBase(Thread thread, Minecraft minecraft, LevelStorageSource.LevelStorageAccess folder, PackRepository packs, WorldStem world, GameRules rules, LevelLoadListener progress) {
		super(thread, minecraft, folder, packs, world, minecraft.services(), progress);
	}

	/** This version does not save a new world before the player is in it. */
	protected void saveWithoutWaiting() {}
}
