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
	private static final int WIDTH = 50;
	private static final int TEXT_X = 20;
	private final List<ItemStack> items = new ArrayList<>();
	private final Label[] labels = new Label[SLOTS.length];
	private int width;
	/** True when the editor has nothing to show but the box's name. */
	private boolean nameOnly;

	public ArmorHud() {
		super("armor", "Armor", "Your armor and held items with the durability left", false, Anchor.CENTER, Anchor.END, 168, -4);
		for (int i = 0; i < labels.length; i++) labels[i] = new Label();
	}

	/** The text next to an item. It is only built again when the number changes, not for every frame. */
	private static final class Label {
		private int number = Integer.MIN_VALUE;
		private String text = "";
		private int width;

		/** Durability left, or for items that do not wear out, minus their count. */
		void set(int number) {
			if (number == this.number) return;
			this.number = number;
			text = number >= 0 ? Integer.toString(number) : number == -1 ? "" : "x" + -number;
			width = Minecraft.getInstance().font.width(text);
		}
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
		if (editing && items.isEmpty()) {
			if (Game.itemsReady()) items.add(new ItemStack(Items.DIAMOND_CHESTPLATE));
			else nameOnly = true;
		}
		width = items.isEmpty() && !nameOnly ? 0 : WIDTH;
		for (int i = 0; i < items.size(); i++) {
			ItemStack stack = items.get(i);
			labels[i].set(stack.isDamageableItem() ? stack.getMaxDamage() - stack.getDamageValue() : -stack.getCount());
			width = Math.max(width, TEXT_X + labels[i].width + 3);
		}
	}

	@Override public int width() {
		return width;
	}

	@Override public int height() {
		return height(Math.max(1, items.size()));
	}

	@Override public int fullWidth() {
		return Math.max(width, WIDTH);
	}

	@Override public int fullHeight() {
		return height(SLOTS.length);
	}

	private static int height(int items) {
		return items * 17 + 1;
	}

	@Override
	public void draw(Draw draw) {
		if (nameOnly) draw.text(name, 4, 5, TEXT);
		for (int i = 0; i < items.size(); i++) {
			ItemStack stack = items.get(i);
			int y = 1 + i * 17;
			draw.item(stack, 1, y);
			if (labels[i].text.isEmpty()) continue;
			draw.text(labels[i].text, TEXT_X, y + 4, stack.isDamageableItem() ? 0xFF000000 | stack.getBarColor() : TEXT);
		}
	}
}
