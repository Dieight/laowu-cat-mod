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
 * 1) Splits static ear1/ear2 into rotatable child ModelParts for authentic airplane ears ("飞机耳").
 * 2) Splits lower muzzle into a hinged {@code laowu_jaw} child ModelPart for visible hissing mouth-open
 *    and iconic mid-fight "chewing gum" jaw-chomping ("嚼口香糖")!
 * 3) Procedural animations for 4 duel entry jumps (crab hop, spring vault, low dash, rear strut),
 *    head-tilted confusion, tucked-tail retreat, and cozy breathing nest rest.
 */
@Mixin(AdultFelineModel.class)
public abstract class AdultFelineModelMixin<T extends FelineRenderState> extends AbstractFelineModel<T> {
	@Unique
	private static final String EAR_LEFT = "laowu_ear_left";
	@Unique
	private static final String EAR_RIGHT = "laowu_ear_right";
	@Unique
	private static final String JAW = "laowu_jaw";

	protected AdultFelineModelMixin(ModelPart root) {
		super(root);
	}

	@Inject(method = "createBodyMesh", at = @At("RETURN"))
	private static void laowu$splitRotatableEarsAndJaw(CubeDeformation cubeDeformation, CallbackInfoReturnable<MeshDefinition> cir) {
		MeshDefinition mesh = cir.getReturnValue();
		PartDefinition root = mesh.getRoot();
		// Upper head & upper nose keep exact vanilla geometry/UVs; lower nose row becomes hinged jaw (0, 25)
		PartDefinition head = root.addOrReplaceChild("head",
			CubeListBuilder.create()
				.addBox("main", -2.5F, -2.0F, -3.0F, 5.0F, 4.0F, 5.0F, cubeDeformation)
				.addBox("nose_upper", -1.5F, -0.001F, -4.0F, 3, 1, 2, cubeDeformation, 0, 24),
			PartPose.offset(0.0F, 15.0F, -9.0F));

		head.addOrReplaceChild(JAW,
			CubeListBuilder.create()
				.addBox("jaw", -1.5F, 0.0F, -2.0F, 3, 1, 2, cubeDeformation, 0, 25),
			PartPose.offset(0.0F, 0.999F, -2.0F));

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

		// Reset hinged jaw to neutral closed position each frame
		if (this.head.hasChild(JAW)) {
			ModelPart jaw = this.head.getChild(JAW);
			jaw.xRot = 0.0F;
			jaw.yRot = 0.0F;
		}

		// 1) Authentic airplane ears (飞机耳) — asymmetric inquisitive tilt in CONFUSED mode
		float earFlat = data.earFlatten();
		if (data.actionState() == LaowuActionState.CONFUSED) {
			float wobble = Mth.sin(state.ageInTicks * 0.18F) * 0.15F;
			if (this.head.hasChild(EAR_LEFT)) {
				ModelPart earL = this.head.getChild(EAR_LEFT);
				earL.zRot = 0.12F + wobble;
				earL.xRot = 0.10F;
				earL.yRot = 0.0F;
			}
			if (this.head.hasChild(EAR_RIGHT)) {
				ModelPart earR = this.head.getChild(EAR_RIGHT);
				earR.zRot = 0.58F - wobble;
				earR.xRot = -0.15F;
				earR.yRot = -0.12F;
			}
		} else {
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
			case CONFUSED -> laowu$animateConfused(state, progress);
			case CHEW_GUM -> laowu$animateChewGum(state, progress);
			case ENTRY_CRAB_HOP -> laowu$animateCrabHop(state, progress);
			case ENTRY_SPRING_VAULT -> laowu$animateSpringVault(progress);
			case ENTRY_LOW_DASH -> laowu$animateLowDash(state, progress);
			case ENTRY_REAR_STRUT -> laowu$animateRearStrut(state, progress);
			case FLEE -> laowu$animateFlee(state);
			case NEST_REST -> laowu$animateNestRest(state);
			case IDLE -> {
			}
		}

		if (data.actionState() != LaowuActionState.IDLE) {
			laowu$syncTailAttachment();
		}
	}

