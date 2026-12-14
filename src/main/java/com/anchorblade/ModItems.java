package com.anchorblade;

import java.util.Optional;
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
	public static final ResourceKey<Item> HEADEDBLADE_KEY =
			ResourceKey.create(Registries.ITEM, AnchorbladeMod.id("headedblade"));
	public static final ResourceKey<Item> HEADEDBLADE_OFFHAND_KEY =
			ResourceKey.create(Registries.ITEM, AnchorbladeMod.id("headedblade_offhand"));
	public static final ResourceKey<Item> END_HALBERD_KEY =
			ResourceKey.create(Registries.ITEM, AnchorbladeMod.id("end_halberd"));
	public static final ResourceKey<Item> CHAIN_LINK_KEY =
			ResourceKey.create(Registries.ITEM, AnchorbladeMod.id("chain_link"));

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

	// Iron-tier sword with LESS damage (4 instead of 6), a FASTER swing (2.8/s instead of 1.6/s) and SHORTER reach.
	// Default "whack" swing animation. Needs both hands, see HeadedbladeItem / HeadedbladeEvents.
	public static final Item HEADEDBLADE = register(
			HEADEDBLADE_KEY,
			properties -> new HeadedbladeItem(properties, false),
			withComponent(
					new Item.Properties().sword(ToolMaterial.IRON, 1.0F, -1.2F),
					DataComponents.ATTACK_RANGE,
					// Both spellings are given on purpose: the decoder ignores keys it does not know.
					"{\"max_reach\":2.4,\"max_range\":2.4,\"max_creative_reach\":2.8,\"max_creative_range\":2.8,\"hitbox_margin\":0.3}")
	);

	// The second blade. It only exists in your off-hand while you hold the Headedblade and is never obtainable on its own.
	public static final Item HEADEDBLADE_OFFHAND = register(
			HEADEDBLADE_OFFHAND_KEY,
			properties -> new HeadedbladeItem(properties, true),
			new Item.Properties().stacksTo(1)
	);

	// A big netherite-tier axe with a very slow swing: 14 damage, one attack every 3 seconds (attack speed 0.33/s).
	// Built with Item.Properties#axe, so it breaks shields like a normal axe, counts as an axe for enchanting and
	// is enchantable like one. The Endurance enchantment (data/anchorblade/enchantment/endurance.json) adds armor while held.
	public static final Item END_HALBERD = register(
			END_HALBERD_KEY,
			Item::new,
			new Item.Properties().axe(ToolMaterial.NETHERITE, 9.0F, -3.667F)
	);

	// Only used to draw the visible chain behind the thrown anchor (experimental chain build). Not in any creative tab.
	public static final Item CHAIN_LINK = register(
			CHAIN_LINK_KEY,
			Item::new,
			new Item.Properties()
	);

	/**
	 * Sets a default item component from its JSON form. Using the component's own codec keeps this independent
	 * of the exact class names behind it. If the JSON does not decode, the component is skipped (and logged)
	 * instead of crashing the game.
	 */
	private static <T> Item.Properties withComponent(Item.Properties properties, DataComponentType<T> type, String json) {
		Optional<T> value = type.codecOrThrow()
				.parse(JsonOps.INSTANCE, JsonParser.parseString(json))
				.result();
		if (value.isEmpty()) {
			AnchorbladeMod.LOGGER.warn("Could not decode default component {} from {}", type, json);
			return properties;
		}
		return properties.component(type, value.get());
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
