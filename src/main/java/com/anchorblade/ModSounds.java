package com.anchorblade;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Custom sounds. The audio files live in assets/anchorblade/sounds and are listed in sounds.json. */
public final class ModSounds {
	public static final SoundEvent HEADEDBLADE_HIT = register("headedblade_hit");
	public static final SoundEvent HEADEDBLADE_IGNITE = register("headedblade_ignite");
	public static final SoundEvent HEADEDBLADE_INFERNO = register("headedblade_inferno");
	public static final SoundEvent HEADEDBLADE_STUN = register("headedblade_stun");

	private static SoundEvent register(String id) {
		Identifier identifier = AnchorbladeMod.id(id);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, identifier, SoundEvent.createVariableRangeEvent(identifier));
	}

	public static void init() {
		// Forces class loading, which registers the sounds.
	}

	private ModSounds() {
	}
}
