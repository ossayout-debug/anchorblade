package com.anchorblade.client;

import com.anchorblade.ModEntityTypes;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;

public class AnchorbladeClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// The thrown anchor is drawn using the item's own model.
		EntityRenderers.register(ModEntityTypes.ANCHORBLADE, ThrownItemRenderer::new);
		ShadowRendering.register();
	}
}