	/**
	 * Rigid-body attachment kinematics for vanilla AdultFelineModel's sibling bones:
	 * anchors {@code tail1} to the torso's rotated rump point (local {@code (0, 18, -3)})
	 * and anchors {@code tail2} to {@code tail1}'s rotated tip (local {@code (0, 7.6, 0)}),
	 * preventing detached floating tails under any torso pitch/roll or tail wag angle.
	 */
	@Unique
	private void laowu$syncTailAttachment() {
		float cosRx = Mth.cos(this.body.xRot);
		float sinRx = Mth.sin(this.body.xRot);
		float y1 = 18.0F * cosRx + 3.0F * sinRx;
		float z1 = 18.0F * sinRx - 3.0F * cosRx;
		float cosRz = Mth.cos(this.body.zRot);
		float sinRz = Mth.sin(this.body.zRot);

		this.tail1.x = this.body.x - y1 * sinRz;
		this.tail1.y = this.body.y + y1 * cosRz;
		this.tail1.z = this.body.z + z1;

		float len = 7.6F;
		float horiz = len * Mth.sin(this.tail1.xRot);
		this.tail2.x = this.tail1.x + horiz * Mth.sin(this.tail1.yRot);
		this.tail2.y = this.tail1.y + len * Mth.cos(this.tail1.xRot);
		this.tail2.z = this.tail1.z + horiz * Mth.cos(this.tail1.yRot);
	}

	@Unique
	private void laowu$animateHiss(T state, float progress, int laowuValue) {
		float env = LaowuRenderData.envelope(progress, 0.15F, 0.78F);
		float intensity = 0.85F + (laowuValue / 100.0F) * 0.30F;
		float tremble = Mth.sin(state.ageInTicks * 2.4F) * 0.07F * env * intensity;

		this.body.y -= 1.25F * env * intensity;
		this.body.xRot += 0.11F * env;
		this.head.y += 0.15F * env;
		this.head.z -= 0.35F * env;
		this.head.xRot = 0.26F * env + tremble;
		this.head.yRot += tremble * 0.8F;
		this.head.zRot = tremble * 0.9F;
		if (this.head.hasChild(JAW)) {
			this.head.getChild(JAW).xRot = 0.56F * env; // wide-open fierce hiss mouth!
		}

		this.leftFrontLeg.xRot = -0.32F * env;
		this.rightFrontLeg.xRot = -0.32F * env;
		this.leftFrontLeg.z -= 0.45F * env;
		this.rightFrontLeg.z -= 0.45F * env;
		this.leftHindLeg.xRot = 0.20F * env;
		this.rightHindLeg.xRot = 0.20F * env;

		this.tail1.xRot = 2.10F * env;
		this.tail1.yRot = Mth.sin(state.ageInTicks * 1.35F) * 0.65F * env;
		this.tail2.xRot = 1.60F * env;
		this.tail2.yRot = Mth.sin(state.ageInTicks * 1.35F - 0.7F) * 0.85F * env;
	}

	@Unique
	private void laowu$animatePounce(T state, float progress) {
		if (progress < 0.34F) {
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
			this.tail1.xRot = 1.40F;
			this.tail1.yRot = wiggle * 1.8F;
			this.tail2.xRot = 1.55F;
			this.tail2.yRot = -wiggle * 2.2F;
		} else {
			float t = (progress - 0.34F) / 0.66F;
			float leap = Mth.sin(t * Mth.PI);
			this.body.y -= 1.6F * leap;
			this.body.xRot -= 0.28F * leap;
			this.head.y -= 1.0F * leap;
			this.head.z -= 1.2F * leap;
			if (this.head.hasChild(JAW)) {
				this.head.getChild(JAW).xRot = 0.38F * leap;
			}
			this.leftFrontLeg.xRot = -1.45F * leap;
			this.rightFrontLeg.xRot = -1.45F * leap;
			this.leftHindLeg.xRot = 1.15F * leap;
			this.rightHindLeg.xRot = 1.15F * leap;
			this.tail1.xRot = 1.45F;
			this.tail2.xRot = 1.55F;
		}
	}

