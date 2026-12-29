package bench;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;

/**
 * A crowded place high above the ground, like a big farm next to a storage room: animals that walk around, stands in full
 * enchanted armor, dropped items, chests, signs, banners, heads, pots and particles. Everything is in plain sight. Hiding
 * things behind walls would favor setups that skip what is hidden, and ours is one of them.
 */
final class BusyScene {
	/** Above every mountain and the clouds. */
	private static final int FLOOR = 230;
	private static final int ANIMALS = 200;
	private static final int STANDS = 30;
	private static final int ITEMS = 60;
	/** Every animal, stand and item, so the result can show that no setup had fewer of them. */
	static final int ENTITIES = ANIMALS + STANDS + ITEMS;
	private static long lastTick;

	private BusyScene() {}

	static List<String> build(int z) {
		List<String> commands = new ArrayList<>();
		commands.add("kill @e[type=!player]");
		commands.add("fill -18 " + FLOOR + " " + (z - 6) + " 18 " + (FLOOR + 14) + " " + (z + 36) + " air");
		commands.add("fill -18 " + FLOOR + " " + (z - 6) + " 18 " + FLOOR + " " + (z + 36) + " smooth_stone");
		// Invisible walls keep the animals where they are.
		commands.add("fill -17 " + (FLOOR + 1) + " " + (z + 6) + " 17 " + (FLOOR + 3) + " " + (z + 6) + " barrier");
		commands.add("fill -17 " + (FLOOR + 1) + " " + (z + 25) + " 17 " + (FLOOR + 3) + " " + (z + 25) + " barrier");
		commands.add("fill -17 " + (FLOOR + 1) + " " + (z + 6) + " -17 " + (FLOOR + 3) + " " + (z + 25) + " barrier");
		commands.add("fill 17 " + (FLOOR + 1) + " " + (z + 6) + " 17 " + (FLOOR + 3) + " " + (z + 25) + " barrier");
		// Six steps of storage behind the animals.
		String[] blocks = {"chest[facing=north]", "oak_sign[rotation=8]{front_text:{messages:[\"Shop\",\"Buy 64\",\"for 5\",\"[Click]\"]}}",
				"chest[facing=north]", "red_banner[rotation=8]", "skeleton_skull[rotation=8]", "decorated_pot"};
		for (int row = 0; row < 6; row++) {
			int y = FLOOR + 1 + row;
			commands.add("fill -14 " + y + " " + (z + 27 + row) + " 14 " + y + " " + (z + 32) + " smooth_stone");
			for (int x = -14; x <= 14; x++) commands.add("setblock " + x + " " + (y + 1) + " " + (z + 27 + row) + " " + blocks[(x + 14 + row) % 6]);
		}
		String[] animals = {"cow", "sheep", "chicken", "pig", "villager"};
		for (int i = 0; i < ANIMALS; i++) {
			commands.add("summon " + animals[i % 5] + " " + (i % 20 * 1.5 - 14.25) + " " + (FLOOR + 1) + " " + (z + 8 + i / 20 * 1.6) + " {PersistenceRequired:1b}");
		}
		for (int i = 0; i < STANDS; i++) {
			String metal = i % 2 == 0 ? "diamond" : "netherite";
			commands.add("summon armor_stand " + (i % 15 * 2 - 14) + " " + (FLOOR + 1) + " " + (z + 3 + i / 15 * 1.5) + " {ShowArms:1b,Rotation:[180f,0f],equipment:{head:"
					+ glowing(metal + "_helmet") + ",chest:" + glowing(metal + "_chestplate") + ",legs:" + glowing(metal + "_leggings") + ",feet:"
					+ glowing(metal + "_boots") + ",mainhand:" + glowing(metal + "_sword") + "}}");
		}
		String[] items = {"wheat", "egg", "diamond", "oak_log", "iron_ingot"};
		for (int i = 0; i < ITEMS; i++) {
			// These never disappear, never join up and are never picked up.
			commands.add("summon item " + (i % 20 * 1.4 - 13.3) + " " + (FLOOR + 1) + " " + (z + 1 + i / 20 * 0.7) + " {Age:-32768s,PickupDelay:32767s,Item:{id:\""
					+ items[i % 5] + "\",count:" + (i % 3 == 0 ? 1 : 16) + "}}");
		}
		return commands;
	}

	private static String glowing(String item) {
		return "{id:\"" + item + "\",count:1,components:{enchantment_glint_override:true}}";
	}

	/** Stands in front of the scene and looks slowly from side to side. */
	static void place(Minecraft minecraft, int z, double seconds) {
		float yaw = (float) (Math.sin(seconds * Math.PI / 5) * 25);
		minecraft.player.setDeltaMovement(0, 0, 0);
		minecraft.player.snapTo(0.5, FLOOR + 5, z - 3, yaw, 15);
		minecraft.player.setYHeadRot(yaw);
	}

	/** Once per game tick, not per frame, so a faster setup does not get more particles. */
	static void particles(Minecraft minecraft, int z) {
		long tick = minecraft.level.getGameTime();
		if (tick == lastTick) return;
		lastTick = tick;
		for (int i = 0; i < 40; i++) {
			double x = i % 10 * 3 - 13.5;
			double y = FLOOR + 1.5;
			double depth = z + 7 + i / 10 * 5;
			minecraft.level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, y, depth, 0, 0.05, 0);
			minecraft.level.addParticle(ParticleTypes.FLAME, x, y, depth, 0.01, 0.03, 0);
			minecraft.level.addParticle(ParticleTypes.CRIT, x, y, depth, 0.1, 0.2, 0.1);
		}
	}

	static int entities(Minecraft minecraft) {
		int count = 0;
		for (Entity entity : minecraft.level.entitiesForRendering()) if (entity != minecraft.player) count++;
		return count;
	}
}
