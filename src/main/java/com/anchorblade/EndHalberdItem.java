package com.anchorblade;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The End Halberd. Everything else (stats, enchanting) comes from its item properties; this adds the Shadows enchantment. */
public class EndHalberdItem extends Item {
	public EndHalberdItem(Properties properties) {
		super(properties);
	}

	@Override
	public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		super.hurtEnemy(stack, target, attacker);

		if (!(attacker instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel server)) {
			return;
		}
		if (target instanceof ShadowCloneEntity) {
			return;
		}
		if (GameUtil.hasEnchantment(server, stack, AnchorbladeMod.SHADOWS)) {
			ShadowCloneEntity.summon(server, player, target);
		}
	}
}
