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
 * Flow: FLYING -> (hit) -> RETURNING -> caught back into your inventory, like Mjolnir.
 *
 * - Flies with a bright trail and a chain of particles back to the thrower.
 * - Hits an entity: damage + a big shove along the flight direction.
 * - Hits a block: shockwave that knocks back every living entity in a radius (including the thrower,
 *   so throwing it at your own feet launches you - "pogo jumping").
 * - Reeling: entity hit = damage, then the creature is dragged to you. Block hit = the anchor sticks, you are hauled
 *   towards it faster and faster and FLUNG onwards when you arrive (sneak to let go early).
 * - Maelstrom: hooks the hit creature, swings it around you for 2 seconds, then hurls it about 15 blocks
 *   in the direction you are looking for 10 damage (5 hearts). 60 second cooldown per player.
 */
public class AnchorbladeEntity extends ThrowableItemProjectile {
	// ---- Throw / hit tuning
	private static final float DIRECT_DAMAGE = 7.0F;
	private static final double DIRECT_KNOCKBACK = 1.6D;
	private static final double SHOCKWAVE_RADIUS = 3.5D;
	private static final double SHOCKWAVE_STRENGTH = 1.5D;
	private static final int MAX_FLIGHT_TICKS = 60;

	// ---- Return flight (Mjolnir style)
	private static final int MAX_RETURN_TICKS = 100;
	private static final double RETURN_START_SPEED = 0.9D;
	private static final double RETURN_ACCELERATION = 0.15D;
	private static final double RETURN_MAX_SPEED = 2.4D;

	// ---- Reeling tuning
	private static final int REEL_SELF_MAX_TICKS = 80;          // longest haul to a block (4 seconds)
	private static final double REEL_SELF_MAX_SPEED = 1.9D;
	private static final double REEL_SELF_ARRIVE_DISTANCE = 2.6D;
	private static final double REEL_FLING_KEEP = 0.95D;         // how much of the built-up speed the fling keeps
	private static final double REEL_FLING_BOOST = 0.4D;         // extra upward kick so you sail over the anchor point
	private static final int REEL_TARGET_MAX_TICKS = 40;
	private static final double REEL_TARGET_MAX_SPEED = 1.2D;
	private static final double REEL_TARGET_ARRIVE_DISTANCE = 1.2D;

	// ---- Maelstrom tuning
	private static final int WHIRL_TICKS = 40;                  // 2 seconds of spinning
	private static final double WHIRL_REVOLUTIONS = 3.0D;       // full circles during the spin
	private static final double WHIRL_RADIUS = 2.6D;            // how far from you the victim orbits
	private static final float WHIRL_DAMAGE = 10.0F;            // 10 health = 5 hearts
	private static final long WHIRL_COOLDOWN_TICKS = 20L * 60L; // 60 seconds
	// Launch speed worked out for roughly 15 blocks of travel on flat ground (vanilla air drag + gravity).
	private static final double FLING_HORIZONTAL = 1.57D;
	private static final double FLING_VERTICAL = 0.73D;

	// ---- Trail look
	private static final DustParticleOptions CHAIN_PARTICLE = new DustParticleOptions(0xBFE9F2, 1.0F);

	/** Per-player time (game ticks) at which Maelstrom is ready again. */
	private static final Map<UUID, Long> MAELSTROM_READY_AT = new ConcurrentHashMap<>();

	private enum Mode {
		FLYING,
		WHIRLING,
		REELING_SELF,
		REELING_TARGET,
		RETURNING
	}

	// Server-side only state.
	private Mode mode = Mode.FLYING;
	private int modeTicks;
	private Entity grabbed;      // creature being whirled / reeled in
	private Vec3 anchorPoint;    // block position we are hauling the thrower towards
	private double lastReelDistance;
	private double reelSpeed;
	private int reelStuckTicks;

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
		if (!(level() instanceof ServerLevel server)) {
			super.tick(); // client: normal projectile prediction, the server drives everything else
			return;
		}

