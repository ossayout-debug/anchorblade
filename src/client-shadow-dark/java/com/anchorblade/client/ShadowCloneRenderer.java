package com.anchorblade.client;

import com.anchorblade.AnchorbladeMod;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ZombieRenderer;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.resources.Identifier;

/** Vanilla's zombie renderer and model, with the dark shadow skin (assets/anchorblade/textures/entity/shadow_clone.png). */
public class ShadowCloneRenderer extends ZombieRenderer {
	private static final Identifier TEXTURE = AnchorbladeMod.id("textures/entity/shadow_clone.png");

	public ShadowCloneRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public Identifier getTextureLocation(ZombieRenderState state) {
		return TEXTURE;
	}
}
