package com.laowu.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.animal.feline.AbstractFelineModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.CatRenderState;

/**
 * Renders the 3D expedition pack on cats that are departing for or returning from a Laowu expedition.
 */
public final class CatExpeditionPackLayer extends RenderLayer<CatRenderState, AbstractFelineModel<CatRenderState>> {
	private final CatExpeditionPackModel packModel;

	public CatExpeditionPackLayer(
		RenderLayerParent<CatRenderState, AbstractFelineModel<CatRenderState>> parent,
		EntityModelSet modelSet
	) {
		super(parent);
		this.packModel = new CatExpeditionPackModel(modelSet.bakeLayer(CatExpeditionPackModel.LAYER_LOCATION));
	}

	@Override
	public void submit(
		PoseStack poseStack,
		SubmitNodeCollector collector,
		int packedLight,
		CatRenderState state,
		float yRot,
		float xRot
	) {
		LaowuRenderData data = state.getDataOrDefault(LaowuRenderData.KEY, LaowuRenderData.DEFAULT);
		if (!data.wearingPack() || state.isBaby || state.isInvisible) {
			return;
		}
		coloredCutoutModelCopyLayerRender(
			this.packModel,
			CatExpeditionPackModel.TEXTURE,
			poseStack,
			collector,
			packedLight,
			state,
			-1,
			2
		);
	}
}
