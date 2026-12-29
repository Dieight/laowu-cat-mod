package com.laowu.client.mixin;

import com.laowu.cat.LaowuCatAccess;
import com.laowu.client.render.LaowuRenderData;
import net.minecraft.client.renderer.entity.CatRenderer;
import net.minecraft.client.renderer.entity.state.CatRenderState;
import net.minecraft.world.entity.animal.feline.Cat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CatRenderer.class)
public abstract class CatRendererMixin {
	@Inject(
		method = "extractRenderState(Lnet/minecraft/world/entity/animal/feline/Cat;Lnet/minecraft/client/renderer/entity/state/CatRenderState;F)V",
		at = @At("TAIL")
	)
	private void laowu$extractRenderState(Cat cat, CatRenderState state, float partialTick, CallbackInfo ci) {
		if (cat instanceof LaowuCatAccess access) {
			state.setData(LaowuRenderData.KEY, new LaowuRenderData(
				access.laowu$getLaowuValue(),
				access.laowu$getActionState(),
				access.laowu$getActionTicks(),
				access.laowu$getActionDuration(),
				access.laowu$isWearingPack(),
				access.laowu$isCarried(),
				!cat.isTame(),
				cat.getId(),
				partialTick
			));
		}
	}
}
