package com.laowu.client.mixin;

import com.laowu.cat.LaowuActionState;
import com.laowu.client.render.LaowuRenderData;
import net.minecraft.client.model.animal.feline.AbstractFelineModel;
import net.minecraft.client.model.animal.feline.AdultFelineModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.FelineRenderState;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Enhances vanilla {@link AdultFelineModel} while preserving 100% vanilla texture & UV compatibility:
 * 1) Splits vanilla static ear1/ear2 cubes into rotatable child ModelParts so cats can fold real "airplane ears" (飞机耳).
 * 2) Adds expressive procedural animations for hissing (arched spine, crouched front, trembling head, puffed swishing tail),
 *    pounce wind-up & leap, rapid alternating left/right paw slaps, and cheerful expedition trot.
 */
@Mixin(AdultFelineModel.class)
public abstract class AdultFelineModelMixin<T extends FelineRenderState> extends AbstractFelineModel<T> {
	@Unique
	private static final String EAR_LEFT = "laowu_ear_left";
	@Unique
	private static final String EAR_RIGHT = "laowu_ear_right";

	protected AdultFelineModelMixin(ModelPart root) {
		super(root);
	}

	@Inject(method = "createBodyMesh", at = @At("RETURN"))
	private static void laowu$splitRotatableEars(CubeDeformation cubeDeformation, CallbackInfoReturnable<MeshDefinition> cir) {
		MeshDefinition mesh = cir.getReturnValue();
		PartDefinition root = mesh.getRoot();
		// Replace head cube list with identical main + nose boxes, moving ear1 & ear2 to rotatable child parts with exact vanilla UVs
		PartDefinition head = root.addOrReplaceChild("head",
			CubeListBuilder.create()
				.addBox("main", -2.5F, -2.0F, -3.0F, 5.0F, 4.0F, 5.0F, cubeDeformation)
				.addBox("nose", -1.5F, -0.001F, -4.0F, 3, 2, 2, cubeDeformation, 0, 24),
			PartPose.offset(0.0F, 15.0F, -9.0F));

		head.addOrReplaceChild(EAR_LEFT,
			CubeListBuilder.create()
				.addBox("ear1", 0.0F, -1.0F, -1.0F, 1, 1, 2, cubeDeformation, 0, 10),
			PartPose.offset(-2.0F, -2.0F, 1.0F));

		head.addOrReplaceChild(EAR_RIGHT,
			CubeListBuilder.create()
				.addBox("ear2", -1.0F, -1.0F, -1.0F, 1, 1, 2, cubeDeformation, 6, 10),
			PartPose.offset(2.0F, -2.0F, 1.0F));
	}

	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/FelineRenderState;)V", at = @At("TAIL"))
	private void laowu$applyLaowuAnimations(T state, CallbackInfo ci) {
		LaowuRenderData data = state.getDataOrDefault(LaowuRenderData.KEY, null);
		if (data == null) {
			return;
		}

		// 1) Authentic airplane ears (飞机耳) — zero rotation when calm, flattens dynamically with XM/hiss/combat
		float earFlat = data.earFlatten();
		if (this.head.hasChild(EAR_LEFT)) {
			ModelPart earL = this.head.getChild(EAR_LEFT);
			earL.zRot = -1.18F * earFlat;
			earL.xRot = -0.35F * earFlat;
			earL.yRot = 0.28F * earFlat;
		}
		if (this.head.hasChild(EAR_RIGHT)) {
			ModelPart earR = this.head.getChild(EAR_RIGHT);
			earR.zRot = 1.18F * earFlat;
			earR.xRot = -0.35F * earFlat;
			earR.yRot = -0.28F * earFlat;
		}

		// Subtle restless tail twitch for naturally high-XM cats even while idle
		if (data.actionState() == LaowuActionState.IDLE && data.laowuValue() >= 55 && !state.isSitting) {
			float xmFactor = (data.laowuValue() - 55) / 45.0F;
			this.tail1.yRot += Mth.sin(state.ageInTicks * (0.26F + 0.16F * xmFactor)) * (0.22F + 0.24F * xmFactor);
			this.tail2.yRot += Mth.sin(state.ageInTicks * (0.26F + 0.16F * xmFactor) - 0.8F) * (0.30F + 0.30F * xmFactor);
		}

		float progress = data.actionProgress();
		switch (data.actionState()) {
			case HISS -> laowu$animateHiss(state, progress, data.laowuValue());
			case POUNCE -> laowu$animatePounce(state, progress);
			case SWIPE_LEFT -> laowu$animateSwipe(progress, true);
			case SWIPE_RIGHT -> laowu$animateSwipe(progress, false);
			case DEPARTING -> laowu$animateDeparting(state);
			case IDLE -> {
			}
		}
	}

	@Unique
	private void laowu$animateHiss(T state, float progress, int laowuValue) {
		float env = LaowuRenderData.envelope(progress, 0.15F, 0.78F);
		float intensity = 0.85F + (laowuValue / 100.0F) * 0.30F;
		float tremble = Mth.sin(state.ageInTicks * 2.4F) * 0.07F * env * intensity;

		// Iconic arched-back feline hiss while keeping neck & shoulders anatomically connected
		this.body.y -= 1.25F * env * intensity;
		this.body.xRot += 0.11F * env;
		this.head.y += 0.15F * env;
		this.head.z -= 0.35F * env;
		this.head.xRot = 0.26F * env + tremble;
		this.head.yRot += tremble * 0.8F;
		this.head.zRot = tremble * 0.9F;

		// Front legs braced forward, hind legs stiffly extended to arch the back
		this.leftFrontLeg.xRot = -0.32F * env;
		this.rightFrontLeg.xRot = -0.32F * env;
		this.leftFrontLeg.z -= 0.45F * env;
		this.rightFrontLeg.z -= 0.45F * env;
		this.leftHindLeg.xRot = 0.20F * env;
		this.rightHindLeg.xRot = 0.20F * env;

		// Bottle-brush upright puffed tail violently lashing side to side
		this.tail1.y -= 1.25F * env * intensity;
		this.tail1.xRot = 2.10F * env;
		this.tail1.yRot = Mth.sin(state.ageInTicks * 1.35F) * 0.65F * env;
		this.tail2.y -= 1.75F * env * intensity;
		this.tail2.xRot = 1.60F * env;
		this.tail2.yRot = Mth.sin(state.ageInTicks * 1.35F - 0.7F) * 0.85F * env;
	}

	@Unique
	private void laowu$animatePounce(T state, float progress) {
		if (progress < 0.34F) {
			// Phase 1: Low crouch + butt wiggle wind-up!
			float t = progress / 0.34F;
			float wiggle = Mth.sin(state.ageInTicks * 2.2F) * 0.22F * t;
			this.body.y += 2.2F * t;
			this.body.xRot -= 0.14F * t;
			this.head.y += 2.6F * t;
			this.head.xRot = -0.18F * t;
			this.leftFrontLeg.xRot = -0.75F * t;
			this.rightFrontLeg.xRot = -0.75F * t;
			this.leftHindLeg.xRot = 0.45F * t;
			this.rightHindLeg.xRot = 0.45F * t;
			this.tail1.yRot = wiggle * 1.8F;
			this.tail2.yRot = -wiggle * 2.2F;
		} else {
			// Phase 2: Full feline aerial lunge with outstretched front claws!
			float t = (progress - 0.34F) / 0.66F;
			float leap = Mth.sin(t * Mth.PI);
			this.body.y -= 1.6F * leap;
			this.body.xRot -= 0.28F * leap;
			this.head.y -= 1.0F * leap;
			this.head.z -= 1.2F * leap;
			this.leftFrontLeg.xRot = -1.45F * leap;
			this.rightFrontLeg.xRot = -1.45F * leap;
			this.leftHindLeg.xRot = 1.15F * leap;
			this.rightHindLeg.xRot = 1.15F * leap;
			this.tail1.xRot = 0.65F * leap;
			this.tail2.xRot = 0.45F * leap;
		}
	}

	@Unique
	private void laowu$animateSwipe(float progress, boolean leftPaw) {
		float swing = Mth.sin(progress * Mth.PI);
		float dir = leftPaw ? 1.0F : -1.0F;

		// Rear slightly onto hind legs and lean torso into the slap
		this.body.y -= 0.9F * swing;
		this.body.xRot -= 0.22F * swing;
		this.body.zRot = dir * 0.16F * swing;
		this.head.y -= 0.6F * swing;
		this.head.yRot -= dir * 0.25F * swing;

		// Fast high wind-up -> crisp diagonal cat-slap arc across the face!
		float pawPitch = progress < 0.35F
			? Mth.lerp(progress / 0.35F, 0.0F, -2.15F)
			: Mth.lerp((progress - 0.35F) / 0.65F, -2.15F, -0.35F);
		float pawSweep = Mth.sin(progress * Mth.PI) * -dir * 0.72F;

		ModelPart activePaw = leftPaw ? this.leftFrontLeg : this.rightFrontLeg;
		ModelPart bracePaw = leftPaw ? this.rightFrontLeg : this.leftFrontLeg;
		activePaw.xRot = pawPitch;
		activePaw.zRot = pawSweep;
		activePaw.y -= 0.8F * swing;
		bracePaw.xRot = 0.25F * swing;

		// Tail snaps sharply as counterweight
		this.tail1.yRot = -dir * 0.75F * swing;
		this.tail2.yRot = -dir * 0.95F * swing;
	}

	@Unique
	private void laowu$animateDeparting(T state) {
		float bounce = Math.abs(Mth.sin(state.ageInTicks * 0.55F)) * 0.85F;
		this.body.y -= bounce;
		this.head.y -= bounce * 0.8F;
		this.tail1.xRot = 1.65F;
		this.tail1.yRot = Mth.sin(state.ageInTicks * 0.45F) * 0.35F;
		this.tail2.xRot = 1.10F;
	}
}
