package com.anchorblade;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The thrown Anchorblade.
 *
 * - Hits an entity: damage + a big shove along the flight direction.
 * - Hits a block: shockwave that knocks back every living entity in a radius (including the thrower,
 *   so throwing it at your own feet launches you - "pogo jumping").
 * - With the Reeling enchantment: no shove/shockwave; instead it pulls the hit entity to you, or pulls you to the block (grapple).
 * - Afterwards the item returns to the thrower's inventory (or drops if that's impossible).
 */
public class AnchorbladeEntity extends ThrowableItemProjectile {
	private static final float DIRECT_DAMAGE = 7.0F;
	private static final double DIRECT_KNOCKBACK = 1.6D;
	private static final double SHOCKWAVE_RADIUS = 3.5D;
	private static final double SHOCKWAVE_STRENGTH = 1.5D;
	private static final double REEL_STRENGTH = 1.7D;
	private static final int MAX_FLIGHT_TICKS = 80;

	public AnchorbladeEntity(EntityType<? extends ThrowableItemProjectile> type, Level level) {
		super(type, level);
	}

	public AnchorbladeEntity(Level level, LivingEntity owner, ItemStack stack) {
		super(ModEntityTypes.ANCHORBLADE, owner, level, stack);
	}

	public AnchorbladeEntity(Level level, double x, double y, double z, ItemStack stack) {
		super(ModEntityTypes.ANCHORBLADE, x, y, z, level, stack);
	}

	@Override
	protected Item getDefaultItem() {
		return ModItems.ANCHORBLADE;
	}

	@Override
	public void tick() {
		super.tick();
		// Don't let a missed throw fly forever.
		if (level() instanceof ServerLevel server && !isRemoved() && tickCount > MAX_FLIGHT_TICKS) {
			giveBack(server, position());
			discard();
		}
	}

	@Override
	protected void onHitEntity(EntityHitResult hitResult) {
		super.onHitEntity(hitResult);
		if (!(level() instanceof ServerLevel server)) {
			return;
		}

		Entity target = hitResult.getEntity();
		Entity owner = getOwner();

		DamageSource source = damageSources().thrown(this, owner);
		target.hurtServer(server, source, DIRECT_DAMAGE);

		if (hasReeling(server) && owner != null) {
			// Reel the target in towards the thrower.
			Vec3 toOwner = owner.getEyePosition().subtract(target.position());
			double distance = toOwner.length();
			Vec3 dir = distance < 1.0E-3 ? new Vec3(0, 1, 0) : toOwner.scale(1.0 / distance);
			double power = Math.min(REEL_STRENGTH, 0.35 + distance * 0.12);
			launch(target, new Vec3(dir.x * power, dir.y * power + 0.15, dir.z * power));
		} else {
			// Shove along the flight direction.
			Vec3 motion = getDeltaMovement();
			Vec3 flat = new Vec3(motion.x, 0, motion.z);
			double length = flat.length();
			Vec3 dir = length < 1.0E-3 ? new Vec3(0, 0, 0) : flat.scale(1.0 / length);
			launch(target, new Vec3(dir.x * DIRECT_KNOCKBACK, 0.4, dir.z * DIRECT_KNOCKBACK));
		}

		Vec3 at = hitResult.getLocation();
		impactEffects(server, at);
	}

	@Override
	protected void onHitBlock(BlockHitResult hitResult) {
		super.onHitBlock(hitResult);
		if (!(level() instanceof ServerLevel server)) {
			return;
		}

		Vec3 center = hitResult.getLocation();
		Entity owner = getOwner();

		if (hasReeling(server) && owner != null) {
			// Grapple: pull the thrower towards the block.
			Vec3 toBlock = center.subtract(owner.getEyePosition());
			double distance = toBlock.length();
			Vec3 dir = distance < 1.0E-3 ? new Vec3(0, 1, 0) : toBlock.scale(1.0 / distance);
			double power = Math.min(REEL_STRENGTH * 1.1, 0.4 + distance * 0.1);
			launch(owner, new Vec3(dir.x * power, dir.y * power + 0.2, dir.z * power));
		} else {
			shockwave(server, center);
		}

		impactEffects(server, center);
	}

	@Override
	protected void onHit(HitResult hitResult) {
		super.onHit(hitResult);

		if (level() instanceof ServerLevel server) {
			giveBack(server, hitResult.getLocation());
			discard();
		}
	}

	private void shockwave(ServerLevel server, Vec3 center) {
		AABB box = new AABB(center, center).inflate(SHOCKWAVE_RADIUS);
		for (LivingEntity entity : server.getEntitiesOfClass(LivingEntity.class, box, e -> !e.isSpectator())) {
			Vec3 away = entity.position().add(0, entity.getBbHeight() * 0.5, 0).subtract(center);
			double distance = away.length();
			if (distance > SHOCKWAVE_RADIUS) {
				continue;
			}

			Vec3 dir = distance < 1.0E-3 ? new Vec3(0, 1, 0) : away.scale(1.0 / distance);
			double falloff = 1.0 - (distance / SHOCKWAVE_RADIUS);
			double power = SHOCKWAVE_STRENGTH * (0.35 + 0.65 * falloff);
			launch(entity, new Vec3(
					dir.x * power,
					Math.max(dir.y, 0.0) * power + 0.25 * power,
					dir.z * power));
		}
	}

	private boolean hasReeling(ServerLevel server) {
		return server.registryAccess()
				.lookupOrThrow(Registries.ENCHANTMENT)
				.get(AnchorbladeMod.REELING)
				.map(holder -> EnchantmentHelper.getItemEnchantmentLevel(holder, getItem()) > 0)
				.orElse(false);
	}

	/** Adds velocity (respecting knockback resistance) and makes sure players actually receive it. */
	private static void launch(Entity entity, Vec3 push) {
		double resistance = 0.0;
		if (entity instanceof LivingEntity living) {
			resistance = Mth.clamp(living.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
		}
		Vec3 scaled = push.scale(1.0 - resistance);
		entity.push(scaled.x, scaled.y, scaled.z);

		if (entity instanceof ServerPlayer player) {
			player.connection.send(new ClientboundSetEntityMotionPacket(player));
		}
	}

	private static void impactEffects(ServerLevel server, Vec3 at) {
		server.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0, 0, 0, 0);
		server.playSound(null, at.x, at.y, at.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.7F, 1.3F);
	}

	/** Returns the anchor to the thrower's inventory, or drops it where it landed. */
	private void giveBack(ServerLevel server, Vec3 at) {
		Entity owner = getOwner();

		// Creative players never lost the item in the first place.
		if (owner instanceof Player player && player.hasInfiniteMaterials()) {
			return;
		}

		ItemStack stack = getItem().copy();
		if (owner instanceof ServerPlayer player && player.isAlive() && player.level() == server) {
			if (player.getInventory().add(stack)) {
				return;
			}
		}

		server.addFreshEntity(new ItemEntity(server, at.x, at.y, at.z, stack));
	}
}
