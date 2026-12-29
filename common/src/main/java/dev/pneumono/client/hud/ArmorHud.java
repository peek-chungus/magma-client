package dev.pneumono.client.hud;

import dev.pneumono.client.platform.Draw;
import dev.pneumono.client.platform.Game;
import dev.pneumono.core.HudPosition.Anchor;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

public final class ArmorHud extends HudItem {
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
	private final List<ItemStack> items = new ArrayList<>();
	/** True when the editor has nothing to show but the box's name. */
	private boolean nameOnly;

	public ArmorHud() {
		super("armor", "Armor", "Your armor and held items with the durability left", false, Anchor.CENTER, Anchor.END, 168, -4);
	}

	@Override
	public void prepare(boolean editing) {
		items.clear();
		nameOnly = false;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			for (EquipmentSlot slot : SLOTS) {
				ItemStack stack = mc.player.getItemBySlot(slot);
				if (!stack.isEmpty()) items.add(stack);
			}
		}
		if (!editing || !items.isEmpty()) return;
		if (Game.itemsReady()) items.add(new ItemStack(Items.DIAMOND_CHESTPLATE));
		else nameOnly = true;
	}

	@Override public int width() {
		return items.isEmpty() && !nameOnly ? 0 : 50;
	}

	@Override public int height() {
		return Math.max(1, items.size()) * 17 + 1;
	}

	@Override
	public void draw(Draw draw) {
		if (nameOnly) draw.text(name, 4, 5, TEXT);
		for (int i = 0; i < items.size(); i++) {
			ItemStack stack = items.get(i);
			int y = 1 + i * 17;
			draw.item(stack, 1, y);
			if (!stack.isDamageableItem() && stack.getCount() == 1) continue;
			String label = stack.isDamageableItem() ? Integer.toString(stack.getMaxDamage() - stack.getDamageValue()) : "x" + stack.getCount();
			int color = stack.isDamageableItem() ? 0xFF000000 | stack.getBarColor() : TEXT;
			draw.text(label, 20, y + 4, color);
		}
	}
}
