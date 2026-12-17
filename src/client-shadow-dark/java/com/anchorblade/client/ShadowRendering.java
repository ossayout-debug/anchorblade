package com.anchorblade.client;

import com.anchorblade.ModEntityTypes;

import net.minecraft.client.renderer.entity.EntityRenderers;

/** EXPERIMENTAL look: the shadows are drawn as dark violet silhouettes with glowing eyes. */
public final class ShadowRendering {
	public static void register() {
		EntityRenderers.register(ModEntityTypes.SHADOW_CLONE, ShadowCloneRenderer::new);
	}

	private ShadowRendering() {
	}
}
