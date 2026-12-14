package com.anchorblade.client;

import com.anchorblade.AnchorbladeMod;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Player;

/**
 * EXPERIMENTAL. When your armor is above the 20 points a full bar shows (for example full netherite armor plus the
 * Endurance enchantment), a second row of green armor icons is drawn on top of the normal armor bar.
 * The icons are drawn with plain filled pixels, so no extra textures are needed.
 */
public class GreenArmorHud implements ClientModInitializer {
	// 9x9 chestplate-style icon, '#' = filled pixel
	private static final String[] ICON = {
			".##...##.",
			"####.####",
			"#########",
			"#########",
			"#########",
			".#######.",
			".#######.",
			".#######.",
			"..#####.."
	};

	private static final int OUTLINE = 0xFF0B3D0B;
	private static final int FILL = 0xFF3DDC3D;
	private static final int SHINE = 0xFF9CFF9C;
	private static final int EMPTY = 0xFF1E2B1E;

	@Override
	public void onInitializeClient() {
		HudElementRegistry.attachElementAfter(VanillaHudElements.ARMOR_BAR, AnchorbladeMod.id("green_armor"), GreenArmorHud::extract);
	}

	private static void extract(GuiGraphicsExtractor graphics, DeltaTracker tickCounter) {
		Minecraft minecraft = Minecraft.getInstance();
		Player player = minecraft.player;
		if (player == null || player.isCreative() || player.isSpectator()) {
			return;
		}

		int armor = player.getArmorValue();
		if (armor <= 20) {
			return; // the normal bar is not full yet
		}

		int extra = Math.min(armor - 20, 20);               // extra armor points (each icon is 2 points)
		int icons = (extra + 1) / 2;
		int left = minecraft.getWindow().getGuiScaledWidth() / 2 - 91;
		int top = minecraft.getWindow().getGuiScaledHeight() - 59; // one row above the vanilla armor row

		for (int i = 0; i < icons; i++) {
			boolean half = extra == i * 2 + 1;
			drawIcon(graphics, left + i * 8, top, half);
		}
	}

	private static void drawIcon(GuiGraphicsExtractor graphics, int x, int y, boolean half) {
		for (int row = 0; row < 9; row++) {
			for (int col = 0; col < 9; col++) {
				if (!filled(row, col)) {
					continue;
				}
				boolean edge = !filled(row - 1, col) || !filled(row + 1, col) || !filled(row, col - 1) || !filled(row, col + 1);
				int color;
				if (edge) {
					color = OUTLINE;
				} else if (half && col >= 5) {
					color = EMPTY;
				} else {
					color = row <= 2 && col <= 4 ? SHINE : FILL;
				}
				graphics.fill(x + col, y + row, x + col + 1, y + row + 1, color);
			}
		}
	}

	private static boolean filled(int row, int col) {
		return row >= 0 && row < 9 && col >= 0 && col < 9 && ICON[row].charAt(col) == '#';
	}
}
