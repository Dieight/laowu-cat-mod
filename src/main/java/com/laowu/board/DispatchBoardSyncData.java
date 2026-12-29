package com.laowu.board;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * Full snapshot synced when opening or updating a Unified Dispatch Board management screen.
 */
public record DispatchBoardSyncData(
	BlockPos boardPos,
	List<BoardNestEntry> entries
) {
	public static final StreamCodec<RegistryFriendlyByteBuf, DispatchBoardSyncData> STREAM_CODEC = new StreamCodec<>() {
		@Override
		public DispatchBoardSyncData decode(RegistryFriendlyByteBuf buf) {
			BlockPos pos = buf.readBlockPos();
			int count = Math.min(32, Math.max(0, buf.readVarInt()));
			List<BoardNestEntry> list = new ArrayList<>(count);
			for (int i = 0; i < count; i++) {
				list.add(BoardNestEntry.STREAM_CODEC.decode(buf));
			}
			return new DispatchBoardSyncData(pos, List.copyOf(list));
		}

		@Override
		public void encode(RegistryFriendlyByteBuf buf, DispatchBoardSyncData data) {
			buf.writeBlockPos(data.boardPos);
			buf.writeVarInt(data.entries.size());
			for (BoardNestEntry entry : data.entries) {
				BoardNestEntry.STREAM_CODEC.encode(buf, entry);
			}
		}
	};
}
