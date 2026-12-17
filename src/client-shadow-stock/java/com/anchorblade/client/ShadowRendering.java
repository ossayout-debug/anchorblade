package com.anchorblade.client;

import com.anchorblade.ModEntityTypes;

import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.ZombieRenderer;

/** Standard look: the shadows are drawn with vanilla's zombie renderer (so they look like zombies). */
public final class ShadowRendering {
	public static void register() {
		EntityRenderers.register(ModEntityTypes.SHADOW_CLONE, ZombieRenderer::new);
	}

	private ShadowRendering() {
	}
}
