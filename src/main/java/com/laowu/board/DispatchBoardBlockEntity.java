package com.laowu.board;

import com.laowu.LaowuBlocksAndItems;
import com.laowu.expedition.ExpeditionTerrain;
import com.laowu.nest.CatNestBlockEntity;
import com.laowu.network.LaowuNetworking;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.entity.animal.feline.Cat;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

/**
 * Block entity backing the Unified Laowu Dispatch Board.
 * Tracks up to {@link #MAX_LINKED_NESTS} Cat Nests, refreshes live summaries every second for the
 * in-world sign/map-style BlockEntityRenderer, and executes remote terrain/dispatch/recall actions.
 */
public final class DispatchBoardBlockEntity extends BlockEntity implements ExtendedMenuProvider<DispatchBoardSyncData> {
	public static final int MAX_LINKED_NESTS = 12;

	private final List<BlockPos> boundNests = new ArrayList<>();
	private final List<BoardNestEntry> cachedSummaries = new ArrayList<>();
	private boolean forceWorldSync;
	private int refreshTicker;

	public DispatchBoardBlockEntity(BlockPos pos, BlockState state) {
		super(LaowuBlocksAndItems.DISPATCH_BOARD_BE, pos, state);
	}

	public static void serverTick(Level level, BlockPos pos, BlockState state, DispatchBoardBlockEntity board) {
		if (!(level instanceof ServerLevel serverLevel)) {
			return;
		}
		if (++board.refreshTicker >= 20) {
			board.refreshTicker = 0;
			board.refreshAndSync(serverLevel);
		}
	}

	public boolean bindNest(BlockPos nestPos) {
		BlockPos immutable = nestPos.immutable();
		if (this.boundNests.contains(immutable) || this.boundNests.size() >= MAX_LINKED_NESTS) {
			return false;
		}
		this.boundNests.add(immutable);
		this.forceWorldSync = true;
		setChanged();
		return true;
	}

	public boolean unbindNest(BlockPos nestPos) {
		boolean removed = this.boundNests.remove(nestPos);
		if (removed) {
			// Do NOT mutate cachedSummaries here; let refreshAndSync diff against the last-synced
			// client snapshot and force a ClientboundBlockEntityDataPacket update for world renderers.
			this.forceWorldSync = true;
			setChanged();
		}
		return removed;
	}

	/** Scans a cubic radius around this board and binds all discovered Cat Nests (up to MAX_LINKED_NESTS). */
	public int scanAndBindNearbyNests(ServerLevel level, int radius) {
		int added = 0;
		BlockPos origin = this.worldPosition;
		int yRange = Math.min(12, radius);
		for (BlockPos pos : BlockPos.betweenClosed(
			origin.offset(-radius, -yRange, -radius),
			origin.offset(radius, yRange, radius)
		)) {
			if (this.boundNests.size() >= MAX_LINKED_NESTS) {
				break;
			}
			if (level.isLoaded(pos) && level.getBlockState(pos).is(LaowuBlocksAndItems.CAT_NEST)) {
				if (bindNest(pos)) {
					added++;
				}
			}
		}
		return added;
	}

	public void refreshAndSync(ServerLevel serverLevel) {
		List<BoardNestEntry> fresh = buildEntries(serverLevel, null);
		if (this.forceWorldSync || !fresh.equals(this.cachedSummaries)) {
			this.forceWorldSync = false;
			this.cachedSummaries.clear();
			this.cachedSummaries.addAll(fresh);
			setChanged();
			BlockState state = this.getBlockState();
			serverLevel.sendBlockUpdated(this.worldPosition, state, state, 3);
			// Push live updates to any players currently viewing this Dispatch Board GUI
			for (ServerPlayer viewer : serverLevel.players()) {
				if (viewer.containerMenu instanceof DispatchBoardMenu menu
					&& this.worldPosition.equals(menu.syncData().boardPos())) {
					LaowuNetworking.syncBoardToPlayer(viewer, createSyncDataForPlayer(serverLevel, viewer));
				}
			}
		}
	}

