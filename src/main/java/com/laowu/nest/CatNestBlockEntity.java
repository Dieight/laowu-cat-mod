package com.laowu.nest;

import com.laowu.LaowuBlocksAndItems;
import com.laowu.LaowuMod;
import com.laowu.LaowuSounds;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.cat.LaowuTemperament;
import com.laowu.expedition.ConvertTableCompat;
import com.laowu.expedition.ExpeditionDiaryBuilder;
import com.laowu.expedition.ExpeditionLootGenerator;
import com.laowu.expedition.ExpeditionTerrain;
import com.laowu.expedition.FoodBonusRegistry;
import com.laowu.expedition.FoodEffect;
import com.laowu.network.LaowuNetworking;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.WorldlyContainer;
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

	// Expedition state
	private boolean expeditionActive;
	private boolean awaitingDeparture;
	private int selectedTerrainId = ExpeditionTerrain.LOWLAND.id();
	private int remainingTicks;
	private int totalTicks;
	private String activeFoodId = "";
	private String activeFoodDisplay = "";
	private int activeCatLaowuValue = 50;
	private String activeCatName = "";
	@Nullable
	private UUID activeOwnerUuid;
	@Nullable
	private UUID departingCatUuid;
	private int departureTimeoutTicks;
	@Nullable
	private CompoundTag storedCatNbt;
	private String lastDiarySummary = "";

	// Cached nearby candidate cat info for GUI display when idle
	@Nullable
	private UUID candidateCatUuid;
	private String candidateCatName = "";
	private int candidateCatLaowu = 50;

	public CatNestBlockEntity(BlockPos pos, BlockState state) {
		super(LaowuBlocksAndItems.CAT_NEST_BE, pos, state);
	}

	public static void serverTick(Level level, BlockPos pos, BlockState state, CatNestBlockEntity nest) {
		if (!(level instanceof ServerLevel serverLevel)) {
			return;
		}

		// Guard against a departing cat getting stuck or removed before reaching finishDeparture
		if (nest.awaitingDeparture) {
			nest.departureTimeoutTicks--;
			if (nest.departureTimeoutTicks <= 0) {
				nest.awaitingDeparture = false;
				nest.departingCatUuid = null;
				nest.syncBlockState(serverLevel, pos, state);
				nest.setChanged();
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
				nest.completeExpedition(serverLevel, false);
			}
		}
	}

	/**
	 * Attempts to launch an expedition with a nearby tamed cat owned by {@code player},
	 * consuming 1 food item from {@link #SLOT_FOOD} and keeping {@link #SLOT_KEEPSAKE} untouched.
	 */
	public boolean tryStartExpedition(ServerPlayer player, ExpeditionTerrain terrain) {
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

		Cat cat = findEligibleCat(serverLevel, player);
		if (cat == null) {
			player.sendOverlayMessage(Component.translatable("laowu.nest.msg.no_cat").withStyle(ChatFormatting.RED));
			return false;
		}

		LaowuCatAccess access = (LaowuCatAccess) cat;
		int laowuVal = access.laowu$getLaowuValue();
		int duration = food.effectiveDurationTicks(terrain, laowuVal, LaowuTemperament.expeditionSpeedMultiplier(laowuVal));

		// Consume 1 ration (returning bowl/bottle container remainder if present)
		ItemStackTemplate remainder = foodStack.getItem().getCraftingRemainder();
		this.activeFoodId = food.foodId();
		this.activeFoodDisplay = foodStack.getHoverName().getString();
		foodStack.shrink(1);
		if (remainder != null) {
			insertLootOrDrop(serverLevel, remainder.create());
		}

		this.selectedTerrainId = terrain.id();
		this.totalTicks = duration;
		this.remainingTicks = duration;
		this.activeCatLaowuValue = laowuVal;
		this.activeCatName = cat.hasCustomName() ? cat.getCustomName().getString() : Component.translatable("laowu.default_cat_name").getString();
		this.activeOwnerUuid = player.getUUID();
		this.departingCatUuid = cat.getUUID();
		this.awaitingDeparture = true;
		this.departureTimeoutTicks = 100; // generous 5s window for the 2s walk-off animation

		if (food.provokeFood()) {
			access.laowu$adjustLaowuValue(food.laowuDelta());
			this.activeCatLaowuValue = access.laowu$getLaowuValue();
			access.laowu$performHiss(player, false);
		}
		access.laowu$beginExpeditionDeparture(this.worldPosition);

		syncBlockState(serverLevel, this.worldPosition, this.getBlockState());
		setChanged();
		LaowuNetworking.syncNestToPlayer(player, createSyncData());
		player.sendOverlayMessage(Component.translatable("laowu.nest.msg.departed",
			this.activeCatName, Component.translatable(terrain.titleTranslationKey())).withStyle(ChatFormatting.GREEN));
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
		this.awaitingDeparture = false;
		this.departingCatUuid = null;
		this.expeditionActive = true;
		syncBlockState(serverLevel, this.worldPosition, this.getBlockState());
		setChanged();
		return true;
	}

	/**
	 * Recalls the cat early (no expedition loot, but returns the cat safely immediately).
	 */
	public boolean recallEarly(@Nullable ServerPlayer requester) {
		if (!(this.level instanceof ServerLevel serverLevel)) {
			return false;
		}
		if (this.awaitingDeparture && this.departingCatUuid != null) {
			if (serverLevel.getEntity(this.departingCatUuid) instanceof Cat departing) {
				((LaowuCatAccess) departing).laowu$cancelDeparture();
			}
			this.awaitingDeparture = false;
			this.departingCatUuid = null;
			syncBlockState(serverLevel, this.worldPosition, this.getBlockState());
			setChanged();
			if (requester != null) {
				LaowuNetworking.syncNestToPlayer(requester, createSyncData());
			}
			return true;
		}
		if (!this.expeditionActive) {
			return false;
		}
		completeExpedition(serverLevel, true);
		if (requester != null) {
			LaowuNetworking.syncNestToPlayer(requester, createSyncData());
		}
		return true;
	}

	/** Forces immediate completion (for testing and /laowu finish_nest command). */
	public boolean forceCompleteNow() {
		if (!(this.level instanceof ServerLevel serverLevel)) {
			return false;
		}
		if (this.awaitingDeparture && this.departingCatUuid != null) {
			if (serverLevel.getEntity(this.departingCatUuid) instanceof Cat departing) {
				acceptDepartingCat(departing);
				departing.remove(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
			}
		}
		if (!this.expeditionActive) {
			return false;
		}
		completeExpedition(serverLevel, false);
		return true;
	}

	private void completeExpedition(ServerLevel serverLevel, boolean cancelledEarly) {
		ExpeditionTerrain terrain = ExpeditionTerrain.byId(this.selectedTerrainId);
		FoodEffect food = FoodBonusRegistry.lookupById(this.activeFoodId);
		if (food == null) {
			food = new FoodEffect(this.activeFoodId, 0.9F, 1, 0.08F, 0, null, 0.0F, "laowu.food.generic", false, false);
		}

		ExpeditionLootGenerator.ExpeditionOutcome outcome = null;
		if (!cancelledEarly) {
			ItemStack keepsake = this.items.get(SLOT_KEEPSAKE);
			outcome = ExpeditionLootGenerator.generate(terrain, food, this.activeCatLaowuValue, keepsake, serverLevel.getRandom());
			for (ItemStack drop : outcome.loot()) {
				insertLootOrDrop(serverLevel, drop);
			}
			ItemStack diary = ExpeditionDiaryBuilder.createDiary(
				this.activeCatName,
				this.activeCatLaowuValue,
				terrain,
				this.activeFoodDisplay.isEmpty() ? "小干粮" : this.activeFoodDisplay,
				outcome
			);
			insertLootOrDrop(serverLevel, diary);
			this.lastDiarySummary = outcome.diaryEvents().isEmpty() ? "" : outcome.diaryEvents().get(outcome.diaryEvents().size() - 1);
		}

		// Restore the cat right beside/atop its cozy nest!
		Cat restored = restoreStoredCat(serverLevel, outcome != null ? outcome.laowuDeltaApplied() : 0);
		if (restored != null) {
			this.candidateCatUuid = restored.getUUID();
			this.candidateCatName = this.activeCatName;
			this.candidateCatLaowu = ((LaowuCatAccess) restored).laowu$getLaowuValue();
		}

		serverLevel.playSound(null, this.worldPosition, LaowuSounds.CAT_RETURN_PURR, SoundSource.NEUTRAL, 1.0F, 1.0F);
		serverLevel.sendParticles(ParticleTypes.HEART,
			this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 0.9, this.worldPosition.getZ() + 0.5,
			6, 0.35, 0.25, 0.35, 0.02);

		if (this.activeOwnerUuid != null && serverLevel.getPlayerByUUID(this.activeOwnerUuid) instanceof ServerPlayer owner) {
			Component msg = cancelledEarly
				? Component.translatable("laowu.nest.msg.recalled", this.activeCatName).withStyle(ChatFormatting.YELLOW)
				: Component.translatable("laowu.nest.msg.returned", this.activeCatName, Component.translatable(terrain.titleTranslationKey())).withStyle(ChatFormatting.GOLD);
			owner.sendSystemMessage(msg);
		}

		this.expeditionActive = false;
		this.awaitingDeparture = false;
		this.remainingTicks = 0;
		this.totalTicks = 0;
		this.storedCatNbt = null;
		this.departingCatUuid = null;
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
		if (laowuDelta != 0) {
			access.laowu$adjustLaowuValue(laowuDelta);
		}

		serverLevel.addFreshEntity(cat);
		return cat;
	}

	private void insertLootOrDrop(ServerLevel serverLevel, ItemStack stack) {
		if (stack.isEmpty()) {
			return;
		}
		ItemStack remaining = stack.copy();
		// Pass 1: stack onto matching items in loot slots 2..10
		for (int i = LOOT_START; i < TOTAL_SLOTS; i++) {
			ItemStack existing = this.items.get(i);
			if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, remaining)
				&& existing.getCount() < existing.getMaxStackSize()) {
				int move = Math.min(remaining.getCount(), existing.getMaxStackSize() - existing.getCount());
				existing.grow(move);
				remaining.shrink(move);
				if (remaining.isEmpty()) {
					return;
				}
			}
		}
		// Pass 2: place into empty loot slots 2..10
		for (int i = LOOT_START; i < TOTAL_SLOTS; i++) {
			if (this.items.get(i).isEmpty()) {
				this.items.set(i, remaining);
				return;
			}
		}
		// Overflow safety: drop gently above the nest so items are never lost!
		Containers.dropItemStack(serverLevel,
			this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 0.7, this.worldPosition.getZ() + 0.5,
			remaining);
	}

	public boolean hasLootWaiting() {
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

	public void rememberCandidateCat(Cat cat) {
		this.candidateCatUuid = cat.getUUID();
		this.candidateCatName = cat.hasCustomName() ? cat.getCustomName().getString() : Component.translatable("laowu.default_cat_name").getString();
		this.candidateCatLaowu = ((LaowuCatAccess) cat).laowu$getLaowuValue();
	}

	public void refreshCandidateCat(Player player) {
		if (this.level == null) {
			return;
		}
		Cat found = findEligibleCat(this.level, player);
		if (found != null) {
			rememberCandidateCat(found);
		} else if (!this.expeditionActive && !this.awaitingDeparture) {
			this.candidateCatUuid = null;
			this.candidateCatName = "";
		}
	}

	@Nullable
	private Cat findEligibleCat(Level level, Player owner) {
		AABB area = new AABB(this.worldPosition).inflate(10.0, 5.0, 10.0);
		List<Cat> cats = level.getEntitiesOfClass(Cat.class, area, c ->
			c.isAlive() && c.isTame() && c.isOwnedBy(owner) && !((LaowuCatAccess) c).laowu$isDeparting()
		);
		if (cats.isEmpty()) {
			return null;
		}
		if (this.candidateCatUuid != null) {
			for (Cat cat : cats) {
				if (cat.getUUID().equals(this.candidateCatUuid)) {
					return cat;
				}
			}
		}
		cats.sort(Comparator.comparingDouble(c -> c.distanceToSqr(
			this.worldPosition.getX() + 0.5, this.worldPosition.getY(), this.worldPosition.getZ() + 0.5)));
		return cats.getFirst();
	}

	@Nullable
	public static CatNestBlockEntity findNearestNestForCat(Level level, Cat cat, int radius) {
		LaowuCatAccess access = (LaowuCatAccess) cat;
		BlockPos bound = access.laowu$getBoundNestPos();
		if (bound != null && bound.closerThan(cat.blockPosition(), radius + 4)
			&& level.getBlockEntity(bound) instanceof CatNestBlockEntity boundNest) {
			return boundNest;
		}
		BlockPos center = cat.blockPosition();
		CatNestBlockEntity best = null;
		double bestDist = Double.MAX_VALUE;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -3, -radius), center.offset(radius, 3, radius))) {
			if (level.getBlockEntity(pos) instanceof CatNestBlockEntity nest) {
				double d2 = pos.distSqr(center);
				if (d2 < bestDist) {
					bestDist = d2;
					best = nest;
				}
			}
		}
		return best;
	}

	public CatNestSyncData createSyncData() {
		boolean active = this.expeditionActive || this.awaitingDeparture;
		String displayName = active ? this.activeCatName : this.candidateCatName;
		int laowuVal = active ? this.activeCatLaowuValue : this.candidateCatLaowu;
		boolean hasCat = active || this.candidateCatUuid != null;
		String tempKey = hasCat ? LaowuTemperament.tier(laowuVal).translationKey() : "";
		return new CatNestSyncData(
			this.worldPosition,
			this.expeditionActive,
			this.awaitingDeparture,
			this.selectedTerrainId,
			this.remainingTicks,
			this.totalTicks,
			hasCat,
			displayName == null ? "" : displayName,
			tempKey,
			this.lastDiarySummary == null ? "" : this.lastDiarySummary,
			ConvertTableCompat.isConvertTableLoaded(),
			ConvertTableCompat.isFarmersDelightLoaded()
		);
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		// Safety guarantee: breaking a nest NEVER loses an away cat or stored loot!
		if (this.level instanceof ServerLevel serverLevel) {
			if (this.expeditionActive || this.awaitingDeparture) {
				recallEarly(null);
			}
			Containers.dropContents(serverLevel, pos, this);
		}
		super.preRemoveSideEffects(pos, state);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		ContainerHelper.saveAllItems(output, this.items);
		output.putBoolean("ExpeditionActive", this.expeditionActive);
		output.putInt("SelectedTerrain", this.selectedTerrainId);
		output.putInt("RemainingTicks", this.remainingTicks);
		output.putInt("TotalTicks", this.totalTicks);
		output.putString("ActiveFoodId", this.activeFoodId);
		output.putString("ActiveFoodDisplay", this.activeFoodDisplay);
		output.putInt("ActiveCatLaowu", this.activeCatLaowuValue);
		output.putString("ActiveCatName", this.activeCatName);
		output.putString("LastDiarySummary", this.lastDiarySummary);
		if (this.activeOwnerUuid != null) {
			output.putString("ActiveOwnerUuid", this.activeOwnerUuid.toString());
		}
		if (this.storedCatNbt != null) {
			output.store("StoredCatNbt", CompoundTag.CODEC, this.storedCatNbt);
		}
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		this.items.clear();
		ContainerHelper.loadAllItems(input, this.items);
		this.expeditionActive = input.getBooleanOr("ExpeditionActive", false);
		this.selectedTerrainId = input.getIntOr("SelectedTerrain", ExpeditionTerrain.LOWLAND.id());
		this.remainingTicks = input.getIntOr("RemainingTicks", 0);
		this.totalTicks = input.getIntOr("TotalTicks", 0);
		this.activeFoodId = input.getStringOr("ActiveFoodId", "");
		this.activeFoodDisplay = input.getStringOr("ActiveFoodDisplay", "");
		this.activeCatLaowuValue = input.getIntOr("ActiveCatLaowu", 50);
		this.activeCatName = input.getStringOr("ActiveCatName", "");
		this.lastDiarySummary = input.getStringOr("LastDiarySummary", "");
		String ownerStr = input.getStringOr("ActiveOwnerUuid", "");
		if (!ownerStr.isEmpty()) {
			try {
				this.activeOwnerUuid = UUID.fromString(ownerStr);
			} catch (IllegalArgumentException ignored) {
				this.activeOwnerUuid = null;
			}
		} else {
			this.activeOwnerUuid = null;
		}
		Optional<CompoundTag> nbt = input.read("StoredCatNbt", CompoundTag.CODEC);
		this.storedCatNbt = nbt.orElse(null);
		this.awaitingDeparture = false;
	}

	// ======================== ExtendedMenuProvider ========================

	@Override
	public Component getDisplayName() {
		return Component.translatable("block.laowu.cat_nest");
	}

	@Override
	public CatNestSyncData getScreenOpeningData(ServerPlayer player) {
		refreshCandidateCat(player);
		return createSyncData();
	}

	@Override
	public AbstractContainerMenu createMenu(int syncId, Inventory playerInv, Player player) {
		return new CatNestMenu(syncId, playerInv, this, createSyncData());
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
		return true;
	}

	@Override
	public ItemStack getItem(int slot) {
		return this.items.get(slot);
	}

	@Override
	public ItemStack removeItem(int slot, int amount) {
		ItemStack removed = ContainerHelper.removeItem(this.items, slot, amount);
		if (!removed.isEmpty()) {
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
		if (stack.getCount() > this.getMaxStackSize()) {
			stack.setCount(this.getMaxStackSize());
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

	public int getSelectedTerrainId() {
		return selectedTerrainId;
	}
}
