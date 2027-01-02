package com.laowu.nest;

import com.laowu.LaowuAdvancements;
import com.laowu.LaowuBlocksAndItems;
import com.laowu.LaowuSounds;
import com.laowu.board.BoardNestEntry;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.cat.LaowuCatNames;
import com.laowu.cat.LaowuTemperament;
import com.laowu.expedition.ConvertTableCompat;
import com.laowu.expedition.ExpeditionDiaryBuilder;
import com.laowu.expedition.ExpeditionLootGenerator;
import com.laowu.expedition.ExpeditionTerrain;
import com.laowu.expedition.FoodBonusRegistry;
import com.laowu.expedition.FoodEffect;
import com.laowu.network.LaowuNetworking;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * Core block entity for the Laowu Expedition Cat Nest.
 * Implements {@link WorldlyContainer} so hoppers and ConvertTable's Connection Rod can seamlessly
 * extract loot from slots 2..10 while keeping the player's food (slot 0) and keepsake (slot 1) safe.
 * Persists mid-departure state (for reload recovery or clean ration refund), exact resolved {@link FoodEffect},
 * and a priority overflow queue ({@code pendingLoot}) so the Expedition Diary and surplus haul are never lost.
 */
public final class CatNestBlockEntity extends BlockEntity implements WorldlyContainer, ExtendedMenuProvider<CatNestSyncData> {
	public static final int SLOT_FOOD = 0;
	public static final int SLOT_KEEPSAKE = 1;
	public static final int LOOT_START = 2;
	public static final int LOOT_COUNT = 9;
	public static final int TOTAL_SLOTS = LOOT_START + LOOT_COUNT; // 11

	private static final int[] TOP_SLOTS = new int[]{SLOT_FOOD};
	private static final int[] OUTPUT_SLOTS = new int[]{2, 3, 4, 5, 6, 7, 8, 9, 10};

	private final NonNullList<ItemStack> items = NonNullList.withSize(TOTAL_SLOTS, ItemStack.EMPTY);
	/** Overflow loot queue (diary always prioritized at index 0) automatically drained into slots 2..10 as space frees up. */
	private final List<ItemStack> pendingLoot = new ArrayList<>();

	// Expedition state
	private boolean expeditionActive;
	private boolean awaitingDeparture;
	private int selectedTerrainId = ExpeditionTerrain.LOWLAND.id();
	private int remainingTicks;
	private int totalTicks;
	private String activeFoodId = "";
	private String activeFoodItemId = "";
	private String activeFoodCustomName = "";
	private String activeFoodDisplay = "";
	private FoodEffect activeFoodEffect = FoodEffect.NONE;
	private ItemStack consumedFoodSnapshot = ItemStack.EMPTY;
	private int activeCatLaowuValue = 50;
	private String activeCatName = "";
	private int activeCatDuelWins;
	private int activeCatDuelLosses;
	private String activeCatLastRival = "";
	@Nullable
	private UUID activeOwnerUuid;
	private String activeOwnerName = "";
	@Nullable
	private UUID departingCatUuid;
	private int departureTimeoutTicks;
	@Nullable
	private CompoundTag storedCatNbt;
	private String lastDiarySummary = "";

	// Persistent Cat <-> Nest binding (v1.1.0 adult 1-to-1 + v1.2.0 multi-kitten shared nest up to 4 kittens!)
	public static final int MAX_BOUND_KITTENS = 4;
	@Nullable
	private UUID boundCatUuid;
	private String boundCatName = "";
	private int boundCatLaowu = 50;
	private String boundOwnerName = "";
	private final List<UUID> boundKittenUuids = new ArrayList<>();

	// Cached nearby candidate cat info for GUI display when idle
	@Nullable
	private UUID candidateCatUuid;
	private String candidateCatName = "";
	private int candidateCatLaowu = 50;
	private int candidateCleanupTicker;

	public CatNestBlockEntity(BlockPos pos, BlockState state) {
		super(LaowuBlocksAndItems.CAT_NEST_BE, pos, state);
	}

	public static void serverTick(Level level, BlockPos pos, BlockState state, CatNestBlockEntity nest) {
		if (!(level instanceof ServerLevel serverLevel)) {
			return;
		}

		if (!nest.pendingLoot.isEmpty() && nest.drainPendingLoot()) {
			nest.syncBlockState(serverLevel, pos, nest.getBlockState());
			nest.setChanged();
		}

		// Nest-side bidirectional binding self-healing: if bound adult or kitten died, grew up, or moved to a
		// different nest while this nest's chunk was unloaded, cleanly drop the stale binding without touching food or loot.
		if (!nest.expeditionActive && !nest.awaitingDeparture && nest.boundCatUuid != null) {
			Entity boundEntity = serverLevel.getEntity(nest.boundCatUuid);
			if (boundEntity instanceof Cat loadedCat) {
				if (!loadedCat.isAlive()) {
					nest.clearBindingRecordOnly(nest.boundCatUuid);
				} else {
					BlockPos catClaim = ((LaowuCatAccess) loadedCat).laowu$getBoundNestPos();
					if (catClaim == null || !nest.worldPosition.equals(catClaim)) {
						nest.clearBindingRecordOnly(nest.boundCatUuid);
					} else {
						// Live sync Name Tag renames & hidden Laowu value directly from the bound cat!
						String liveName = LaowuCatNames.storedName(loadedCat);
						int liveLaowu = ((LaowuCatAccess) loadedCat).laowu$getLaowuValue();
						if (!liveName.equals(nest.boundCatName) || liveLaowu != nest.boundCatLaowu) {
							nest.boundCatName = liveName;
							nest.boundCatLaowu = liveLaowu;
							if (loadedCat.getUUID().equals(nest.candidateCatUuid)) {
								nest.candidateCatName = liveName;
								nest.candidateCatLaowu = liveLaowu;
							}
							nest.setChanged();
						}
					}
				}
			}
		}
		// Enforce strict adult-exclusive vs kitten-nursery invariant even across corrupted/legacy NBT
		if (nest.boundCatUuid != null && !nest.boundKittenUuids.isEmpty()) {
			for (UUID kitId : nest.boundKittenUuids) {
				Entity e = serverLevel.getEntity(kitId);
				if (e instanceof Cat k && nest.worldPosition.equals(((LaowuCatAccess) k).laowu$getBoundNestPos())) {
					((LaowuCatAccess) k).laowu$setBoundNestPos(null);
					((LaowuCatAccess) k).laowu$setRestingInNest(false);
				}
			}
			nest.boundKittenUuids.clear();
			nest.setChanged();
		}
		if (!nest.boundKittenUuids.isEmpty()) {
			Iterator<UUID> kitIt = nest.boundKittenUuids.iterator();
			boolean changedKittens = false;
			Cat promoteCandidate = null;
			while (kitIt.hasNext()) {
				UUID kitId = kitIt.next();
				Entity e = serverLevel.getEntity(kitId);
				if (e instanceof Cat kitten) {
					BlockPos claim = ((LaowuCatAccess) kitten).laowu$getBoundNestPos();
					if (!kitten.isAlive() || claim == null || !nest.worldPosition.equals(claim)) {
						kitIt.remove();
						changedKittens = true;
					} else if (!kitten.isBaby()) {
						// Kitten grew up into an adult: remove from nursery list first;
						// only promote to 1-to-1 adult owner if NO younger kittens remain in this nest!
						kitIt.remove();
						changedKittens = true;
						((LaowuCatAccess) kitten).laowu$setRestingInNest(false);
						if (promoteCandidate == null) {
							promoteCandidate = kitten;
						} else {
							((LaowuCatAccess) kitten).laowu$setBoundNestPos(null);
						}
					}
				}
			}
			if (promoteCandidate != null) {
				if (nest.boundCatUuid == null && nest.boundKittenUuids.isEmpty()
					&& !nest.expeditionActive && !nest.awaitingDeparture) {
					nest.boundCatUuid = promoteCandidate.getUUID();
					nest.boundCatName = LaowuCatNames.storedName(promoteCandidate);
					nest.boundCatLaowu = ((LaowuCatAccess) promoteCandidate).laowu$getLaowuValue();
				} else {
					((LaowuCatAccess) promoteCandidate).laowu$setBoundNestPos(null);
				}
			}
			if (changedKittens) {
				nest.setChanged();
			}
		}

		// Mid-departure supervision: resume departing cat after reload, or cleanly cancel + refund on timeout
		if (nest.awaitingDeparture) {
			if (nest.departingCatUuid == null) {
				nest.cancelPendingDepartureAndRefund(serverLevel, null);
				return;
			}
			Entity entity = serverLevel.getEntity(nest.departingCatUuid);
			if (entity instanceof Cat departingCat && departingCat.isAlive()) {
				LaowuCatAccess access = (LaowuCatAccess) departingCat;
				if (!access.laowu$isDeparting()) {
					// Smoothly re-engage departure walk if chunk/entity reloaded out of sync
					access.laowu$resumeExpeditionDeparture(pos, Math.min(Math.max(8, nest.departureTimeoutTicks / 2), 30));
				}
			}
			nest.departureTimeoutTicks--;
			if (nest.departureTimeoutTicks <= 0) {
				nest.cancelPendingDepartureAndRefund(serverLevel, null);
				return;
			}
		}

		if (nest.expeditionActive) {
			if (nest.remainingTicks > 0) {
				nest.remainingTicks--;
				if (nest.remainingTicks % 20 == 0) {
					nest.setChanged();
				}
			}
			if (nest.remainingTicks <= 0) {
				nest.completeExpedition(serverLevel, false, serverLevel.getRandom());
			}
		} else if (!nest.awaitingDeparture && nest.candidateCatUuid != null && ++nest.candidateCleanupTicker >= 10) {
			nest.candidateCleanupTicker = 0;
			nest.validateOrClearCandidateCache(serverLevel);
		}
	}

	/**
	 * Attempts to launch an expedition with a nearby tamed cat owned by {@code player},
	 * consuming 1 food item from {@link #SLOT_FOOD} (with refund snapshot kept until departure finishes)
	 * and keeping {@link #SLOT_KEEPSAKE} untouched.
	 */
	public boolean tryStartExpedition(ServerPlayer player, ExpeditionTerrain terrain) {
		return tryStartExpedition(player, terrain, null);
	}

