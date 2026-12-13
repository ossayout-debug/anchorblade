package com.anchorblade.client;

import org.joml.Quaternionf;

import com.anchorblade.AnchorbladeEntity;
import com.anchorblade.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.state.ThrownItemRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * EXPERIMENTAL. Everything the spear-throw renderer does, plus a real chain: a row of chain-link models
 * stretched from the thrower's hand to the anchor (the links are the hidden anchorblade:chain_link item).
 */
public class AnchorbladeRenderer extends ThrownItemRenderer<AnchorbladeEntity> {
	/** No overlay tint (vanilla OverlayTexture.NO_OVERLAY, written out to avoid another import). */
	private static final int NO_OVERLAY = 0xA0000;
	private static final float LINK_SPACING = 0.3F;   // blocks between links
	private static final float LINK_SIZE = 0.4F;      // size of one link model in blocks
	private static final int MAX_LINKS = 60;

	private final ItemModelResolver itemModelResolver;

	public AnchorbladeRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.itemModelResolver = context.getItemModelResolver();
	}

	public static class State extends ThrownItemRenderState {
		public float yaw;
		public float pitch;
		public final ItemStackRenderState chain = new ItemStackRenderState();
		public Vec3 towardHand = new Vec3(0.0, 1.0, 0.0);
		public float chainLength;
	}

	@Override
	public ThrownItemRenderState createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(AnchorbladeEntity entity, ThrownItemRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		if (!(state instanceof State anchorState)) {
			return;
		}

		anchorState.yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
		anchorState.pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
		anchorState.chainLength = 0.0F;

		Entity owner = entity.getOwner();
		if (owner != null) {
			Vec3 anchor = entity.getPosition(partialTick).add(0.0, entity.getBbHeight() * 0.5, 0.0);
			Vec3 hand = owner.getPosition(partialTick).add(0.0, owner.getBbHeight() * 0.6, 0.0);
			Vec3 toHand = hand.subtract(anchor);
			double length = toHand.length();
			if (length > 1.0E-3) {
				anchorState.chainLength = (float) length;
				anchorState.towardHand = toHand.scale(1.0 / length);
				this.itemModelResolver.updateForNonLiving(
						anchorState.chain, new ItemStack(ModItems.CHAIN_LINK), ItemDisplayContext.NONE, entity);
			}
		}
	}

	@Override
	public void submit(ThrownItemRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		if (!(state instanceof State anchorState)) {
			super.submit(state, poseStack, collector, camera);
			return;
		}

		// The anchor itself, pointing along its flight path (drawn twice, crossed, so it shows from every side).
		poseStack.pushPose();
		poseStack.translate(0.0F, state.boundingBoxHeight / 2.0F, 0.0F);
		poseStack.mulPose(Axis.YP.rotationDegrees(anchorState.yaw));
		poseStack.mulPose(Axis.XP.rotationDegrees(90.0F - anchorState.pitch));
		state.item.submit(poseStack, collector, state.lightCoords, NO_OVERLAY, state.outlineColor);
		poseStack.mulPose(Axis.YP.rotationDegrees(90.0F));
		state.item.submit(poseStack, collector, state.lightCoords, NO_OVERLAY, state.outlineColor);
		poseStack.popPose();

		// The chain: links from the anchor to the thrower's hand.
		if (anchorState.chainLength > 0.6F) {
			Vec3 dir = anchorState.towardHand;
			int links = Mth.clamp((int) (anchorState.chainLength / LINK_SPACING), 1, MAX_LINKS);
			float spacing = anchorState.chainLength / links;
			Quaternionf aim = new Quaternionf().rotationTo(0.0F, 1.0F, 0.0F, (float) dir.x, (float) dir.y, (float) dir.z);

			poseStack.pushPose();
			poseStack.translate(0.0F, state.boundingBoxHeight / 2.0F, 0.0F);
			for (int i = 0; i < links; i++) {
				float distance = (i + 0.5F) * spacing;
				poseStack.pushPose();
				poseStack.translate(dir.x * distance, dir.y * distance, dir.z * distance);
				poseStack.mulPose(aim);
				if (i % 2 == 1) {
					poseStack.mulPose(Axis.YP.rotationDegrees(90.0F)); // alternate links are turned, like a real chain
				}
				poseStack.scale(LINK_SIZE, LINK_SIZE, LINK_SIZE);
				anchorState.chain.submit(poseStack, collector, state.lightCoords, NO_OVERLAY, state.outlineColor);
				poseStack.popPose();
			}
			poseStack.popPose();
		}
	}
}
