package com.laowu.nest;

import com.laowu.expedition.ExpeditionTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * Snapshot synced to the client when opening or refreshing the Cat Nest Expedition GUI.
 * Note: deliberately exposes only the playful temperament tier key — never the raw hidden Laowu number!
 */
public record CatNestSyncData(
	BlockPos pos,
	boolean expeditionActive,
	boolean awaitingDeparture,
	int selectedTerrainId,
	int remainingTicks,
	int totalTicks,
	int pendingLootCount,
	boolean hasCandidateCat,
	String catName,
	String temperamentKey,
	String lastDiarySummary,
	boolean convertTableLoaded,
	boolean farmersDelightLoaded,
	boolean hasBoundAdult,
	int boundKittenCount,
	String targetCatUuid,
	boolean ownedByOtherPlayer
) {
	public static final StreamCodec<RegistryFriendlyByteBuf, CatNestSyncData> STREAM_CODEC = new StreamCodec<>() {
		@Override
		public CatNestSyncData decode(RegistryFriendlyByteBuf buf) {
			return new CatNestSyncData(
				buf.readBlockPos(),
				buf.readBoolean(),
				buf.readBoolean(),
				buf.readVarInt(),
				buf.readVarInt(),
				buf.readVarInt(),
				buf.readVarInt(),
				buf.readBoolean(),
				buf.readUtf(64),
				buf.readUtf(64),
				buf.readUtf(256),
				buf.readBoolean(),
				buf.readBoolean(),
				buf.readBoolean(),
				buf.readVarInt(),
				buf.readUtf(40),
				buf.readBoolean()
			);
		}

		@Override
		public void encode(RegistryFriendlyByteBuf buf, CatNestSyncData data) {
			buf.writeBlockPos(data.pos);
			buf.writeBoolean(data.expeditionActive);
			buf.writeBoolean(data.awaitingDeparture);
			buf.writeVarInt(data.selectedTerrainId);
			buf.writeVarInt(data.remainingTicks);
			buf.writeVarInt(data.totalTicks);
			buf.writeVarInt(data.pendingLootCount);
			buf.writeBoolean(data.hasCandidateCat);
			buf.writeUtf(data.catName, 64);
			buf.writeUtf(data.temperamentKey, 64);
			buf.writeUtf(data.lastDiarySummary, 256);
			buf.writeBoolean(data.convertTableLoaded);
			buf.writeBoolean(data.farmersDelightLoaded);
			buf.writeBoolean(data.hasBoundAdult);
			buf.writeVarInt(data.boundKittenCount);
			buf.writeUtf(data.targetCatUuid, 40);
			buf.writeBoolean(data.ownedByOtherPlayer);
		}
	};

	public ExpeditionTerrain terrain() {
		return ExpeditionTerrain.byId(selectedTerrainId);
	}

	public float progress() {
		if (!expeditionActive || totalTicks <= 0) {
			return 0.0F;
		}
		return Math.max(0.0F, Math.min(1.0F, 1.0F - (remainingTicks / (float) totalTicks)));
	}
}