	/**
	 * Launches an expedition and, when {@code expectedCatUuid} is provided (from Cat Nest GUI or
	 * Unified Dispatch Board GUI), verifies that the resolved dispatchable cat matches the EXACT cat
	 * displayed to {@code player} — refusing safely with 0 food consumed and pushing a fresh sync if
	 * ownership or dynamic allocation changed before the click arrived!
	 */
	public boolean tryStartExpedition(ServerPlayer player, ExpeditionTerrain terrain, @Nullable UUID expectedCatUuid) {
		if (!(this.level instanceof ServerLevel serverLevel)) {
			return false;
		}
		if (this.expeditionActive || this.awaitingDeparture) {
			player.sendOverlayMessage(Component.translatable("laowu.nest.msg.already_away").withStyle(ChatFormatting.YELLOW));
			return false;
		}

		ItemStack foodStack = this.items.get(SLOT_FOOD);
		FoodEffect food = FoodBonusRegistry.resolve(foodStack);
		if (!food.isValid()) {
			player.sendOverlayMessage(Component.translatable("laowu.nest.msg.need_food").withStyle(ChatFormatting.RED));
			return false;
		}

		UUID ownerUuid = player.getUUID();
		Cat cat = findEligibleCat(serverLevel, ownerUuid);
		if (expectedCatUuid != null && (cat == null || !expectedCatUuid.equals(cat.getUUID()))) {
			LaowuNetworking.syncNestToPlayer(player, createSyncData(player));
			player.sendOverlayMessage(Component.translatable("laowu.nest.msg.target_changed").withStyle(ChatFormatting.YELLOW));
			return false;
		}
		if (cat == null || !isDispatchableAdultCat(cat, ownerUuid)) {
			LaowuNetworking.syncNestToPlayer(player, createSyncData(player));
			player.sendOverlayMessage(Component.translatable("laowu.nest.msg.no_cat").withStyle(ChatFormatting.RED));
			return false;
		}

		LaowuCatAccess access = (LaowuCatAccess) cat;
		if (!bindCat(cat)) {
			LaowuNetworking.syncNestToPlayer(player, createSyncData(player));
			player.sendOverlayMessage(Component.translatable("laowu.nest.msg.no_cat").withStyle(ChatFormatting.RED));
			return false;
		}
		int laowuVal = access.laowu$getLaowuValue();
		int duration = food.effectiveDurationTicks(terrain, laowuVal, LaowuTemperament.expeditionSpeedMultiplier(laowuVal));

		// Reserve 1 ration; keep exact 1-item snapshot for clean refund if departure is aborted before cat leaves
		this.consumedFoodSnapshot = foodStack.copyWithCount(1);
		this.activeFoodEffect = food;
		this.activeFoodId = food.foodId();
		this.activeFoodItemId = BuiltInRegistries.ITEM.getKey(foodStack.getItem()).toString();
		this.activeFoodCustomName = foodStack.has(DataComponents.CUSTOM_NAME)
			? foodStack.getHoverName().getString()
			: "";
		this.activeFoodDisplay = foodStack.getHoverName().getString();
		foodStack.shrink(1);

		this.selectedTerrainId = terrain.id();
		this.totalTicks = duration;
		this.remainingTicks = duration;
		this.activeCatLaowuValue = laowuVal;
		this.activeCatName = LaowuCatNames.storedName(cat);
		this.activeCatDuelWins = access.laowu$getDuelWins();
		this.activeCatDuelLosses = access.laowu$getDuelLosses();
		this.activeCatLastRival = access.laowu$getLastDuelRivalName();
		this.activeOwnerUuid = ownerUuid;
		this.activeOwnerName = player.getScoreboardName();
		this.boundOwnerName = this.activeOwnerName;
		this.departingCatUuid = cat.getUUID();
		this.awaitingDeparture = true;
		this.departureTimeoutTicks = 120; // generous 6s window for the 2s walk-off + any reload

		if (food.provokeFood()) {
			access.laowu$adjustLaowuValue(food.laowuDelta());
			this.activeCatLaowuValue = access.laowu$getLaowuValue();
			access.laowu$performHiss(player, false);
		}
		if (ConvertTableCompat.isResonantKeepsake(this.items.get(SLOT_KEEPSAKE), terrain)) {
			LaowuAdvancements.grant(player, "keepsake_resonance");
		}
		access.laowu$beginExpeditionDeparture(this.worldPosition);

		syncBlockState(serverLevel, this.worldPosition, this.getBlockState());
		setChanged();
		LaowuNetworking.syncNestToPlayer(player, createSyncData(player));
		player.sendOverlayMessage(Component.translatable("laowu.nest.msg.departed",
			LaowuCatNames.renderComponent(this.activeCatName),
			Component.translatable(terrain.titleTranslationKey())).withStyle(ChatFormatting.GREEN));
		return true;
	}

	/**
	 * Called by {@link com.laowu.cat.ai.LaowuDepartGoal} once the cat finishes its outward pack walk.
	 */
	public boolean acceptDepartingCat(Cat cat) {
		if (!(this.level instanceof ServerLevel serverLevel)) {
			return false;
		}
		if (!this.awaitingDeparture || this.departingCatUuid == null || !this.departingCatUuid.equals(cat.getUUID())) {
			return false;
		}
		TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, serverLevel.registryAccess());
		cat.saveWithoutId(out);
		this.storedCatNbt = out.buildResult();

		// Now that the cat has truly departed, emit any bowl/bottle container remainder and clear refund snapshot
		if (!this.consumedFoodSnapshot.isEmpty()) {
			ItemStackTemplate remainder = this.consumedFoodSnapshot.getItem().getCraftingRemainder();
			if (remainder != null) {
				deliverToOutputOrPending(remainder.create(), false);
			}
			this.consumedFoodSnapshot = ItemStack.EMPTY;
		}

