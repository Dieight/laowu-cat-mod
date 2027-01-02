package com.laowu.expedition;

import com.laowu.LaowuMod;
import com.laowu.cat.LaowuTemperament;
import com.laowu.config.LaowuConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Generates terrain-accurate materials, roadside curiosities, Farmer's Delight harvest bonuses,
 * and ConvertTable Frost v0.5 catalysts/slates from datapack-loaded tables in {@link ExpeditionDataManager}.
 */
public final class ExpeditionLootGenerator {
	public record ExpeditionOutcome(
		List<ItemStack> loot,
		List<String> diaryEvents,
		boolean foundConvertTableCurio,
		int laowuDeltaApplied
	) {
	}

	private ExpeditionLootGenerator() {
	}

	public static ExpeditionOutcome generate(
		ExpeditionTerrain terrain,
		FoodEffect food,
		int laowuValue,
		@Nullable ItemStack keepsake,
		RandomSource random
	) {
		ExpeditionDataManager.DataSnapshot data = ExpeditionDataManager.current();
		ExpeditionDataManager.TerrainLootConfig terrainCfg = data.terrainConfig(terrain);
		List<ItemStack> rawDrops = new ArrayList<>();
		List<String> events = new ArrayList<>();

		// 1) Core terrain rolls (balanced base 1..2 + food bonusRolls + favored terrain bonus, scaled by config)
		float lootMult = LaowuConfig.get().expeditionLootMultiplier();
		int rawBaseRolls = 1 + random.nextInt(2) + food.effectiveBonusRolls(terrain);
		int baseRolls = Math.max(1, Math.round(rawBaseRolls * lootMult));
		for (int i = 0; i < baseRolls; i++) {
			pickWeighted(terrainCfg.common(), random).ifPresent(rawDrops::add);
		}

		// 2) Roadside curiosity roll (balanced single chance scaled gently by food rare bonus & config)
		if (random.nextFloat() < Math.min(0.95F, (0.65F + food.effectiveRareBonus(terrain) * 0.40F) * Math.min(1.5F, lootMult))) {
			pickWeighted(data.roadsideCurios(), random).ifPresent(rawDrops::add);
		}

		// 3) Rare terrain find roll (toned down for healthy survival progression)
		float rareChance = (0.10F + food.effectiveRareBonus(terrain) * 0.75F + LaowuTemperament.expeditionRareBonus(laowuValue))
			* Math.min(1.6F, lootMult);
		boolean gotRare = false;
		if (random.nextFloat() < Math.min(0.65F, rareChance)) {
			Optional<ItemStack> rare = pickWeighted(terrainCfg.rare(), random);
			if (rare.isPresent()) {
				rawDrops.add(rare.get());
				gotRare = true;
			}
		}

		// 4) Optional Farmer's Delight wild-crop souvenir when Farmer's Delight is installed
		if (ConvertTableCompat.isFarmersDelightLoaded()
			&& !terrainCfg.farmersDelightBonus().isEmpty()
			&& random.nextFloat() < 0.24F) {
			pickWeighted(terrainCfg.farmersDelightBonus(), random).ifPresent(rawDrops::add);
		}

		// 5) ConvertTable Frost v0.5 soft integration (100% datapack-driven)
		boolean convertLoaded = ConvertTableCompat.isConvertTableLoaded();
		boolean resonantKeepsake = keepsake != null && ConvertTableCompat.isResonantKeepsake(keepsake, terrain);
		if (!ConvertTableCompat.biomeRecordsFor(terrain).isEmpty() && (convertLoaded || resonantKeepsake)) {
			ConvertTableCompat.rollBiosphereCatalyst(terrain, random, keepsake).ifPresent(rawDrops::add);
		}

		boolean foundConvertCurio = false;
		Optional<ItemStack> curio = ConvertTableCompat.rollConvertTableCurio(
			terrain, random, food.effectiveRareBonus(terrain), laowuValue, keepsake
		);
		if (curio.isPresent()) {
			rawDrops.add(curio.get());
			foundConvertCurio = true;
		}

		// 6) Build fully localizable feline roadside diary event keys (rendered per-client language!)
		if (food.provokeFood()) {
			events.add("laowu.diary.event.food_provoke");
		} else if (food.farmersDelightSpecial()) {
			events.add("laowu.diary.event.food_delight");
		} else if ("laowu:catnip_treat".equals(food.foodId())) {
			events.add("laowu.diary.event.food_catnip");
		} else {
			events.add("laowu.diary.event.food_normal");
		}

		if (laowuValue >= 75) {
			events.add(switch (terrain) {
				case NETHER -> "laowu.diary.event.high_xm_nether";
				case THE_END -> "laowu.diary.event.high_xm_end";
				case CAVERN -> "laowu.diary.event.high_xm_cavern";
				default -> "laowu.diary.event.high_xm_overworld";
			});
		} else if (laowuValue >= 40) {
			events.add("laowu.diary.event.mid_xm|" + terrain.titleTranslationKey());
		} else {
			events.add("laowu.diary.event.gentle_xm|" + terrain.titleTranslationKey());
		}

		if (foundConvertCurio) {
			events.add("laowu.diary.event.ct_curio");
		} else if (gotRare) {
			events.add("laowu.diary.event.rare_find");
		}

		List<ItemStack> merged = mergeStacks(rawDrops);
		int laowuDelta = food.laowuDelta() + (terrain == ExpeditionTerrain.NETHER || terrain == ExpeditionTerrain.THE_END ? 3 : 1);
		return new ExpeditionOutcome(merged, events, foundConvertCurio, laowuDelta);
	}

