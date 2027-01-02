package com.laowu.board;

import com.laowu.expedition.ExpeditionTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Compact live status snapshot of a single Cat Nest bound to a Unified Dispatch Board.
 * Used both for in-world sign/map-style board rendering and for the expandable management screen.
 */
public record BoardNestEntry(
	BlockPos nestPos,
	String catName,
	String temperamentKey,
	int statusCode,
	int terrainId,
	int remainingTicks,
	int totalTicks,
	int lootSlotCount,
	int pendingLootCount,
	int foodCount,
	boolean foodValid,
	float catHealth,
	float catMaxHealth,
	boolean boundCat,
	String lastDiarySummary,
	boolean dispatchable,
	int boundKittenCount,
	String targetCatUuid,
	boolean ownedByOtherPlayer,
	String ownerName,
	int duelWins,
	int duelLosses,
	int clusterSize
) {
	public static final int STATUS_IDLE = 0;
	public static final int STATUS_DEPARTING = 1;
	public static final int STATUS_AWAY = 2;
	public static final int STATUS_READY = 3;
	public static final int STATUS_RESTING = 4;
	public static final int STATUS_DUELING = 5;
	public static final int STATUS_UNLOADED = 6;
	public static final int STATUS_MISSING = 7;
	public static final int STATUS_EMPTY = 8;
	public static final int STATUS_KITTEN_NURSERY = 9;

	public static final StreamCodec<RegistryFriendlyByteBuf, BoardNestEntry> STREAM_CODEC = new StreamCodec<>() {
		@Override
		public BoardNestEntry decode(RegistryFriendlyByteBuf buf) {
			return new BoardNestEntry(
				buf.readBlockPos(),
				buf.readUtf(64),
				buf.readUtf(64),
				buf.readVarInt(),
				buf.readVarInt(),
				buf.readVarInt(),
				buf.readVarInt(),
				buf.readVarInt(),
				buf.readVarInt(),
				buf.readVarInt(),
				buf.readBoolean(),
				buf.readFloat(),
				buf.readFloat(),
				buf.readBoolean(),
				buf.readUtf(200),
				buf.readBoolean(),
				buf.readVarInt(),
				buf.readUtf(40),
				buf.readBoolean(),
				buf.readUtf(32),
				buf.readVarInt(),
				buf.readVarInt(),
				buf.readVarInt()
			);
		}

		@Override
		public void encode(RegistryFriendlyByteBuf buf, BoardNestEntry e) {
			buf.writeBlockPos(e.nestPos);
			buf.writeUtf(e.catName, 64);
			buf.writeUtf(e.temperamentKey, 64);
			buf.writeVarInt(e.statusCode);
			buf.writeVarInt(e.terrainId);
			buf.writeVarInt(e.remainingTicks);
			buf.writeVarInt(e.totalTicks);
			buf.writeVarInt(e.lootSlotCount);
			buf.writeVarInt(e.pendingLootCount);
			buf.writeVarInt(e.foodCount);
			buf.writeBoolean(e.foodValid);
			buf.writeFloat(e.catHealth);
			buf.writeFloat(e.catMaxHealth);
			buf.writeBoolean(e.boundCat);
			buf.writeUtf(e.lastDiarySummary, 200);
			buf.writeBoolean(e.dispatchable);
			buf.writeVarInt(e.boundKittenCount);
			buf.writeUtf(e.targetCatUuid, 40);
			buf.writeBoolean(e.ownedByOtherPlayer);
			buf.writeUtf(e.ownerName == null ? "" : e.ownerName, 32);
			buf.writeVarInt(e.duelWins);
			buf.writeVarInt(e.duelLosses);
			buf.writeVarInt(e.clusterSize);
		}
	};

	public ExpeditionTerrain terrain() {
		return ExpeditionTerrain.byId(terrainId);
	}

	public boolean isExpeditionBusy() {
		return statusCode == STATUS_AWAY || statusCode == STATUS_DEPARTING;
	}

	public int statusColorArgb() {
		return switch (statusCode) {
			case STATUS_IDLE -> 0xFF3E8E41;
			case STATUS_DEPARTING, STATUS_AWAY -> 0xFFD98218;
			case STATUS_READY -> 0xFF1F7FA8;
			case STATUS_RESTING -> 0xFF6B59C9;
			case STATUS_DUELING -> 0xFFC93030;
			case STATUS_KITTEN_NURSERY -> 0xFFB05CA3;
			case STATUS_EMPTY -> 0xFF8A8278;
			default -> 0xFF777068;
		};
	}

	public String shortTimerText() {
		int sec = Math.max(0, (remainingTicks + 19) / 20);
		return String.format("%d:%02d", sec / 60, sec % 60);
	}

	public void save(ValueOutput out) {
		out.putLong("Pos", nestPos.asLong());
		out.putString("Cat", catName);
		out.putString("Temp", temperamentKey);
		out.putInt("St", statusCode);
		out.putInt("Ter", terrainId);
		out.putInt("Rem", remainingTicks);
		out.putInt("Tot", totalTicks);
		out.putInt("Loot", lootSlotCount);
		out.putInt("Pend", pendingLootCount);
		out.putInt("Food", foodCount);
		out.putBoolean("FoodOk", foodValid);
		out.putFloat("Hp", catHealth);
		out.putFloat("MaxHp", catMaxHealth);
		out.putBoolean("Bound", boundCat);
		out.putString("Diary", lastDiarySummary);
		out.putBoolean("Disp", dispatchable);
		out.putInt("Kits", boundKittenCount);
		out.putString("CatId", targetCatUuid);
		out.putBoolean("OtherOwn", ownedByOtherPlayer);
		out.putString("OwnerName", ownerName == null ? "" : ownerName);
		out.putInt("Wins", duelWins);
		out.putInt("Losses", duelLosses);
		out.putInt("Cluster", clusterSize);
	}

	public static BoardNestEntry load(ValueInput in) {
		return new BoardNestEntry(
			BlockPos.of(in.getLongOr("Pos", 0L)),
			in.getStringOr("Cat", ""),
			in.getStringOr("Temp", ""),
			in.getIntOr("St", STATUS_UNLOADED),
			in.getIntOr("Ter", 0),
			in.getIntOr("Rem", 0),
			in.getIntOr("Tot", 0),
			in.getIntOr("Loot", 0),
			in.getIntOr("Pend", 0),
			in.getIntOr("Food", 0),
			in.getBooleanOr("FoodOk", false),
			in.getFloatOr("Hp", 0.0F),
			in.getFloatOr("MaxHp", 0.0F),
			in.getBooleanOr("Bound", false),
			in.getStringOr("Diary", ""),
			in.getBooleanOr("Disp", false),
			in.getIntOr("Kits", 0),
			in.getStringOr("CatId", ""),
			in.getBooleanOr("OtherOwn", false),
			in.getStringOr("OwnerName", ""),
			in.getIntOr("Wins", 0),
			in.getIntOr("Losses", 0),
			in.getIntOr("Cluster", 1)
		);
	}

	public static BoardNestEntry unloaded(BlockPos pos, boolean missing) {
		return new BoardNestEntry(
			pos, "", "", missing ? STATUS_MISSING : STATUS_UNLOADED,
			0, 0, 0, 0, 0, 0, false, 0.0F, 0.0F, false, "", false, 0, "", false, "", 0, 0, 1
		);
	}
}
