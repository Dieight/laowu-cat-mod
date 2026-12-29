package com.laowu.client.render;

import com.laowu.LaowuMod;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.CatRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * 3D voxel travel furoshiki bundle + leather strap + tiny travel stick + dried fish charm
 * worn on the cat's back during expedition departure and return.
 */
public final class CatExpeditionPackModel extends Model<CatRenderState> {
	public static final ModelLayerLocation LAYER_LOCATION =
		new ModelLayerLocation(Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, "cat_expedition_pack"), "main");
	public static final Identifier TEXTURE =
		Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, "textures/entity/cat_expedition_pack.png");

	private final ModelPart packRoot;
	private final ModelPart fishCharm;

	public CatExpeditionPackModel(ModelPart root) {
		super(root, RenderTypes::entityCutout);
		this.packRoot = root.getChild("pack_root");
		this.fishCharm = this.packRoot.getChild("fish_charm");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Positioned snug onto the middle of an adult vanilla cat's horizontal torso
		PartDefinition packRoot = root.addOrReplaceChild("pack_root",
			CubeListBuilder.create()
				// Leather chest/belly girth strap wrapping around the cat's torso
				.texOffs(0, 16)
				.addBox(-2.4F, 0.0F, -2.5F, 4.8F, 5.4F, 2.0F)
				// Main blue-white cloth furoshiki bundle perched on the back
				.texOffs(0, 0)
				.addBox(-2.8F, -3.4F, -3.2F, 5.6F, 3.8F, 5.2F)
				// Top red cloth tie knot
				.texOffs(0, 24)
				.addBox(-1.2F, -4.4F, -1.6F, 2.4F, 1.2F, 2.0F)
				// Little wooden travel stick tucked diagonally across the top
				.texOffs(12, 24)
				.addBox(-4.0F, -3.8F, -0.8F, 8.0F, 0.9F, 0.9F),
			PartPose.offset(0.0F, 14.5F, 0.5F));

		// Cute dangling dried fish charm swinging at the side of the pack
		packRoot.addOrReplaceChild("fish_charm",
			CubeListBuilder.create()
				.texOffs(24, 0)
				.addBox(-0.5F, 0.0F, -0.8F, 1.0F, 2.8F, 1.6F),
			PartPose.offset(3.1F, -2.2F, -0.4F));

		return LayerDefinition.create(mesh, 32, 32);
	}

	@Override
	public void setupAnim(CatRenderState state) {
		super.setupAnim(state);
		float bob = Mth.sin(state.ageInTicks * 0.45F) * 0.20F;
		float sway = Mth.cos(state.walkAnimationPos * 0.7F) * state.walkAnimationSpeed * 0.14F;
		this.packRoot.y = (state.isSitting ? 16.0F : 15.0F) + bob;
		this.packRoot.xRot = state.isSitting ? -0.35F : 0.0F;
		this.packRoot.zRot = sway;
		this.fishCharm.zRot = -0.18F + Mth.sin(state.ageInTicks * 0.35F) * 0.22F - sway * 1.4F;
	}
}
