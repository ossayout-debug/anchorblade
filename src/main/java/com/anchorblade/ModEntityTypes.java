package com.anchorblade;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntityTypes {
	public static final ResourceKey<EntityType<?>> ANCHORBLADE_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, AnchorbladeMod.id("anchorblade"));

	public static final EntityType<AnchorbladeEntity> ANCHORBLADE = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			ANCHORBLADE_KEY,
			EntityType.Builder.<AnchorbladeEntity>of(AnchorbladeEntity::new, MobCategory.MISC)
					.sized(0.5F, 0.5F)
					.clientTrackingRange(4)
					.updateInterval(10)
					.build(ANCHORBLADE_KEY)
	);

	public static void init() {
		// Forces class loading, which registers the entity type.
	}

	private ModEntityTypes() {
	}
}