	/**
	 * Builds live board entries using ONE globally deduplicated 1-to-1 unbound cat match:
	 * - {@code viewerUuid == null}: shared in-world sign readout ({@link #cachedSummaries})
	 * - {@code viewerUuid != null}: per-player management GUI snapshot strictly matching the player's
	 *   own dispatchable cats (100% consistent with Cat Nest GUI and actual remote dispatch execution!)
	 */
	private List<BoardNestEntry> buildEntries(ServerLevel serverLevel, @Nullable UUID viewerUuid) {
		List<CatNestBlockEntity> loadedNests = new ArrayList<>(this.boundNests.size());
		for (BlockPos pos : this.boundNests) {
			if (serverLevel.isLoaded(pos) && serverLevel.getBlockEntity(pos) instanceof CatNestBlockEntity nest) {
				loadedNests.add(nest);
			}
		}
		Map<BlockPos, Cat> unboundMatches = CatNestBlockEntity.matchUnboundNestsToCats(serverLevel, loadedNests, viewerUuid);

		List<BoardNestEntry> fresh = new ArrayList<>(this.boundNests.size());
		for (BlockPos pos : this.boundNests) {
			if (!serverLevel.isLoaded(pos)) {
				fresh.add(BoardNestEntry.unloaded(pos, false));
			} else if (serverLevel.getBlockEntity(pos) instanceof CatNestBlockEntity nest) {
				fresh.add(nest.createBoardEntry(serverLevel, unboundMatches.get(pos), viewerUuid));
			} else {
				fresh.add(BoardNestEntry.unloaded(pos, true));
			}
		}
		return fresh;
	}

	public DispatchBoardSyncData createSyncDataForPlayer(ServerLevel serverLevel, ServerPlayer viewer) {
		return new DispatchBoardSyncData(this.worldPosition, List.copyOf(buildEntries(serverLevel, viewer.getUUID())));
	}

	public boolean remoteSelectTerrain(ServerPlayer player, BlockPos nestPos, int terrainId) {
		if (!this.boundNests.contains(nestPos) || !(this.level instanceof ServerLevel serverLevel)) {
			return false;
		}
		if (serverLevel.isLoaded(nestPos) && serverLevel.getBlockEntity(nestPos) instanceof CatNestBlockEntity nest) {
			if (nest.isOwnedByOtherPlayer(serverLevel, player.getUUID())) {
				return false;
			}
			nest.selectTerrain(terrainId);
			refreshAndSync(serverLevel);
			return true;
		}
		return false;
	}

	public boolean remoteDispatch(ServerPlayer player, BlockPos nestPos, int terrainId) {
		return remoteDispatch(player, nestPos, terrainId, null);
	}

	public boolean remoteDispatch(ServerPlayer player, BlockPos nestPos, int terrainId, @Nullable UUID expectedCatUuid) {
		if (!this.boundNests.contains(nestPos) || !(this.level instanceof ServerLevel serverLevel)) {
			return false;
		}
		if (serverLevel.isLoaded(nestPos) && serverLevel.getBlockEntity(nestPos) instanceof CatNestBlockEntity nest) {
			boolean ok = nest.tryStartExpedition(player, ExpeditionTerrain.byId(terrainId), expectedCatUuid);
			refreshAndSync(serverLevel);
			return ok;
		}
		return false;
	}

	public boolean remoteRecall(ServerPlayer player, BlockPos nestPos) {
		if (!this.boundNests.contains(nestPos) || !(this.level instanceof ServerLevel serverLevel)) {
			return false;
		}
		if (serverLevel.isLoaded(nestPos) && serverLevel.getBlockEntity(nestPos) instanceof CatNestBlockEntity nest) {
			boolean ok = nest.recallEarly(player);
			refreshAndSync(serverLevel);
			return ok;
		}
		return false;
	}

	/**
	 * Batch-dispatches ALL currently dispatchable nests belonging to {@code player} using their saved terrain
	 * and exact matched targetCatUuid (never dispatches other players' cats, kitten nurseries, or duplicate cats!).
	 */
	public int batchDispatch(ServerPlayer player) {
		if (!(this.level instanceof ServerLevel serverLevel)) {
			return 0;
		}
		List<BoardNestEntry> entries = buildEntries(serverLevel, player.getUUID());
		int launched = 0;
		for (BoardNestEntry e : entries) {
			if (e.isExpeditionBusy() || !e.dispatchable() || !e.foodValid() || e.ownedByOtherPlayer()
				|| e.targetCatUuid() == null || e.targetCatUuid().isEmpty()) {
				continue;
			}
			if (!serverLevel.isLoaded(e.nestPos())
				|| !(serverLevel.getBlockEntity(e.nestPos()) instanceof CatNestBlockEntity nest)) {
				continue;
			}
			try {
				UUID expected = UUID.fromString(e.targetCatUuid());
				if (nest.tryStartExpedition(player, ExpeditionTerrain.byId(e.terrainId()), expected)) {
					launched++;
				}
			} catch (IllegalArgumentException ignored) {
			}
		}
		refreshAndSync(serverLevel);
		if (launched > 0) {
			player.sendOverlayMessage(Component.translatable("laowu.board.msg.batch_dispatched", launched)
				.withStyle(net.minecraft.ChatFormatting.GREEN));
		} else {
			player.sendOverlayMessage(Component.translatable("laowu.board.msg.batch_none_ready")
				.withStyle(net.minecraft.ChatFormatting.YELLOW));
		}
		return launched;
	}

