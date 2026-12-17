package com.anchorblade;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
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
					.updateInterval(1)
					.build(ANCHORBLADE_KEY)
	);

	public static final ResourceKey<EntityType<?>> SHADOW_CLONE_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, AnchorbladeMod.id("shadow_clone"));

	public static final EntityType<ShadowCloneEntity> SHADOW_CLONE = registerShadowClone();

	private static EntityType<ShadowCloneEntity> registerShadowClone() {
		EntityType<ShadowCloneEntity> type = Registry.register(
				BuiltInRegistries.ENTITY_TYPE,
				SHADOW_CLONE_KEY,
				EntityType.Builder.<ShadowCloneEntity>of(ShadowCloneEntity::new, MobCategory.MISC)
						.sized(0.6F, 1.95F)
						.clientTrackingRange(8)
						.noSave()
						.build(SHADOW_CLONE_KEY)
		);
		FabricDefaultAttributeRegistry.register(type, ShadowCloneEntity.createShadowAttributes());
		return type;
	}

	public static void init() {
		// Forces class loading, which registers the entity type.
	}

	private ModEntityTypes() {
	}
}
