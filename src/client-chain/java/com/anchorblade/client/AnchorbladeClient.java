package com.anchorblade.client;

import com.anchorblade.ModEntityTypes;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.renderer.entity.EntityRenderers;

/** EXPERIMENTAL client entrypoint: thrown anchor points along its flight path and trails a visible chain. */
public class AnchorbladeClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityRenderers.register(ModEntityTypes.ANCHORBLADE, AnchorbladeRenderer::new);
		ShadowRendering.register();
	}
}
