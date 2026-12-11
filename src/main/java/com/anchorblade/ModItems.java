package com.anchorblade;

import java.util.function.Function;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;

public final class ModItems {
	public static final ResourceKey<Item> ANCHORBLADE_KEY =
			ResourceKey.create(Registries.ITEM, AnchorbladeMod.id("anchorblade"));

	// Netherite-tier pickaxe stats (mining + melee), plus the throw behaviour from AnchorbladeItem.
	public static final Item ANCHORBLADE = register(
			ANCHORBLADE_KEY,
			AnchorbladeItem::new,
			new Item.Properties().pickaxe(ToolMaterial.NETHERITE, 2.0F, -3.0F)
	);

	private static <T extends Item> T register(ResourceKey<Item> key, Function<Item.Properties, T> factory, Item.Properties properties) {
		T item = factory.apply(properties.setId(key));
		return Registry.register(BuiltInRegistries.ITEM, key, item);
	}

	public static void init() {
		// Forces class loading, which registers the items.
	}

	private ModItems() {
	}
}
