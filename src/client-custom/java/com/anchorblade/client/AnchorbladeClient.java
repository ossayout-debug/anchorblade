package com.anchorblade.client;

import com.anchorblade.ModEntityTypes;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.renderer.entity.EntityRenderers;

/** EXPERIMENTAL client entrypoint: draws the thrown anchor as a 3D model that points along its flight path. */
public class AnchorbladeClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityRenderers.register(ModEntityTypes.ANCHORBLADE, AnchorbladeRenderer::new);
		ShadowRendering.register();
	}
}
