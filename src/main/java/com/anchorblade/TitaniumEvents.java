package com.anchorblade;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Titanium set bonus: wearing the full set gives a speed boost while you stand on grass or stone.
 * It is applied as a short, hidden Speed effect that is refreshed every few ticks.
 */
public final class TitaniumEvents {
	private static final int SPEED_AMPLIFIER = 1;     // 0 = Speed I (+20%), 1 = Speed II (+40%)
	private static final int EFFECT_TICKS = 12;       // refreshed every 4 ticks, so it fades quickly after you step off

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (player.tickCount % 4 == 0) {
					tickPlayer(player);
				}
			}
		});
	}

	private static void tickPlayer(ServerPlayer player) {
		if (!(player.level() instanceof ServerLevel level) || !wearingFullSet(player)) {
			return;
		}

		BlockState below = level.getBlockState(player.blockPosition().below());
		if (!boostsSpeed(below)) {
			return;
		}

		GameUtil.effect(level, "speed").ifPresent(holder ->
				player.addEffect(new MobEffectInstance(holder, EFFECT_TICKS, SPEED_AMPLIFIER, true, false, false)));
	}

	private static boolean wearingFullSet(ServerPlayer player) {
		return player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.TITANIUM_HELMET)
				&& player.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.TITANIUM_CHESTPLATE)
				&& player.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.TITANIUM_LEGGINGS)
				&& player.getItemBySlot(EquipmentSlot.FEET).is(ModItems.TITANIUM_BOOTS);
	}

	/** Grass blocks and the common stone types. */
	private static boolean boostsSpeed(BlockState state) {
		return state.is(Blocks.GRASS_BLOCK)
				|| state.is(BlockTags.BASE_STONE_OVERWORLD)   // stone, granite, diorite, andesite, tuff, deepslate
				|| state.is(BlockTags.STONE_BRICKS)
				|| state.is(Blocks.COBBLESTONE)
				|| state.is(Blocks.MOSSY_COBBLESTONE)
				|| state.is(Blocks.SMOOTH_STONE);
	}

	private TitaniumEvents() {
	}
}
