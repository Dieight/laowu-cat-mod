package com.laowu.client;

import com.laowu.config.LaowuConfig;

/**
 * Client-side mirror of server-authoritative render settings received via
 * {@link com.laowu.network.LaowuNetworking.ClientConfigSyncPayload}.
 * While connected to a server (integrated or dedicated), the server's synced switch strictly
 * overrides local client config; on disconnect it cleanly clears back to local defaults.
 */
public final class LaowuClientConfigSync {
	private static volatile boolean hasServerSync = false;
	private static volatile boolean syncedShowOwnerTagOnWorldBoard = true;
	private static volatile int receivedSyncCount = 0;

	private LaowuClientConfigSync() {
	}

	public static void applyServerSync(boolean showOwnerTagOnWorldBoard) {
		syncedShowOwnerTagOnWorldBoard = showOwnerTagOnWorldBoard;
		hasServerSync = true;
		receivedSyncCount++;
	}

	public static void resetOnDisconnect() {
		hasServerSync = false;
		syncedShowOwnerTagOnWorldBoard = LaowuConfig.Values.DEFAULTS.showOwnerTagOnWorldBoard();
	}

	public static boolean hasServerSync() {
		return hasServerSync;
	}

	public static int receivedSyncCount() {
		return receivedSyncCount;
	}

	public static boolean effectiveShowOwnerTagOnWorldBoard() {
		return hasServerSync
			? syncedShowOwnerTagOnWorldBoard
			: LaowuConfig.get().showOwnerTagOnWorldBoard();
	}
}