	/**
	 * Batch-recalls ALL active/departing expeditions owned by {@code player} (never interferes with other players!).
	 */
	public int batchRecall(ServerPlayer player) {
		if (!(this.level instanceof ServerLevel serverLevel)) {
			return 0;
		}
		List<BoardNestEntry> entries = buildEntries(serverLevel, player.getUUID());
		int recalled = 0;
		for (BoardNestEntry e : entries) {
			if (!e.isExpeditionBusy() || e.ownedByOtherPlayer()) {
				continue;
			}
			if (serverLevel.isLoaded(e.nestPos())
				&& serverLevel.getBlockEntity(e.nestPos()) instanceof CatNestBlockEntity nest
				&& nest.recallEarly(player)) {
				recalled++;
			}
		}
		refreshAndSync(serverLevel);
		if (recalled > 0) {
			player.sendOverlayMessage(Component.translatable("laowu.board.msg.batch_recalled", recalled)
				.withStyle(net.minecraft.ChatFormatting.YELLOW));
		} else {
			player.sendOverlayMessage(Component.translatable("laowu.board.msg.batch_none_away")
				.withStyle(net.minecraft.ChatFormatting.GRAY));
		}
		return recalled;
	}

	public List<BlockPos> getBoundNests() {
		return Collections.unmodifiableList(this.boundNests);
	}

	public List<BoardNestEntry> getCachedSummaries() {
		return Collections.unmodifiableList(this.cachedSummaries);
	}

	public DispatchBoardSyncData createSyncData() {
		return new DispatchBoardSyncData(this.worldPosition, List.copyOf(this.cachedSummaries));
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putInt("NestCount", this.boundNests.size());
		for (int i = 0; i < this.boundNests.size(); i++) {
			output.putLong("Nest" + i, this.boundNests.get(i).asLong());
		}
		output.putInt("SummaryCount", this.cachedSummaries.size());
		for (int i = 0; i < this.cachedSummaries.size(); i++) {
			this.cachedSummaries.get(i).save(output.child("S" + i));
		}
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		this.boundNests.clear();
		int nestCount = Math.min(MAX_LINKED_NESTS, Math.max(0, input.getIntOr("NestCount", 0)));
		for (int i = 0; i < nestCount; i++) {
			BlockPos pos = BlockPos.of(input.getLongOr("Nest" + i, 0L));
			if (!this.boundNests.contains(pos)) {
				this.boundNests.add(pos);
			}
		}
		this.cachedSummaries.clear();
		int count = Math.min(MAX_LINKED_NESTS, Math.max(0, input.getIntOr("SummaryCount", 0)));
		for (int i = 0; i < count; i++) {
			input.child("S" + i).ifPresent(child -> this.cachedSummaries.add(BoardNestEntry.load(child)));
		}
	}

	@Override
	public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
		return this.saveCustomOnly(registries);
	}

	@Override
	public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	// ======================== ExtendedMenuProvider ========================

	@Override
	public Component getDisplayName() {
		return Component.translatable("block.laowu.dispatch_board");
	}

	@Override
	public DispatchBoardSyncData getScreenOpeningData(ServerPlayer player) {
		if (this.level instanceof ServerLevel serverLevel) {
			refreshAndSync(serverLevel);
			return createSyncDataForPlayer(serverLevel, player);
		}
		return createSyncData();
	}

	@Override
	public AbstractContainerMenu createMenu(int syncId, Inventory playerInv, Player player) {
		DispatchBoardSyncData openData = (player instanceof ServerPlayer sp && this.level instanceof ServerLevel sl)
			? createSyncDataForPlayer(sl, sp)
			: createSyncData();
		return new DispatchBoardMenu(syncId, playerInv, this, openData);
	}
}
