package com.laowu.client.render;

import com.laowu.cat.LaowuActionState;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.FelineRenderState;
import net.minecraft.util.Mth;

/**
 * Independent parent-child hierarchical articulated feline rigs for BOTH adult cats (64x32 vanilla UV compatible)
 * and baby kittens (32x32 vanilla 26.4.1 baby UV compatible), eliminating flat-sibling clipping across all
 * continuous motion states (fleeing legs, nest loafing, standoff averted gaze, crab hop, rear strut, carried wiggle).
 */
public final class LaowuFelineRigAnimator {
	public static final String RIG = "laowu_rig";
	public static final String SPINE = "laowu_spine";
	public static final String TORSO = "laowu_torso";
	public static final String NECK = "laowu_neck";
	public static final String HEAD = "laowu_head";
	public static final String JAW = "laowu_jaw";
	public static final String EAR_LEFT = "laowu_ear_left";
	public static final String EAR_RIGHT = "laowu_ear_right";
	public static final String FRONT_LEFT = "laowu_front_left";
	public static final String FRONT_RIGHT = "laowu_front_right";
	public static final String HIND_LEFT = "laowu_hind_left";
	public static final String HIND_RIGHT = "laowu_hind_right";
	public static final String TAIL1 = "laowu_tail1";
	public static final String TAIL2 = "laowu_tail2";

	private LaowuFelineRigAnimator() {
	}

	/**
	 * Builds the independent adult hierarchical skeleton while preserving exact 64x32 vanilla cat & collar UVs
	 * and keeping empty compatibility stubs for {@code AbstractFelineModel}.
	 */
	public static MeshDefinition buildAdultHierarchicalMesh(CubeDeformation deform) {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		addVanillaEmptyStubs(root);

		CubeDeformation tail2Deform = new CubeDeformation(-0.02F);

		PartDefinition rig = root.addOrReplaceChild(RIG, CubeListBuilder.create(), PartPose.offset(0.0F, 17.0F, 1.0F));
		PartDefinition spine = rig.addOrReplaceChild(SPINE, CubeListBuilder.create(), PartPose.ZERO);

		// Exact vanilla 4x16x6 torso rotated +90 deg around X -> identical 64x32 skin & collar UV mapping
		spine.addOrReplaceChild(TORSO,
			CubeListBuilder.create()
				.texOffs(20, 0)
				.addBox(-2.0F, -8.0F, -3.0F, 4.0F, 16.0F, 6.0F, deform),
			PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, Mth.HALF_PI, 0.0F, 0.0F));

		// Neck -> Head -> Independent Ears & Hinged Jaw
		PartDefinition neck = spine.addOrReplaceChild(NECK, CubeListBuilder.create(), PartPose.offset(0.0F, -1.5F, -7.5F));
		PartDefinition head = neck.addOrReplaceChild(HEAD,
			CubeListBuilder.create()
				.addBox("main", -2.5F, -2.0F, -3.0F, 5.0F, 4.0F, 5.0F, deform)
				.addBox("nose_upper", -1.5F, -0.001F, -4.0F, 3, 1, 2, deform, 0, 24),
			PartPose.offset(0.0F, -0.5F, -2.5F));

		head.addOrReplaceChild(JAW,
			CubeListBuilder.create()
				.addBox("jaw", -1.5F, 0.0F, -2.0F, 3, 1, 2, deform, 0, 25),
			PartPose.offset(0.0F, 0.999F, -2.0F));

		head.addOrReplaceChild(EAR_LEFT,
			CubeListBuilder.create()
				.addBox("ear1", 0.0F, -1.0F, -1.0F, 1, 1, 2, deform, 0, 10),
			PartPose.offset(-2.0F, -2.0F, 1.0F));

		head.addOrReplaceChild(EAR_RIGHT,
			CubeListBuilder.create()
				.addBox("ear2", -1.0F, -1.0F, -1.0F, 1, 1, 2, deform, 6, 10),
			PartPose.offset(2.0F, -2.0F, 1.0F));

		// Center-pivoted legs anchored flush at spine shoulder & hip sockets (matches torso [-2..+2] cleanly!)
		CubeListBuilder frontLeg = CubeListBuilder.create()
			.texOffs(40, 0)
			.addBox(-1.0F, 0.0F, -1.0F, 2.0F, 10.0F, 2.0F, deform);
		spine.addOrReplaceChild(FRONT_LEFT, frontLeg, PartPose.offset(1.12F, -2.9F, -5.0F));
		spine.addOrReplaceChild(FRONT_RIGHT, frontLeg, PartPose.offset(-1.12F, -2.9F, -5.0F));

		CubeListBuilder hindLeg = CubeListBuilder.create()
			.texOffs(8, 13)
			.addBox(-1.0F, 0.0F, -1.0F, 2.0F, 6.0F, 2.0F, deform);
		spine.addOrReplaceChild(HIND_LEFT, hindLeg, PartPose.offset(1.12F, 1.0F, 5.5F));
		spine.addOrReplaceChild(HIND_RIGHT, hindLeg, PartPose.offset(-1.12F, 1.0F, 5.5F));

		// True parent-child tail chain: tail2 is a direct child of tail1 (mathematically impossible to detach!)
		PartDefinition tail1 = spine.addOrReplaceChild(TAIL1,
			CubeListBuilder.create()
				.texOffs(0, 15)
				.addBox(-0.5F, 0.0F, -0.5F, 1.0F, 8.0F, 1.0F, deform),
			PartPose.offsetAndRotation(0.0F, -2.0F, 7.2F, 0.9F, 0.0F, 0.0F));

		tail1.addOrReplaceChild(TAIL2,
			CubeListBuilder.create()
				.texOffs(4, 15)
				.addBox(-0.5F, 0.0F, -0.5F, 1.0F, 8.0F, 1.0F, tail2Deform),
			PartPose.offset(0.0F, 7.6F, 0.0F));

