package com.anchorblade;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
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
 * - Flies with a glowing trail and a chain of particles back to the thrower.
 * - Hits an entity: damage + a big shove along the flight direction.
 * - Hits a block: shockwave that knocks back every living entity in a radius (including the thrower,
 *   so throwing it at your own feet launches you - "pogo jumping").
 * - Reeling: no shove/shockwave; instead it pulls the hit entity to you, or pulls you to the block (grapple).
 * - Maelstrom: hooks the hit creature, swings it around you for 2 seconds, then hurls it about 15 blocks
 *   in the direction you are looking for 10 damage (5 hearts). 60 second cooldown per player.
 * - Afterwards the item returns to the thrower's inventory (or drops if that's impossible).
 */
public class AnchorbladeEntity extends ThrowableItemProjectile {
	// ---- Throw / hit tuning
	private static final float DIRECT_DAMAGE = 7.0F;
	private static final double DIRECT_KNOCKBACK = 1.6D;
	private static final double SHOCKWAVE_RADIUS = 3.5D;
	private static final double SHOCKWAVE_STRENGTH = 1.5D;
	private static final double REEL_STRENGTH = 1.7D;
	private static final int MAX_FLIGHT_TICKS = 80;

	// ---- Maelstrom tuning
	private static final int WHIRL_TICKS = 40;                 // 2 seconds of spinning
	private static final double WHIRL_REVOLUTIONS = 3.0D;      // full circles during the spin
	private static final double WHIRL_RADIUS = 2.6D;           // how far from you the victim orbits
	private static final float WHIRL_DAMAGE = 10.0F;           // 10 health = 5 hearts
	private static final long WHIRL_COOLDOWN_TICKS = 20L * 60L; // 60 seconds
	// Launch speed worked out for roughly 15 blocks of travel on flat ground (vanilla air drag + gravity).
	private static final double FLING_HORIZONTAL = 1.57D;
	private static final double FLING_VERTICAL = 0.73D;

	// ---- Trail look
	private static final DustParticleOptions CHAIN_PARTICLE = new DustParticleOptions(0x9AA4AE, 0.55F);

	/** Per-player time (game ticks) at which Maelstrom is ready again. */
	private static final Map<UUID, Long> MAELSTROM_READY_AT = new ConcurrentHashMap<>();

	// Server-side only state for an active Maelstrom spin.
	private Entity whirlTarget;
	private int whirlTicks;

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

	// ------------------------------------------------------------------ ticking

	@Override
	public void tick() {
		// While spinning a victim we drive the anchor ourselves instead of flying.
		if (whirlTarget != null) {
			if (level() instanceof ServerLevel server) {
				tickWhirl(server);
			}
			return;
		}

		super.tick();

		if (level() instanceof ServerLevel server && !isRemoved()) {
			if (tickCount > MAX_FLIGHT_TICKS) {
				// Don't let a missed throw fly forever.
				giveBack(server, position());
				discard();
				return;
			}
			flightTrail(server);
		}
	}

	private void flightTrail(ServerLevel server) {
		Vec3 here = position().add(0, 0.25, 0);
		server.sendParticles(ParticleTypes.ENCHANTED_HIT, here.x, here.y, here.z, 2, 0.08, 0.08, 0.08, 0.0);
		server.sendParticles(ParticleTypes.CLOUD, here.x, here.y, here.z, 1, 0.02, 0.02, 0.02, 0.0);
		if (tickCount % 2 == 0) {
			drawChain(server, getOwner(), here);
		}
	}

	/** A dotted line of grey "links" from the thrower to the anchor. */
	private static void drawChain(ServerLevel server, Entity owner, Vec3 end) {
		if (owner == null || owner.level() != server) {
			return;
		}
		Vec3 start = owner.getEyePosition().subtract(0, 0.55, 0);
		Vec3 line = end.subtract(start);
		double length = line.length();
		if (length < 0.8 || length > 48.0) {
			return;
		}
		int links = Mth.clamp((int) (length / 0.55), 1, 90);
		for (int i = 1; i < links; i++) {
			Vec3 p = start.add(line.scale((double) i / links));
			server.sendParticles(CHAIN_PARTICLE, p.x, p.y, p.z, 1, 0, 0, 0, 0);
		}
	}

	// ------------------------------------------------------------------ hits

