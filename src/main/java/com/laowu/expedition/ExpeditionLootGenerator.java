package com.laowu.expedition;

import com.laowu.LaowuMod;
import com.laowu.cat.LaowuTemperament;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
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
 * and ConvertTable Frost v0.5 catalysts/slates for a returning cat expedition.
 */
public final class ExpeditionLootGenerator {
	public record LootEntry(String itemId, int minCount, int maxCount, int weight) {
	}

	public record ExpeditionOutcome(
		List<ItemStack> loot,
		List<String> diaryEvents,
		boolean foundConvertTableCurio,
		int laowuDeltaApplied
	) {
	}

	private static final Map<ExpeditionTerrain, List<LootEntry>> COMMON_POOLS = new EnumMap<>(ExpeditionTerrain.class);
	private static final Map<ExpeditionTerrain, List<LootEntry>> RARE_POOLS = new EnumMap<>(ExpeditionTerrain.class);
	private static final List<LootEntry> ROADSIDE_CURIOS = List.of(
		new LootEntry("minecraft:string", 2, 5, 16),
		new LootEntry("minecraft:feather", 2, 5, 14),
		new LootEntry("minecraft:rabbit_foot", 1, 1, 6),
		new LootEntry("minecraft:phantom_membrane", 1, 2, 5),
		new LootEntry("minecraft:emerald", 1, 3, 7),
		new LootEntry("minecraft:name_tag", 1, 1, 3),
		new LootEntry("minecraft:amethyst_shard", 2, 5, 8),
		new LootEntry("minecraft:bone", 2, 5, 12),
		new LootEntry("minecraft:leather", 1, 3, 10),
		new LootEntry("minecraft:slime_ball", 1, 3, 6)
	);

