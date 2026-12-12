package com.anchorblade;

import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Server-side upkeep for the Headedblade:
 * - Gives you the off-hand twin while the real blade is your selected item, and takes it away again afterwards.
 * - Keeps the twin from leaking anywhere else (other slots, your cursor, the swap-hands key).
 * - Shows the dizzy sparks over stunned creatures.
 */
public final class HeadedbladeEvents {
	private static final Set<UUID> WARNED = ConcurrentHashMap.newKeySet();
	private static final Map<LivingEntity, Long> STUNNED = new ConcurrentHashMap<>();

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				tickPlayer(player);
			}
			tickStunSparks();
		});
	}

	public static void markStunned(LivingEntity entity, long untilGameTime) {
		STUNNED.put(entity, untilGameTime);
	}

	private static void tickPlayer(ServerPlayer player) {
		ItemStack main = player.getMainHandItem();
		ItemStack off = player.getOffhandItem();

		// The swap-hands key moved the twin into the main hand: put things back.
		if (main.is(ModItems.HEADEDBLADE_OFFHAND)) {
			if (off.is(ModItems.HEADEDBLADE)) {
				player.setItemInHand(InteractionHand.MAIN_HAND, off.copy());
				player.setItemInHand(InteractionHand.OFF_HAND, main.copy());
			} else {
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			}
			main = player.getMainHandItem();
			off = player.getOffhandItem();
		}

		UUID id = player.getUUID();
		if (main.is(ModItems.HEADEDBLADE)) {
			if (off.isEmpty()) {
				player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.HEADEDBLADE_OFFHAND));
				WARNED.remove(id);
			} else if (!off.is(ModItems.HEADEDBLADE_OFFHAND)) {
				// Something else is in the off-hand: the blade needs both hands.
				if (WARNED.add(id)) {
					player.sendSystemMessage(Component.literal("The Headedblade needs both hands. Free your off-hand to wield it."));
				}
			}
		} else {
			WARNED.remove(id);
			if (off.is(ModItems.HEADEDBLADE_OFFHAND)) {
				player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
			}
		}

		// The twin must never end up anywhere else.
		Inventory inventory = player.getInventory();
		for (int slot = 0; slot < 36; slot++) {
			if (inventory.getItem(slot).is(ModItems.HEADEDBLADE_OFFHAND)) {
				inventory.setItem(slot, ItemStack.EMPTY);
			}
		}
		if (player.containerMenu.getCarried().is(ModItems.HEADEDBLADE_OFFHAND)) {
			player.containerMenu.setCarried(ItemStack.EMPTY);
		}
	}

	private static void tickStunSparks() {
		Iterator<Map.Entry<LivingEntity, Long>> it = STUNNED.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<LivingEntity, Long> entry = it.next();
			LivingEntity entity = entry.getKey();
			if (!entity.isAlive() || !(entity.level() instanceof ServerLevel server) || server.getGameTime() >= entry.getValue()) {
				it.remove();
				continue;
			}

			long now = server.getGameTime();
			if (now % 3 == 0) {
				for (int k = 0; k < 4; k++) {
					double angle = now * 0.35 + k * (Math.PI / 2.0);
					server.sendParticles(ParticleTypes.ELECTRIC_SPARK,
							entity.getX() + Math.cos(angle) * 0.55,
							entity.getY() + entity.getBbHeight() + 0.3,
							entity.getZ() + Math.sin(angle) * 0.55,
							1, 0, 0, 0, 0);
				}
			}
		}
	}

	private HeadedbladeEvents() {
	}
}