	@Unique
	private void laowu$animateSwipe(float progress, boolean leftPaw) {
		float swing = Mth.sin(progress * Mth.PI);
		float dir = leftPaw ? 1.0F : -1.0F;

		this.body.y -= 0.9F * swing;
		this.body.xRot -= 0.22F * swing;
		this.body.zRot = dir * 0.16F * swing;
		this.head.y -= 0.6F * swing;
		this.head.yRot -= dir * 0.25F * swing;
		if (this.head.hasChild(JAW)) {
			this.head.getChild(JAW).xRot = 0.32F * swing;
		}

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

	/** Curious "Wait, who called Laowu?!" head tilt when a lone cat hears Elder Whisper. */
	@Unique
	private void laowu$animateConfused(T state, float progress) {
		float env = LaowuRenderData.envelope(progress, 0.10F, 0.86F);
		float sway = Mth.sin(state.ageInTicks * 0.14F);
		this.head.zRot = (0.48F + sway * 0.14F) * env;
		this.head.yRot += Mth.sin(state.ageInTicks * 0.11F) * 0.28F * env;
		this.head.xRot = -0.14F * env;
		this.tail1.xRot = 1.25F;
		this.tail1.yRot = Mth.sin(state.ageInTicks * 0.16F) * 0.24F;
		this.tail2.xRot = 1.45F;
	}

	/**
	 * Iconic "chewing gum" cat-fight standoff animation ("嚼口香糖"):
	 * flattened airplane ears, locked glare, rhythmic opening/grinding lower jaw, slight swagger bob & lashing tail tip.
	 */
	@Unique
	private void laowu$animateChewGum(T state, float progress) {
		float env = LaowuRenderData.envelope(progress, 0.10F, 0.88F);
		float chompWave = 0.5F + 0.5F * Mth.sin(state.ageInTicks * 1.55F);
		float grindSide = Mth.sin(state.ageInTicks * 0.78F);

		this.body.y += 0.55F * env;
		this.body.zRot = grindSide * 0.08F * env;
		this.head.y += 0.35F * env + chompWave * 0.25F * env;
		this.head.xRot = (0.12F - chompWave * 0.14F) * env;
		this.head.zRot = grindSide * 0.14F * env;

		if (this.head.hasChild(JAW)) {
			ModelPart jaw = this.head.getChild(JAW);
			jaw.xRot = (0.12F + 0.62F * chompWave) * env;
			jaw.yRot = grindSide * 0.20F * env;
		}

		// Tense crouched shoulders + slow impatient tail whip
		this.leftFrontLeg.xRot = -0.22F * env;
		this.rightFrontLeg.xRot = -0.22F * env;
		this.tail1.xRot = 1.35F * env;
		this.tail1.yRot = Mth.sin(state.ageInTicks * 0.42F) * 0.60F * env;
		this.tail2.xRot = 1.25F * env;
		this.tail2.yRot = Mth.sin(state.ageInTicks * 0.42F - 0.9F) * 0.95F * env;
	}

	/** Duel Entry #1: Arched-back bouncy "crab cat" hop ("螃蟹步横跳入场") — anatomically connected! */
	@Unique
	private void laowu$animateCrabHop(T state, float progress) {
		float hop = Math.abs(Mth.sin(progress * Mth.PI * 2.0F));
		float env = LaowuRenderData.envelope(progress, 0.08F, 0.90F);
		float lift = (1.05F + 1.10F * hop) * env;
		float roll = 0.22F * env;

		this.body.y -= lift;
		this.body.xRot += 0.14F * env;
		this.body.zRot = roll;
		this.head.y -= (0.45F + 1.10F * hop) * env;
		this.head.zRot = -roll * 0.7F;
		this.head.xRot = 0.18F * env;
		if (this.head.hasChild(JAW)) {
			this.head.getChild(JAW).xRot = 0.48F * env;
		}

		// Stiff bouncy arched legs staying anchored to the torso
		this.leftFrontLeg.y -= 1.05F * hop * env;
		this.rightFrontLeg.y -= 1.05F * hop * env;
		this.leftHindLeg.y -= 1.05F * hop * env;
		this.rightHindLeg.y -= 1.05F * hop * env;
		this.leftFrontLeg.xRot = (-0.42F + 0.50F * hop) * env;
		this.rightFrontLeg.xRot = (0.28F - 0.50F * hop) * env;
		this.leftHindLeg.xRot = (0.42F - 0.50F * hop) * env;
		this.rightHindLeg.xRot = (-0.28F + 0.50F * hop) * env;

		// Upright bottle-brush tail anchored cleanly via laowu$syncTailAttachment()
		this.tail1.xRot = 2.08F * env;
		this.tail1.yRot = Mth.sin(state.ageInTicks * 1.3F) * 0.42F * env;
		this.tail2.xRot = 1.65F * env;
		this.tail2.yRot = this.tail1.yRot * 1.2F;
	}

	/** Duel Entry #2: High aerial spring vault leap ("高抛弹簧飞扑入场")! */
	@Unique
	private void laowu$animateSpringVault(float progress) {
		float arc = Mth.sin(progress * Mth.PI);
		this.body.y -= 2.0F * arc;
		this.body.xRot -= 0.28F * arc;
		this.head.y -= 1.5F * arc;
		this.head.z -= 1.0F * arc;
		if (this.head.hasChild(JAW)) {
			this.head.getChild(JAW).xRot = 0.50F * arc;
		}
		this.leftFrontLeg.y -= 1.5F * arc;
		this.rightFrontLeg.y -= 1.5F * arc;
		this.leftHindLeg.y -= 1.5F * arc;
		this.rightHindLeg.y -= 1.5F * arc;
		this.leftFrontLeg.xRot = -1.45F * arc;
		this.rightFrontLeg.xRot = -1.45F * arc;
		this.leftHindLeg.xRot = 1.15F * arc;
		this.rightHindLeg.xRot = 1.15F * arc;
		this.tail1.xRot = 1.35F;
		this.tail2.xRot = 1.50F;
	}

	/** Duel Entry #3: Flat low-slung lightning dash ("贴地闪电突袭")! */
	@Unique
	private void laowu$animateLowDash(T state, float progress) {
		float env = LaowuRenderData.envelope(progress, 0.10F, 0.88F);
		float stride = Mth.sin(state.ageInTicks * 2.2F);
		this.body.y += 1.9F * env;
		this.head.y += 2.0F * env;
		this.head.z -= 0.9F * env;
		this.head.xRot = -0.14F * env;
		this.leftFrontLeg.xRot = (-0.85F + 0.75F * stride) * env;
		this.rightFrontLeg.xRot = (-0.85F - 0.75F * stride) * env;
		this.leftHindLeg.xRot = (0.85F - 0.75F * stride) * env;
		this.rightHindLeg.xRot = (0.85F + 0.75F * stride) * env;
		this.tail1.xRot = 1.55F * env;
		this.tail2.xRot = 1.55F * env;
	}

	/** Duel Entry #4: Upright bipedal boxing strut ("双脚直立亮爪威慑") — anatomically connected! */
	@Unique
	private void laowu$animateRearStrut(T state, float progress) {
		float env = LaowuRenderData.envelope(progress, 0.18F, 0.80F);
		float pawAlt = Mth.sin(state.ageInTicks * 1.9F);
		this.body.y -= 1.3F * env;
		this.body.xRot -= 0.36F * env;
		this.head.y -= 1.8F * env;
		this.head.z += 0.9F * env;
		this.head.xRot = 0.20F * env;
		if (this.head.hasChild(JAW)) {
			this.head.getChild(JAW).xRot = 0.48F * env;
		}
		this.leftFrontLeg.y -= 1.5F * env;
		this.rightFrontLeg.y -= 1.5F * env;
		this.leftFrontLeg.xRot = (-1.55F + 0.50F * pawAlt) * env;
		this.rightFrontLeg.xRot = (-1.55F - 0.50F * pawAlt) * env;
		this.leftFrontLeg.zRot = -0.32F * env;
		this.rightFrontLeg.zRot = 0.32F * env;
		this.leftHindLeg.xRot = 0.28F * env;
		this.rightHindLeg.xRot = 0.28F * env;
		this.tail1.xRot = 1.08F;
		this.tail2.xRot = 1.68F;
	}

	/** Tucked-tail tactical retreat ("夹尾抱头鼠窜")! */
	@Unique
	private void laowu$animateFlee(T state) {
		float stride = Mth.sin(state.ageInTicks * 2.4F);
		this.body.y += 1.4F;
		this.head.y += 1.5F;
		this.head.xRot = 0.18F;
		this.leftFrontLeg.xRot = -0.55F + 0.90F * stride;
		this.rightFrontLeg.xRot = -0.55F - 0.90F * stride;
		this.leftHindLeg.xRot = 0.55F - 0.90F * stride;
		this.rightHindLeg.xRot = 0.55F + 0.90F * stride;
		// Tail tightly tucked downward between hind legs
		this.tail1.xRot = 0.32F;
		this.tail1.yRot = 0.0F;
		this.tail2.xRot = 0.22F;
	}

	/** Cozy curled-up resting & health-regenerating "cat loaf" (揣手手猫猫面包) tucked cleanly inside Cat Nest! */
	@Unique
	private void laowu$animateNestRest(T state) {
		float breath = Mth.sin(state.ageInTicks * 0.12F) * 0.15F;
		this.body.y += 3.2F + breath;
		this.body.xRot = Mth.HALF_PI + 0.02F * breath;
		this.head.y += 3.4F + breath * 0.5F;
		this.head.z += 0.6F;
		this.head.xRot = 0.24F;
		this.head.zRot = 0.14F;
		// Front paws fold BACKWARD under chest (+xRot), hind paws fold FORWARD under belly (-xRot) -> true compact cat loaf!
		this.leftFrontLeg.y += 2.8F;
		this.rightFrontLeg.y += 2.8F;
		this.leftFrontLeg.xRot = 1.28F;
		this.rightFrontLeg.xRot = 1.28F;
		this.leftHindLeg.y += 2.8F;
		this.rightHindLeg.y += 2.8F;
		this.leftHindLeg.xRot = -1.22F;
		this.rightHindLeg.xRot = -1.22F;
		// Tail rests softly aligned behind the loaf
		this.tail1.xRot = 1.48F;
		this.tail1.yRot = 0.20F + Mth.sin(state.ageInTicks * 0.08F) * 0.06F;
		this.tail2.xRot = 1.54F;
		this.tail2.yRot = 0.32F;
	}
}