	@Override
	protected void onHitEntity(EntityHitResult hitResult) {
		super.onHitEntity(hitResult);
		if (!(level() instanceof ServerLevel server)) {
			return;
		}

		Entity target = hitResult.getEntity();
		Entity owner = getOwner();

		// Maelstrom: hook the creature and spin it (if it's off cooldown).
		if (target instanceof LivingEntity && target != owner
				&& owner instanceof ServerPlayer player
				&& hasEnchantment(server, AnchorbladeMod.MAELSTROM)) {
			long now = server.getGameTime();
			long readyAt = MAELSTROM_READY_AT.getOrDefault(player.getUUID(), 0L);
			if (now >= readyAt) {
				MAELSTROM_READY_AT.put(player.getUUID(), now + WHIRL_COOLDOWN_TICKS);
				startWhirl(server, target);
				return;
			}
			long secondsLeft = (readyAt - now + 19L) / 20L;
			player.sendSystemMessage(Component.literal("Maelstrom is recharging: " + secondsLeft + "s"));
		}

		DamageSource source = damageSources().thrown(this, owner);
		target.hurtServer(server, source, DIRECT_DAMAGE);

		if (hasEnchantment(server, AnchorbladeMod.REELING) && owner != null) {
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

		impactEffects(server, hitResult.getLocation());
	}

	@Override
	protected void onHitBlock(BlockHitResult hitResult) {
		super.onHitBlock(hitResult);
		if (!(level() instanceof ServerLevel server)) {
			return;
		}

		Vec3 center = hitResult.getLocation();
		Entity owner = getOwner();

		if (hasEnchantment(server, AnchorbladeMod.REELING) && owner != null) {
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

		// A Maelstrom spin keeps the anchor alive; it is cleaned up when the spin ends.
		if (whirlTarget != null) {
			return;
		}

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

	// ------------------------------------------------------------------ Maelstrom

	private void startWhirl(ServerLevel server, Entity target) {
		whirlTarget = target;
		whirlTicks = 0;
		setNoGravity(true);
		setDeltaMovement(Vec3.ZERO);
		server.playSound(null, target.getX(), target.getY(), target.getZ(),
				SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.8F, 0.6F);
	}

	private void tickWhirl(ServerLevel server) {
		Entity target = whirlTarget;
		Entity owner = getOwner();

		// Abort cleanly if anything we rely on went away.
		if (!(owner instanceof ServerPlayer player) || !player.isAlive() || player.level() != server
				|| !target.isAlive() || target.level() != server) {
			endWhirl(server);
			return;
		}

		whirlTicks++;

		// Steer the victim around a circle centred on the thrower.
		double angle = whirlTicks * (Math.PI * 2.0 * WHIRL_REVOLUTIONS / WHIRL_TICKS);
		Vec3 desired = new Vec3(
				player.getX() + Math.cos(angle) * WHIRL_RADIUS,
				player.getY() + 0.4,
				player.getZ() + Math.sin(angle) * WHIRL_RADIUS);
		Vec3 toDesired = desired.subtract(target.position());
		double distance = toDesired.length();
		Vec3 velocity = distance > 1.8 ? toDesired.scale(1.8 / distance) : toDesired;
		target.setDeltaMovement(velocity);
		target.fallDistance = 0;
		if (target instanceof ServerPlayer targetPlayer) {
			targetPlayer.connection.send(new ClientboundSetEntityMotionPacket(targetPlayer));
		}

		// The anchor rides along with the victim.
		setDeltaMovement(Vec3.ZERO);
		Vec3 body = new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ());
		setPos(body.x, body.y, body.z);

		// Effects.
		server.sendParticles(ParticleTypes.CLOUD, body.x, body.y, body.z, 2, 0.2, 0.2, 0.2, 0.02);
		server.sendParticles(ParticleTypes.ENCHANTED_HIT, body.x, body.y, body.z, 3, 0.25, 0.25, 0.25, 0.0);
		if (whirlTicks % 2 == 0) {
			drawChain(server, player, body);
		}
		if (whirlTicks % 4 == 0) {
			server.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.9F, 0.5F + whirlTicks * 0.02F);
		}

		if (whirlTicks >= WHIRL_TICKS) {
			fling(server, player, target);
		}
	}

	/** End of the spin: damage, then hurl the victim in the direction the thrower is looking. */
	private void fling(ServerLevel server, ServerPlayer player, Entity target) {
		Vec3 look = player.getLookAngle();
		Vec3 flat = new Vec3(look.x, 0, look.z);
		if (flat.lengthSqr() < 1.0E-4) {
			// Looking straight up/down: fling away from the thrower instead.
			Vec3 away = target.position().subtract(player.position());
			flat = new Vec3(away.x, 0, away.z);
		}
		flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : flat.normalize();

		target.hurtServer(server, damageSources().indirectMagic(this, player), WHIRL_DAMAGE);

		if (target.isAlive()) {
			target.setDeltaMovement(flat.x * FLING_HORIZONTAL, FLING_VERTICAL, flat.z * FLING_HORIZONTAL);
			target.fallDistance = 0;
			if (target instanceof ServerPlayer targetPlayer) {
				targetPlayer.connection.send(new ClientboundSetEntityMotionPacket(targetPlayer));
			}
		}

		impactEffects(server, target.position());
		endWhirl(server);
	}

	private void endWhirl(ServerLevel server) {
		whirlTarget = null;
		giveBack(server, position());
		discard();
	}

	// ------------------------------------------------------------------ helpers

	private boolean hasEnchantment(ServerLevel server, ResourceKey<Enchantment> key) {
		return server.registryAccess()
				.lookupOrThrow(Registries.ENCHANTMENT)
				.get(key)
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
