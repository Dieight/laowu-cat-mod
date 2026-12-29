package com.laowu.client.mixin;

import com.laowu.client.render.LaowuFelineRigAnimator;
import net.minecraft.client.model.animal.feline.AbstractFelineModel;
import net.minecraft.client.model.animal.feline.AdultFelineModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.state.FelineRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Replaces vanilla flat-sibling {@link AdultFelineModel} geometry with our independent parent-child
 * hierarchical rig ({@link LaowuFelineRigAnimator}) while keeping 100% vanilla 64x32 cat & collar UV compatibility.
 */
@Mixin(AdultFelineModel.class)
public abstract class AdultFelineModelMixin<T extends FelineRenderState> extends AbstractFelineModel<T> {
	@Unique
	private ModelPart laowu$root;

	protected AdultFelineModelMixin(ModelPart root) {
		super(root);
	}

	@Inject(method = "<init>", at = @At("TAIL"))
	private void laowu$captureRoot(ModelPart root, CallbackInfo ci) {
		this.laowu$root = root;
	}

	@Inject(method = "createBodyMesh", at = @At("HEAD"), cancellable = true)
	private static void laowu$buildHierarchicalMesh(CubeDeformation cubeDeformation, CallbackInfoReturnable<MeshDefinition> cir) {
		cir.setReturnValue(LaowuFelineRigAnimator.buildAdultHierarchicalMesh(cubeDeformation));
	}

	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/FelineRenderState;)V", at = @At("TAIL"))
	private void laowu$animateHierarchicalRig(T state, CallbackInfo ci) {
		if (this.laowu$root != null) {
			LaowuFelineRigAnimator.animateAdult(this.laowu$root, state);
		}
	}
}
