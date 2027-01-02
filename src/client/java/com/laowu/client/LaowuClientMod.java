package com.laowu.client;

import com.laowu.LaowuBlocksAndItems;
import com.laowu.LaowuMod;
import com.laowu.board.DispatchBoardBlockEntity;
import com.laowu.board.DispatchBoardMenu;
import com.laowu.cat.LaowuCarryHandler;
import com.laowu.client.gui.CatNestScreen;
import com.laowu.client.gui.DispatchBoardScreen;
import com.laowu.client.render.CatExpeditionPackLayer;
import com.laowu.client.render.CatExpeditionPackModel;
import com.laowu.client.render.DispatchBoardRenderer;
import com.laowu.client.render.PlayerCarryRenderData;
import com.laowu.nest.CatNestMenu;
import com.laowu.network.LaowuNetworking;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.CatRenderer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.phys.HitResult;

public final class LaowuClientMod implements ClientModInitializer {
	private static boolean wasUseKeyDown = false;
	private static int carryThrowDebounceTicks = 0;
	@Override
	public void onInitializeClient() {
		// Register custom 3D cat expedition backpack model layer & attach render layer to vanilla CatRenderer
		ModelLayerRegistry.registerModelLayer(
			CatExpeditionPackModel.LAYER_LOCATION,
			CatExpeditionPackModel::createBodyLayer
		);
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((entityType, renderer, registrationHelper, context) -> {
			if (entityType == EntityTypes.CAT && renderer instanceof CatRenderer catRenderer) {
				registrationHelper.register(new CatExpeditionPackLayer(catRenderer, context.getModelSet()));
			}
		});

		// Register BlockEntityRenderer for Unified Dispatch Board (sign/map-style live world-space readout)
		Registry.register(
			BuiltInClientRegistries.BLOCK_ENTITY_RENDERER,
			ResourceKey.create(ClientRegistries.BLOCK_ENTITY_RENDERER, BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(LaowuBlocksAndItems.DISPATCH_BOARD_BE)),
			(BlockEntityRendererProvider<DispatchBoardBlockEntity, DispatchBoardRenderer.BoardRenderState>) DispatchBoardRenderer::new
		);

		// Register GUI Screens into Minecraft 26.4.1's BuiltInClientRegistries.MENU_SCREEN
		Registry.register(
			BuiltInClientRegistries.MENU_SCREEN,
			ResourceKey.create(ClientRegistries.MENU_SCREEN, BuiltInRegistries.MENU.getKey(LaowuBlocksAndItems.CAT_NEST_MENU)),
			(MenuScreens.ScreenConstructor<CatNestMenu, CatNestScreen>) CatNestScreen::new
		);
		Registry.register(
			BuiltInClientRegistries.MENU_SCREEN,
			ResourceKey.create(ClientRegistries.MENU_SCREEN, BuiltInRegistries.MENU.getKey(LaowuBlocksAndItems.DISPATCH_BOARD_MENU)),
			(MenuScreens.ScreenConstructor<DispatchBoardMenu, DispatchBoardScreen>) DispatchBoardScreen::new
		);

		// Receive live Cat Nest & Unified Dispatch Board sync updates from server
		ClientPlayNetworking.registerGlobalReceiver(LaowuNetworking.NestSyncPayload.TYPE, (payload, context) -> {
			context.client().execute(() -> {
				if (context.client().player != null && context.client().player.containerMenu instanceof CatNestMenu menu) {
					menu.applySyncData(payload.data());
				}
			});
		});
		ClientPlayNetworking.registerGlobalReceiver(LaowuNetworking.BoardSyncPayload.TYPE, (payload, context) -> {
			context.client().execute(() -> {
				if (context.client().player != null && context.client().player.containerMenu instanceof DispatchBoardMenu menu) {
					menu.applySyncData(payload.data());
				}
			});
		});
		ClientPlayNetworking.registerGlobalReceiver(LaowuNetworking.ThrowSwingPayload.TYPE, (payload, context) -> {
			context.client().execute(() -> PlayerCarryRenderData.triggerThrowSwing(payload.playerEntityId()));
		});
		ClientPlayNetworking.registerGlobalReceiver(LaowuNetworking.ClientConfigSyncPayload.TYPE, (payload, context) -> {
			context.client().execute(() -> LaowuClientConfigSync.applyServerSync(payload.showOwnerTagOnWorldBoard()));
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
			LaowuClientConfigSync.resetOnDisconnect());

		// Empty-hand right-click in open air while carrying a cat -> toss forward (or sneak to put down gently)!
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			PlayerCarryRenderData.tickThrowSwings();
			if (carryThrowDebounceTicks > 0) {
				carryThrowDebounceTicks--;
			}
			boolean useDown = mc.options.keyUse.isDown();
			boolean freshPress = useDown && !wasUseKeyDown;
			wasUseKeyDown = useDown;

			if (!freshPress || carryThrowDebounceTicks > 0 || mc.player == null || !mc.mouseHandler.isMouseGrabbed()) {
				return;
			}
			if (LaowuCarryHandler.getCarriedCat(mc.player) == null) {
				return;
			}
			if (!mc.player.getMainHandItem().isEmpty()) {
				return;
			}
			if (mc.hitResult == null || mc.hitResult.getType() == HitResult.Type.MISS) {
				if (ClientPlayNetworking.canSend(LaowuNetworking.ThrowCarriedCatPayload.TYPE)) {
					ClientPlayNetworking.send(new LaowuNetworking.ThrowCarriedCatPayload(mc.player.isShiftKeyDown(), -1));
					carryThrowDebounceTicks = 6;
				}
			}
		});

		LaowuMod.LOGGER.info("Laowu Cat Mod client initialized");
	}
}
