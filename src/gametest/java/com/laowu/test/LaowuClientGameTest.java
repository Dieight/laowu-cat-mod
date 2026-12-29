package com.laowu.test;

import com.laowu.LaowuBlocksAndItems;
import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.client.gui.CatNestScreen;
import com.laowu.expedition.ConvertTableCompat;
import com.laowu.expedition.ExpeditionDataManager;
import com.laowu.expedition.ExpeditionTerrain;
import com.laowu.expedition.FoodBonusRegistry;
import com.laowu.expedition.FoodEffect;
import com.laowu.nest.CatNestBlock;
import com.laowu.nest.CatNestBlockEntity;
import com.laowu.nest.CatNestState;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;

/**
 * End-to-end deterministic Minecraft 26.4.1 ClientGameTest verifying:
 * 1) Hidden Laowu value persistence + airplane-ear arched-back hiss animation & /laowu commands
 * 2) Cat combat paw-swipe / pounce engagement against hostile mobs
 * 3) Cat Nest expedition dispatch, WorldlyContainer hopper/ConvertTable rod rules, 3D pack walk-off
 * 4) Mid-departure save/reload recovery AND mid-departure cancel/ration refund without losing cat or duplicating bowls
 * 5) Diary priority & full-nest overflow pendingLoot recovery across fixed seeds (empty, bountiful, 9/9 full)
 * 6) Non-hardcoded food (vanilla bread) exact FoodEffect persistence across save/reload & live FD/CT 0.3.3 probes
 */
