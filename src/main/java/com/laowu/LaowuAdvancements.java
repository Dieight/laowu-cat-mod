package com.laowu;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * Grants Laowu tutorial advancements in vanilla Minecraft's Advancements tab ("L").
 */
public final class LaowuAdvancements {
	private LaowuAdvancements() {
	}

	public static void grant(@Nullable ServerPlayer player, String path) {
		if (player == null || player.level().getServer() == null) {
			return;
		}
		Identifier id = Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, path);
		AdvancementHolder holder = player.level().getServer().getAdvancements().get(id);
		if (holder != null) {
			player.getAdvancements().award(holder, "done");
		}
	}
}
