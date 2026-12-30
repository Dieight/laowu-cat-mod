package com.laowu.expedition;

import com.laowu.LaowuMod;
import com.laowu.cat.LaowuTemperament;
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

		// 1) Core terrain rolls (balanced base 1..2 + food bonusRolls + favored terrain bonus)
		int baseRolls = 1 + random.nextInt(2) + food.effectiveBonusRolls(terrain);
		for (int i = 0; i < baseRolls; i++) {
			pickWeighted(terrainCfg.common(), random).ifPresent(rawDrops::add);
		}

		// 2) Roadside curiosity roll (balanced single chance scaled gently by food rare bonus)
		if (random.nextFloat() < Math.min(0.90F, 0.65F + food.effectiveRareBonus(terrain) * 0.40F)) {
			pickWeighted(data.roadsideCurios(), random).ifPresent(rawDrops::add);
		}

		// 3) Rare terrain find roll (toned down for healthy survival progression)
		float rareChance = 0.10F + food.effectiveRareBonus(terrain) * 0.75F + LaowuTemperament.expeditionRareBonus(laowuValue);
		boolean gotRare = false;
		if (random.nextFloat() < Math.min(0.55F, rareChance)) {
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

		// 6) Build vivid feline roadside diary events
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