		return mesh;
	}

	/**
	 * Builds the independent baby kitten hierarchical skeleton preserving exact 26.4.1 32x32 baby cat & collar UVs.
	 */
	public static LayerDefinition buildBabyHierarchicalLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		addVanillaEmptyStubs(root);

		PartDefinition rig = root.addOrReplaceChild(RIG, CubeListBuilder.create(), PartPose.offset(0.0F, 20.5F, 0.5F));
		PartDefinition spine = rig.addOrReplaceChild(SPINE, CubeListBuilder.create(), PartPose.ZERO);

		spine.addOrReplaceChild(TORSO,
			CubeListBuilder.create()
				.texOffs(0, 8)
				.addBox(-2.0F, -1.5F, -3.5F, 4.0F, 3.0F, 7.0F),
			PartPose.ZERO);

		PartDefinition neck = spine.addOrReplaceChild(NECK, CubeListBuilder.create(), PartPose.offset(0.0F, -0.5F, -3.625F));
		PartDefinition head = neck.addOrReplaceChild(HEAD,
			CubeListBuilder.create()
				.texOffs(0, 0).addBox(-2.5F, -3.0F, -2.875F, 5.0F, 4.0F, 4.0F)
				.texOffs(18, 3).addBox(-1.5F, -1.0F, -3.875F, 3.0F, 1.0F, 1.0F),
			PartPose.ZERO);

		head.addOrReplaceChild(JAW,
			CubeListBuilder.create()
				.texOffs(18, 4).addBox(-1.5F, 0.0F, -1.0F, 3.0F, 1.0F, 1.0F),
			PartPose.offset(0.0F, 0.0F, -2.875F));

		head.addOrReplaceChild(EAR_LEFT,
			CubeListBuilder.create()
				.texOffs(18, 0).addBox(0.0F, -1.0F, -1.0F, 1.0F, 1.0F, 2.0F),
			PartPose.offset(-2.0F, -3.0F, 0.125F));

		head.addOrReplaceChild(EAR_RIGHT,
			CubeListBuilder.create()
				.texOffs(24, 0).addBox(-1.0F, -1.0F, -1.0F, 1.0F, 1.0F, 2.0F),
			PartPose.offset(2.0F, -3.0F, 0.125F));

		spine.addOrReplaceChild(FRONT_LEFT,
			CubeListBuilder.create().texOffs(18, 18).addBox(-0.5F, 0.0F, -1.0F, 1.0F, 2.0F, 2.0F),
			PartPose.offset(1.10F, 1.5F, -2.0F));
		spine.addOrReplaceChild(FRONT_RIGHT,
			CubeListBuilder.create().texOffs(12, 18).addBox(-0.5F, 0.0F, -1.0F, 1.0F, 2.0F, 2.0F),
			PartPose.offset(-1.10F, 1.5F, -2.0F));
		spine.addOrReplaceChild(HIND_LEFT,
			CubeListBuilder.create().texOffs(18, 22).addBox(-0.5F, 0.0F, -1.0F, 1.0F, 2.0F, 2.0F),
			PartPose.offset(1.10F, 1.5F, 2.0F));
		spine.addOrReplaceChild(HIND_RIGHT,
			CubeListBuilder.create().texOffs(12, 22).addBox(-0.5F, 0.0F, -1.0F, 1.0F, 2.0F, 2.0F),
			PartPose.offset(-1.10F, 1.5F, 2.0F));

		spine.addOrReplaceChild(TAIL1,
			CubeListBuilder.create().texOffs(0, 18).addBox(-0.5F, -0.107F, 0.0849F, 1.0F, 1.0F, 5.0F),
			PartPose.offsetAndRotation(0.0F, -1.393F, 3.4151F, -0.567232F, 0.0F, 0.0F));

		return LayerDefinition.create(mesh, 32, 32);
	}

	private static void addVanillaEmptyStubs(PartDefinition root) {
		for (String name : new String[]{"head", "body", "tail1", "tail2", "left_hind_leg", "right_hind_leg", "left_front_leg", "right_front_leg"}) {
			root.addOrReplaceChild(name, CubeListBuilder.create(), PartPose.ZERO);
		}
	}

	// ======================== ADULT HIERARCHICAL ANIMATOR ========================

	public static void animateAdult(ModelPart root, FelineRenderState state) {
		if (!root.hasChild(RIG)) {
			return;
		}
		ModelPart rig = root.getChild(RIG);
		ModelPart spine = rig.getChild(SPINE);
		ModelPart neck = spine.getChild(NECK);
		ModelPart head = neck.getChild(HEAD);
		ModelPart jaw = head.getChild(JAW);
		ModelPart earL = head.getChild(EAR_LEFT);
		ModelPart earR = head.getChild(EAR_RIGHT);
		ModelPart fl = spine.getChild(FRONT_LEFT);
		ModelPart fr = spine.getChild(FRONT_RIGHT);
		ModelPart hl = spine.getChild(HIND_LEFT);
		ModelPart hr = spine.getChild(HIND_RIGHT);
		ModelPart t1 = spine.getChild(TAIL1);
		ModelPart t2 = t1.getChild(TAIL2);

		LaowuRenderData data = state.getDataOrDefault(LaowuRenderData.KEY, LaowuRenderData.DEFAULT);
		LaowuActionState act = data.carried() ? LaowuActionState.CARRIED : data.actionState();

		// 1) Base locomotion / sit / vanilla lie pose on clean hierarchical bones
		applyAdultBasePose(state, data, rig, spine, neck, head, fl, fr, hl, hr, t1, t2);

		// 2) Ears (airplane ears or asymmetric confused tilt)
		applyEars(state, data, act, earL, earR);

		// 3) Reset jaw each frame
		jaw.xRot = 0.0F;
		jaw.yRot = 0.0F;

		float p = data.actionProgress();
		switch (act) {
			case HISS -> {
				float env = LaowuRenderData.envelope(p, 0.14F, 0.80F);
				float intensity = 0.85F + (data.laowuValue() / 100.0F) * 0.28F;
				float tremble = Mth.sin(state.ageInTicks * 2.5F) * 0.06F * env * intensity;
				rig.y -= 1.0F * env * intensity;
				spine.xRot = -0.10F * env; // high defensive back arch
				neck.xRot = 0.20F * env;
				head.xRot = 0.24F * env + tremble;
				head.yRot += tremble * 0.8F;
				head.zRot = tremble;
				jaw.xRot = 0.60F * env;
				// Braced front legs angled slightly forward cleanly without intersecting chest
				fl.xRot = -0.22F * env;
				fr.xRot = -0.22F * env;
				hl.xRot = 0.18F * env;
				hr.xRot = 0.18F * env;
				// Tall bottle-brush S-curved tail waving overhead (zRot bends tip sideways cleanly!)
				t1.xRot = 2.28F * env + 0.9F * (1.0F - env);
				t1.yRot = Mth.sin(state.ageInTicks * 1.4F) * 0.52F * env;
				t2.xRot = -0.45F * env;
				t2.zRot = Mth.sin(state.ageInTicks * 1.4F - 0.7F) * 0.55F * env;
			}
			case STANDOFF -> {
				// Iconic extended pre-fight standoff ("大幅歪头 + 故意斜眼不直视 + S形竖尾慢甩 + 拖长呜叫")!
				float env = LaowuRenderData.envelope(p, 0.08F, 0.92F);
				float sideSign = (data.entityIdSalt() & 1) == 0 ? 1.0F : -1.0F;
				float slowSway = Mth.sin(state.ageInTicks * 0.16F);
				float glanceCycle = Mth.sin(state.ageInTicks * 0.12F);
				float chomp = 0.5F + 0.5F * Mth.sin(state.ageInTicks * 1.35F);

				rig.y += 0.40F * env;
				spine.yRot = sideSign * 0.34F * env; // puffed broadside silhouette
				spine.zRot = slowSway * 0.07F * env;
				spine.xRot = -0.06F * env;

				// Unmistakable ~30 deg tilted head + deliberate 45-55 deg averted sidelong glare ("不注视的注视")!
				neck.yRot = sideSign * (0.28F + 0.16F * glanceCycle) * env;
				head.yRot = sideSign * (0.58F + 0.16F * glanceCycle) * env;
				head.zRot = -sideSign * (0.50F + 0.10F * slowSway) * env;
				head.xRot = (0.06F - 0.10F * chomp) * env;
				jaw.xRot = (0.10F + 0.48F * chomp) * env;
				jaw.yRot = Mth.sin(state.ageInTicks * 0.68F) * 0.18F * env;

				// Tense planted broadside stance
				fl.xRot = -0.14F * env;
				fr.xRot = 0.12F * env;
				hl.xRot = 0.12F * env;
				hr.xRot = -0.10F * env;

				// High arched S-curved warning tail slowly whipping sideways (NOT a rigid horizontal stick!)
				t1.xRot = 2.22F * env + 0.9F * (1.0F - env);
				t1.yRot = Mth.sin(state.ageInTicks * 0.34F) * 0.58F * env;
				t2.xRot = -0.58F * env;
				t2.zRot = Mth.sin(state.ageInTicks * 0.34F - 0.9F) * 0.65F * env;
			}
			case CHEW_GUM -> {
				float env = LaowuRenderData.envelope(p, 0.10F, 0.88F);
				float chomp = 0.5F + 0.5F * Mth.sin(state.ageInTicks * 1.65F);
				float grind = Mth.sin(state.ageInTicks * 0.82F);
				rig.y += 0.50F * env;
				spine.zRot = grind * 0.07F * env;
				head.xRot = (0.10F - chomp * 0.14F) * env;
				head.zRot = grind * 0.18F * env;
				jaw.xRot = (0.12F + 0.62F * chomp) * env;
				jaw.yRot = grind * 0.22F * env;
				fl.xRot = -0.16F * env;
				fr.xRot = -0.16F * env;
				t1.xRot = 1.95F;
				t1.yRot = Mth.sin(state.ageInTicks * 0.44F) * 0.55F * env;
				t2.xRot = -0.40F;
				t2.zRot = Mth.sin(state.ageInTicks * 0.44F - 0.8F) * 0.60F * env;
			}
			case CONFUSED -> {
				float env = LaowuRenderData.envelope(p, 0.10F, 0.86F);
				float sway = Mth.sin(state.ageInTicks * 0.15F);
				neck.zRot = 0.14F * env;
				head.zRot = (0.44F + sway * 0.14F) * env;
				head.yRot += Mth.sin(state.ageInTicks * 0.11F) * 0.28F * env;
				head.xRot = -0.14F * env;
				t1.xRot = 1.35F;
				t1.yRot = Mth.sin(state.ageInTicks * 0.18F) * 0.22F;
				t2.xRot = 0.18F;
			}
			case POUNCE -> {
				if (p < 0.34F) {
					float t = p / 0.34F;
					float wiggle = Mth.sin(state.ageInTicks * 2.2F) * 0.20F * t;
					rig.y += 1.6F * t;
					spine.xRot = 0.12F * t;
					head.xRot = -0.16F * t;
					fl.xRot = -0.45F * t;
					fr.xRot = -0.45F * t;
					hl.xRot = 0.38F * t;
					hr.xRot = 0.38F * t;
					t1.xRot = 1.45F;
					t1.yRot = wiggle * 1.6F;
					t2.zRot = -wiggle * 1.6F;
				} else {
					float t = (p - 0.34F) / 0.66F;
					float leap = Mth.sin(t * Mth.PI);
					rig.y -= 1.8F * leap;
					spine.xRot = -0.22F * leap;
					head.xRot = 0.15F * leap;
					jaw.xRot = 0.42F * leap;
					fl.xRot = -0.95F * leap;
					fr.xRot = -0.95F * leap;
					hl.xRot = 0.78F * leap;
					hr.xRot = 0.78F * leap;
					t1.xRot = 1.52F;
					t2.xRot = 0.08F;
				}
			}
			case EARTH_SLAM -> {
				// Signature "老吴撼地掌":
				// 0.00..0.28: low cougar bluff-charge crouch dash ->
				// 0.28..0.52: hard brake & dramatic high two-paw rear-up ->
				// 0.52..1.00: explosive double-paw ground slam + shockwave tremor recoil!
				if (p < 0.28F) {
					float t = p / 0.28F;
					float stride = Mth.sin(t * Mth.PI * 2.0F);
					rig.y += 1.25F * t;
					spine.xRot = 0.12F * t;
					head.xRot = -0.14F * t;
					jaw.xRot = 0.35F * t;
					fl.xRot = (-0.30F + 0.32F * stride) * t;
					fr.xRot = (-0.30F - 0.32F * stride) * t;
					hl.xRot = (0.30F - 0.32F * stride) * t;
					hr.xRot = (0.30F + 0.32F * stride) * t;
					t1.xRot = 1.65F;
					t2.xRot = 0.10F;
				} else if (p < 0.52F) {
					float t = (p - 0.28F) / 0.24F;
					float lift = t * t * (3.0F - 2.0F * t);
					rig.y -= 2.10F * lift;
					spine.xRot = Mth.lerp(lift, 0.12F, -0.54F); // high dramatic rear-up!
					neck.xRot = 0.36F * lift;
					head.xRot = 0.18F * lift;
					jaw.xRot = 0.68F * lift;
					// BOTH front paws lifted high overhead and flared wide outside head (zero clipping!)
					fl.xRot = Mth.lerp(lift, -0.30F, -1.72F);
					fr.xRot = Mth.lerp(lift, -0.30F, -1.72F);
					fl.zRot = -0.38F * lift;
					fr.zRot = 0.38F * lift;
					// Hind legs counter-rotated firmly onto ground
					hl.xRot = 0.54F * lift;
					hr.xRot = 0.54F * lift;
					t1.xRot = 1.10F;
					t2.xRot = 0.45F;
				} else if (p < 0.68F) {
					float t = (p - 0.52F) / 0.16F;
					float slam = Math.min(1.0F, t * t);
					float quake = Mth.sin(t * Mth.PI * 3.0F) * 0.08F * slam;
					rig.y += Mth.lerp(slam, -2.10F, 2.30F);
					spine.xRot = Mth.lerp(slam, -0.54F, 0.26F); // slams front torso hard into ground!
					spine.zRot = quake;
					neck.xRot = Mth.lerp(slam, 0.36F, -0.18F);
					head.xRot = -0.12F * slam;
					jaw.xRot = 0.65F;
					// BOTH front paws slam straight down splayed forward onto earth!
					fl.xRot = Mth.lerp(slam, -1.72F, -0.58F);
					fr.xRot = Mth.lerp(slam, -1.72F, -0.58F);
					fl.zRot = -0.34F;
					fr.zRot = 0.34F;
					hl.xRot = Mth.lerp(slam, 0.54F, 0.18F);
					hr.xRot = Mth.lerp(slam, 0.54F, 0.18F);
					t1.xRot = Mth.lerp(slam, 1.10F, 2.25F);
					t2.xRot = -0.42F * slam;
				} else {
					float t = (p - 0.68F) / 0.32F;
					float hold = 1.0F - (t * t * (3.0F - 2.0F * t));
					rig.y += 2.30F * hold;
					spine.xRot = 0.26F * hold;
					neck.xRot = -0.18F * hold;
					head.xRot = -0.12F * hold;
					jaw.xRot = 0.55F * hold;
					fl.xRot = -0.58F * hold;
					fr.xRot = -0.58F * hold;
					fl.zRot = -0.34F * hold;
					fr.zRot = 0.34F * hold;
					hl.xRot = 0.18F * hold;
					hr.xRot = 0.18F * hold;
					t1.xRot = Mth.lerp(hold, 0.90F, 2.25F);
					t2.xRot = -0.42F * hold;
				}
			}
			case SWIPE_LEFT, SWIPE_RIGHT -> {
				boolean left = act == LaowuActionState.SWIPE_LEFT;
				float swing = Mth.sin(p * Mth.PI);
				float dir = left ? 1.0F : -1.0F;
				rig.y -= 0.7F * swing;
				spine.xRot = -0.18F * swing;
				spine.zRot = dir * 0.12F * swing;
				head.yRot -= dir * 0.20F * swing;
				jaw.xRot = 0.36F * swing;

				float pawPitch = p < 0.35F
					? Mth.lerp(p / 0.35F, 0.0F, -1.78F)
					: Mth.lerp((p - 0.35F) / 0.65F, -1.78F, -0.25F);
				ModelPart active = left ? fl : fr;
				ModelPart brace = left ? fr : fl;
				active.xRot = pawPitch;
				// Clear lateral flare so paw swings OUTSIDE the cheek with zero head clipping!
				active.zRot = -dir * (0.28F + 0.38F * swing);
				brace.xRot = 0.20F * swing;
				hl.xRot = 0.16F * swing;
				hr.xRot = 0.16F * swing;
				t1.xRot = 1.85F;
				t1.yRot = -dir * 0.65F * swing;
				t2.zRot = -dir * 0.55F * swing;
			}
			case ENTRY_CRAB_HOP -> {
				float hop = Math.abs(Mth.sin(p * Mth.PI * 2.0F));
				float env = LaowuRenderData.envelope(p, 0.08F, 0.90F);
				rig.y -= (0.9F + 1.4F * hop) * env;
				spine.xRot = -0.10F * env;
				spine.yRot = 0.42F * env; // authentic sideways crab orientation!
				spine.zRot = 0.16F * env;
				head.yRot = -0.35F * env; // glaring back toward opponent
				head.xRot = 0.16F * env;
				jaw.xRot = 0.50F * env;
				fl.xRot = (-0.28F + 0.34F * hop) * env;
				fr.xRot = (0.22F - 0.34F * hop) * env;
				hl.xRot = (0.28F - 0.34F * hop) * env;
				hr.xRot = (-0.22F + 0.34F * hop) * env;
				t1.xRot = 2.15F * env + 0.9F * (1.0F - env);
				t1.yRot = Mth.sin(state.ageInTicks * 1.2F) * 0.35F * env;
				t2.xRot = -0.32F * env;
			}
			case ENTRY_SPRING_VAULT -> {
				float arc = Mth.sin(p * Mth.PI);
				rig.y -= 2.4F * arc;
				spine.xRot = -0.24F * arc;
				head.xRot = 0.16F * arc;
				jaw.xRot = 0.52F * arc;
				fl.xRot = -1.05F * arc;
				fr.xRot = -1.05F * arc;
				hl.xRot = 0.85F * arc;
				hr.xRot = 0.85F * arc;
				t1.xRot = 1.42F;
				t2.xRot = 0.12F;
			}
			case ENTRY_LOW_DASH -> {
				float env = LaowuRenderData.envelope(p, 0.10F, 0.88F);
				float stride = Mth.sin(state.ageInTicks * 1.9F);
				rig.y += 1.0F * env;
				spine.xRot = 0.06F * env;
				head.xRot = -0.12F * env;
				// Clamped sprint range so fast legs never clip chest
				fl.xRot = (-0.25F + 0.42F * stride) * env;
				fr.xRot = (-0.25F - 0.42F * stride) * env;
				hl.xRot = (0.25F - 0.44F * stride) * env;
				hr.xRot = (0.25F + 0.44F * stride) * env;
				t1.xRot = 1.56F;
				t2.xRot = 0.04F;
			}
			case ENTRY_REAR_STRUT -> {
				float env = LaowuRenderData.envelope(p, 0.16F, 0.82F);
				float pawAlt = Mth.sin(state.ageInTicks * 1.8F);
				rig.y -= 1.2F * env;
				spine.xRot = -0.42F * env; // whole upper torso, neck, head, front legs & tail rotate cleanly together!
				neck.xRot = 0.28F * env;
				head.xRot = 0.14F * env;
				jaw.xRot = 0.52F * env;
				fl.xRot = (-1.15F + 0.35F * pawAlt) * env;
				fr.xRot = (-1.15F - 0.35F * pawAlt) * env;
				fl.zRot = -0.26F * env;
				fr.zRot = 0.26F * env;
				hl.xRot = 0.42F * env; // counter-rotated so hind legs plant firmly upright on floor!
				hr.xRot = 0.42F * env;
				t1.xRot = 1.15F; // tripod balance tail smoothly curving behind
				t2.xRot = 0.45F;
			}
			case FLEE -> {
				// ZERO-CLIPPING tucked-tail sprint! Anatomically clamped stride angles + low tucked tail!
				float stride = Mth.sin(state.ageInTicks * 2.0F);
				rig.y += 0.45F + Math.abs(stride) * 0.32F;
				spine.xRot = 0.06F * stride;
				neck.xRot = 0.10F;
				head.xRot = 0.14F;
				fl.xRot = -0.05F + 0.42F * stride; // strictly [-0.47 .. +0.37], ZERO chest/shoulder clipping!
				fr.xRot = -0.05F - 0.42F * stride;
				hl.xRot = 0.06F - 0.44F * stride;  // strictly [-0.38 .. +0.50], ZERO belly clipping!
				hr.xRot = 0.06F + 0.44F * stride;
				// Tail tucked cleanly downward-back behind hind legs
				t1.xRot = 0.34F;
				t1.yRot = 0.0F;
				t2.xRot = 0.14F;
				t2.zRot = 0.0F;
			}
			case NEST_REST -> {
				// ZERO-CLIPPING cozy curled-up donut loaf ("蜷成一团的猫猫面包") 100% INSIDE the 12x12 nest cushion!
				float breath = Mth.sin(state.ageInTicks * 0.12F) * 0.10F;
				rig.y = 20.45F + breath;
				rig.z = 0.2F;
				spine.xRot = 0.02F * breath;
				spine.zScale = 0.78F; // cozy curled spine compactness so head & rump stay well inside wooden walls
				neck.y = -0.7F;
				neck.z = -5.8F;
				neck.yRot = -0.58F; // head curls softly to the right flank like a real sleeping croissant cat!
				head.xRot = 0.24F;
				head.yRot = -0.22F;
				head.zRot = 0.18F;
				// Compact tucked paws hidden cleanly under the loaf silhouette with zero poking through torso/nest!
				fl.y = 1.7F;
				fr.y = 1.7F;
				fl.yScale = 0.34F;
				fr.yScale = 0.34F;
				fl.xRot = 1.44F;
				fr.xRot = 1.44F;
				hl.y = 1.9F;
				hr.y = 1.9F;
				hl.yScale = 0.42F;
				hr.yScale = 0.42F;
				hl.xRot = -1.36F;
				hr.xRot = -1.36F;
				// Tail wraps TIGHTLY forward along the cat's own left flank (100% inside nest walls, ZERO wood clipping!)
				t1.y = 0.1F;
				t1.yScale = 0.78F;
				t1.xRot = 1.54F;
				t1.yRot = 2.48F + Mth.sin(state.ageInTicks * 0.08F) * 0.04F;
				t2.yScale = 0.72F;
				t2.xRot = 0.02F;
				t2.zRot = -0.82F;
			}
			case DEPARTING -> {
				float bounce = Math.abs(Mth.sin(state.ageInTicks * 0.52F)) * 0.70F;
				rig.y -= bounce;
				t1.xRot = 1.95F;
				t1.yRot = Mth.sin(state.ageInTicks * 0.42F) * 0.30F;
				t2.xRot = -0.30F;
				t2.zRot = Mth.sin(state.ageInTicks * 0.42F - 0.6F) * 0.30F;
			}
			case CARRIED -> {
				// Hilarious dangling/kicking carried pose when scooped up by a player!
				float kick = Mth.sin(state.ageInTicks * 1.45F);
				float fury = (data.wildFeral() || data.laowuValue() >= 55) ? 1.0F : 0.4F;
				spine.xRot = 0.16F;
				spine.zRot = Mth.sin(state.ageInTicks * 0.85F) * 0.07F * fury;
				head.xRot = -0.14F;
				head.zRot = Mth.sin(state.ageInTicks * 0.9F) * 0.10F * fury;
				jaw.xRot = fury > 0.6F ? (0.28F + 0.25F * Math.abs(Mth.sin(state.ageInTicks * 1.2F))) : 0.0F;
				// Dangling kicking paws strictly below torso (positive xRot = downward-back, zero clipping!)
				fl.xRot = 0.32F + 0.26F * kick * fury;
				fr.xRot = 0.32F - 0.26F * kick * fury;
				hl.xRot = 0.40F - 0.28F * kick * fury;
				hr.xRot = 0.40F + 0.28F * kick * fury;
				t1.xRot = 0.85F;
				t1.yRot = Mth.sin(state.ageInTicks * 1.1F) * 0.55F * fury;
				t2.xRot = 0.20F;
				t2.zRot = Mth.sin(state.ageInTicks * 1.1F - 0.6F) * 0.55F * fury;
			}
			case CHASE_SPRINT -> {
				// Low crouched predator pursuit bound ("乘胜追击低伏疾跑") — distinct from upright walk & tucked FLEE!
				// Strictly clamped limb swing [-0.48..+0.44] keeps zero chest/belly clipping across every phase!
				float bound = Mth.sin(state.ageInTicks * 2.25F);
				rig.y += 1.05F - Math.abs(bound) * 0.45F;
				spine.xRot = 0.08F + 0.07F * bound; // sleek hunter lean forward
				neck.xRot = -0.16F;
				head.xRot = 0.08F;
				jaw.xRot = 0.24F + 0.12F * Math.abs(bound);
				// Paired cheetah-like bounding stride (front pair vs hind pair out of phase!)
				fl.xRot = -0.06F + 0.42F * bound;
				fr.xRot = -0.06F + 0.36F * Mth.sin(state.ageInTicks * 2.25F - 0.45F);
				hl.xRot = 0.06F - 0.44F * bound;
				hr.xRot = 0.06F - 0.38F * Mth.sin(state.ageInTicks * 2.25F - 0.45F);
				// High horizontal rudder tail whipping straight behind for balance!
				t1.xRot = 1.56F;
				t1.yRot = Mth.sin(state.ageInTicks * 1.15F) * 0.28F;
				t2.xRot = 0.04F;
				t2.zRot = Mth.sin(state.ageInTicks * 1.15F - 0.7F) * 0.32F;
			}
			case VICTORY_GROOM -> {
				// Proud triumphant victory groom / happy petted purr!
				float env = LaowuRenderData.envelope(p, 0.12F, 0.85F);
				float lick = 0.5F + 0.5F * Mth.sin(state.ageInTicks * 0.95F);
				rig.y += 0.35F * env;
				spine.xRot = -0.16F * env;
				neck.xRot = 0.14F * env;
				head.xRot = (0.20F + 0.14F * lick) * env;
				head.zRot = -0.16F * env;
				// Gently raised right paw grooming cheek/whiskers (cleanly angled outward!)
				fr.xRot = (-0.82F - 0.22F * lick) * env;
				fr.zRot = 0.24F * env;
				// High happy question-mark tail swaying proudly!
				t1.xRot = 2.08F * env + 0.9F * (1.0F - env);
				t1.yRot = Mth.sin(state.ageInTicks * 0.32F) * 0.34F * env;
				t2.xRot = -0.42F * env;
				t2.zRot = Mth.sin(state.ageInTicks * 0.32F - 0.6F) * 0.36F * env;
			}
			case IDLE -> {
			}
		}
	}

	private static void applyAdultBasePose(
		FelineRenderState state, LaowuRenderData data,
		ModelPart rig, ModelPart spine, ModelPart neck, ModelPart head,
		ModelPart fl, ModelPart fr, ModelPart hl, ModelPart hr,
		ModelPart t1, ModelPart t2
	) {
		// Reset transforms to clean neutral standing pose
		rig.x = 0.0F;
		rig.y = 17.0F;
		rig.z = 1.0F;
		rig.xRot = 0.0F;
		rig.yRot = 0.0F;
		rig.zRot = 0.0F;

		spine.x = 0.0F;
		spine.y = 0.0F;
		spine.z = 0.0F;
		spine.xRot = 0.0F;
		spine.yRot = 0.0F;
		spine.zRot = 0.0F;
		spine.xScale = 1.0F;
		spine.yScale = 1.0F;
		spine.zScale = 1.0F;

		neck.x = 0.0F;
		neck.y = -1.5F;
		neck.z = -7.5F;
		neck.xRot = 0.0F;
		neck.yRot = 0.0F;
		neck.zRot = 0.0F;

		head.x = 0.0F;
		head.y = -0.5F;
		head.z = -2.5F;
		head.xRot = state.xRot * Mth.DEG_TO_RAD;
		head.yRot = state.yRot * Mth.DEG_TO_RAD;
		head.zRot = 0.0F;

		fl.x = 1.12F; fl.y = -2.9F; fl.z = -5.0F; fl.xScale = 1.0F; fl.yScale = 1.0F; fl.zScale = 1.0F; fl.zRot = 0.0F;
		fr.x = -1.12F; fr.y = -2.9F; fr.z = -5.0F; fr.xScale = 1.0F; fr.yScale = 1.0F; fr.zScale = 1.0F; fr.zRot = 0.0F;
		hl.x = 1.12F; hl.y = 1.0F; hl.z = 5.5F; hl.xScale = 1.0F; hl.yScale = 1.0F; hl.zScale = 1.0F; hl.zRot = 0.0F;
		hr.x = -1.12F; hr.y = 1.0F; hr.z = 5.5F; hr.xScale = 1.0F; hr.yScale = 1.0F; hr.zScale = 1.0F; hr.zRot = 0.0F;

		t1.y = -2.0F;
		t1.yScale = 1.0F;
		t1.xRot = 0.90F;
		t1.yRot = 0.0F;
		t1.zRot = 0.0F;
		t2.yScale = 1.0F;
		t2.xRot = 0.15F;
		t2.yRot = 0.0F;
		t2.zRot = 0.0F;

		// Walk animation (clamped cleanly to avoid any torso overlap)
		float walkPos = state.walkAnimationPos;
		float walkAmt = Math.min(1.0F, state.walkAnimationSpeed);
		if (state.isSitting) {
			rig.y = 18.8F;
			spine.xRot = -0.52F; // rear down, chest up
			neck.xRot = 0.45F;
			fl.xRot = 0.35F;
			fr.xRot = 0.35F;
			hl.xRot = -0.95F;
			hr.xRot = -0.95F;
			hl.y = 2.0F;
			hr.y = 2.0F;
			t1.xRot = 1.50F;
			t2.xRot = 0.30F;
		} else {
			if (state.isCrouching) {
				rig.y += 1.2F;
				t1.xRot = 1.50F;
				t2.xRot = 0.05F;
			}
			float swingAmp = state.isSprinting ? 0.56F : 0.48F;
			float c = Mth.cos(walkPos * 0.6662F) * swingAmp * walkAmt;
			fl.xRot = c;
			fr.xRot = -c;
			hl.xRot = -c;
			hr.xRot = c;
			if (state.isSprinting) {
				t1.xRot = 1.52F;
				t2.xRot = 0.05F;
			} else {
				t2.xRot = 0.20F + Mth.cos(walkPos) * 0.35F * walkAmt;
			}
			// Restless high-XM idle tail twitch
			if (data.actionState() == LaowuActionState.IDLE && data.laowuValue() >= 55) {
				float xm = (data.laowuValue() - 55) / 45.0F;
				t1.yRot = Mth.sin(state.ageInTicks * (0.25F + 0.15F * xm)) * (0.20F + 0.24F * xm);
				t2.zRot = Mth.sin(state.ageInTicks * (0.25F + 0.15F * xm) - 0.8F) * (0.25F + 0.30F * xm);
			}
		}

		// Vanilla bed-lying interpolation preserved cleanly
		if (state.lieDownAmount > 0.0F && data.actionState() == LaowuActionState.IDLE) {
			float f = state.lieDownAmount;
			head.zRot = Mth.rotLerp(f, head.zRot, -1.2707963F);
			head.yRot = Mth.rotLerp(f, head.yRot, 1.2707963F);
			fl.xRot = Mth.lerp(f, fl.xRot, -0.75F);
			fr.xRot = Mth.lerp(f, fr.xRot, -0.45F);
			hl.xRot = Mth.lerp(f, hl.xRot, -0.35F);
			hr.xRot = Mth.lerp(f, hr.xRot, 0.40F);
			t1.xRot = Mth.rotLerp(state.lieDownAmountTail, t1.xRot, 0.80F);
			t2.xRot = Mth.rotLerp(state.lieDownAmountTail, t2.xRot, -0.30F);
		}
	}

	// ======================== BABY KITTEN HIERARCHICAL ANIMATOR ========================

	public static void animateBaby(ModelPart root, FelineRenderState state) {
		if (!root.hasChild(RIG)) {
			return;
		}
		ModelPart rig = root.getChild(RIG);
		ModelPart spine = rig.getChild(SPINE);
		ModelPart neck = spine.getChild(NECK);
		ModelPart head = neck.getChild(HEAD);
		ModelPart jaw = head.getChild(JAW);
		ModelPart earL = head.getChild(EAR_LEFT);
		ModelPart earR = head.getChild(EAR_RIGHT);
		ModelPart fl = spine.getChild(FRONT_LEFT);
		ModelPart fr = spine.getChild(FRONT_RIGHT);
		ModelPart hl = spine.getChild(HIND_LEFT);
		ModelPart hr = spine.getChild(HIND_RIGHT);
		ModelPart t1 = spine.getChild(TAIL1);

		LaowuRenderData data = state.getDataOrDefault(LaowuRenderData.KEY, LaowuRenderData.DEFAULT);
		LaowuActionState act = data.carried() ? LaowuActionState.CARRIED : data.actionState();

		// Base kitten pose (reset scales cleanly each frame!)
		rig.x = 0.0F; rig.y = 20.5F; rig.z = 0.5F;
		rig.xRot = 0.0F; rig.yRot = 0.0F; rig.zRot = 0.0F;
		rig.xScale = 1.0F; rig.yScale = 1.0F; rig.zScale = 1.0F;
		spine.x = 0.0F; spine.y = 0.0F; spine.z = 0.0F;
		spine.xRot = 0.0F; spine.yRot = 0.0F; spine.zRot = 0.0F;
		spine.xScale = 1.0F; spine.yScale = 1.0F; spine.zScale = 1.0F;
		neck.x = 0.0F; neck.y = -0.5F; neck.z = -3.625F;
		neck.xRot = 0.0F; neck.yRot = 0.0F; neck.zRot = 0.0F;
		head.x = 0.0F; head.y = 0.0F; head.z = 0.0F;
		head.xRot = state.xRot * Mth.DEG_TO_RAD;
		head.yRot = state.yRot * Mth.DEG_TO_RAD;
		head.zRot = 0.0F;
		jaw.xRot = 0.0F; jaw.yRot = 0.0F;

		fl.x = 1.10F; fl.y = 1.5F; fl.z = -2.0F; fl.yScale = 1.0F; fl.zRot = 0.0F;
		fr.x = -1.10F; fr.y = 1.5F; fr.z = -2.0F; fr.yScale = 1.0F; fr.zRot = 0.0F;
		hl.x = 1.10F; hl.y = 1.5F; hl.z = 2.0F; hl.yScale = 1.0F; hl.zRot = 0.0F;
		hr.x = -1.10F; hr.y = 1.5F; hr.z = 2.0F; hr.yScale = 1.0F; hr.zRot = 0.0F;

		// Baby tail points along +Z: negative xRot raises tip UP, positive lowers tip DOWN
		t1.xRot = -0.567232F;
		t1.yRot = 0.0F;

		float walkPos = state.walkAnimationPos;
		float walkAmt = Math.min(1.0F, state.walkAnimationSpeed);
		if (state.isSitting) {
			rig.y = 21.3F;
			spine.xRot = -0.40F;
			neck.xRot = 0.35F;
			fl.xRot = 0.25F; fr.xRot = 0.25F;
			hl.xRot = -0.80F; hr.xRot = -0.80F;
			t1.xRot = 0.15F;
		} else {
			float c = Mth.cos(walkPos * 0.85F) * 0.45F * walkAmt;
			fl.xRot = c; fr.xRot = -c; hl.xRot = -c; hr.xRot = c;
			t1.yRot = Mth.sin(walkPos * 0.5F) * 0.22F * walkAmt;
		}

		applyEars(state, data, act, earL, earR);

		float p = data.actionProgress();
		switch (act) {
			case HISS -> {
				// Adorable tiny spicy kitten arch + big airplane ears + wide open tiny jaw + upright bottle-brush tail!
				float env = LaowuRenderData.envelope(p, 0.14F, 0.80F);
				float tremble = Mth.sin(state.ageInTicks * 2.8F) * 0.08F * env;
				rig.y -= 0.75F * env;
				spine.xRot = -0.14F * env;
				head.xRot = 0.22F * env + tremble;
				head.zRot = tremble;
				jaw.xRot = 0.62F * env;
				fl.xRot = -0.25F * env;
				fr.xRot = -0.25F * env;
				hl.xRot = 0.20F * env;
				hr.xRot = 0.20F * env;
				t1.xRot = -1.25F * env - 0.56F * (1.0F - env);
				t1.yRot = Mth.sin(state.ageInTicks * 1.6F) * 0.55F * env;
			}
			case CONFUSED -> {
				float env = LaowuRenderData.envelope(p, 0.10F, 0.86F);
				head.zRot = (0.48F + Mth.sin(state.ageInTicks * 0.16F) * 0.14F) * env;
				head.xRot = -0.14F * env;
				t1.xRot = -0.85F;
				t1.yRot = Mth.sin(state.ageInTicks * 0.22F) * 0.28F;
			}
			case STANDOFF, CHEW_GUM -> {
				float env = LaowuRenderData.envelope(p, 0.10F, 0.88F);
				float chomp = 0.5F + 0.5F * Mth.sin(state.ageInTicks * 1.7F);
				head.zRot = 0.30F * env;
				jaw.xRot = (0.12F + 0.55F * chomp) * env;
				t1.xRot = -1.05F;
				t1.yRot = Mth.sin(state.ageInTicks * 0.6F) * 0.50F * env;
			}
			case EARTH_SLAM -> {
				if (p < 0.50F) {
					float lift = p / 0.50F;
					rig.y -= 1.25F * lift;
					spine.xRot = -0.42F * lift;
					jaw.xRot = 0.62F * lift;
					fl.xRot = -1.55F * lift;
					fr.xRot = -1.55F * lift;
					fl.zRot = -0.36F * lift;
					fr.zRot = 0.36F * lift;
					hl.xRot = 0.42F * lift;
					hr.xRot = 0.42F * lift;
					t1.xRot = -1.15F;
				} else {
					float hold = 1.0F - (p - 0.50F) / 0.50F;
					rig.y += 1.15F * hold;
					spine.xRot = 0.24F * hold;
					jaw.xRot = 0.55F * hold;
					fl.xRot = -0.55F * hold;
					fr.xRot = -0.55F * hold;
					fl.zRot = -0.32F * hold;
					fr.zRot = 0.32F * hold;
					t1.xRot = -1.25F * hold - 0.56F * (1.0F - hold);
				}
			}
			case SWIPE_LEFT, SWIPE_RIGHT -> {
				boolean left = act == LaowuActionState.SWIPE_LEFT;
				float swing = Mth.sin(p * Mth.PI);
				float dir = left ? 1.0F : -1.0F;
				ModelPart paw = left ? fl : fr;
				paw.xRot = -1.45F * swing;
				paw.zRot = -dir * 0.45F * swing;
				jaw.xRot = 0.40F * swing;
			}
			case FLEE -> {
				float stride = Mth.sin(state.ageInTicks * 2.3F);
				rig.y += 0.25F;
				fl.xRot = 0.45F * stride;
				fr.xRot = -0.45F * stride;
				hl.xRot = -0.45F * stride;
				hr.xRot = 0.45F * stride;
				t1.xRot = 0.48F; // tiny tucked tail
			}
			case NEST_REST -> {
				// Cozy compact curled-up kitten furball: fits cleanly inside its own 6x6px nest quadrant
				// so up to 4 kittens share ONE Cat Nest with real visible separation and ZERO overlap/clipping!
				float breath = Mth.sin(state.ageInTicks * 0.14F + data.entityIdSalt()) * 0.06F;
				rig.xScale = 0.74F;
				rig.yScale = 0.74F;
				rig.zScale = 0.68F;
				rig.y = 22.45F + breath;
				rig.z = 0.15F;
				neck.y = -0.35F;
				neck.z = -2.45F;
				neck.yRot = -0.68F; // curled snugly sideways like a tiny sleeping croissant!
				head.xRot = 0.24F;
				head.yRot = -0.18F;
				head.zRot = ((data.entityIdSalt() & 1) == 0 ? 1.0F : -1.0F) * 0.16F;
				fl.yScale = 0.35F; fr.yScale = 0.35F;
				hl.yScale = 0.35F; hr.yScale = 0.35F;
				fl.xRot = 1.25F; fr.xRot = 1.25F;
				hl.xRot = -1.25F; hr.xRot = -1.25F;
				// Tail wraps tightly forward along left flank inside the kitten's own quadrant
				t1.xRot = 0.06F;
				t1.yRot = 2.28F + Mth.sin(state.ageInTicks * 0.09F) * 0.05F;
			}
			case CARRIED -> {
				float kick = Mth.sin(state.ageInTicks * 1.7F);
				spine.xRot = 0.15F;
				fl.xRot = 0.28F + 0.28F * kick;
				fr.xRot = 0.28F - 0.28F * kick;
				hl.xRot = 0.32F - 0.28F * kick;
				hr.xRot = 0.32F + 0.28F * kick;
				jaw.xRot = data.wildFeral() ? 0.35F : 0.0F;
				t1.xRot = 0.20F;
				t1.yRot = Mth.sin(state.ageInTicks * 1.2F) * 0.45F;
			}
			case CHASE_SPRINT -> {
				float bound = Mth.sin(state.ageInTicks * 2.5F);
				rig.y += 0.55F - Math.abs(bound) * 0.25F;
				spine.xRot = 0.10F + 0.06F * bound;
				fl.xRot = 0.40F * bound;
				fr.xRot = 0.36F * Mth.sin(state.ageInTicks * 2.5F - 0.4F);
				hl.xRot = -0.42F * bound;
				hr.xRot = -0.36F * Mth.sin(state.ageInTicks * 2.5F - 0.4F);
				t1.xRot = -0.05F;
				t1.yRot = Mth.sin(state.ageInTicks * 1.2F) * 0.30F;
			}
			case VICTORY_GROOM -> {
				float env = LaowuRenderData.envelope(p, 0.12F, 0.85F);
				float lick = 0.5F + 0.5F * Mth.sin(state.ageInTicks * 1.0F);
				head.xRot = (0.18F + 0.12F * lick) * env;
				head.zRot = -0.18F * env;
				fr.xRot = (-0.75F - 0.18F * lick) * env;
				t1.xRot = -1.10F * env - 0.56F * (1.0F - env);
				t1.yRot = Mth.sin(state.ageInTicks * 0.40F) * 0.36F * env;
			}
			default -> {
			}
		}
	}

	private static void applyEars(
		FelineRenderState state, LaowuRenderData data, LaowuActionState act, ModelPart earL, ModelPart earR
	) {
		if (act == LaowuActionState.CONFUSED) {
			float wobble = Mth.sin(state.ageInTicks * 0.18F) * 0.15F;
			earL.zRot = 0.12F + wobble;
			earL.xRot = 0.10F;
			earL.yRot = 0.0F;
			earR.zRot = 0.58F - wobble;
			earR.xRot = -0.15F;
			earR.yRot = -0.12F;
			return;
		}
		float flat = data.earFlatten();
		earL.zRot = -1.18F * flat;
		earL.xRot = -0.35F * flat;
		earL.yRot = 0.28F * flat;
		earR.zRot = 1.18F * flat;
		earR.xRot = -0.35F * flat;
		earR.yRot = -0.28F * flat;
	}
}
