package com.laowu.board;

import com.laowu.LaowuBlocksAndItems;
import com.laowu.network.LaowuNetworking;
import java.util.Objects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Pure control-panel container menu for the Unified Dispatch Board.
 */
public final class DispatchBoardMenu extends AbstractContainerMenu {
	private final Player viewer;
	@Nullable
	private final DispatchBoardBlockEntity board;
	private DispatchBoardSyncData syncData;
	private DispatchBoardSyncData lastBroadcastSyncData;
	private int syncTicker;

	// Client constructor
	public DispatchBoardMenu(int syncId, Inventory playerInv, DispatchBoardSyncData openData) {
		this(syncId, playerInv, null, openData);
	}

	// Server constructor
	public DispatchBoardMenu(
		int syncId, Inventory playerInv, @Nullable DispatchBoardBlockEntity board, DispatchBoardSyncData openData
	) {
		super(LaowuBlocksAndItems.DISPATCH_BOARD_MENU, syncId);
		this.viewer = playerInv.player;
		this.board = board;
		this.syncData = openData;
		this.lastBroadcastSyncData = openData;
	}

	@Override
	public void broadcastChanges() {
		super.broadcastChanges();
		if (this.viewer instanceof ServerPlayer sp && this.board != null
			&& this.board.getLevel() instanceof ServerLevel serverLevel) {
			if (++this.syncTicker >= 5) {
				this.syncTicker = 0;
				DispatchBoardSyncData current = this.board.createSyncDataForPlayer(serverLevel, sp);
				if (!Objects.equals(current, this.lastBroadcastSyncData)) {
					this.lastBroadcastSyncData = current;
					this.syncData = current;
					LaowuNetworking.syncBoardToPlayer(sp, current);
				}
			}
		}
	}

	public DispatchBoardSyncData syncData() {
		return syncData;
	}

	public void applySyncData(DispatchBoardSyncData updated) {
		this.syncData = updated;
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		return ItemStack.EMPTY;
	}

	@Override
	public boolean stillValid(Player player) {
		if (this.board == null) {
			return true;
		}
		if (this.board.getLevel() == null || this.board.getLevel().getBlockEntity(this.board.getBlockPos()) != this.board) {
			return false;
		}
		return player.distanceToSqr(
			this.board.getBlockPos().getX() + 0.5,
			this.board.getBlockPos().getY() + 0.5,
			this.board.getBlockPos().getZ() + 0.5
		) <= 100.0;
	}
}
