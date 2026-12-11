package com.anchorblade;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.enchantment.Enchantment;

public class AnchorbladeMod implements ModInitializer {
	public static final String MOD_ID = "anchorblade";

	/** Data-driven enchantment (see data/anchorblade/enchantment/reeling.json). Behaviour is implemented in AnchorbladeEntity. */
	public static final ResourceKey<Enchantment> REELING =
			ResourceKey.create(Registries.ENCHANTMENT, id("reeling"));

	/** Data-driven enchantment (see data/anchorblade/enchantment/maelstrom.json). Behaviour is implemented in AnchorbladeEntity. */
	public static final ResourceKey<Enchantment> MAELSTROM =
			ResourceKey.create(Registries.ENCHANTMENT, id("maelstrom"));

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		ModItems.init();
		ModEntityTypes.init();

		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
				.register(output -> output.accept(ModItems.ANCHORBLADE));
	}
}
