package com.anchorblade;

import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;

/**
 * Titanium: stronger than diamond, weaker than netherite, with diamond durability.
 *
 *                    diamond   TITANIUM   netherite
 *  armor points         20         20          20     (vanilla diamond and netherite share the same points)
 *  toughness            2.0       2.5         3.0
 *  knockback resist.    0         0.05        0.1 per piece
 *  durability (base)    33        33          37
 *  enchantability       10        12          15
 */
public final class TitaniumArmorMaterial {
	/** Same base durability as diamond armor. */
	public static final int BASE_DURABILITY = 33;

	public static final ResourceKey<EquipmentAsset> KEY =
			ResourceKey.create(EquipmentAssets.ROOT_ID, AnchorbladeMod.id("titanium"));

	/** Items that repair titanium armor in an anvil (data/anchorblade/tags/item/repairs_titanium_armor.json). */
	public static final TagKey<Item> REPAIRS =
			TagKey.create(BuiltInRegistries.ITEM.key(), AnchorbladeMod.id("repairs_titanium_armor"));

	public static final ArmorMaterial INSTANCE = new ArmorMaterial(
			BASE_DURABILITY,
			Map.of(
					ArmorType.HELMET, 3,
					ArmorType.CHESTPLATE, 8,
					ArmorType.LEGGINGS, 6,
					ArmorType.BOOTS, 3
			),
			12,
			SoundEvents.ARMOR_EQUIP_IRON,
			2.5F,
			0.05F,
			REPAIRS,
			KEY
	);

	private TitaniumArmorMaterial() {
	}
}
