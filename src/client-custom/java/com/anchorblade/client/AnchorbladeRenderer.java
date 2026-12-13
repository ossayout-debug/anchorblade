package com.anchorblade.client;

import com.anchorblade.AnchorbladeEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.state.ThrownItemRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;

/**
 * EXPERIMENTAL. Vanilla's thrown-item renderer always turns the item to face the camera.
 * This one turns the flat anchor sprite so its top (the flukes) points along the flight path, like a thrown spear.
 * The sprite is drawn twice, crossed, so it is visible from every side (like an arrow).
 */
public class AnchorbladeRenderer extends ThrownItemRenderer<AnchorbladeEntity> {
	/** No overlay tint (vanilla OverlayTexture.NO_OVERLAY, written out to avoid another import). */
	private static final int NO_OVERLAY = 0xA0000;

	public AnchorbladeRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	public static class State extends ThrownItemRenderState {
		public float yaw;
		public float pitch;
	}

	@Override
	public ThrownItemRenderState createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(AnchorbladeEntity entity, ThrownItemRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		if (state instanceof State anchorState) {
			anchorState.yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
			anchorState.pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
		}
	}

	@Override
	public void submit(ThrownItemRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		if (!(state instanceof State anchorState)) {
			super.submit(state, poseStack, collector, camera);
			return;
		}

		poseStack.pushPose();
		poseStack.translate(0.0F, state.boundingBoxHeight / 2.0F, 0.0F);
		// Projectile convention: yaw = atan2(x, z), pitch up = positive. The sprite's +Y (flukes) is turned onto the flight direction.
		poseStack.mulPose(Axis.YP.rotationDegrees(anchorState.yaw));
		poseStack.mulPose(Axis.XP.rotationDegrees(90.0F - anchorState.pitch));
		state.item.submit(poseStack, collector, state.lightCoords, NO_OVERLAY, state.outlineColor);
		poseStack.mulPose(Axis.YP.rotationDegrees(90.0F));
		state.item.submit(poseStack, collector, state.lightCoords, NO_OVERLAY, state.outlineColor);
		poseStack.popPose();
	}
}
