package dev.pneumono.client.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.WorldStem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelStorageSource;

import java.util.Optional;

/** The parts of the game's singleplayer server that differ between Minecraft versions. */
public abstract class EarlyServerBase extends IntegratedServer {
	protected EarlyServerBase(Thread thread, Minecraft minecraft, LevelStorageSource.LevelStorageAccess folder, PackRepository packs, WorldStem world, GameRules rules, LevelLoadListener progress) {
		super(thread, minecraft, folder, packs, world, Optional.of(rules), minecraft.services(), progress);
	}

	/** This version saves a new world as soon as it has a spawn point, seed included. This saves the same, except for the chunks: those follow while the game runs. */
	protected void saveWithoutWaiting() {
		if (getWorldGenSettings().options().generateBonusChest()) {
			// The game places that chest only once, so the chest has to be saved before the world counts as made. The seed comes first: without it, the world can't be opened.
			getDataStorage().saveAndJoin();
			saveEverything(false, true, true);
			return;
		}
		storageSource.saveDataTag(getWorldData());
		getDataStorage().scheduleSave();
		for (ServerLevel level : getAllLevels()) level.getDataStorage().scheduleSave();
	}
}
