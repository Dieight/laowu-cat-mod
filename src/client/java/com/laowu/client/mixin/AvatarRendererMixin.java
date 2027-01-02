package com.laowu.client.mixin;

import com.laowu.cat.LaowuCarryHandler;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.client.render.PlayerCarryRenderData;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Attaches {@link PlayerCarryRenderData} onto {@link AvatarRenderState} whenever a player is cradling a cat,
 * driving both third-person player arms/sleeves and chestplate armor arms cleanly.
 */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
	@Inject(
		method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
		at = @At("TAIL")
	)
	private void laowu$extractCarryState(Avatar entity, AvatarRenderState state, float partialTick, CallbackInfo ci) {
		if (entity instanceof Player player) {
			float throwProgress = PlayerCarryRenderData.throwSwingProgressFor(player.getId(), partialTick);
			Cat carried = LaowuCarryHandler.getCarriedCat(player);
			if (carried != null) {
				boolean wildStruggle = !carried.isTame() || ((LaowuCatAccess) carried).laowu$getLaowuValue() >= 55;
				state.setData(PlayerCarryRenderData.KEY, new PlayerCarryRenderData(true, carried.isBaby(), wildStruggle, 0.0F));
				return;
			}
			if (throwProgress > 0.0F) {
				state.setData(PlayerCarryRenderData.KEY, new PlayerCarryRenderData(false, false, false, throwProgress));
				return;
			}
		}
		state.setData(PlayerCarryRenderData.KEY, PlayerCarryRenderData.NONE);
	}
}