		switch (mode) {
			case FLYING -> tickFlying(server);
			case WHIRLING -> tickWhirl(server);
			case REELING_SELF -> tickReelSelf(server);
			case REELING_TARGET -> tickReelTarget(server);
			case RETURNING -> tickReturning(server);
		}
	}

	private void tickFlying(ServerLevel server) {
		super.tick();
		if (isRemoved() || mode != Mode.FLYING) {
			return; // a hit during super.tick() may have changed our mode
		}
		if (tickCount > MAX_FLIGHT_TICKS) {
			startReturn();
			return;
		}
		flightTrail(server);
	}

	private void flightTrail(ServerLevel server) {
		Vec3 here = position().add(0, 0.25, 0);
		Vec3 back = here.subtract(getDeltaMovement().scale(0.5));
		for (Vec3 p : new Vec3[] {here, back}) {
			server.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 2, 0.05, 0.05, 0.05, 0.01);
			server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.x, p.y, p.z, 2, 0.1, 0.1, 0.1, 0.01);
			server.sendParticles(ParticleTypes.ENCHANTED_HIT, p.x, p.y, p.z, 3, 0.15, 0.15, 0.15, 0.0);
		}
		if (tickCount % 2 == 0) {
			drawChain(server, getOwner(), here);
		}
	}

	/** A line of bright "links" from the thrower to the anchor. */
	private static void drawChain(ServerLevel server, Entity owner, Vec3 end) {
		if (owner == null || owner.level() != server) {
			return;
		}
		Vec3 start = owner.getEyePosition().subtract(0, 0.55, 0);
		Vec3 line = end.subtract(start);
		double length = line.length();
		if (length < 0.8 || length > 64.0) {
			return;
		}
		int links = Mth.clamp((int) (length / 0.45), 1, 80);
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

		if (hasEnchantment(server, AnchorbladeMod.REELING) && owner instanceof ServerPlayer && target != owner) {
			// Reeling: drag the creature all the way to the thrower.
			startMode(Mode.REELING_TARGET);
			grabbed = target;
			lastReelDistance = Double.MAX_VALUE;
			reelStuckTicks = 0;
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

		if (hasEnchantment(server, AnchorbladeMod.REELING) && owner instanceof ServerPlayer) {
			// Grapple: the anchor sticks in the block and hauls the thrower to it.
			startMode(Mode.REELING_SELF);
			reelSpeed = 0.0D;
			anchorPoint = center;
			lastReelDistance = Double.MAX_VALUE;
			reelStuckTicks = 0;
			setPos(center.x, center.y, center.z);
		} else {
			shockwave(server, center);
		}

		impactEffects(server, center);
	}

	@Override
	protected void onHit(HitResult hitResult) {
		super.onHit(hitResult);

		// A plain hit sends the anchor flying back to the thrower. Maelstrom / Reeling already switched modes.
		if (mode == Mode.FLYING && level() instanceof ServerLevel) {
			startReturn();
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

	// ------------------------------------------------------------------ mode changes

	private void startMode(Mode next) {
		mode = next;
		modeTicks = 0;
		setNoGravity(true);
		setDeltaMovement(Vec3.ZERO);
	}

	/** Mjolnir style: fly back to the thrower and get caught. */
	private void startReturn() {
		startMode(Mode.RETURNING);
		grabbed = null;
		anchorPoint = null;
	}

	// ------------------------------------------------------------------ returning

	private void tickReturning(ServerLevel server) {
		Entity owner = getOwner();
		modeTicks++;

		if (owner == null || !owner.isAlive() || owner.level() != server || modeTicks > MAX_RETURN_TICKS) {
			// Nobody to catch it: drop it where it is.
			giveBack(server, position());
			discard();
			return;
		}

		Vec3 goal = owner.getEyePosition().subtract(0, 0.4, 0);
		Vec3 toOwner = goal.subtract(position());
		double distance = toOwner.length();
		double speed = Math.min(RETURN_START_SPEED + modeTicks * RETURN_ACCELERATION, RETURN_MAX_SPEED);

		if (distance <= Math.max(speed, 1.2)) {
			// Caught.
			server.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
					SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.5F, 1.8F);
			giveBack(server, position());
			discard();
			return;
		}

		Vec3 velocity = toOwner.scale(speed / distance);
		setDeltaMovement(velocity);
		setPos(getX() + velocity.x, getY() + velocity.y, getZ() + velocity.z);
		faceMotion(velocity);
		flightTrail(server);
	}

	/** Points the anchor along its flight path (same convention vanilla projectiles use: yaw = atan2(x, z), pitch up = positive). */
	private void faceMotion(Vec3 velocity) {
		double horizontal = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
		setYRot((float) (Math.atan2(velocity.x, velocity.z) * (180.0D / Math.PI)));
		setXRot((float) (Math.atan2(velocity.y, horizontal) * (180.0D / Math.PI)));
	}

	// ------------------------------------------------------------------ Reeling: haul the thrower to a block

	private void tickReelSelf(ServerLevel server) {
		Entity owner = getOwner();
		modeTicks++;

		if (!(owner instanceof ServerPlayer player) || !player.isAlive() || player.level() != server
				|| anchorPoint == null || modeTicks > REEL_SELF_MAX_TICKS || player.isShiftKeyDown()) {
			startReturn();
			return;
		}

		Vec3 toAnchor = anchorPoint.subtract(player.getEyePosition());
		double distance = toAnchor.length();
		Vec3 dir = distance < 1.0E-3 ? new Vec3(0, 1, 0) : toAnchor.scale(1.0 / distance);

		// Arrived: let go and FLING the thrower onwards with all the speed they built up.
		if (distance <= REEL_SELF_ARRIVE_DISTANCE) {
			Vec3 velocity = new Vec3(
					dir.x * reelSpeed * REEL_FLING_KEEP,
					dir.y * reelSpeed * REEL_FLING_KEEP + REEL_FLING_BOOST,
					dir.z * reelSpeed * REEL_FLING_KEEP);
			player.setDeltaMovement(velocity);
			player.fallDistance = 0;
			player.connection.send(new ClientboundSetEntityMotionPacket(player));
			impactEffects(server, player.position());
			startReturn();
			return;
		}

		// Wedged against something and not getting any closer.
		reelStuckTicks = distance > lastReelDistance - 0.02 ? reelStuckTicks + 1 : 0;
		lastReelDistance = distance;
		if (reelStuckTicks > 12) {
			startReturn();
			return;
		}

		// Accelerate the whole way: the faster the pull, the harder the fling at the end.
		reelSpeed = Math.min(REEL_SELF_MAX_SPEED, 0.8 + modeTicks * 0.12);
		Vec3 velocity = dir.scale(reelSpeed);
		player.setDeltaMovement(velocity);
		player.fallDistance = 0;
		player.connection.send(new ClientboundSetEntityMotionPacket(player));

		setDeltaMovement(Vec3.ZERO);
		setPos(anchorPoint.x, anchorPoint.y, anchorPoint.z);
		if (modeTicks % 2 == 0) {
			drawChain(server, player, anchorPoint);
		}
		server.sendParticles(ParticleTypes.END_ROD, anchorPoint.x, anchorPoint.y, anchorPoint.z, 1, 0.1, 0.1, 0.1, 0.02);
	}

	// ------------------------------------------------------------------ Reeling: drag a creature to the thrower

	private void tickReelTarget(ServerLevel server) {
		Entity owner = getOwner();
		Entity target = grabbed;
		modeTicks++;

		if (!(owner instanceof ServerPlayer player) || !player.isAlive() || player.level() != server
				|| target == null || !target.isAlive() || target.level() != server
				|| modeTicks > REEL_TARGET_MAX_TICKS) {
			startReturn();
			return;
		}

		// Pull it to a spot just in front of the thrower.
		Vec3 look = player.getLookAngle();
		Vec3 flatLook = new Vec3(look.x, 0, look.z);
		flatLook = flatLook.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 0) : flatLook.normalize();
		Vec3 goal = new Vec3(player.getX() + flatLook.x * 1.6, player.getY(), player.getZ() + flatLook.z * 1.6);
		Vec3 toGoal = goal.subtract(target.position());
		double distance = toGoal.length();

		if (distance <= REEL_TARGET_ARRIVE_DISTANCE) {
			startReturn();
			return;
		}
		reelStuckTicks = distance > lastReelDistance - 0.02 ? reelStuckTicks + 1 : 0;
		lastReelDistance = distance;
		if (reelStuckTicks > 12) {
			startReturn();
			return;
		}

		double resistance = 0.0;
		if (target instanceof LivingEntity living) {
			resistance = Mth.clamp(living.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
		}
		double speed = Math.min(REEL_TARGET_MAX_SPEED, 0.5 + distance * 0.08) * (1.0 - resistance);
		Vec3 velocity = toGoal.scale(speed / distance);
		target.setDeltaMovement(velocity);
		target.fallDistance = 0;
		if (target instanceof ServerPlayer targetPlayer) {
			targetPlayer.connection.send(new ClientboundSetEntityMotionPacket(targetPlayer));
		}

		setDeltaMovement(Vec3.ZERO);
		Vec3 body = new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ());
		setPos(body.x, body.y, body.z);
		if (modeTicks % 2 == 0) {
			drawChain(server, player, body);
		}
	}

	// ------------------------------------------------------------------ Maelstrom

	private void startWhirl(ServerLevel server, Entity target) {
		startMode(Mode.WHIRLING);
		grabbed = target;
		server.playSound(null, target.getX(), target.getY(), target.getZ(),
				SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.8F, 0.6F);
	}

	private void tickWhirl(ServerLevel server) {
		Entity target = grabbed;
		Entity owner = getOwner();

		// Abort cleanly if anything we rely on went away.
		if (!(owner instanceof ServerPlayer player) || !player.isAlive() || player.level() != server
				|| target == null || !target.isAlive() || target.level() != server) {
			startReturn();
			return;
		}

		modeTicks++;

		// Steer the victim around a circle centred on the thrower.
		double angle = modeTicks * (Math.PI * 2.0 * WHIRL_REVOLUTIONS / WHIRL_TICKS);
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
		server.sendParticles(ParticleTypes.END_ROD, body.x, body.y, body.z, 2, 0.25, 0.25, 0.25, 0.02);
		server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, body.x, body.y, body.z, 2, 0.25, 0.25, 0.25, 0.01);
		if (modeTicks % 2 == 0) {
			drawChain(server, player, body);
		}
		if (modeTicks % 4 == 0) {
			server.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.9F, 0.5F + modeTicks * 0.02F);
		}

		if (modeTicks >= WHIRL_TICKS) {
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
		startReturn();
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

	/** Puts the anchor into the thrower's inventory, or drops it where it is if that's impossible. */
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
