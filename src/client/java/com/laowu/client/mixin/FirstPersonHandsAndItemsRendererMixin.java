package com.laowu.client.mixin;

import com.laowu.cat.LaowuCarryHandler;
import com.laowu.cat.LaowuCatAccess;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.animal.feline.Cat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Renders both player forearms gently raised at the bottom-left and bottom-right of the first-person view
 * while carrying a cat empty-handed, giving crisp visual & tactile feedback that the player is holding a cat!
 */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class FirstPersonHandsAndItemsRendererMixin {
	@Shadow
	private void submitPlayerHand(
		PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords,
		HumanoidArm arm, PlayerRenderState playerRenderState
	) {
	}

	@Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true)
	private void laowu$renderTwoHandedCarryArms(
		float partialTick, PoseStack poseStack, SubmitNodeCollector submitNodeCollector,
		PlayerRenderState playerRenderState, FirstPersonHandsAndItemsRenderState state, CallbackInfo ci
	) {
		if (playerRenderState.avatarRenderState == null || state.handRenderSelection == null) {
			return;
		}
		if (!state.mainHandItem.isEmpty() || !state.offHandItem.isEmpty() || state.isScoping) {
			return;
		}
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || player.isInvisible()) {
			return;
		}
		Cat carried = LaowuCarryHandler.getCarriedCat(player);
		if (carried == null) {
			return;
		}

		boolean struggling = !carried.isTame() || ((LaowuCatAccess) carried).laowu$getLaowuValue() >= 55;
		float time = player.tickCount + partialTick;
		float sway = Mth.sin(time * (struggling ? 0.55F : 0.16F)) * (struggling ? 0.035F : 0.014F);
		int lightCoords = playerRenderState.avatarRenderState.lightCoords;

		poseStack.pushPose();
		poseStack.rotateDegrees(Axis.XP, (state.viewXRot - state.xBob) * 0.1F);
		poseStack.rotateDegrees(Axis.YP, (state.viewYRot - state.yBob) * 0.1F);

		laowu$submitCarryHand(poseStack, submitNodeCollector, lightCoords, HumanoidArm.RIGHT, playerRenderState, sway);
		laowu$submitCarryHand(poseStack, submitNodeCollector, lightCoords, HumanoidArm.LEFT, playerRenderState, -sway);

		poseStack.popPose();
		ci.cancel();
	}

	@Unique
	private void laowu$submitCarryHand(
		PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords,
		HumanoidArm arm, PlayerRenderState playerRenderState, float sway
	) {
		float side = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
		poseStack.pushPose();
		// Frame both forearms cleanly from bottom-left and bottom-right cradling the cat symmetrically
		poseStack.translate(side * 0.64F, -0.74F + sway, -0.78F);
		poseStack.rotateDegrees(Axis.YP, side * -24.0F);
		poseStack.rotateDegrees(Axis.XP, -42.0F);
		poseStack.rotateDegrees(Axis.ZP, side * 14.0F);
		this.submitPlayerHand(poseStack, submitNodeCollector, lightCoords, arm, playerRenderState);
		poseStack.popPose();
	}
}
