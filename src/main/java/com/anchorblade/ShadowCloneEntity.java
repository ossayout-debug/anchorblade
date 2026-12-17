package com.anchorblade;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;

/**
 * A shadow of the player, summoned by the End Halberd's Shadows enchantment.
 *
 * - 20 hearts (40 health) and 5 armor points.
 * - Fights the creature its summoner last hit, never the summoner or other shadows.
 * - Fire immune, makes no loot, and fades away after 20 seconds (or when its summoner dies or leaves).
 * - Built on vanilla Zombie so it uses vanilla pathfinding and melee.
 */
public class ShadowCloneEntity extends Zombie {
	private static final double MAX_HEALTH = 40.0D;      // 20 hearts
	private static final double ARMOR = 5.0D;
	private static final double ATTACK_DAMAGE = 6.0D;    // 3 hearts per hit
	private static final double MOVE_SPEED = 0.30D;
	private static final int LIFETIME_TICKS = 20 * 20;   // 20 seconds, refreshed every time the summoner hits something
	private static final int COUNT = 3;

	/** Live shadows per summoner, so a summoner never has more than three at a time. */
	private static final Map<UUID, List<ShadowCloneEntity>> ACTIVE = new ConcurrentHashMap<>();

	private ServerPlayer summoner;   // server-side only
	private int lifeTicks;

	public ShadowCloneEntity(EntityType<? extends Zombie> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createShadowAttributes() {
		return Zombie.createAttributes()
				.add(Attributes.MAX_HEALTH, MAX_HEALTH)
				.add(Attributes.ARMOR, ARMOR)
				.add(Attributes.ATTACK_DAMAGE, ATTACK_DAMAGE)
				.add(Attributes.MOVEMENT_SPEED, MOVE_SPEED);
	}

	/** Summons up to three shadows for this player and sends them after the victim. */
	public static void summon(ServerLevel server, ServerPlayer owner, LivingEntity victim) {
		List<ShadowCloneEntity> mine = ACTIVE.computeIfAbsent(owner.getUUID(), id -> new ArrayList<>());
		mine.removeIf(clone -> clone.isRemoved() || !clone.isAlive());

		for (int i = mine.size(); i < COUNT; i++) {
			ShadowCloneEntity clone = new ShadowCloneEntity(ModEntityTypes.SHADOW_CLONE, server);
			double angle = server.getRandom().nextDouble() * Math.PI * 2.0;
			clone.setPos(owner.getX() + Math.cos(angle) * 2.0, owner.getY(), owner.getZ() + Math.sin(angle) * 2.0);
			clone.summoner = owner;
			server.addFreshEntity(clone);
			puff(server, clone);
			mine.add(clone);
		}

		for (ShadowCloneEntity clone : mine) {
			clone.summoner = owner;
			clone.lifeTicks = 0;
			clone.setTarget(victim);
		}
	}

	private static void puff(ServerLevel server, Entity entity) {
		server.sendParticles(ParticleTypes.PORTAL, entity.getX(), entity.getY() + 1.0, entity.getZ(), 24, 0.3, 0.6, 0.3, 0.3);
		server.sendParticles(ParticleTypes.SMOKE, entity.getX(), entity.getY() + 1.0, entity.getZ(), 12, 0.3, 0.6, 0.3, 0.02);
	}

	// ------------------------------------------------------------------ behaviour

	@Override
	protected void registerGoals() {
		// Not calling super: Zombie's goals would make it hunt players (including the summoner) and villagers.
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2D, true));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8D));
	}

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel server)) {
			return;
		}

		lifeTicks++;
		if (summoner == null || !summoner.isAlive() || summoner.level() != server || lifeTicks > LIFETIME_TICKS) {
			puff(server, this);
			discard();
			return;
		}

		if (tickCount % 10 == 0) {
			LivingEntity current = getTarget();
			if (current == null || !current.isAlive()) {
				// Pick up the thing the summoner is fighting, otherwise stay close to the summoner.
				LivingEntity enemy = summoner.getLastHurtMob();
				if (enemy != null && enemy.isAlive() && enemy != summoner && !(enemy instanceof ShadowCloneEntity)
						&& distanceTo(enemy) < 24.0F) {
					setTarget(enemy);
				} else {
					setTarget(null);
					if (distanceTo(summoner) > 5.0F) {
						getNavigation().moveTo(summoner, 1.2D);
					}
				}
			}
		}
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		Entity attacker = source.getEntity();
		if (attacker == summoner || attacker instanceof ShadowCloneEntity) {
			return false; // no friendly fire
		}
		return super.hurtServer(level, source, amount);
	}

	/** Shadows do not burn (no sunlight or lava damage). */
	@Override
	public boolean fireImmune() {
		return true;
	}

	/** No death animation, loot or experience: the shadow just fades. */
	@Override
	public void die(DamageSource source) {
		if (level() instanceof ServerLevel server) {
			puff(server, this);
		}
		discard();
	}
}
