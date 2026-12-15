package com.anchorblade;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * The End Halberd's Randomizer enchantment: right-click another player with the halberd and their hotbar is scrambled.
 * Every hotbar slot ends up holding a different slot's item, so nothing stays where it was.
 */
public final class HalberdEvents {
	private static final long COOLDOWN_TICKS = 20L * 10L;   // 10 seconds between scrambles per user
	private static final Map<UUID, Long> READY_AT = new ConcurrentHashMap<>();

	public static void register() {
		UseEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
			if (hand != InteractionHand.MAIN_HAND
					|| !(level instanceof ServerLevel server)
					|| !(player instanceof ServerPlayer user)
					|| !(entity instanceof ServerPlayer target)
					|| target == user) {
				return InteractionResult.PASS;
			}

			ItemStack held = user.getMainHandItem();
			if (!held.is(ModItems.END_HALBERD) || !GameUtil.hasEnchantment(server, held, AnchorbladeMod.RANDOMIZER)) {
				return InteractionResult.PASS;
			}

			long now = server.getGameTime();
			long readyAt = READY_AT.getOrDefault(user.getUUID(), 0L);
			if (now < readyAt) {
				user.sendSystemMessage(Component.literal("Randomizer is recharging: " + ((readyAt - now + 19L) / 20L) + "s"));
				return InteractionResult.FAIL;
			}
			READY_AT.put(user.getUUID(), now + COOLDOWN_TICKS);

			shuffleHotbar(server, target);

			server.playSound(null, target.getX(), target.getY(), target.getZ(), ModSounds.HEADEDBLADE_STUN,
					SoundSource.PLAYERS, 1.0F, 0.6F);
			server.sendParticles(ParticleTypes.PORTAL, target.getX(), target.getY() + 1.0, target.getZ(),
					40, 0.5, 0.8, 0.5, 0.5);
			target.sendSystemMessage(Component.literal("Your hotbar was scrambled!"));
			return InteractionResult.SUCCESS;
		});
	}

	/** Moves every hotbar item to a different slot (a random cycle with no fixed points - Sattolo's algorithm). */
	private static void shuffleHotbar(ServerLevel server, ServerPlayer target) {
		Inventory inventory = target.getInventory();
		ItemStack[] old = new ItemStack[9];
		for (int slot = 0; slot < 9; slot++) {
			old[slot] = inventory.getItem(slot).copy();
		}

		int[] source = new int[9];
		for (int i = 0; i < 9; i++) {
			source[i] = i;
		}
		for (int i = 8; i > 0; i--) {
			int j = server.getRandom().nextInt(i);   // 0 .. i-1, never i itself
			int tmp = source[i];
			source[i] = source[j];
			source[j] = tmp;
		}

		for (int slot = 0; slot < 9; slot++) {
			inventory.setItem(slot, old[source[slot]]);
		}
	}

	private HalberdEvents() {
	}
}
