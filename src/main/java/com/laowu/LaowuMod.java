package com.laowu;

import com.laowu.expedition.ConvertTableCompat;
import com.laowu.network.LaowuNetworking;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LaowuMod implements ModInitializer {
	public static final String MOD_ID = "laowu";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		LaowuSounds.init();
		LaowuBlocksAndItems.init();
		LaowuNetworking.registerPayloadsAndServerReceivers();
		LaowuCommands.register();

		LOGGER.info("Laowu Cat Mod initialized (Farmer's Delight compat: {}, ConvertTable compat: {})",
			ConvertTableCompat.isFarmersDelightLoaded(),
			ConvertTableCompat.isConvertTableLoaded());
	}
}
