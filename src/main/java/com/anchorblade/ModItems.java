package com.anchorblade;

import java.util.function.Function;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;

public final class ModItems {
	public static final ResourceKey<Item> ANCHORBLADE_KEY =
			ResourceKey.create(Registries.ITEM, AnchorbladeMod.id("anchorblade"));

	// Netherite-tier pickaxe stats (mining + melee), plus the throw behaviour from AnchorbladeItem.
	// Swings use the spear-style "stab" animation (vanilla swing_animation component).
	public static final Item ANCHORBLADE = register(
			ANCHORBLADE_KEY,
			AnchorbladeItem::new,
			withComponent(
					new Item.Properties().pickaxe(ToolMaterial.NETHERITE, 2.0F, -3.0F),
					DataComponents.SWING_ANIMATION,
					"{\"type\":\"stab\",\"duration\":14}")
	);

	/**
	 * Sets a default item component from its JSON form. Using the component's own codec keeps this independent
	 * of the exact class names behind it.
	 */
	private static <T> Item.Properties withComponent(Item.Properties properties, DataComponentType<T> type, String json) {
		T value = type.codecOrThrow()
				.parse(JsonOps.INSTANCE, JsonParser.parseString(json))
				.result()
				.orElseThrow(() -> new IllegalStateException("Could not decode " + type + " from " + json));
		return properties.component(type, value);
	}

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