	static {
		// 1) Lowland (mirrors ConvertTable low: plains, forest, taiga, jungle, pale_garden, dappled_forest, dryland)
		COMMON_POOLS.put(ExpeditionTerrain.LOWLAND, List.of(
			new LootEntry("minecraft:oak_sapling", 2, 4, 12),
			new LootEntry("minecraft:birch_sapling", 2, 4, 10),
			new LootEntry("minecraft:spruce_sapling", 2, 4, 10),
			new LootEntry("minecraft:dark_oak_sapling", 2, 4, 8),
			new LootEntry("minecraft:cherry_sapling", 1, 2, 5),
			new LootEntry("minecraft:pale_oak_sapling", 1, 3, 6),
			new LootEntry("minecraft:poplar_sapling", 1, 3, 6),       // MC 26.4.1 dappled_forest
			new LootEntry("minecraft:shelf_mushroom", 1, 3, 6),       // MC 26.4.1 dappled_forest
			new LootEntry("minecraft:bamboo", 4, 10, 10),
			new LootEntry("minecraft:cocoa_beans", 2, 5, 8),
			new LootEntry("minecraft:sweet_berries", 3, 8, 10),
			new LootEntry("minecraft:brown_mushroom", 2, 5, 9),
			new LootEntry("minecraft:honeycomb", 1, 3, 7),
			new LootEntry("minecraft:cactus", 2, 5, 7),
			new LootEntry("minecraft:terracotta", 4, 10, 7)
		));
		RARE_POOLS.put(ExpeditionTerrain.LOWLAND, List.of(
			new LootEntry("minecraft:pale_moss_block", 2, 5, 10),
			new LootEntry("minecraft:closed_eyeblossom", 1, 2, 7),
			new LootEntry("minecraft:sniffer_egg", 1, 1, 2),
			new LootEntry("minecraft:golden_apple", 1, 1, 6),
			new LootEntry("minecraft:saddle", 1, 1, 5),
			new LootEntry("minecraft:honey_bottle", 1, 2, 9)
		));

		// 2) Highland (mirrors ConvertTable high: ridge, summit, cherry bloom, icy peaks)
		COMMON_POOLS.put(ExpeditionTerrain.HIGHLAND, List.of(
			new LootEntry("minecraft:calcite", 4, 10, 12),
			new LootEntry("minecraft:snow_block", 4, 8, 10),
			new LootEntry("minecraft:packed_ice", 3, 8, 10),
			new LootEntry("minecraft:icicle", 2, 5, 9),               // MC 26.4.1 Deep Freeze
			new LootEntry("minecraft:ice_crystal", 1, 3, 7),          // MC 26.4.1 Deep Freeze
			new LootEntry("minecraft:cherry_sapling", 1, 3, 9),
			new LootEntry("minecraft:pink_petals", 3, 8, 9),
			new LootEntry("minecraft:flint", 3, 7, 9),
			new LootEntry("minecraft:raw_iron", 2, 6, 10),
			new LootEntry("minecraft:coal", 4, 10, 10),
			new LootEntry("minecraft:white_wool", 2, 5, 8)
		));
		RARE_POOLS.put(ExpeditionTerrain.HIGHLAND, List.of(
			new LootEntry("minecraft:blue_ice", 2, 5, 12),
			new LootEntry("minecraft:emerald", 2, 5, 12),
			new LootEntry("minecraft:powder_snow_bucket", 1, 1, 6),
			new LootEntry("minecraft:goat_horn", 1, 1, 5),
			new LootEntry("minecraft:diamond", 1, 2, 5)
		));

		// 3) Waterside (mirrors ConvertTable water: river, swamp, mangrove, oceans, coral, mushroom island)
		COMMON_POOLS.put(ExpeditionTerrain.WATERSIDE, List.of(
			new LootEntry("minecraft:clay_ball", 6, 14, 12),
			new LootEntry("minecraft:kelp", 6, 12, 11),
			new LootEntry("minecraft:sugar_cane", 4, 9, 10),
			new LootEntry("minecraft:lily_pad", 2, 5, 9),
			new LootEntry("minecraft:mangrove_propagule", 1, 3, 9),
			new LootEntry("minecraft:mud", 4, 10, 9),
			new LootEntry("minecraft:ink_sac", 2, 6, 9),
			new LootEntry("minecraft:prismarine_shard", 2, 5, 8),
			new LootEntry("minecraft:sea_pickle", 2, 5, 8),
			new LootEntry("minecraft:cod", 2, 5, 10),
			new LootEntry("minecraft:salmon", 2, 5, 10),
			new LootEntry("minecraft:red_mushroom", 2, 5, 7)
		));
		RARE_POOLS.put(ExpeditionTerrain.WATERSIDE, List.of(
			new LootEntry("minecraft:nautilus_shell", 1, 2, 10),
			new LootEntry("minecraft:sponge", 1, 1, 5),
			new LootEntry("minecraft:mycelium", 2, 4, 8),
			new LootEntry("minecraft:glow_ink_sac", 2, 5, 10),
			new LootEntry("minecraft:heart_of_the_sea", 1, 1, 2),
			new LootEntry("minecraft:tube_coral_block", 2, 4, 9)
		));

		// 4) Cavern (mirrors ConvertTable cave: lush, dripstone, sulfur_caves, ice_caves, deep_dark)
		COMMON_POOLS.put(ExpeditionTerrain.CAVERN, List.of(
			new LootEntry("minecraft:moss_block", 4, 9, 11),
			new LootEntry("minecraft:glow_berries", 3, 7, 10),
			new LootEntry("minecraft:pointed_dripstone", 3, 8, 10),
			new LootEntry("minecraft:amethyst_shard", 3, 8, 11),
			new LootEntry("minecraft:raw_copper", 4, 10, 10),
			new LootEntry("minecraft:raw_iron", 3, 7, 10),
			new LootEntry("minecraft:redstone", 5, 12, 10),
			new LootEntry("minecraft:lapis_lazuli", 4, 9, 9),
			new LootEntry("minecraft:sulfur", 2, 5, 8),               // MC 26.4.1 sulfur_caves
			new LootEntry("minecraft:cinnabar", 1, 3, 7),             // MC 26.4.1 sulfur_caves
			new LootEntry("minecraft:ice_crystal", 1, 3, 8),          // MC 26.4.1 ice_caves
			new LootEntry("minecraft:sculk", 3, 7, 7)
		));
		RARE_POOLS.put(ExpeditionTerrain.CAVERN, List.of(
			new LootEntry("minecraft:raw_gold", 3, 7, 12),
			new LootEntry("minecraft:diamond", 1, 3, 8),
			new LootEntry("minecraft:spore_blossom", 1, 2, 9),
			new LootEntry("minecraft:echo_shard", 1, 2, 6),
			new LootEntry("minecraft:small_dripleaf", 2, 4, 9)
		));

		// 5) Nether (black_gold table synergy: gold nuggets, blackstone, blaze, quartz)
		COMMON_POOLS.put(ExpeditionTerrain.NETHER, List.of(
			new LootEntry("minecraft:quartz", 6, 14, 13),
			new LootEntry("minecraft:glowstone_dust", 4, 10, 11),
			new LootEntry("minecraft:gold_nugget", 8, 18, 12),
			new LootEntry("minecraft:blackstone", 6, 14, 11),
			new LootEntry("minecraft:magma_cream", 2, 4, 9),
			new LootEntry("minecraft:nether_wart", 3, 7, 10),
			new LootEntry("minecraft:crimson_fungus", 2, 5, 8),
			new LootEntry("minecraft:warped_fungus", 2, 5, 8),
			new LootEntry("minecraft:basalt", 6, 12, 9)
		));
		RARE_POOLS.put(ExpeditionTerrain.NETHER, List.of(
			new LootEntry("minecraft:blaze_rod", 1, 3, 12),
			new LootEntry("minecraft:ghast_tear", 1, 2, 9),
			new LootEntry("minecraft:crying_obsidian", 2, 4, 10),
			new LootEntry("minecraft:gold_ingot", 2, 5, 11),
			new LootEntry("minecraft:ancient_debris", 1, 1, 2)
		));

		// 6) The End (end conversion table synergy: chorus fruit, pearls, purpur, shulker)
		COMMON_POOLS.put(ExpeditionTerrain.THE_END, List.of(
			new LootEntry("minecraft:chorus_fruit", 4, 10, 15),
			new LootEntry("minecraft:ender_pearl", 2, 5, 13),
			new LootEntry("minecraft:end_stone", 6, 14, 11),
			new LootEntry("minecraft:popped_chorus_fruit", 4, 9, 10),
			new LootEntry("minecraft:chorus_flower", 1, 2, 7)
		));
		RARE_POOLS.put(ExpeditionTerrain.THE_END, List.of(
			new LootEntry("minecraft:shulker_shell", 1, 2, 10),
			new LootEntry("minecraft:phantom_membrane", 2, 4, 9),
			new LootEntry("minecraft:diamond", 1, 3, 8),
			new LootEntry("minecraft:dragon_breath", 1, 2, 6),
			new LootEntry("minecraft:end_rod", 2, 4, 9)
		));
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
		List<ItemStack> rawDrops = new ArrayList<>();
		List<String> events = new ArrayList<>();

		// 1) Core terrain rolls (base 2..3 + food bonusRolls + favored terrain bonus)
		int baseRolls = 2 + random.nextInt(2) + food.effectiveBonusRolls(terrain);
		List<LootEntry> commonPool = COMMON_POOLS.getOrDefault(terrain, List.of());
		for (int i = 0; i < baseRolls; i++) {
			pickWeighted(commonPool, random).ifPresent(rawDrops::add);
		}

		// 2) Roadside curiosity roll (always 1, extra chance with higher Laowu or food)
		pickWeighted(ROADSIDE_CURIOS, random).ifPresent(rawDrops::add);
		if (random.nextFloat() < 0.35F + food.effectiveRareBonus(terrain) * 0.5F) {
			pickWeighted(ROADSIDE_CURIOS, random).ifPresent(rawDrops::add);
		}

		// 3) Rare terrain find roll
		float rareChance = 0.22F + food.effectiveRareBonus(terrain) + LaowuTemperament.expeditionRareBonus(laowuValue);
		boolean gotRare = false;
		if (random.nextFloat() < Math.min(0.92F, rareChance)) {
			Optional<ItemStack> rare = pickWeighted(RARE_POOLS.getOrDefault(terrain, List.of()), random);
			if (rare.isPresent()) {
				rawDrops.add(rare.get());
				gotRare = true;
			}
		}

		// 4) Optional Farmer's Delight wild-crop souvenir when Farmer's Delight is installed
		if (ConvertTableCompat.isFarmersDelightLoaded() && terrain == ExpeditionTerrain.LOWLAND && random.nextFloat() < 0.38F) {
			List<String> fdSeeds = List.of(
				"farmersdelight:tomato_seeds", "farmersdelight:cabbage_seeds",
				"farmersdelight:onion", "farmersdelight:rice"
			);
			String pick = fdSeeds.get(random.nextInt(fdSeeds.size()));
			ConvertTableCompat.resolveItem(pick).ifPresent(item -> rawDrops.add(new ItemStack(item, 1 + random.nextInt(2))));
		}

		// 5) ConvertTable Frost v0.5 soft integration:
		//    - Always allow biome catalyst sample search on Overworld landforms (gives targeted materials even standalone,
		//      and extra resonant catalyst roll when ConvertTable is installed!)
		boolean convertLoaded = ConvertTableCompat.isConvertTableLoaded();
		boolean resonantKeepsake = keepsake != null && ConvertTableCompat.isResonantKeepsake(keepsake, terrain);
		if (terrain.hasConvertTableBiosphere() && (convertLoaded || resonantKeepsake)) {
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

		// 6) Build vivid feline roadside diary events based on food, hidden Laowu value, terrain, and loot!
		if (food.provokeFood()) {
			events.add("出发前被塞了奇怪的干粮，气得一路炸毛飞机耳狂奔，连路过的怪物都绕道走喵！");
		} else if (food.farmersDelightSpecial()) {
			events.add("吃饱了香喷喷的农夫乐事大餐，毛发光亮、干劲十足，一路哼着呼噜小调踏上旅程。");
		} else {
			events.add("舔干净嘴边的干粮渣，甩甩尾巴背起蓝白小包袱溜出了门。");
		}

		if (laowuValue >= 75) {
			events.add(switch (terrain) {
				case NETHER -> "在岩浆湖边跟一只猪灵对视三秒，抢先大声哈气把对方震退，顺爪捞走一把闪亮战利品！";
				case THE_END -> "对着末影人狂扇三记猫猫连拍，趁它瞬移逃跑时把地上的紫颂果塞满包袱。";
				case CAVERN -> "幽暗洞穴里听见僵尸脚步声，弓背炸毛一通输出，顺便刨出好几块亮晶晶的矿石。";
				default -> "半路撞见鬼鬼祟祟的苦力怕，当场飞机耳超凶哈气，把它吓得一溜烟躲进草丛喵！";
			});
		} else if (laowuValue >= 40) {
			events.add("在" + terrainShortName(terrain) + "巡逻了一圈，对可疑的动静低吼示警，顺手扒拉了不少特产材料。");
		} else {
			events.add("在" + terrainShortName(terrain) + "晒了会儿太阳，软乎乎蹭了蹭路过的生物，竟然讨到了意外小礼物喵~");
		}

		if (foundConvertCurio) {
			events.add("循着雪线微弱的灵息指引，在石缝中刨出了一件与转换台生态共鸣的珍稀石板/凝晶！");
		} else if (gotRare) {
			events.add("钻进一处隐蔽角落刨土，尾巴尖扫到了罕见宝物，得意地昂着头全塞进了小包袱！");
		}

		// Merge identical simple stacks cleanly
		List<ItemStack> merged = mergeStacks(rawDrops);
		int laowuDelta = food.laowuDelta() + (terrain == ExpeditionTerrain.NETHER || terrain == ExpeditionTerrain.THE_END ? 3 : 1);
		return new ExpeditionOutcome(merged, events, foundConvertCurio, laowuDelta);
	}

	private static String terrainShortName(ExpeditionTerrain terrain) {
		return switch (terrain) {
			case LOWLAND -> "沃野林径";
			case HIGHLAND -> "雪巅霜岭";
			case WATERSIDE -> "潮汐水岸";
			case CAVERN -> "幽渊矿窟";
			case NETHER -> "炽焰下界";
			case THE_END -> "虚空末地";
		};
	}

	private static Optional<ItemStack> pickWeighted(List<LootEntry> entries, RandomSource random) {
		List<LootEntry> valid = new ArrayList<>();
		int totalWeight = 0;
		for (LootEntry entry : entries) {
			Identifier id = Identifier.tryParse(entry.itemId());
			if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
				valid.add(entry);
				totalWeight += entry.weight();
			}
		}
		if (valid.isEmpty() || totalWeight <= 0) {
			return Optional.empty();
		}
		int roll = random.nextInt(totalWeight);
		for (LootEntry entry : valid) {
			roll -= entry.weight();
			if (roll < 0) {
				Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(entry.itemId()));
				if (item == Items.AIR) {
					return Optional.empty();
				}
				int count = entry.minCount() + random.nextInt(Math.max(1, entry.maxCount() - entry.minCount() + 1));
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
