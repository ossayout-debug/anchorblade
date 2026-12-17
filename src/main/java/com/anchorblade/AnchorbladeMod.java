package com.anchorblade;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.enchantment.Enchantment;

public class AnchorbladeMod implements ModInitializer {
	public static final String MOD_ID = "anchorblade";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	/** Data-driven enchantments (see data/anchorblade/enchantment/*.json). Behaviour is implemented in code. */
	public static final ResourceKey<Enchantment> REELING =
			ResourceKey.create(Registries.ENCHANTMENT, id("reeling"));
	public static final ResourceKey<Enchantment> MAELSTROM =
			ResourceKey.create(Registries.ENCHANTMENT, id("maelstrom"));
	public static final ResourceKey<Enchantment> STUN =
			ResourceKey.create(Registries.ENCHANTMENT, id("stun"));
	public static final ResourceKey<Enchantment> SHADOWS =
			ResourceKey.create(Registries.ENCHANTMENT, id("shadows"));
	public static final ResourceKey<Enchantment> RANDOMIZER =
			ResourceKey.create(Registries.ENCHANTMENT, id("randomizer"));

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		ModSounds.init();
		ModItems.init();
		ModEntityTypes.init();
		HeadedbladeEvents.register();
		HalberdEvents.register();
		TitaniumEvents.register();

		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
				.register(output -> output.accept(ModItems.ANCHORBLADE));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT)
				.register(output -> {
					output.accept(ModItems.HEADEDBLADE);
					output.accept(ModItems.END_HALBERD);
					output.accept(ModItems.TITANIUM_HELMET);
					output.accept(ModItems.TITANIUM_CHESTPLATE);
					output.accept(ModItems.TITANIUM_LEGGINGS);
					output.accept(ModItems.TITANIUM_BOOTS);
				});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS)
				.register(output -> output.accept(ModItems.TITANIUM_INGOT));
	}
}
