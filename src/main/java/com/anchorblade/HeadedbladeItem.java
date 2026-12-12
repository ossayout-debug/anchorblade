package com.anchorblade;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The Headedblade: a fast, light, short-reach fire blade that needs BOTH hands.
 *
 * - While it is your selected item, its twin appears in your off-hand (see HeadedbladeEvents). The off-hand has to be empty.
 * - Every hit has a 10% chance to set the target on fire (an automatic "Fire Aspect").
 * - Right-click: Inferno. Scorches the ground around you and burns everything nearby for 4 hearts.
 *   Fire Resistance is the only way to avoid the damage.
 * - Stun enchantment: every 10th hit stuns the target for 4 seconds.
 *
 * The same class is used for the real item and for the off-hand twin ("offhandCopy"), which does nothing on its own.
 */
public class HeadedbladeItem extends Item {
	// ---- Inferno (right-click) tuning
	private static final double ABILITY_RADIUS = 4.5D;
	private static final float ABILITY_DAMAGE = 8.0F;               // 8 health = 4 hearts
	private static final long ABILITY_COOLDOWN_TICKS = 20L * 10L;   // 10 seconds
	private static final int ABILITY_BURN_TICKS = 60;               // 3 seconds of burning on top
	private static final boolean PLACE_FIRE_BLOCKS = true;          // set to false to only burn creatures, not the ground

	// ---- Hit tuning
	private static final float IGNITE_CHANCE = 0.10F;               // 10%
	private static final int IGNITE_TICKS = 80;                     // 4 seconds
	private static final int STUN_EVERY_HITS = 10;
	private static final int STUN_TICKS = 80;                       // 4 seconds

	private static final Map<UUID, Long> ABILITY_READY_AT = new ConcurrentHashMap<>();
	private static final Map<UUID, Long> LAST_MESSAGE_AT = new ConcurrentHashMap<>();
	private static final Map<UUID, Integer> HIT_COUNTS = new ConcurrentHashMap<>();

	private final boolean offhandCopy;

	public HeadedbladeItem(Properties properties, boolean offhandCopy) {
		super(properties);
		this.offhandCopy = offhandCopy;
	}

