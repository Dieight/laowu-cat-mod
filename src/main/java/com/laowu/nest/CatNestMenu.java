package com.laowu.nest;

import com.laowu.LaowuBlocksAndItems;
import com.laowu.expedition.FoodBonusRegistry;
import com.laowu.network.LaowuNetworking;
import java.util.Objects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Container menu for the Laowu Cat Nest Expedition terminal.
 * Slot layout aligns pixel-for-pixel with {@code assets/laowu/textures/gui/cat_nest.png} (248x216).
 */
public final class CatNestMenu extends AbstractContainerMenu {
	private final Player viewer;
	private final Container container;
	private final ContainerData syncNumbers;
	private CatNestSyncData syncData;
	private CatNestSyncData lastBroadcastSyncData;
	private int candidateRefreshTicker;
	private boolean lastHadValidFood;

	// Client constructor (invoked via ExtendedMenuType)
	public CatNestMenu(int syncId, Inventory playerInv, CatNestSyncData openData) {
		this(syncId, playerInv, new SimpleContainer(CatNestBlockEntity.TOTAL_SLOTS), openData);
	}

	// Server constructor
	public CatNestMenu(int syncId, Inventory playerInv, Container container, CatNestSyncData openData) {
		super(LaowuBlocksAndItems.CAT_NEST_MENU, syncId);
		checkContainerSize(container, CatNestBlockEntity.TOTAL_SLOTS);
		this.viewer = playerInv.player;
		this.container = container;
		this.syncData = openData;
		this.lastBroadcastSyncData = openData;

		if (container instanceof CatNestBlockEntity nest) {
			this.syncNumbers = new ContainerData() {
				@Override
				public int get(int index) {
					return switch (index) {
						case 0 -> nest.isExpeditionActive() ? 1 : 0;
						case 1 -> nest.isAwaitingDeparture() ? 1 : 0;
						case 2 -> nest.getSelectedTerrainId();
						case 3 -> nest.getRemainingTicks();
						case 4 -> nest.getTotalTicks();
						case 5 -> nest.getPendingLootCount();
						default -> 0;
					};
				}

				@Override
				public void set(int index, int value) {
				}

				@Override
				public int getCount() {
					return 6;
				}
			};
		} else {
			this.syncNumbers = new SimpleContainerData(6);
			this.syncNumbers.set(0, openData.expeditionActive() ? 1 : 0);
			this.syncNumbers.set(1, openData.awaitingDeparture() ? 1 : 0);
			this.syncNumbers.set(2, openData.selectedTerrainId());
			this.syncNumbers.set(3, openData.remainingTicks());
			this.syncNumbers.set(4, openData.totalTicks());
			this.syncNumbers.set(5, openData.pendingLootCount());
		}
		this.addDataSlots(this.syncNumbers);

		// Slot 0: Food rations slot (accepts vanilla & Farmer's Delight foods)
		this.addSlot(new Slot(container, CatNestBlockEntity.SLOT_FOOD, 153, 37, Slot.Section.INPUT) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return FoodBonusRegistry.isAcceptedExpeditionFood(stack);
			}
		});

		// Slot 1: Non-consumed keepsake / ConvertTable catalyst sample slot
		this.addSlot(new Slot(container, CatNestBlockEntity.SLOT_KEEPSAKE, 177, 37, Slot.Section.SECOND_INPUT) {
			@Override
			public int getMaxStackSize() {
				return 1;
			}
		});

		// Slots 2..10: 3x3 Loot output grid (take-only)
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 3; col++) {
				int idx = CatNestBlockEntity.LOOT_START + row * 3 + col;
				this.addSlot(new Slot(container, idx, 153 + col * 18, 63 + row * 18, Slot.Section.RESULT) {
					@Override
					public boolean mayPlace(ItemStack stack) {
						return false;
					}
				});
			}
		}

		// Player inventory (27 slots)
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 9; col++) {
				this.addSlot(new Slot(playerInv, col + row * 9 + 9, 44 + col * 18, 133 + row * 18, Slot.Section.INVENTORY));
			}
		}

		// Player hotbar (9 slots)
		for (int col = 0; col < 9; col++) {
			this.addSlot(new Slot(playerInv, col, 44 + col * 18, 191, Slot.Section.HOTBAR));
		}
	}

	public CatNestSyncData syncData() {
		return syncData;
	}

	public void applySyncData(CatNestSyncData updated) {
		this.syncData = updated;
		this.syncNumbers.set(0, updated.expeditionActive() ? 1 : 0);
		this.syncNumbers.set(1, updated.awaitingDeparture() ? 1 : 0);
		this.syncNumbers.set(2, updated.selectedTerrainId());
		this.syncNumbers.set(3, updated.remainingTicks());
		this.syncNumbers.set(4, updated.totalTicks());
		this.syncNumbers.set(5, updated.pendingLootCount());
	}

	public boolean isExpeditionActive() {
		return this.syncNumbers.get(0) != 0;
	}

	public boolean isAwaitingDeparture() {
		return this.syncNumbers.get(1) != 0;
	}

	public int getSelectedTerrainId() {
		return this.syncNumbers.get(2);
	}

	public int getRemainingTicks() {
		return this.syncNumbers.get(3);
	}

	public int getTotalTicks() {
		return Math.max(this.syncNumbers.get(4), this.syncData.totalTicks());
	}

	public int getPendingLootCount() {
		return this.syncNumbers.get(5);
	}

	public ItemStack getFoodStack() {
		return this.slots.get(CatNestBlockEntity.SLOT_FOOD).getItem();
	}

	public ItemStack getKeepsakeStack() {
		return this.slots.get(CatNestBlockEntity.SLOT_KEEPSAKE).getItem();
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		Slot slot = this.slots.get(index);
		if (!slot.hasItem()) {
			return ItemStack.EMPTY;
		}
		ItemStack original = slot.getItem();
		ItemStack copy = original.copy();

		if (index < CatNestBlockEntity.TOTAL_SLOTS) {
			if (!this.moveItemStackTo(original, CatNestBlockEntity.TOTAL_SLOTS, this.slots.size(), true)) {
				return ItemStack.EMPTY;
			}
		} else {
			if (FoodBonusRegistry.isAcceptedExpeditionFood(original)) {
				if (!this.moveItemStackTo(original, CatNestBlockEntity.SLOT_FOOD, CatNestBlockEntity.SLOT_FOOD + 1, false)) {
					return ItemStack.EMPTY;
				}
			} else if (!this.moveItemStackTo(original, CatNestBlockEntity.SLOT_KEEPSAKE, CatNestBlockEntity.SLOT_KEEPSAKE + 1, false)) {
				return ItemStack.EMPTY;
			}
		}

		if (original.isEmpty()) {
			slot.setByPlayer(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}
		return copy;
	}

	@Override
	public void broadcastChanges() {
		super.broadcastChanges();
		if (this.viewer instanceof ServerPlayer sp && this.container instanceof CatNestBlockEntity nest) {
			boolean hasValidFoodNow = nest.hasValidFood();
			if (hasValidFoodNow != this.lastHadValidFood || ++this.candidateRefreshTicker >= 5) {
				this.lastHadValidFood = hasValidFoodNow;
				this.candidateRefreshTicker = 0;
				nest.refreshCandidateCat(sp);
			}
			CatNestSyncData current = nest.createSyncData(sp);
			if (this.lastBroadcastSyncData == null
				|| current.hasCandidateCat() != this.lastBroadcastSyncData.hasCandidateCat()
				|| current.hasBoundAdult() != this.lastBroadcastSyncData.hasBoundAdult()
				|| current.boundKittenCount() != this.lastBroadcastSyncData.boundKittenCount()
				|| current.ownedByOtherPlayer() != this.lastBroadcastSyncData.ownedByOtherPlayer()
				|| current.duelWins() != this.lastBroadcastSyncData.duelWins()
				|| current.duelLosses() != this.lastBroadcastSyncData.duelLosses()
				|| current.clusterSize() != this.lastBroadcastSyncData.clusterSize()
				|| !Objects.equals(current.targetCatUuid(), this.lastBroadcastSyncData.targetCatUuid())
				|| !Objects.equals(current.catName(), this.lastBroadcastSyncData.catName())
				|| !Objects.equals(current.temperamentKey(), this.lastBroadcastSyncData.temperamentKey())
				|| !Objects.equals(current.lastDiarySummary(), this.lastBroadcastSyncData.lastDiarySummary())) {
				this.lastBroadcastSyncData = current;
				this.syncData = current;
				LaowuNetworking.syncNestToPlayer(sp, current);
			}
		}
	}

	@Override
	public boolean stillValid(Player player) {
		return this.container.stillValid(player);
	}
}
