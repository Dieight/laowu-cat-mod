package com.laowu.client.mixin;

import com.laowu.cat.LaowuActionState;
import com.laowu.client.render.LaowuRenderData;
import net.minecraft.client.model.animal.feline.AbstractFelineModel;
import net.minecraft.client.model.animal.feline.BabyFelineModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.FelineRenderState;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ensures baby kittens also perform cute tiny arched-back hisses and paw swipes cleanly.
 */
@Mixin(BabyFelineModel.class)
public abstract class BabyFelineModelMixin<S extends FelineRenderState> extends AbstractFelineModel<S> {
	protected BabyFelineModelMixin(ModelPart root) {
		super(root);
	}

	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/FelineRenderState;)V", at = @At("TAIL"))
	private void laowu$animateBabyCat(S state, CallbackInfo ci) {
		LaowuRenderData data = state.getDataOrDefault(LaowuRenderData.KEY, null);
		if (data == null || data.actionState() == LaowuActionState.IDLE) {
			return;
		}
		float progress = data.actionProgress();
		if (data.actionState() == LaowuActionState.HISS) {
			float env = LaowuRenderData.envelope(progress, 0.15F, 0.78F);
			this.body.y -= 1.2F * env;
			this.head.xRot += 0.2F * env + Mth.sin(state.ageInTicks * 2.5F) * 0.08F * env;
			this.tail1.xRot = 1.9F * env;
			this.tail1.yRot = Mth.sin(state.ageInTicks * 1.4F) * 0.5F * env;
		} else if (data.actionState() == LaowuActionState.SWIPE_LEFT || data.actionState() == LaowuActionState.SWIPE_RIGHT) {
			float swing = Mth.sin(progress * Mth.PI);
			ModelPart paw = data.actionState() == LaowuActionState.SWIPE_LEFT ? this.leftFrontLeg : this.rightFrontLeg;
			paw.xRot = -1.6F * swing;
		}
	}
}
