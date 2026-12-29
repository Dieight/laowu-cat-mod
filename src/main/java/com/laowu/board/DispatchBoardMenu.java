package com.laowu.board;

import com.laowu.LaowuBlocksAndItems;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Pure control-panel container menu for the Unified Dispatch Board.
 */
public final class DispatchBoardMenu extends AbstractContainerMenu {
	@Nullable
	private final DispatchBoardBlockEntity board;
	private DispatchBoardSyncData syncData;

	// Client constructor
	public DispatchBoardMenu(int syncId, Inventory playerInv, DispatchBoardSyncData openData) {
		this(syncId, playerInv, null, openData);
	}

	// Server constructor
	public DispatchBoardMenu(
		int syncId, Inventory playerInv, @Nullable DispatchBoardBlockEntity board, DispatchBoardSyncData openData
	) {
		super(LaowuBlocksAndItems.DISPATCH_BOARD_MENU, syncId);
		this.board = board;
		this.syncData = openData;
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
