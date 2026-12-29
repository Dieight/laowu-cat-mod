package com.laowu.test;

import com.laowu.LaowuBlocksAndItems;
import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.client.gui.CatNestScreen;
import com.laowu.expedition.ExpeditionTerrain;
import com.laowu.nest.CatNestBlock;
import com.laowu.nest.CatNestBlockEntity;
import com.laowu.nest.CatNestState;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * End-to-end Minecraft 26.4.1 ClientGameTest verifying:
 * 1) Hidden Laowu value persistence + airplane-ear arched-back hiss animation & particle VFX
 * 2) Cat combat paw-swipe / pounce engagement against hostile mobs
 * 3) Cat Nest expedition dispatch (food consumption, non-consumed ConvertTable keepsake, 3D backpack walk-off)
 * 4) Full expedition completion, safe cat restoration, WorldlyContainer hopper/rod rules, diary BookContent & GUI screen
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

				// Flatten a clean 11x11 oak/grass terrace at base.y - 1 and clear air above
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

			// Point camera neatly at cat + nest and capture peak hiss posture!
			context.runOnClient(client -> {
				if (client.player != null) {
					client.player.setYRot(-4.0F);
					client.player.setXRot(22.0F);
				}
			});
			// Verify /laowu command suite works cleanly in 26.4.1 as a player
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
				zombie.setNoAi(true); // Hold still so camera frames the cat-slap cleanly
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
				// Clear any zombie drops so the showcase stage stays clean
				ServerLevel level = server.overworld();
				level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
					new net.minecraft.world.phys.AABB(origin).inflate(8.0)).forEach(net.minecraft.world.entity.Entity::discard);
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

				// Verify WorldlyContainer hopper/ConvertTable connection-rod contract before dispatch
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
			// Verify /laowu command suite works cleanly in 26.4.1 as a player
			singleplayer.getServer().runCommand("execute as @p at @p run laowu set 92");
			singleplayer.getServer().runCommand("execute as @p at @p run laowu get");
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

			// ==================== SCENE 4: Complete Expedition, Verify Loot/Diary/Return & Open GUI ====================
			singleplayer.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				ServerLevel level = (ServerLevel) player.level();
				CatNestBlockEntity nest = (CatNestBlockEntity) level.getBlockEntity(nestPos);
				if (nest == null || !nest.forceCompleteNow()) {
					throw new AssertionError("Failed to complete active expedition");
				}
				// Verify keepsake was NOT consumed
				if (!nest.getItem(CatNestBlockEntity.SLOT_KEEPSAKE).is(Items.PINK_TULIP)) {
					throw new AssertionError("Keepsake in slot 1 must not be consumed");
				}
				// Verify food consumed exactly 1 (2 -> 1 remaining)
				if (nest.getItem(CatNestBlockEntity.SLOT_FOOD).getCount() != 1) {
					throw new AssertionError("Expected 1 cooked_salmon remaining after consuming 1");
				}
				// Verify loot slots contain materials + readable Expedition Diary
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

				// Open GUI on player for visual verification!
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
			// Step returned cat just beside the nest so the 3D loot bundle inside the nest is clearly visible!
			singleplayer.getServer().runOnServer(server -> {
				ServerLevel level = server.overworld();
				level.getEntitiesOfClass(Cat.class, new net.minecraft.world.phys.AABB(nestPos).inflate(4.0))
					.forEach(c -> {
						c.setPos(nestPos.getX() - 0.65, nestPos.getY(), nestPos.getZ() + 0.35);
						c.setYRot(165.0F);
						c.setYHeadRot(165.0F);
						c.setYBodyRot(165.0F);
					});
			});
			context.waitTicks(6);
			context.takeScreenshot(TestScreenshotOptions.of("05_cat_nest_ready_and_returned_cat").withSize(1280, 720));

			// ==================== OPTIONAL LIVE FARMER'S DELIGHT CHECK ====================
			if (com.laowu.expedition.ConvertTableCompat.isFarmersDelightLoaded()) {
				singleplayer.getServer().runOnServer(server -> {
					var grilledSalmonOpt = com.laowu.expedition.ConvertTableCompat.resolveItem("farmersdelight:grilled_salmon");
					var dogFoodOpt = com.laowu.expedition.ConvertTableCompat.resolveItem("farmersdelight:dog_food");
					if (grilledSalmonOpt.isEmpty() || dogFoodOpt.isEmpty()) {
						throw new AssertionError("Farmer's Delight loaded but expected food items missing from registry");
					}
					ItemStack salmonDish = new ItemStack(grilledSalmonOpt.get(), 1);
					ItemStack dogFood = new ItemStack(dogFoodOpt.get(), 1);
					var salmonEff = com.laowu.expedition.FoodBonusRegistry.resolve(salmonDish);
					var dogEff = com.laowu.expedition.FoodBonusRegistry.resolve(dogFood);
					if (!salmonEff.farmersDelightSpecial() || salmonEff.favoredTerrain() != ExpeditionTerrain.WATERSIDE) {
						throw new AssertionError("Expected grilled_salmon to resolve as Waterside FD feast");
					}
					if (!dogEff.provokeFood() || dogEff.laowuDelta() < 15) {
						throw new AssertionError("Expected dog_food to resolve as high-XM provoke food");
					}
				});
			}
		}
	}
}