	private static Optional<ItemStack> pickWeighted(List<ExpeditionDataManager.LootEntry> entries, RandomSource random) {
		List<ExpeditionDataManager.LootEntry> valid = new ArrayList<>();
		int totalWeight = 0;
		for (ExpeditionDataManager.LootEntry entry : entries) {
			Identifier id = Identifier.tryParse(entry.itemId());
			if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
				Item item = BuiltInRegistries.ITEM.getValue(id);
				if (item != Items.AIR) {
					valid.add(entry);
					totalWeight += entry.weight();
				}
			}
		}
		if (valid.isEmpty() || totalWeight <= 0) {
			return Optional.empty();
		}
		int roll = random.nextInt(totalWeight);
		for (ExpeditionDataManager.LootEntry entry : valid) {
			roll -= entry.weight();
			if (roll < 0) {
				Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(entry.itemId()));
				if (item == Items.AIR) {
					return Optional.empty();
				}
				int rawCount = entry.minCount() + random.nextInt(Math.max(1, entry.maxCount() - entry.minCount() + 1));
				int count = Math.min(item.getDefaultMaxStackSize(), Math.max(1, rawCount));
				return Optional.of(new ItemStack(item, count));
			}
		}
		return Optional.empty();
	}

	private static List<ItemStack> mergeStacks(List<ItemStack> input) {
		List<ItemStack> out = new ArrayList<>();
		for (ItemStack stack : input) {
			if (stack.isEmpty()) continue;
			ItemStack remaining = stack.copy();
			for (ItemStack existing : out) {
				if (ItemStack.isSameItemSameComponents(existing, remaining) && existing.getCount() < existing.getMaxStackSize()) {
					int move = Math.min(remaining.getCount(), existing.getMaxStackSize() - existing.getCount());
					existing.grow(move);
					remaining.shrink(move);
					if (remaining.isEmpty()) break;
				}
			}
			if (!remaining.isEmpty()) {
				out.add(remaining);
			}
		}
		if (out.isEmpty()) {
			LaowuMod.LOGGER.debug("Fallback expedition loot triggered");
			out.add(new ItemStack(Items.STRING, 2));
		}
		return out;
	}
}