public final class LaowuClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			singleplayer.getServer().runCommand("time set 6000");
			singleplayer.getServer().runCommand("weather clear");
			singleplayer.getServer().runCommand("difficulty normal");
			context.waitTicks(10);

			final BlockPos[] originRef = new BlockPos[1];

			// Prepare clean grass + oak plank showcase stage in front of player
			singleplayer.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				player.setGameMode(GameType.CREATIVE);
				ServerLevel level = (ServerLevel) player.level();
				BlockPos base = player.blockPosition();
				originRef[0] = base;

				for (int dx = -5; dx <= 5; dx++) {
					for (int dz = -5; dz <= 7; dz++) {
						BlockPos floor = base.offset(dx, -1, dz);
						level.setBlock(floor, (Math.abs(dx) <= 2 && dz >= 1 && dz <= 4)
							? Blocks.OAK_PLANKS.defaultBlockState()
							: Blocks.GRASS_BLOCK.defaultBlockState(), 3);
						for (int dy = 0; dy <= 5; dy++) {
							level.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
						}
					}
				}
				player.teleportTo(base.getX() + 0.5, base.getY() + 0.4, base.getZ() + 0.2);
				player.setYRot(0.0F);
				player.setXRot(18.0F);
			});
			context.waitTicks(5);

			BlockPos origin = originRef[0];
			BlockPos nestPos = origin.offset(1, 0, 3);

			// ==================== SCENE 1: High-XM Laowu Hiss & Airplane Ears ====================
			final Cat[] hissCatRef = new Cat[1];
			singleplayer.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				ServerLevel level = (ServerLevel) player.level();
				level.setBlock(nestPos, LaowuBlocksAndItems.CAT_NEST.defaultBlockState()
					.setValue(CatNestBlock.FACING, Direction.NORTH), 3);

				Cat cat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
				if (cat == null) throw new AssertionError("Failed to create vanilla Cat");
				cat.setPos(origin.getX() + 0.35, origin.getY(), origin.getZ() + 2.4);
				cat.setYRot(172.0F);
				cat.setYHeadRot(172.0F);
				cat.setYBodyRot(172.0F);
				cat.tame(player);
				cat.setCustomName(Component.literal("橘座老吴"));
				cat.setNoAi(false);

				LaowuCatAccess access = (LaowuCatAccess) cat;
				access.laowu$setLaowuValue(92);
				level.addFreshEntity(cat);
				server.getCommands().performPrefixedCommand(
					server.createCommandSourceStack().withSuppressedOutput(),
					"data modify entity " + cat.getStringUUID() + " variant set value \"minecraft:red\""
				);
				access.laowu$performHiss(player, false);
				hissCatRef[0] = cat;
			});

			context.runOnClient(client -> {
				if (client.player != null) {
					client.player.setYRot(-4.0F);
					client.player.setXRot(22.0F);
				}
			});
			singleplayer.getServer().runCommand("execute as @p at @p run laowu set 92");
			singleplayer.getServer().runCommand("execute as @p at @p run laowu get");
			context.waitTicks(6);

			Boolean hissVerified = singleplayer.getServer().computeOnServer(server -> {
				Cat cat = hissCatRef[0];
				LaowuCatAccess access = (LaowuCatAccess) cat;
				return access.laowu$getLaowuValue() == 92 && access.laowu$getActionState() == LaowuActionState.HISS;
			});
			if (!Boolean.TRUE.equals(hissVerified)) {
				throw new AssertionError("Expected high-XM cat to be in active HISS state with laowuValue=92");
			}
			context.takeScreenshot(TestScreenshotOptions.of("01_laowu_hiss_airplane_ears").withSize(1280, 720));

			// ==================== SCENE 2: Active Combat & Paw Swipe ====================
			final Zombie[] zombieRef = new Zombie[1];
			singleplayer.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				ServerLevel level = (ServerLevel) player.level();
				Cat cat = hissCatRef[0];
				cat.setPos(origin.getX() - 0.5, origin.getY(), origin.getZ() + 2.5);
				cat.setOrderedToSit(false);
				cat.setInSittingPose(false);
				((LaowuCatAccess) cat).laowu$setHissCooldown(200);

				Zombie zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
				if (zombie == null) throw new AssertionError("Failed to create Zombie");
				zombie.setPos(origin.getX() + 0.7, origin.getY(), origin.getZ() + 2.8);
				zombie.setNoAi(true);
				level.addFreshEntity(zombie);
				cat.setTarget(zombie);
				((LaowuCatAccess) cat).laowu$startAction(LaowuActionState.SWIPE_LEFT, 14);
				zombieRef[0] = zombie;
			});
			context.waitTicks(4);
			context.takeScreenshot(TestScreenshotOptions.of("02_laowu_combat_paw_swipe").withSize(1280, 720));
			context.waitTicks(20);

			Boolean combatDamageDealt = singleplayer.getServer().computeOnServer(server -> {
				Zombie z = zombieRef[0];
				boolean hurt = z.getHealth() < z.getMaxHealth();
				z.discard();
				ServerLevel level = server.overworld();
				level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(8.0)).forEach(Entity::discard);
				return hurt;
			});
			if (!Boolean.TRUE.equals(combatDamageDealt)) {
				throw new AssertionError("Expected Laowu cat combat AI to deal damage to targeted zombie");
			}

			// ==================== SCENE 3: Expedition Dispatch + 3D Pack + AWAY Nest ====================
			singleplayer.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				ServerLevel level = (ServerLevel) player.level();
				Cat cat = hissCatRef[0];
				cat.setTarget(null);
				cat.setPos(origin.getX() + 0.0, origin.getY(), origin.getZ() + 2.5);
				cat.setYRot(140.0F);
				cat.setYHeadRot(140.0F);
				cat.setYBodyRot(140.0F);

				CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(nestPos);
				if (nest == null) throw new AssertionError("CatNestBlockEntity missing");
				nest.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.COOKED_SALMON, 2));
				nest.setItem(CatNestBlockEntity.SLOT_KEEPSAKE, new ItemStack(Items.PINK_TULIP, 1));

				if (!nest.canPlaceItemThroughFace(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.COOKED_COD), Direction.UP)) {
					throw new AssertionError("Hopper UP should accept food into SLOT_FOOD");
				}
				if (nest.canPlaceItemThroughFace(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.COBBLESTONE), Direction.UP)) {
					throw new AssertionError("Hopper UP must reject non-food into SLOT_FOOD");
				}
				if (nest.canTakeItemThroughFace(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.COOKED_SALMON), Direction.DOWN)
					|| nest.canTakeItemThroughFace(CatNestBlockEntity.SLOT_KEEPSAKE, new ItemStack(Items.PINK_TULIP), Direction.DOWN)) {
					throw new AssertionError("Hopper/ConvertTable rod must NEVER extract food or keepsake slots");
				}
				if (!nest.canTakeItemThroughFace(CatNestBlockEntity.LOOT_START, new ItemStack(Items.DIAMOND), Direction.DOWN)) {
					throw new AssertionError("Hopper/ConvertTable rod must extract loot from output slots 2..10");
				}

				boolean started = nest.tryStartExpedition(player, ExpeditionTerrain.HIGHLAND);
				if (!started) {
					throw new AssertionError("Failed to start Highland expedition");
				}
			});
			context.waitTicks(6);

			Boolean packAndAwayState = singleplayer.getServer().computeOnServer(server -> {
				ServerLevel level = server.overworld();
				Cat cat = hissCatRef[0];
				BlockState st = level.getBlockState(nestPos);
				return ((LaowuCatAccess) cat).laowu$isWearingPack()
					&& st.getValue(CatNestBlock.NEST_STATE) == CatNestState.AWAY;
			});
			if (!Boolean.TRUE.equals(packAndAwayState)) {
				throw new AssertionError("Expected departing cat to wear 3D pack and nest state to be AWAY");
			}
			context.takeScreenshot(TestScreenshotOptions.of("03_laowu_pack_and_away_nest").withSize(1280, 720));

			// ==================== SCENE 4: Deterministic Complete, Diary Priority & Open GUI ====================
			singleplayer.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				ServerLevel level = (ServerLevel) player.level();
				CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(nestPos);
				if (nest == null || !nest.forceCompleteNow(RandomSource.create(20261229L))) {
					throw new AssertionError("Failed to complete active expedition");
				}
				if (!nest.getItem(CatNestBlockEntity.SLOT_KEEPSAKE).is(Items.PINK_TULIP)) {
					throw new AssertionError("Keepsake in slot 1 must not be consumed");
				}
				if (nest.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 1) {
					throw new AssertionError("Expected 1 cooked_salmon remaining after consuming 1");
				}
				boolean foundDiary = false;
				int nonEmptyLoot = 0;
				for (int i = CatNestBlockEntity.LOOT_START; i < CatNestBlockEntity.TOTAL_SLOTS; i++) {
					ItemStack s = nest.getItem(i);
					if (!s.isEmpty()) {
						nonEmptyLoot++;
						if (s.is(LaowuBlocksAndItems.EXPEDITION_DIARY) && s.has(DataComponents.WRITTEN_BOOK_CONTENT)) {
							foundDiary = true;
						}
					}
				}
				if (nonEmptyLoot < 2 || !foundDiary) {
					throw new AssertionError("Expected expedition loot + readable Expedition Diary, got slots=" + nonEmptyLoot + ", diary=" + foundDiary);
				}
				if (level.getBlockState(nestPos).getValue(CatNestBlock.NEST_STATE) != CatNestState.READY) {
					throw new AssertionError("Expected Cat Nest blockstate to be READY when loot is waiting");
				}
				// Verify zero loot was spilled on the ground
				List<ItemEntity> spilled = level.getEntitiesOfClass(ItemEntity.class, new AABB(nestPos).inflate(3.0));
				if (!spilled.isEmpty()) {
					throw new AssertionError("Expected zero spilled floor items, found " + spilled.size());
				}

				nest.refreshCandidateCat(player);
				player.openMenu(nest);
			});

			context.waitForScreen(CatNestScreen.class);
			context.waitTicks(4);
			context.takeScreenshot(TestScreenshotOptions.of("04_cat_nest_gui_loot_and_buffs").withSize(1280, 720));

			// ==================== SCENE 5: Close GUI & Capture READY 3D Nest + Returned Cat ====================
			context.runOnClient(client -> {
				if (client.player != null) {
					client.player.closeContainer();
				}
			});
			singleplayer.getServer().runOnServer(server -> {
				ServerLevel level = server.overworld();
				level.getEntitiesOfClass(Cat.class, new AABB(nestPos).inflate(4.0))
					.forEach(c -> {
						c.setPos(nestPos.getX() - 0.65, nestPos.getY(), nestPos.getZ() + 0.35);
						c.setYRot(165.0F);
						c.setYHeadRot(165.0F);
						c.setYBodyRot(165.0F);
					});
			});
			context.waitTicks(6);
			context.takeScreenshot(TestScreenshotOptions.of("05_cat_nest_ready_and_returned_cat").withSize(1280, 720));

			// ==================== REGRESSION SUITE (Round 2 Hardening) ====================
			runMidDepartureReloadAndRefundRegression(singleplayer, context, origin.offset(-3, 0, 3));
			runDiaryFullNestAndOverflowRegression(singleplayer, origin.offset(-3, 0, 5));
			runNonHardcodedFoodBreadReloadRegression(singleplayer, origin.offset(3, 0, 5));
			runFrostDatapackAndOptionalModRegression(singleplayer, context);
		}
	}

	/**
	 * Regression 1: Mid-departure save/reload of BOTH nest and cat seamlessly continues the same expedition;
	 * early cancellation during departure unpacks the cat and cleanly refunds the exact ration without bowl duplication.
	 */
	private static void runMidDepartureReloadAndRefundRegression(
		TestSingleplayerContext singleplayer, ClientGameTestContext context, BlockPos testNestPos
	) {
		final java.util.UUID[] catUuidRef = new java.util.UUID[1];
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			level.setBlock(testNestPos, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(testNestPos);
			if (nest == null) throw new AssertionError("Missing test nest");

			Cat cat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			if (cat == null) throw new AssertionError("Missing test cat");
			cat.setPos(testNestPos.getX() + 0.5, testNestPos.getY(), testNestPos.getZ() - 1.0);
			cat.tame(player);
			((LaowuCatAccess) cat).laowu$setLaowuValue(60);
			level.addFreshEntity(cat);
			catUuidRef[0] = cat.getUUID();

			// Case A: Recall during awaitingDeparture with stackable Honey Bottle (2, has glass_bottle remainder!)
			// -> refund 2 honey_bottle back into SLOT_FOOD, 0 extra glass_bottle in output!
			nest.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.HONEY_BOTTLE, 2));
			if (!nest.tryStartExpedition(player, ExpeditionTerrain.HIGHLAND)) {
				throw new AssertionError("Failed to start Case A departure");
			}
			if (!nest.isAwaitingDeparture() || !((LaowuCatAccess) cat).laowu$isWearingPack()) {
				throw new AssertionError("Expected awaitingDeparture=true and wearingPack=true");
			}
			if (!nest.recallEarly(player)) {
				throw new AssertionError("Expected recallEarly during departure to succeed");
			}
			if (nest.isAwaitingDeparture() || nest.isExpeditionActive()) {
				throw new AssertionError("Expected idle state after early departure recall");
			}
			if (((LaowuCatAccess) cat).laowu$isWearingPack() || ((LaowuCatAccess) cat).laowu$isDeparting()) {
				throw new AssertionError("Expected cat unpacked after early departure recall");
			}
			if (!nest.getItem(CatNestBlockEntity.SLOT_FOOD).is(Items.HONEY_BOTTLE)
				|| nest.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 2) {
				throw new AssertionError("Expected refunded honey_bottle count=2, got " + nest.getItem(CatNestBlockEntity.SLOT_FOOD));
			}
			for (int i = CatNestBlockEntity.LOOT_START; i < CatNestBlockEntity.TOTAL_SLOTS; i++) {
				if (!nest.getItem(i).isEmpty()) {
					throw new AssertionError("Unexpected bottle or loot after cancelled departure: " + nest.getItem(i));
				}
			}

			// Case A2: Also verify maxStackSize=1 Mushroom Stew (1 -> 0 -> refunded back to 1, 0 extra bowls)
			nest.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.MUSHROOM_STEW, 1));
			if (!nest.tryStartExpedition(player, ExpeditionTerrain.HIGHLAND) || !nest.recallEarly(player)) {
				throw new AssertionError("Failed Case A2 mushroom stew recall");
			}
			if (!nest.getItem(CatNestBlockEntity.SLOT_FOOD).is(Items.MUSHROOM_STEW)
				|| nest.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 1) {
				throw new AssertionError("Expected refunded mushroom_stew count=1, got " + nest.getItem(CatNestBlockEntity.SLOT_FOOD));
			}

			// Case B: Mid-walk save/reload BOTH nest and cat via game's own ValueOutput/ValueInput
			nest.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.COOKED_SALMON, 2));
			if (!nest.tryStartExpedition(player, ExpeditionTerrain.HIGHLAND)) {
				throw new AssertionError("Failed to start Case B departure");
			}
			// Serialize and reload nest
			CompoundTag nestTag = nest.saveCustomOnly(level.registryAccess());
			nest.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), nestTag));

			// Serialize and reload cat
			TagValueOutput catOut = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
			cat.saveWithoutId(catOut);
			CompoundTag catTag = catOut.buildResult();
			cat.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), catTag));

			if (!nest.isAwaitingDeparture() || !cat.getUUID().equals(nest.getDepartingCatUuid())) {
				throw new AssertionError("Nest lost awaitingDeparture or departingCatUuid on mid-walk reload!");
			}
			if (!((LaowuCatAccess) cat).laowu$isDeparting() || !((LaowuCatAccess) cat).laowu$isWearingPack()) {
				throw new AssertionError("Cat lost departing/wearingPack state on mid-walk reload!");
			}
		});

		// Tick naturally until the reloaded cat finishes walking out (exact 40-tick walk + buffer)
		singleplayer.getServer().waitFor(server -> {
			ServerLevel level = server.overworld();
			return level.getBlockEntity(testNestPos) instanceof CatNestBlockEntity n && n.isExpeditionActive();
		});

		Boolean transitionedCleanly = singleplayer.getServer().computeOnServer(server -> {
			ServerLevel level = server.overworld();
			CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(testNestPos);
			if (nest == null) return false;
			boolean active = nest.isExpeditionActive() && !nest.isAwaitingDeparture();
			boolean catRemoved = level.getEntity(catUuidRef[0]) == null;
			// Clean up by completing
			nest.forceCompleteNow(RandomSource.create(777L));
			return active && catRemoved;
		});
		if (!Boolean.TRUE.equals(transitionedCleanly)) {
			throw new AssertionError("Reloaded mid-departure cat/nest failed to complete walk-off into active expedition");
		}
	}

	/**
	 * Regression 2: Diary ALWAYS lands in output slots across 10 fixed seeds even with Enchanted Golden Apple,
	 * AND on a 9/9 full nest, diary queues at pendingLoot[0] and auto-drains into the first freed slot with zero floor drops.
	 */
	private static void runDiaryFullNestAndOverflowRegression(TestSingleplayerContext singleplayer, BlockPos testNestPos) {
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			level.setBlock(testNestPos, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(testNestPos);
			if (nest == null) throw new AssertionError("Missing overflow test nest");

			Cat cat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			if (cat == null) throw new AssertionError("Missing overflow test cat");
			cat.setPos(testNestPos.getX() + 0.5, testNestPos.getY(), testNestPos.getZ() - 1.0);
			cat.tame(player);
			((LaowuCatAccess) cat).laowu$setLaowuValue(95);
			level.addFreshEntity(cat);

			// 2A: Empty nest + ultra-bountiful Enchanted Golden Apple across 10 fixed seeds -> diary ALWAYS in slots 2..10
			for (long seed = 101L; seed <= 110L; seed++) {
				nest.clearContent();
				nest.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 1));
				if (!nest.tryStartExpedition(player, ExpeditionTerrain.LOWLAND)) {
					throw new AssertionError("Failed to start bountiful seed " + seed);
				}
				if (!nest.forceCompleteNow(RandomSource.create(seed))) {
					throw new AssertionError("Failed to complete bountiful seed " + seed);
				}
				boolean diaryInSlot = false;
				for (int i = CatNestBlockEntity.LOOT_START; i < CatNestBlockEntity.TOTAL_SLOTS; i++) {
					ItemStack s = nest.getItem(i);
					if (s.is(LaowuBlocksAndItems.EXPEDITION_DIARY) && s.has(DataComponents.WRITTEN_BOOK_CONTENT)) {
						diaryInSlot = true;
						break;
					}
				}
				if (!diaryInSlot) {
					throw new AssertionError("Diary was displaced from output slots on bountiful seed " + seed);
				}
				if (!level.getEntitiesOfClass(ItemEntity.class, new AABB(testNestPos).inflate(3.0)).isEmpty()) {
					throw new AssertionError("Items spilled on ground on bountiful seed " + seed);
				}
			}

			// 2B: Pre-filled 9/9 full nest -> diary & loot buffer into pendingLoot, auto-drain diary FIRST on slot free!
			nest.clearContent();
			for (int i = CatNestBlockEntity.LOOT_START; i < CatNestBlockEntity.TOTAL_SLOTS; i++) {
				nest.setItem(i, new ItemStack(Items.COBBLESTONE, 64));
			}
			nest.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.COOKED_SALMON, 1));
			if (!nest.tryStartExpedition(player, ExpeditionTerrain.HIGHLAND)) {
				throw new AssertionError("Failed to start full-nest expedition");
			}
			if (!nest.forceCompleteNow(RandomSource.create(4242L))) {
				throw new AssertionError("Failed to complete full-nest expedition");
			}
			if (nest.getPendingLootCount() < 2) {
				throw new AssertionError("Expected diary + loot buffered in pendingLoot when 9/9 full, got " + nest.getPendingLootCount());
			}
			if (!level.getEntitiesOfClass(ItemEntity.class, new AABB(testNestPos).inflate(3.0)).isEmpty()) {
				throw new AssertionError("Full-nest expedition spilled items on ground instead of buffering");
			}
			// Free a single slot -> Expedition Diary MUST be the very first item auto-drained into that slot!
			nest.removeItem(CatNestBlockEntity.LOOT_START, 64);
			ItemStack firstRecovered = nest.getItem(CatNestBlockEntity.LOOT_START);
			if (!firstRecovered.is(LaowuBlocksAndItems.EXPEDITION_DIARY) || !firstRecovered.has(DataComponents.WRITTEN_BOOK_CONTENT)) {
				throw new AssertionError("Expected Expedition Diary to auto-drain FIRST into freed slot, got " + firstRecovered);
			}
			// Drain remaining cobblestone slots until pendingLoot completely empties
			for (int pass = 0; pass < 3 && nest.getPendingLootCount() > 0; pass++) {
				for (int i = CatNestBlockEntity.LOOT_START; i < CatNestBlockEntity.TOTAL_SLOTS; i++) {
					nest.removeItem(i, 64);
				}
			}
			if (nest.getPendingLootCount() != 0) {
				throw new AssertionError("Expected pendingLoot to fully drain once output slots cleared, left=" + nest.getPendingLootCount());
			}
		});
	}

	/**
	 * Regression 3: Generic fallback food (vanilla bread -> 0.121 rare bonus) persists its exact FoodEffect across reload
	 * and stays above the 0.12 ConvertTable slate threshold instead of downgrading to 0.08.
	 */
	private static void runNonHardcodedFoodBreadReloadRegression(TestSingleplayerContext singleplayer, BlockPos testNestPos) {
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			level.setBlock(testNestPos, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(testNestPos);
			if (nest == null) throw new AssertionError("Missing bread test nest");

			Cat cat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			if (cat == null) throw new AssertionError("Missing bread test cat");
			cat.setPos(testNestPos.getX() + 0.5, testNestPos.getY(), testNestPos.getZ() - 1.0);
			cat.tame(player);
			level.addFreshEntity(cat);

			ItemStack bread = new ItemStack(Items.BREAD, 1);
			FoodEffect previewEffect = FoodBonusRegistry.resolve(bread);
			if (previewEffect.rareChanceBonus() < 0.12F) {
				throw new AssertionError("Expected vanilla bread preview rare bonus >= 0.12, got " + previewEffect.rareChanceBonus());
			}

			nest.setItem(CatNestBlockEntity.SLOT_FOOD, bread);
			if (!nest.tryStartExpedition(player, ExpeditionTerrain.LOWLAND)) {
				throw new AssertionError("Failed to start bread expedition");
			}
			// Simulate save & reload of nest
			CompoundTag saved = nest.saveCustomOnly(level.registryAccess());
			nest.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));

			FoodEffect persisted = nest.getActiveFoodEffect();
			if (Math.abs(persisted.rareChanceBonus() - previewEffect.rareChanceBonus()) > 0.0001F) {
				throw new AssertionError("Bread FoodEffect drifted on reload! preview="
					+ previewEffect.rareChanceBonus() + ", persisted=" + persisted.rareChanceBonus());
			}
			if (ConvertTableCompat.computeSlateChance(ExpeditionTerrain.LOWLAND, persisted.effectiveRareBonus(ExpeditionTerrain.LOWLAND), 50, false) <= 0.0F) {
				throw new AssertionError("Bread persisted effect failed to qualify for ConvertTable slate gate");
			}
			nest.forceCompleteNow(RandomSource.create(888L));
		});
	}

	/**
	 * Regression 4: Live datapack data verification + optional Farmer's Delight & ConvertTable 0.3.3 live item probes.
	 */
	private static void runFrostDatapackAndOptionalModRegression(TestSingleplayerContext singleplayer, ClientGameTestContext context) {
		singleplayer.getServer().runCommand("reload");
		context.waitTicks(10);
		singleplayer.getServer().runOnServer(server -> {
			int totalBiomes = ExpeditionDataManager.current().frost().biomesByTerrain().values()
				.stream().mapToInt(List::size).sum();
			if (totalBiomes != 57) {
				throw new AssertionError("Expected 57 Frost biosphere biome records loaded via datapack, got " + totalBiomes);
			}
			// Verify cavern water_bucket catalyst resolves with legal maxStackSize=1
			Optional<ItemStack> wbRoll = ConvertTableCompat.rollBiosphereCatalyst(
				ExpeditionTerrain.CAVERN, RandomSource.create(1L), new ItemStack(Items.WATER_BUCKET));
			if (wbRoll.isPresent() && wbRoll.get().getCount() > wbRoll.get().getMaxStackSize()) {
				throw new AssertionError("Catalyst roll exceeded maxStackSize: " + wbRoll.get());
			}

			if (ConvertTableCompat.isFarmersDelightLoaded()) {
				var grilledSalmonOpt = ConvertTableCompat.resolveItem("farmersdelight:grilled_salmon");
				var dogFoodOpt = ConvertTableCompat.resolveItem("farmersdelight:dog_food");
				if (grilledSalmonOpt.isEmpty() || dogFoodOpt.isEmpty()) {
					throw new AssertionError("Farmer's Delight loaded but expected food items missing from registry");
				}
				FoodEffect salmonEff = FoodBonusRegistry.resolve(new ItemStack(grilledSalmonOpt.get(), 1));
				FoodEffect dogEff = FoodBonusRegistry.resolve(new ItemStack(dogFoodOpt.get(), 1));
				if (!salmonEff.farmersDelightSpecial() || salmonEff.favoredTerrain() != ExpeditionTerrain.WATERSIDE) {
					throw new AssertionError("Expected grilled_salmon to resolve as Waterside FD feast");
				}
				if (!dogEff.provokeFood() || dogEff.laowuDelta() < 15) {
					throw new AssertionError("Expected dog_food to resolve as high-XM provoke food");
				}
			}

			if (ConvertTableCompat.isConvertTableLoaded()) {
				// 1,500 fixed-seed rolls per Overworld terrain against REAL registered ConvertTable items!
				for (ExpeditionTerrain terrain : new ExpeditionTerrain[]{
					ExpeditionTerrain.LOWLAND, ExpeditionTerrain.HIGHLAND,
					ExpeditionTerrain.WATERSIDE, ExpeditionTerrain.CAVERN
				}) {
					RandomSource rng = RandomSource.create(20261229L + terrain.id());
					Set<String> droppedSlates = new HashSet<>();
					for (int i = 0; i < 1500; i++) {
						Optional<ItemStack> curio = ConvertTableCompat.rollConvertTableCurio(terrain, rng, 0.25F, 80, null);
						curio.ifPresent(st -> droppedSlates.add(BuiltInRegistries.ITEM.getKey(st.getItem()).toString()));
					}
					Set<String> expectedRegistered = new HashSet<>();
					for (String slateId : ConvertTableCompat.slatesFor(terrain)) {
						if (ConvertTableCompat.resolveItem(slateId).isPresent()) {
							expectedRegistered.add(slateId);
						}
					}
					if (!droppedSlates.containsAll(expectedRegistered)) {
						throw new AssertionError("CT live sampling for " + terrain + " missed expected slates! expected="
							+ expectedRegistered + ", dropped=" + droppedSlates);
					}
				}
				// Verify cheap cookie (0.06 < 0.12) NEVER drops slates OR terroir crystal over 500 rolls!
				RandomSource cheapRng = RandomSource.create(555L);
				for (int i = 0; i < 500; i++) {
					if (ConvertTableCompat.rollConvertTableCurio(ExpeditionTerrain.HIGHLAND, cheapRng, 0.06F, 95, null).isPresent()) {
						throw new AssertionError("Cheap ration below 0.12 gate must NEVER drop ConvertTable curios");
					}
				}
			}
		});
	}
}