	// ------------------------------------------------------------------ right-click: Inferno

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (offhandCopy) {
			return InteractionResult.PASS;
		}
		if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer serverPlayer)) {
			return InteractionResult.SUCCESS; // client side: just swing
		}

		long now = server.getGameTime();

		if (!serverPlayer.getOffhandItem().is(ModItems.HEADEDBLADE_OFFHAND)) {
			tell(serverPlayer, now, "The Headedblade needs both hands. Free your off-hand.");
			return InteractionResult.FAIL;
		}

		long readyAt = ABILITY_READY_AT.getOrDefault(serverPlayer.getUUID(), 0L);
		if (now < readyAt) {
			long secondsLeft = (readyAt - now + 19L) / 20L;
			tell(serverPlayer, now, "Inferno is recharging: " + secondsLeft + "s");
			return InteractionResult.FAIL;
		}

		ABILITY_READY_AT.put(serverPlayer.getUUID(), now + ABILITY_COOLDOWN_TICKS);
		erupt(server, serverPlayer);
		return InteractionResult.SUCCESS;
	}

	private static void tell(ServerPlayer player, long now, String message) {
		long last = LAST_MESSAGE_AT.getOrDefault(player.getUUID(), -100L);
		if (now - last >= 20L) {
			LAST_MESSAGE_AT.put(player.getUUID(), now);
			player.sendSystemMessage(Component.literal(message));
		}
	}

	private static void erupt(ServerLevel server, ServerPlayer player) {
		Vec3 c = player.position();

		// Sounds.
		server.playSound(null, c.x, c.y, c.z, ModSounds.HEADEDBLADE_INFERNO, SoundSource.PLAYERS, 1.2F, 1.0F);
		server.playSound(null, c.x, c.y, c.z, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.0F, 0.7F);

		// VFX: rings of flame that shoot outwards, plus lava sparks and smoke.
		double[] radii = {1.0D, 2.2D, 3.4D, ABILITY_RADIUS};
		for (double r : radii) {
			int points = Math.max(10, (int) (r * 9));
			for (int i = 0; i < points; i++) {
				double a = i * (Math.PI * 2.0 / points);
				double dx = Math.cos(a);
				double dz = Math.sin(a);
				// count 0 = one particle whose velocity is (dx, dy, dz) * speed
				server.sendParticles(ParticleTypes.FLAME, c.x + dx * r, c.y + 0.15, c.z + dz * r, 0, dx, 0.12, dz, 0.22);
			}
		}
		server.sendParticles(ParticleTypes.LAVA, c.x, c.y + 0.4, c.z, 24, ABILITY_RADIUS * 0.4, 0.3, ABILITY_RADIUS * 0.4, 0.0);
		server.sendParticles(ParticleTypes.SMOKE, c.x, c.y + 0.5, c.z, 30, ABILITY_RADIUS * 0.4, 0.4, ABILITY_RADIUS * 0.4, 0.02);
		server.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y + 0.3, c.z, 1, 0, 0, 0, 0);

		// Scorch the ground in a ring around the player (never right at their feet).
		if (PLACE_FIRE_BLOCKS) {
			BlockPos origin = player.blockPosition();
			int r = (int) Math.ceil(ABILITY_RADIUS);
			for (int dx = -r; dx <= r; dx++) {
				for (int dz = -r; dz <= r; dz++) {
					double dist = Math.sqrt(dx * dx + dz * dz);
					if (dist < 1.9D || dist > ABILITY_RADIUS) {
						continue;
					}
					if (server.getRandom().nextFloat() > 0.55F) {
						continue;
					}
					for (int dy = 2; dy >= -3; dy--) {
						BlockPos pos = origin.offset(dx, dy, dz);
						BlockPos below = pos.below();
						if (server.getBlockState(pos).isAir() && server.getBlockState(below).isFaceSturdy(server, below, Direction.UP)) {
							server.setBlockAndUpdate(pos, Blocks.FIRE.defaultBlockState());
							break;
						}
					}
				}
			}
		}

		// Burn everything nearby. Fire damage ignores armor; Fire Resistance is the only counter.
		AABB box = player.getBoundingBox().inflate(ABILITY_RADIUS, 3.0D, ABILITY_RADIUS);
		for (LivingEntity target : server.getEntitiesOfClass(LivingEntity.class, box,
				e -> e != player && e.isAlive() && !e.isSpectator())) {
			double dist = Math.hypot(target.getX() - player.getX(), target.getZ() - player.getZ());
			if (dist > ABILITY_RADIUS) {
				continue;
			}

			double bodyY = target.getY() + target.getBbHeight() * 0.5D;
			if (GameUtil.hasEffect(server, target, "fire_resistance")) {
				// Resisted: just a puff of smoke.
				server.sendParticles(ParticleTypes.SMOKE, target.getX(), bodyY, target.getZ(), 8, 0.2, 0.3, 0.2, 0.01);
				continue;
			}

			target.hurtServer(server, server.damageSources().onFire(), ABILITY_DAMAGE);
			if (!target.fireImmune()) {
				target.setRemainingFireTicks(ABILITY_BURN_TICKS);
			}
			server.sendParticles(ParticleTypes.FLAME, target.getX(), bodyY, target.getZ(), 14, 0.3, 0.4, 0.3, 0.04);
		}
	}

	// ------------------------------------------------------------------ on hit: auto fire aspect + Stun

	@Override
	public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		super.hurtEnemy(stack, target, attacker);

		if (offhandCopy || !(attacker instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel server)) {
			return;
		}
		if (!player.getOffhandItem().is(ModItems.HEADEDBLADE_OFFHAND)) {
			return; // it needs both hands
		}

		double bodyY = target.getY() + target.getBbHeight() * 0.5D;

		// Hit VFX + sound.
		server.sendParticles(ParticleTypes.FLAME, target.getX(), bodyY, target.getZ(), 8, 0.25, 0.3, 0.25, 0.03);
		server.playSound(null, target.getX(), bodyY, target.getZ(), ModSounds.HEADEDBLADE_HIT,
				SoundSource.PLAYERS, 0.8F, 0.9F + server.getRandom().nextFloat() * 0.3F);

		// 10% chance to set the target on fire.
		if (server.getRandom().nextFloat() < IGNITE_CHANCE && !target.fireImmune()) {
			target.setRemainingFireTicks(IGNITE_TICKS);
			server.sendParticles(ParticleTypes.LAVA, target.getX(), bodyY, target.getZ(), 10, 0.3, 0.4, 0.3, 0.0);
			server.sendParticles(ParticleTypes.FLAME, target.getX(), bodyY, target.getZ(), 20, 0.35, 0.45, 0.35, 0.06);
			server.playSound(null, target.getX(), bodyY, target.getZ(), ModSounds.HEADEDBLADE_IGNITE,
					SoundSource.PLAYERS, 0.9F, 1.0F);
		}

		// Stun enchantment: every 10th hit.
		if (GameUtil.hasEnchantment(server, stack, AnchorbladeMod.STUN)) {
			int hits = HIT_COUNTS.merge(player.getUUID(), 1, Integer::sum);
			if (hits >= STUN_EVERY_HITS) {
				HIT_COUNTS.put(player.getUUID(), 0);
				stun(server, target);
			}
		}
	}

	private static void stun(ServerLevel server, LivingEntity target) {
		// Slowness VII roots them, Weakness stops their damage, Mining Fatigue stops them breaking blocks.
		applyEffect(server, target, "slowness", 6);
		applyEffect(server, target, "weakness", 9);
		applyEffect(server, target, "mining_fatigue", 4);

		HeadedbladeEvents.markStunned(target, server.getGameTime() + STUN_TICKS);

		double headY = target.getY() + target.getBbHeight();
		server.playSound(null, target.getX(), headY, target.getZ(), ModSounds.HEADEDBLADE_STUN,
				SoundSource.PLAYERS, 1.0F, 1.0F);
		server.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), headY + 0.2, target.getZ(), 24, 0.4, 0.2, 0.4, 0.3);
		server.sendParticles(ParticleTypes.CRIT, target.getX(), headY, target.getZ(), 16, 0.4, 0.2, 0.4, 0.25);
	}

	private static void applyEffect(ServerLevel server, LivingEntity target, String vanillaId, int amplifier) {
		GameUtil.effect(server, vanillaId).ifPresent(
				holder -> target.addEffect(new MobEffectInstance(holder, STUN_TICKS, amplifier, false, true, true)));
	}
}
