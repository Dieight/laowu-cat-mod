package com.laowu.client.mixin;

import com.laowu.client.render.PlayerCarryRenderData;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Raises and cups both arms forward in front of the player's chest whenever carrying a cat/kitten.
 * Hooking {@link HumanoidModel#setupAnim} ensures BOTH the player's arms/sleeves AND any worn
 * chestplate armor sleeves move smoothly together in third-person view!
 */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
	@Shadow
	@Final
	public ModelPart rightArm;

	@Shadow
	@Final
	public ModelPart leftArm;

	@Inject(
		method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V",
		at = @At("TAIL")
	)
	private void laowu$poseArmsForCatCarry(HumanoidRenderState state, CallbackInfo ci) {
		PlayerCarryRenderData carry = state.getDataOrDefault(PlayerCarryRenderData.KEY, PlayerCarryRenderData.NONE);
		if (!carry.carryingCat()) {
			float tp = carry.throwSwingProgress();
			if (tp > 0.0F) {
				// Crisp two-handed forward cat-toss push: thrusts forward then smoothly relaxes back to neutral!
				float push = tp < 0.35F ? (tp / 0.35F) : Math.max(0.0F, 1.0F - (tp - 0.35F) / 0.65F);
				float arc = Mth.sin(push * Mth.HALF_PI);
				this.rightArm.xRot = Mth.lerp(arc, this.rightArm.xRot, -1.62F);
				this.leftArm.xRot = Mth.lerp(arc, this.leftArm.xRot, -1.62F);
				this.rightArm.yRot = -0.14F * arc;
				this.leftArm.yRot = 0.14F * arc;
				this.rightArm.zRot = 0.22F * arc;
				this.leftArm.zRot = -0.22F * arc;
			}
			return;
		}
		// Subtle living breathing / cat-wriggle counter-sway
		float freq = carry.wildStruggling() ? 0.55F : 0.16F;
		float amp = carry.wildStruggling() ? 0.055F : 0.024F;
		float sway = Mth.sin(state.ageInTicks * freq) * amp;
		float bob = Mth.cos(state.ageInTicks * (freq * 0.5F)) * (amp * 0.5F);

		if (carry.carryingBaby()) {
			// Tighter, slightly higher cupped cradle for a tiny baby kitten
			this.rightArm.xRot = -1.14F + sway + bob;
			this.leftArm.xRot = -1.14F - sway + bob;
			this.rightArm.yRot = -0.44F;
			this.leftArm.yRot = 0.44F;
			this.rightArm.zRot = 0.14F;
			this.leftArm.zRot = -0.14F;
		} else {
			// Natural two-handed cradle supporting the adult cat snugly across chest & forearms
			this.rightArm.xRot = -1.04F + sway + bob;
			this.leftArm.xRot = -1.04F - sway + bob;
			this.rightArm.yRot = -0.32F;
			this.leftArm.yRot = 0.32F;
			this.rightArm.zRot = 0.10F;
			this.leftArm.zRot = -0.10F;
		}
	}
}
