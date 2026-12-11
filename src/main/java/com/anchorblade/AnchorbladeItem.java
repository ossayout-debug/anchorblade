package com.anchorblade;

import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.level.Level;

/**
 * Left-click / hold to mine and fight like a netherite pickaxe.
 * Right-click (either hand, so it can be dual-wielded) to throw it.
 */
public class AnchorbladeItem extends Item implements ProjectileItem {
	private static final float THROW_SPEED = 1.5F;
	private static final float THROW_INACCURACY = 0.4F;

	public AnchorbladeItem(Properties properties) {
		super(properties);
	}

	@Override
	public Projectile asProjectile(Level level, Position position, ItemStack stack, Direction direction) {
		return new AnchorbladeEntity(level, position.x(), position.y(), position.z(), stack);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);

		level.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.8F,
				0.6F / (level.getRandom().nextFloat() * 0.4F + 0.8F));

		// Spawn on the server only. The entity keeps its own one-item copy of this stack,
		// so enchantments (e.g. Reeling) and durability travel with the thrown anchor.
		if (level instanceof ServerLevel serverLevel) {
			Projectile.spawnProjectileFromRotation(AnchorbladeEntity::new,
					serverLevel,
					stack,
					player,
					0.0F,
					THROW_SPEED,
					THROW_INACCURACY);
		}

		player.awardStat(Stats.ITEM_USED.get(this));
		stack.consume(1, player);
		return InteractionResult.SUCCESS;
	}
}
