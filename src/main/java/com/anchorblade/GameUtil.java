package com.anchorblade;

import java.util.Optional;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/** Small lookups shared by the items. Vanilla effects are found by id so no constant names are needed. */
public final class GameUtil {
	public static boolean hasEnchantment(ServerLevel server, ItemStack stack, ResourceKey<Enchantment> key) {
		return server.registryAccess()
				.lookupOrThrow(Registries.ENCHANTMENT)
				.get(key)
				.map(holder -> EnchantmentHelper.getItemEnchantmentLevel(holder, stack) > 0)
				.orElse(false);
	}

	public static Optional<Holder.Reference<MobEffect>> effect(ServerLevel server, String vanillaId) {
		ResourceKey<MobEffect> key = ResourceKey.create(Registries.MOB_EFFECT, Identifier.fromNamespaceAndPath("minecraft", vanillaId));
		return server.registryAccess().lookupOrThrow(Registries.MOB_EFFECT).get(key);
	}

	public static boolean hasEffect(ServerLevel server, LivingEntity entity, String vanillaId) {
		return effect(server, vanillaId).map(holder -> entity.hasEffect(holder)).orElse(false);
	}

	private GameUtil() {
	}
}
