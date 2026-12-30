package com.laowu.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

/**
 * Render state attachment indicating whether a rendered player/avatar is currently cradling a cat
 * in both arms so both the player's arms/sleeves and equipped chestplate armor sleeves lift in unison.
 */
public record PlayerCarryRenderData(
	boolean carryingCat,
	boolean carryingBaby,
	boolean wildStruggling
) {
	public static final RenderStateDataKey<PlayerCarryRenderData> KEY =
		RenderStateDataKey.create(() -> "laowu:player_carry_data");

	public static final PlayerCarryRenderData NONE = new PlayerCarryRenderData(false, false, false);
}
