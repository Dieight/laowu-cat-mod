package com.laowu.client.mixin;

import com.laowu.client.render.LaowuFelineRigAnimator;
import net.minecraft.client.model.animal.feline.AbstractFelineModel;
import net.minecraft.client.model.animal.feline.BabyFelineModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.state.FelineRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Replaces vanilla flat-sibling {@link BabyFelineModel} geometry with our independent parent-child
 * baby kitten hierarchical rig (100% compatible with MC 26.4.1's 32x32 baby cat & baby collar textures!),
 * giving kittens full airplane ears, open-mouth hissing, head-tilt confusion, cozy multi-kitten nest loafing, and carried wiggling!
 */
@Mixin(BabyFelineModel.class)
public abstract class BabyFelineModelMixin<S extends FelineRenderState> extends AbstractFelineModel<S> {
	@Unique
	private ModelPart laowu$root;

	protected BabyFelineModelMixin(ModelPart root) {
		super(root);
	}

	@Inject(method = "<init>", at = @At("TAIL"))
	private void laowu$captureRoot(ModelPart root, CallbackInfo ci) {
		this.laowu$root = root;
	}

	@Inject(method = "createBabyLayer", at = @At("HEAD"), cancellable = true)
	private static void laowu$buildHierarchicalBabyLayer(CallbackInfoReturnable<LayerDefinition> cir) {
		cir.setReturnValue(LaowuFelineRigAnimator.buildBabyHierarchicalLayer());
	}

	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/FelineRenderState;)V", at = @At("TAIL"))
	private void laowu$animateBabyHierarchicalRig(S state, CallbackInfo ci) {
		if (this.laowu$root != null) {
			LaowuFelineRigAnimator.animateBaby(this.laowu$root, state);
		}
	}
}
