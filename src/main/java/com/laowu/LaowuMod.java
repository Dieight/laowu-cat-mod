package com.laowu;

import com.laowu.cat.LaowuCarryHandler;
import com.laowu.config.LaowuConfig;
import com.laowu.expedition.ConvertTableCompat;
import com.laowu.expedition.ExpeditionDataManager;
import com.laowu.network.LaowuNetworking;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.server.packs.PackType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LaowuMod implements ModInitializer {
	public static final String MOD_ID = "laowu";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		LaowuConfig.loadOrCreate();
		LaowuSounds.init();
		LaowuBlocksAndItems.init();
		LaowuCarryHandler.registerCallbacks();
		LaowuNetworking.registerPayloadsAndServerReceivers();
		LaowuCommands.register();
		ResourceLoader.get(PackType.SERVER_DATA)
			.registerReloadListener(ExpeditionDataManager.RELOAD_ID, new ExpeditionDataManager());

		LOGGER.info("Laowu Cat Mod initialized (Farmer's Delight compat: {}, ConvertTable compat: {})",
			ConvertTableCompat.isFarmersDelightLoaded(),
			ConvertTableCompat.isConvertTableLoaded());
	}
}
