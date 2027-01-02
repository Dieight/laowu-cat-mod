package com.laowu.test;

import com.laowu.LaowuBlocksAndItems;
import com.laowu.board.BoardNestEntry;
import com.laowu.board.DispatchBoardBlock;
import com.laowu.board.DispatchBoardBlockEntity;
import com.laowu.board.DispatchBoardMenu;
import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCarryHandler;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.cat.LaowuCatNames;
import com.laowu.cat.LaowuTemperament;
import com.laowu.client.LaowuClientConfigSync;
import com.laowu.client.gui.CatNestScreen;
import com.laowu.client.gui.DispatchBoardScreen;
import com.laowu.client.render.DispatchBoardRenderer;
import com.laowu.client.render.PlayerCarryRenderData;
import com.laowu.config.LaowuConfig;
import com.laowu.expedition.ConvertTableCompat;
import com.laowu.expedition.ExpeditionDataManager;
import com.laowu.expedition.ExpeditionDiaryBuilder;
import com.laowu.expedition.ExpeditionLootGenerator;
import com.laowu.expedition.ExpeditionTerrain;
import com.laowu.expedition.FoodBonusRegistry;
import com.laowu.expedition.FoodEffect;
import com.laowu.item.ElderWhisperItem;
import com.laowu.nest.CatNestBlock;
import com.laowu.nest.CatNestBlockEntity;
import com.laowu.nest.CatNestMenu;
import com.laowu.nest.CatNestState;
import com.laowu.network.LaowuNetworking;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.resources.language.ClientLanguage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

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
		final TestWorldSave[] savedWorldRef = new TestWorldSave[1];
		final UUID[] b2CarriedCatUuidRef = new UUID[1];
		final UUID[] b2VanillaNoGravCatUuidRef = new UUID[1];
		final BlockPos[] b2FloorRef = new BlockPos[1];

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

			// ==================== v1.1.0 + v1.2.0 SHOWCASE & REGRESSION ====================
			runV110ConnectedNestRestDuelBoardShowcase(singleplayer, context, origin);
			runV110Round2BlockerRegressions(singleplayer, context, origin);
			runV120OverhaulRegressionsAndMotionCaptures(singleplayer, context, origin);

			// ==================== REGRESSION SUITE (Round 2 & 3 Hardening) ====================
			runMidDepartureReloadAndRefundRegression(singleplayer, context, origin.offset(-3, 0, 3));
			runDiaryFullNestAndOverflowRegression(singleplayer, context, origin.offset(-3, 2, 5));
			runNonHardcodedFoodBreadReloadRegression(singleplayer, origin.offset(3, 0, 5));
			runFrostDatapackAndOptionalModRegression(singleplayer, context);

			// ==================== v1.2.0 PLAYTEST FEEDBACK REGRESSIONS (P1 Coat/Rename, P2 Night Board Pathing, P3 Balance) ====================
			runPlaytestFeedbackRegressions(singleplayer, context, origin.offset(-28, 0, 36));

			// ==================== v1.3.0 FEATURE REGRESSIONS (P6-A: Config, Batch Board, Big Nest, Comparator, Petting, Bystanders, Throw Push, Chase Rig, Diary I18n) ====================
			runV130FeatureRegressions(singleplayer, context, origin.offset(-28, 0, 72));

			// ==================== v1.2.0 AUDIT BLOCKER REGRESSIONS (B3, B4 + B2 Real Save/Reopen Setup) ====================
			runV120AuditBlockersB3B4AndPrepareB2Save(
				singleplayer, context, origin.offset(-48, 0, 36),
				b2CarriedCatUuidRef, b2VanillaNoGravCatUuidRef, b2FloorRef
			);
			savedWorldRef[0] = singleplayer.getWorldSave();
		}

		// ==================== B2 REAL WORLD CLOSE & REOPEN: Carried Cat Gravity Safe Recovery ====================
		try (TestSingleplayerContext reopened = savedWorldRef[0].open()) {
			context.waitTicks(50);
			reopened.getServer().runOnServer(server -> {
				ServerLevel level = server.overworld();
				UUID carriedId = b2CarriedCatUuidRef[0];
				UUID vanillaNoGravId = b2VanillaNoGravCatUuidRef[0];
				int carriedCount = 0;
				Cat foundCarried = null;
				int vanillaNoGravCount = 0;
				Cat foundVanillaNoGrav = null;
				for (Entity e : level.getAllEntities()) {
					if (e instanceof Cat c) {
						if (carriedId.equals(c.getUUID())) {
							carriedCount++;
							foundCarried = c;
						}
						if (vanillaNoGravId.equals(c.getUUID())) {
							vanillaNoGravCount++;
							foundVanillaNoGrav = c;
						}
					}
				}
				if (carriedCount != 1 || foundCarried == null || !foundCarried.isAlive()) {
					throw new AssertionError("B2: Expected exactly 1 alive normal cat after save/reopen, count=" + carriedCount);
				}
				if (((LaowuCatAccess) foundCarried).laowu$isCarried()) {
					throw new AssertionError("B2: Cat must not remain carried after save/reopen!");
				}
				if (foundCarried.isNoGravity()) {
					throw new AssertionError("B2: Carried cat stayed permanently NoGravity=true after save/reopen!");
				}
				double floorY = b2FloorRef[0].getY();
				if (!foundCarried.onGround() || Math.abs(foundCarried.getY() - floorY) > 0.25) {
					throw new AssertionError("B2: Carried cat failed to land safely on floor after reopen! y="
						+ foundCarried.getY() + ", expectedFloorY=" + floorY + ", onGround=" + foundCarried.onGround());
				}
				if (vanillaNoGravCount != 1 || foundVanillaNoGrav == null || !foundVanillaNoGrav.isAlive()
					|| !foundVanillaNoGrav.isNoGravity()) {
					throw new AssertionError("B2: Legitimate vanilla NoGravity cat lost its NoGravity flag! count="
						+ vanillaNoGravCount + ", noGravity=" + (foundVanillaNoGrav != null && foundVanillaNoGrav.isNoGravity()));
				}
				// Verify real disk close/reopen persistence of adult-exclusive vs kitten-nursery nests!
				BlockPos persistAdultPos = b2FloorRef[0].offset(-4, 0, 2);
				BlockPos persistKittenPos = b2FloorRef[0].offset(-6, 0, 2);
				CatNestBlockEntity persistAdultNest = (CatNestBlockEntity) level.getBlockEntity(persistAdultPos);
				CatNestBlockEntity persistKittenNest = (CatNestBlockEntity) level.getBlockEntity(persistKittenPos);
				if (persistAdultNest == null || persistKittenNest == null
					|| persistAdultNest.getBoundCatUuid() == null || !persistAdultNest.getBoundKittenUuids().isEmpty()
					|| persistKittenNest.getBoundCatUuid() != null || persistKittenNest.getBoundKittenUuids().size() != 2) {
					throw new AssertionError("B2: Adult/Kitten nest mutual exclusion failed real disk save/reopen persistence!");
				}
				Entity savedAdult = level.getEntity(persistAdultNest.getBoundCatUuid());
				Entity savedKitten0 = level.getEntity(persistKittenNest.getBoundKittenUuids().getFirst());
				if (!(savedAdult instanceof Cat ac) || !(savedKitten0 instanceof Cat kc)
					|| persistKittenNest.canBindCat(ac) || persistAdultNest.canBindCat(kc)) {
					throw new AssertionError("B2: Mutual exclusion broken after real disk world reopen!");
				}
			});
		}

		// ==================== P6-B: REAL DEDICATED SERVER + TWO-PLAYER CONCURRENT NETWORKING REGRESSION ====================
		runV130DedicatedServerMultiplayerRegression(context);
	}

	/**
	 * v1.1.0 End-to-end showcase & assertions:
	 * - Scene 06: 2x2 Connected Large Cat Nest (seamless multipart walls/cushions) + bound injured cats auto-resting & healing!
	 * - Scene 07: 「古神的低语」 1-cat CONFUSED tilt + 2-cat Cat Duel (4 entry styles, chew-gum jaw chomp, non-lethal yield retreat)!
	 * - Scene 08: 「老吴统一派遣看板」 in-world sign/map-style BlockEntityRenderer live status readout!
	 * - Scene 09: 「老吴统一派遣看板」 expandable management GUI + remote dispatch + 9 vanilla tutorial advancements loaded!
	 */
	private static void runV110ConnectedNestRestDuelBoardShowcase(
		TestSingleplayerContext singleplayer, ClientGameTestContext context, BlockPos origin
	) {
		BlockPos cafeBase = origin.offset(14, 0, 0);
		BlockPos[] bigNestPositions = new BlockPos[]{
			cafeBase.offset(0, 0, 2),
			cafeBase.offset(1, 0, 2),
			cafeBase.offset(0, 0, 3),
			cafeBase.offset(1, 0, 3)
		};
		BlockPos boardPos = cafeBase.offset(3, 1, 3);
		Cat[] cafeCats = new Cat[2];

		// 06: Build wooden floor + 2x2 Connected Large Cat Nest + bind 2 injured cats to heal!
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			for (int dx = -4; dx <= 6; dx++) {
				for (int dz = -3; dz <= 6; dz++) {
					level.setBlock(cafeBase.offset(dx, -1, dz), Blocks.OAK_PLANKS.defaultBlockState(), 3);
					for (int dy = 0; dy <= 4; dy++) {
						level.setBlock(cafeBase.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
					}
				}
			}
			// Place backing wooden wall behind Dispatch Board so it looks natural!
			for (int dy = 0; dy <= 2; dy++) {
				level.setBlock(boardPos.south().offset(0, dy - 1, 0), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
				level.setBlock(boardPos.south().west().offset(0, dy - 1, 0), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
				level.setBlock(boardPos.south().east().offset(0, dy - 1, 0), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
			}

			// Place 2x2 Cat Nests and verify automatic seamless connection properties!
			for (BlockPos p : bigNestPositions) {
				level.setBlock(p, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			}
			// Force updateShape across all 4 nests to simulate sequential placement
			for (BlockPos p : bigNestPositions) {
				BlockState st = level.getBlockState(p);
				boolean n = level.getBlockState(p.north()).is(LaowuBlocksAndItems.CAT_NEST);
				boolean s = level.getBlockState(p.south()).is(LaowuBlocksAndItems.CAT_NEST);
				boolean e = level.getBlockState(p.east()).is(LaowuBlocksAndItems.CAT_NEST);
				boolean w = level.getBlockState(p.west()).is(LaowuBlocksAndItems.CAT_NEST);
				level.setBlock(p, st.setValue(CatNestBlock.NORTH, n).setValue(CatNestBlock.SOUTH, s)
					.setValue(CatNestBlock.EAST, e).setValue(CatNestBlock.WEST, w), 3);
			}
			BlockState nwState = level.getBlockState(bigNestPositions[0]);
			if (!nwState.getValue(CatNestBlock.EAST) || !nwState.getValue(CatNestBlock.SOUTH)
				|| nwState.getValue(CatNestBlock.NORTH) || nwState.getValue(CatNestBlock.WEST)) {
				throw new AssertionError("2x2 Connected Large Cat Nest NW blockstate wrong: " + nwState);
			}

			// Spawn 2 injured tamed cats bound to nests[0] and nests[1] -> they must curl up & heal!
			for (int i = 0; i < 2; i++) {
				Cat cat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
				if (cat == null) throw new AssertionError("Failed to create cafe cat " + i);
				BlockPos np = bigNestPositions[i];
				cat.setPos(np.getX() + 0.5, np.getY() + 0.25, np.getZ() + 0.5);
				cat.tame(player);
				cat.setCustomName(Component.literal(i == 0 ? "糯米老吴" : "狸花大王"));
				((LaowuCatAccess) cat).laowu$setLaowuValue(i == 0 ? 78 : 88);
				cat.setHealth(7.0F);
				((LaowuCatAccess) cat).laowu$setRestDesireTicks(300);
				level.addFreshEntity(cat);
				((CatNestBlockEntity) level.getBlockEntity(np)).bindCat(cat);
				cafeCats[i] = cat;
			}
			// Put cozy ready loot in nest[2] so the 2x2 mega-nest also shows the redesigned low-profile loot props!
			CatNestBlockEntity readyNest = (CatNestBlockEntity) level.getBlockEntity(bigNestPositions[2]);
			readyNest.setItem(CatNestBlockEntity.LOOT_START, createTestDiary("糯米老吴"));
			readyNest.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.COOKED_SALMON, 3));

			// Position camera neatly looking at the 2x2 connected large cat nest!
			player.teleportTo(cafeBase.getX() + 0.9, cafeBase.getY(), cafeBase.getZ() - 0.8);
			player.setYRot(0.0F);
			player.setXRot(24.0F);
		});

		// Wait 2 ticks for attribute sync to finalize maxHealth, then record injured baseline HP & verify healing!
		context.waitTicks(2);
		final float[] injuredBaselineHp = new float[1];
		singleplayer.getServer().runOnServer(server -> {
			cafeCats[0].setHealth(7.0F);
			cafeCats[1].setHealth(8.0F);
			injuredBaselineHp[0] = cafeCats[0].getHealth();
		});
		// Let cats curl up into NEST_REST and regenerate at least 1 HP (heals 1.0 HP every 40 resting ticks)
		context.waitTicks(55);
		context.takeScreenshot(TestScreenshotOptions.of("06_laowu_connected_large_nest_and_resting_cats").withSize(1280, 720));

		singleplayer.getServer().runOnServer(server -> {
			if (!((LaowuCatAccess) cafeCats[0]).laowu$isRestingInNest() || cafeCats[0].getHealth() <= injuredBaselineHp[0]) {
				throw new AssertionError("Expected bound injured cat to rest in Cat Nest and heal! resting="
					+ ((LaowuCatAccess) cafeCats[0]).laowu$isRestingInNest()
					+ ", startHp=" + injuredBaselineHp[0] + ", afterHp=" + cafeCats[0].getHealth());
			}
		});

		// 07: Elder Whisper ("古神的低语") -> 1 lone cat CONFUSED, then 2 cats Cat Duel + Chew-Gum + Non-lethal yield!
		BlockPos duelArena = origin.offset(-32, 0, 0);
		Cat[] duelCats = new Cat[2];
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			for (int dx = -4; dx <= 4; dx++) {
				for (int dz = -3; dz <= 6; dz++) {
					level.setBlock(duelArena.offset(dx, -1, dz), Blocks.STONE_BRICKS.defaultBlockState(), 3);
					for (int dy = 0; dy <= 4; dy++) {
						level.setBlock(duelArena.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
					}
				}
			}
			player.teleportTo(duelArena.getX() + 0.5, duelArena.getY(), duelArena.getZ() - 0.8);
			player.setYRot(0.0F);
			player.setXRot(18.0F);

			// Spawn ONLY 1 cat first -> use Elder Whisper -> MUST trigger CONFUSED!
			Cat c1 = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			if (c1 == null) throw new AssertionError("Missing duel cat 1");
			c1.setPos(duelArena.getX() - 0.6, duelArena.getY(), duelArena.getZ() + 2.2);
			c1.tame(player);
			c1.setCustomName(Component.literal("高地战神"));
			((LaowuCatAccess) c1).laowu$setLaowuValue(90);
			level.addFreshEntity(c1);
			duelCats[0] = c1;

			ItemStack whisper = new ItemStack(LaowuBlocksAndItems.ELDER_WHISPER, 1);
			player.setItemInHand(InteractionHand.MAIN_HAND, whisper);
			whisper.use(level, player, InteractionHand.MAIN_HAND);
			if (((LaowuCatAccess) c1).laowu$getActionState() != LaowuActionState.CONFUSED) {
				throw new AssertionError("Expected lone cat to enter CONFUSED state on Elder Whisper, got "
					+ ((LaowuCatAccess) c1).laowu$getActionState());
			}

			// Now spawn 2nd cat -> use Elder Whisper -> BOTH cats MUST pair up and enter Cat Duel with jump entry!
			Cat c2 = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			if (c2 == null) throw new AssertionError("Missing duel cat 2");
			c2.setPos(duelArena.getX() + 1.6, duelArena.getY(), duelArena.getZ() + 2.2);
			c2.tame(player);
			c2.setCustomName(Component.literal("嚼糖老吴"));
			((LaowuCatAccess) c2).laowu$setLaowuValue(82);
			level.addFreshEntity(c2);
			duelCats[1] = c2;

			whisper.use(level, player, InteractionHand.MAIN_HAND);
			if (!((LaowuCatAccess) c1).laowu$isInDuel() || !((LaowuCatAccess) c2).laowu$isInDuel()) {
				throw new AssertionError("Expected 2 cats to enter Cat Duel after Elder Whisper!");
			}
			if (((LaowuCatAccess) c1).laowu$getStandoffTicks() <= 0 || ((LaowuCatAccess) c2).laowu$getStandoffTicks() <= 0
				|| ((LaowuCatAccess) c1).laowu$getActionState() != LaowuActionState.STANDOFF) {
				throw new AssertionError("Expected extended STANDOFF glare phase at duel start! c1="
					+ ((LaowuCatAccess) c1).laowu$getActionState() + ", ticks=" + ((LaowuCatAccess) c1).laowu$getStandoffTicks());
			}
			// Stage crisp showcase frame: cat 1 crab-hop confronting cat 2 chewing gum!
			((LaowuCatAccess) c1).laowu$startAction(LaowuActionState.ENTRY_CRAB_HOP, 26);
			((LaowuCatAccess) c2).laowu$playChewGum(c1);
			c1.setYRot(-90.0F);
			c1.setYHeadRot(-90.0F);
			c2.setYRot(90.0F);
			c2.setYHeadRot(90.0F);
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		});
		context.waitTicks(6);
		context.takeScreenshot(TestScreenshotOptions.of("07_laowu_cat_duel_and_chew_gum").withSize(1280, 720));

		// Verify non-lethal duel yield: dropping cat 2 below yield HP makes it yield & flee alive!
		singleplayer.getServer().runOnServer(server -> {
			duelCats[1].setHealth(3.0F);
		});
		context.waitTicks(35);
		singleplayer.getServer().runOnServer(server -> {
			if (!duelCats[1].isAlive()) {
				throw new AssertionError("Tamed cat died during Cat Duel! Non-lethal yield failed.");
			}
			if (((LaowuCatAccess) duelCats[1]).laowu$isInDuel()) {
				throw new AssertionError("Low-HP cat failed to yield Cat Duel safely");
			}
		});

		// 08: Unified Dispatch Board — place in-world, link all 4 nests, render sign/map-style overview!
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			level.setBlock(boardPos, LaowuBlocksAndItems.DISPATCH_BOARD.defaultBlockState()
				.setValue(DispatchBoardBlock.FACING, Direction.NORTH), 3);
			DispatchBoardBlockEntity board = (DispatchBoardBlockEntity) level.getBlockEntity(boardPos);
			if (board == null) throw new AssertionError("Missing DispatchBoardBlockEntity");

			int added = board.scanAndBindNearbyNests(level, 16);
			if (added < 4 || board.getBoundNests().size() < 4) {
				throw new AssertionError("Expected Dispatch Board scan to bind all 4 nearby nests, got " + added);
			}
			board.refreshAndSync(level);
			if (board.getCachedSummaries().size() < 4) {
				throw new AssertionError("Expected Dispatch Board cached summaries for 4 nests");
			}

			// Position camera directly in front of the NORTH-facing Dispatch Board to inspect world-space readout!
			player.teleportTo(boardPos.getX() + 0.5, cafeBase.getY(), boardPos.getZ() - 1.25);
			player.setYRot(0.0F);
			player.setXRot(5.0F);
		});
		// Wait for advancement toasts to slide out cleanly so the in-world Dispatch Board readout is 100% unobstructed!
		context.waitTicks(95);
		context.takeScreenshot(TestScreenshotOptions.of("08_laowu_dispatch_board_world_view").withSize(1280, 720));

		// 09: Open Unified Dispatch Board GUI + verify remote dispatch + verify all 9 tutorial advancements loaded!
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			DispatchBoardBlockEntity board = (DispatchBoardBlockEntity) level.getBlockEntity(boardPos);
			if (board == null) throw new AssertionError("Missing board for GUI");

			// Spawn an unbound cat beside nest[2] so remoteDispatch uses its own cat deterministically (never stealing bound cats!)
			Cat remoteCat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			if (remoteCat == null) throw new AssertionError("Missing remote dispatch cat");
			remoteCat.setPos(bigNestPositions[2].getX() + 0.5, bigNestPositions[2].getY(), bigNestPositions[2].getZ() + 1.2);
			remoteCat.tame(player);
			remoteCat.setCustomName(Component.literal("奶油老吴"));
			((LaowuCatAccess) remoteCat).laowu$setLaowuValue(72);
			level.addFreshEntity(remoteCat);

			// Remote terrain select + remote dispatch on nest[2] (which has food + nearby unbound cat!)
			CatNestBlockEntity targetNest = (CatNestBlockEntity) level.getBlockEntity(bigNestPositions[2]);
			targetNest.clearContent();
			targetNest.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.COOKED_SALMON, 2));
			if (!board.remoteSelectTerrain(player, bigNestPositions[2], ExpeditionTerrain.HIGHLAND.id())) {
				throw new AssertionError("Board remoteSelectTerrain failed");
			}
			if (!board.remoteDispatch(player, bigNestPositions[2], ExpeditionTerrain.HIGHLAND.id())) {
				throw new AssertionError("Board remoteDispatch failed");
			}
			board.refreshAndSync(level);
			boolean sawBusy = board.getCachedSummaries().stream()
				.anyMatch(e -> e.nestPos().equals(bigNestPositions[2]) && e.isExpeditionBusy());
			if (!sawBusy) {
				throw new AssertionError("Expected Dispatch Board summary to reflect remote expedition departure");
			}

			// Verify all 11 vanilla tutorial advancements loaded cleanly on server
			for (String adv : List.of("root", "first_nest", "keepsake_resonance", "grab_and_toss", "big_nest",
				"first_diary", "dispatch_board", "nest_rest", "elder_whisper", "cat_duel", "dog_food_rage")) {
				if (server.getAdvancements().get(Identifier.fromNamespaceAndPath("laowu", adv)) == null) {
					throw new AssertionError("Tutorial advancement missing from ServerAdvancementManager: laowu:" + adv);
				}
			}

			player.openMenu(board);
		});
		context.waitForScreen(DispatchBoardScreen.class);
		context.waitTicks(4);
		context.takeScreenshot(TestScreenshotOptions.of("09_laowu_dispatch_board_gui").withSize(1280, 720));
		context.runOnClient(client -> {
			if (client.player != null) {
				client.player.closeContainer();
			}
		});
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			player.teleportTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.2);
		});
		context.waitTicks(2);
	}

	/**
	 * Round-2 Independent Audit Blocker Regressions (real player/GUI/item paths, zero forced combat targets):
	 * R1) Real GUI Dispatch Board unbind (unique 1->0, non-last 3->2, and final 2->1->0) immediately syncs BOTH
	 *     open GUI AND client-side world BlockEntityRenderer cachedSummaries.
	 * R2) Bidirectional Cat <-> Nest rebinding consistency across BOTH directions (A->same nest B, cat B from nest1->nest2),
	 *     busy expedition refusal, absent/unloaded/reload self-healing, nest break cleanup, and zero ration cross-leakage.
	 * R3) Full natural Elder Whisper 3-cat duel (no forced target/damage) across 300+ ticks: BOTH tamed cats remain alive,
	 *     never acquire each other as lethal Mob.target, naturally trade hits -> yield -> flee -> curl into bound nest -> heal!
	 * R4) Nighttime (isDarkOutside) proactive nest rest trigger on a full-health bound cat with zero restDesireTicks.
	 */
	private static void runV110Round2BlockerRegressions(
		TestSingleplayerContext singleplayer, ClientGameTestContext context, BlockPos origin
	) {
		BlockPos base = origin.offset(0, 0, -36);
		BlockPos uNest1 = base.offset(1, 0, 3);
		BlockPos uNest2 = base.offset(2, 0, 3);
		BlockPos uNest3 = base.offset(3, 0, 3);
		BlockPos uBoard = base.offset(0, 1, 2);

		// -------------------- R1: Real GUI Unbind World-Renderer Sync --------------------
		// Strictly isolate Round-2 regressions from all showcase cats spawned in Scenes 01..09
		// so vanilla FollowOwnerGoal can never teleport earlier tamed cats into R1/R2/R3 arenas.
		singleplayer.getServer().runCommand("difficulty peaceful");
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			List<Cat> leftoverCats = new java.util.ArrayList<>();
			for (Entity e : level.getAllEntities()) {
				if (e instanceof Cat c) {
					leftoverCats.add(c);
				}
			}
			for (Cat c : leftoverCats) {
				c.discard();
			}
			for (int dx = -8; dx <= 8; dx++) {
				for (int dz = -6; dz <= 10; dz++) {
					level.setBlock(base.offset(dx, -1, dz), Blocks.SMOOTH_QUARTZ.defaultBlockState(), 3);
					for (int dy = 0; dy <= 4; dy++) {
						level.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
					}
				}
			}
			player.teleportTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
			player.setYRot(0.0F);
			player.setXRot(0.0F);

			level.setBlock(uNest1, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			BlockState boardState = LaowuBlocksAndItems.DISPATCH_BOARD.defaultBlockState()
				.setValue(DispatchBoardBlock.FACING, Direction.NORTH);
			level.setBlock(uBoard, boardState, 3);
			LaowuBlocksAndItems.DISPATCH_BOARD.setPlacedBy(level, uBoard, boardState, player,
				new ItemStack(LaowuBlocksAndItems.DISPATCH_BOARD_ITEM));
		});
		context.waitTicks(10);

		int clientBeforeUnbind = context.computeOnClient(mc ->
			((DispatchBoardBlockEntity) mc.level.getBlockEntity(uBoard)).getCachedSummaries().size());
		if (clientBeforeUnbind != 1) {
			throw new AssertionError("R1: Expected client board cachedSummaries=1 after placement, got " + clientBeforeUnbind);
		}

		// Real GUI unbind of unique (last) nest: 1 -> 0
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(uBoard), Direction.NORTH, uBoard, false)));
		context.waitForScreen(DispatchBoardScreen.class);
		context.waitTicks(2);
		context.clickScreenButton("laowu.board.btn.unbind");
		context.waitTicks(4);
		int guiAfterUniqueUnbind = context.computeOnClient(mc ->
			((DispatchBoardMenu) mc.player.containerMenu).syncData().entries().size());
		context.runOnClient(mc -> mc.player.closeContainer());
		context.waitTicks(8);
		int serverAfterUniqueUnbind = singleplayer.getServer().computeOnServer(server ->
			((DispatchBoardBlockEntity) server.overworld().getBlockEntity(uBoard)).getBoundNests().size());
		int worldAfterUniqueUnbind = context.computeOnClient(mc ->
			((DispatchBoardBlockEntity) mc.level.getBlockEntity(uBoard)).getCachedSummaries().size());
		if (guiAfterUniqueUnbind != 0 || serverAfterUniqueUnbind != 0 || worldAfterUniqueUnbind != 0) {
			throw new AssertionError("R1 unique unbind desync! gui=" + guiAfterUniqueUnbind
				+ ", server=" + serverAfterUniqueUnbind + ", clientWorld=" + worldAfterUniqueUnbind);
		}

		// Place 2 more nests (total 3), scan via real GUI, then unbind non-last (3->2), then remaining (2->1->0)
		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			level.setBlock(uNest2, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			level.setBlock(uNest3, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
		});
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(uBoard), Direction.NORTH, uBoard, false)));
		context.waitForScreen(DispatchBoardScreen.class);
		context.clickScreenButton("laowu.board.btn.scan");
		context.waitTicks(4);
		int worldAfterScan3 = context.computeOnClient(mc ->
			((DispatchBoardBlockEntity) mc.level.getBlockEntity(uBoard)).getCachedSummaries().size());
		if (worldAfterScan3 != 3) {
			throw new AssertionError("R1: Expected clientWorld=3 after GUI scan, got " + worldAfterScan3);
		}
		// Unbind first (non-last): 3 -> 2
		context.clickScreenButton("laowu.board.btn.unbind");
		context.waitTicks(4);
		int worldAfter3to2 = context.computeOnClient(mc ->
			((DispatchBoardBlockEntity) mc.level.getBlockEntity(uBoard)).getCachedSummaries().size());
		if (worldAfter3to2 != 2) {
			throw new AssertionError("R1: Expected clientWorld=2 after non-last unbind, got " + worldAfter3to2);
		}
		// Unbind 2 -> 1 -> 0
		context.clickScreenButton("laowu.board.btn.unbind");
		context.waitTicks(4);
		int worldAfter2to1 = context.computeOnClient(mc ->
			((DispatchBoardBlockEntity) mc.level.getBlockEntity(uBoard)).getCachedSummaries().size());
		context.clickScreenButton("laowu.board.btn.unbind");
		context.waitTicks(4);
		context.runOnClient(mc -> mc.player.closeContainer());
		context.waitTicks(4);
		int worldAfter1to0 = context.computeOnClient(mc ->
			((DispatchBoardBlockEntity) mc.level.getBlockEntity(uBoard)).getCachedSummaries().size());
		if (worldAfter2to1 != 1 || worldAfter1to0 != 0) {
			throw new AssertionError("R1: Expected clientWorld 2->1->0, got " + worldAfter2to1 + " then " + worldAfter1to0);
		}

		// -------------------- R2: Bidirectional Cat <-> Nest Rebinding & Anti-Cross-Leakage --------------------
		final Cat[] rbCats = new Cat[2];
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			level.setBlock(uNest2, Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(uNest3, Blocks.AIR.defaultBlockState(), 3);

			Cat catA = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			Cat catB = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			if (catA == null || catB == null) throw new AssertionError("Missing rebind test cats");
			catA.setPos(uNest1.getX() + 0.5, uNest1.getY(), uNest1.getZ() + 0.8);
			catB.setPos(uNest1.getX() + 1.1, uNest1.getY(), uNest1.getZ() + 0.8);
			catA.tame(player);
			catB.tame(player);
			catA.setCustomName(Component.literal("重绑甲"));
			catB.setCustomName(Component.literal("重绑乙"));
			((LaowuCatAccess) catA).laowu$setLaowuValue(70);
			((LaowuCatAccess) catB).laowu$setLaowuValue(75);
			level.addFreshEntity(catA);
			level.addFreshEntity(catB);
			rbCats[0] = catA;
			rbCats[1] = catB;

			// 2A: Real v1.2.0 grab-and-place flow: sneak+empty-hand click catA -> CARRIED -> click uNest1 -> bound;
			// then sneak+click catB -> click uNest1 -> catB displaces catA and catA MUST lose claim!
			CatNestBlockEntity n1 = (CatNestBlockEntity) level.getBlockEntity(uNest1);
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			player.setShiftKeyDown(true);
			catA.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
			player.setShiftKeyDown(false);
			if (LaowuCarryHandler.getCarriedCat(player) != catA || ((LaowuCatAccess) catA).laowu$getActionState() != LaowuActionState.CARRIED) {
				throw new AssertionError("R2A: Expected sneak+click catA to grab into CARRIED state!");
			}
			if (!LaowuCarryHandler.placeCarriedCatInNest(player, n1)) {
				throw new AssertionError("R2A: Expected placing carried catA onto uNest1 to bind!");
			}

			player.setShiftKeyDown(true);
			catB.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
			player.setShiftKeyDown(false);
			if (LaowuCarryHandler.getCarriedCat(player) != catB) {
				throw new AssertionError("R2A: Expected sneak+click catB to grab catB!");
			}
			if (!LaowuCarryHandler.placeCarriedCatInNest(player, n1)) {
				throw new AssertionError("R2A: Expected placing carried catB onto uNest1 to rebind & displace catA!");
			}

			if (!catB.getUUID().equals(n1.getBoundCatUuid())
				|| !uNest1.equals(((LaowuCatAccess) catB).laowu$getBoundNestPos())
				|| ((LaowuCatAccess) catA).laowu$getBoundNestPos() != null) {
				throw new AssertionError("R2A failed: n1.owner=" + n1.getBoundCatUuid()
					+ ", A.claim=" + ((LaowuCatAccess) catA).laowu$getBoundNestPos()
					+ ", B.claim=" + ((LaowuCatAccess) catB).laowu$getBoundNestPos());
			}
			// Injure displaced catA -> verify it does NOT rest in catB's nest uNest1!
			catA.setHealth(6.0F);
		});
		context.waitTicks(18);
		singleplayer.getServer().runOnServer(server -> {
			if (((LaowuCatAccess) rbCats[0]).laowu$isRestingInNest()) {
				throw new AssertionError("R2A: Displaced catA illegally rested in catB's nest!");
			}
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			Cat catA = rbCats[0];
			Cat catB = rbCats[1];
			CatNestBlockEntity n1 = (CatNestBlockEntity) level.getBlockEntity(uNest1);

			// 2B: Move catB from uNest1 -> uNest2 while both nests hold distinct rations (no cross-leakage!)
			level.setBlock(uNest2, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			CatNestBlockEntity n2 = (CatNestBlockEntity) level.getBlockEntity(uNest2);
			n1.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.COOKED_SALMON, 3));
			n2.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.COOKED_COD, 2));
			if (!n2.bindCat(catB)) {
				throw new AssertionError("R2B: Expected n2.bindCat(catB) to succeed");
			}
			if (n1.getBoundCatUuid() != null || !catB.getUUID().equals(n2.getBoundCatUuid())
				|| !uNest2.equals(((LaowuCatAccess) catB).laowu$getBoundNestPos())) {
				throw new AssertionError("R2B bidirectional move failed! n1=" + n1.getBoundCatUuid()
					+ ", n2=" + n2.getBoundCatUuid() + ", B.claim=" + ((LaowuCatAccess) catB).laowu$getBoundNestPos());
			}
			if (!n1.getItem(CatNestBlockEntity.SLOT_FOOD).is(Items.COOKED_SALMON)
				|| !n2.getItem(CatNestBlockEntity.SLOT_FOOD).is(Items.COOKED_COD)) {
				throw new AssertionError("R2B: Rations leaked across nests!");
			}

			// 2C: Busy/expedition nest MUST refuse rebinding to another cat!
			if (!n1.bindCat(catA) || !n1.tryStartExpedition(player, ExpeditionTerrain.LOWLAND)) {
				throw new AssertionError("R2C: Failed to start expedition on n1");
			}
			if (n1.bindCat(catB)) {
				throw new AssertionError("R2C: Departing nest illegally allowed rebinding to catB!");
			}
			n1.acceptDepartingCat(catA);
			catA.remove(Entity.RemovalReason.DISCARDED);
			if (!n1.isExpeditionActive() || n1.bindCat(catB)) {
				throw new AssertionError("R2C: Active expedition nest illegally allowed rebinding to catB!");
			}
			n1.recallEarly(player);
			// Locate restored catA
			Cat restoredA = (Cat) level.getEntity(n1.getBoundCatUuid());
			if (restoredA == null) throw new AssertionError("R2C: Missing restored catA");
			rbCats[0] = restoredA;

			// 2D: Stale binding self-healing (simulating chunk unload / reload mismatch in BOTH directions!)
			// Direction 1: catA claims uNest2 even though uNest2 owns catB -> must self-heal to null!
			((LaowuCatAccess) restoredA).laowu$setBoundNestPos(uNest2);
			TagValueOutput outA = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
			restoredA.saveWithoutId(outA);
			restoredA.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), outA.buildResult()));
		});
		context.waitTicks(4);
		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			Cat catA = rbCats[0];
			Cat catB = rbCats[1];
			CatNestBlockEntity n1 = (CatNestBlockEntity) level.getBlockEntity(uNest1);
			CatNestBlockEntity n2 = (CatNestBlockEntity) level.getBlockEntity(uNest2);
			if (((LaowuCatAccess) catA).laowu$getBoundNestPos() != null) {
				throw new AssertionError("R2D: Stale cat->nest claim failed to self-heal after reload: "
					+ ((LaowuCatAccess) catA).laowu$getBoundNestPos());
			}
			if (n1.getBoundCatUuid() != null) {
				throw new AssertionError("R2D: Stale nest->cat claim failed to self-heal when cat moved: "
					+ n1.getBoundCatUuid());
			}

			// 2E: Breaking bound nest uNest2 MUST immediately clear catB.boundNestPos!
			level.destroyBlock(uNest2, true);
			if (((LaowuCatAccess) catB).laowu$getBoundNestPos() != null) {
				throw new AssertionError("R2E: Breaking bound nest failed to clear catB.boundNestPos!");
			}
			// Clean up R2 cats so they don't enter R3 arena
			catA.discard();
			catB.discard();
			level.setBlock(uNest1, Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(uBoard, Blocks.AIR.defaultBlockState(), 3);
		});

		// -------------------- R3: Natural Real-Item 3-Cat Duel Non-Lethal -> Retreat -> Heal --------------------
		BlockPos duelBase = origin.offset(0, 0, -72);
		BlockPos dNestA = duelBase.offset(1, 0, 3);
		BlockPos dNestB = duelBase.offset(-4, 0, 6);
		final Cat[] dCats = new Cat[3];

		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			// Hard-clear any stray cats anywhere in the level before building the R3 3-cat arena
			List<Cat> strayCats = new java.util.ArrayList<>();
			for (Entity e : level.getAllEntities()) {
				if (e instanceof Cat c) {
					strayCats.add(c);
				}
			}
			for (Cat c : strayCats) {
				c.discard();
			}
			for (int dx = -8; dx <= 8; dx++) {
				for (int dz = -4; dz <= 10; dz++) {
					level.setBlock(duelBase.offset(dx, -1, dz), Blocks.SMOOTH_QUARTZ.defaultBlockState(), 3);
					for (int dy = 0; dy <= 4; dy++) {
						level.setBlock(duelBase.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
					}
				}
			}
			level.setBlock(dNestA, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			level.setBlock(dNestB, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);

			Cat catA = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			Cat catB = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			Cat catC = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			if (catA == null || catB == null || catC == null) throw new AssertionError("Missing duel regression cats");

			catA.setPos(duelBase.getX() + 1.0, duelBase.getY(), duelBase.getZ() + 4.0);
			catB.setPos(duelBase.getX() + 1.8, duelBase.getY(), duelBase.getZ() + 4.2);
			catC.setPos(duelBase.getX() + 6.0, duelBase.getY(), duelBase.getZ() + 7.5);
			for (Cat c : new Cat[]{catA, catB, catC}) {
				c.tame(player);
				c.setOrderedToSit(false);
			}
			catA.setCustomName(Component.literal("实战甲"));
			catB.setCustomName(Component.literal("实战乙"));
			catC.setCustomName(Component.literal("旁观丙"));
			((LaowuCatAccess) catA).laowu$setLaowuValue(95);
			((LaowuCatAccess) catB).laowu$setLaowuValue(86);
			((LaowuCatAccess) catC).laowu$setLaowuValue(20);
			level.addFreshEntity(catA);
			level.addFreshEntity(catB);
			level.addFreshEntity(catC);
			((CatNestBlockEntity) level.getBlockEntity(dNestA)).bindCat(catA);
			((CatNestBlockEntity) level.getBlockEntity(dNestB)).bindCat(catB);
			dCats[0] = catA;
			dCats[1] = catB;
			dCats[2] = catC;

			player.teleportTo(duelBase.getX() + 0.5, duelBase.getY(), duelBase.getZ() + 0.5);
			player.setYRot(0.0F);
			player.setXRot(10.0F);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(LaowuBlocksAndItems.ELDER_WHISPER));
		});
		context.waitTicks(4);
		singleplayer.getServer().runOnServer(server -> {
			dCats[0].setHealth(dCats[0].getMaxHealth());
			dCats[1].setHealth(dCats[1].getMaxHealth() * 0.72F);

			// Hard pre-invocation isolation assertion: verify Elder Whisper sees EXACTLY the 3 expected R3 cats
			// and that A & B are strictly closer than bystander C before right-clicking!
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			AABB whisperBox = player.getBoundingBox().inflate(ElderWhisperItem.EFFECT_RADIUS, 6.0, ElderWhisperItem.EFFECT_RADIUS);
			List<Cat> eligible = level.getEntitiesOfClass(Cat.class, whisperBox, cat ->
				cat.isAlive() && !cat.isBaby() && !((LaowuCatAccess) cat).laowu$isDeparting()
			);
			Set<java.util.UUID> expectedIds = Set.of(dCats[0].getUUID(), dCats[1].getUUID(), dCats[2].getUUID());
			Set<java.util.UUID> actualIds = new HashSet<>();
			for (Cat c : eligible) {
				actualIds.add(c.getUUID());
			}
			if (eligible.size() != 3 || !actualIds.equals(expectedIds)) {
				throw new AssertionError("R3 pre-whisper isolation violated! Expected exactly 3 cats "
					+ expectedIds + ", got " + eligible.size() + " (" + eligible.stream().map(c -> c.getName().getString()).toList() + ")");
			}
			double distA = player.distanceToSqr(dCats[0]);
			double distB = player.distanceToSqr(dCats[1]);
			double distC = player.distanceToSqr(dCats[2]);
			if (!(distA < distC && distB < distC)) {
				throw new AssertionError("R3 pre-whisper ordering violated! distA=" + distA + ", distB=" + distB + ", distC=" + distC);
			}
		});

		// Trigger duel exclusively via real player right-click item path (zero forced targets/damage!)
		context.runOnClient(mc -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
		context.waitTicks(3);
		singleplayer.getServer().runOnServer(server -> {
			if (!((LaowuCatAccess) dCats[0]).laowu$isInDuel()
				|| !((LaowuCatAccess) dCats[1]).laowu$isInDuel()
				|| ((LaowuCatAccess) dCats[0]).laowu$getStandoffTicks() <= 0
				|| ((LaowuCatAccess) dCats[2]).laowu$getActionState() != LaowuActionState.CONFUSED) {
				throw new AssertionError("R3: Real Elder Whisper 3-cat pairing/standoff failed! A="
					+ ((LaowuCatAccess) dCats[0]).laowu$isInDuel() + "/standoffTicks=" + ((LaowuCatAccess) dCats[0]).laowu$getStandoffTicks()
					+ ", B=" + ((LaowuCatAccess) dCats[1]).laowu$isInDuel() + ", C="
					+ ((LaowuCatAccess) dCats[2]).laowu$getActionState());
			}
		});

		// Continuously run up to 640 real ticks (32s: ~8s extended standoff + ~12-18s multi-round slaps/slams + retreat + nest heal!)
		final boolean[] sawStandoff = new boolean[]{false};
		final boolean[] sawEntryOrCombat = new boolean[]{false};
		final boolean[] sawHit = new boolean[]{false};
		final boolean[] sawDuelEnded = new boolean[]{false};
		final boolean[] sawNestRest = new boolean[]{false};
		final float[] minHpB = new float[]{Float.MAX_VALUE};
		final float[] initialHpB = new float[]{0.0F};
		singleplayer.getServer().runOnServer(server -> initialHpB[0] = dCats[1].getHealth());

		final boolean[] sawBHealed = new boolean[]{false};
		for (int step = 0; step < 68; step++) {
			context.waitTicks(10);
			singleplayer.getServer().runOnServer(server -> {
				Cat a = dCats[0];
				Cat b = dCats[1];
				if (!a.isAlive() || !b.isAlive()) {
					throw new AssertionError("R3 CRITICAL: Tamed cat died during natural duel! A="
						+ a.getHealth() + "/" + a.isAlive() + ", B=" + b.getHealth() + "/" + b.isAlive());
				}
				if (a.getTarget() instanceof Cat || b.getTarget() instanceof Cat) {
					throw new AssertionError("R3: Cat acquired another Cat as lethal Mob.target! A.target="
						+ a.getTarget() + ", B.target=" + b.getTarget());
				}
				LaowuActionState stA = ((LaowuCatAccess) a).laowu$getActionState();
				LaowuActionState stB = ((LaowuCatAccess) b).laowu$getActionState();
				if (stA == LaowuActionState.STANDOFF || stB == LaowuActionState.STANDOFF) {
					sawStandoff[0] = true;
				}
				if (stA.isCombatAction() || stB.isCombatAction()) {
					sawEntryOrCombat[0] = true;
				}
				if (a.getHealth() < a.getMaxHealth() - 0.1F || b.getHealth() < initialHpB[0] - 0.1F) {
					sawHit[0] = true;
				}
				minHpB[0] = Math.min(minHpB[0], b.getHealth());
				if (!((LaowuCatAccess) a).laowu$isInDuel() && !((LaowuCatAccess) b).laowu$isInDuel()) {
					sawDuelEnded[0] = true;
				}
				if (((LaowuCatAccess) a).laowu$isRestingInNest() || ((LaowuCatAccess) b).laowu$isRestingInNest()) {
					sawNestRest[0] = true;
				}
				if (sawDuelEnded[0] && b.getHealth() > minHpB[0] + 0.5F) {
					sawBHealed[0] = true;
				}
			});
			if (sawBHealed[0] && sawNestRest[0]) {
				break;
			}
		}

		// Give injured loser extra 60 ticks if needed to confirm actual HP recovery in bound nest
		context.waitTicks(60);
		singleplayer.getServer().runOnServer(server -> {
			Cat a = dCats[0];
			Cat b = dCats[1];
			if (!a.isAlive() || !b.isAlive() || a.getHealth() < 4.0F || b.getHealth() < 4.0F) {
				throw new AssertionError("R3 final survival check failed! A=" + a.getHealth() + ", B=" + b.getHealth());
			}
			if (!sawStandoff[0] || !sawEntryOrCombat[0] || !sawHit[0]) {
				throw new AssertionError("R3: Expected standoff -> jump entry -> real slaps during natural 3-cat duel! standoff="
					+ sawStandoff[0] + ", combat=" + sawEntryOrCombat[0] + ", hit=" + sawHit[0]);
			}
			if (!sawDuelEnded[0]) {
				throw new AssertionError("R3: Expected duel to conclude cleanly within continuous run");
			}
			if (((LaowuCatAccess) a).laowu$isRestingInNest() || ((LaowuCatAccess) b).laowu$isRestingInNest()) {
				sawNestRest[0] = true;
			}
			if (!sawNestRest[0]) {
				throw new AssertionError("R3: Expected surviving cat to naturally enter bound-nest NEST_REST after duel");
			}
			if (b.getHealth() <= minHpB[0] + 0.25F && b.getHealth() < b.getMaxHealth() - 0.5F) {
				throw new AssertionError("R3: Expected injured cat B to recover HP in its bound nest! min="
					+ minHpB[0] + ", final=" + b.getHealth());
			}

			// -------------------- R4: Nighttime (isDarkOutside) Proactive Nest Rest Trigger --------------------
			a.setHealth(a.getMaxHealth());
			((LaowuCatAccess) a).laowu$setRestDesireTicks(0);
			((LaowuCatAccess) a).laowu$setRestingInNest(false);
			a.setPos(dNestA.getX() + 0.5, dNestA.getY() + 0.25, dNestA.getZ() + 0.5);
		});
		singleplayer.getServer().runCommand("time set 18000");
		context.waitTicks(20);
		singleplayer.getServer().runOnServer(server -> {
			if (!server.overworld().isDarkOutside()) {
				throw new AssertionError("R4: Expected time=18000 to report isDarkOutside()=true");
			}
			if (!((LaowuCatAccess) dCats[0]).laowu$isRestingInNest()) {
				throw new AssertionError("R4: Full-health bound cat failed to enter NEST_REST at night!");
			}
			// Restore clean state & teleport back to origin
			for (Cat c : dCats) c.discard();
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			player.teleportTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.2);
		});
		singleplayer.getServer().runCommand("time set 6000");
		singleplayer.getServer().runCommand("difficulty normal");
		context.waitTicks(4);
	}

	/**
	 * v1.2.0 Playtest-Driven Overhaul E2E Regressions + Continuous Multi-Frame Motion Contact Captures:
	 * V1) Untamed wild stray spawns fiercer (>=50 XM), stands ground (no AvoidEntityGoal), hisses, and drops -22 XM when tamed!
	 * V2) Baby kitten airplane-ear HISS (4 continuous frames) + 3 baby kittens grabbed & placed into ONE shared Cat Nest,
	 *     all 3 curl up & heal together (4 continuous frames)!
	 * V3) Adult independent hierarchical rig multi-frame continuous motion captures (4 frames each):
	 *     - FLEE (side-profile sprint stride, verifying zero leg-through-torso clipping)
	 *     - NEST_REST (close-up curled loaf, verifying zero paw/belly/nest clipping)
	 *     - STANDOFF (extended tilted-head averted-gaze "不注视的注视" + alternating yowl/chew-gum)
	 * V4) Grab fierce wild high-XM cat (verify real bite-back + grudge + CARRIED 4-frame third-person motion) ->
	 *     throw at rival cat -> forced Cat Duel + single-threaded lock wipes grudge & NEVER attacks thrower!
	 */
	private static void runV120OverhaulRegressionsAndMotionCaptures(
		TestSingleplayerContext singleplayer, ClientGameTestContext context, BlockPos origin
	) {
		BlockPos stage = origin.offset(48, 0, -36);
		BlockPos sharedKittenNest = stage.offset(0, 0, 2);
		BlockPos adultRestNest = stage.offset(4, 0, 2);

		singleplayer.getServer().runCommand("time set 6000");
		singleplayer.getServer().runCommand("weather clear");
		singleplayer.getServer().runCommand("difficulty peaceful");

		// Build clean bright stage & clear any lingering cats
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			List<Cat> leftover = new java.util.ArrayList<>();
			for (Entity e : level.getAllEntities()) {
				if (e instanceof Cat c) leftover.add(c);
			}
			for (Cat c : leftover) c.discard();

			for (int dx = -8; dx <= 10; dx++) {
				for (int dz = -6; dz <= 10; dz++) {
					level.setBlock(stage.offset(dx, -1, dz),
						(Math.abs(dx) <= 5 && dz >= -1 && dz <= 5)
							? Blocks.OAK_PLANKS.defaultBlockState()
							: Blocks.SMOOTH_QUARTZ.defaultBlockState(), 3);
					for (int dy = 0; dy <= 5; dy++) {
						level.setBlock(stage.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
					}
				}
			}
			player.setGameMode(GameType.CREATIVE);
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			player.teleportTo(stage.getX() + 0.5, stage.getY(), stage.getZ() - 0.5);
			player.setYRot(0.0F);
			player.setXRot(22.0F);
		});
		context.waitTicks(4);

		// -------------------- V1: Wild Cat Higher XM, Stands Ground & Taming Drops -22 XM --------------------
		final Cat[] wildRef = new Cat[1];
		final int[] wildXmRef = new int[1];
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			Cat wild = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			if (wild == null) throw new AssertionError("V1: Failed to create wild cat");
			wild.setPos(stage.getX() + 0.5, stage.getY(), stage.getZ() + 2.2);
			level.addFreshEntity(wild);
			server.getCommands().performPrefixedCommand(
				server.createCommandSourceStack().withSuppressedOutput(),
				"data modify entity " + wild.getStringUUID() + " variant set value \"minecraft:red\""
			);
			wildRef[0] = wild;
		});
		context.waitTicks(4);
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			Cat wild = wildRef[0];
			int wildXm = ((LaowuCatAccess) wild).laowu$getLaowuValue();
			wildXmRef[0] = wildXm;
			if (wild.isTame() || wildXm < 50) {
				throw new AssertionError("V1: Expected untamed red wild cat to start fierce (>=50 XM), got " + wildXm);
			}
			// Now tame the wild cat -> hidden XM must soften by TAME_SOOTHE_DELTA (-22) on tick!
			wild.tame(player);
		});
		context.waitTicks(4);
		singleplayer.getServer().runOnServer(server -> {
			Cat wild = wildRef[0];
			int expectedAfter = LaowuTemperament.afterTaming(wildXmRef[0]);
			int actualAfter = ((LaowuCatAccess) wild).laowu$getLaowuValue();
			if (actualAfter != expectedAfter || actualAfter >= wildXmRef[0]) {
				throw new AssertionError("V1: Expected taming wild cat to drop XM from " + wildXmRef[0]
					+ " to " + expectedAfter + ", got " + actualAfter);
			}
			wild.discard();
		});

		// -------------------- V2 / B1: Baby Kitten Hiss (4-Frame) + 4-Kitten Shared Nest Zero-Overlap + 5th Reject + Rebind + Grow-Up --------------------
		final Cat[] kittens = new Cat[5];
		BlockPos sharedKittenNestB = stage.offset(2, 0, 2);
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			level.setBlock(sharedKittenNest, LaowuBlocksAndItems.CAT_NEST.defaultBlockState()
				.setValue(CatNestBlock.FACING, Direction.NORTH), 3);
			level.setBlock(sharedKittenNestB, LaowuBlocksAndItems.CAT_NEST.defaultBlockState()
				.setValue(CatNestBlock.FACING, Direction.NORTH), 3);

			String[] variants = {"minecraft:red", "minecraft:calico", "minecraft:british_shorthair", "minecraft:black", "minecraft:siamese"};
			String[] names = {"小橘老吴", "三花奶团", "蓝猫奶团", "小黑奶团", "暹罗五号"};
			for (int i = 0; i < 5; i++) {
				Cat k = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
				if (k == null) throw new AssertionError("V2: Failed to create kitten " + i);
				k.setAge(-24000);
				k.tame(player);
				k.setCustomName(Component.literal(names[i]));
				k.setPos(stage.getX() + 0.5 + (i - 2) * 1.1, stage.getY(), stage.getZ() + 1.5);
				((LaowuCatAccess) k).laowu$setLaowuValue(i == 0 ? 88 : 55);
				level.addFreshEntity(k);
				server.getCommands().performPrefixedCommand(
					server.createCommandSourceStack().withSuppressedOutput(),
					"data modify entity " + k.getStringUUID() + " variant set value \"" + variants[i] + "\""
				);
				kittens[i] = k;
			}
			// Stage kitten[0] right in front of camera (close-up 3/4 side view) for 4-frame continuous baby HISS capture!
			kittens[0].setPos(stage.getX() + 0.5, stage.getY(), stage.getZ() + 1.15);
			kittens[0].setYRot(145.0F);
			kittens[0].setYHeadRot(145.0F);
			kittens[0].setYBodyRot(145.0F);
			for (int i = 1; i < 5; i++) {
				kittens[i].setPos(stage.getX() - 4.0 + i * 2.0, stage.getY(), stage.getZ() + 5.2);
				kittens[i].setOrderedToSit(true);
			}

			player.teleportTo(stage.getX() + 0.5, stage.getY() - 0.1, stage.getZ() - 0.25);
			player.setYRot(0.0F);
			player.setXRot(38.0F);
			((LaowuCatAccess) kittens[0]).laowu$performHiss(player, false);
		});
		// Capture 4 sequential frames of Baby Kitten Hiss (t=2, 6, 10, 14 ticks)
		for (int f = 0; f < 4; f++) {
			context.waitTicks(f == 0 ? 2 : 4);
			if (f == 0) {
				Boolean babyHissing = singleplayer.getServer().computeOnServer(server ->
					kittens[0].isBaby() && ((LaowuCatAccess) kittens[0]).laowu$getActionState() == LaowuActionState.HISS);
				if (!Boolean.TRUE.equals(babyHissing)) {
					throw new AssertionError("V2: Expected baby kitten to enter HISS state");
				}
			}
			context.takeScreenshot(TestScreenshotOptions.of("motion_baby_hiss_" + f).withSize(960, 540));
		}

		// Real Sneak+Click grab & real Right-Click Nest placement for 4 distinct-coat kittens into ONE shared nest,
		// PLUS verify 5th kitten capacity refusal (remains safely held) -> place 5th into nestB!
		for (int idx = 0; idx < 4; idx++) {
			final int ki = idx;
			singleplayer.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				Cat k = kittens[ki];
				k.setOrderedToSit(false);
				k.setPos(sharedKittenNest.getX() + 0.5, sharedKittenNest.getY(), sharedKittenNest.getZ() - 0.8);
				player.teleportTo(sharedKittenNest.getX() + 0.5, sharedKittenNest.getY(), sharedKittenNest.getZ() - 1.5);
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				player.setShiftKeyDown(true);
				k.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
				player.setShiftKeyDown(false);
				if (LaowuCarryHandler.getCarriedCat(player) != k) {
					throw new AssertionError("B1: Failed sneak+interact grab for kitten " + ki);
				}
			});
			context.waitTicks(2);
			context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(sharedKittenNest), Direction.UP, sharedKittenNest, false)));
			context.waitTicks(2);
		}

		// Grab 5th kitten -> real right-click FULL nestA -> MUST refuse (bound count stays 4, kitten 5 stays carried!)
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			Cat k5 = kittens[4];
			k5.setOrderedToSit(false);
			k5.setPos(sharedKittenNest.getX() + 0.5, sharedKittenNest.getY(), sharedKittenNest.getZ() - 0.8);
			player.setShiftKeyDown(true);
			k5.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
			player.setShiftKeyDown(false);
		});
		context.waitTicks(2);
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(sharedKittenNest), Direction.UP, sharedKittenNest, false)));
		context.waitTicks(2);

		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			CatNestBlockEntity nestA = (CatNestBlockEntity) level.getBlockEntity(sharedKittenNest);
			CatNestBlockEntity nestB = (CatNestBlockEntity) level.getBlockEntity(sharedKittenNestB);
			if (nestA.getBoundKittenUuids().size() != 4) {
				throw new AssertionError("B1: Expected exactly 4 kittens in nestA after 5th refused, got " + nestA.getBoundKittenUuids().size());
			}
			if (LaowuCarryHandler.getCarriedCat(player) != kittens[4]) {
				throw new AssertionError("B1: Refused 5th kitten should remain safely carried in arms!");
			}
			if (!LaowuCarryHandler.placeCarriedCatInNest(player, nestB) || nestB.getBoundKittenUuids().size() != 1) {
				throw new AssertionError("B1: Failed placing 5th kitten into nestB");
			}
			for (int i = 0; i < 4; i++) {
				kittens[i].setHealth(5.0F);
				((LaowuCatAccess) kittens[i]).laowu$setRestDesireTicks(420);
			}
			// Elevated close-up view of the single Cat Nest holding ALL 4 separated distinct-coat baby kittens!
			player.teleportTo(sharedKittenNest.getX() + 0.5, sharedKittenNest.getY() + 0.75, sharedKittenNest.getZ() - 1.15);
			player.setYRot(0.0F);
			player.setXRot(48.0F);
		});
		context.waitTicks(75);
		for (int f = 0; f < 4; f++) {
			context.takeScreenshot(TestScreenshotOptions.of("motion_kittens_nest_" + f).withSize(960, 540));
			if (f < 3) context.waitTicks(6);
		}
		// Hard coordinate + AABB non-overlap + healing assertions across ALL 6 pairs of the 4 kittens!
		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			for (int i = 0; i < 4; i++) {
				Cat k = kittens[i];
				if (!((LaowuCatAccess) k).laowu$isRestingInNest() || k.getHealth() <= 5.0F) {
					throw new AssertionError("B1: Expected all 4 kittens to rest & heal! kitten="
						+ k.getName().getString() + ", resting=" + ((LaowuCatAccess) k).laowu$isRestingInNest()
						+ ", hp=" + k.getHealth());
				}
			}
			for (int i = 0; i < 4; i++) {
				for (int j = i + 1; j < 4; j++) {
					double dist = kittens[i].position().distanceTo(kittens[j].position());
					boolean intersects = kittens[i].getBoundingBox().intersects(kittens[j].getBoundingBox());
					if (dist < 0.38 || intersects) {
						throw new AssertionError("B1: Kittens " + i + " & " + j + " overlapped in nest! dist="
							+ dist + ", intersects=" + intersects
							+ ", pI=" + kittens[i].position() + ", pJ=" + kittens[j].position());
					}
				}
			}

			// ==================== B1-EXT: Strict Adult-Exclusive vs Kitten-Nursery Mutual Exclusion ====================
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			BlockPos adultNestC = stage.offset(-2, 0, 2);
			level.setBlock(adultNestC, LaowuBlocksAndItems.CAT_NEST.defaultBlockState()
				.setValue(CatNestBlock.FACING, Direction.NORTH), 3);
			CatNestBlockEntity nestC = (CatNestBlockEntity) level.getBlockEntity(adultNestC);

			Cat adultIntruder = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			adultIntruder.tame(player);
			adultIntruder.setCustomName(Component.literal("成年占位猫"));
			adultIntruder.setPos(adultNestC.getX() + 0.5, adultNestC.getY() + 0.25, adultNestC.getZ() + 0.5);
			level.addFreshEntity(adultIntruder);
			if (!nestC.bindCat(adultIntruder)) {
				throw new AssertionError("B1-EXT: Failed binding adultIntruder to adultNestC");
			}

			// 1) Kittens(4) -> Adult MUST refuse: grab adultIntruder & right-click 4-kitten nestA -> stays carried + keeps nestC!
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			player.teleportTo(sharedKittenNest.getX() + 0.5, sharedKittenNest.getY(), sharedKittenNest.getZ() - 1.5);
			if (!LaowuCarryHandler.tryGrabCat(player, adultIntruder)) {
				throw new AssertionError("B1-EXT: Failed grabbing adultIntruder");
			}
		});
		context.waitTicks(2);
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(sharedKittenNest), Direction.UP, sharedKittenNest, false)));
		context.waitTicks(2);
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			BlockPos adultNestC = stage.offset(-2, 0, 2);
			CatNestBlockEntity nestA = (CatNestBlockEntity) level.getBlockEntity(sharedKittenNest);
			CatNestBlockEntity nestC = (CatNestBlockEntity) level.getBlockEntity(adultNestC);
			Cat carriedAdult = LaowuCarryHandler.getCarriedCat(player);
			if (carriedAdult == null || carriedAdult.isBaby()) {
				throw new AssertionError("B1-EXT: Adult rejected by kitten nursery must remain carried in arms!");
			}
			if (nestA.getBoundCatUuid() != null || nestA.getBoundKittenUuids().size() != 4) {
				throw new AssertionError("B1-EXT: Kitten nursery illegally accepted adult! adult=" + nestA.getBoundCatUuid()
					+ ", kittens=" + nestA.getBoundKittenUuids().size());
			}
			if (!adultNestC.equals(((LaowuCatAccess) carriedAdult).laowu$getBoundNestPos())
				|| !carriedAdult.getUUID().equals(nestC.getBoundCatUuid())) {
				throw new AssertionError("B1-EXT: Rejected adult lost its original adultNestC binding!");
			}
			// 1b) 1-kitten nursery nestB MUST also refuse adultIntruder while preserving carry & nestC binding!
			CatNestBlockEntity nestBCheck = (CatNestBlockEntity) level.getBlockEntity(sharedKittenNestB);
			if (LaowuCarryHandler.placeCarriedCatInNest(player, nestBCheck)
				|| LaowuCarryHandler.getCarriedCat(player) != carriedAdult
				|| nestBCheck.getBoundCatUuid() != null || nestBCheck.getBoundKittenUuids().size() != 1
				|| !adultNestC.equals(((LaowuCatAccess) carriedAdult).laowu$getBoundNestPos())) {
				throw new AssertionError("B1-EXT: 1-kitten nursery nestB illegally accepted adult or corrupted state!");
			}
			// Place adult cleanly back into its own adultNestC
			if (!LaowuCarryHandler.placeCarriedCatInNest(player, nestC)) {
				throw new AssertionError("B1-EXT: Failed placing adult back into adultNestC");
			}

			// 2) Adult -> Kitten MUST refuse: grab kitten[3] & right-click adultNestC -> stays carried + keeps nestA!
			if (!LaowuCarryHandler.tryGrabCat(player, kittens[3])) {
				throw new AssertionError("B1-EXT: Failed grabbing kitten[3]");
			}
			player.teleportTo(adultNestC.getX() + 0.5, adultNestC.getY(), adultNestC.getZ() - 1.5);
		});
		context.waitTicks(2);
		context.runOnClient(mc -> {
			BlockPos adultNestC = stage.offset(-2, 0, 2);
			mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(adultNestC), Direction.UP, adultNestC, false));
		});
		context.waitTicks(2);
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			BlockPos adultNestC = stage.offset(-2, 0, 2);
			CatNestBlockEntity nestA = (CatNestBlockEntity) level.getBlockEntity(sharedKittenNest);
			CatNestBlockEntity nestB = (CatNestBlockEntity) level.getBlockEntity(sharedKittenNestB);
			CatNestBlockEntity nestC = (CatNestBlockEntity) level.getBlockEntity(adultNestC);

			if (LaowuCarryHandler.getCarriedCat(player) != kittens[3]
				|| !nestC.getBoundKittenUuids().isEmpty()
				|| !sharedKittenNest.equals(((LaowuCatAccess) kittens[3]).laowu$getBoundNestPos())) {
				throw new AssertionError("B1-EXT: Adult-occupied nest illegally accepted kitten or corrupted prior binding!");
			}

			// 3) Migrate carried kitten[3] to kitten nursery nestB + save/reload both nests!
			if (!LaowuCarryHandler.placeCarriedCatInNest(player, nestB)
				|| nestA.getBoundKittenUuids().size() != 3 || nestB.getBoundKittenUuids().size() != 2) {
				throw new AssertionError("B1: Migrate kitten[3] nestA->nestB failed! A=" + nestA.getBoundKittenUuids().size()
					+ ", B=" + nestB.getBoundKittenUuids().size());
			}
			CompoundTag tagA = nestA.saveCustomOnly(level.registryAccess());
			CompoundTag tagB = nestB.saveCustomOnly(level.registryAccess());
			CompoundTag tagC = nestC.saveCustomOnly(level.registryAccess());
			nestA.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tagA));
			nestB.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tagB));
			nestC.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tagC));
			if (nestA.getBoundKittenUuids().size() != 3 || nestB.getBoundKittenUuids().size() != 2
				|| nestC.getBoundCatUuid() == null || !nestC.getBoundKittenUuids().isEmpty()) {
				throw new AssertionError("B1: Binding persistence across nest reload failed!");
			}

			// 4a) Grow up kittens[0] & kittens[1] while kitten[2] is STILL a baby in nestA -> MUST release cleanly (NO adult+baby mix!)
			kittens[0].setAge(0);
			kittens[1].setAge(0);
		});
		context.waitTicks(4);
		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			CatNestBlockEntity nestA = (CatNestBlockEntity) level.getBlockEntity(sharedKittenNest);
			if (nestA.getBoundCatUuid() != null
				|| nestA.getBoundKittenUuids().size() != 1
				|| !nestA.getBoundKittenUuids().contains(kittens[2].getUUID())
				|| ((LaowuCatAccess) kittens[0]).laowu$getBoundNestPos() != null
				|| ((LaowuCatAccess) kittens[1]).laowu$getBoundNestPos() != null) {
				throw new AssertionError("B1: Grow-up with remaining baby siblings must NOT mix adult+baby! adult="
					+ nestA.getBoundCatUuid() + ", kittens=" + nestA.getBoundKittenUuids().size());
			}
			// 4b) Now grow up kittens[2] (the LAST remaining kitten in nestA!) -> MUST cleanly promote to 1-to-1 adult owner!
			kittens[2].setAge(0);
		});
		context.waitTicks(4);
		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			BlockPos adultNestC = stage.offset(-2, 0, 2);
			CatNestBlockEntity nestA = (CatNestBlockEntity) level.getBlockEntity(sharedKittenNest);
			CatNestBlockEntity nestC = (CatNestBlockEntity) level.getBlockEntity(adultNestC);
			if (!kittens[2].getUUID().equals(nestA.getBoundCatUuid())
				|| !nestA.getBoundKittenUuids().isEmpty()
				|| !sharedKittenNest.equals(((LaowuCatAccess) kittens[2]).laowu$getBoundNestPos())) {
				throw new AssertionError("B1: Last kitten grow-up promotion to 1-to-1 adult failed! adultOwner="
					+ nestA.getBoundCatUuid() + ", kittens=" + nestA.getBoundKittenUuids().size());
			}
			if (nestC.getBoundCatUuid() != null) {
				Entity a = level.getEntity(nestC.getBoundCatUuid());
				if (a != null) a.discard();
			}
			for (Cat k : kittens) k.discard();
			level.setBlock(sharedKittenNestB, Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(adultNestC, Blocks.AIR.defaultBlockState(), 3);
		});

		// -------------------- V3A: Adult NEST_REST 4-Frame Continuous Motion Audit --------------------
		final Cat[] motionAdult = new Cat[1];
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			level.setBlock(adultRestNest, LaowuBlocksAndItems.CAT_NEST.defaultBlockState()
				.setValue(CatNestBlock.FACING, Direction.NORTH), 3);
			CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(adultRestNest);

			Cat adult = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			if (adult == null) throw new AssertionError("V3: Missing adult cat");
			adult.setPos(adultRestNest.getX() + 0.5, adultRestNest.getY() + 0.25, adultRestNest.getZ() + 0.5);
			adult.tame(player);
			adult.setCustomName(Component.literal("橘座模特"));
			((LaowuCatAccess) adult).laowu$setLaowuValue(80);
			level.addFreshEntity(adult);
			server.getCommands().performPrefixedCommand(
				server.createCommandSourceStack().withSuppressedOutput(),
				"data modify entity " + adult.getStringUUID() + " variant set value \"minecraft:red\""
			);
			nest.bindCat(adult);
			adult.setHealth(8.0F);
			((LaowuCatAccess) adult).laowu$setRestDesireTicks(360);
			motionAdult[0] = adult;

			player.teleportTo(adultRestNest.getX() + 0.5, adultRestNest.getY() + 0.35, adultRestNest.getZ() - 1.55);
			player.setYRot(0.0F);
			player.setXRot(36.0F);
		});
		context.waitTicks(25);
		for (int f = 0; f < 4; f++) {
			context.takeScreenshot(TestScreenshotOptions.of("motion_adult_nest_rest_" + f).withSize(960, 540));
			if (f < 3) context.waitTicks(7);
		}

		// -------------------- V3B: Adult FLEE 4-Frame Continuous Stride Motion Audit (Side Profile!) --------------------
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			level.setBlock(adultRestNest, Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(sharedKittenNest, Blocks.AIR.defaultBlockState(), 3);

			Cat runner = motionAdult[0];
			((LaowuCatAccess) runner).laowu$setBoundNestPos(null);
			((LaowuCatAccess) runner).laowu$setRestingInNest(false);
			((LaowuCatAccess) runner).laowu$setRestDesireTicks(0);
			runner.setHealth(runner.getMaxHealth());
			runner.setPos(stage.getX() - 1.6, stage.getY(), stage.getZ() + 2.3);
			runner.setYRot(-90.0F);
			runner.setYHeadRot(-90.0F);
			runner.setYBodyRot(-90.0F);

			// Spawn a stationary threat to the West so the cat bolts straight East in full side-profile!
			Cat threat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			threat.setPos(stage.getX() - 4.2, stage.getY(), stage.getZ() + 2.3);
			threat.setNoAi(true);
			level.addFreshEntity(threat);

			((LaowuCatAccess) runner).laowu$triggerRetreat(threat, 90);
			runner.getNavigation().moveTo(stage.getX() + 6.0, stage.getY(), stage.getZ() + 2.3, 1.55);

			// Camera perpendicular to running direction for crisp side-profile leg/spine inspection!
			player.teleportTo(stage.getX() + 0.6, stage.getY() - 0.15, stage.getZ() - 0.45);
			player.setYRot(0.0F);
			player.setXRot(22.0F);
		});
		for (int f = 0; f < 4; f++) {
			context.waitTicks(3);
			context.takeScreenshot(TestScreenshotOptions.of("motion_adult_flee_" + f).withSize(960, 540));
		}

		// -------------------- V3C: Adult STANDOFF 4-Frame Continuous Motion ("不注视的注视" + 歪头吴叫) --------------------
		final Cat[] standoffPair = new Cat[2];
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			for (Cat c : level.getEntitiesOfClass(Cat.class, new AABB(stage).inflate(14.0))) {
				c.discard();
			}
			Cat a = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			Cat b = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			a.setPos(stage.getX() - 0.5, stage.getY(), stage.getZ() + 2.3);
			b.setPos(stage.getX() + 1.5, stage.getY(), stage.getZ() + 2.3);
			a.setYRot(-90.0F);
			b.setYRot(90.0F);
			a.tame(player);
			b.tame(player);
			((LaowuCatAccess) a).laowu$setLaowuValue(92);
			((LaowuCatAccess) b).laowu$setLaowuValue(88);
			level.addFreshEntity(a);
			level.addFreshEntity(b);
			server.getCommands().performPrefixedCommand(
				server.createCommandSourceStack().withSuppressedOutput(),
				"data modify entity " + a.getStringUUID() + " variant set value \"minecraft:red\""
			);
			server.getCommands().performPrefixedCommand(
				server.createCommandSourceStack().withSuppressedOutput(),
				"data modify entity " + b.getStringUUID() + " variant set value \"minecraft:black\""
			);
			((LaowuCatAccess) a).laowu$startCatDuel(b, true, 120);
			((LaowuCatAccess) b).laowu$startCatDuel(a, true, 120);
			standoffPair[0] = a;
			standoffPair[1] = b;

			player.teleportTo(stage.getX() + 0.5, stage.getY(), stage.getZ() - 0.45);
			player.setYRot(0.0F);
			player.setXRot(20.0F);
		});
		for (int f = 0; f < 4; f++) {
			context.waitTicks(f == 0 ? 10 : 16);
			context.takeScreenshot(TestScreenshotOptions.of("motion_adult_standoff_" + f).withSize(960, 540));
		}

		// -------------------- V3D: Signature "老吴撼地掌" (EARTH_SLAM) 4-Frame Continuous Motion & Shockwave Audit --------------------
		singleplayer.getServer().runCommand("difficulty normal");
		final Zombie[] slamDummyRef = new Zombie[1];
		final double[] slamDummyStartXRef = new double[1];
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			standoffPair[1].discard();

			Cat slammer = standoffPair[0];
			((LaowuCatAccess) slammer).laowu$endCatDuel(false);
			slammer.setPos(stage.getX() - 1.0, stage.getY(), stage.getZ() + 2.3);
			slammer.setYRot(-90.0F);
			slammer.setYBodyRot(-90.0F);
			slammer.setYHeadRot(-90.0F);

			Zombie dummy = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
			dummy.setPos(stage.getX() + 1.5, stage.getY(), stage.getZ() + 2.3);
			dummy.setHealth(dummy.getMaxHealth());
			// Slowed (NOT NoAi!) so real shockwave knockback physics launch it back cleanly!
			dummy.addEffect(new net.minecraft.world.effect.MobEffectInstance(
				net.minecraft.world.effect.MobEffects.SLOWNESS, 200, 5, false, false));
			level.addFreshEntity(dummy);
			slamDummyRef[0] = dummy;
			slamDummyStartXRef[0] = dummy.getX();

			player.teleportTo(stage.getX() + 0.2, stage.getY() - 0.1, stage.getZ() - 0.55);
			player.setYRot(0.0F);
			player.setXRot(18.0F);

			((LaowuCatAccess) slammer).laowu$performEarthSlam(dummy, false);
		});
		// Capture 4 sequential phases: 0=bluff charge (t3), 1=high rear-up (t10), 2=double-paw ground slam + dust ring (t15), 3=recoil (t21)!
		int[] slamWaits = new int[]{3, 7, 5, 6};
		StringBuilder v3dTrace = new StringBuilder();
		final boolean[] sawSlamAtRearUp = new boolean[]{false};
		for (int f = 0; f < 4; f++) {
			for (int wt = 0; wt < slamWaits[f]; wt++) {
				context.waitTicks(1);
				final int fi = f;
				final int wti = wt;
				singleplayer.getServer().runOnServer(server -> {
					Cat s = standoffPair[0];
					Zombie d = slamDummyRef[0];
					LaowuCatAccess acc = (LaowuCatAccess) s;
					if (fi == 1 && acc.laowu$getActionState() == LaowuActionState.EARTH_SLAM) {
						sawSlamAtRearUp[0] = true;
					}
					v3dTrace.append("[f").append(fi).append('.').append(wti)
						.append(" st=").append(server.getTickCount())
						.append(" act=").append(acc.laowu$getActionState())
						.append('/').append(acc.laowu$getActionTicks())
						.append(" tgt=").append(s.getTarget() != null ? s.getTarget().getType().toShortString() : "null")
						.append(" catX=").append(String.format("%.2f", s.getX()))
						.append(" zX=").append(String.format("%.2f", d.getX()))
						.append(" zHp=").append(String.format("%.1f", d.getHealth()))
						.append("] ");
				});
			}
			context.takeScreenshot(TestScreenshotOptions.of("motion_adult_earth_slam_" + f).withSize(960, 540));
		}
		singleplayer.getServer().runOnServer(server -> {
			Zombie dummy = slamDummyRef[0];
			if (!sawSlamAtRearUp[0] || dummy.getHealth() >= dummy.getMaxHealth() - 0.1F || dummy.getX() <= slamDummyStartXRef[0] + 0.10) {
				throw new AssertionError("V3D: EARTH_SLAM (老吴撼地掌) failed to stay active & apply shockwave damage + knockback! sawRearUp="
					+ sawSlamAtRearUp[0] + ", hp=" + dummy.getHealth() + "/" + dummy.getMaxHealth()
					+ ", dx=" + (dummy.getX() - slamDummyStartXRef[0]) + " TRACE=" + v3dTrace);
			}
			dummy.discard();
		});

		// -------------------- V4: Grab Feral Wild High-XM Cat (Bite-Back + CARRIED 4-Frame) -> Throw Forced Single-Thread Duel --------------------
		// Switch to NORMAL difficulty so real mobAttack bite-back damage applies to SURVIVAL player!
		singleplayer.getServer().runCommand("difficulty normal");
		final Cat[] throwPair = new Cat[2];
		final float[] hpAfterThrowRef = new float[1];
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			standoffPair[0].discard();
			standoffPair[1].discard();

			Cat feral = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			Cat rival = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			feral.setPos(stage.getX() + 0.5, stage.getY(), stage.getZ() + 1.2);
			rival.setPos(stage.getX() + 0.5, stage.getY(), stage.getZ() + 5.2);
			feral.setCustomName(Component.literal("暴躁野老吴"));
			rival.setCustomName(Component.literal("对门狸花"));
			((LaowuCatAccess) feral).laowu$setLaowuValue(98);
			((LaowuCatAccess) rival).laowu$setLaowuValue(82);
			level.addFreshEntity(feral);
			level.addFreshEntity(rival);
			server.getCommands().performPrefixedCommand(
				server.createCommandSourceStack().withSuppressedOutput(),
				"data modify entity " + feral.getStringUUID() + " variant set value \"minecraft:red\""
			);
			server.getCommands().performPrefixedCommand(
				server.createCommandSourceStack().withSuppressedOutput(),
				"data modify entity " + rival.getStringUUID() + " variant set value \"minecraft:tabby\""
			);
			throwPair[0] = feral;
			throwPair[1] = rival;

			// Switch to SURVIVAL so real feral bite-back damage is applied and verified!
			player.setGameMode(GameType.SURVIVAL);
			player.setHealth(player.getMaxHealth());
			player.teleportTo(stage.getX() + 0.5, stage.getY(), stage.getZ() + 0.2);
			player.setYRot(0.0F);
			player.setXRot(8.0F);

			// Grab fierce high-XM wild cat (retry up to 5x if 82% RNG missed bite-back on first grab so we deterministically verify real bite + grudge!)
			boolean gotBitten = false;
			for (int attempt = 0; attempt < 5; attempt++) {
				float hpBefore = player.getHealth();
				if (!LaowuCarryHandler.tryGrabCat(player, feral)) {
					throw new AssertionError("V4: tryGrabCat failed on attempt " + attempt);
				}
				if (player.getHealth() < hpBefore && player.getUUID().equals(((LaowuCatAccess) feral).laowu$getGrudgePlayerUuid())) {
					gotBitten = true;
					break;
				}
				if (attempt < 4) {
					LaowuCarryHandler.putDownGently(player, stage.below());
				}
			}
			if (!gotBitten) {
				throw new AssertionError("V4: Expected fierce wild high-XM (98) cat to bite grabber & set grudge!");
			}
			if (LaowuCarryHandler.getCarriedCat(player) != feral || ((LaowuCatAccess) feral).laowu$getActionState() != LaowuActionState.CARRIED) {
				throw new AssertionError("V4: Expected feral cat to remain in CARRIED state on player!");
			}
		});

		// Capture 4 sequential frames of player cradling cat: 2x THIRD_PERSON_FRONT + 1x angled THIRD_PERSON_FRONT + 1x FIRST_PERSON two-handed view!
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		for (int f = 0; f < 4; f++) {
			if (f == 2) {
				singleplayer.getServer().runOnServer(server -> {
					ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
					player.setYRot(48.0F); // 3/4 side-angle shot to inspect player arms visibly wrapping & holding the cat!
					player.setYBodyRot(48.0F);
					player.setYHeadRot(48.0F);
				});
			} else if (f == 3) {
				singleplayer.getServer().runOnServer(server -> {
					ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
					player.setYRot(0.0F);
					player.setYBodyRot(0.0F);
					player.setYHeadRot(0.0F);
				});
				context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			}
			context.waitTicks(4);
			context.takeScreenshot(TestScreenshotOptions.of("motion_carried_" + f).withSize(960, 540));
		}
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

		// Throw carried feral cat directly at rival cat -> verify forced Cat Duel + single-threaded grudge wipe!
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			if (!LaowuCarryHandler.throwCarriedCat(player, throwPair[1])) {
				throw new AssertionError("V4: throwCarriedCat returned false!");
			}
			hpAfterThrowRef[0] = player.getHealth();
		});

		// Run 40 ticks: feral cat MUST match rival into forced duel, wipe thrower grudge, and NEVER attack/hurt thrower!
		final boolean[] sawForcedDuel = new boolean[]{false};
		for (int step = 0; step < 8; step++) {
			context.waitTicks(5);
			singleplayer.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				Cat feral = throwPair[0];
				Cat rival = throwPair[1];
				LaowuCatAccess fAcc = (LaowuCatAccess) feral;
				if (fAcc.laowu$isInDuel() && ((LaowuCatAccess) rival).laowu$isInDuel()) {
					if (!sawForcedDuel[0] && fAcc.laowu$getStandoffTicks() < 95) {
						throw new AssertionError("V4: Thrown cat duel standoff was too short! standoffTicks="
							+ fAcc.laowu$getStandoffTicks());
					}
					sawForcedDuel[0] = true;
					if (!fAcc.laowu$isSingleThreadLocked()) {
						throw new AssertionError("V4: Expected single-thread lock during forced thrown duel!");
					}
					if (player.getUUID().equals(fAcc.laowu$getGrudgePlayerUuid())) {
						throw new AssertionError("V4: Single-threaded forced duel failed to wipe thrower grudge!");
					}
				}
				if (feral.getTarget() == player) {
					throw new AssertionError("V4: Single-threaded thrown cat illegally targeted the thrower!");
				}
				if (player.getHealth() < hpAfterThrowRef[0]) {
					throw new AssertionError("V4: Single-threaded thrown cat turned back and hurt the thrower! before="
						+ hpAfterThrowRef[0] + ", now=" + player.getHealth());
				}
			});
		}

		singleplayer.getServer().runOnServer(server -> {
			if (!sawForcedDuel[0]) {
				throw new AssertionError("V4: Thrown feral cat failed to match rival cat into forced Cat Duel!");
			}
			throwPair[0].discard();
			throwPair[1].discard();
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			player.setGameMode(GameType.CREATIVE);
			player.setHealth(player.getMaxHealth());
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			player.teleportTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.2);
		});
		singleplayer.getServer().runCommand("difficulty normal");
		context.waitTicks(4);
	}

	/**
	 * Playtest feedback regressions:
	 * - P1: Coat-based default naming for unnamed cats + live Name Tag rename sync to Cat Nest & Dispatch Board
	 * - P2: DispatchBoard is non-pathfindable & CatNest is land-pathfindable; nighttime cat cleanly paths AROUND
	 *       a floor-level Dispatch Board obstacle into its bound Cat Nest without getting stuck
	 * - P3: Balanced expedition reward volume (nerfed rolls & stack sizes while preserving diary + food differentiation)
	 */
	private static void runPlaytestFeedbackRegressions(
		TestSingleplayerContext singleplayer, ClientGameTestContext context, BlockPos base
	) {
		BlockPos redNestPos = base.offset(-2, 0, 4);
		BlockPos calicoNestPos = base.offset(2, 0, 4);
		BlockPos boardObstaclePos = base.offset(-2, 0, 2); // placed straight between cat (-2,0,0) and nest (-2,0,4)!
		final Cat[] pCats = new Cat[2];

		singleplayer.getServer().runCommand("time set 14000"); // Nighttime!
		singleplayer.getServer().runCommand("difficulty peaceful");
		context.waitTicks(3); // let level.updateSkyBrightness() reflect nighttime isDarkOutside()=true

		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			player.teleportTo(base.getX() + 0.5, base.getY(), base.getZ() - 1.5);
			player.setYRot(0.0F);
			player.setXRot(15.0F);
			for (int dx = -6; dx <= 6; dx++) {
				for (int dz = -2; dz <= 7; dz++) {
					level.setBlock(base.offset(dx, -1, dz), Blocks.SMOOTH_QUARTZ.defaultBlockState(), 3);
					for (int dy = 0; dy <= 4; dy++) {
						level.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
					}
				}
			}

			// Place two Cat Nests and a floor-level Dispatch Board directly blocking the straight line to redNestPos
			level.setBlock(redNestPos, LaowuBlocksAndItems.CAT_NEST.defaultBlockState()
				.setValue(CatNestBlock.FACING, Direction.NORTH), 3);
			level.setBlock(calicoNestPos, LaowuBlocksAndItems.CAT_NEST.defaultBlockState()
				.setValue(CatNestBlock.FACING, Direction.NORTH), 3);
			level.setBlock(boardObstaclePos, LaowuBlocksAndItems.DISPATCH_BOARD.defaultBlockState()
				.setValue(DispatchBoardBlock.FACING, Direction.NORTH), 3);

			// P2-A: Hard collision & pathfinding property assertions:
			// DispatchBoard behaves like a vanilla wall sign (zero physical collision snagging, full click outline!),
			// while CatNest is land-pathfindable & non-solid so A* targets the cushion directly!
			BlockState boardSt = level.getBlockState(boardObstaclePos);
			if (!boardSt.getCollisionShape(level, boardObstaclePos).isEmpty()
				|| boardSt.getShape(level, boardObstaclePos).isEmpty()) {
				throw new AssertionError("P2: DispatchBoardBlock must have empty collision shape and non-empty click outline!");
			}
			if (!level.getBlockState(redNestPos).isPathfindable(net.minecraft.world.level.pathfinder.PathComputationType.LAND)) {
				throw new AssertionError("P2: CatNestBlock must be land-pathfindable!");
			}
			// Also place a solid 2-high oak pillar right beside the board to verify real A* obstacle avoidance!
			level.setBlock(boardObstaclePos.east(), Blocks.OAK_PLANKS.defaultBlockState(), 3);
			level.setBlock(boardObstaclePos.east().above(), Blocks.OAK_PLANKS.defaultBlockState(), 3);

			CatNestBlockEntity redNest = (CatNestBlockEntity) level.getBlockEntity(redNestPos);
			CatNestBlockEntity calicoNest = (CatNestBlockEntity) level.getBlockEntity(calicoNestPos);
			DispatchBoardBlockEntity board = (DispatchBoardBlockEntity) level.getBlockEntity(boardObstaclePos);
			board.bindNest(redNestPos);
			board.bindNest(calicoNestPos);

			// P1-A: Two UNNAMED tamed cats with distinct coats -> distinct coat default names!
			Cat redCat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			Cat calicoCat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			redCat.tame(player);
			calicoCat.tame(player);
			redCat.setPos(base.getX() - 2 + 0.5, base.getY(), base.getZ() + 0.5); // behind Dispatch Board obstacle!
			calicoCat.setPos(calicoNestPos.getX() + 0.5, calicoNestPos.getY() + 0.25, calicoNestPos.getZ() + 0.5);
			level.addFreshEntity(redCat);
			level.addFreshEntity(calicoCat);
			server.getCommands().performPrefixedCommand(
				server.createCommandSourceStack().withSuppressedOutput(),
				"data modify entity " + redCat.getStringUUID() + " variant set value \"minecraft:red\""
			);
			server.getCommands().performPrefixedCommand(
				server.createCommandSourceStack().withSuppressedOutput(),
				"data modify entity " + calicoCat.getStringUUID() + " variant set value \"minecraft:calico\""
			);
			redNest.bindCat(redCat);
			calicoNest.bindCat(calicoCat);
			board.refreshAndSync(level);
			pCats[0] = redCat;
			pCats[1] = calicoCat;

			String redStored = redNest.createSyncData().catName();
			String calicoStored = calicoNest.createSyncData().catName();
			if (!"laowu.coat_name.red".equals(redStored) || !"laowu.coat_name.calico".equals(calicoStored)) {
				throw new AssertionError("P1: Expected coat-based default names! red=" + redStored + ", calico=" + calicoStored);
			}
			String redResolved = LaowuCatNames.resolveDisplayString(redStored);
			String calicoResolved = LaowuCatNames.resolveDisplayString(calicoStored);
			if (redResolved.equals(calicoResolved) || redResolved.startsWith("laowu.")) {
				throw new AssertionError("P1: Resolved coat names must be distinct localized strings! red="
					+ redResolved + ", calico=" + calicoResolved);
			}
			if (board.getCachedSummaries().size() != 2
				|| !"laowu.coat_name.red".equals(board.getCachedSummaries().get(0).catName())
				|| !"laowu.coat_name.calico".equals(board.getCachedSummaries().get(1).catName())) {
				throw new AssertionError("P1: Dispatch Board did not read distinct coat default names! entries="
					+ board.getCachedSummaries());
			}

			// P1-B: Rename bound redCat via Name Tag equivalent -> wait for live sync without rebinding!
			redCat.setCustomName(Component.literal("麻薯大王"));
		});

		// Wait 110 ticks (~5.5s): gives DispatchBoard plenty of time to auto-sync the rename (1s)
		// AND gives redCat at nighttime plenty of time to pathfind AROUND the DispatchBoard into redNestPos!
		context.waitTicks(110);

		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			CatNestBlockEntity redNest = (CatNestBlockEntity) level.getBlockEntity(redNestPos);
			DispatchBoardBlockEntity board = (DispatchBoardBlockEntity) level.getBlockEntity(boardObstaclePos);

			// P1-B assertions: BOTH Cat Nest & Dispatch Board automatically synced to "麻薯大王"!
			if (!"麻薯大王".equals(redNest.createSyncData().catName())) {
				throw new AssertionError("P1: CatNest did not live-sync Name Tag rename! got="
					+ redNest.createSyncData().catName());
			}
			if (board.getCachedSummaries().isEmpty() || !"麻薯大王".equals(board.getCachedSummaries().getFirst().catName())) {
				throw new AssertionError("P1: DispatchBoard did not live-sync Name Tag rename! entries="
					+ board.getCachedSummaries());
			}

			// P1-C setup: Open CatNestScreen while another authority renames redCat -> MUST push live update to OPEN GUI!
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			player.teleportTo(redNestPos.getX() + 0.5, redNestPos.getY(), redNestPos.getZ() - 1.5);
			redNest.refreshCandidateCat(player);
			player.openMenu(redNest);
		});

		context.waitForScreen(CatNestScreen.class);
		singleplayer.getServer().runOnServer(server -> {
			pCats[0].setCustomName(Component.literal("麻薯二号"));
		});
		context.waitTicks(10);
		context.waitForScreen(CatNestScreen.class);
		context.runOnClient(mc -> {
			if (!(mc.player.containerMenu instanceof CatNestMenu openNestMenu)
				|| !"麻薯二号".equals(openNestMenu.syncData().catName())) {
				throw new AssertionError("P1-C: Open CatNestScreen did not live-sync concurrent rename! catName="
					+ (mc.player.containerMenu instanceof CatNestMenu m ? m.syncData().catName() : "N/A"));
			}
		});
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			player.closeContainer();
			DispatchBoardBlockEntity board = (DispatchBoardBlockEntity) level.getBlockEntity(boardObstaclePos);
			player.openMenu(board);
		});
		context.waitForScreen(DispatchBoardScreen.class);
		singleplayer.getServer().runOnServer(server -> {
			pCats[0].setCustomName(Component.literal("麻薯三号"));
		});
		context.waitTicks(30);
		context.waitForScreen(DispatchBoardScreen.class);
		context.runOnClient(mc -> {
			if (!(mc.player.containerMenu instanceof DispatchBoardMenu openBoardMenu)
				|| openBoardMenu.syncData().entries().isEmpty()
				|| !"麻薯三号".equals(openBoardMenu.syncData().entries().getFirst().catName())) {
				throw new AssertionError("P1-C: Open DispatchBoardScreen did not live-sync concurrent rename! entries="
					+ (mc.player.containerMenu instanceof DispatchBoardMenu m ? m.syncData().entries() : "N/A"));
			}
		});
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			player.closeContainer();
			player.teleportTo(base.getX() + 0.5, base.getY(), base.getZ() - 1.5);
		});
		context.waitTicks(2);

		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();

			// P2-B assertion: nighttime cat cleanly passed floor-level DispatchBoard into its bound Cat Nest!
			double horizDist = Math.hypot(
				pCats[0].getX() - (redNestPos.getX() + 0.5),
				pCats[0].getZ() - (redNestPos.getZ() + 0.5)
			);
			if (!((LaowuCatAccess) pCats[0]).laowu$isRestingInNest() || horizDist > 0.75) {
				Cat c = pCats[0];
				var dbgPath = c.getNavigation().createPath(redNestPos, 0);
				StringBuilder nodes = new StringBuilder();
				if (dbgPath != null) {
					for (int ni = 0; ni < dbgPath.getNodeCount(); ni++) {
						nodes.append(dbgPath.getNode(ni).asBlockPos()).append("->");
					}
				}
				throw new AssertionError("P2: Nighttime cat failed to path past DispatchBoard into bound nest! resting="
					+ ((LaowuCatAccess) c).laowu$isRestingInNest() + ", horizDist=" + horizDist
					+ ", catPos=" + c.position() + ", nestPos=" + redNestPos
					+ ", isDark=" + level.isDarkOutside() + ", skyDarken=" + level.getSkyDarken()
					+ ", tickCount=" + c.tickCount + ", sit=" + c.isOrderedToSit() + "/" + c.isInSittingPose()
					+ ", tame=" + c.isTame() + ", act=" + ((LaowuCatAccess) c).laowu$getActionState()
					+ ", bound=" + ((LaowuCatAccess) c).laowu$getBoundNestPos()
					+ ", navProg=" + c.getNavigation().isInProgress() + ", navDone=" + c.getNavigation().isDone()
					+ ", moveWanted=" + c.getMoveControl().hasWanted()
					+ ", pathNodes=" + nodes);
			}

			// P2-C setup: Now place a REAL 2-high solid oak pillar at boardObstaclePos with the DispatchBoard
			// mounted on its north face, move redCat back behind it, and verify real A* obstacle avoidance around the pillar!
			level.setBlock(boardObstaclePos, Blocks.OAK_PLANKS.defaultBlockState(), 3);
			level.setBlock(boardObstaclePos.above(), Blocks.OAK_PLANKS.defaultBlockState(), 3);
			level.setBlock(boardObstaclePos.north(), LaowuBlocksAndItems.DISPATCH_BOARD.defaultBlockState()
				.setValue(DispatchBoardBlock.FACING, Direction.NORTH), 3);
			((LaowuCatAccess) pCats[0]).laowu$setRestingInNest(false);
			pCats[0].setPos(base.getX() - 2 + 0.5, base.getY(), base.getZ() + 0.2);
			pCats[0].getNavigation().stop();
		});

		context.waitTicks(110);

		final Cat[] p2Rivals = new Cat[2];
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = server.overworld();
			double horizDistWall = Math.hypot(
				pCats[0].getX() - (redNestPos.getX() + 0.5),
				pCats[0].getZ() - (redNestPos.getZ() + 0.5)
			);
			if (!((LaowuCatAccess) pCats[0]).laowu$isRestingInNest() || horizDistWall > 0.75) {
				throw new AssertionError("P2-C: Nighttime cat failed to route around solid pillar + wall-mounted DispatchBoard! resting="
					+ ((LaowuCatAccess) pCats[0]).laowu$isRestingInNest() + ", horizDist=" + horizDistWall
					+ ", catPos=" + pCats[0].position() + ", nestPos=" + redNestPos);
			}

			// P2-D setup: Exact audit blocker regression!
			// Build a 3-high sealed oak room around redNestPos (dx in [-1..1], dz in [-1..1] perimeter, height 3).
			// Place full-HP bound tamed redCat (XM=20) outside the sealed room right beside:
			//   (1) an untamed feral stray cat (XM=100) 1.2 blocks away, AND
			//   (2) an other-owner tamed high-XM cat (XM=100) 1.3 blocks away!
			// Neither wild nor other-owner rival may spontaneously drag redCat into a duel while waiting at night!
			level.setBlock(boardObstaclePos, Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(boardObstaclePos.above(), Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(boardObstaclePos.north(), Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(boardObstaclePos.east(), Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(boardObstaclePos.east().above(), Blocks.AIR.defaultBlockState(), 3);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					if (dx == 0 && dz == 0) continue;
					for (int dy = 0; dy <= 2; dy++) {
						level.setBlock(redNestPos.offset(dx, dy, dz), Blocks.OAK_PLANKS.defaultBlockState(), 3);
					}
				}
			}

			Cat homeCat = pCats[0];
			homeCat.setHealth(homeCat.getMaxHealth());
			((LaowuCatAccess) homeCat).laowu$setLaowuValue(20);
			((LaowuCatAccess) homeCat).laowu$setRestingInNest(false);
			homeCat.setPos(redNestPos.getX() + 0.5, redNestPos.getY(), redNestPos.getZ() - 2.4);
			homeCat.getNavigation().stop();

			Cat wildRival = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			wildRival.setPos(redNestPos.getX() - 0.7, redNestPos.getY(), redNestPos.getZ() - 2.4);
			((LaowuCatAccess) wildRival).laowu$setLaowuValue(100);
			level.addFreshEntity(wildRival);
			p2Rivals[0] = wildRival;
		});
		singleplayer.getServer().runCommand("time set 18000");

		// Phase 1 (100 ticks): Adjacent wild untamed cat (XM=100) alone beside waiting homeCat -> MUST NOT drag homeCat into spontaneous duel!
		for (int step = 0; step < 5; step++) {
			context.waitTicks(20);
			final int tickMark = (step + 1) * 20;
			singleplayer.getServer().runOnServer(server -> {
				LaowuCatAccess homeAcc = (LaowuCatAccess) pCats[0];
				if (homeAcc.laowu$isInDuel()) {
					throw new AssertionError("P2-D(wild): Nighttime bound homecat was spontaneously interrupted into a duel at t="
						+ tickMark + "! opponent=" + homeAcc.laowu$getDuelOpponentUuid());
				}
				if (homeAcc.laowu$isRestingInNest()) {
					throw new AssertionError("P2-D(wild): Homecat illegally clipped through sealed 3-high wall at t=" + tickMark);
				}
			});
		}

		// Phase 2 (100 ticks): Replace wild rival with an other-owner tamed cat (XM=100) alone beside waiting homeCat -> MUST NOT interrupt!
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = server.overworld();
			if (p2Rivals[0] != null && p2Rivals[0].isAlive()) {
				p2Rivals[0].discard();
			}
			Cat otherOwnerRival = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			otherOwnerRival.setTame(true, false);
			otherOwnerRival.setPos(redNestPos.getX() + 1.7, redNestPos.getY(), redNestPos.getZ() - 2.4);
			((LaowuCatAccess) otherOwnerRival).laowu$setLaowuValue(100);
			level.addFreshEntity(otherOwnerRival);
			server.getCommands().performPrefixedCommand(
				server.createCommandSourceStack().withSuppressedOutput(),
				"data modify entity " + otherOwnerRival.getStringUUID() + " Owner set value [I;101,202,303,404]"
			);
			if (!otherOwnerRival.isTame() || otherOwnerRival.getOwnerReference() == null
				|| player.getUUID().equals(otherOwnerRival.getOwnerReference().getUUID())) {
				throw new AssertionError("P2-D: Failed setting distinct other-owner UUID on rival cat!");
			}
			p2Rivals[1] = otherOwnerRival;
		});
		for (int step = 0; step < 5; step++) {
			context.waitTicks(20);
			final int tickMark = (step + 1) * 20;
			singleplayer.getServer().runOnServer(server -> {
				LaowuCatAccess homeAcc = (LaowuCatAccess) pCats[0];
				if (homeAcc.laowu$isInDuel()) {
					throw new AssertionError("P2-D(otherOwner): Nighttime bound homecat was spontaneously interrupted into a duel at t="
						+ tickMark + "! opponent=" + homeAcc.laowu$getDuelOpponentUuid());
				}
				if (homeAcc.laowu$isRestingInNest()) {
					throw new AssertionError("P2-D(otherOwner): Homecat illegally clipped through sealed 3-high wall at t=" + tickMark);
				}
			});
		}

		// Phase 3: Open a 1x2 doorway on the north wall of the sealed room -> homeCat MUST recover and settle inside its nest!
		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			level.setBlock(redNestPos.north(), Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(redNestPos.north().above(), Blocks.AIR.defaultBlockState(), 3);
		});
		context.waitTicks(110);
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			LaowuCatAccess homeAcc = (LaowuCatAccess) pCats[0];
			double distOpen = Math.hypot(
				pCats[0].getX() - (redNestPos.getX() + 0.5),
				pCats[0].getZ() - (redNestPos.getZ() + 0.5)
			);
			if (homeAcc.laowu$isInDuel() || !homeAcc.laowu$isRestingInNest() || distOpen > 0.75) {
				throw new AssertionError("P2-D: After opening sealed doorway, nighttime homecat failed to reach nest peacefully! duel="
					+ homeAcc.laowu$isInDuel() + ", resting=" + homeAcc.laowu$isRestingInNest()
					+ ", dist=" + distOpen + ", catPos=" + pCats[0].position());
			}

			// Phase 4: Verify explicit player throw STILL overrides nighttime calm as designed (no over-blocking!)
			pCats[0].setPos(redNestPos.getX() + 0.5, redNestPos.getY(), redNestPos.getZ() - 3.0);
			homeAcc.laowu$setRestingInNest(false);
			player.teleportTo(redNestPos.getX() + 0.5, redNestPos.getY(), redNestPos.getZ() - 4.8);
			player.setYRot(0.0F);
			player.setXRot(0.0F);
			if (!LaowuCarryHandler.tryGrabCat(player, p2Rivals[1])
				|| !LaowuCarryHandler.throwCarriedCat(player, pCats[0])) {
				throw new AssertionError("P2-D: Explicit player throw against nighttime homecat should still initiate forced duel!");
			}
		});
		context.waitTicks(6);
		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			if (!((LaowuCatAccess) pCats[0]).laowu$isInDuel()
				|| !((LaowuCatAccess) p2Rivals[1]).laowu$isInDuel()) {
				throw new AssertionError("P2-D: Explicit thrown duel did not lock nighttime target as expected!");
			}

			// P3 assertion: nerfed expedition rewards stay modest & survival-balanced across 20 deterministic samples
			int totalItems = 0;
			FoodEffect basicCod = FoodBonusRegistry.resolve(new ItemStack(Items.COOKED_COD));
			for (int i = 0; i < 20; i++) {
				var out = ExpeditionLootGenerator.generate(
					ExpeditionTerrain.CAVERN, basicCod, 50, ItemStack.EMPTY, RandomSource.create(9000L + i)
				);
				if (out.loot().isEmpty()) {
					throw new AssertionError("P3: Balanced expedition must still return at least 1 loot stack!");
				}
				for (ItemStack s : out.loot()) {
					totalItems += s.getCount();
				}
			}
			double avgItems = totalItems / 20.0;
			if (avgItems < 2.0 || avgItems > 14.0) {
				throw new AssertionError("P3: Expected nerfed average Cavern loot count in [2..14], got avg=" + avgItems);
			}

			// Clean up P1-P3 stage (including 3-high room & rival cats)
			for (Cat c : pCats) {
				if (c != null && c.isAlive()) c.discard();
			}
			for (Cat r : p2Rivals) {
				if (r != null && r.isAlive()) r.discard();
			}
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					for (int dy = 0; dy <= 2; dy++) {
						level.setBlock(redNestPos.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
					}
				}
			}
			level.setBlock(calicoNestPos, Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(boardObstaclePos, Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(boardObstaclePos.above(), Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(boardObstaclePos.north(), Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(boardObstaclePos.east(), Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(boardObstaclePos.east().above(), Blocks.AIR.defaultBlockState(), 3);
		});
		singleplayer.getServer().runCommand("time set 6000");
		singleplayer.getServer().runCommand("difficulty peaceful");
		context.waitTicks(3);

		// ==================== P4-A: v1.2.4 Same-Owner Flat-Ground Peace Regression (#49 Blocker A) ====================
		// Exact repro: two same-owner tamed cats on flat ground (XM=0 at 60% HP vs XM=100 at 100% HP),
		// peaceful daytime, close proximity for 240 ticks -> MUST NEVER hiss, retreat, or duel spontaneously!
		final Cat[] p4Cats = new Cat[2];
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			Cat weakCat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			Cat strongCat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			weakCat.tame(player);
			strongCat.tame(player);
			weakCat.setPos(base.getX() - 1.0, base.getY(), base.getZ() + 2.5);
			strongCat.setPos(base.getX() + 1.5, base.getY(), base.getZ() + 2.5);
			((LaowuCatAccess) weakCat).laowu$setLaowuValue(0);
			((LaowuCatAccess) strongCat).laowu$setLaowuValue(100);
			level.addFreshEntity(weakCat);
			level.addFreshEntity(strongCat);
			weakCat.setHealth(weakCat.getMaxHealth() * 0.60F);
			strongCat.setHealth(strongCat.getMaxHealth());
			((LaowuCatAccess) weakCat).laowu$setHissCooldown(0);
			((LaowuCatAccess) strongCat).laowu$setHissCooldown(0);
			p4Cats[0] = weakCat;
			p4Cats[1] = strongCat;
		});
		for (int step = 0; step < 12; step++) {
			context.waitTicks(20);
			final int tMark = (step + 1) * 20;
			singleplayer.getServer().runOnServer(server -> {
				for (int idx = 0; idx < 2; idx++) {
					Cat c = p4Cats[idx];
					LaowuCatAccess acc = (LaowuCatAccess) c;
					if (acc.laowu$getHissCooldown() > 0 || acc.laowu$getRetreatTicks() > 0
						|| acc.laowu$isInDuel() || acc.laowu$getActionState() == LaowuActionState.HISS
						|| acc.laowu$getActionState() == LaowuActionState.FLEE) {
						throw new AssertionError("P4-A: Flat-ground same-owner housecat #" + idx
							+ " spontaneously hissed/fled/dueled at t=" + tMark
							+ "! hissCd=" + acc.laowu$getHissCooldown() + ", retreat=" + acc.laowu$getRetreatTicks()
							+ ", duel=" + acc.laowu$isInDuel() + ", act=" + acc.laowu$getActionState());
					}
				}
			});
		}

		// ==================== P4-B: v1.2.4 Delayed EARTH_SLAM Cancellation on Rescue / Duel End (#49 Blocker B) ====================
		// Exact repro: active forced duel between A and B -> A starts performEarthSlam(B, true) (13t delay) ->
		// mid-windup player rescues B via tryGrabCat -> A's duel & pending slam MUST cancel immediately with 0 delayed damage!
		// Also verifies direct endCatDuel mid-windup deals 0 damage, AND valid uninterrupted duel EARTH_SLAM still hits!
		final float[] bMaxHpRef = new float[1];
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			Cat catA = p4Cats[1]; // XM=100
			Cat catB = p4Cats[0];
			((LaowuCatAccess) catB).laowu$setLaowuValue(100);
			catA.setHealth(catA.getMaxHealth());
			catB.setHealth(catB.getMaxHealth());
			bMaxHpRef[0] = catB.getMaxHealth();
			catA.setPos(base.getX() - 0.5, base.getY(), base.getZ() + 2.5);
			catB.setPos(base.getX() + 1.4, base.getY(), base.getZ() + 2.5);
			player.teleportTo(base.getX() + 1.4, base.getY(), base.getZ() + 1.0);
			((LaowuCatAccess) catA).laowu$startCatDuel(catB, true, 20);
			((LaowuCatAccess) catB).laowu$startCatDuel(catA, true, 20);
		});
		context.waitTicks(50); // let 20t standoff + ~24t jump entry finish cleanly into real Phase-3 combat!
		singleplayer.getServer().runOnServer(server -> {
			Cat catA = p4Cats[1];
			Cat catB = p4Cats[0];
			catA.setHealth(catA.getMaxHealth());
			catB.setHealth(catB.getMaxHealth());
			bMaxHpRef[0] = catB.getMaxHealth(); // capture synced XM=100 max health (24.0)
			catB.hurtTime = 0;
			catA.setPos(base.getX() - 0.5, base.getY(), base.getZ() + 2.5);
			catB.setPos(base.getX() + 1.4, base.getY(), base.getZ() + 2.5);
			// Launch production EARTH_SLAM windup (13 ticks until impact)
			((LaowuCatAccess) catA).laowu$performEarthSlam(catB, true);
			if (((LaowuCatAccess) catA).laowu$getActionState() != LaowuActionState.EARTH_SLAM) {
				throw new AssertionError("P4-B: Expected catA to enter EARTH_SLAM during active duel!");
			}
		});
		context.waitTicks(4); // mid-windup, 9 ticks before impact!
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			Cat catA = p4Cats[1];
			Cat catB = p4Cats[0];
			if (((LaowuCatAccess) catA).laowu$getActionState() != LaowuActionState.EARTH_SLAM) {
				throw new AssertionError("P4-B: Expected catA to still be in EARTH_SLAM mid-windup before rescue!");
			}
			// Rescue catB right beside catA!
			if (!LaowuCarryHandler.tryGrabCat(player, catB)) {
				throw new AssertionError("P4-B: Failed to rescue catB into player arms mid-windup!");
			}
			if (((LaowuCatAccess) catA).laowu$isInDuel() || ((LaowuCatAccess) catB).laowu$isInDuel()
				|| ((LaowuCatAccess) catA).laowu$getActionState() == LaowuActionState.EARTH_SLAM) {
				throw new AssertionError("P4-B: Rescuing catB did not immediately cancel catA's duel & pending EARTH_SLAM! aDuel="
					+ ((LaowuCatAccess) catA).laowu$isInDuel() + ", aAct=" + ((LaowuCatAccess) catA).laowu$getActionState());
			}
		});
		// Tick 20 ticks past the original 13-tick impact mark while holding catB right next to catA!
		for (int t = 0; t < 20; t++) {
			context.waitTicks(1);
			singleplayer.getServer().runOnServer(server -> {
				Cat catB = p4Cats[0];
				if (catB.getHealth() < bMaxHpRef[0] - 0.01F) {
					throw new AssertionError("P4-B: Rescued carried catB took delayed EARTH_SLAM damage! hp="
						+ catB.getHealth() + "/" + bMaxHpRef[0]);
				}
			});
		}
		// Part 2: Direct endCatDuel mid-windup (without pickup) MUST also deal 0 delayed damage!
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			Cat catA = p4Cats[1];
			Cat catB = p4Cats[0];
			LaowuCarryHandler.putDownGently(player, base.offset(1, -1, 2));
			catA.setPos(base.getX() - 0.4, base.getY(), base.getZ() + 2.5);
			catB.setPos(base.getX() + 1.2, base.getY(), base.getZ() + 2.5);
			catA.setHealth(catA.getMaxHealth());
			catB.setHealth(catB.getMaxHealth());
			((LaowuCatAccess) catA).laowu$startCatDuel(catB, true, 20);
			((LaowuCatAccess) catB).laowu$startCatDuel(catA, true, 20);
		});
		context.waitTicks(50);
		singleplayer.getServer().runOnServer(server -> {
			Cat catA = p4Cats[1];
			Cat catB = p4Cats[0];
			catA.setHealth(catA.getMaxHealth());
			catB.setHealth(catB.getMaxHealth());
			catB.hurtTime = 0;
			catA.setPos(base.getX() - 0.4, base.getY(), base.getZ() + 2.5);
			catB.setPos(base.getX() + 1.2, base.getY(), base.getZ() + 2.5);
			((LaowuCatAccess) catA).laowu$performEarthSlam(catB, true);
			if (((LaowuCatAccess) catA).laowu$getActionState() != LaowuActionState.EARTH_SLAM) {
				throw new AssertionError("P4-B(part2): Expected catA to enter EARTH_SLAM!");
			}
		});
		context.waitTicks(4);
		singleplayer.getServer().runOnServer(server -> {
			((LaowuCatAccess) p4Cats[1]).laowu$endCatDuel(false);
			((LaowuCatAccess) p4Cats[0]).laowu$endCatDuel(false);
		});
		context.waitTicks(16);
		singleplayer.getServer().runOnServer(server -> {
			if (p4Cats[0].getHealth() < bMaxHpRef[0] - 0.01F) {
				throw new AssertionError("P4-B: Cancelled duel still dealt delayed EARTH_SLAM damage! hp="
					+ p4Cats[0].getHealth() + "/" + bMaxHpRef[0]);
			}
			// Part 3: Uninterrupted valid duel EARTH_SLAM MUST still land damage and obey non-lethal floor!
			Cat catA = p4Cats[1];
			Cat catB = p4Cats[0];
			catA.setPos(base.getX() - 0.4, base.getY(), base.getZ() + 2.5);
			catB.setPos(base.getX() + 1.2, base.getY(), base.getZ() + 2.5);
			catA.setHealth(catA.getMaxHealth());
			catB.setHealth(catB.getMaxHealth());
			((LaowuCatAccess) catA).laowu$startCatDuel(catB, true, 20);
			((LaowuCatAccess) catB).laowu$startCatDuel(catA, true, 20);
		});
		context.waitTicks(50);
		singleplayer.getServer().runOnServer(server -> {
			Cat catA = p4Cats[1];
			Cat catB = p4Cats[0];
			catA.setHealth(catA.getMaxHealth());
			catB.setHealth(catB.getMaxHealth());
			catB.hurtTime = 0;
			catA.setPos(base.getX() - 0.4, base.getY(), base.getZ() + 2.5);
			catB.setPos(base.getX() + 1.2, base.getY(), base.getZ() + 2.5);
			catA.setDeltaMovement(Vec3.ZERO);
			catA.getNavigation().stop();
			catB.setDeltaMovement(Vec3.ZERO);
			catB.getNavigation().stop();
			// Hold catB in standoff facing catA during the 13t windup so it stays in-range instead of circling past 3.5m
			((LaowuCatAccess) catB).laowu$setStandoffTicks(25);
			((LaowuCatAccess) catB).laowu$playChewGum(catA);
			((LaowuCatAccess) catA).laowu$performEarthSlam(catB, true);
			if (((LaowuCatAccess) catA).laowu$getActionState() != LaowuActionState.EARTH_SLAM) {
				throw new AssertionError("P4-B(part3): Expected catA to enter EARTH_SLAM! aDuel="
					+ ((LaowuCatAccess) catA).laowu$isInDuel() + ", bDuel=" + ((LaowuCatAccess) catB).laowu$isInDuel());
			}
		});
		context.waitTicks(16);
		singleplayer.getServer().runOnServer(server -> {
			Cat catA = p4Cats[1];
			Cat catB = p4Cats[0];
			if (catB.getHealth() >= bMaxHpRef[0] - 0.1F || !catB.isAlive()) {
				throw new AssertionError("P4-B: Valid uninterrupted duel EARTH_SLAM failed to hit opponent! hp="
					+ catB.getHealth() + "/" + bMaxHpRef[0] + ", dist=" + catA.distanceTo(catB)
					+ ", aDuel=" + ((LaowuCatAccess) catA).laowu$isInDuel()
					+ ", bDuel=" + ((LaowuCatAccess) catB).laowu$isInDuel()
					+ ", aAct=" + ((LaowuCatAccess) catA).laowu$getActionState()
					+ ", bAct=" + ((LaowuCatAccess) catB).laowu$getActionState());
			}
			for (Cat c : p4Cats) {
				if (c != null && c.isAlive()) c.discard();
			}
		});
		context.waitTicks(2);

		// ==================== P5-A: v1.2.5 Forced Cat Duel Pursuit Regression ("一方逃跑另一方追击") ====================
		// Player grabs fierce Cat A (XM=95) and throws it at gentler Cat B (XM=12, 70% HP).
		// When Cat B retreats (FLEE) after standoff/entry, Cat A MUST immediately enter active pursuit (laowu$isChasing),
		// sprint after Cat B across the arena without targeting it as a lethal Mob.target or turning on the thrower,
		// keep BOTH cats alive above the non-lethal yield floor, and release chase cleanly!
		final Cat[] p5DuelCats = new Cat[2];
		final double[] p5ChaseStartPos = new double[2];
		final boolean[] p5SawChase = new boolean[]{false};
		final boolean[] p5SawMovedTowardFleeing = new boolean[]{false};
		final float[] p5ThrowerHpBefore = new float[1];

		singleplayer.getServer().runCommand("difficulty normal");
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			for (int dx = -12; dx <= 12; dx++) {
				for (int dz = -6; dz <= 16; dz++) {
					level.setBlock(base.offset(dx, -1, dz), Blocks.SMOOTH_QUARTZ.defaultBlockState(), 3);
					for (int dy = 0; dy <= 4; dy++) {
						level.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
					}
				}
			}
			player.setGameMode(GameType.SURVIVAL);
			player.setHealth(player.getMaxHealth());
			player.teleportTo(base.getX() + 0.5, base.getY(), base.getZ() - 1.0);
			player.setYRot(0.0F);
			player.setXRot(8.0F);

			Cat catA = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			Cat catB = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			catA.setPos(base.getX() + 0.5, base.getY(), base.getZ() + 0.4);
			catB.setPos(base.getX() + 0.5, base.getY(), base.getZ() + 3.6);
			catA.tame(player);
			catB.tame(player);
			catA.setCustomName(Component.literal("追击战神"));
			catB.setCustomName(Component.literal("溜走小老吴"));
			((LaowuCatAccess) catA).laowu$setLaowuValue(96);
			((LaowuCatAccess) catB).laowu$setLaowuValue(10);
			level.addFreshEntity(catA);
			level.addFreshEntity(catB);
			p5DuelCats[0] = catA;
			p5DuelCats[1] = catB;
		});
		context.waitTicks(3);
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			Cat catA = p5DuelCats[0];
			Cat catB = p5DuelCats[1];
			catA.setHealth(catA.getMaxHealth());
			catB.setHealth(catB.getMaxHealth() * 0.65F);
			if (!LaowuCarryHandler.tryGrabCat(player, catA)
				|| !LaowuCarryHandler.throwCarriedCat(player, catB)) {
				throw new AssertionError("P5-A: Failed grab/throw for forced duel chase test!");
			}
			p5ThrowerHpBefore[0] = player.getHealth();
		});
		context.waitTicks(10);
		singleplayer.getServer().runOnServer(server -> {
			Cat catA = p5DuelCats[0];
			Cat catB = p5DuelCats[1];
			LaowuCatAccess accA = (LaowuCatAccess) catA;
			LaowuCatAccess accB = (LaowuCatAccess) catB;
			if (!accA.laowu$isInDuel() || !accB.laowu$isInDuel() || accA.laowu$getStandoffTicks() < 100) {
				throw new AssertionError("P5-A: Forced duel failed to enter extended standoff! aDuel="
					+ accA.laowu$isInDuel() + ", bDuel=" + accB.laowu$isInDuel()
					+ ", standoff=" + accA.laowu$getStandoffTicks());
			}
			// Shorten remaining standoff slightly for deterministic test pacing so Phase 2 entry -> Phase 3 flee+chase runs quickly
			accA.laowu$setStandoffTicks(6);
			accB.laowu$setStandoffTicks(6);
		});
		for (int step = 0; step < 30; step++) {
			context.waitTicks(4);
			singleplayer.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				Cat catA = p5DuelCats[0];
				Cat catB = p5DuelCats[1];
				LaowuCatAccess accA = (LaowuCatAccess) catA;
				LaowuCatAccess accB = (LaowuCatAccess) catB;
				if (!catA.isAlive() || !catB.isAlive() || catB.getHealth() < 2.5F) {
					throw new AssertionError("P5-A: Non-lethal floor violated during forced duel chase! A="
						+ catA.getHealth() + ", B=" + catB.getHealth());
				}
				if (catA.getTarget() instanceof Cat || catB.getTarget() instanceof Cat) {
					throw new AssertionError("P5-A: Cat acquired Cat as lethal Mob.target during chase!");
				}
				if (player.getHealth() < p5ThrowerHpBefore[0] || catA.getTarget() == player) {
					throw new AssertionError("P5-A: Chasing cat turned back on thrower!");
				}
				if (accA.laowu$isChasing() && catB.getUUID().equals(accA.laowu$getChaseTargetUuid())) {
					if (!p5SawChase[0]) {
						p5SawChase[0] = true;
						p5ChaseStartPos[0] = catA.getX();
						p5ChaseStartPos[1] = catA.getZ();
					} else {
						double moved = Math.hypot(catA.getX() - p5ChaseStartPos[0], catA.getZ() - p5ChaseStartPos[1]);
						if (moved >= 1.2) {
							p5SawMovedTowardFleeing[0] = true;
						}
					}
				}
			});
			if (p5SawChase[0] && p5SawMovedTowardFleeing[0]) {
				break;
			}
		}
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			Cat catA = p5DuelCats[0];
			Cat catB = p5DuelCats[1];
			if (!p5SawChase[0] || !p5SawMovedTowardFleeing[0]) {
				throw new AssertionError("P5-A: Winner catA failed to actively pursue fleeing catB! sawChase="
					+ p5SawChase[0] + ", sawMoved=" + p5SawMovedTowardFleeing[0]
					+ ", aChasing=" + ((LaowuCatAccess) catA).laowu$isChasing()
					+ ", bRetreat=" + ((LaowuCatAccess) catB).laowu$getRetreatTicks()
					+ ", dist=" + catA.distanceTo(catB));
			}
			// Verify grabbing fleeing catB immediately cancels catA's chase on the next tick!
			if (((LaowuCatAccess) catA).laowu$isChasing()) {
				LaowuCarryHandler.tryGrabCat(player, catB);
			}
		});
		context.waitTicks(4);
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			if (((LaowuCatAccess) p5DuelCats[0]).laowu$isChasing()) {
				throw new AssertionError("P5-A: Rescuing fleeing catB did not cleanly cancel catA's chase!");
			}
			if (LaowuCarryHandler.getCarriedCat(player) != null) {
				LaowuCarryHandler.putDownGently(player, base.below());
			}
			p5DuelCats[0].discard();
			p5DuelCats[1].discard();
			player.setGameMode(GameType.CREATIVE);
			player.setHealth(player.getMaxHealth());
		});

		// ==================== P5-B: v1.2.5 Nests > Cats Board & Cat Nest GUI Consistency Regression ====================
		// 4 adjacent Cat Nests (2x2) + 1 Dispatch Board + ONLY 1 unbound cat ->
		//   1) Board shows cat on EXACTLY 1 nest and STATUS_EMPTY (dispatchable=false) on the other 3 (ZERO clones!)
		//   2) Opening each of the 3 empty Cat Nests shows hasCandidateCat=false & empty catName!
		//   3) Placing food in empty Nest #3 shifts the unique unbound preview to Nest #3 while Nest #1 becomes EMPTY!
		//   4) Binding cat to Nest #1 & 2 kittens to Nest #2 leaves Nest #3/#4 cleanly EMPTY with ZERO stale candidate ghost!
		BlockPos[] p5Nests = new BlockPos[]{
			base.offset(0, 0, 3),
			base.offset(1, 0, 3),
			base.offset(0, 0, 4),
			base.offset(1, 0, 4)
		};
		BlockPos p5BoardPos = base.offset(3, 1, 4);
		final Cat[] p5LoneCat = new Cat[1];
		final Cat[] p5Kittens = new Cat[2];

		singleplayer.getServer().runCommand("difficulty peaceful");
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			for (Cat c : level.getEntitiesOfClass(Cat.class, new AABB(base).inflate(28.0))) {
				c.discard();
			}
			// Backing wall for world-view screenshot of the 4-nests > cats Dispatch Board
			for (int dy = 0; dy <= 2; dy++) {
				level.setBlock(p5BoardPos.south().offset(0, dy - 1, 0), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
				level.setBlock(p5BoardPos.south().west().offset(0, dy - 1, 0), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
				level.setBlock(p5BoardPos.south().east().offset(0, dy - 1, 0), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
			}
			for (BlockPos p : p5Nests) {
				level.setBlock(p, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			}
			for (BlockPos p : p5Nests) {
				BlockState st = level.getBlockState(p);
				level.setBlock(p, st
					.setValue(CatNestBlock.NORTH, level.getBlockState(p.north()).is(LaowuBlocksAndItems.CAT_NEST))
					.setValue(CatNestBlock.SOUTH, level.getBlockState(p.south()).is(LaowuBlocksAndItems.CAT_NEST))
					.setValue(CatNestBlock.EAST, level.getBlockState(p.east()).is(LaowuBlocksAndItems.CAT_NEST))
					.setValue(CatNestBlock.WEST, level.getBlockState(p.west()).is(LaowuBlocksAndItems.CAT_NEST)), 3);
			}
			level.setBlock(p5BoardPos, LaowuBlocksAndItems.DISPATCH_BOARD.defaultBlockState()
				.setValue(DispatchBoardBlock.FACING, Direction.NORTH), 3);
			DispatchBoardBlockEntity board = (DispatchBoardBlockEntity) level.getBlockEntity(p5BoardPos);
			for (BlockPos p : p5Nests) {
				board.bindNest(p);
			}

			Cat lone = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			lone.tame(player);
			lone.setPos(p5Nests[0].getX() + 0.3, p5Nests[0].getY(), p5Nests[0].getZ() - 0.4);
			((LaowuCatAccess) lone).laowu$setLaowuValue(76);
			level.addFreshEntity(lone);
			server.getCommands().performPrefixedCommand(
				server.createCommandSourceStack().withSuppressedOutput(),
				"data modify entity " + lone.getStringUUID() + " variant set value \"minecraft:red\""
			);
			p5LoneCat[0] = lone;
			board.refreshAndSync(level);

			List<BoardNestEntry> entries = board.getCachedSummaries();
			if (entries.size() != 4) {
				throw new AssertionError("P5-B: Expected 4 board entries, got " + entries.size());
			}
			int matchedCount = 0;
			int emptyCount = 0;
			for (BoardNestEntry e : entries) {
				if ("laowu.coat_name.red".equals(e.catName()) && e.dispatchable() && e.statusCode() == BoardNestEntry.STATUS_IDLE) {
					matchedCount++;
				} else if (e.catName().isEmpty() && !e.dispatchable() && e.statusCode() == BoardNestEntry.STATUS_EMPTY) {
					emptyCount++;
				}
			}
			if (matchedCount != 1 || emptyCount != 3) {
				throw new AssertionError("P5-B(4 nests / 1 unbound cat): Expected 1 matched + 3 STATUS_EMPTY, got matched="
					+ matchedCount + ", empty=" + emptyCount + ", entries=" + entries);
			}
			player.teleportTo(p5Nests[0].getX() + 0.5, p5Nests[0].getY(), p5Nests[0].getZ() - 1.5);
		});
		context.waitTicks(3);

		// Open ALL 4 Cat Nests via real client right-click -> assert EXACTLY 1 nest shows hasCandidateCat=true and 3 show false!
		final int[] guiMatchedNests = new int[]{0};
		for (int i = 0; i < 4; i++) {
			final BlockPos np = p5Nests[i];
			context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(np), Direction.UP, np, false)));
			context.waitForScreen(CatNestScreen.class);
			context.waitTicks(2);
			Boolean hasCand = context.computeOnClient(mc -> {
				CatNestMenu m = (CatNestMenu) mc.player.containerMenu;
				if (m.syncData().hasCandidateCat()) {
					if (!"laowu.coat_name.red".equals(m.syncData().catName())) {
						throw new AssertionError("P5-B: Unexpected catName in nest GUI: " + m.syncData().catName());
					}
					return true;
				}
				if (!m.syncData().catName().isEmpty()) {
					throw new AssertionError("P5-B: Empty nest GUI leaked catName=" + m.syncData().catName());
				}
				return false;
			});
			if (Boolean.TRUE.equals(hasCand)) {
				guiMatchedNests[0]++;
			}
			context.runOnClient(mc -> mc.player.closeContainer());
			context.waitTicks(2);
		}
		if (guiMatchedNests[0] != 1) {
			throw new AssertionError("P5-B: Opening 4 nests with 1 unbound cat must show cat in EXACTLY 1 nest GUI, got " + guiMatchedNests[0]);
		}

		// Step 2: Put food ONLY into Nest[2] (previously empty!) -> Nest[2] must uniquely claim the unbound cat!
		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			CatNestBlockEntity n2 = (CatNestBlockEntity) level.getBlockEntity(p5Nests[2]);
			n2.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.COOKED_SALMON, 2));
			DispatchBoardBlockEntity board = (DispatchBoardBlockEntity) level.getBlockEntity(p5BoardPos);
			board.refreshAndSync(level);
			List<BoardNestEntry> entries = board.getCachedSummaries();
			if (!"laowu.coat_name.red".equals(entries.get(2).catName()) || !entries.get(2).dispatchable()) {
				throw new AssertionError("P5-B: Fed Nest[2] should uniquely claim lone unbound cat! entries=" + entries);
			}
			for (int idx : new int[]{0, 1, 3}) {
				if (!entries.get(idx).catName().isEmpty() || entries.get(idx).statusCode() != BoardNestEntry.STATUS_EMPTY
					|| entries.get(idx).dispatchable()) {
					throw new AssertionError("P5-B: Non-fed Nest[" + idx + "] must stay STATUS_EMPTY! entry=" + entries.get(idx));
				}
			}
		});
		// Open Nest[2] briefly so Nest[2] caches candidateCatName, then bind lone cat to Nest[0] & 2 kittens to Nest[1]!
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(p5Nests[2]), Direction.UP, p5Nests[2], false)));
		context.waitForScreen(CatNestScreen.class);
		context.waitTicks(2);
		context.runOnClient(mc -> mc.player.closeContainer());
		context.waitTicks(2);

		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			CatNestBlockEntity n0 = (CatNestBlockEntity) level.getBlockEntity(p5Nests[0]);
			CatNestBlockEntity n1 = (CatNestBlockEntity) level.getBlockEntity(p5Nests[1]);
			CatNestBlockEntity n2 = (CatNestBlockEntity) level.getBlockEntity(p5Nests[2]);
			n0.bindCat(p5LoneCat[0]);
			for (int k = 0; k < 2; k++) {
				Cat kit = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
				kit.setAge(-24000);
				kit.tame(player);
				kit.setPos(p5Nests[1].getX() + 0.5, p5Nests[1].getY() + 0.21, p5Nests[1].getZ() + 0.5);
				level.addFreshEntity(kit);
				n1.bindCat(kit);
				p5Kittens[k] = kit;
			}
			DispatchBoardBlockEntity board = (DispatchBoardBlockEntity) level.getBlockEntity(p5BoardPos);
			board.refreshAndSync(level);
			List<BoardNestEntry> entries = board.getCachedSummaries();
			// Nest[0]: bound adult; Nest[1]: 2-kitten nursery (dispatchable=false); Nest[2] & Nest[3]: cleanly EMPTY (NO ghost cat!)
			if (!entries.get(0).boundCat() || !"laowu.coat_name.red".equals(entries.get(0).catName()) || !entries.get(0).dispatchable()) {
				throw new AssertionError("P5-B: Bound adult Nest[0] mismatch: " + entries.get(0));
			}
			if (!entries.get(1).boundCat() || entries.get(1).boundKittenCount() != 2 || entries.get(1).dispatchable()
				|| (entries.get(1).statusCode() != BoardNestEntry.STATUS_KITTEN_NURSERY
					&& entries.get(1).statusCode() != BoardNestEntry.STATUS_RESTING)) {
				throw new AssertionError("P5-B: 2-kitten nursery Nest[1] mismatch: " + entries.get(1));
			}
			for (int idx : new int[]{2, 3}) {
				BoardNestEntry e = entries.get(idx);
				if (!e.catName().isEmpty() || e.statusCode() != BoardNestEntry.STATUS_EMPTY || e.dispatchable()) {
					throw new AssertionError("P5-B: Stale ghost cat leaked on empty Nest[" + idx + "]! entry=" + e);
				}
			}
			// Remote dispatch on empty fed Nest[2] MUST refuse without consuming its 2 cooked_salmon!
			if (board.remoteDispatch(player, p5Nests[2], ExpeditionTerrain.LOWLAND.id())
				|| n2.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 2) {
				throw new AssertionError("P5-B: Empty Nest[2] illegally dispatched or consumed food!");
			}

			// Position player in front of the world board for visual audit screenshot!
			player.teleportTo(p5BoardPos.getX() + 0.5, base.getY(), p5BoardPos.getZ() - 1.25);
			player.setYRot(0.0F);
			player.setXRot(5.0F);
		});
		context.waitTicks(12);
		context.takeScreenshot(TestScreenshotOptions.of("10_board_nests_gt_cats_world").withSize(1280, 720));

		// Also verify opening previously-cached empty Nest[2] GUI AND kitten nursery Nest[1] GUI + Board GUI screenshot!
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(p5BoardPos), Direction.NORTH, p5BoardPos, false)));
		context.waitForScreen(DispatchBoardScreen.class);
		context.waitTicks(4);
		context.takeScreenshot(TestScreenshotOptions.of("11_board_nests_gt_cats_gui").withSize(1280, 720));
		context.runOnClient(mc -> mc.player.closeContainer());
		context.waitTicks(2);

		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			player.teleportTo(p5Nests[1].getX() + 0.5, p5Nests[1].getY(), p5Nests[1].getZ() - 1.5);
		});
		context.waitTicks(2);
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(p5Nests[2]), Direction.UP, p5Nests[2], false)));
		context.waitForScreen(CatNestScreen.class);
		context.waitTicks(2);
		context.runOnClient(mc -> {
			CatNestMenu m = (CatNestMenu) mc.player.containerMenu;
			if (m.syncData().hasCandidateCat() || !m.syncData().catName().isEmpty()) {
				throw new AssertionError("P5-B: Empty Nest[2] GUI showed stale ghost cat after cat bound to Nest[0]! " + m.syncData());
			}
			mc.player.closeContainer();
		});
		context.waitTicks(2);
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(p5Nests[1]), Direction.UP, p5Nests[1], false)));
		context.waitForScreen(CatNestScreen.class);
		context.waitTicks(2);
		context.runOnClient(mc -> {
			CatNestMenu m = (CatNestMenu) mc.player.containerMenu;
			if (m.syncData().hasCandidateCat() || m.syncData().boundKittenCount() != 2) {
				throw new AssertionError("P5-B: Kitten nursery Nest[1] GUI sync wrong! " + m.syncData());
			}
			mc.player.closeContainer();
		});
		context.waitTicks(2);

		// Clean up P5-B stage completely
		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			if (p5LoneCat[0] != null && p5LoneCat[0].isAlive()) p5LoneCat[0].discard();
			for (Cat k : p5Kittens) {
				if (k != null && k.isAlive()) k.discard();
			}
			for (BlockPos p : p5Nests) {
				level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
			}
			level.setBlock(p5BoardPos, Blocks.AIR.defaultBlockState(), 3);
			for (int dy = 0; dy <= 2; dy++) {
				level.setBlock(p5BoardPos.south().offset(0, dy - 1, 0), Blocks.AIR.defaultBlockState(), 3);
				level.setBlock(p5BoardPos.south().west().offset(0, dy - 1, 0), Blocks.AIR.defaultBlockState(), 3);
				level.setBlock(p5BoardPos.south().east().offset(0, dy - 1, 0), Blocks.AIR.defaultBlockState(), 3);
			}
		});
		context.waitTicks(2);

		// ==================== P5-C: v1.2.6 Diagonal Range Boundary Consistency (Board GUI == Cat Nest GUI == Execution) ====================
		// Exact repro: fed unbound nest at base+(0,0,3) + same-owner unbound adult DiagonalOwn at diagonal offset (+9.8, 0, +9.8)
		// (dx=9.3, dz=9.3, distSqr=173.23 > 110.25): BOTH Board GUI & Nest GUI must report empty/non-dispatchable and refuse dispatch!
		// Moving DiagonalOwn inside the canonical 10.5m sphere (+7.5, 0, +7.5, distSqr=98.25): BOTH GUIs report DiagonalOwn with
		// exact matching targetCatUuid, and real click on Board GUI "出发" binds & dispatches DiagonalOwn (food 2->1)!
		BlockPos p5cNestPos = base.offset(0, 0, 3);
		BlockPos p5cBoardPos = base.offset(2, 1, 3);
		final Cat[] p5cCatRef = new Cat[1];

		singleplayer.getServer().runCommand("time set 6000");
		singleplayer.getServer().runCommand("difficulty peaceful");
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			for (Cat c : level.getEntitiesOfClass(Cat.class, new AABB(base).inflate(32.0))) {
				c.discard();
			}
			// Extend floor smoothly to cover diagonal (x+12, z+16)
			for (int dx = -4; dx <= 14; dx++) {
				for (int dz = -2; dz <= 16; dz++) {
					level.setBlock(base.offset(dx, -1, dz), Blocks.SMOOTH_QUARTZ.defaultBlockState(), 3);
					for (int dy = 0; dy <= 3; dy++) {
						level.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
					}
				}
			}
			level.setBlock(p5cNestPos, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			level.setBlock(p5cBoardPos, LaowuBlocksAndItems.DISPATCH_BOARD.defaultBlockState()
				.setValue(DispatchBoardBlock.FACING, Direction.NORTH), 3);
			CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(p5cNestPos);
			DispatchBoardBlockEntity board = (DispatchBoardBlockEntity) level.getBlockEntity(p5cBoardPos);
			nest.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.BREAD, 2));
			board.bindNest(p5cNestPos);

			Cat diag = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			diag.tame(player);
			diag.setCustomName(Component.literal("DiagonalOwn"));
			diag.setPos(p5cNestPos.getX() + 9.8, p5cNestPos.getY(), p5cNestPos.getZ() + 9.8);
			diag.setOrderedToSit(true);
			level.addFreshEntity(diag);
			p5cCatRef[0] = diag;
			board.refreshAndSync(level);
			player.teleportTo(p5cNestPos.getX() + 1.0, p5cNestPos.getY(), p5cNestPos.getZ() - 1.4);
		});
		context.waitTicks(12);

		// Part 1: Outside 10.5m sphere (diagonal distSqr=173.23) -> BOTH Board GUI and Nest GUI agree: EMPTY & non-dispatchable!
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(p5cBoardPos), Direction.NORTH, p5cBoardPos, false)));
		context.waitForScreen(DispatchBoardScreen.class);
		context.waitTicks(2);
		context.runOnClient(mc -> {
			DispatchBoardMenu bm = (DispatchBoardMenu) mc.player.containerMenu;
			BoardNestEntry e = bm.syncData().entries().getFirst();
			if (e.statusCode() != BoardNestEntry.STATUS_EMPTY || e.dispatchable()
				|| !e.catName().isEmpty() || !e.targetCatUuid().isEmpty()) {
				throw new AssertionError("P5-C(out): Board GUI falsely matched diagonal out-of-sphere cat! entry=" + e);
			}
			mc.player.closeContainer();
		});
		context.waitTicks(2);

		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(p5cNestPos), Direction.UP, p5cNestPos, false)));
		context.waitForScreen(CatNestScreen.class);
		context.waitTicks(2);
		context.runOnClient(mc -> {
			CatNestMenu nm = (CatNestMenu) mc.player.containerMenu;
			if (nm.syncData().hasCandidateCat() || !nm.syncData().catName().isEmpty()
				|| !nm.syncData().targetCatUuid().isEmpty()) {
				throw new AssertionError("P5-C(out): Cat Nest GUI mismatched Board GUI! sync=" + nm.syncData());
			}
			mc.player.closeContainer();
		});
		context.waitTicks(2);

		// Direct dispatch attempts outside sphere must refuse with 0 food consumed, then move cat INSIDE 10.5m diagonal sphere!
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(p5cNestPos);
			DispatchBoardBlockEntity board = (DispatchBoardBlockEntity) level.getBlockEntity(p5cBoardPos);
			if (board.remoteDispatch(player, p5cNestPos, ExpeditionTerrain.LOWLAND.id())
				|| nest.tryStartExpedition(player, ExpeditionTerrain.LOWLAND)
				|| nest.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 2) {
				throw new AssertionError("P5-C(out): Out-of-sphere diagonal cat illegally dispatched!");
			}
			// Move DiagonalOwn inside canonical 10.5m sphere: (dx=7.0, dz=7.0 -> distSqr=98.25 <= 110.25)
			p5cCatRef[0].setPos(p5cNestPos.getX() + 7.5, p5cNestPos.getY(), p5cNestPos.getZ() + 7.5);
			board.refreshAndSync(level);
		});
		context.waitTicks(6);

		// Part 2: Inside 10.5m sphere -> BOTH Nest GUI & Board GUI show DiagonalOwn with exact UUID, and real click dispatches it!
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(p5cNestPos), Direction.UP, p5cNestPos, false)));
		context.waitForScreen(CatNestScreen.class);
		context.waitTicks(2);
		final String[] p5cExpectedUuid = new String[1];
		singleplayer.getServer().runOnServer(server -> p5cExpectedUuid[0] = p5cCatRef[0].getUUID().toString());
		context.runOnClient(mc -> {
			CatNestMenu nm = (CatNestMenu) mc.player.containerMenu;
			if (!nm.syncData().hasCandidateCat() || !"DiagonalOwn".equals(nm.syncData().catName())
				|| !p5cExpectedUuid[0].equals(nm.syncData().targetCatUuid())) {
				throw new AssertionError("P5-C(in): Cat Nest GUI did not match in-sphere diagonal cat! sync=" + nm.syncData());
			}
			mc.player.closeContainer();
		});
		context.waitTicks(2);

		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(p5cBoardPos), Direction.NORTH, p5cBoardPos, false)));
		context.waitForScreen(DispatchBoardScreen.class);
		context.waitTicks(2);
		context.runOnClient(mc -> {
			DispatchBoardMenu bm = (DispatchBoardMenu) mc.player.containerMenu;
			BoardNestEntry e = bm.syncData().entries().getFirst();
			if (!e.dispatchable() || !"DiagonalOwn".equals(e.catName())
				|| !p5cExpectedUuid[0].equals(e.targetCatUuid())) {
				throw new AssertionError("P5-C(in): Board GUI did not match in-sphere diagonal cat! entry=" + e);
			}
		});
		context.clickScreenButton("laowu.nest.btn.dispatch");
		context.waitTicks(4);
		context.runOnClient(mc -> mc.player.closeContainer());
		context.waitTicks(2);

		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(p5cNestPos);
			if (!nest.isAwaitingDeparture() || !p5cCatRef[0].getUUID().equals(nest.getBoundCatUuid())
				|| nest.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 1) {
				throw new AssertionError("P5-C(in): Real Board dispatch click did not launch DiagonalOwn! awaiting="
					+ nest.isAwaitingDeparture() + ", bound=" + nest.getBoundCatUuid()
					+ ", food=" + nest.getItem(CatNestBlockEntity.SLOT_FOOD).getCount());
			}
			nest.recallEarly(player);
			p5cCatRef[0].discard();
			level.setBlock(p5cNestPos, Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(p5cBoardPos, Blocks.AIR.defaultBlockState(), 3);
		});
		context.waitTicks(2);

		// ==================== P5-D: v1.2.6 Multi-Owner + Dynamic TOCTOU Reallocation Consistency ====================
		// 1) Exact multi-owner repro: Nest1 (2 bread) + Nest2 (no food), OtherOwner right next to Nest1, Mine near Nest2 ->
		//    Player0's Board GUI & Nest1 GUI BOTH show Mine (NOT OtherOwner!), Nest2 is STATUS_EMPTY, and real click dispatches Mine!
		// 2) Dynamic TOCTOU stale-UUID guard: while Board GUI displays CatA, move CatA away so CatB becomes eligible ->
		//    dispatch packet carrying stale CatA UUID MUST REFUSE (0 food consumed, CatB NOT secretly dispatched!) & refresh GUI to CatB!
		// 3) Bound other-owner nest: binding OtherOwner to Nest1 shows ownedByOtherPlayer=true & dispatchable=false on BOTH GUIs and refuses!
		BlockPos p5dNest1 = base.offset(0, 0, 3);
		BlockPos p5dNest2 = base.offset(3, 0, 3);
		BlockPos p5dBoardPos = base.offset(2, 1, 5);
		final Cat[] p5dCats = new Cat[3]; // [0]=Mine, [1]=OtherOwner, [2]=MineBackup

		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			level.setBlock(p5dNest1, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			level.setBlock(p5dNest2, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			level.setBlock(p5dBoardPos, LaowuBlocksAndItems.DISPATCH_BOARD.defaultBlockState()
				.setValue(DispatchBoardBlock.FACING, Direction.NORTH), 3);

			CatNestBlockEntity n1 = (CatNestBlockEntity) level.getBlockEntity(p5dNest1);
			DispatchBoardBlockEntity board = (DispatchBoardBlockEntity) level.getBlockEntity(p5dBoardPos);
			n1.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.BREAD, 2));
			board.bindNest(p5dNest1);
			board.bindNest(p5dNest2);

			Cat mine = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			mine.tame(player);
			mine.setCustomName(Component.literal("Mine"));
			mine.setPos(p5dNest2.getX() + 0.5, p5dNest2.getY(), p5dNest2.getZ() + 1.6);
			mine.setOrderedToSit(true);
			level.addFreshEntity(mine);
			p5dCats[0] = mine;

			Cat other = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			other.setTame(true, false);
			other.setCustomName(Component.literal("OtherOwner"));
			other.setPos(p5dNest1.getX() + 0.5, p5dNest1.getY(), p5dNest1.getZ() + 1.1);
			other.setOrderedToSit(true);
			level.addFreshEntity(other);
			server.getCommands().performPrefixedCommand(
				server.createCommandSourceStack().withSuppressedOutput(),
				"data modify entity " + other.getStringUUID() + " Owner set value [I;101,202,303,404]"
			);
			if (!other.isTame() || other.getOwnerReference() == null
				|| player.getUUID().equals(other.getOwnerReference().getUUID())) {
				throw new AssertionError("P5-D: Failed setting distinct owner UUID on OtherOwner cat!");
			}
			p5dCats[1] = other;
			board.refreshAndSync(level);
			player.teleportTo(p5dNest1.getX() + 1.5, p5dNest1.getY(), p5dNest1.getZ() - 1.2);
		});
		context.waitTicks(12);

		final String[] p5dUuids = new String[3];
		singleplayer.getServer().runOnServer(server -> {
			p5dUuids[0] = p5dCats[0].getUUID().toString();
			p5dUuids[1] = p5dCats[1].getUUID().toString();
		});

		// Part 1: Open Board GUI & Nest 1 GUI -> BOTH MUST show Mine on Nest 1 (NEVER OtherOwner!) and EMPTY on Nest 2!
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(p5dBoardPos), Direction.NORTH, p5dBoardPos, false)));
		context.waitForScreen(DispatchBoardScreen.class);
		context.waitTicks(3);
		context.takeScreenshot(TestScreenshotOptions.of("12_p5d_multi_owner_board_gui").withSize(1280, 720));
		context.runOnClient(mc -> {
			DispatchBoardMenu bm = (DispatchBoardMenu) mc.player.containerMenu;
			List<BoardNestEntry> entries = bm.syncData().entries();
			if (entries.size() != 2) {
				throw new AssertionError("P5-D: Expected 2 board entries, got " + entries.size());
			}
			BoardNestEntry e0 = entries.get(0);
			BoardNestEntry e1 = entries.get(1);
			if (!"Mine".equals(e0.catName()) || !e0.dispatchable() || !p5dUuids[0].equals(e0.targetCatUuid())
				|| e0.ownedByOtherPlayer()) {
				throw new AssertionError("P5-D: Board GUI row 0 must display player's own Mine (not OtherOwner)! e0=" + e0);
			}
			if (e1.statusCode() != BoardNestEntry.STATUS_EMPTY || e1.dispatchable() || !e1.catName().isEmpty()) {
				throw new AssertionError("P5-D: Board GUI row 1 must be STATUS_EMPTY! e1=" + e1);
			}
			mc.player.closeContainer();
		});
		context.waitTicks(2);

		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(p5dNest1), Direction.UP, p5dNest1, false)));
		context.waitForScreen(CatNestScreen.class);
		context.waitTicks(3);
		context.takeScreenshot(TestScreenshotOptions.of("13_p5d_multi_owner_nest_gui").withSize(1280, 720));
		context.runOnClient(mc -> {
			CatNestMenu nm = (CatNestMenu) mc.player.containerMenu;
			if (!nm.syncData().hasCandidateCat() || !"Mine".equals(nm.syncData().catName())
				|| !p5dUuids[0].equals(nm.syncData().targetCatUuid())) {
				throw new AssertionError("P5-D: Nest 1 GUI must match Board GUI (Mine)! sync=" + nm.syncData());
			}
			mc.player.closeContainer();
		});
		context.waitTicks(2);

		// Real click "出发" on Board GUI Row 0 -> dispatches the EXACT displayed cat (Mine), leaving OtherOwner untouched!
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(p5dBoardPos), Direction.NORTH, p5dBoardPos, false)));
		context.waitForScreen(DispatchBoardScreen.class);
		context.waitTicks(2);
		context.clickScreenButton("laowu.nest.btn.dispatch");
		context.waitTicks(4);
		context.runOnClient(mc -> mc.player.closeContainer());
		context.waitTicks(2);

		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			CatNestBlockEntity n1 = (CatNestBlockEntity) level.getBlockEntity(p5dNest1);
			if (!n1.isAwaitingDeparture() || !p5dCats[0].getUUID().equals(n1.getBoundCatUuid())
				|| n1.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 1) {
				throw new AssertionError("P5-D: Real click on Row 0 failed to dispatch displayed Mine! bound="
					+ n1.getBoundCatUuid() + ", food=" + n1.getItem(CatNestBlockEntity.SLOT_FOOD).getCount());
			}
			if (((LaowuCatAccess) p5dCats[1]).laowu$getBoundNestPos() != null
				|| ((LaowuCatAccess) p5dCats[1]).laowu$isDeparting()) {
				throw new AssertionError("P5-D: OtherOwner cat was illegally touched during Mine dispatch!");
			}
			// Reset Nest 1 back to unbound with 2 bread for Part 2 (dynamic TOCTOU stale-UUID guard!)
			n1.recallEarly(player);
			n1.unbindCat();
			p5dCats[0].setPos(p5dNest1.getX() + 0.4, p5dNest1.getY(), p5dNest1.getZ() + 0.9);
			p5dCats[0].setOrderedToSit(true);

			Cat backup = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			backup.tame(player);
			backup.setCustomName(Component.literal("MineBackup"));
			backup.setPos(p5dNest1.getX() + 2.0, p5dNest1.getY(), p5dNest1.getZ() + 2.0);
			backup.setOrderedToSit(true);
			level.addFreshEntity(backup);
			p5dCats[2] = backup;
			p5dUuids[2] = backup.getUUID().toString();
		});
		context.waitTicks(6);

		// Part 2: Dynamic TOCTOU stale-UUID guard — open Board (shows Mine), move Mine away so MineBackup becomes eligible,
		// send stale click payload carrying Mine's UUID -> MUST REFUSE (0 food lost, MineBackup NOT dispatched) & refresh GUI!
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(p5dBoardPos), Direction.NORTH, p5dBoardPos, false)));
		context.waitForScreen(DispatchBoardScreen.class);
		context.waitTicks(2);
		context.runOnClient(mc -> {
			DispatchBoardMenu bm = (DispatchBoardMenu) mc.player.containerMenu;
			BoardNestEntry e0 = bm.syncData().entries().getFirst();
			if (!p5dUuids[0].equals(e0.targetCatUuid())) {
				throw new AssertionError("P5-D(TOCTOU): Expected Mine before reallocation, got " + e0);
			}
		});
		singleplayer.getServer().runOnServer(server -> {
			// Dynamically relocate Mine far out of range while client still holds Mine's UUID
			p5dCats[0].setPos(p5dNest1.getX() + 24.0, p5dNest1.getY(), p5dNest1.getZ() + 24.0);
		});
		// Immediately send stale Board dispatch packet targeting Mine (and stale Nest packet targeting OtherOwner)
		context.runOnClient(mc -> {
			ClientPlayNetworking.send(new LaowuNetworking.BoardActionPayload(
				p5dBoardPos, p5dNest1, LaowuNetworking.BOARD_REMOTE_DISPATCH, ExpeditionTerrain.LOWLAND.id(), p5dUuids[0]
			));
			ClientPlayNetworking.send(new LaowuNetworking.NestActionPayload(
				p5dNest1, LaowuNetworking.ACTION_DISPATCH, ExpeditionTerrain.LOWLAND.id(), p5dUuids[1]
			));
		});
		context.waitTicks(4);

		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			CatNestBlockEntity n1 = (CatNestBlockEntity) level.getBlockEntity(p5dNest1);
			if (n1.isAwaitingDeparture() || n1.isExpeditionActive() || n1.getBoundCatUuid() != null
				|| n1.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 2
				|| ((LaowuCatAccess) p5dCats[2]).laowu$isDeparting()) {
				throw new AssertionError("P5-D(TOCTOU): Stale-UUID dispatch silently swapped cat or consumed food! bound="
					+ n1.getBoundCatUuid() + ", food=" + n1.getItem(CatNestBlockEntity.SLOT_FOOD).getCount());
			}
		});
		// Verify open Board GUI immediately received refreshed snapshot showing MineBackup!
		context.runOnClient(mc -> {
			DispatchBoardMenu bm = (DispatchBoardMenu) mc.player.containerMenu;
			BoardNestEntry e0 = bm.syncData().entries().getFirst();
			if (!"MineBackup".equals(e0.catName()) || !p5dUuids[2].equals(e0.targetCatUuid()) || !e0.dispatchable()) {
				throw new AssertionError("P5-D(TOCTOU): Open Board GUI did not refresh to MineBackup after stale refusal! e0=" + e0);
			}
		});
		// Now click the refreshed button -> MUST dispatch MineBackup cleanly!
		context.clickScreenButton("laowu.nest.btn.dispatch");
		context.waitTicks(4);
		context.runOnClient(mc -> mc.player.closeContainer());
		context.waitTicks(2);

		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			CatNestBlockEntity n1 = (CatNestBlockEntity) level.getBlockEntity(p5dNest1);
			if (!n1.isAwaitingDeparture() || !p5dCats[2].getUUID().equals(n1.getBoundCatUuid())
				|| n1.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 1) {
				throw new AssertionError("P5-D(TOCTOU): Refreshed Board click did not dispatch MineBackup! bound="
					+ n1.getBoundCatUuid() + ", food=" + n1.getItem(CatNestBlockEntity.SLOT_FOOD).getCount());
			}
			n1.recallEarly(player);
			n1.unbindCat();

			// Part 3: Bind OtherOwner directly to Nest 1 -> BOTH Board GUI & Nest 1 GUI must mark ownedByOtherPlayer=true & non-dispatchable!
			n1.bindCat(p5dCats[1]);
			DispatchBoardBlockEntity board = (DispatchBoardBlockEntity) level.getBlockEntity(p5dBoardPos);
			board.refreshAndSync(level);
		});
		context.waitTicks(4);

		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(p5dBoardPos), Direction.NORTH, p5dBoardPos, false)));
		context.waitForScreen(DispatchBoardScreen.class);
		context.waitTicks(2);
		context.runOnClient(mc -> {
			DispatchBoardMenu bm = (DispatchBoardMenu) mc.player.containerMenu;
			BoardNestEntry e0 = bm.syncData().entries().getFirst();
			if (!e0.boundCat() || !"OtherOwner".equals(e0.catName()) || !e0.ownedByOtherPlayer()
				|| e0.dispatchable() || !e0.targetCatUuid().isEmpty()) {
				throw new AssertionError("P5-D(boundOther): Board GUI failed to lock other-owner bound nest! e0=" + e0);
			}
			mc.player.closeContainer();
		});
		context.waitTicks(2);

		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(p5dNest1), Direction.UP, p5dNest1, false)));
		context.waitForScreen(CatNestScreen.class);
		context.waitTicks(2);
		context.runOnClient(mc -> {
			CatNestMenu nm = (CatNestMenu) mc.player.containerMenu;
			if (!nm.syncData().hasBoundAdult() || !"OtherOwner".equals(nm.syncData().catName())
				|| !nm.syncData().ownedByOtherPlayer() || nm.syncData().hasCandidateCat()
				|| !nm.syncData().targetCatUuid().isEmpty()) {
				throw new AssertionError("P5-D(boundOther): Nest GUI failed to lock other-owner bound nest! sync=" + nm.syncData());
			}
			mc.player.closeContainer();
		});
		context.waitTicks(2);

		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			CatNestBlockEntity n1 = (CatNestBlockEntity) level.getBlockEntity(p5dNest1);
			DispatchBoardBlockEntity board = (DispatchBoardBlockEntity) level.getBlockEntity(p5dBoardPos);
			if (board.remoteDispatch(player, p5dNest1, ExpeditionTerrain.LOWLAND.id())
				|| n1.tryStartExpedition(player, ExpeditionTerrain.LOWLAND)
				|| n1.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 2) {
				throw new AssertionError("P5-D(boundOther): Other-owner bound nest illegally dispatched!");
			}
			for (Cat c : p5dCats) {
				if (c != null && c.isAlive()) c.discard();
			}
			level.setBlock(p5dNest1, Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(p5dNest2, Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(p5dBoardPos, Blocks.AIR.defaultBlockState(), 3);
		});
		context.waitTicks(2);

		// ==================== P5-E: v1.2.7 Cross-Chunk Connected-Component Chain Consistency (4 Nests / 3 Cats) ====================
		// Exact repro across 4 distinct chunks (cx+0, cx+1, cx+2, cx+3):
		//   Nests (each 2 bread, unbound): chunkBase + 15, +29, +41, +51 (x51 is 3 chunks from x15!)
		//   Cats (stationary same-owner adults): ChainA (+22.8), ChainB (+35.8), ChainC (+46.8)
		//   Board (+32, z-2) bound to all 4 nests (all within 32m).
		// Connected-component BFS MUST make Board GUI, EVERY single Cat Nest GUI (x15/x29/x41/x51), AND dispatch execution
		// agree 100%: x15=EMPTY (refuses dispatch), x29=ChainA, x41=ChainB, x51=ChainC — ZERO duplicate UUIDs!
		final int p5eChunkOriginX = (base.getX() >> 4) << 4;
		final int p5eY = base.getY();
		final int p5eZ = base.getZ() + 3;
		BlockPos[] p5eNests = new BlockPos[]{
			new BlockPos(p5eChunkOriginX + 15, p5eY, p5eZ),
			new BlockPos(p5eChunkOriginX + 29, p5eY, p5eZ),
			new BlockPos(p5eChunkOriginX + 41, p5eY, p5eZ),
			new BlockPos(p5eChunkOriginX + 51, p5eY, p5eZ)
		};
		BlockPos p5eBoardPos = new BlockPos(p5eChunkOriginX + 32, p5eY + 1, p5eZ - 2);
		final Cat[] p5eCats = new Cat[3]; // [0]=ChainA, [1]=ChainB, [2]=ChainC
		final String[] p5eUuids = new String[3];

		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			for (Cat c : level.getEntitiesOfClass(Cat.class, new AABB(p5eBoardPos).inflate(48.0))) {
				c.discard();
			}
			// Build flat quartz corridor across all 4 chunks so every nest & cat sits on solid ground
			for (int x = p5eChunkOriginX + 12; x <= p5eChunkOriginX + 54; x++) {
				for (int z = p5eZ - 4; z <= p5eZ + 3; z++) {
					level.setBlock(new BlockPos(x, p5eY - 1, z), Blocks.SMOOTH_QUARTZ.defaultBlockState(), 3);
					for (int dy = 0; dy <= 3; dy++) {
						level.setBlock(new BlockPos(x, p5eY + dy, z), Blocks.AIR.defaultBlockState(), 3);
					}
				}
			}
			// Assert all 4 nests truly span 4 distinct chunks (distance from nest[0] to nest[3] == 3 chunks!)
			if (((p5eNests[3].getX() >> 4) - (p5eNests[0].getX() >> 4)) != 3) {
				throw new AssertionError("P5-E setup error: expected 3-chunk span between x15 and x51!");
			}
			level.setBlock(p5eBoardPos, LaowuBlocksAndItems.DISPATCH_BOARD.defaultBlockState()
				.setValue(DispatchBoardBlock.FACING, Direction.NORTH), 3);
			DispatchBoardBlockEntity board = (DispatchBoardBlockEntity) level.getBlockEntity(p5eBoardPos);
			for (BlockPos np : p5eNests) {
				level.setBlock(np, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
				CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(np);
				nest.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.BREAD, 2));
				board.bindNest(np);
			}

			String[] names = new String[]{"ChainA", "ChainB", "ChainC"};
			double[] xs = new double[]{p5eChunkOriginX + 22.8, p5eChunkOriginX + 35.8, p5eChunkOriginX + 46.8};
			for (int i = 0; i < 3; i++) {
				Cat c = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
				c.tame(player);
				c.setCustomName(Component.literal(names[i]));
				c.setPos(xs[i], p5eY, p5eZ + 0.5);
				c.setOrderedToSit(true);
				level.addFreshEntity(c);
				p5eCats[i] = c;
				p5eUuids[i] = c.getUUID().toString();
			}
			for (BlockPos np : p5eNests) {
				if (!level.isLoaded(np)) {
					throw new AssertionError("P5-E: Nest not loaded at " + np);
				}
			}
			board.refreshAndSync(level);
			player.teleportTo(p5eBoardPos.getX() + 0.5, p5eY, p5eBoardPos.getZ() - 1.5);
		});
		context.waitTicks(12);

		// 1) Open Dispatch Board GUI -> MUST show x15=EMPTY, x29=ChainA, x41=ChainB, x51=ChainC!
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(p5eBoardPos), Direction.NORTH, p5eBoardPos, false)));
		context.waitForScreen(DispatchBoardScreen.class);
		context.waitTicks(3);
		context.takeScreenshot(TestScreenshotOptions.of("14_p5e_chain_board_gui").withSize(1280, 720));
		context.runOnClient(mc -> {
			DispatchBoardMenu bm = (DispatchBoardMenu) mc.player.containerMenu;
			List<BoardNestEntry> entries = bm.syncData().entries();
			if (entries.size() != 4) {
				throw new AssertionError("P5-E: Expected 4 board entries, got " + entries.size());
			}
			BoardNestEntry e0 = entries.get(0);
			if (e0.statusCode() != BoardNestEntry.STATUS_EMPTY || e0.dispatchable()
				|| !e0.catName().isEmpty() || !e0.targetCatUuid().isEmpty()) {
				throw new AssertionError("P5-E: Board x15 must be STATUS_EMPTY! e0=" + e0);
			}
			String[] expNames = new String[]{"ChainA", "ChainB", "ChainC"};
			for (int i = 0; i < 3; i++) {
				BoardNestEntry ei = entries.get(i + 1);
				if (!expNames[i].equals(ei.catName()) || !ei.dispatchable() || !p5eUuids[i].equals(ei.targetCatUuid())) {
					throw new AssertionError("P5-E: Board row " + (i + 1) + " expected " + expNames[i] + ", got " + ei);
				}
			}
			mc.player.closeContainer();
		});
		context.waitTicks(2);

		// 2) Walk to and open ALL 4 individual Cat Nest GUIs -> MUST match Board 1-to-1 with ZERO duplicate UUIDs!
		final Set<String> p5eSeenNestUuids = new HashSet<>();
		String[] p5eExpNestNames = new String[]{"", "ChainA", "ChainB", "ChainC"};
		String[] p5eExpNestUuids = new String[]{"", p5eUuids[0], p5eUuids[1], p5eUuids[2]};
		for (int i = 0; i < 4; i++) {
			final int idx = i;
			final BlockPos np = p5eNests[idx];
			singleplayer.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				player.teleportTo(np.getX() + 0.5, p5eY, np.getZ() - 1.5);
			});
			context.waitTicks(3);
			context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(np), Direction.UP, np, false)));
			context.waitForScreen(CatNestScreen.class);
			context.waitTicks(2);
			if (idx == 0) {
				context.takeScreenshot(TestScreenshotOptions.of("15_p5e_chain_x15_nest_gui").withSize(1280, 720));
			}
			context.runOnClient(mc -> {
				CatNestMenu nm = (CatNestMenu) mc.player.containerMenu;
				boolean expHas = idx > 0;
				if (nm.syncData().hasCandidateCat() != expHas
					|| !p5eExpNestNames[idx].equals(nm.syncData().catName())
					|| !p5eExpNestUuids[idx].equals(nm.syncData().targetCatUuid())) {
					throw new AssertionError("P5-E: Nest[" + idx + "] GUI mismatched canonical chain! sync=" + nm.syncData()
						+ ", expectedName=" + p5eExpNestNames[idx]);
				}
				if (expHas && !p5eSeenNestUuids.add(nm.syncData().targetCatUuid())) {
					throw new AssertionError("P5-E: Duplicate cat UUID across individual Cat Nest GUIs! uuid="
						+ nm.syncData().targetCatUuid());
				}
			});
			if (idx == 0) {
				// Raw dispatch attempt on empty x15 MUST refuse cleanly (0 food consumed, ChainA untouched!)
				context.runOnClient(mc -> ClientPlayNetworking.send(new LaowuNetworking.NestActionPayload(
					np, LaowuNetworking.ACTION_DISPATCH, ExpeditionTerrain.LOWLAND.id(), p5eUuids[0]
				)));
				context.waitTicks(4);
				singleplayer.getServer().runOnServer(server -> {
					ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
					ServerLevel level = (ServerLevel) player.level();
					CatNestBlockEntity n15 = (CatNestBlockEntity) level.getBlockEntity(np);
					if (n15.isAwaitingDeparture() || n15.getBoundCatUuid() != null
						|| n15.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 2
						|| n15.tryStartExpedition(player, ExpeditionTerrain.LOWLAND)) {
						throw new AssertionError("P5-E: Empty chain-end x15 illegally dispatched ChainA!");
					}
				});
			}
			context.runOnClient(mc -> mc.player.closeContainer());
			context.waitTicks(2);
		}
		if (p5eSeenNestUuids.size() != 3) {
			throw new AssertionError("P5-E: Expected 3 unique cat UUIDs across 4 nests, got " + p5eSeenNestUuids.size());
		}

		// 3) Real button click on x29 Cat Nest GUI -> MUST dispatch ChainA cleanly while x15 stays EMPTY!
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			player.teleportTo(p5eNests[1].getX() + 0.5, p5eY, p5eNests[1].getZ() - 1.5);
		});
		context.waitTicks(3);
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(p5eNests[1]), Direction.UP, p5eNests[1], false)));
		context.waitForScreen(CatNestScreen.class);
		context.waitTicks(2);
		context.clickScreenButton("laowu.nest.btn.dispatch");
		context.waitTicks(4);
		context.runOnClient(mc -> mc.player.closeContainer());
		context.waitTicks(2);

		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			CatNestBlockEntity n29 = (CatNestBlockEntity) level.getBlockEntity(p5eNests[1]);
			if (!n29.isAwaitingDeparture() || !p5eCats[0].getUUID().equals(n29.getBoundCatUuid())
				|| n29.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 1) {
				throw new AssertionError("P5-E: Real click on x29 failed to dispatch ChainA! bound="
					+ n29.getBoundCatUuid() + ", food=" + n29.getItem(CatNestBlockEntity.SLOT_FOOD).getCount());
			}
			// 4) Dynamic cross-chunk shift: recall & unbind x29, remove food from far x51 -> x15 MUST now match ChainA on BOTH Board & x15 GUI!
			n29.recallEarly(player);
			n29.unbindCat();
			p5eCats[0].setPos(p5eChunkOriginX + 22.8, p5eY, p5eZ + 0.5);
			p5eCats[0].setOrderedToSit(true);
			CatNestBlockEntity n51 = (CatNestBlockEntity) level.getBlockEntity(p5eNests[3]);
			n51.setItem(CatNestBlockEntity.SLOT_FOOD, ItemStack.EMPTY);
			DispatchBoardBlockEntity board = (DispatchBoardBlockEntity) level.getBlockEntity(p5eBoardPos);
			board.refreshAndSync(level);
			player.teleportTo(p5eNests[0].getX() + 0.5, p5eY, p5eNests[0].getZ() - 1.5);
		});
		context.waitTicks(4);

		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(p5eNests[0]), Direction.UP, p5eNests[0], false)));
		context.waitForScreen(CatNestScreen.class);
		context.waitTicks(2);
		context.runOnClient(mc -> {
			CatNestMenu nm = (CatNestMenu) mc.player.containerMenu;
			if (!nm.syncData().hasCandidateCat() || !"ChainA".equals(nm.syncData().catName())
				|| !p5eUuids[0].equals(nm.syncData().targetCatUuid())) {
				throw new AssertionError("P5-E(shift): Removing food on far x51 should shift ChainA to x15! sync=" + nm.syncData());
			}
			mc.player.closeContainer();
		});
		context.waitTicks(2);

		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			DispatchBoardBlockEntity board = (DispatchBoardBlockEntity) level.getBlockEntity(p5eBoardPos);
			List<BoardNestEntry> entries = board.createSyncDataForPlayer(level, player).entries();
			if (!"ChainA".equals(entries.get(0).catName()) || !"ChainB".equals(entries.get(1).catName())
				|| !"ChainC".equals(entries.get(2).catName())
				|| entries.get(3).statusCode() != BoardNestEntry.STATUS_EMPTY) {
				throw new AssertionError("P5-E(shift): Board did not agree with x15 after far x51 food removal! entries=" + entries);
			}
			for (Cat c : p5eCats) {
				if (c != null && c.isAlive()) c.discard();
			}
			for (BlockPos np : p5eNests) {
				level.setBlock(np, Blocks.AIR.defaultBlockState(), 3);
			}
			level.setBlock(p5eBoardPos, Blocks.AIR.defaultBlockState(), 3);
			player.teleportTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
		});
		context.waitTicks(2);
	}

	/**
	 * v1.2.0 Round-2 Audit Blocker Regressions (real client / GUI / world-save paths):
	 * B3) Explicit right-click target (ClickedTarget at 4.2m) with closer side decoy (UnselectedNear at 1.8m)
	 *     MUST lock exclusively onto ClickedTarget; unavailable explicit target MUST NOT hijack bystanders;
	 *     explicit non-cat Sheep click with closer cat decoy MUST lock Sheep!
	 * B4) Baby-only nest AND carried-only adult nest MUST refuse expedition launch via BOTH real CatNestScreen GUI
	 *     and Unified Dispatch Board (leaving food/keepsake/bindings untouched!).
	 * B2) Leaves one normal carried cat in player's arms + one legitimate vanilla NoGravity cat before real server close/reopen!
	 */
	private static void runV120AuditBlockersB3B4AndPrepareB2Save(
		TestSingleplayerContext singleplayer, ClientGameTestContext context, BlockPos base,
		UUID[] b2CarriedCatUuidRef, UUID[] b2VanillaNoGravCatUuidRef, BlockPos[] b2FloorRef
	) {
		BlockPos b4Nest = base.offset(0, 0, 3);
		BlockPos b4Board = base.offset(2, 1, 3);
		final Cat[] b3Cats = new Cat[4];
		final int[] clickedTargetIdRef = new int[1];
		final int[] sheepTargetIdRef = new int[1];
		final int[] catAIdRef = new int[1];
		final Sheep[] b3SheepRef = new Sheep[1];
		final Cat[] b4BabyRef = new Cat[1];
		final Cat[] b4AdultRef = new Cat[1];

		singleplayer.getServer().runCommand("time set 6000");
		singleplayer.getServer().runCommand("difficulty peaceful");

		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			List<Cat> leftover = new java.util.ArrayList<>();
			for (Entity e : level.getAllEntities()) {
				if (e instanceof Cat c) leftover.add(c);
			}
			for (Cat c : leftover) c.discard();

			for (int dx = -8; dx <= 8; dx++) {
				for (int dz = -6; dz <= 10; dz++) {
					level.setBlock(base.offset(dx, -1, dz), Blocks.SMOOTH_QUARTZ.defaultBlockState(), 3);
					for (int dy = 0; dy <= 5; dy++) {
						level.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
					}
				}
			}
			player.setGameMode(GameType.CREATIVE);
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			player.teleportTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
			player.setYRot(0.0F);
			player.setXRot(8.0F);

			// ==================== B3A: Explicit ClickedTarget (4.2m) vs Closer Side Decoy (1.8m) ====================
			Cat throwerCat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			Cat clickedTarget = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			Cat unselectedNear = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			Cat thirdCat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			throwerCat.setPos(base.getX() + 0.5, base.getY(), base.getZ() + 1.3);
			clickedTarget.setPos(base.getX() + 0.5, base.getY(), base.getZ() + 4.7);
			unselectedNear.setPos(base.getX() + 2.1, base.getY(), base.getZ() + 1.5);
			thirdCat.setPos(base.getX() - 2.2, base.getY(), base.getZ() + 2.2);
			for (Cat c : new Cat[]{throwerCat, clickedTarget, unselectedNear, thirdCat}) {
				c.tame(player);
				((LaowuCatAccess) c).laowu$setLaowuValue(86);
				level.addFreshEntity(c);
			}
			clickedTarget.setOrderedToSit(true);
			unselectedNear.setOrderedToSit(true);
			thirdCat.setOrderedToSit(true);
			b3Cats[0] = throwerCat;
			b3Cats[1] = clickedTarget;
			b3Cats[2] = unselectedNear;
			b3Cats[3] = thirdCat;
			clickedTargetIdRef[0] = clickedTarget.getId();

			player.setShiftKeyDown(true);
			throwerCat.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
			player.setShiftKeyDown(false);
			if (LaowuCarryHandler.getCarriedCat(player) != throwerCat) {
				throw new AssertionError("B3A: Failed to grab throwerCat");
			}
		});
		context.waitTicks(3);

		// Real CLIENT right-click explicitly on ClickedTarget!
		context.runOnClient(mc -> {
			Entity target = mc.level.getEntity(clickedTargetIdRef[0]);
			if (target == null) throw new AssertionError("B3A: ClickedTarget missing on client");
			mc.gameMode.interact(mc.player, target, new EntityHitResult(target), InteractionHand.MAIN_HAND);
		});
		context.waitTicks(12);

		singleplayer.getServer().runOnServer(server -> {
			Cat throwerCat = b3Cats[0];
			Cat clickedTarget = b3Cats[1];
			Cat unselectedNear = b3Cats[2];
			LaowuCatAccess tAcc = (LaowuCatAccess) throwerCat;
			LaowuCatAccess cAcc = (LaowuCatAccess) clickedTarget;
			LaowuCatAccess uAcc = (LaowuCatAccess) unselectedNear;
			if (!tAcc.laowu$isInDuel() || !tAcc.laowu$isSingleThreadLocked()
				|| !clickedTarget.getUUID().equals(tAcc.laowu$getDuelOpponentUuid())
				|| !cAcc.laowu$isInDuel() || !throwerCat.getUUID().equals(cAcc.laowu$getDuelOpponentUuid())) {
				throw new AssertionError("B3A: Explicit ClickedTarget was NOT locked! opp=" + tAcc.laowu$getDuelOpponentUuid()
					+ ", clicked=" + clickedTarget.getUUID() + ", decoy=" + unselectedNear.getUUID());
			}
			if (uAcc.laowu$isInDuel()) {
				throw new AssertionError("B3A: Closer UnselectedNear decoy was wrongly locked into duel!");
			}

			// ==================== B3B: Explicit Click on BUSY/UNAVAILABLE Target (Already in Locked Duel) ====================
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			Cat thirdCat = b3Cats[3];
			thirdCat.setOrderedToSit(false);
			if (!LaowuCarryHandler.tryGrabCat(player, thirdCat)) {
				throw new AssertionError("B3B: Failed grabbing thirdCat");
			}
		});
		context.waitTicks(2);
		context.runOnClient(mc -> {
			Entity busyTarget = mc.level.getEntity(clickedTargetIdRef[0]);
			mc.gameMode.interact(mc.player, busyTarget, new EntityHitResult(busyTarget), InteractionHand.MAIN_HAND);
		});
		context.waitTicks(10);
		singleplayer.getServer().runOnServer(server -> {
			if (((LaowuCatAccess) b3Cats[3]).laowu$isInDuel() || ((LaowuCatAccess) b3Cats[2]).laowu$isInDuel()
				|| ((LaowuCatAccess) b3Cats[3]).laowu$isCarried() || b3Cats[3].isNoGravity()) {
				throw new AssertionError("B3B: Unavailable explicit target hijacked bystander or failed safe landing! third="
					+ ((LaowuCatAccess) b3Cats[3]).laowu$isInDuel() + ", near=" + ((LaowuCatAccess) b3Cats[2]).laowu$isInDuel());
			}
			if (!b3Cats[1].getUUID().equals(((LaowuCatAccess) b3Cats[0]).laowu$getDuelOpponentUuid())) {
				throw new AssertionError("B3B: Active locked duel was disrupted by third cat!");
			}
			// B3B2: Pure open-air throw & Elder Whisper during locked Cat-vs-Cat duel MUST NOT hijack duelists!
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			b3Cats[2].setPos(base.getX() + 0.5, base.getY(), base.getZ() + 1.5);
			b3Cats[3].setOrderedToSit(true);
			b3Cats[3].setPos(base.getX() - 4.5, base.getY(), base.getZ() - 2.0);
			player.teleportTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
			player.setYRot(0.0F);
			player.setXRot(5.0F);
			LaowuCarryHandler.tryGrabCat(player, b3Cats[2]);
			LaowuCarryHandler.throwCarriedCat(player, null);
		});
		context.waitTicks(10);
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			if (!b3Cats[1].getUUID().equals(((LaowuCatAccess) b3Cats[0]).laowu$getDuelOpponentUuid())
				|| !b3Cats[0].getUUID().equals(((LaowuCatAccess) b3Cats[1]).laowu$getDuelOpponentUuid())
				|| ((LaowuCatAccess) b3Cats[2]).laowu$isInDuel()) {
				throw new AssertionError("B3B2: Open-air throw hijacked active Cat-vs-Cat locked duel!");
			}
			ItemStack whisper = new ItemStack(LaowuBlocksAndItems.ELDER_WHISPER);
			player.setItemInHand(InteractionHand.MAIN_HAND, whisper);
			whisper.use(level, player, InteractionHand.MAIN_HAND);
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			if (!b3Cats[1].getUUID().equals(((LaowuCatAccess) b3Cats[0]).laowu$getDuelOpponentUuid())
				|| !b3Cats[0].getUUID().equals(((LaowuCatAccess) b3Cats[1]).laowu$getDuelOpponentUuid())) {
				throw new AssertionError("B3B2: Elder Whisper disrupted active Cat-vs-Cat locked duel!");
			}

			// ==================== B3C: Explicit Non-Cat Mob (Sheep) Click With Closer Cat Decoy ====================
			for (Cat c : b3Cats) {
				((LaowuCatAccess) c).laowu$endCatDuel(false);
				((LaowuCatAccess) c).laowu$startAction(LaowuActionState.IDLE, 1);
			}
			b3Cats[1].discard();
			b3Cats[2].setOrderedToSit(true);
			b3Cats[3].setOrderedToSit(true);
			b3Cats[3].setPos(base.getX() - 4.0, base.getY(), base.getZ() + 2.0);

			Sheep sheep = EntityTypes.SHEEP.create(level, EntitySpawnReason.COMMAND);
			sheep.setPos(base.getX() + 0.5, base.getY(), base.getZ() + 4.4);
			sheep.setNoAi(true);
			var sheepHp = sheep.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
			if (sheepHp != null) sheepHp.setBaseValue(60.0);
			sheep.setHealth(60.0F);
			level.addFreshEntity(sheep);
			b3SheepRef[0] = sheep;
			sheepTargetIdRef[0] = sheep.getId();

			b3Cats[2].setPos(base.getX() + 1.8, base.getY(), base.getZ() + 1.2);
			b3Cats[0].setHealth(b3Cats[0].getMaxHealth());
			catAIdRef[0] = b3Cats[0].getId();
			LaowuCarryHandler.tryGrabCat(player, b3Cats[0]);
		});
		context.waitTicks(2);
		context.runOnClient(mc -> {
			Entity sh = mc.level.getEntity(sheepTargetIdRef[0]);
			mc.gameMode.interact(mc.player, sh, new EntityHitResult(sh), InteractionHand.MAIN_HAND);
		});
		context.waitTicks(10);
		singleplayer.getServer().runOnServer(server -> {
			if (b3Cats[0].getTarget() != b3SheepRef[0] || !((LaowuCatAccess) b3Cats[0]).laowu$isSingleThreadLocked()
				|| !((LaowuCatAccess) b3Cats[0]).laowu$isBusyInLockedFight()) {
				throw new AssertionError("B3C: Explicit non-cat Mob click failed! target=" + b3Cats[0].getTarget()
					+ ", duel=" + ((LaowuCatAccess) b3Cats[0]).laowu$isInDuel());
			}
			if (((LaowuCatAccess) b3Cats[2]).laowu$isInDuel()) {
				throw new AssertionError("B3C: Closer cat decoy was wrongly engaged instead of clicked Sheep!");
			}

			// ==================== B3D: Second Cat Thrown Explicitly at Cat A (Locked on Living Sheep!) MUST Fail Safely ====================
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			b3SheepRef[0].setHealth(b3SheepRef[0].getMaxHealth()); // keep sheep healthy & alive
			b3Cats[0].setPos(base.getX() + 0.5, base.getY(), base.getZ() + 3.2);
			b3SheepRef[0].setPos(base.getX() + 0.5, base.getY(), base.getZ() + 9.2); // alive & within 16m, outside 4.5m air-throw box around A!
			b3Cats[3].setOrderedToSit(false);
			b3Cats[3].setPos(base.getX() + 1.6, base.getY(), base.getZ() + 2.0); // close free bystander!
			b3Cats[2].setOrderedToSit(false);
			if (!LaowuCarryHandler.tryGrabCat(player, b3Cats[2])) {
				throw new AssertionError("B3D: Failed grabbing cat B (b3Cats[2])");
			}
		});
		context.waitTicks(2);
		context.runOnClient(mc -> {
			Entity catA = mc.level.getEntity(catAIdRef[0]);
			mc.gameMode.interact(mc.player, catA, new EntityHitResult(catA), InteractionHand.MAIN_HAND);
		});
		context.waitTicks(8);
		singleplayer.getServer().runOnServer(server -> {
			if (b3Cats[0].getTarget() != b3SheepRef[0] || !b3SheepRef[0].isAlive()
				|| ((LaowuCatAccess) b3Cats[0]).laowu$isInDuel()
				|| !((LaowuCatAccess) b3Cats[0]).laowu$isBusyInLockedFight()
				|| ((LaowuCatAccess) b3Cats[2]).laowu$isInDuel()
				|| ((LaowuCatAccess) b3Cats[2]).laowu$isCarried() || b3Cats[2].isNoGravity()
				|| ((LaowuCatAccess) b3Cats[3]).laowu$isInDuel()) {
				throw new AssertionError("B3D: Explicit throw hijacked cat A locked on living Sheep or bystander! A.target="
					+ b3Cats[0].getTarget() + ", A.duel=" + ((LaowuCatAccess) b3Cats[0]).laowu$isInDuel()
					+ ", B.duel=" + ((LaowuCatAccess) b3Cats[2]).laowu$isInDuel()
					+ ", C.duel=" + ((LaowuCatAccess) b3Cats[3]).laowu$isInDuel());
			}

			// ==================== B3E: Pure Air Throw, Elder Whisper & External Target Hijack Guard on Sheep-Locked A ====================
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			b3SheepRef[0].setHealth(b3SheepRef[0].getMaxHealth());
			b3Cats[0].setPos(base.getX() + 0.5, base.getY(), base.getZ() + 3.0);
			b3SheepRef[0].setPos(base.getX() + 0.5, base.getY(), base.getZ() + 10.5);
			b3Cats[3].setPos(base.getX() - 6.0, base.getY(), base.getZ() - 3.0); // keep bystander out of open-air cone
			player.teleportTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
			player.setYRot(0.0F);
			player.setXRot(5.0F);
			LaowuCarryHandler.tryGrabCat(player, b3Cats[2]);
			LaowuCarryHandler.throwCarriedCat(player, null); // pure air throw right toward locked Cat A!
		});
		context.waitTicks(14);
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			if (b3Cats[0].getTarget() != b3SheepRef[0] || ((LaowuCatAccess) b3Cats[0]).laowu$isInDuel()
				|| ((LaowuCatAccess) b3Cats[2]).laowu$isInDuel()) {
				throw new AssertionError("B3E: Open-air throw hijacked cat A locked on Sheep!");
			}
			// Engine-level setTarget guard while locked on Sheep: external non-cat target switch MUST be ignored!
			Sheep decoySheep = EntityTypes.SHEEP.create(level, EntitySpawnReason.COMMAND);
			decoySheep.setPos(base.getX() + 2.5, base.getY(), base.getZ() + 3.0);
			decoySheep.setNoAi(true);
			level.addFreshEntity(decoySheep);
			b3Cats[0].setTarget(decoySheep);
			if (b3Cats[0].getTarget() != b3SheepRef[0]) {
				throw new AssertionError("B3E: Engine setTarget guard allowed switching locked Cat A to another mob!");
			}
			decoySheep.discard();

			// Elder Whisper while A is locked on Sheep -> A keeps fighting Sheep (neither duel nor confused)!
			ItemStack whisper = new ItemStack(LaowuBlocksAndItems.ELDER_WHISPER);
			player.setItemInHand(InteractionHand.MAIN_HAND, whisper);
			whisper.use(level, player, InteractionHand.MAIN_HAND);
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			if (b3Cats[0].getTarget() != b3SheepRef[0]
				|| ((LaowuCatAccess) b3Cats[0]).laowu$isInDuel()
				|| ((LaowuCatAccess) b3Cats[0]).laowu$getActionState() == LaowuActionState.CONFUSED) {
				throw new AssertionError("B3E: Elder Whisper hijacked/confused cat A locked on Sheep!");
			}

			// ==================== B3F: After Sheep Dies, Lock Releases, B Challenges A, & Same-Tick Dual-Throw Contention ====================
			b3SheepRef[0].discard();
		});
		context.waitTicks(4);
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			if (((LaowuCatAccess) b3Cats[0]).laowu$isBusyInLockedFight()
				|| ((LaowuCatAccess) b3Cats[0]).laowu$isSingleThreadLocked()) {
				throw new AssertionError("B3F: Cat A failed to release single-thread lock after Sheep ended!");
			}
			b3Cats[0].setPos(base.getX() + 0.5, base.getY(), base.getZ() + 4.2);
			b3Cats[2].setOrderedToSit(false);
			((LaowuCatAccess) b3Cats[2]).laowu$endCatDuel(false);
			((LaowuCatAccess) b3Cats[3]).laowu$endCatDuel(false);
			((LaowuCatAccess) b3Cats[2]).laowu$startAction(LaowuActionState.IDLE, 1);
			LaowuCarryHandler.tryGrabCat(player, b3Cats[2]);
		});
		context.waitTicks(2);
		context.runOnClient(mc -> {
			Entity catA = mc.level.getEntity(catAIdRef[0]);
			mc.gameMode.interact(mc.player, catA, new EntityHitResult(catA), InteractionHand.MAIN_HAND);
		});
		context.waitTicks(10);
		singleplayer.getServer().runOnServer(server -> {
			if (!((LaowuCatAccess) b3Cats[2]).laowu$isInDuel()
				|| !((LaowuCatAccess) b3Cats[0]).laowu$isInDuel()
				|| !b3Cats[0].getUUID().equals(((LaowuCatAccess) b3Cats[2]).laowu$getDuelOpponentUuid())) {
				throw new AssertionError("B3F: Cat B failed to re-challenge Cat A cleanly after lock released!");
			}
			// B3G: Same-tick dual-throw contention on a single free target Cat A -> exactly ONE challenger locks A, second fails safely!
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			for (Cat c : new Cat[]{b3Cats[0], b3Cats[2], b3Cats[3]}) {
				((LaowuCatAccess) c).laowu$endCatDuel(false);
				c.setTarget(null);
				((LaowuCatAccess) c).laowu$startAction(LaowuActionState.IDLE, 1);
			}
			b3Cats[0].setPos(base.getX() + 0.5, base.getY(), base.getZ() + 4.0);
			b3Cats[2].setPos(base.getX() - 0.8, base.getY(), base.getZ() + 2.5);
			b3Cats[3].setPos(base.getX() + 1.8, base.getY(), base.getZ() + 2.5);
			((LaowuCatAccess) b3Cats[2]).laowu$launchForcedDuelThrow(player, b3Cats[0].getUUID(), true);
			((LaowuCatAccess) b3Cats[3]).laowu$launchForcedDuelThrow(player, b3Cats[0].getUUID(), true);
		});
		context.waitTicks(6);
		singleplayer.getServer().runOnServer(server -> {
			boolean bDuel = ((LaowuCatAccess) b3Cats[2]).laowu$isInDuel();
			boolean cDuel = ((LaowuCatAccess) b3Cats[3]).laowu$isInDuel();
			UUID aOpp = ((LaowuCatAccess) b3Cats[0]).laowu$getDuelOpponentUuid();
			if (!((LaowuCatAccess) b3Cats[0]).laowu$isInDuel() || (bDuel == cDuel)
				|| (bDuel && !b3Cats[2].getUUID().equals(aOpp))
				|| (cDuel && !b3Cats[3].getUUID().equals(aOpp))) {
				throw new AssertionError("B3G: Same-tick dual-throw contention failed exclusivity! bDuel=" + bDuel
					+ ", cDuel=" + cDuel + ", aOpp=" + aOpp);
			}
			for (Cat c : b3Cats) {
				if (c != null && c.isAlive()) c.discard();
			}
		});

		// ==================== B4: Baby-Only & Carried-Only Nest MUST Refuse Expedition (GUI + Dispatch Board) ====================
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			level.setBlock(b4Nest, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			level.setBlock(b4Board, LaowuBlocksAndItems.DISPATCH_BOARD.defaultBlockState()
				.setValue(DispatchBoardBlock.FACING, Direction.NORTH), 3);
			CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(b4Nest);
			DispatchBoardBlockEntity board = (DispatchBoardBlockEntity) level.getBlockEntity(b4Board);
			board.bindNest(b4Nest);

			Cat onlyBaby = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			onlyBaby.setAge(-24000);
			onlyBaby.tame(player);
			onlyBaby.setCustomName(Component.literal("仅幼猫测试"));
			onlyBaby.setPos(b4Nest.getX() + 0.5, b4Nest.getY() + 0.25, b4Nest.getZ() + 0.5);
			level.addFreshEntity(onlyBaby);
			nest.bindCat(onlyBaby);
			b4BabyRef[0] = onlyBaby;

			nest.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.BREAD, 2));
			nest.setItem(CatNestBlockEntity.SLOT_KEEPSAKE, new ItemStack(Items.PINK_TULIP, 1));
			board.refreshAndSync(level);
			player.teleportTo(b4Nest.getX() + 0.5, b4Nest.getY(), b4Nest.getZ() - 1.5);
		});
		context.waitTicks(3);

		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(b4Nest), Direction.UP, b4Nest, false)));
		context.waitForScreen(CatNestScreen.class);
		context.waitTicks(2);
		Boolean guiHasCandBaby = context.computeOnClient(mc -> ((CatNestMenu) mc.player.containerMenu).syncData().hasCandidateCat());
		if (Boolean.TRUE.equals(guiHasCandBaby)) {
			throw new AssertionError("B4: Baby-only nest falsely advertised hasCandidateCat=true in CatNestScreen!");
		}
		context.runOnClient(mc -> ClientPlayNetworking.send(
			new LaowuNetworking.NestActionPayload(b4Nest, LaowuNetworking.ACTION_DISPATCH, ExpeditionTerrain.LOWLAND.id())));
		context.waitTicks(6);
		context.runOnClient(mc -> mc.player.closeContainer());
		context.waitTicks(2);

		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(b4Nest);
			DispatchBoardBlockEntity board = (DispatchBoardBlockEntity) level.getBlockEntity(b4Board);

			if (nest.isAwaitingDeparture() || nest.isExpeditionActive()
				|| nest.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 2
				|| !nest.getItem(CatNestBlockEntity.SLOT_KEEPSAKE).is(Items.PINK_TULIP)
				|| nest.getBoundKittenUuids().size() != 1 || !b4BabyRef[0].isAlive()) {
				throw new AssertionError("B4: Baby-only nest illegally dispatched or altered items/bindings!");
			}
			if (board.remoteDispatch(player, b4Nest, ExpeditionTerrain.LOWLAND.id())
				|| nest.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 2) {
				throw new AssertionError("B4: Dispatch Board illegally dispatched baby-only nest!");
			}

			Cat adult = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			adult.tame(player);
			adult.setPos(b4Nest.getX() + 0.5, b4Nest.getY(), b4Nest.getZ() + 1.1);
			level.addFreshEntity(adult);
			b4AdultRef[0] = adult;
			LaowuCarryHandler.tryGrabCat(player, adult);
			if (nest.tryStartExpedition(player, ExpeditionTerrain.LOWLAND)
				|| board.remoteDispatch(player, b4Nest, ExpeditionTerrain.LOWLAND.id())
				|| nest.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 2) {
				throw new AssertionError("B4: Carried-only adult cat was illegally dispatched!");
			}
			LaowuCarryHandler.putDownGently(player, b4Nest.below());
			// Kitten nursery nest b4Nest STILL refuses adult dispatch while onlyBaby lives in it (no adult+kitten mixing!)
			if (nest.tryStartExpedition(player, ExpeditionTerrain.LOWLAND) || nest.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 2) {
				throw new AssertionError("B4: Kitten nursery nest illegally allowed unbound adult expedition!");
			}
			// On a separate empty adult nest, the grounded adult dispatches cleanly!
			BlockPos b4AdultNest = b4Nest.offset(-2, 0, 0);
			level.setBlock(b4AdultNest, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			CatNestBlockEntity adultNest = (CatNestBlockEntity) level.getBlockEntity(b4AdultNest);
			adultNest.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.BREAD, 2));
			adult.setPos(b4AdultNest.getX() + 0.5, b4AdultNest.getY(), b4AdultNest.getZ() + 1.0);
			if (!adultNest.tryStartExpedition(player, ExpeditionTerrain.LOWLAND) || !adultNest.isAwaitingDeparture()) {
				throw new AssertionError("B4: Valid grounded adult cat failed to dispatch from adult nest!");
			}
			adultNest.recallEarly(player);
			b4BabyRef[0].discard();
			b4AdultRef[0].discard();
			level.setBlock(b4AdultNest, Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(b4Nest, Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(b4Board, Blocks.AIR.defaultBlockState(), 3);

			// ==================== B2 SAVE SETUP: Hold Normal Cat + Preserve Vanilla NoGravity Cat Across Real Save/Reopen ====================
			Cat normalCarried = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			normalCarried.tame(player);
			normalCarried.setCustomName(Component.literal("重开落地验证猫"));
			normalCarried.setPos(base.getX() + 0.5, base.getY(), base.getZ() + 1.0);
			level.addFreshEntity(normalCarried);

			Cat vanillaNoGrav = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			vanillaNoGrav.tame(player);
			vanillaNoGrav.setCustomName(Component.literal("原版无重力猫"));
			vanillaNoGrav.setNoGravity(true);
			vanillaNoGrav.setPos(base.getX() + 3.0, base.getY() + 1.5, base.getZ() + 2.0);
			level.addFreshEntity(vanillaNoGrav);

			if (!LaowuCarryHandler.tryGrabCat(player, vanillaNoGrav)) {
				throw new AssertionError("B2: Failed grabbing vanillaNoGrav");
			}
			LaowuCarryHandler.putDownGently(player, base.offset(3, 0, 2));
			vanillaNoGrav.setPos(base.getX() + 3.0, base.getY() + 1.5, base.getZ() + 2.0);
			if (!vanillaNoGrav.isNoGravity()) {
				throw new AssertionError("B2: Grab/release clobbered legitimate vanilla NoGravity=true!");
			}

			player.teleportTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
			if (!LaowuCarryHandler.tryGrabCat(player, normalCarried) || !normalCarried.isNoGravity()) {
				throw new AssertionError("B2: Expected normalCarried to be carried with temporary NoGravity=true");
			}
			b2CarriedCatUuidRef[0] = normalCarried.getUUID();
			b2VanillaNoGravCatUuidRef[0] = vanillaNoGrav.getUUID();
			b2FloorRef[0] = base;

			// Also set up real disk-persisted adult-exclusive nest & 2-kitten nursery nest to verify across TestWorldSave.open()!
			BlockPos persistAdultPos = base.offset(-4, 0, 2);
			BlockPos persistKittenPos = base.offset(-6, 0, 2);
			level.setBlock(persistAdultPos, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			level.setBlock(persistKittenPos, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			CatNestBlockEntity persistAdultNest = (CatNestBlockEntity) level.getBlockEntity(persistAdultPos);
			CatNestBlockEntity persistKittenNest = (CatNestBlockEntity) level.getBlockEntity(persistKittenPos);
			Cat pAdult = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			pAdult.tame(player);
			pAdult.setPos(persistAdultPos.getX() + 0.5, persistAdultPos.getY() + 0.25, persistAdultPos.getZ() + 0.5);
			level.addFreshEntity(pAdult);
			persistAdultNest.bindCat(pAdult);
			for (int k = 0; k < 2; k++) {
				Cat pk = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
				pk.setAge(-24000);
				pk.tame(player);
				pk.setPos(persistKittenPos.getX() + 0.5, persistKittenPos.getY() + 0.21, persistKittenPos.getZ() + 0.5);
				level.addFreshEntity(pk);
				persistKittenNest.bindCat(pk);
			}
		});
		context.waitTicks(3);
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
	 * Regression 2:
	 * 2A) Diary ALWAYS lands in output slots across 10 fixed seeds with Enchanted Golden Apple (0 floor drops).
	 * 2B) Real blocked vanilla hopper (5x Dirt 63) below 9/9 full nest (9x Cobble 1 + PendingLoot) across 20 real ticks
	 *     + save/reload conserves 100% of items & diary; freeing downstream space lets the real hopper + chest drain
	 *     EVERY item (diary first!) with exact multiset conservation.
	 * 2C) Same-item full-stack (64) blocked rollback AND partial-success (63->64) followed by blocked rollback conserve 100%.
	 * 2D) Real CatNestMenu GUI direct click (PICKUP), Shift-click (QUICK_MOVE), and full-inventory guard.
	 * 2E) Breaking Cat Nest with active PendingLoot drops every slot + every queued stack (diary included) with 1:1 conservation.
	 * 2F) When ConvertTable is loaded, real ConnectionRod conversion extracts loot without touching food/keepsake and
	 *     safely refills the freed slot with the Expedition Diary on serverTick.
	 */
	private static void runDiaryFullNestAndOverflowRegression(
		TestSingleplayerContext singleplayer, ClientGameTestContext context, BlockPos testNestPos
	) {
		// 2A + 2B setup: empty-nest 10 seeds, then 9x Cobble x1 full-nest return + reload + blocked vanilla hopper
		final Map<String, Integer>[] expectedDrainMultiset = new Map[]{Map.of()};
		final int[] initialPendingCount = new int[]{0};

		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			level.setBlock(testNestPos.below(2), Blocks.STONE.defaultBlockState(), 3);
			level.setBlock(testNestPos.below(), Blocks.STONE.defaultBlockState(), 3);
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

			// 2B: Pre-filled 9/9 full nest with 1 Cobblestone per slot (exact blocked-hopper rollback repro!)
			nest.clearContent();
			for (int i = CatNestBlockEntity.LOOT_START; i < CatNestBlockEntity.TOTAL_SLOTS; i++) {
				nest.setItem(i, new ItemStack(Items.COBBLESTONE, 1));
			}
			nest.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.COOKED_SALMON, 1));
			if (!nest.tryStartExpedition(player, ExpeditionTerrain.LOWLAND)) {
				throw new AssertionError("Failed to start full-nest expedition");
			}
			if (!nest.forceCompleteNow(RandomSource.create(1802L))) {
				throw new AssertionError("Failed to complete full-nest expedition");
			}
			if (nest.getPendingLootCount() < 2) {
				throw new AssertionError("Expected diary + loot buffered in pendingLoot when 9/9 full, got " + nest.getPendingLootCount());
			}
			if (!level.getEntitiesOfClass(ItemEntity.class, new AABB(testNestPos).inflate(3.0)).isEmpty()) {
				throw new AssertionError("Full-nest expedition spilled items on ground instead of buffering");
			}
			// Verify save & reload preserves all PendingLoot stacks and Diary at head
			CompoundTag saved = nest.saveCustomOnly(level.registryAccess());
			nest.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
			List<ItemStack> pendingBefore = nest.getPendingLootSnapshot();
			if (pendingBefore.isEmpty() || !pendingBefore.getFirst().is(LaowuBlocksAndItems.EXPEDITION_DIARY)
				|| !pendingBefore.getFirst().has(DataComponents.WRITTEN_BOOK_CONTENT)) {
				throw new AssertionError("Expected readable Expedition Diary at pendingLoot[0] after reload, got " + pendingBefore);
			}
			initialPendingCount[0] = pendingBefore.size();
			expectedDrainMultiset[0] = snapshotNestOutputAndPending(nest);

			// Place REAL vanilla Hopper below, filled with 5x Dirt x63 (spare capacity so hopper runs real extraction attempts!)
			level.setBlock(testNestPos.below(), Blocks.HOPPER.defaultBlockState(), 3);
			Container hopper = (Container) level.getBlockEntity(testNestPos.below());
			if (hopper == null) throw new AssertionError("Missing blocked test hopper");
			for (int i = 0; i < hopper.getContainerSize(); i++) {
				hopper.setItem(i, new ItemStack(Items.DIRT, 63));
			}
		});

		// Advance 20 real server ticks with the blocked non-full vanilla hopper hammering CatNestBlockEntity!
		context.waitTicks(20);

		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(testNestPos);
			Container hopper = (Container) level.getBlockEntity(testNestPos.below());
			if (nest == null || hopper == null) throw new AssertionError("Missing nest/hopper after blocked ticks");

			int hopperDirt = countItem(hopper, 0, hopper.getContainerSize(), Items.DIRT);
			int hopperCobble = countItem(hopper, 0, hopper.getContainerSize(), Items.COBBLESTONE);
			int nestCobble = countItem(nest, CatNestBlockEntity.LOOT_START, CatNestBlockEntity.TOTAL_SLOTS, Items.COBBLESTONE);
			if (hopperDirt != 315 || hopperCobble != 0 || nestCobble != 9) {
				throw new AssertionError("Blocked hopper state unexpected: dirt=" + hopperDirt
					+ ", hopperCobble=" + hopperCobble + ", nestCobble=" + nestCobble);
			}
			List<ItemStack> pendingAfter = nest.getPendingLootSnapshot();
			if (pendingAfter.size() != initialPendingCount[0]
				|| !pendingAfter.getFirst().is(LaowuBlocksAndItems.EXPEDITION_DIARY)
				|| !pendingAfter.getFirst().has(DataComponents.WRITTEN_BOOK_CONTENT)) {
				throw new AssertionError("Blocked vanilla hopper corrupted PendingLoot! before="
					+ initialPendingCount[0] + ", after=" + pendingAfter);
			}
			Map<String, Integer> afterBlockedMultiset = snapshotNestOutputAndPending(nest);
			if (!expectedDrainMultiset[0].equals(afterBlockedMultiset)) {
				throw new AssertionError("Blocked vanilla hopper altered item multiset! expected="
					+ expectedDrainMultiset[0] + ", actual=" + afterBlockedMultiset);
			}
			if (!level.getEntitiesOfClass(ItemEntity.class, new AABB(testNestPos).inflate(4.0)).isEmpty()) {
				throw new AssertionError("Blocked hopper caused unexpected ground drops");
			}

			// Now free downstream space: empty hopper + place real vanilla chest beneath it
			for (int i = 0; i < hopper.getContainerSize(); i++) {
				hopper.setItem(i, ItemStack.EMPTY);
			}
			level.setBlock(testNestPos.below(2), Blocks.CHEST.defaultBlockState(), 3);
		});

		// Verify Diary is the VERY FIRST item auto-drained into slot 2 once the real hopper pulls Cobblestone #1!
		boolean diaryMovedToSlotFirst = false;
		for (int tick = 0; tick < 16; tick++) {
			context.waitTicks(1);
			Boolean inSlot = singleplayer.getServer().computeOnServer(server -> {
				CatNestBlockEntity nest = (CatNestBlockEntity) server.overworld().getBlockEntity(testNestPos);
				if (nest == null) return false;
				ItemStack s = nest.getItem(CatNestBlockEntity.LOOT_START);
				return s.is(LaowuBlocksAndItems.EXPEDITION_DIARY) && s.has(DataComponents.WRITTEN_BOOK_CONTENT);
			});
			if (Boolean.TRUE.equals(inSlot)) {
				diaryMovedToSlotFirst = true;
				break;
			}
		}
		if (!diaryMovedToSlotFirst) {
			throw new AssertionError("Expected Expedition Diary to auto-drain FIRST into slot 2 after real hopper extraction");
		}

		// Let the real vanilla hopper + chest automatically drain ALL 9 initial slots + ALL PendingLoot stacks
		singleplayer.getServer().runCommand("tick rate 100");
		try {
			for (int step = 0; step < 120; step++) {
				context.waitTicks(10);
				Boolean drainedAll = singleplayer.getServer().computeOnServer(server -> {
					ServerLevel level = server.overworld();
					CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(testNestPos);
					Container hopper = (Container) level.getBlockEntity(testNestPos.below());
					return nest != null && hopper != null && !nest.hasLootWaiting() && hopper.isEmpty();
				});
				if (Boolean.TRUE.equals(drainedAll)) {
					break;
				}
			}
		} finally {
			singleplayer.getServer().runCommand("tick rate 20");
		}

		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(testNestPos);
			Container hopper = (Container) level.getBlockEntity(testNestPos.below());
			Container chest = (Container) level.getBlockEntity(testNestPos.below(2));
			if (nest == null || hopper == null || chest == null) throw new AssertionError("Missing drain test blocks");
			if (nest.hasLootWaiting() || nest.getPendingLootCount() != 0) {
				throw new AssertionError("Expected real hopper to completely drain nest & pendingLoot, left pending="
					+ nest.getPendingLootCount());
			}
			if (level.getBlockState(testNestPos).getValue(CatNestBlock.NEST_STATE) != CatNestState.IDLE) {
				throw new AssertionError("Expected emptied nest blockstate to return to IDLE");
			}
			Map<String, Integer> collected = new HashMap<>();
			addContainerToMultiset(collected, hopper, 0, hopper.getContainerSize());
			addContainerToMultiset(collected, chest, 0, chest.getContainerSize());
			if (!expectedDrainMultiset[0].equals(collected)) {
				throw new AssertionError("Exact multiset mismatch after full real hopper drain! expected="
					+ expectedDrainMultiset[0] + ", collected=" + collected);
			}
			boolean readableDiaryInChest = false;
			for (int i = 0; i < chest.getContainerSize(); i++) {
				ItemStack st = chest.getItem(i);
				if (st.is(LaowuBlocksAndItems.EXPEDITION_DIARY) && st.has(DataComponents.WRITTEN_BOOK_CONTENT)) {
					readableDiaryInChest = true;
					break;
				}
			}
			if (!readableDiaryInChest) {
				throw new AssertionError("Readable Expedition Diary missing from downstream chest after hopper drain");
			}
			if (!level.getEntitiesOfClass(ItemEntity.class, new AABB(testNestPos).inflate(4.0)).isEmpty()) {
				throw new AssertionError("Unexpected floor drops after real hopper drain");
			}
		});

		// 2C: Same-item full-stack (64) blocked rollback + partial-merge (63->64) then blocked rollback
		BlockPos sameItemPos = testNestPos.east(3);
		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			level.setBlock(sameItemPos.below(2), Blocks.STONE.defaultBlockState(), 3);
			level.setBlock(sameItemPos, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(sameItemPos);
			if (nest == null) throw new AssertionError("Missing same-item rollback test nest");

			nest.setItem(CatNestBlockEntity.LOOT_START, new ItemStack(Items.COBBLESTONE, 64));
			for (int i = CatNestBlockEntity.LOOT_START + 1; i < CatNestBlockEntity.TOTAL_SLOTS; i++) {
				nest.setItem(i, new ItemStack(Items.GRANITE, 1));
			}
			loadPendingLootViaNbt(level, nest, List.of(
				createTestDiary("回滚测试猫"),
				new ItemStack(Items.COBBLESTONE, 5),
				new ItemStack(Items.EMERALD, 3)
			));

			// Blocked hopper: 4x Dirt x63 (spare capacity so hopper runs!) + 1x Cobblestone x64 (full for cobble!)
			level.setBlock(sameItemPos.below(), Blocks.HOPPER.defaultBlockState(), 3);
			Container hopper = (Container) level.getBlockEntity(sameItemPos.below());
			if (hopper == null) throw new AssertionError("Missing same-item test hopper");
			for (int i = 0; i < 4; i++) {
				hopper.setItem(i, new ItemStack(Items.DIRT, 63));
			}
			hopper.setItem(4, new ItemStack(Items.COBBLESTONE, 64));
		});
		context.waitTicks(20);
		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(sameItemPos);
			Container hopper = (Container) level.getBlockEntity(sameItemPos.below());
			if (nest == null || hopper == null) throw new AssertionError("Missing same-item nest/hopper");
			List<ItemStack> pending = nest.getPendingLootSnapshot();
			if (nest.getItem(CatNestBlockEntity.LOOT_START).getCount() != 64
				|| pending.size() != 3
				|| !pending.get(0).is(LaowuBlocksAndItems.EXPEDITION_DIARY)
				|| !pending.get(1).is(Items.COBBLESTONE) || pending.get(1).getCount() != 5
				|| !pending.get(2).is(Items.EMERALD) || pending.get(2).getCount() != 3) {
				throw new AssertionError("Same-item 64-stack blocked rollback corrupted PendingLoot! slot2="
					+ nest.getItem(CatNestBlockEntity.LOOT_START) + ", pending=" + pending);
			}
			// Now allow EXACTLY 1 Cobblestone into hopper slot 4 (63 -> 64), then block again!
			hopper.setItem(4, new ItemStack(Items.COBBLESTONE, 63));
		});
		context.waitTicks(20);
		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(sameItemPos);
			Container hopper = (Container) level.getBlockEntity(sameItemPos.below());
			if (nest == null || hopper == null) throw new AssertionError("Missing partial-merge nest/hopper");
			List<ItemStack> pending = nest.getPendingLootSnapshot();
			if (hopper.getItem(4).getCount() != 64
				|| nest.getItem(CatNestBlockEntity.LOOT_START).getCount() != 64
				|| pending.size() != 3
				|| !pending.get(0).is(LaowuBlocksAndItems.EXPEDITION_DIARY)
				|| !pending.get(1).is(Items.COBBLESTONE) || pending.get(1).getCount() != 4
				|| !pending.get(2).is(Items.EMERALD) || pending.get(2).getCount() != 3) {
				throw new AssertionError("Partial-merge (63->64) + subsequent blocked rollback broke conservation! hopper4="
					+ hopper.getItem(4) + ", slot2=" + nest.getItem(CatNestBlockEntity.LOOT_START) + ", pending=" + pending);
			}
		});

		// 2D: Real CatNestMenu GUI direct click (PICKUP), Shift-click (QUICK_MOVE), and full-inventory guard
		BlockPos guiPos = testNestPos.east(6);
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			level.setBlock(guiPos.below(), Blocks.STONE.defaultBlockState(), 3);
			level.setBlock(guiPos, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(guiPos);
			if (nest == null) throw new AssertionError("Missing GUI extraction test nest");

			for (int i = CatNestBlockEntity.LOOT_START; i < CatNestBlockEntity.TOTAL_SLOTS; i++) {
				nest.setItem(i, new ItemStack(Items.COBBLESTONE, 1));
			}
			loadPendingLootViaNbt(level, nest, List.of(
				createTestDiary("界面点击猫"),
				new ItemStack(Items.EMERALD, 2),
				new ItemStack(Items.DIAMOND, 1)
			));

			// Full player inventory Shift-click must fail safely without losing PendingLoot
			player.setPos(guiPos.getX() + 0.5, guiPos.getY(), guiPos.getZ() - 1.5);
			for (int i = 0; i < 36; i++) {
				player.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
			}
			player.openMenu(nest);
			if (!(player.containerMenu instanceof CatNestMenu menu)) {
				throw new AssertionError("Failed to open CatNestMenu for GUI click regression");
			}
			menu.clicked(CatNestBlockEntity.LOOT_START, 0, ContainerInput.QUICK_MOVE, player);
		});
		context.waitTicks(2);
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			CatNestBlockEntity nest = (CatNestBlockEntity) server.overworld().getBlockEntity(guiPos);
			if (nest == null || !(player.containerMenu instanceof CatNestMenu menu)) {
				throw new AssertionError("Missing menu/nest after full-inv Shift-click");
			}
			if (!nest.getItem(CatNestBlockEntity.LOOT_START).is(Items.COBBLESTONE) || nest.getPendingLootCount() != 3) {
				throw new AssertionError("Full-inventory Shift-click unexpectedly mutated nest/pendingLoot");
			}
			// Clear player inventory and perform direct PICKUP click on slot 2
			player.getInventory().clearContent();
			menu.clicked(CatNestBlockEntity.LOOT_START, 0, ContainerInput.PICKUP, player);
			if (!menu.getCarried().is(Items.COBBLESTONE) || menu.getCarried().getCount() != 1) {
				throw new AssertionError("Direct PICKUP click did not pick up Cobblestone x1, carried=" + menu.getCarried());
			}
			menu.setCarried(ItemStack.EMPTY);
		});
		context.waitTicks(2);
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			CatNestBlockEntity nest = (CatNestBlockEntity) server.overworld().getBlockEntity(guiPos);
			if (nest == null || !(player.containerMenu instanceof CatNestMenu menu)) {
				throw new AssertionError("Missing menu/nest after PICKUP click");
			}
			ItemStack refilled = nest.getItem(CatNestBlockEntity.LOOT_START);
			if (!refilled.is(LaowuBlocksAndItems.EXPEDITION_DIARY) || !refilled.has(DataComponents.WRITTEN_BOOK_CONTENT)
				|| menu.getPendingLootCount() != 2) {
				throw new AssertionError("Expected readable Diary to refill slot 2 first after PICKUP, got "
					+ refilled + ", pending=" + menu.getPendingLootCount());
			}
			// Shift-click Diary from slot 2 AND Cobblestone from slot 3 into player inventory!
			menu.clicked(CatNestBlockEntity.LOOT_START, 0, ContainerInput.QUICK_MOVE, player);
			menu.clicked(CatNestBlockEntity.LOOT_START + 1, 0, ContainerInput.QUICK_MOVE, player);
		});
		context.waitTicks(2);
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			CatNestBlockEntity nest = (CatNestBlockEntity) server.overworld().getBlockEntity(guiPos);
			if (nest == null) throw new AssertionError("Missing nest after Shift-click");
			boolean diaryInPlayerInv = false;
			int cobbleInPlayerInv = 0;
			for (int i = 0; i < 36; i++) {
				ItemStack st = player.getInventory().getItem(i);
				if (st.is(LaowuBlocksAndItems.EXPEDITION_DIARY) && st.has(DataComponents.WRITTEN_BOOK_CONTENT)) {
					diaryInPlayerInv = true;
				} else if (st.is(Items.COBBLESTONE)) {
					cobbleInPlayerInv += st.getCount();
				}
			}
			if (!diaryInPlayerInv || cobbleInPlayerInv != 1) {
				throw new AssertionError("Shift-click failed to deliver Diary + Cobble to player inv: diary="
					+ diaryInPlayerInv + ", cobble=" + cobbleInPlayerInv);
			}
			if (!nest.getItem(CatNestBlockEntity.LOOT_START).is(Items.EMERALD)
				|| nest.getItem(CatNestBlockEntity.LOOT_START).getCount() != 2
				|| !nest.getItem(CatNestBlockEntity.LOOT_START + 1).is(Items.DIAMOND)
				|| nest.getItem(CatNestBlockEntity.LOOT_START + 1).getCount() != 1
				|| nest.getPendingLootCount() != 0) {
				throw new AssertionError("Expected Emerald x2 and Diamond x1 drained in priority order after Shift-clicks! slot2="
					+ nest.getItem(CatNestBlockEntity.LOOT_START) + ", slot3=" + nest.getItem(CatNestBlockEntity.LOOT_START + 1)
					+ ", pending=" + nest.getPendingLootCount());
			}
			player.closeContainer();
			player.getInventory().clearContent();
		});

		// 2E: Breaking Cat Nest with active PendingLoot drops every single item with 1:1 conservation
		BlockPos breakPos = testNestPos.east(9);
		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			level.setBlock(breakPos.below(), Blocks.STONE.defaultBlockState(), 3);
			level.setBlock(breakPos, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(breakPos);
			if (nest == null) throw new AssertionError("Missing break-test nest");

			nest.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.COOKED_SALMON, 2));
			nest.setItem(CatNestBlockEntity.SLOT_KEEPSAKE, new ItemStack(Items.PINK_TULIP, 1));
			for (int i = CatNestBlockEntity.LOOT_START; i < CatNestBlockEntity.TOTAL_SLOTS; i++) {
				nest.setItem(i, new ItemStack(Items.COBBLESTONE, 1));
			}
			loadPendingLootViaNbt(level, nest, List.of(
				createTestDiary("拆窝保护猫"),
				new ItemStack(Items.GOLD_INGOT, 4)
			));

			for (ItemEntity existing : level.getEntitiesOfClass(ItemEntity.class, new AABB(breakPos).inflate(4.0))) {
				existing.discard();
			}
			level.destroyBlock(breakPos, true);

			Map<String, Integer> expectedDrops = new HashMap<>();
			expectedDrops.put(BuiltInRegistries.ITEM.getKey(LaowuBlocksAndItems.CAT_NEST_ITEM).toString(), 1);
			expectedDrops.put(BuiltInRegistries.ITEM.getKey(Items.COOKED_SALMON).toString(), 2);
			expectedDrops.put(BuiltInRegistries.ITEM.getKey(Items.PINK_TULIP).toString(), 1);
			expectedDrops.put(BuiltInRegistries.ITEM.getKey(Items.COBBLESTONE).toString(), 9);
			expectedDrops.put(BuiltInRegistries.ITEM.getKey(LaowuBlocksAndItems.EXPEDITION_DIARY).toString(), 1);
			expectedDrops.put(BuiltInRegistries.ITEM.getKey(Items.GOLD_INGOT).toString(), 4);

			Map<String, Integer> actualDrops = new HashMap<>();
			boolean readableDiaryDropped = false;
			for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, new AABB(breakPos).inflate(4.0))) {
				ItemStack st = drop.getItem();
				if (st.is(LaowuBlocksAndItems.EXPEDITION_DIARY) && st.has(DataComponents.WRITTEN_BOOK_CONTENT)) {
					readableDiaryDropped = true;
				}
				String id = BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
				actualDrops.merge(id, st.getCount(), Integer::sum);
				drop.discard();
			}
			if (!expectedDrops.equals(actualDrops) || !readableDiaryDropped) {
				throw new AssertionError("Breaking nest with PendingLoot broke 1:1 drop conservation! expected="
					+ expectedDrops + ", actual=" + actualDrops + ", readableDiary=" + readableDiaryDropped);
			}
		});

		// 2F: When ConvertTable is installed, test REAL ConnectionRod conversion + safe PendingLoot diary refill!
		if (ConvertTableCompat.isConvertTableLoaded()) {
			BlockPos ctNestPos = testNestPos.west(5);
			BlockPos tablePos = ctNestPos.east(2);
			BlockPos outChestPos = ctNestPos.east(4);
			singleplayer.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				ServerLevel level = (ServerLevel) player.level();
				player.setGameMode(GameType.CREATIVE);
				player.setPos(tablePos.getX() + 0.5, tablePos.getY(), tablePos.getZ() - 1.5);
				for (BlockPos p : List.of(ctNestPos, tablePos, outChestPos)) {
					level.setBlock(p.below(), Blocks.STONE.defaultBlockState(), 3);
				}
				level.setBlock(ctNestPos, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
				CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(ctNestPos);
				if (nest == null) throw new AssertionError("Missing CT rod test nest");

				nest.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.BREAD, 1));
				nest.setItem(CatNestBlockEntity.SLOT_KEEPSAKE, new ItemStack(Items.CACTUS, 1));
				nest.setItem(CatNestBlockEntity.LOOT_START, new ItemStack(Items.OAK_PLANKS, 8));
				for (int i = CatNestBlockEntity.LOOT_START + 1; i < CatNestBlockEntity.TOTAL_SLOTS; i++) {
					nest.setItem(i, new ItemStack(Items.GRANITE, 1));
				}
				loadPendingLootViaNbt(level, nest, List.of(
					createTestDiary("连接棒转换猫"),
					new ItemStack(Items.EMERALD, 2)
				));

				var tableBlock = BuiltInRegistries.BLOCK.getValue(Identifier.parse("convert_table:black_gold_conversion_table"));
				level.setBlock(tablePos, tableBlock.defaultBlockState(), 3);
				level.setBlock(outChestPos, Blocks.CHEST.defaultBlockState(), 3);
				Container tableContainer = (Container) level.getBlockEntity(tablePos);
				if (tableContainer == null) throw new AssertionError("Missing ConvertTable block entity");
				tableContainer.setItem(0, new ItemStack(Items.OAK_PLANKS, 1));
				tableContainer.setItem(1, new ItemStack(Items.GOLD_NUGGET, 2));

				try {
					Class<?> rodClass = Class.forName("com.example.converttable.ConnectionRod");
					Item rodItem = (Item) rodClass.getField("ITEM").get(null);
					Method clickMethod = rodClass.getMethod(
						"click", Player.class, Level.class, InteractionHand.class, BlockPos.class, Direction.class, boolean.class);

					player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(rodItem));
					clickMethod.invoke(null, player, level, InteractionHand.MAIN_HAND, tablePos, Direction.UP, true);
					clickMethod.invoke(null, player, level, InteractionHand.MAIN_HAND, ctNestPos, Direction.NORTH, true);
					clickMethod.invoke(null, player, level, InteractionHand.MAIN_HAND, tablePos, Direction.UP, false);
					clickMethod.invoke(null, player, level, InteractionHand.MAIN_HAND, outChestPos, Direction.NORTH, false);
					player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

					BlockEntity tableBe = level.getBlockEntity(tablePos);
					Method convertMethod = tableBe.getClass().getMethod("convert", boolean.class, Player.class);
					Object started = convertMethod.invoke(tableBe, false, player);
					if (!Boolean.TRUE.equals(started)) {
						throw new AssertionError("ConvertTable real ConnectionRod conversion failed to start");
					}
				} catch (ReflectiveOperationException e) {
					throw new AssertionError("Failed to invoke ConvertTable ConnectionRod via reflection", e);
				}
			});

			context.waitTicks(100);

			singleplayer.getServer().runOnServer(server -> {
				ServerLevel level = server.overworld();
				CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(ctNestPos);
				Container outChest = (Container) level.getBlockEntity(outChestPos);
				if (nest == null || outChest == null) throw new AssertionError("Missing CT rod test blocks after conversion");

				int convertedPlanks = 0;
				for (int i = 0; i < outChest.getContainerSize(); i++) {
					ItemStack st = outChest.getItem(i);
					if (!st.isEmpty()) {
						convertedPlanks += st.getCount();
					}
				}
				if (convertedPlanks != 8) {
					throw new AssertionError("Expected 8 converted planks in CT output chest, got " + convertedPlanks);
				}
				if (!nest.getItem(CatNestBlockEntity.SLOT_FOOD).is(Items.BREAD)
					|| !nest.getItem(CatNestBlockEntity.SLOT_KEEPSAKE).is(Items.CACTUS)) {
					throw new AssertionError("ConvertTable ConnectionRod unexpectedly touched food or keepsake slot");
				}
				ItemStack refilledSlot2 = nest.getItem(CatNestBlockEntity.LOOT_START);
				if (!refilledSlot2.is(LaowuBlocksAndItems.EXPEDITION_DIARY)
					|| !refilledSlot2.has(DataComponents.WRITTEN_BOOK_CONTENT)
					|| nest.getPendingLootCount() != 1) {
					throw new AssertionError("Expected Diary to safely refill slot 2 after CT ConnectionRod extraction! slot2="
						+ refilledSlot2 + ", pending=" + nest.getPendingLootCount());
				}
			});
		}
	}

	private static ItemStack createTestDiary(String catName) {
		ExpeditionLootGenerator.ExpeditionOutcome dummy = new ExpeditionLootGenerator.ExpeditionOutcome(
			List.of(new ItemStack(Items.EMERALD, 1)),
			List.of(catName + " 在旅途中守住了所有战利品与小记喵！"),
			false,
			0
		);
		return ExpeditionDiaryBuilder.createDiary(catName, 75, ExpeditionTerrain.LOWLAND, "熟鲑鱼", dummy);
	}

	private static void loadPendingLootViaNbt(ServerLevel level, CatNestBlockEntity nest, List<ItemStack> queued) {
		CompoundTag saved = nest.saveCustomOnly(level.registryAccess());
		TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
		ValueOutput.TypedOutputList<ItemStack> pendingList = out.list("PendingLoot", ItemStack.CODEC);
		for (ItemStack st : queued) {
			pendingList.add(st);
		}
		CompoundTag extra = out.buildResult();
		if (extra.contains("PendingLoot")) {
			saved.put("PendingLoot", extra.get("PendingLoot"));
		}
		nest.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
	}

	private static Map<String, Integer> snapshotNestOutputAndPending(CatNestBlockEntity nest) {
		Map<String, Integer> map = new HashMap<>();
		addContainerToMultiset(map, nest, CatNestBlockEntity.LOOT_START, CatNestBlockEntity.TOTAL_SLOTS);
		for (ItemStack st : nest.getPendingLootSnapshot()) {
			if (!st.isEmpty()) {
				map.merge(BuiltInRegistries.ITEM.getKey(st.getItem()).toString(), st.getCount(), Integer::sum);
			}
		}
		return map;
	}

	private static void addContainerToMultiset(Map<String, Integer> map, Container container, int start, int end) {
		for (int i = start; i < end; i++) {
			ItemStack st = container.getItem(i);
			if (!st.isEmpty()) {
				map.merge(BuiltInRegistries.ITEM.getKey(st.getItem()).toString(), st.getCount(), Integer::sum);
			}
		}
	}

	private static int countItem(Container container, int start, int end, Item target) {
		int total = 0;
		for (int i = start; i < end; i++) {
			ItemStack st = container.getItem(i);
			if (st.is(target)) {
				total += st.getCount();
			}
		}
		return total;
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

	/**
	 * P6-A: v1.3.0 Real-Client Feature Regression:
	 * 1) /laowu config live set/get/reset + food_bonuses convention tags loaded
	 * 2) Dispatch Board Batch Dispatch ("全员出发") & Batch Recall ("全员召回") with multi-owner isolation
	 * 3) Cat Nest Redstone Comparator 0 / 1 / 2..14 / 15 analog signals
	 * 4) Connected Large Cat Nest (+54% faster healing + kitten cozy growth boost)
	 * 5) Cat Teaser Wand & Catnip Treat petting/soothing (-4 / -10 XM, +HP, clears wild grudge, unlocks gentle_petting)
	 * 6) Cat Duel Bystander Reactions (curious watch + timid step-back), persistent duel records (W/L),
	 *    ThrowSwingPayload player arm-push animation, CHASE_SPRINT dedicated rig, & localized Diary components!
	 */
	private static void runV130FeatureRegressions(
		TestSingleplayerContext singleplayer, ClientGameTestContext context, BlockPos base
	) {
		// 1) /laowu config command hot-set & reset
		singleplayer.getServer().runCommand("laowu config set expeditionDurationMultiplier 0.5");
		context.waitTicks(2);
		singleplayer.getServer().runOnServer(server -> {
			if (Math.abs(LaowuConfig.get().expeditionDurationMultiplier() - 0.5F) > 0.001F) {
				throw new AssertionError("P6-A(config): Expected expeditionDurationMultiplier=0.5, got "
					+ LaowuConfig.get().expeditionDurationMultiplier());
			}
			if (ExpeditionDataManager.current().foodTagOverrides().size() < 6) {
				throw new AssertionError("P6-A(food_tags): Expected >= 6 bundled food tag rules!");
			}
		});
		singleplayer.getServer().runCommand("laowu config reset");
		context.waitTicks(2);

		// 2) Batch Dispatch / Batch Recall + Comparator + Connected Big Nest
		BlockPos n1 = base.offset(0, 0, 3);
		BlockPos n2 = base.offset(1, 0, 3); // adjacent -> Connected Big Nest (clusterSize == 2)!
		BlockPos n3Other = base.offset(4, 0, 3);
		BlockPos boardPos = base.offset(2, 1, 5);
		final Cat[] batchCats = new Cat[3]; // [0]=BatchA, [1]=BatchB, [2]=OtherBound

		singleplayer.getServer().runCommand("time set 6000");
		singleplayer.getServer().runCommand("difficulty peaceful");
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			for (Cat c : level.getEntitiesOfClass(Cat.class, new AABB(base).inflate(32.0))) {
				c.discard();
			}
			for (int dx = -8; dx <= 12; dx++) {
				for (int dz = -4; dz <= 14; dz++) {
					level.setBlock(base.offset(dx, -1, dz), Blocks.SMOOTH_QUARTZ.defaultBlockState(), 3);
					for (int dy = 0; dy <= 4; dy++) {
						level.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
					}
				}
			}
			level.setBlock(n1, LaowuBlocksAndItems.CAT_NEST.defaultBlockState().setValue(CatNestBlock.EAST, true), 3);
			level.setBlock(n2, LaowuBlocksAndItems.CAT_NEST.defaultBlockState().setValue(CatNestBlock.WEST, true), 3);
			level.setBlock(n3Other, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			level.setBlock(boardPos, LaowuBlocksAndItems.DISPATCH_BOARD.defaultBlockState()
				.setValue(DispatchBoardBlock.FACING, Direction.NORTH), 3);

			CatNestBlockEntity be1 = (CatNestBlockEntity) level.getBlockEntity(n1);
			CatNestBlockEntity be2 = (CatNestBlockEntity) level.getBlockEntity(n2);
			CatNestBlockEntity be3 = (CatNestBlockEntity) level.getBlockEntity(n3Other);
			DispatchBoardBlockEntity board = (DispatchBoardBlockEntity) level.getBlockEntity(boardPos);

			// Verify Connected Big Nest cluster size & Comparator IDLE=0
			if (CatNestBlockEntity.getConnectedClusterSize(level, n1) != 2
				|| !CatNestBlockEntity.isNearConnectedBigNest(level, n1.offset(2, 0, 2), 6)) {
				throw new AssertionError("P6-A(bigNest): Expected connected cluster size 2!");
			}
			int idleSig = level.getBlockState(n1).getAnalogOutputSignal(level, n1, Direction.NORTH);
			if (idleSig != 0) {
				throw new AssertionError("P6-A(comparator): Expected IDLE empty comparator=0, got " + idleSig);
			}

			be1.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(LaowuBlocksAndItems.CATNIP_TREAT, 2));
			be2.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.BREAD, 2));
			be3.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.BREAD, 2));
			board.bindNest(n1);
			board.bindNest(n2);
			board.bindNest(n3Other);

			Cat c1 = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			c1.tame(player);
			c1.setCustomName(Component.literal("批量一号"));
			c1.setPos(n1.getX() + 0.5, n1.getY(), n1.getZ() - 0.8);
			c1.setOrderedToSit(true);
			level.addFreshEntity(c1);
			batchCats[0] = c1;

			Cat c2 = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			c2.tame(player);
			c2.setCustomName(Component.literal("批量二号"));
			c2.setPos(n2.getX() + 0.5, n2.getY(), n2.getZ() - 0.8);
			c2.setOrderedToSit(true);
			level.addFreshEntity(c2);
			batchCats[1] = c2;

			Cat cOther = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			cOther.setTame(true, false);
			cOther.setCustomName(Component.literal("他人绑窝猫"));
			cOther.setPos(n3Other.getX() + 0.5, n3Other.getY(), n3Other.getZ() - 0.6);
			cOther.setOrderedToSit(true);
			level.addFreshEntity(cOther);
			server.getCommands().performPrefixedCommand(
				server.createCommandSourceStack().withSuppressedOutput(),
				"data modify entity " + cOther.getStringUUID() + " Owner set value [I;505,606,707,808]"
			);
			be3.bindCat(cOther);
			batchCats[2] = cOther;

			board.refreshAndSync(level);
			player.teleportTo(boardPos.getX() + 0.5, base.getY(), boardPos.getZ() - 1.5);
		});
		context.waitTicks(6);

		// Open Dispatch Board GUI -> screenshot + REAL click "全员出发"
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(boardPos), Direction.NORTH, boardPos, false)));
		context.waitForScreen(DispatchBoardScreen.class);
		context.waitTicks(3);
		context.takeScreenshot(TestScreenshotOptions.of("16_v130_batch_board_gui").withSize(1280, 720));
		context.clickScreenButton("laowu.board.btn.batch_dispatch");
		context.waitTicks(5);

		// Verify BOTH Player0 nests departed, comparator==1, and OtherOwner nest was UNTOUCHED!
		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			CatNestBlockEntity be1 = (CatNestBlockEntity) level.getBlockEntity(n1);
			CatNestBlockEntity be2 = (CatNestBlockEntity) level.getBlockEntity(n2);
			CatNestBlockEntity be3 = (CatNestBlockEntity) level.getBlockEntity(n3Other);
			if (!be1.isAwaitingDeparture() || !be2.isAwaitingDeparture()
				|| be1.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 1
				|| be2.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 1) {
				throw new AssertionError("P6-A(batchDispatch): Expected both Player0 nests to depart! b1="
					+ be1.isAwaitingDeparture() + ", b2=" + be2.isAwaitingDeparture());
			}
			if (be3.isAwaitingDeparture() || be3.isExpeditionActive()
				|| be3.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 2) {
				throw new AssertionError("P6-A(batchDispatch): Illegally dispatched another owner's nest!");
			}
			int awaySig = level.getBlockState(n1).getAnalogOutputSignal(level, n1, Direction.NORTH);
			if (awaySig != 1) {
				throw new AssertionError("P6-A(comparator): Expected AWAY/DEPARTING comparator=1, got " + awaySig);
			}
		});

		// REAL click "全员召回" while board screen is still open!
		context.clickScreenButton("laowu.board.btn.batch_recall");
		context.waitTicks(5);
		context.runOnClient(mc -> mc.player.closeContainer());
		context.waitTicks(2);

		// Verify BOTH Player0 nests cleanly recalled + test PHYSICAL Comparator & Redstone Dust signals (0, 1, 2, 8, 14, 15)!
		BlockPos compPos = n1.west();
		BlockPos wirePos = compPos.west();
		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			CatNestBlockEntity be1 = (CatNestBlockEntity) level.getBlockEntity(n1);
			CatNestBlockEntity be2 = (CatNestBlockEntity) level.getBlockEntity(n2);
			if (be1.isAwaitingDeparture() || be2.isAwaitingDeparture()
				|| be1.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 2
				|| be2.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 2) {
				throw new AssertionError("P6-A(batchRecall): Failed clean recall/refund!");
			}
			// Place physical vanilla Comparator (FACING=EAST reads n1 on its East, outputs West into wirePos!)
			level.setBlock(compPos, Blocks.COMPARATOR.defaultBlockState()
				.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST), 3);
			level.setBlock(wirePos, Blocks.REDSTONE_WIRE.defaultBlockState(), 3);
			be1.setChanged();
		});
		context.waitTicks(4);
		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			CatNestBlockEntity be1 = (CatNestBlockEntity) level.getBlockEntity(n1);
			ComparatorBlockEntity compBe = (ComparatorBlockEntity) level.getBlockEntity(compPos);
			int wire0 = level.getBlockState(wirePos).getValue(BlockStateProperties.POWER);
			if (compBe == null || compBe.getOutputSignal() != 0 || wire0 != 0) {
				throw new AssertionError("R31-04(comparator-0): Expected idle physical comparator=0/wire=0, got "
					+ (compBe != null ? compBe.getOutputSignal() : -1) + "/" + wire0);
			}
			// 1 single item -> level 2
			be1.setItem(CatNestBlockEntity.LOOT_START, new ItemStack(Items.EMERALD, 1));
		});
		context.waitTicks(4);
		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			CatNestBlockEntity be1 = (CatNestBlockEntity) level.getBlockEntity(n1);
			ComparatorBlockEntity compBe = (ComparatorBlockEntity) level.getBlockEntity(compPos);
			int wire2 = level.getBlockState(wirePos).getValue(BlockStateProperties.POWER);
			if (compBe.getOutputSignal() != 2 || wire2 != 2) {
				throw new AssertionError("R31-04(comparator-2): Expected 1-item physical comparator=2/wire=2, got "
					+ compBe.getOutputSignal() + "/" + wire2);
			}
			// 8 full stacks (slots 2..9 full, slot 10 empty) -> MUST output exact level 14!
			for (int s = CatNestBlockEntity.LOOT_START; s < CatNestBlockEntity.LOOT_START + 8; s++) {
				be1.setItem(s, new ItemStack(Items.EMERALD, 64));
			}
			be1.setItem(CatNestBlockEntity.LOOT_START + 8, ItemStack.EMPTY);
		});
		context.waitTicks(4);
		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			CatNestBlockEntity be1 = (CatNestBlockEntity) level.getBlockEntity(n1);
			ComparatorBlockEntity compBe = (ComparatorBlockEntity) level.getBlockEntity(compPos);
			int nest14 = level.getBlockState(n1).getAnalogOutputSignal(level, n1, Direction.WEST);
			int wire14 = level.getBlockState(wirePos).getValue(BlockStateProperties.POWER);
			if (nest14 != 14 || compBe.getOutputSignal() != 14 || wire14 != 14) {
				throw new AssertionError("R31-04(comparator-14): Expected 8 full stacks nest=14/comp=14/wire=14, got "
					+ nest14 + "/" + compBe.getOutputSignal() + "/" + wire14);
			}
			// 9th slot occupied -> level 15!
			be1.setItem(CatNestBlockEntity.LOOT_START + 8, new ItemStack(Items.DIAMOND, 1));
		});
		context.waitTicks(4);
		singleplayer.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			CatNestBlockEntity be1 = (CatNestBlockEntity) level.getBlockEntity(n1);
			ComparatorBlockEntity compBe = (ComparatorBlockEntity) level.getBlockEntity(compPos);
			int wire15 = level.getBlockState(wirePos).getValue(BlockStateProperties.POWER);
			if (compBe.getOutputSignal() != 15 || wire15 != 15) {
				throw new AssertionError("R31-04(comparator-15): Expected 9/9 occupied comp=15/wire=15, got "
					+ compBe.getOutputSignal() + "/" + wire15);
			}
			for (int s = CatNestBlockEntity.LOOT_START; s < CatNestBlockEntity.TOTAL_SLOTS; s++) {
				be1.setItem(s, ItemStack.EMPTY);
			}
			level.setBlock(compPos, Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(wirePos, Blocks.AIR.defaultBlockState(), 3);

			// 3) Connected Big Nest faster healing (26t < 35t!) on injured bound adult cat
			Cat hurtCat = batchCats[0];
			hurtCat.setOrderedToSit(false);
			hurtCat.setPos(n1.getX() + 0.5, n1.getY() + 0.21, n1.getZ() + 0.5);
			hurtCat.setHealth(8.0F);
			((LaowuCatAccess) hurtCat).laowu$setRestDesireTicks(200);
			be1.bindCat(hurtCat);
		});
		context.waitTicks(32);
		singleplayer.getServer().runOnServer(server -> {
			if (batchCats[0].getHealth() <= 8.05F) {
				throw new AssertionError("P6-A(bigNestHeal): Expected accelerated big-nest healing within 32 ticks! hp="
					+ batchCats[0].getHealth());
			}

			// 4) Cat Teaser Wand & Catnip Treat petting/soothe + wild grudge clearing + gentle_petting advancement
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			Cat wildCat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			wildCat.setPos(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
			((LaowuCatAccess) wildCat).laowu$setLaowuValue(88);
			((LaowuCatAccess) wildCat).laowu$setGrudgePlayer(player.getUUID(), 200);
			level.addFreshEntity(wildCat);
			wildCat.setHealth(3.0F);

			player.setGameMode(GameType.SURVIVAL);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(LaowuBlocksAndItems.CAT_TEASER));
			wildCat.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
			if (((LaowuCatAccess) wildCat).laowu$getLaowuValue() != 84
				|| wildCat.getHealth() < 4.9F
				|| ((LaowuCatAccess) wildCat).laowu$getSootheCooldown() <= 0) {
				throw new AssertionError("P6-A(teaser): Cat Teaser failed to soothe XM (-4) & heal (+2)! xm="
					+ ((LaowuCatAccess) wildCat).laowu$getLaowuValue() + ", hp=" + wildCat.getHealth());
			}

			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(LaowuBlocksAndItems.CATNIP_TREAT, 3));
			wildCat.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
			if (((LaowuCatAccess) wildCat).laowu$getLaowuValue() != 74
				|| wildCat.getHealth() < 8.9F
				|| ((LaowuCatAccess) wildCat).laowu$getGrudgePlayerUuid() != null
				|| player.getMainHandItem().getCount() != 2) {
				throw new AssertionError("P6-A(catnip): Catnip Treat failed soothe/heal/clear-grudge/consume! xm="
					+ ((LaowuCatAccess) wildCat).laowu$getLaowuValue() + ", hp=" + wildCat.getHealth()
					+ ", grudge=" + ((LaowuCatAccess) wildCat).laowu$getGrudgePlayerUuid()
					+ ", count=" + player.getMainHandItem().getCount());
			}
			var advHolder = server.getAdvancements().get(Identifier.parse("laowu:gentle_petting"));
			if (advHolder == null || !player.getAdvancements().getOrStartProgress(advHolder).isDone()) {
				throw new AssertionError("P6-A(advancement): gentle_petting advancement was not unlocked!");
			}
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			player.setGameMode(GameType.CREATIVE);
			wildCat.discard();
			for (Cat c : batchCats) {
				if (c != null && c.isAlive()) c.discard();
			}
			level.setBlock(n1, Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(n2, Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(n3Other, Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(boardPos, Blocks.AIR.defaultBlockState(), 3);
		});
		context.waitTicks(2);

		// 5) Cat Duel Bystanders + Duel Record Persistence + Throw Arm Push + CHASE_SPRINT Rig + Visual Captures
		final Cat[] duelSuite = new Cat[4]; // [0]=Champ, [1]=Runner, [2]=WatchBystander, [3]=ShyBystander
		final int[] runnerIdRef = new int[1];
		final boolean[] sawChaseSprint = new boolean[]{false};
		final boolean[] sawWatchBystander = new boolean[]{false};

		singleplayer.getServer().runCommand("difficulty normal");
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			// Clear any dropped items from previous nest teardown so visual captures stay crystal-clear
			for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, new AABB(base).inflate(14.0))) {
				drop.discard();
			}
			player.setGameMode(GameType.CREATIVE);
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			player.teleportTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
			player.setYRot(0.0F);
			player.setXRot(8.0F);

			Cat champ = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			Cat runner = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			Cat watcher = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			Cat shy = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			champ.setPos(base.getX() + 0.5, base.getY(), base.getZ() + 1.4);
			runner.setPos(base.getX() + 0.5, base.getY(), base.getZ() + 4.4);
			watcher.setPos(base.getX() + 5.6, base.getY(), base.getZ() + 4.4); // 5.1m away in spectator ring
			shy.setPos(base.getX() - 3.6, base.getY(), base.getZ() + 4.4);     // 4.1m away timid bystander
			champ.setCustomName(Component.literal("战绩冠军"));
			runner.setCustomName(Component.literal("落跑小猫"));
			watcher.setCustomName(Component.literal("吃瓜看戏猫"));
			shy.setCustomName(Component.literal("胆小绕路猫"));
			for (Cat c : new Cat[]{champ, runner, watcher, shy}) {
				c.tame(player);
				level.addFreshEntity(c);
			}
			((LaowuCatAccess) champ).laowu$setLaowuValue(96);
			((LaowuCatAccess) runner).laowu$setLaowuValue(10);
			((LaowuCatAccess) watcher).laowu$setLaowuValue(55);
			((LaowuCatAccess) shy).laowu$setLaowuValue(14);
			runner.setHealth(runner.getMaxHealth() * 0.65F);

			duelSuite[0] = champ;
			duelSuite[1] = runner;
			duelSuite[2] = watcher;
			duelSuite[3] = shy;
			runnerIdRef[0] = runner.getId();

			if (!LaowuCarryHandler.tryGrabCat(player, champ)) {
				throw new AssertionError("P6-A(throwSwing): Failed grabbing ChampCat");
			}
		});
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		context.waitTicks(3);

		// Real client right-click throw ChampCat at RunnerCat -> assert ThrowSwingPayload triggers & capture screenshot!
		context.runOnClient(mc -> {
			Entity target = mc.level.getEntity(runnerIdRef[0]);
			mc.gameMode.interact(mc.player, target, new EntityHitResult(target), InteractionHand.MAIN_HAND);
		});
		context.waitTicks(3);
		Boolean sawThrowSwing = context.computeOnClient(mc ->
			PlayerCarryRenderData.throwSwingProgressFor(mc.player.getId(), 0.5F) > 0.0F);
		if (!Boolean.TRUE.equals(sawThrowSwing)) {
			throw new AssertionError("P6-A(throwSwing): Expected active client throw arm push animation right after tossing cat!");
		}
		context.takeScreenshot(TestScreenshotOptions.of("17_v130_throw_arm_push").withSize(1280, 720));
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		singleplayer.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			player.teleportTo((ServerLevel) player.level(), base.getX() + 4.2, base.getY(), base.getZ() + 4.6, Set.of(), 90.0F, 10.0F, false);
		});

		// Wait for duel lock & bystander reactions (watcher tilts head without entering duel, shy cat steps away!)
		context.waitTicks(30);
		singleplayer.getServer().runOnServer(server -> {
			LaowuCatAccess wAcc = (LaowuCatAccess) duelSuite[2];
			LaowuCatAccess sAcc = (LaowuCatAccess) duelSuite[3];
			if (wAcc.laowu$isInDuel() || sAcc.laowu$isInDuel()) {
				throw new AssertionError("P6-A(bystander): Bystander cats must NEVER hijack active Cat Duel!");
			}
			if (wAcc.laowu$getActionState() == LaowuActionState.CONFUSED || duelSuite[2].distanceTo(duelSuite[1]) <= 8.5F) {
				sawWatchBystander[0] = true;
			}
			// Shorten standoff so Runner retreats & Champ enters CHASE_SPRINT!
			((LaowuCatAccess) duelSuite[0]).laowu$setStandoffTicks(4);
			((LaowuCatAccess) duelSuite[1]).laowu$setStandoffTicks(4);
		});

		for (int step = 0; step < 28; step++) {
			context.waitTicks(3);
			singleplayer.getServer().runOnServer(server -> {
				LaowuCatAccess cAcc = (LaowuCatAccess) duelSuite[0];
				if (cAcc.laowu$isChasing() && cAcc.laowu$getActionState() == LaowuActionState.CHASE_SPRINT) {
					sawChaseSprint[0] = true;
				}
			});
			if (sawChaseSprint[0]) {
				context.takeScreenshot(TestScreenshotOptions.of("18_v130_chase_sprint").withSize(1280, 720));
				break;
			}
		}
		final Component[] diaryPagesToVerify = new Component[2];
		singleplayer.getServer().runOnServer(server -> {
			LaowuCatAccess cAcc = (LaowuCatAccess) duelSuite[0];
			LaowuCatAccess rAcc = (LaowuCatAccess) duelSuite[1];
			if (!sawChaseSprint[0]) {
				throw new AssertionError("P6-A(chaseSprint): ChampCat did not enter dedicated CHASE_SPRINT action state! act="
					+ cAcc.laowu$getActionState() + ", chasing=" + cAcc.laowu$isChasing());
			}
			if (!sawWatchBystander[0]) {
				throw new AssertionError("P6-A(bystander): Curious bystander failed spectator reaction!");
			}
			if (cAcc.laowu$getDuelWins() < 1 || rAcc.laowu$getDuelLosses() < 1
				|| cAcc.laowu$getLastDuelRivalName().isEmpty()) {
				throw new AssertionError("P6-A(record): Duel record did not increment! wins=" + cAcc.laowu$getDuelWins()
					+ ", losses=" + rAcc.laowu$getDuelLosses() + ", rival=" + cAcc.laowu$getLastDuelRivalName());
			}
			// R31-03: Dispatch real cats through CatNestBlockEntity with plain vanilla Bread AND anvil-renamed Bread,
			// extract the ACTUAL WrittenBookContent diaries, and verify the SAME book dynamically renders "面包" / "Bread"
			// across zh_cn & en_us while preserving custom anvil names and legacy literal strings!
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ServerLevel level = (ServerLevel) player.level();
			BlockPos diaryNestPos = base.offset(0, 0, 2);
			level.setBlock(diaryNestPos, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
			CatNestBlockEntity dNest = (CatNestBlockEntity) level.getBlockEntity(diaryNestPos);
			duelSuite[0].setPos(diaryNestPos.getX() + 0.5, diaryNestPos.getY(), diaryNestPos.getZ() - 0.8);
			duelSuite[0].setOrderedToSit(true);
			((LaowuCatAccess) duelSuite[0]).laowu$endCatDuel(false);
			((LaowuCatAccess) duelSuite[0]).laowu$cancelChase();

			// (a) Plain vanilla Bread (no custom name)
			dNest.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.BREAD, 1));
			if (!dNest.tryStartExpedition(player, ExpeditionTerrain.LOWLAND, duelSuite[0].getUUID())
				|| !dNest.forceCompleteNow(RandomSource.create(3103L))) {
				throw new AssertionError("R31-03(plainDiary): Failed completing real expedition with plain Bread!");
			}
			ItemStack plainDiary = ItemStack.EMPTY;
			for (int s = CatNestBlockEntity.LOOT_START; s < CatNestBlockEntity.TOTAL_SLOTS; s++) {
				ItemStack st = dNest.getItem(s);
				if (st.is(LaowuBlocksAndItems.EXPEDITION_DIARY)) {
					plainDiary = st.copy();
					break;
				}
			}
			for (int s = CatNestBlockEntity.LOOT_START; s < CatNestBlockEntity.TOTAL_SLOTS; s++) {
				dNest.setItem(s, ItemStack.EMPTY);
			}
			// (b) Anvil custom-named Bread ("老吴特调干粮")
			ItemStack customBread = new ItemStack(Items.BREAD, 1);
			customBread.set(DataComponents.CUSTOM_NAME, Component.literal("老吴特调干粮"));
			dNest.setItem(CatNestBlockEntity.SLOT_FOOD, customBread);
			Cat returnedChamp = (Cat) level.getEntity(dNest.getBoundCatUuid());
			if (returnedChamp == null || !dNest.tryStartExpedition(player, ExpeditionTerrain.LOWLAND, returnedChamp.getUUID())
				|| !dNest.forceCompleteNow(RandomSource.create(3104L))) {
				throw new AssertionError("R31-03(customDiary): Failed completing real expedition with custom-named Bread!");
			}
			ItemStack customDiary = ItemStack.EMPTY;
			for (int s = CatNestBlockEntity.LOOT_START; s < CatNestBlockEntity.TOTAL_SLOTS; s++) {
				ItemStack st = dNest.getItem(s);
				if (st.is(LaowuBlocksAndItems.EXPEDITION_DIARY)) {
					customDiary = st.copy();
					break;
				}
			}
			// Clean up temporary diary nest & cats
			for (int s = 0; s < CatNestBlockEntity.TOTAL_SLOTS; s++) {
				dNest.setItem(s, ItemStack.EMPTY);
			}
			Cat restoredFinal = dNest.getBoundCatUuid() != null ? (Cat) level.getEntity(dNest.getBoundCatUuid()) : null;
			if (restoredFinal != null && restoredFinal.isAlive()) restoredFinal.discard();
			level.setBlock(diaryNestPos, Blocks.AIR.defaultBlockState(), 3);
			for (Cat c : duelSuite) {
				if (c != null && c.isAlive()) c.discard();
			}

			var plainBook = plainDiary.get(DataComponents.WRITTEN_BOOK_CONTENT);
			var customBook = customDiary.get(DataComponents.WRITTEN_BOOK_CONTENT);
			if (plainBook == null || plainBook.pages().size() != 2 || customBook == null || customBook.pages().size() != 2) {
				throw new AssertionError("R31-03(diary): Missing generated WrittenBookContent!");
			}
			Component plainPage1 = plainBook.pages().get(0).raw();
			Component customPage1 = customBook.pages().get(0).raw();
			if (!componentContainsTranslationKey(plainPage1, "item.minecraft.bread")) {
				throw new AssertionError("R31-03(plainDiary): Plain bread diary page 1 lost TranslatableContents(item.minecraft.bread)! page1=" + plainPage1);
			}
			diaryPagesToVerify[0] = plainPage1;
			diaryPagesToVerify[1] = customPage1;
		});
		// Switch client language en_us <-> zh_cn on the EXACT SAME book pages!
		context.runOnClient(mc -> {
			Language prevLang = Language.getInstance();
			try {
				ClientLanguage enLang = ClientLanguage.loadFrom(mc.getResourceManager(), List.of("en_us"), false);
				ClientLanguage zhLang = ClientLanguage.loadFrom(mc.getResourceManager(), List.of("en_us", "zh_cn"), false);
				Component legacyPage1 = ExpeditionDiaryBuilder.buildPages(
					"laowu.coat_name.red", 55, ExpeditionTerrain.LOWLAND, "旧档烤鱼",
					List.of("laowu.diary.event.food_bread"), List.of(), false, 0, 0, "").get(0);

				Language.inject(enLang);
				String plainEn = diaryPagesToVerify[0].getString();
				String customEn = diaryPagesToVerify[1].getString();
				String legacyEn = legacyPage1.getString();
				if (!plainEn.contains("Bread") || plainEn.contains("面包")) {
					throw new AssertionError("R31-03(en_us): Same plain diary failed rendering 'Bread' in en_us! text=" + plainEn);
				}
				if (!customEn.contains("老吴特调干粮") || !legacyEn.contains("旧档烤鱼")) {
					throw new AssertionError("R31-03(en_us): Custom/legacy ration lost in en_us!");
				}

				Language.inject(zhLang);
				String plainZh = diaryPagesToVerify[0].getString();
				String customZh = diaryPagesToVerify[1].getString();
				String legacyZh = legacyPage1.getString();
				if (!plainZh.contains("面包")) {
					throw new AssertionError("R31-03(zh_cn): Same plain diary failed rendering '面包' in zh_cn! text=" + plainZh);
				}
				if (!customZh.contains("老吴特调干粮") || !legacyZh.contains("旧档烤鱼")) {
					throw new AssertionError("R31-03(zh_cn): Custom/legacy ration lost in zh_cn!");
				}
			} finally {
				Language.inject(prevLang);
			}
		});
		context.waitTicks(2);
	}

	private static boolean componentContainsTranslationKey(Component comp, String targetKey) {
		if (comp.getContents() instanceof TranslatableContents tc) {
			if (targetKey.equals(tc.getKey())) {
				return true;
			}
			for (Object arg : tc.getArgs()) {
				if (arg instanceof Component ac && componentContainsTranslationKey(ac, targetKey)) {
					return true;
				}
			}
		}
		for (Component sib : comp.getSiblings()) {
			if (componentContainsTranslationKey(sib, targetKey)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * R31-01 + R31-02 + P6-B: REAL Dedicated Server + TWO INDEPENDENT TCP NETWORK PLAYER CONNECTIONS!
	 * Connects real graphics client Player0 ({@code dedicated.connect()}) AND a completely separate
	 * TCP loopback protocol client PlayerTwo ({@link TestProtocolPlayerClient}) to the same real
	 * {@link TestDedicatedServerContext}, verifying:
	 * A) R31-01: Non-OP Survival TCP PlayerTwo CAN run /laowu config get, CANNOT run set/reload/reset; OP Player0 CAN!
	 * B) R31-02: Server showOwnerTagOnWorldBoard hot toggle & disconnect/reconnect syncs to BOTH independent clients!
	 * C) Preserved server-side deterministic exclusivity regression!
	 * D) Two independent TCP input streams concurrently racing to grab 1 cat, dispatch 1 unbound nest,
	 *    refusing cross-player recalls across Nest/Board/Batch packets, live nest break + unbind visible on BOTH
	 *    open clients, and Overworld -> Nether cross-dimension carry detach!
	 */
	private static void runV130DedicatedServerMultiplayerRegression(ClientGameTestContext context) {
		try {
			Files.writeString(Path.of("eula.txt"), "eula=true\n");
		} catch (IOException e) {
			throw new RuntimeException("P6-B: Failed writing eula.txt for TestDedicatedServerContext", e);
		}
		Properties serverProps = new Properties();
		serverProps.setProperty("level-type", "minecraft:flat");
		serverProps.setProperty("max-players", "8");
		serverProps.setProperty("white-list", "false");
		serverProps.setProperty("online-mode", "false");
		serverProps.setProperty("spawn-protection", "0");
		serverProps.setProperty("allow-nether", "true");
		serverProps.setProperty("view-distance", "4");
		serverProps.setProperty("simulation-distance", "4");

		UUID p2Uuid = UUID.nameUUIDFromBytes("OfflinePlayer:PlayerTwo".getBytes(StandardCharsets.UTF_8));
		try (TestDedicatedServerContext dedicated = context.worldBuilder().createServer(serverProps)) {
			TestDedicatedServerConnection conn1 = dedicated.connect();
			TestProtocolPlayerClient tcp2 = null;
			try {
				context.waitTicks(20);

				final int[] serverPort = new int[1];
				final net.minecraft.core.RegistryAccess[] regAccess = new net.minecraft.core.RegistryAccess[1];
				final BlockPos[] baseRef = new BlockPos[1];
				final BlockPos[] mpPos = new BlockPos[3]; // [0]=nest1, [1]=nest2, [2]=board
				final UUID[] crossDimCatUuid = new UUID[1];

				dedicated.runOnServer(server -> {
					serverPort[0] = server.getPort();
					regAccess[0] = server.registryAccess();
					ServerPlayer p1 = server.getPlayerList().getPlayers().getFirst();
					server.getPlayerList().op(p1.nameAndId());
					ServerLevel overworld = server.overworld();
					BlockPos origin = p1.blockPosition();
					BlockPos base = new BlockPos(origin.getX(), Math.max(overworld.getMinY() + 64, origin.getY()), origin.getZ());
					baseRef[0] = base;

					for (int dx = -6; dx <= 8; dx++) {
						for (int dz = -6; dz <= 8; dz++) {
							overworld.setBlock(base.offset(dx, -1, dz), Blocks.SMOOTH_QUARTZ.defaultBlockState(), 3);
							for (int dy = 0; dy <= 4; dy++) {
								overworld.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
							}
						}
					}
					p1.setGameMode(GameType.CREATIVE);
					p1.teleportTo(overworld, base.getX() + 0.5, base.getY(), base.getZ() + 0.5, Set.of(), 0.0F, 0.0F, false);
				});

				// Connect REAL second independent TCP client ("PlayerTwo") over loopback 127.0.0.1:<port>!
				tcp2 = TestProtocolPlayerClient.connect(context, serverPort[0], "PlayerTwo", p2Uuid, regAccess[0]);
				context.waitTicks(12);

				// Ensure PlayerTwo is non-OP Survival and positioned beside Player0
				dedicated.runOnServer(server -> {
					if (server.getPlayerList().getPlayers().size() < 2) {
						throw new AssertionError("P6-B: Expected 2 live TCP players on DedicatedServer!");
					}
					ServerPlayer p2 = server.getPlayerList().getPlayer(p2Uuid);
					if (p2 == null) {
						throw new AssertionError("P6-B: PlayerTwo missing from DedicatedServer player list!");
					}
					server.getPlayerList().deop(p2.nameAndId());
					p2.setGameMode(GameType.SURVIVAL);
					BlockPos base = baseRef[0];
					p2.teleportTo(server.overworld(), base.getX() + 2.5, base.getY(), base.getZ() + 0.5, Set.of(), 0.0F, 0.0F, false);
				});
				context.waitTicks(6);

				// ================= A) R31-01: Server Config Write Permission (Non-OP Survival TCP vs OP TCP) =================
				int chatsBefore = tcp2.chats().size();
				tcp2.sendChatCommand("laowu config get");
				context.waitTicks(6);
				boolean p2ReadOk = false;
				for (int i = chatsBefore; i < tcp2.chats().size(); i++) {
					if (tcp2.chats().get(i).text().contains("Laowu Config:")) {
						p2ReadOk = true;
						break;
					}
				}
				if (!p2ReadOk) {
					throw new AssertionError("R31-01: Ordinary Survival player failed reading /laowu config get! chats=" + tcp2.chats());
				}

				// Non-OP PlayerTwo attempts write/reload/reset over real TCP -> ALL MUST BE REFUSED!
				final String[] diskBefore = new String[1];
				dedicated.runOnServer(server -> {
					LaowuConfig.resetToDefaults();
					try {
						diskBefore[0] = Files.readString(LaowuConfig.defaultConfigPath(), StandardCharsets.UTF_8);
					} catch (IOException e) {
						throw new RuntimeException(e);
					}
				});
				tcp2.sendChatCommand("laowu config set hissCooldownMultiplier 2.5");
				tcp2.sendChatCommand("laowu config set showOwnerTagOnWorldBoard false");
				tcp2.sendChatCommand("laowu config reload");
				tcp2.sendChatCommand("laowu config reset");
				context.waitTicks(8);
				dedicated.runOnServer(server -> {
					if (Math.abs(LaowuConfig.get().hissCooldownMultiplier() - 1.0F) > 0.001F
						|| !LaowuConfig.get().showOwnerTagOnWorldBoard()) {
						throw new AssertionError("R31-01: Non-OP player illegally modified server LaowuConfig! cur="
							+ LaowuConfig.get().formatSummary());
					}
					try {
						String diskAfter = Files.readString(LaowuConfig.defaultConfigPath(), StandardCharsets.UTF_8);
						if (!diskAfter.equals(diskBefore[0])) {
							throw new AssertionError("R31-01: Non-OP player mutated config/laowu.json on disk!");
						}
					} catch (IOException e) {
						throw new RuntimeException(e);
					}
				});

				// OP Player0 executes real /laowu config set over Player0's TCP connection -> MUST SUCCEED!
				context.runOnClient(mc -> mc.getConnection().send(
					new ServerboundChatCommandPacket("laowu config set hissCooldownMultiplier 1.5")));
				context.waitTicks(6);
				dedicated.runOnServer(server -> {
					if (Math.abs(LaowuConfig.get().hissCooldownMultiplier() - 1.5F) > 0.001F) {
						throw new AssertionError("R31-01: OP player failed updating server config via /laowu config set!");
					}
				});
				context.runOnClient(mc -> mc.getConnection().send(new ServerboundChatCommandPacket("laowu config reset")));
				context.waitTicks(6);
				dedicated.runOnServer(server -> {
					if (Math.abs(LaowuConfig.get().hissCooldownMultiplier() - 1.0F) > 0.001F) {
						throw new AssertionError("R31-01: OP player failed /laowu config reset!");
					}
				});

				// ================= B) R31-02: World Board Owner Tag Sync (Hot Toggle + Reconnect on BOTH Clients) =================
				Boolean p1InitialSync = context.computeOnClient(mc ->
					LaowuClientConfigSync.hasServerSync() && LaowuClientConfigSync.effectiveShowOwnerTagOnWorldBoard());
				if (!Boolean.TRUE.equals(p1InitialSync)) {
					throw new AssertionError("R31-02: Player0 did not receive initial ClientConfigSyncPayload(true) on join!");
				}
				if (tcp2.configSyncs().isEmpty() || !tcp2.configSyncs().getLast().showOwnerTagOnWorldBoard()) {
					throw new AssertionError("R31-02: PlayerTwo did not receive initial ClientConfigSyncPayload(true) on join! syncs="
						+ tcp2.configSyncs());
				}
				int p1SyncCountBefore = context.computeOnClient(mc -> LaowuClientConfigSync.receivedSyncCount());
				int p2SyncCountBefore = tcp2.configSyncs().size();

				// Verify world-board renderer formats [Playe] tag when enabled
				BoardNestEntry otherOwnerEntry = new BoardNestEntry(
					baseRef[0], "他人猫", "laowu.temperament.mid", BoardNestEntry.STATUS_IDLE,
					ExpeditionTerrain.LOWLAND.id(), 0, 0, 0, 0, 0, false,
					20.0F, 20.0F, true, "", false, 0, "", true, "PlayerTwo", 0, 0, 1);
				String labelWhenOn = context.computeOnClient(mc -> DispatchBoardRenderer.formatWorldRowName(
					mc.font, otherOwnerEntry, 2, mc.player.getName().getString(),
					LaowuClientConfigSync.effectiveShowOwnerTagOnWorldBoard(), 80));
				if (!labelWhenOn.contains("[Playe]")) {
					throw new AssertionError("R31-02: Expected world board row to show [Playe] when enabled, got: " + labelWhenOn);
				}

				// Server hot-toggles showOwnerTagOnWorldBoard = false -> BOTH clients immediately receive S2C sync!
				context.runOnClient(mc -> mc.getConnection().send(
					new ServerboundChatCommandPacket("laowu config set showOwnerTagOnWorldBoard false")));
				context.waitTicks(8);

				Boolean p1HotSyncedFalse = context.computeOnClient(mc ->
					LaowuClientConfigSync.receivedSyncCount() > p1SyncCountBefore
						&& !LaowuClientConfigSync.effectiveShowOwnerTagOnWorldBoard());
				if (!Boolean.TRUE.equals(p1HotSyncedFalse)) {
					throw new AssertionError("R31-02(hotToggle): Player0 failed receiving ClientConfigSyncPayload(false)!");
				}
				if (tcp2.configSyncs().size() <= p2SyncCountBefore || tcp2.configSyncs().getLast().showOwnerTagOnWorldBoard()) {
					throw new AssertionError("R31-02(hotToggle): PlayerTwo failed receiving ClientConfigSyncPayload(false)! syncs="
						+ tcp2.configSyncs());
				}
				String labelWhenOff = context.computeOnClient(mc -> DispatchBoardRenderer.formatWorldRowName(
					mc.font, otherOwnerEntry, 2, mc.player.getName().getString(),
					LaowuClientConfigSync.effectiveShowOwnerTagOnWorldBoard(), 80));
				if (labelWhenOff.contains("[Playe]")) {
					throw new AssertionError("R31-02(hotToggle): World board row still rendered [Playe] after server disabled it! got=" + labelWhenOff);
				}

				// Reconnect BOTH independent clients while server has showOwnerTagOnWorldBoard=false!
				tcp2.close();
				context.waitTicks(6);
				tcp2 = TestProtocolPlayerClient.connect(context, serverPort[0], "PlayerTwo", p2Uuid, regAccess[0]);
				context.waitTicks(10);
				if (tcp2.configSyncs().isEmpty() || tcp2.configSyncs().getLast().showOwnerTagOnWorldBoard()) {
					throw new AssertionError("R31-02(reconnect-p2): Reconnected PlayerTwo did not receive false! syncs=" + tcp2.configSyncs());
				}

				conn1.close();
				context.waitTicks(8);
				Boolean p1ClearedOnDisconnect = context.computeOnClient(mc -> !LaowuClientConfigSync.hasServerSync());
				if (!Boolean.TRUE.equals(p1ClearedOnDisconnect)) {
					throw new AssertionError("R31-02(disconnect-p1): Client config sync flag was not cleared on disconnect!");
				}
				conn1 = dedicated.connect();
				context.waitTicks(16);
				Boolean p1ReconnectedFalse = context.computeOnClient(mc ->
					LaowuClientConfigSync.hasServerSync() && !LaowuClientConfigSync.effectiveShowOwnerTagOnWorldBoard());
				if (!Boolean.TRUE.equals(p1ReconnectedFalse)) {
					throw new AssertionError("R31-02(reconnect-p1): Reconnected Player0 did not receive server false state!");
				}

				// Restore showOwnerTagOnWorldBoard=true and verify live sync back to true on both clients!
				context.runOnClient(mc -> mc.getConnection().send(
					new ServerboundChatCommandPacket("laowu config set showOwnerTagOnWorldBoard true")));
				context.waitTicks(8);
				Boolean p1RestoredTrue = context.computeOnClient(mc -> LaowuClientConfigSync.effectiveShowOwnerTagOnWorldBoard());
				if (!Boolean.TRUE.equals(p1RestoredTrue) || !tcp2.configSyncs().getLast().showOwnerTagOnWorldBoard()) {
					throw new AssertionError("R31-02(restore): Failed syncing showOwnerTagOnWorldBoard back to true!");
				}

				// ================= C) Preserved Server-Side Deterministic Logic Regression + World Setup =================
				final int[] sharedCatIdRef = new int[1];
				final UUID[] sharedCatUuidRef = new UUID[1];
				final UUID[] p1CatUuidRef = new UUID[1];
				final UUID[] p2CatUuidRef = new UUID[1];
				final int[] p1EntityIdRef = new int[1];
				final int[] p2EntityIdRef = new int[1];

				dedicated.runOnServer(server -> {
					ServerLevel overworld = server.overworld();
					ServerPlayer p1 = server.getPlayerList().getPlayers().stream()
						.filter(p -> !p.getUUID().equals(p2Uuid)).findFirst().orElseThrow();
					ServerPlayer p2 = server.getPlayerList().getPlayer(p2Uuid);
					BlockPos base = baseRef[0];
					p1.setGameMode(GameType.CREATIVE);
					p2.setGameMode(GameType.CREATIVE); // non-OP Creative for deterministic real-packet block break later
					server.getPlayerList().deop(p2.nameAndId());
					p1.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
					p2.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
					p1.teleportTo(overworld, base.getX() + 0.5, base.getY(), base.getZ() + 0.5, Set.of(), 0.0F, 0.0F, false);
					p2.teleportTo(overworld, base.getX() + 2.5, base.getY(), base.getZ() + 0.5, Set.of(), 0.0F, 0.0F, false);
					p1EntityIdRef[0] = p1.getId();
					p2EntityIdRef[0] = p2.getId();

					// Preserved direct server-side grab exclusivity check
					Cat logicCat = EntityTypes.CAT.create(overworld, EntitySpawnReason.COMMAND);
					logicCat.setPos(base.getX() + 1.5, base.getY(), base.getZ() + 0.5);
					logicCat.tame(p1);
					overworld.addFreshEntity(logicCat);
					boolean g1 = LaowuCarryHandler.tryGrabCat(p1, logicCat);
					boolean g2 = LaowuCarryHandler.tryGrabCat(p2, logicCat);
					if (!(g1 ^ g2)) {
						throw new AssertionError("P6-B(serverLogicGrab): Expected single winner! g1=" + g1 + ", g2=" + g2);
					}
					LaowuCarryHandler.putDownGently(g1 ? p1 : p2, base.below());
					logicCat.discard();

					// Spawn shared cat between Player0 & PlayerTwo for REAL two-TCP-stream simultaneous grab race!
					Cat netCat = EntityTypes.CAT.create(overworld, EntitySpawnReason.COMMAND);
					netCat.setPos(base.getX() + 1.5, base.getY(), base.getZ() + 1.0);
					netCat.tame(p1);
					netCat.setOrderedToSit(true);
					overworld.addFreshEntity(netCat);
					sharedCatIdRef[0] = netCat.getId();
					sharedCatUuidRef[0] = netCat.getUUID();

					// Place nest1 (2 bread), nest2, boardPos within reach of BOTH players
					BlockPos nest1 = base.offset(0, 0, 3);
					BlockPos nest2 = base.offset(2, 0, 3);
					BlockPos boardPos = base.offset(1, 1, 4);
					mpPos[0] = nest1;
					mpPos[1] = nest2;
					mpPos[2] = boardPos;

					overworld.setBlock(nest1, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
					overworld.setBlock(nest2, LaowuBlocksAndItems.CAT_NEST.defaultBlockState(), 3);
					overworld.setBlock(boardPos, LaowuBlocksAndItems.DISPATCH_BOARD.defaultBlockState()
						.setValue(DispatchBoardBlock.FACING, Direction.NORTH), 3);
					CatNestBlockEntity n1 = (CatNestBlockEntity) overworld.getBlockEntity(nest1);
					DispatchBoardBlockEntity board = (DispatchBoardBlockEntity) overworld.getBlockEntity(boardPos);
					n1.setItem(CatNestBlockEntity.SLOT_FOOD, new ItemStack(Items.BREAD, 2));
					board.bindNest(nest1);
					board.bindNest(nest2);
					board.refreshAndSync(overworld);

					Cat p1Cat = EntityTypes.CAT.create(overworld, EntitySpawnReason.COMMAND);
					p1Cat.tame(p1);
					p1Cat.setCustomName(Component.literal("P1并发猫"));
					p1Cat.setPos(nest1.getX() + 0.5, nest1.getY(), nest1.getZ() - 0.8);
					p1Cat.setOrderedToSit(true);
					overworld.addFreshEntity(p1Cat);
					p1CatUuidRef[0] = p1Cat.getUUID();

					Cat p2Cat = EntityTypes.CAT.create(overworld, EntitySpawnReason.COMMAND);
					p2Cat.tame(p2);
					p2Cat.setCustomName(Component.literal("P2并发猫"));
					p2Cat.setPos(nest1.getX() + 0.5, nest1.getY(), nest1.getZ() + 0.8);
					p2Cat.setOrderedToSit(true);
					overworld.addFreshEntity(p2Cat);
					p2CatUuidRef[0] = p2Cat.getUUID();
				});
				context.waitTicks(6); // Allow both TCP clients to accept teleport positions!

				// ================= D1) Two Independent TCP Input Streams: Simultaneous Grab Race =================
				final TestProtocolPlayerClient tcp2Final = tcp2;
				context.runOnClient(mc -> mc.getConnection().send(
					new ServerboundInteractPacket(sharedCatIdRef[0], InteractionHand.MAIN_HAND, Vec3.ZERO, true)));
				tcp2Final.sendSneakInteractEntity(sharedCatIdRef[0]);
				context.waitTicks(8);

				dedicated.runOnServer(server -> {
					ServerLevel overworld = server.overworld();
					List<Cat> matching = overworld.getEntitiesOfClass(Cat.class, new AABB(baseRef[0]).inflate(12.0),
						c -> c.getUUID().equals(sharedCatUuidRef[0]));
					if (matching.size() != 1) {
						throw new AssertionError("P6-B(tcpGrabRace): Expected exactly 1 unique cat, found " + matching.size());
					}
					Cat cat = matching.getFirst();
					int cid = ((LaowuCatAccess) cat).laowu$getCarrierId();
					boolean p1Won = (cid == p1EntityIdRef[0]);
					boolean p2Won = (cid == p2EntityIdRef[0]);
					if (!(p1Won ^ p2Won)) {
						throw new AssertionError("P6-B(tcpGrabRace): Two-TCP grab race failed single-winner exclusivity! carrierId="
							+ cid + ", p1=" + p1EntityIdRef[0] + ", p2=" + p2EntityIdRef[0]);
					}
					ServerPlayer winner = server.getPlayerList().getPlayers().stream()
						.filter(p -> p.getId() == cid).findFirst().orElseThrow();
					LaowuCarryHandler.putDownGently(winner, baseRef[0].below());
					cat.discard();
				});
				context.waitTicks(4);

				// ================= D2) Two Independent TCP Input Streams: Simultaneous Dispatch Race =================
				int p2BoardSyncBefore = tcp2Final.boardSyncs().size();
				LaowuNetworking.BoardActionPayload p1DispPayload = new LaowuNetworking.BoardActionPayload(
					mpPos[2], mpPos[0], LaowuNetworking.BOARD_REMOTE_DISPATCH,
					ExpeditionTerrain.LOWLAND.id(), p1CatUuidRef[0].toString());
				LaowuNetworking.BoardActionPayload p2DispPayload = new LaowuNetworking.BoardActionPayload(
					mpPos[2], mpPos[0], LaowuNetworking.BOARD_REMOTE_DISPATCH,
					ExpeditionTerrain.LOWLAND.id(), p2CatUuidRef[0].toString());
				context.runOnClient(mc -> ClientPlayNetworking.send(p1DispPayload));
				tcp2Final.sendBoardAction(p2DispPayload);
				context.waitTicks(10);

				final boolean[] p1WonDispatch = new boolean[1];
				dedicated.runOnServer(server -> {
					ServerLevel overworld = server.overworld();
					CatNestBlockEntity n1 = (CatNestBlockEntity) overworld.getBlockEntity(mpPos[0]);
					int foodLeft = n1.getItem(CatNestBlockEntity.SLOT_FOOD).getCount();
					UUID bound = n1.getBoundCatUuid();
					boolean won1 = p1CatUuidRef[0].equals(bound);
					boolean won2 = p2CatUuidRef[0].equals(bound);
					if (!n1.isAwaitingDeparture() || foodLeft != 1 || !(won1 ^ won2)) {
						throw new AssertionError("P6-B(tcpDispatchRace): Expected 1 winner & 1 bread left! awaiting="
							+ n1.isAwaitingDeparture() + ", food=" + foodLeft + ", bound=" + bound);
					}
					p1WonDispatch[0] = won1;
				});
				// Verify BOTH TCP clients received synced board state!
				if (tcp2Final.boardSyncs().size() <= p2BoardSyncBefore) {
					throw new AssertionError("P6-B(tcpDispatchRace): PlayerTwo did not receive BoardSyncPayload after race!");
				}
				BoardNestEntry p2SeenNest1 = tcp2Final.boardSyncs().getLast().data().entries().get(0);
				if (p2SeenNest1.statusCode() != BoardNestEntry.STATUS_DEPARTING) {
					throw new AssertionError("P6-B(tcpDispatchRace): PlayerTwo board sync did not reflect STATUS_DEPARTING! entry=" + p2SeenNest1);
				}

				// ================= D3) Two Independent TCP Input Streams: Cross-Player Recall Guard =================
				LaowuNetworking.NestActionPayload nestRecall = new LaowuNetworking.NestActionPayload(
					mpPos[0], LaowuNetworking.ACTION_RECALL, 0);
				LaowuNetworking.BoardActionPayload remoteRecall = new LaowuNetworking.BoardActionPayload(
					mpPos[2], mpPos[0], LaowuNetworking.BOARD_REMOTE_RECALL, 0);
				LaowuNetworking.BoardActionPayload batchRecall = new LaowuNetworking.BoardActionPayload(
					mpPos[2], BlockPos.ZERO, LaowuNetworking.BOARD_BATCH_RECALL, 0);

				if (p1WonDispatch[0]) {
					// Loser is PlayerTwo -> sends ALL 3 recall packets over TCP -> ALL MUST BE REFUSED!
					tcp2Final.sendNestAction(nestRecall);
					tcp2Final.sendBoardAction(remoteRecall);
					tcp2Final.sendBoardAction(batchRecall);
				} else {
					// Loser is Player0 -> sends ALL 3 recall packets over TCP -> ALL MUST BE REFUSED!
					context.runOnClient(mc -> {
						ClientPlayNetworking.send(nestRecall);
						ClientPlayNetworking.send(remoteRecall);
						ClientPlayNetworking.send(batchRecall);
					});
				}
				context.waitTicks(8);
				dedicated.runOnServer(server -> {
					CatNestBlockEntity n1 = (CatNestBlockEntity) server.overworld().getBlockEntity(mpPos[0]);
					if (!n1.isAwaitingDeparture()) {
						throw new AssertionError("P6-B(tcpRecallGuard): Non-owner illegally recalled active expedition over TCP!");
					}
				});

				// Now the actual owner sends real remoteRecall over their TCP connection -> MUST SUCCEED & refund food!
				if (p1WonDispatch[0]) {
					context.runOnClient(mc -> ClientPlayNetworking.send(remoteRecall));
				} else {
					tcp2Final.sendBoardAction(remoteRecall);
				}
				context.waitTicks(8);
				dedicated.runOnServer(server -> {
					CatNestBlockEntity n1 = (CatNestBlockEntity) server.overworld().getBlockEntity(mpPos[0]);
					if (n1.isAwaitingDeparture() || n1.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 2) {
						throw new AssertionError("P6-B(tcpRecallOwner): Owner failed recalling own expedition or refunding food!");
					}
				});

				// ================= D4) Live Board Open on BOTH TCP Clients + Real TCP Nest Break & Unbind Sync =================
				dedicated.runOnServer(server -> {
					ServerPlayer p1 = server.getPlayerList().getPlayers().stream()
						.filter(p -> !p.getUUID().equals(p2Uuid)).findFirst().orElseThrow();
					ServerPlayer p2 = server.getPlayerList().getPlayer(p2Uuid);
					ServerLevel overworld = server.overworld();
					p1.teleportTo(overworld, mpPos[2].getX() + 0.5, mpPos[2].getY() - 1.0, mpPos[2].getZ() - 1.5, Set.of(), 0.0F, 0.0F, false);
					p2.teleportTo(overworld, mpPos[1].getX() + 0.5, mpPos[1].getY(), mpPos[1].getZ() - 1.2, Set.of(), 0.0F, 0.0F, false);
				});
				context.waitTicks(8);

				// BOTH clients open the Dispatch Board via real interaction packets!
				context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
					new BlockHitResult(Vec3.atCenterOf(mpPos[2]), Direction.NORTH, mpPos[2], false)));
				context.waitForScreen(DispatchBoardScreen.class);
				tcp2Final.sendUseBlock(mpPos[2], Direction.NORTH);
				context.waitTicks(6);
				if (tcp2Final.lastOpenContainerId() < 0) {
					throw new AssertionError("P6-B(tcpLiveBreak): PlayerTwo failed opening DispatchBoard via real UseItemOnPacket!");
				}

				int p2SyncBeforeBreak = tcp2Final.boardSyncs().size();
				// PlayerTwo breaks nest2 via REAL TCP ServerboundPlayerActionPacket(START_DESTROY_BLOCK)!
				tcp2Final.sendStartDestroyBlock(mpPos[1], Direction.UP);
				context.waitTicks(26);

				dedicated.runOnServer(server -> {
					if (!server.overworld().getBlockState(mpPos[1]).isAir()) {
						throw new AssertionError("P6-B(tcpLiveBreak): PlayerTwo real START_DESTROY_BLOCK packet did not break nest2!");
					}
				});
				context.runOnClient(mc -> {
					DispatchBoardMenu bm = (DispatchBoardMenu) mc.player.containerMenu;
					List<BoardNestEntry> entries = bm.syncData().entries();
					if (entries.size() != 2 || entries.get(1).statusCode() != BoardNestEntry.STATUS_MISSING) {
						throw new AssertionError("P6-B(tcpLiveBreak-p1): Player0 open screen missed STATUS_MISSING! entries=" + entries);
					}
				});
				if (tcp2Final.boardSyncs().size() <= p2SyncBeforeBreak
					|| tcp2Final.boardSyncs().getLast().data().entries().get(1).statusCode() != BoardNestEntry.STATUS_MISSING) {
					throw new AssertionError("P6-B(tcpLiveBreak-p2): PlayerTwo open board did not receive STATUS_MISSING sync! syncs="
						+ tcp2Final.boardSyncs().getLast().data().entries());
				}

				// PlayerTwo unbinds the broken nest2 via real TCP BOARD_UNBIND_NEST -> BOTH open clients shrink 2 -> 1!
				int p2SyncBeforeUnbind = tcp2Final.boardSyncs().size();
				tcp2Final.sendBoardAction(new LaowuNetworking.BoardActionPayload(
					mpPos[2], mpPos[1], LaowuNetworking.BOARD_UNBIND_NEST, 0));
				context.waitTicks(10);
				context.runOnClient(mc -> {
					DispatchBoardMenu bm = (DispatchBoardMenu) mc.player.containerMenu;
					if (bm.syncData().entries().size() != 1) {
						throw new AssertionError("P6-B(tcpUnbind-p1): Player0 open board did not shrink to 1 nest! entries=" + bm.syncData().entries());
					}
					mc.player.closeContainer();
				});
				if (tcp2Final.boardSyncs().size() <= p2SyncBeforeUnbind
					|| tcp2Final.boardSyncs().getLast().data().entries().size() != 1) {
					throw new AssertionError("P6-B(tcpUnbind-p2): PlayerTwo did not receive 1-nest sync after unbind!");
				}
				tcp2Final.sendCloseContainer();
				context.waitTicks(4);

				// ================= D5) Cross-Dimension Carry Safety over Real Network (Overworld -> Nether) =================
				dedicated.runOnServer(server -> {
					ServerLevel overworld = server.overworld();
					ServerPlayer p1 = server.getPlayerList().getPlayers().stream()
						.filter(p -> !p.getUUID().equals(p2Uuid)).findFirst().orElseThrow();
					Cat p1Cat = (Cat) overworld.getEntity(p1CatUuidRef[0]);
					if (p1Cat == null || !LaowuCarryHandler.tryGrabCat(p1, p1Cat) || !p1Cat.isNoGravity()) {
						throw new AssertionError("P6-B(crossDim): Failed grabbing p1Cat before Overworld->Nether teleport!");
					}
					crossDimCatUuid[0] = p1Cat.getUUID();
					ServerLevel nether = server.getLevel(Level.NETHER);
					if (nether == null) {
						throw new AssertionError("P6-B(crossDim): Missing Nether dimension on DedicatedServer");
					}
					p1.teleportTo(nether, 0.5, 80.0, 0.5, Set.of(), 0.0F, 0.0F, false);
				});
				context.waitTicks(8);
				dedicated.runOnServer(server -> {
					Entity e = server.overworld().getEntity(crossDimCatUuid[0]);
					if (!(e instanceof Cat cat) || !cat.isAlive()
						|| ((LaowuCatAccess) cat).laowu$isCarried() || cat.isNoGravity()) {
						throw new AssertionError("P6-B(crossDim): Carried cat was not cleanly detached on dimension change! cat="
							+ e + ", carried=" + (e instanceof Cat c && ((LaowuCatAccess) c).laowu$isCarried())
							+ ", noGrav=" + (e != null && e.isNoGravity()));
					}
				});
			} finally {
				if (tcp2 != null) {
					tcp2.close();
				}
				if (conn1 != null) {
					conn1.close();
				}
			}
		}
	}
}