		this.awaitingDeparture = false;
		this.departingCatUuid = null;
		this.departureTimeoutTicks = 0;
		this.expeditionActive = true;
		syncBlockState(serverLevel, this.worldPosition, this.getBlockState());
		setChanged();
		return true;
	}

	public boolean isAwaitingCat(UUID catUuid) {
		return this.awaitingDeparture && this.departingCatUuid != null && this.departingCatUuid.equals(catUuid);
	}

	/**
	 * Cleanly cancels an incomplete mid-walk departure: unpacks the cat (if present),
	 * refunds the reserved ration back into the nest (never duplicating bowls or rewards), and resets idle state.
	 */
	private void cancelPendingDepartureAndRefund(ServerLevel serverLevel, @Nullable ServerPlayer requester) {
		if (this.departingCatUuid != null && serverLevel.getEntity(this.departingCatUuid) instanceof Cat departing) {
			((LaowuCatAccess) departing).laowu$cancelDeparture();
		}
		if (!this.consumedFoodSnapshot.isEmpty()) {
			refundFoodToNest(serverLevel, this.consumedFoodSnapshot);
			this.consumedFoodSnapshot = ItemStack.EMPTY;
		}
		this.awaitingDeparture = false;
		this.departingCatUuid = null;
		this.departureTimeoutTicks = 0;
		this.remainingTicks = 0;
		this.totalTicks = 0;
		this.activeFoodEffect = FoodEffect.NONE;
		this.activeFoodId = "";
		this.activeFoodItemId = "";
		this.activeFoodCustomName = "";
		this.activeFoodDisplay = "";
		syncBlockState(serverLevel, this.worldPosition, this.getBlockState());
		setChanged();
		if (requester != null) {
			LaowuNetworking.syncNestToPlayer(requester, createSyncData(requester));
			requester.sendOverlayMessage(Component.translatable("laowu.nest.msg.recalled", this.activeCatName).withStyle(ChatFormatting.YELLOW));
		}
	}

	private void refundFoodToNest(ServerLevel serverLevel, ItemStack foodToRefund) {
		if (foodToRefund.isEmpty()) {
			return;
		}
		ItemStack remaining = foodToRefund.copy();
		ItemStack slotFood = this.items.get(SLOT_FOOD);
		if (slotFood.isEmpty()) {
			this.items.set(SLOT_FOOD, remaining);
			return;
		}
		if (ItemStack.isSameItemSameComponents(slotFood, remaining) && slotFood.getCount() < slotFood.getMaxStackSize()) {
			int move = Math.min(remaining.getCount(), slotFood.getMaxStackSize() - slotFood.getCount());
			slotFood.grow(move);
			remaining.shrink(move);
		}
		if (!remaining.isEmpty()) {
			deliverToOutputOrPending(remaining, false);
		}
	}

	/**
	 * Recalls the cat early (no expedition loot; if still walking out, also refunds the unconsumed ration).
	 * Enforces multiplayer owner protection: another player cannot maliciously cancel someone else's expedition!
	 */
	public boolean recallEarly(@Nullable ServerPlayer requester) {
		if (!(this.level instanceof ServerLevel serverLevel)) {
			return false;
		}
		if (requester != null && this.activeOwnerUuid != null && !this.activeOwnerUuid.equals(requester.getUUID())) {
			requester.sendOverlayMessage(Component.translatable("laowu.nest.msg.not_owner_recall").withStyle(ChatFormatting.RED));
			LaowuNetworking.syncNestToPlayer(requester, createSyncData(requester));
			return false;
		}
		if (this.awaitingDeparture) {
			cancelPendingDepartureAndRefund(serverLevel, requester);
			return true;
		}
		if (!this.expeditionActive) {
			return false;
		}
		completeExpedition(serverLevel, true, serverLevel.getRandom());
		if (requester != null) {
			LaowuNetworking.syncNestToPlayer(requester, createSyncData(requester));
		}
		return true;
	}

	/** Returns true when this nest is actively owned/bound by a different player than {@code viewerUuid}. */
	public boolean isOwnedByOtherPlayer(ServerLevel serverLevel, UUID viewerUuid) {
		if (this.expeditionActive || this.awaitingDeparture) {
			return this.activeOwnerUuid != null && !viewerUuid.equals(this.activeOwnerUuid);
		}
		if (this.boundCatUuid != null && serverLevel.getEntity(this.boundCatUuid) instanceof Cat live && live.isAlive()) {
			UUID owner = live.getOwnerReference() != null ? live.getOwnerReference().getUUID() : null;
			return owner != null && !viewerUuid.equals(owner);
		}
		return false;
	}

	/**
	 * Redstone Comparator signal (0..15) for automated cat-cafe pipelines:
	 * - 0: Idle & empty loot
	 * - 1: Expedition active / departing (no loot waiting yet)
	 * - 2..14: Loot waiting in the 9 output slots (scaled smoothly with fullness)
	 * - 15: All 9 loot slots occupied OR pendingLoot overflow waiting!
	 */
	public int getComparatorOutput() {
		if (!this.pendingLoot.isEmpty()) {
			return 15;
		}
		int occupied = 0;
		float fullness = 0.0F;
		for (int i = LOOT_START; i < TOTAL_SLOTS; i++) {
			ItemStack stack = this.items.get(i);
			if (!stack.isEmpty()) {
				occupied++;
				fullness += Math.min(1.0F, stack.getCount() / (float) Math.max(1, stack.getMaxStackSize()));
			}
		}
		return computeComparatorOutput(occupied, fullness, false, this.expeditionActive || this.awaitingDeparture);
	}

	/**
	 * Pure comparator analog signal mapping for the 9 loot slots:
	 * - 0: Idle & empty
	 * - 1: Expedition departing or away (no loot yet)
	 * - 2..14: Partial loot fill across 1 item..8 full stacks (reaching exact 14 at 8 full stacks!)
	 * - 15: All 9 loot slots occupied OR pendingLoot overflow waiting
	 */
	public static int computeComparatorOutput(
		int occupiedSlots,
		float totalFullness,
		boolean hasPendingLoot,
		boolean expeditionActiveOrDeparting
	) {
		if (hasPendingLoot || occupiedSlots >= LOOT_COUNT) {
			return 15;
		}
		if (occupiedSlots > 0) {
			float partialRatio = Math.max(0.0F, Math.min(1.0F, totalFullness / (float) (LOOT_COUNT - 1)));
			int scaled = 2 + (int) Math.floor(partialRatio * 12.0F);
			return Math.max(2, Math.min(14, scaled));
		}
		return expeditionActiveOrDeparting ? 1 : 0;
	}

	/** Computes the number of horizontally connected Cat Nest blocks in this nest's cluster (bounded up to 16). */
	public static int getConnectedClusterSize(Level level, BlockPos origin) {
		if (!level.isLoaded(origin) || !level.getBlockState(origin).is(LaowuBlocksAndItems.CAT_NEST)) {
			return 0;
		}
		Set<BlockPos> visited = new HashSet<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		BlockPos start = origin.immutable();
		visited.add(start);
		queue.add(start);
		while (!queue.isEmpty() && visited.size() < 16) {
			BlockPos cur = queue.poll();
			for (Direction dir : Direction.Plane.HORIZONTAL) {
				BlockPos next = cur.relative(dir);
				if (!visited.contains(next) && level.isLoaded(next)
					&& level.getBlockState(next).is(LaowuBlocksAndItems.CAT_NEST)) {
					visited.add(next);
					queue.add(next);
					if (visited.size() >= 16) {
						break;
					}
				}
			}
		}
		return visited.size();
	}

	/** Returns true if a connected large Cat Nest (>=2 blocks) lies within {@code radius} blocks (calm aura!). */
	public static boolean isNearConnectedBigNest(Level level, BlockPos center, int radius) {
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -2, -radius), center.offset(radius, 2, radius))) {
			if (level.isLoaded(pos) && CatNestBlock.isConnectedLargeNest(level.getBlockState(pos))) {
				return true;
			}
		}
		return false;
	}

	private String resolveOwnerDisplayName(ServerLevel serverLevel, @Nullable UUID ownerUuid, String fallback) {
		if (ownerUuid != null) {
			ServerPlayer online = serverLevel.getServer().getPlayerList().getPlayer(ownerUuid);
			if (online != null) {
				return online.getScoreboardName();
			}
		}
		return fallback == null ? "" : fallback;
	}

	/** Forces immediate completion using the level's random source (for /laowu finish_nest command). */
	public boolean forceCompleteNow() {
		if (!(this.level instanceof ServerLevel serverLevel)) {
			return false;
		}
		return forceCompleteNow(serverLevel.getRandom());
	}

	/** Forces immediate completion with an explicit {@link RandomSource} (for deterministic regression tests). */
	public boolean forceCompleteNow(RandomSource random) {
		if (!(this.level instanceof ServerLevel serverLevel)) {
			return false;
		}
		if (this.awaitingDeparture && this.departingCatUuid != null) {
			if (serverLevel.getEntity(this.departingCatUuid) instanceof Cat departing) {
				acceptDepartingCat(departing);
				departing.remove(Entity.RemovalReason.DISCARDED);
			}
		}
		if (!this.expeditionActive) {
			return false;
		}
		completeExpedition(serverLevel, false, random);
		return true;
	}

	private void completeExpedition(ServerLevel serverLevel, boolean cancelledEarly, RandomSource random) {
		ExpeditionTerrain terrain = ExpeditionTerrain.byId(this.selectedTerrainId);
		FoodEffect food = this.activeFoodEffect.isValid()
			? this.activeFoodEffect
			: FoodBonusRegistry.resolveById(this.activeFoodId);
		if (!food.isValid()) {
			food = FoodEffect.NONE;
		}

		ExpeditionLootGenerator.ExpeditionOutcome outcome = null;
		if (!cancelledEarly) {
			ItemStack keepsake = this.items.get(SLOT_KEEPSAKE);
			outcome = ExpeditionLootGenerator.generate(terrain, food, this.activeCatLaowuValue, keepsake, random);

			// Build diary with client-locale translatable food component (preserving custom anvil names & old-save fallback)
			Component foodComp = ExpeditionDiaryBuilder.resolveFoodComponent(
				this.activeFoodItemId, this.activeFoodCustomName, this.activeFoodDisplay);
			ItemStack diary = ExpeditionDiaryBuilder.createDiary(
				this.activeCatName,
				this.activeCatLaowuValue,
				terrain,
				foodComp,
				outcome,
				this.activeCatDuelWins,
				this.activeCatDuelLosses,
				this.activeCatLastRival
			);
			deliverToOutputOrPending(diary, true);

			for (ItemStack drop : outcome.loot()) {
				deliverToOutputOrPending(drop, false);
			}
			drainPendingLoot();
			this.lastDiarySummary = outcome.diaryEvents().isEmpty() ? "" : outcome.diaryEvents().get(outcome.diaryEvents().size() - 1);
		}

		// Restore the cat right beside/atop its cozy nest!
		Cat restored = restoreStoredCat(serverLevel, outcome != null ? outcome.laowuDeltaApplied() : 0);
		if (restored != null) {
			bindCat(restored);
			((LaowuCatAccess) restored).laowu$setRestDesireTicks(600); // curl up in bound nest to rest & recover!
			this.candidateCatUuid = restored.getUUID();
			this.candidateCatName = this.activeCatName;
			this.candidateCatLaowu = ((LaowuCatAccess) restored).laowu$getLaowuValue();
		}

		serverLevel.playSound(null, this.worldPosition, LaowuSounds.CAT_RETURN_PURR, SoundSource.NEUTRAL, 1.0F, 1.0F);
		serverLevel.sendParticles(ParticleTypes.HEART,
			this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 0.9, this.worldPosition.getZ() + 0.5,
			6, 0.35, 0.25, 0.35, 0.02);

		if (this.activeOwnerUuid != null && serverLevel.getPlayerByUUID(this.activeOwnerUuid) instanceof ServerPlayer owner) {
			Component nameComp = LaowuCatNames.renderComponent(this.activeCatName);
			Component msg = cancelledEarly
				? Component.translatable("laowu.nest.msg.recalled", nameComp).withStyle(ChatFormatting.YELLOW)
				: Component.translatable("laowu.nest.msg.returned", nameComp, Component.translatable(terrain.titleTranslationKey())).withStyle(ChatFormatting.GOLD);
			owner.sendSystemMessage(msg);
		}

		this.expeditionActive = false;
		this.awaitingDeparture = false;
		this.remainingTicks = 0;
		this.totalTicks = 0;
		this.storedCatNbt = null;
		this.departingCatUuid = null;
		this.departureTimeoutTicks = 0;
		this.consumedFoodSnapshot = ItemStack.EMPTY;
		this.activeFoodEffect = FoodEffect.NONE;
		this.activeFoodId = "";
		this.activeFoodItemId = "";
		this.activeFoodCustomName = "";
		this.activeFoodDisplay = "";
		syncBlockState(serverLevel, this.worldPosition, this.getBlockState());
		setChanged();
	}

	@Nullable
	private Cat restoreStoredCat(ServerLevel serverLevel, int laowuDelta) {
		if (this.storedCatNbt == null) {
			return null;
		}
		Cat cat = EntityTypes.CAT.create(serverLevel, EntitySpawnReason.LOAD);
		if (cat == null) {
			return null;
		}
		ValueInput in = TagValueInput.create(ProblemReporter.DISCARDING, serverLevel.registryAccess(), this.storedCatNbt);
		cat.load(in);
		cat.setPos(this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 0.65, this.worldPosition.getZ() + 0.5);
		cat.setDeltaMovement(0.0, 0.12, 0.0);
		cat.setOrderedToSit(false);
		cat.setInSittingPose(false);

		LaowuCatAccess access = (LaowuCatAccess) cat;
		access.laowu$cancelDeparture();
		access.laowu$setWearingPack(false);
		access.laowu$setBoundNestPos(this.worldPosition);
		this.boundCatUuid = cat.getUUID();
		if (laowuDelta != 0) {
			access.laowu$adjustLaowuValue(laowuDelta);
		}

		serverLevel.addFreshEntity(cat);
		return cat;
	}

	/**
	 * Attempts to insert {@code stack} into output slots 2..10; any overflow is queued inside {@link #pendingLoot}
	 * (with priority items like the Expedition Diary placed at the head) so nothing is dropped on the floor to despawn.
	 */
	private void deliverToOutputOrPending(ItemStack stack, boolean highPriority) {
		if (stack.isEmpty()) {
			return;
		}
		ItemStack remaining = tryInsertIntoOutputSlots(stack.copy());
		if (remaining.isEmpty()) {
			return;
		}
		if (highPriority) {
			this.pendingLoot.addFirst(remaining);
			return;
		}
		// Merge into existing pending stacks when identical
		for (ItemStack queued : this.pendingLoot) {
			if (ItemStack.isSameItemSameComponents(queued, remaining) && queued.getCount() < queued.getMaxStackSize()) {
				int move = Math.min(remaining.getCount(), queued.getMaxStackSize() - queued.getCount());
				queued.grow(move);
				remaining.shrink(move);
				if (remaining.isEmpty()) {
					return;
				}
			}
		}
		if (!remaining.isEmpty()) {
			this.pendingLoot.add(remaining);
		}
	}

	private ItemStack tryInsertIntoOutputSlots(ItemStack remaining) {
		if (remaining.isEmpty()) {
			return ItemStack.EMPTY;
		}
		// Pass 1: stack onto matching items in loot slots 2..10
		for (int i = LOOT_START; i < TOTAL_SLOTS; i++) {
			ItemStack existing = this.items.get(i);
			if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, remaining)
				&& existing.getCount() < existing.getMaxStackSize()) {
				int move = Math.min(remaining.getCount(), existing.getMaxStackSize() - existing.getCount());
				existing.grow(move);
				remaining.shrink(move);
				if (remaining.isEmpty()) {
					return ItemStack.EMPTY;
				}
			}
		}
		// Pass 2: place into empty loot slots 2..10 (copy/split so items[] and pendingLoot never alias)
		for (int i = LOOT_START; i < TOTAL_SLOTS; i++) {
			if (this.items.get(i).isEmpty()) {
				int max = this.getMaxStackSize(remaining);
				if (remaining.getCount() <= max) {
					this.items.set(i, remaining.copy());
					remaining.setCount(0);
					return ItemStack.EMPTY;
				}
				this.items.set(i, remaining.split(max));
			}
		}
		return remaining;
	}

	/** Moves queued items from {@link #pendingLoot} into newly vacated output slots 2..10 (diary first). */
	public boolean drainPendingLoot() {
		if (this.pendingLoot.isEmpty()) {
			return false;
		}
		boolean movedAny = false;
		Iterator<ItemStack> it = this.pendingLoot.iterator();
		while (it.hasNext()) {
			ItemStack queued = it.next();
			if (queued.isEmpty()) {
				it.remove();
				continue;
			}
			int before = queued.getCount();
			ItemStack leftover = tryInsertIntoOutputSlots(queued);
			if (leftover.isEmpty()) {
				it.remove();
				movedAny = true;
			} else if (leftover.getCount() < before) {
				movedAny = true;
			} else {
				// Output slots are currently completely full for this item; keep scanning in case a stackable item fits
				continue;
			}
		}
		return movedAny;
	}

	public boolean hasLootWaiting() {
		if (!this.pendingLoot.isEmpty()) {
			return true;
		}
		for (int i = LOOT_START; i < TOTAL_SLOTS; i++) {
			if (!this.items.get(i).isEmpty()) {
				return true;
			}
		}
		return false;
	}

	private void syncBlockState(Level level, BlockPos pos, BlockState state) {
		if (!(state.getBlock() instanceof CatNestBlock)) {
			return;
		}
		CatNestState desired;
		if (this.expeditionActive || this.awaitingDeparture) {
			desired = CatNestState.AWAY;
		} else if (hasLootWaiting()) {
			desired = CatNestState.READY;
		} else {
			desired = CatNestState.IDLE;
		}
		if (state.getValue(CatNestBlock.NEST_STATE) != desired) {
			level.setBlock(pos, state.setValue(CatNestBlock.NEST_STATE, desired), 3);
		}
	}

	public void selectTerrain(int terrainId) {
		this.selectedTerrainId = ExpeditionTerrain.byId(terrainId).id();
		setChanged();
	}

	/**
	 * Returns true if {@code cat} may safely be bound to this nest:
	 * Strict adult-exclusive vs kitten-nursery separation prevents any adult/kitten overlap on a 1-block cushion:
	 * - An adult nest holds at most 1 adult cat and 0 baby kittens.
	 * - A kitten nursery nest holds 1..4 baby kittens and 0 adult cats.
	 */
	public boolean canBindCat(Cat cat) {
		if (cat.isBaby()) {
			if (this.expeditionActive || this.awaitingDeparture || this.boundCatUuid != null) {
				return false;
			}
			return this.boundKittenUuids.contains(cat.getUUID()) || this.boundKittenUuids.size() < MAX_BOUND_KITTENS;
		}
		if (!this.boundKittenUuids.isEmpty()) {
			return false;
		}
		if ((this.expeditionActive || this.awaitingDeparture)
			&& (this.boundCatUuid == null || !this.boundCatUuid.equals(cat.getUUID()))) {
			return false;
		}
		LaowuCatAccess access = (LaowuCatAccess) cat;
		BlockPos prev = access.laowu$getBoundNestPos();
		if (access.laowu$isDeparting() && !this.worldPosition.equals(prev)) {
			return false;
		}
		if (this.level instanceof ServerLevel serverLevel && prev != null && !prev.equals(this.worldPosition)
			&& serverLevel.isLoaded(prev)
			&& serverLevel.getBlockEntity(prev) instanceof CatNestBlockEntity prevNest
			&& (prevNest.expeditionActive || prevNest.awaitingDeparture)) {
			return false;
		}
		return true;
	}

	/**
	 * Establishes bidirectional binding between {@code cat} and this nest:
	 * - Baby kittens: up to {@link #MAX_BOUND_KITTENS} kittens can happily share ONE Cat Nest together
	 *   without displacing the adult cat or sibling kittens!
	 * - Adult cats: strict 1-to-1 bidirectional binding (refuses busy nests, displaces previous adult,
	 *   and clears previous nest without leaking food or loot).
	 */
	public boolean bindCat(Cat cat) {
		if (!canBindCat(cat)) {
			return false;
		}
		UUID newUuid = cat.getUUID();
		if (cat.isBaby()) {
			if (this.level instanceof ServerLevel serverLevel) {
				BlockPos prev = ((LaowuCatAccess) cat).laowu$getBoundNestPos();
				if (prev != null && !prev.equals(this.worldPosition) && serverLevel.isLoaded(prev)
					&& serverLevel.getBlockEntity(prev) instanceof CatNestBlockEntity otherNest) {
					otherNest.removeKittenRecordOnly(newUuid);
				}
			}
			if (!this.boundKittenUuids.contains(newUuid)) {
				this.boundKittenUuids.add(newUuid);
			}
			((LaowuCatAccess) cat).laowu$setBoundNestPos(this.worldPosition);
			setChanged();
			return true;
		}

		UUID oldUuid = this.boundCatUuid;

		// 1) Displace any previous adult cat bound to THIS nest so two adults never claim the same nest
		if (oldUuid != null && !oldUuid.equals(newUuid)) {
			if (this.level instanceof ServerLevel serverLevel) {
				Entity oldEntity = serverLevel.getEntity(oldUuid);
				if (oldEntity instanceof Cat oldCat) {
					LaowuCatAccess oldAccess = (LaowuCatAccess) oldCat;
					if (this.worldPosition.equals(oldAccess.laowu$getBoundNestPos())) {
						oldAccess.laowu$setBoundNestPos(null);
						oldAccess.laowu$setRestingInNest(false);
					}
				}
			}
			if (oldUuid.equals(this.candidateCatUuid)) {
				this.candidateCatUuid = null;
				this.candidateCatName = "";
			}
		}

		// 2) Unlink this adult cat from any DIFFERENT old nest it previously belonged to (never leaking food/loot)
		if (this.level instanceof ServerLevel serverLevel) {
			BlockPos prev = ((LaowuCatAccess) cat).laowu$getBoundNestPos();
			if (prev != null && !prev.equals(this.worldPosition) && serverLevel.isLoaded(prev)
				&& serverLevel.getBlockEntity(prev) instanceof CatNestBlockEntity otherNest
				&& newUuid.equals(otherNest.boundCatUuid)) {
				otherNest.clearBindingRecordOnly(newUuid);
			}
		}

		// 3) Write symmetric new 1-to-1 adult binding
		this.boundKittenUuids.remove(newUuid);
		((LaowuCatAccess) cat).laowu$setBoundNestPos(this.worldPosition);
		this.boundCatUuid = newUuid;
		this.boundCatName = LaowuCatNames.storedName(cat);
		this.boundCatLaowu = ((LaowuCatAccess) cat).laowu$getLaowuValue();
		if (this.level instanceof ServerLevel sl && cat.getOwnerReference() != null) {
			this.boundOwnerName = resolveOwnerDisplayName(sl, cat.getOwnerReference().getUUID(), this.boundOwnerName);
		}
		rememberCandidateCat(cat);
		// Clear stale candidate cache on any neighboring unbound nests that were previewing this cat!
		if (this.level instanceof ServerLevel serverLevel) {
			int baseCx = this.worldPosition.getX() >> 4;
			int baseCz = this.worldPosition.getZ() >> 4;
			for (int cx = baseCx - 2; cx <= baseCx + 2; cx++) {
				for (int cz = baseCz - 2; cz <= baseCz + 2; cz++) {
					LevelChunk chunk = serverLevel.getChunkSource().getChunkNow(cx, cz);
					if (chunk == null) continue;
					for (BlockEntity be : chunk.getBlockEntities().values()) {
						if (be instanceof CatNestBlockEntity other && other != this) {
							other.clearStaleCandidate(newUuid);
						}
					}
				}
			}
		}
		setChanged();
		return true;
	}

	private void clearStaleCandidate(UUID claimedCatUuid) {
		if (claimedCatUuid.equals(this.candidateCatUuid) && !claimedCatUuid.equals(this.boundCatUuid)) {
			this.candidateCatUuid = null;
			this.candidateCatName = "";
		}
	}

	public boolean isUnboundIdleAdultNest() {
		return this.boundCatUuid == null && this.boundKittenUuids.isEmpty()
			&& !this.expeditionActive && !this.awaitingDeparture;
	}

	public boolean hasValidFood() {
		return FoodBonusRegistry.isAcceptedExpeditionFood(this.items.get(SLOT_FOOD));
	}

	private void validateOrClearCandidateCache(ServerLevel serverLevel) {
		if (this.candidateCatUuid == null) {
			return;
		}
		if (!this.boundKittenUuids.isEmpty()) {
			this.candidateCatUuid = null;
			this.candidateCatName = "";
			return;
		}
		if (this.boundCatUuid != null && !this.boundCatUuid.equals(this.candidateCatUuid)) {
			this.candidateCatUuid = null;
			this.candidateCatName = "";
			return;
		}
		Entity e = serverLevel.getEntity(this.candidateCatUuid);
		if (!(e instanceof Cat c) || !isDispatchableAdultCat(c, null)) {
			this.candidateCatUuid = null;
			this.candidateCatName = "";
			return;
		}
		BlockPos claim = ((LaowuCatAccess) c).laowu$getBoundNestPos();
		if (claim != null && !this.worldPosition.equals(claim)) {
			this.candidateCatUuid = null;
			this.candidateCatName = "";
			return;
		}
		boolean inRange = this.boundCatUuid != null
			? CatNestMatcher.isBoundInRange(this.worldPosition, c.getX(), c.getY(), c.getZ())
			: CatNestMatcher.isUnboundInRange(this.worldPosition, c.getX(), c.getY(), c.getZ());
		if (!inRange) {
			this.candidateCatUuid = null;
			this.candidateCatName = "";
			return;
		}
		if (this.boundCatUuid == null) {
			UUID ownerUuid = c.getOwnerReference() != null ? c.getOwnerReference().getUUID() : null;
			Cat matched = matchUnboundNestsToCats(serverLevel, List.of(this), ownerUuid).get(this.worldPosition);
			if (matched == null || !matched.getUUID().equals(this.candidateCatUuid)) {
				this.candidateCatUuid = null;
				this.candidateCatName = "";
			}
		}
	}

	private void removeKittenRecordOnly(UUID kittenUuid) {
		if (this.boundKittenUuids.remove(kittenUuid)) {
			setChanged();
		}
	}

	public boolean ownsCatOrKitten(Cat cat) {
		if (cat.isBaby()) {
			return this.boundCatUuid == null && this.boundKittenUuids.contains(cat.getUUID());
		}
		// Include boundKittenUuids briefly so a freshly grown-up kitten isn't wiped by CatMixin#tick before serverTick promotes/releases it!
		return (this.boundKittenUuids.isEmpty() && cat.getUUID().equals(this.boundCatUuid))
			|| this.boundKittenUuids.contains(cat.getUUID());
	}

	// 4 distinct inner cushion quadrants (center-to-center 0.46 blocks vs 0.30 baby cat AABB width -> 0.16 block clear air gap!)
	public static final double[][] KITTEN_SLOT_OFFSETS = new double[][]{
		{0.27, 0.27},
		{0.73, 0.27},
		{0.27, 0.73},
		{0.73, 0.73}
	};
	public static final float[] KITTEN_SLOT_YAWS = new float[]{
		-45.0F,
		45.0F,
		-135.0F,
		135.0F
	};

	public static double[] getKittenSlotOffset(int slotIndex) {
		int idx = Math.floorMod(slotIndex, KITTEN_SLOT_OFFSETS.length);
		return KITTEN_SLOT_OFFSETS[idx];
	}

	public static float getKittenSlotYaw(int slotIndex) {
		int idx = Math.floorMod(slotIndex, KITTEN_SLOT_YAWS.length);
		return KITTEN_SLOT_YAWS[idx];
	}

	public int getKittenNestSlotIndex(UUID kittenUuid) {
		return this.boundKittenUuids.indexOf(kittenUuid);
	}

	public List<UUID> getBoundKittenUuids() {
		return java.util.Collections.unmodifiableList(this.boundKittenUuids);
	}

	private void clearBindingRecordOnly(UUID expectedCatUuid) {
		if (expectedCatUuid.equals(this.boundCatUuid)) {
			this.boundCatUuid = null;
			this.boundCatName = "";
		}
		if (expectedCatUuid.equals(this.candidateCatUuid)) {
			this.candidateCatUuid = null;
			this.candidateCatName = "";
		}
		setChanged();
	}

	public void unbindCat() {
		if (this.level instanceof ServerLevel serverLevel) {
			if (this.boundCatUuid != null) {
				Entity entity = serverLevel.getEntity(this.boundCatUuid);
				if (entity instanceof Cat cat && this.worldPosition.equals(((LaowuCatAccess) cat).laowu$getBoundNestPos())) {
					((LaowuCatAccess) cat).laowu$setBoundNestPos(null);
					((LaowuCatAccess) cat).laowu$setRestingInNest(false);
				}
			}
			for (UUID kitId : this.boundKittenUuids) {
				Entity entity = serverLevel.getEntity(kitId);
				if (entity instanceof Cat kitten && this.worldPosition.equals(((LaowuCatAccess) kitten).laowu$getBoundNestPos())) {
					((LaowuCatAccess) kitten).laowu$setBoundNestPos(null);
					((LaowuCatAccess) kitten).laowu$setRestingInNest(false);
				}
			}
		}
		if (this.boundCatUuid != null && this.boundCatUuid.equals(this.candidateCatUuid)) {
			this.candidateCatUuid = null;
			this.candidateCatName = "";
		}
		this.boundCatUuid = null;
		this.boundCatName = "";
		this.boundKittenUuids.clear();
		setChanged();
	}

	public @Nullable UUID getBoundCatUuid() {
		return this.boundCatUuid;
	}

	public BoardNestEntry createBoardEntry(ServerLevel serverLevel) {
		Cat matchedUnbound = isUnboundIdleAdultNest()
			? matchUnboundNestsToCats(serverLevel, List.of(this), null).get(this.worldPosition)
			: null;
		return createBoardEntry(serverLevel, matchedUnbound, null);
	}

	public BoardNestEntry createBoardEntry(ServerLevel serverLevel, @Nullable Cat preMatchedUnboundCat) {
		return createBoardEntry(serverLevel, preMatchedUnboundCat, null);
	}

	/**
	 * Builds a live board summary for this nest using a globally deduplicated 1-to-1 unbound cat match
	 * and canonical range predicates ({@link CatNestMatcher}). When {@code viewerUuid} is non-null
	 * (player-opened Dispatch Board GUI), dispatch eligibility and displayed unbound candidates are
	 * strictly filtered to cats owned by {@code viewerUuid} so Board GUI, Cat Nest GUI, and actual
	 * dispatch execution ALWAYS agree 1-to-1!
	 */
	public BoardNestEntry createBoardEntry(
		ServerLevel serverLevel, @Nullable Cat preMatchedUnboundCat, @Nullable UUID viewerUuid
	) {
		int lootSlots = 0;
		for (int i = LOOT_START; i < TOTAL_SLOTS; i++) {
			if (!this.items.get(i).isEmpty()) {
				lootSlots++;
			}
		}
		ItemStack food = this.items.get(SLOT_FOOD);
		boolean foodOk = FoodBonusRegistry.isAcceptedExpeditionFood(food);
		int foodCount = food.isEmpty() ? 0 : food.getCount();
		int clusterSize = getConnectedClusterSize(serverLevel, this.worldPosition);

		// 1) Active expedition / departing
		if (this.expeditionActive || this.awaitingDeparture) {
			String name = this.activeCatName == null ? "" : this.activeCatName;
			String tempKey = !name.isEmpty() ? LaowuTemperament.tier(this.activeCatLaowuValue).translationKey() : "";
			int status = this.awaitingDeparture ? BoardNestEntry.STATUS_DEPARTING : BoardNestEntry.STATUS_AWAY;
			boolean otherOwn = viewerUuid != null && this.activeOwnerUuid != null && !viewerUuid.equals(this.activeOwnerUuid);
			String ownerName = resolveOwnerDisplayName(serverLevel, this.activeOwnerUuid, this.activeOwnerName);
			return new BoardNestEntry(
				this.worldPosition, name, tempKey, status, this.selectedTerrainId,
				this.remainingTicks, this.totalTicks, lootSlots, this.pendingLoot.size(),
				foodCount, foodOk, 0.0F, 0.0F, this.boundCatUuid != null,
				this.lastDiarySummary == null ? "" : this.lastDiarySummary, false, 0, "", otherOwn,
				ownerName, this.activeCatDuelWins, this.activeCatDuelLosses, clusterSize
			);
		}

		// 2) Kitten nursery nest (1..4 baby kittens sharing this nest — never dispatches adult expeditions!)
		if (!this.boundKittenUuids.isEmpty()) {
			int kitCount = this.boundKittenUuids.size();
			Cat firstLive = null;
			boolean anyResting = false;
			float hp = 0.0F;
			float maxHp = 0.0F;
			for (UUID kid : this.boundKittenUuids) {
				Entity e = serverLevel.getEntity(kid);
				if (e instanceof Cat k && k.isAlive()) {
					if (firstLive == null) {
						firstLive = k;
						hp = k.getHealth();
						maxHp = k.getMaxHealth();
					} else if (k.getHealth() < hp) {
						hp = k.getHealth();
						maxHp = k.getMaxHealth();
					}
					if (((LaowuCatAccess) k).laowu$isRestingInNest()) {
						anyResting = true;
					}
				}
			}
			String name = (kitCount == 1 && firstLive != null) ? LaowuCatNames.storedName(firstLive) : "";
			String tempKey = (kitCount == 1 && firstLive != null)
				? LaowuTemperament.tier(((LaowuCatAccess) firstLive).laowu$getLaowuValue()).translationKey()
				: "";
			String ownerName = (firstLive != null && firstLive.getOwnerReference() != null)
				? resolveOwnerDisplayName(serverLevel, firstLive.getOwnerReference().getUUID(), "")
				: "";
			int status = anyResting
				? BoardNestEntry.STATUS_RESTING
				: (hasLootWaiting() ? BoardNestEntry.STATUS_READY : BoardNestEntry.STATUS_KITTEN_NURSERY);
			return new BoardNestEntry(
				this.worldPosition, name, tempKey, status, this.selectedTerrainId,
				0, 0, lootSlots, this.pendingLoot.size(),
				foodCount, foodOk, hp, maxHp, true,
				this.lastDiarySummary == null ? "" : this.lastDiarySummary, false, kitCount, "", false,
				ownerName, 0, 0, clusterSize
			);
		}

		// 3) Dedicated 1-to-1 bound adult cat
		if (this.boundCatUuid != null) {
			Cat liveCat = null;
			Entity e = serverLevel.getEntity(this.boundCatUuid);
			if (e instanceof Cat c && c.isAlive() && !c.isBaby()) {
				liveCat = c;
			}
			String catName;
			int laowuVal;
			float hp = 0.0F;
			float maxHp = 0.0F;
			boolean canDispatch = false;
			boolean ownedByOther = false;
			String ownerName = this.boundOwnerName == null ? "" : this.boundOwnerName;
			int wins = 0;
			int losses = 0;
			if (liveCat != null) {
				catName = LaowuCatNames.storedName(liveCat);
				LaowuCatAccess liveAcc = (LaowuCatAccess) liveCat;
				laowuVal = liveAcc.laowu$getLaowuValue();
				wins = liveAcc.laowu$getDuelWins();
				losses = liveAcc.laowu$getDuelLosses();
				hp = liveCat.getHealth();
				maxHp = liveCat.getMaxHealth();
				this.boundCatName = catName;
				this.boundCatLaowu = laowuVal;
				UUID catOwner = liveCat.getOwnerReference() != null ? liveCat.getOwnerReference().getUUID() : null;
				ownerName = resolveOwnerDisplayName(serverLevel, catOwner, ownerName);
				if (!ownerName.isEmpty()) {
					this.boundOwnerName = ownerName;
				}
				ownedByOther = viewerUuid != null && (catOwner == null || !viewerUuid.equals(catOwner));
				canDispatch = isDispatchableAdultCat(liveCat, viewerUuid)
					&& CatNestMatcher.isBoundInRange(this.worldPosition, liveCat.getX(), liveCat.getY(), liveCat.getZ());
			} else {
				catName = this.boundCatName == null ? "" : this.boundCatName;
				laowuVal = this.boundCatLaowu;
			}
			int status;
			if (liveCat != null && (((LaowuCatAccess) liveCat).laowu$isInDuel() || ((LaowuCatAccess) liveCat).laowu$isChasing())) {
				status = BoardNestEntry.STATUS_DUELING;
			} else if (liveCat != null && ((LaowuCatAccess) liveCat).laowu$isRestingInNest()) {
				status = BoardNestEntry.STATUS_RESTING;
			} else if (hasLootWaiting()) {
				status = BoardNestEntry.STATUS_READY;
			} else {
				status = BoardNestEntry.STATUS_IDLE;
			}
			String tempKey = !catName.isEmpty() ? LaowuTemperament.tier(laowuVal).translationKey() : "";
			String targetUuid = canDispatch && liveCat != null ? liveCat.getUUID().toString() : "";
			return new BoardNestEntry(
				this.worldPosition, catName, tempKey, status, this.selectedTerrainId,
				0, 0, lootSlots, this.pendingLoot.size(),
				foodCount, foodOk, hp, maxHp, true,
				this.lastDiarySummary == null ? "" : this.lastDiarySummary, canDispatch, 0, targetUuid, ownedByOther,
				ownerName, wins, losses, clusterSize
			);
		}

		// 4) Unbound idle nest with a unique 1-to-1 matched nearby unbound adult cat
		if (preMatchedUnboundCat != null
			&& isDispatchableAdultCat(preMatchedUnboundCat, viewerUuid)
			&& CatNestMatcher.isUnboundInRange(this.worldPosition,
				preMatchedUnboundCat.getX(), preMatchedUnboundCat.getY(), preMatchedUnboundCat.getZ())) {
			String catName = LaowuCatNames.storedName(preMatchedUnboundCat);
			LaowuCatAccess acc = (LaowuCatAccess) preMatchedUnboundCat;
			int laowuVal = acc.laowu$getLaowuValue();
			UUID catOwner = preMatchedUnboundCat.getOwnerReference() != null ? preMatchedUnboundCat.getOwnerReference().getUUID() : null;
			String ownerName = resolveOwnerDisplayName(serverLevel, catOwner, "");
			int status;
			if (acc.laowu$isInDuel()) {
				status = BoardNestEntry.STATUS_DUELING;
			} else if (hasLootWaiting()) {
				status = BoardNestEntry.STATUS_READY;
			} else {
				status = BoardNestEntry.STATUS_IDLE;
			}
			return new BoardNestEntry(
				this.worldPosition, catName, LaowuTemperament.tier(laowuVal).translationKey(), status,
				this.selectedTerrainId, 0, 0, lootSlots, this.pendingLoot.size(),
				foodCount, foodOk, preMatchedUnboundCat.getHealth(), preMatchedUnboundCat.getMaxHealth(), false,
				this.lastDiarySummary == null ? "" : this.lastDiarySummary, true, 0,
				preMatchedUnboundCat.getUUID().toString(), false,
				ownerName, acc.laowu$getDuelWins(), acc.laowu$getDuelLosses(), clusterSize
			);
		}

		// 5) Truly empty unbound nest (NO eligible cat -> never clone another nest's cat or show stale cache!)
		int status = hasLootWaiting() ? BoardNestEntry.STATUS_READY : BoardNestEntry.STATUS_EMPTY;
		return new BoardNestEntry(
			this.worldPosition, "", "", status, this.selectedTerrainId,
			0, 0, lootSlots, this.pendingLoot.size(),
			foodCount, foodOk, 0.0F, 0.0F, false,
			this.lastDiarySummary == null ? "" : this.lastDiarySummary, false, 0, "", false,
			"", 0, 0, clusterSize
		);
	}

	/**
	 * Performs seed-independent globally deduplicated 1-to-1 matching between loaded unbound idle
	 * Cat Nests and unbound dispatchable adult cats by computing the EXACT connected-component
	 * closure of the bipartite range graph ({@link CatNestMatcher#isUnboundInRange}) starting from
	 * {@code seedNests} (never loads unloaded chunks).
	 * Because disjoint components share no nests or cats, single-nest queries (Cat Nest GUI /
	 * tryStartExpedition / cache validation) and multi-nest queries (Unified Dispatch Board) ALWAYS
	 * solve the EXACT same component domain and produce identical 1-to-1 assignments even across
	 * multi-chunk chains!
	 */
	public static Map<BlockPos, Cat> matchUnboundNestsToCats(
		ServerLevel serverLevel,
		Collection<CatNestBlockEntity> seedNests,
		@Nullable UUID ownerUuidFilter
	) {
		if (seedNests.isEmpty()) {
			return Map.of();
		}
		Map<BlockPos, CatNestBlockEntity> visitedNests = new LinkedHashMap<>();
		ArrayDeque<CatNestBlockEntity> nestQueue = new ArrayDeque<>();
		for (CatNestBlockEntity seed : seedNests) {
			if (seed != null && !seed.isRemoved() && seed.isUnboundIdleAdultNest()) {
				BlockPos pos = seed.getBlockPos().immutable();
				if (visitedNests.putIfAbsent(pos, seed) == null) {
					nestQueue.add(seed);
				}
			}
		}
		if (nestQueue.isEmpty()) {
			return Map.of();
		}

		Map<UUID, Cat> visitedCats = new LinkedHashMap<>();
		Map<Long, List<CatNestBlockEntity>> chunkNestCache = new HashMap<>();
		final double catPadXZ = CatNestMatcher.UNBOUND_RANGE_XZ + 0.5;
		final double catPadY = CatNestMatcher.UNBOUND_RANGE_Y + 0.5;
		final double nestChunkPad = CatNestMatcher.UNBOUND_RANGE_XZ + 1.0;

		while (!nestQueue.isEmpty()) {
			CatNestBlockEntity nest = nestQueue.poll();
			BlockPos np = nest.getBlockPos();
			double cx0 = np.getX() + 0.5;
			double cy0 = np.getY() + 0.5;
			double cz0 = np.getZ() + 0.5;
			AABB catBox = new AABB(
				cx0 - catPadXZ, cy0 - catPadY, cz0 - catPadXZ,
				cx0 + catPadXZ, cy0 + catPadY, cz0 + catPadXZ
			);
			List<Cat> nearbyCats = serverLevel.getEntitiesOfClass(Cat.class, catBox, c ->
				isDispatchableAdultCat(c, ownerUuidFilter)
					&& ((LaowuCatAccess) c).laowu$getBoundNestPos() == null
					&& CatNestMatcher.isUnboundInRange(np, c.getX(), c.getY(), c.getZ())
			);
			for (Cat cat : nearbyCats) {
				if (visitedCats.putIfAbsent(cat.getUUID(), cat) != null) {
					continue;
				}
				int minCx = Mth.floor(cat.getX() - nestChunkPad) >> 4;
				int maxCx = Mth.floor(cat.getX() + nestChunkPad) >> 4;
				int minCz = Mth.floor(cat.getZ() - nestChunkPad) >> 4;
				int maxCz = Mth.floor(cat.getZ() + nestChunkPad) >> 4;
				for (int cx = minCx; cx <= maxCx; cx++) {
					for (int cz = minCz; cz <= maxCz; cz++) {
						long ck = (((long) cx) << 32) ^ (cz & 0xFFFFFFFFL);
						List<CatNestBlockEntity> chunkNests = chunkNestCache.get(ck);
						if (chunkNests == null) {
							LevelChunk chunk = serverLevel.getChunkSource().getChunkNow(cx, cz);
							if (chunk == null) {
								chunkNests = List.of();
							} else {
								List<CatNestBlockEntity> found = null;
								for (BlockEntity be : chunk.getBlockEntities().values()) {
									if (be instanceof CatNestBlockEntity candidate && !candidate.isRemoved()
										&& candidate.isUnboundIdleAdultNest()) {
										if (found == null) {
											found = new ArrayList<>();
										}
										found.add(candidate);
									}
								}
								chunkNests = found != null ? found : List.of();
							}
							chunkNestCache.put(ck, chunkNests);
						}
						for (CatNestBlockEntity other : chunkNests) {
							BlockPos otherPos = other.getBlockPos();
							if (!visitedNests.containsKey(otherPos)
								&& CatNestMatcher.isUnboundInRange(otherPos, cat.getX(), cat.getY(), cat.getZ())) {
								BlockPos imm = otherPos.immutable();
								visitedNests.put(imm, other);
								nestQueue.add(other);
							}
						}
					}
				}
			}
		}

		if (visitedCats.isEmpty()) {
			return Map.of();
		}

		List<CatNestMatcher.UnboundNestSlot> slots = new ArrayList<>(visitedNests.size());
		for (Map.Entry<BlockPos, CatNestBlockEntity> entry : visitedNests.entrySet()) {
			slots.add(new CatNestMatcher.UnboundNestSlot(entry.getKey(), entry.getValue().hasValidFood()));
		}
		List<CatNestMatcher.UnboundCatCandidate> candidates = new ArrayList<>(visitedCats.size());
		for (Cat c : visitedCats.values()) {
			candidates.add(new CatNestMatcher.UnboundCatCandidate(c.getUUID(), c.getX(), c.getY(), c.getZ()));
		}

		Map<BlockPos, UUID> matchedIds = CatNestMatcher.matchOneToOne(slots, candidates);
		if (matchedIds.isEmpty()) {
			return Map.of();
		}
		Map<BlockPos, Cat> matchedCats = new HashMap<>(matchedIds.size());
		for (Map.Entry<BlockPos, UUID> entry : matchedIds.entrySet()) {
			Cat c = visitedCats.get(entry.getValue());
			if (c != null) {
				matchedCats.put(entry.getKey(), c);
			}
		}
		return matchedCats;
	}

	private static boolean isDispatchableAdultCat(Cat cat, @Nullable UUID ownerUuid) {
		if (!cat.isAlive() || cat.isBaby() || !cat.isTame()) {
			return false;
		}
		if (ownerUuid != null) {
			UUID catOwner = cat.getOwnerReference() != null ? cat.getOwnerReference().getUUID() : null;
			if (!ownerUuid.equals(catOwner)) {
				return false;
			}
		}
		LaowuCatAccess access = (LaowuCatAccess) cat;
		return !access.laowu$isCarried() && !access.laowu$isDeparting()
			&& !access.laowu$isBusyInLockedFight() && !access.laowu$isInDuel() && !access.laowu$isChasing();
	}

	public void rememberCandidateCat(Cat cat) {
		if (!isDispatchableAdultCat(cat, null)) {
			return;
		}
		this.candidateCatUuid = cat.getUUID();
		this.candidateCatName = LaowuCatNames.storedName(cat);
		this.candidateCatLaowu = ((LaowuCatAccess) cat).laowu$getLaowuValue();
	}

	public void refreshCandidateCat(Player player) {
		if (this.level == null) {
			return;
		}
		if (this.level instanceof ServerLevel serverLevel && this.boundCatUuid != null
			&& serverLevel.getEntity(this.boundCatUuid) instanceof Cat boundCat && boundCat.isAlive()) {
			String liveName = LaowuCatNames.storedName(boundCat);
			int liveLaowu = ((LaowuCatAccess) boundCat).laowu$getLaowuValue();
			if (!liveName.equals(this.boundCatName) || liveLaowu != this.boundCatLaowu) {
				this.boundCatName = liveName;
				this.boundCatLaowu = liveLaowu;
				setChanged();
			}
		}
		Cat found = findEligibleCat(this.level, player.getUUID());
		if (found != null) {
			rememberCandidateCat(found);
		} else if (!this.expeditionActive && !this.awaitingDeparture) {
			this.candidateCatUuid = null;
			this.candidateCatName = "";
		}
	}

	@Nullable
	private Cat findEligibleCat(Level level, @Nullable UUID ownerUuid) {
		// Kitten nursery nests never hijack or mix with adult expeditions
		if (!this.boundKittenUuids.isEmpty()) {
			return null;
		}
		// 1) If this nest is bound to a specific adult cat, strongly honor that 1-to-1 ownership
		if (this.boundCatUuid != null && level instanceof ServerLevel serverLevel) {
			Entity bound = serverLevel.getEntity(this.boundCatUuid);
			if (bound instanceof Cat cat && cat.isAlive()) {
				if (isDispatchableAdultCat(cat, ownerUuid)
					&& CatNestMatcher.isBoundInRange(this.worldPosition, cat.getX(), cat.getY(), cat.getZ())) {
					return cat;
				}
				// Bound cat is alive elsewhere/carried/other-owner/out of range -> do NOT steal another cat silently
				return null;
			}
		}
		// 2) Otherwise use globally deduplicated 1-to-1 matching across nearby unbound idle nests
		//    with the EXACT same range & owner filter as the Dispatch Board GUI!
		if (level instanceof ServerLevel serverLevel) {
			return matchUnboundNestsToCats(serverLevel, List.of(this), ownerUuid).get(this.worldPosition);
		}
		return null;
	}

	@Nullable
	public static CatNestBlockEntity findNearestNestForCat(Level level, Cat cat, int radius) {
		LaowuCatAccess access = (LaowuCatAccess) cat;
		BlockPos center = cat.blockPosition();

		// Check if cat's existing bound nest is loaded and still genuinely owns this cat
		CatNestBlockEntity validOwnedBound = null;
		double ownedDistSqr = Double.MAX_VALUE;
		BlockPos bound = access.laowu$getBoundNestPos();
		if (bound != null && level.isLoaded(bound)
			&& level.getBlockEntity(bound) instanceof CatNestBlockEntity boundNest
			&& cat.getUUID().equals(boundNest.getBoundCatUuid())) {
			validOwnedBound = boundNest;
			ownedDistSqr = bound.distSqr(center);
		}

		// Scan nearby bindable idle nests (prefer unbound idle nests over displacing another cat's idle nest,
		// and NEVER select a nest currently away/departing for another cat!)
		CatNestBlockEntity bestUnbound = null;
		double bestUnboundDist = Double.MAX_VALUE;
		CatNestBlockEntity bestAnyBindable = null;
		double bestAnyDist = Double.MAX_VALUE;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -3, -radius), center.offset(radius, 3, radius))) {
			if (!level.isLoaded(pos)) {
				continue;
			}
			if (level.getBlockEntity(pos) instanceof CatNestBlockEntity nest && nest.canBindCat(cat)) {
				double d2 = pos.distSqr(center);
				if (nest.boundCatUuid == null && d2 < bestUnboundDist) {
					bestUnboundDist = d2;
					bestUnbound = nest;
				}
				if (d2 < bestAnyDist) {
					bestAnyDist = d2;
					bestAnyBindable = nest;
				}
			}
		}

		if (validOwnedBound != null) {
			// If the player walked this cat right onto a closer UNBOUND idle nest (<= 2.5 blocks), allow moving homes cleanly!
			if (bestUnbound != null && bestUnbound != validOwnedBound
				&& bestUnboundDist <= 6.25 && bestUnboundDist < ownedDistSqr
				&& !validOwnedBound.expeditionActive && !validOwnedBound.awaitingDeparture) {
				return bestUnbound;
			}
			if (bound.closerThan(center, radius + 4)) {
				return validOwnedBound;
			}
		}

		return bestUnbound != null ? bestUnbound : bestAnyBindable;
	}

	public CatNestSyncData createSyncData() {
		return createSyncData(null);
	}

	/**
	 * Computes live GUI sync data for {@code viewer} (or global fallback when {@code viewer == null}).
	 * When {@code viewer} is non-null, candidate resolution runs directly for {@code viewer.getUUID()}
	 * using the EXACT same {@link CatNestMatcher} range & owner rules as Dispatch Board GUI and
	 * {@link #tryStartExpedition}, guaranteeing 100% agreement between both UIs and dispatch execution!
	 */
	public CatNestSyncData createSyncData(@Nullable Player viewer) {
		boolean active = this.expeditionActive || this.awaitingDeparture;
		boolean hasBoundAdult = this.boundCatUuid != null;
		int kittenCount = this.boundKittenUuids.size();
		int clusterSize = this.level != null ? getConnectedClusterSize(this.level, this.worldPosition) : 1;

		if (active) {
			String name = this.activeCatName == null ? "" : this.activeCatName;
			String tempKey = LaowuTemperament.tier(this.activeCatLaowuValue).translationKey();
			boolean otherOwn = viewer != null && this.activeOwnerUuid != null && !viewer.getUUID().equals(this.activeOwnerUuid);
			return new CatNestSyncData(
				this.worldPosition, this.expeditionActive, this.awaitingDeparture,
				this.selectedTerrainId, this.remainingTicks, this.totalTicks, this.pendingLoot.size(),
				true, name, tempKey,
				this.lastDiarySummary == null ? "" : this.lastDiarySummary,
				ConvertTableCompat.isConvertTableLoaded(), ConvertTableCompat.isFarmersDelightLoaded(),
				hasBoundAdult, kittenCount, "", otherOwn,
				this.activeCatDuelWins, this.activeCatDuelLosses, clusterSize
			);
		}

		String displayName = "";
		int laowuVal = 50;
		boolean hasCat = false;
		String targetUuid = "";
		boolean ownedByOther = false;
		int duelWins = 0;
		int duelLosses = 0;

		if (this.level instanceof ServerLevel sl) {
			if (viewer != null) {
				Cat eligible = findEligibleCat(sl, viewer.getUUID());
				if (eligible != null) {
					hasCat = true;
					displayName = LaowuCatNames.storedName(eligible);
					LaowuCatAccess eligAcc = (LaowuCatAccess) eligible;
					laowuVal = eligAcc.laowu$getLaowuValue();
					duelWins = eligAcc.laowu$getDuelWins();
					duelLosses = eligAcc.laowu$getDuelLosses();
					targetUuid = eligible.getUUID().toString();
					if (eligible.getUUID().equals(this.boundCatUuid)) {
						this.boundCatName = displayName;
						this.boundCatLaowu = laowuVal;
					}
					rememberCandidateCat(eligible);
				} else if (hasBoundAdult) {
					Entity bound = sl.getEntity(this.boundCatUuid);
					if (bound instanceof Cat live && live.isAlive() && !live.isBaby()) {
						displayName = LaowuCatNames.storedName(live);
						LaowuCatAccess liveAcc = (LaowuCatAccess) live;
						laowuVal = liveAcc.laowu$getLaowuValue();
						duelWins = liveAcc.laowu$getDuelWins();
						duelLosses = liveAcc.laowu$getDuelLosses();
						this.boundCatName = displayName;
						this.boundCatLaowu = laowuVal;
						UUID catOwner = live.getOwnerReference() != null ? live.getOwnerReference().getUUID() : null;
						ownedByOther = (catOwner == null || !viewer.getUUID().equals(catOwner));
					} else {
						displayName = this.boundCatName == null ? "" : this.boundCatName;
						laowuVal = this.boundCatLaowu;
					}
				}
			} else {
				validateOrClearCandidateCache(sl);
				UUID liveId = this.candidateCatUuid != null ? this.candidateCatUuid : this.boundCatUuid;
				if (liveId != null && sl.getEntity(liveId) instanceof Cat live && live.isAlive() && !live.isBaby()) {
					displayName = LaowuCatNames.storedName(live);
					LaowuCatAccess liveAcc = (LaowuCatAccess) live;
					laowuVal = liveAcc.laowu$getLaowuValue();
					duelWins = liveAcc.laowu$getDuelWins();
					duelLosses = liveAcc.laowu$getDuelLosses();
					if (liveId.equals(this.boundCatUuid)) {
						this.boundCatName = displayName;
						this.boundCatLaowu = laowuVal;
					}
					if (liveId.equals(this.candidateCatUuid)) {
						this.candidateCatName = displayName;
						this.candidateCatLaowu = laowuVal;
					}
				} else if (this.candidateCatUuid == null && hasBoundAdult) {
					displayName = this.boundCatName == null ? "" : this.boundCatName;
					laowuVal = this.boundCatLaowu;
				}
				hasCat = this.candidateCatUuid != null;
				targetUuid = hasCat ? this.candidateCatUuid.toString() : "";
			}
		}

		String tempKey = (hasCat || hasBoundAdult) && !displayName.isEmpty()
			? LaowuTemperament.tier(laowuVal).translationKey()
			: "";
		return new CatNestSyncData(
			this.worldPosition,
			false,
			false,
			this.selectedTerrainId,
			this.remainingTicks,
			this.totalTicks,
			this.pendingLoot.size(),
			hasCat,
			(hasCat || hasBoundAdult) ? displayName : "",
			tempKey,
			this.lastDiarySummary == null ? "" : this.lastDiarySummary,
			ConvertTableCompat.isConvertTableLoaded(),
			ConvertTableCompat.isFarmersDelightLoaded(),
			hasBoundAdult,
			kittenCount,
			targetUuid,
			ownedByOther,
			duelWins,
			duelLosses,
			clusterSize
		);
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		// Safety guarantee: breaking a nest NEVER loses an away cat, reserved ration, or queued overflow loot!
		if (this.level instanceof ServerLevel serverLevel) {
			if (this.awaitingDeparture) {
				cancelPendingDepartureAndRefund(serverLevel, null);
			} else if (this.expeditionActive) {
				recallEarly(null);
			}
			// Always clear bidirectional Cat <-> Nest binding when this nest is broken!
			unbindCat();
			Containers.dropContents(serverLevel, pos, this);
			for (ItemStack queued : this.pendingLoot) {
				if (!queued.isEmpty()) {
					Containers.dropItemStack(serverLevel, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, queued);
				}
			}
			this.pendingLoot.clear();
		}
		super.preRemoveSideEffects(pos, state);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		ContainerHelper.saveAllItems(output, this.items);
		output.putBoolean("ExpeditionActive", this.expeditionActive);
		output.putBoolean("AwaitingDeparture", this.awaitingDeparture);
		output.putInt("DepartureTimeoutTicks", this.departureTimeoutTicks);
		output.putInt("SelectedTerrain", this.selectedTerrainId);
		output.putInt("RemainingTicks", this.remainingTicks);
		output.putInt("TotalTicks", this.totalTicks);
		output.putString("ActiveFoodId", this.activeFoodId);
		output.putString("ActiveFoodItemId", this.activeFoodItemId);
		output.putString("ActiveFoodCustomName", this.activeFoodCustomName);
		output.putString("ActiveFoodDisplay", this.activeFoodDisplay);
		if (this.activeFoodEffect.isValid()) {
			this.activeFoodEffect.save(output.child("ActiveFoodEffect"));
		}
		if (!this.consumedFoodSnapshot.isEmpty()) {
			output.store("ConsumedFoodSnapshot", ItemStack.CODEC, this.consumedFoodSnapshot);
		}
		output.putInt("ActiveCatLaowu", this.activeCatLaowuValue);
		output.putString("ActiveCatName", this.activeCatName);
		output.putInt("ActiveCatWins", this.activeCatDuelWins);
		output.putInt("ActiveCatLosses", this.activeCatDuelLosses);
		output.putString("ActiveCatLastRival", this.activeCatLastRival == null ? "" : this.activeCatLastRival);
		output.putString("ActiveOwnerName", this.activeOwnerName == null ? "" : this.activeOwnerName);
		output.putString("BoundOwnerName", this.boundOwnerName == null ? "" : this.boundOwnerName);
		output.putString("LastDiarySummary", this.lastDiarySummary);
		if (this.activeOwnerUuid != null) {
			output.putString("ActiveOwnerUuid", this.activeOwnerUuid.toString());
		}
		if (this.departingCatUuid != null) {
			output.putString("DepartingCatUuid", this.departingCatUuid.toString());
		}
		if (this.boundCatUuid != null) {
			output.putString("BoundCatUuid", this.boundCatUuid.toString());
			output.putString("BoundCatName", this.boundCatName == null ? "" : this.boundCatName);
			output.putInt("BoundCatLaowu", this.boundCatLaowu);
		}
		output.putInt("BoundKittenCount", this.boundKittenUuids.size());
		for (int i = 0; i < this.boundKittenUuids.size(); i++) {
			output.putString("BoundKitten" + i, this.boundKittenUuids.get(i).toString());
		}
		if (this.storedCatNbt != null) {
			output.store("StoredCatNbt", CompoundTag.CODEC, this.storedCatNbt);
		}
		if (!this.pendingLoot.isEmpty()) {
			ValueOutput.TypedOutputList<ItemStack> pendingOut = output.list("PendingLoot", ItemStack.CODEC);
			for (ItemStack stack : this.pendingLoot) {
				if (!stack.isEmpty()) {
					pendingOut.add(stack);
				}
			}
		}
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		this.items.clear();
		ContainerHelper.loadAllItems(input, this.items);
		this.expeditionActive = input.getBooleanOr("ExpeditionActive", false);
		this.awaitingDeparture = input.getBooleanOr("AwaitingDeparture", false);
		this.departureTimeoutTicks = input.getIntOr("DepartureTimeoutTicks", 0);
		this.selectedTerrainId = input.getIntOr("SelectedTerrain", ExpeditionTerrain.LOWLAND.id());
		this.remainingTicks = input.getIntOr("RemainingTicks", 0);
		this.totalTicks = input.getIntOr("TotalTicks", 0);
		this.activeFoodId = input.getStringOr("ActiveFoodId", "");
		this.activeFoodItemId = input.getStringOr("ActiveFoodItemId", "");
		this.activeFoodCustomName = input.getStringOr("ActiveFoodCustomName", "");
		this.activeFoodDisplay = input.getStringOr("ActiveFoodDisplay", "");
		Optional<ValueInput> foodChild = input.child("ActiveFoodEffect");
		if (foodChild.isPresent()) {
			this.activeFoodEffect = FoodEffect.load(foodChild.get());
		} else {
			this.activeFoodEffect = FoodBonusRegistry.resolveById(this.activeFoodId);
		}
		this.consumedFoodSnapshot = input.read("ConsumedFoodSnapshot", ItemStack.CODEC).orElse(ItemStack.EMPTY);
		this.activeCatLaowuValue = input.getIntOr("ActiveCatLaowu", 50);
		this.activeCatName = input.getStringOr("ActiveCatName", "");
		this.activeCatDuelWins = input.getIntOr("ActiveCatWins", 0);
		this.activeCatDuelLosses = input.getIntOr("ActiveCatLosses", 0);
		this.activeCatLastRival = input.getStringOr("ActiveCatLastRival", "");
		this.activeOwnerName = input.getStringOr("ActiveOwnerName", "");
		this.boundOwnerName = input.getStringOr("BoundOwnerName", "");
		this.lastDiarySummary = input.getStringOr("LastDiarySummary", "");

		this.activeOwnerUuid = parseUuid(input.getStringOr("ActiveOwnerUuid", ""));
		this.departingCatUuid = parseUuid(input.getStringOr("DepartingCatUuid", ""));
		this.boundCatUuid = parseUuid(input.getStringOr("BoundCatUuid", ""));
		this.boundCatName = input.getStringOr("BoundCatName", "");
		this.boundCatLaowu = input.getIntOr("BoundCatLaowu", 50);
		this.boundKittenUuids.clear();
		int kitCount = Math.min(MAX_BOUND_KITTENS, Math.max(0, input.getIntOr("BoundKittenCount", 0)));
		for (int i = 0; i < kitCount; i++) {
			UUID kid = parseUuid(input.getStringOr("BoundKitten" + i, ""));
			if (kid != null && !this.boundKittenUuids.contains(kid)) {
				this.boundKittenUuids.add(kid);
			}
		}
		this.storedCatNbt = input.read("StoredCatNbt", CompoundTag.CODEC).orElse(null);

		this.pendingLoot.clear();
		for (ItemStack queued : input.listOrEmpty("PendingLoot", ItemStack.CODEC)) {
			if (!queued.isEmpty()) {
				this.pendingLoot.add(queued);
			}
		}
	}

	@Nullable
	private static UUID parseUuid(String raw) {
		if (raw == null || raw.isEmpty()) {
			return null;
		}
		try {
			return UUID.fromString(raw);
		} catch (IllegalArgumentException ignored) {
			return null;
		}
	}

	// ======================== ExtendedMenuProvider ========================

	@Override
	public Component getDisplayName() {
		return Component.translatable("block.laowu.cat_nest");
	}

	@Override
	public CatNestSyncData getScreenOpeningData(ServerPlayer player) {
		refreshCandidateCat(player);
		return createSyncData(player);
	}

	@Override
	public AbstractContainerMenu createMenu(int syncId, Inventory playerInv, Player player) {
		return new CatNestMenu(syncId, playerInv, this, createSyncData(player));
	}

	// ======================== WorldlyContainer (Hopper & ConvertTable Rod Compatible!) ========================

	@Override
	public int[] getSlotsForFace(Direction side) {
		return side == Direction.UP ? TOP_SLOTS : OUTPUT_SLOTS;
	}

	@Override
	public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
		return slot == SLOT_FOOD && side == Direction.UP && FoodBonusRegistry.isAcceptedExpeditionFood(stack);
	}

	@Override
	public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
		return slot >= LOOT_START && slot < TOTAL_SLOTS;
	}

	@Override
	public int getContainerSize() {
		return TOTAL_SLOTS;
	}

	@Override
	public boolean isEmpty() {
		for (ItemStack stack : this.items) {
			if (!stack.isEmpty()) {
				return false;
			}
		}
		return this.pendingLoot.isEmpty();
	}

	@Override
	public ItemStack getItem(int slot) {
		return this.items.get(slot);
	}

	@Override
	public ItemStack removeItem(int slot, int amount) {
		ItemStack removed = ContainerHelper.removeItem(this.items, slot, amount);
		if (!removed.isEmpty()) {
			// Do NOT drain pendingLoot synchronously here: vanilla hoppers (and external transfer handlers)
			// speculatively call removeItem() and roll back via setCount()/setItem() if insertion fails.
			// PendingLoot is safely drained on the next independent serverTick() after transactions commit.
			setChanged();
			if (this.level != null && !this.level.isClientSide()) {
				syncBlockState(this.level, this.worldPosition, this.getBlockState());
			}
		}
		return removed;
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		return ContainerHelper.takeItem(this.items, slot);
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		this.items.set(slot, stack);
		if (!stack.isEmpty() && stack.getCount() > this.getMaxStackSize(stack)) {
			stack.setCount(this.getMaxStackSize(stack));
		}
		setChanged();
		if (this.level != null && !this.level.isClientSide()) {
			syncBlockState(this.level, this.worldPosition, this.getBlockState());
		}
	}

	@Override
	public boolean stillValid(Player player) {
		if (this.level == null || this.level.getBlockEntity(this.worldPosition) != this) {
			return false;
		}
		return player.distanceToSqr(this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 0.5, this.worldPosition.getZ() + 0.5) <= 64.0;
	}

	@Override
	public void clearContent() {
		this.items.clear();
		this.pendingLoot.clear();
		setChanged();
	}

	public boolean isExpeditionActive() {
		return expeditionActive;
	}

	public boolean isAwaitingDeparture() {
		return awaitingDeparture;
	}

	public int getRemainingTicks() {
		return remainingTicks;
	}

	public int getTotalTicks() {
		return totalTicks;
	}

	public int getSelectedTerrainId() {
		return selectedTerrainId;
	}

	public int getPendingLootCount() {
		return pendingLoot.size();
	}

	/** Returns defensive copies of currently queued overflow stacks in priority order (diary first). */
	public List<ItemStack> getPendingLootSnapshot() {
		List<ItemStack> copy = new ArrayList<>(this.pendingLoot.size());
		for (ItemStack stack : this.pendingLoot) {
			if (!stack.isEmpty()) {
				copy.add(stack.copy());
			}
		}
		return copy;
	}

	public FoodEffect getActiveFoodEffect() {
		return activeFoodEffect;
	}

	public @Nullable UUID getDepartingCatUuid() {
		return departingCatUuid;
	}
}
