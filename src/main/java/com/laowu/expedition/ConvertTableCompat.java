package com.laowu.expedition;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Optional, 100% datapack-driven soft integration with ConvertTable (0.3.3 / 0.4.x / Frost v0.5).
 * Reads all 57 biosphere biome-catalyst-slate mappings and balance caps from
 * {@code data/laowu/laowu_expeditions/convert_table_frost.json} via {@link ExpeditionDataManager}.
 * Zero hard class dependencies: gracefully degrades when ConvertTable or any item ID is absent.
 */
public final class ConvertTableCompat {
	public static final String MOD_ID = "convert_table";

	private ConvertTableCompat() {
	}

	public static boolean isConvertTableLoaded() {
		try {
			return FabricLoader.getInstance().isModLoaded(MOD_ID);
		} catch (Throwable ignored) {
			return false;
		}
	}

	public static boolean isFarmersDelightLoaded() {
		try {
			return FabricLoader.getInstance().isModLoaded("farmersdelight");
		} catch (Throwable ignored) {
			return false;
		}
	}

	public static ExpeditionDataManager.FrostConfig config() {
		return ExpeditionDataManager.current().frost();
	}

	public static List<ExpeditionDataManager.BiomeCatalystRecord> biomeRecordsFor(ExpeditionTerrain terrain) {
		return config().biomesFor(terrain);
	}

	public static List<String> catalystsFor(ExpeditionTerrain terrain) {
		return config().distinctCatalystsFor(terrain);
	}

	public static List<String> slatesFor(ExpeditionTerrain terrain) {
		return config().distinctSlateIdsFor(terrain);
	}

	/**
	 * Returns true if the given non-consumed keepsake item resonates with ConvertTable Frost v0.5
	 * (either a configured ConvertTable artifact/slate or a recognized biome catalyst for this terrain).
	 */
	public static boolean isResonantKeepsake(ItemStack stack, ExpeditionTerrain terrain) {
		if (stack.isEmpty()) {
			return false;
		}
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		return isResonantKeepsakeId(id, terrain);
	}

	public static boolean isResonantKeepsakeId(String itemId, ExpeditionTerrain terrain) {
		if (itemId == null || itemId.isEmpty()) {
			return false;
		}
		ExpeditionDataManager.FrostConfig cfg = config();
		return cfg.resonantKeepsakes().contains(itemId) || cfg.distinctCatalystsFor(terrain).contains(itemId);
	}

	public static boolean isConvertTableArtifactId(String itemId) {
		return itemId != null && config().resonantKeepsakes().contains(itemId);
	}

	/**
	 * Computes the balanced probability (capped by {@code max_slate_chance}) of discovering a ConvertTable slate.
	 * Requires quality rations ({@code effectiveRareBonus >= min_rare_bonus_for_curio}) or a ConvertTable artifact keepsake.
	 */
	public static float computeSlateChance(
		ExpeditionTerrain terrain,
		float effectiveRareBonus,
		int laowuValue,
		boolean artifactResonance
	) {
		ExpeditionDataManager.FrostConfig cfg = config();
		if (cfg.biomesFor(terrain).isEmpty()) {
			return 0.0F;
		}
		if (effectiveRareBonus < cfg.minRareBonusForCurio() && !artifactResonance) {
			return 0.0F;
		}
		float base = cfg.baseSlateChance()
			+ effectiveRareBonus * cfg.slateRareScale()
			+ (laowuValue / 100.0F) * cfg.slateLaowuScale();
		if (artifactResonance) {
			base += cfg.artifactResonanceBonus();
		}
		return Math.min(cfg.maxSlateChance(), Math.max(0.0F, base));
	}

	/**
	 * Picks which slate item ID would be awarded for a given terrain, keepsake ID, and random roll.
	 * - If keepsake is a slate valid in this terrain, selects that slate.
	 * - Else if keepsake matches one or more Frost biome catalysts in this terrain (e.g. cactus -> rock, fern -> wood,
	 *   andesite -> rock, water_bucket -> rock), selects that exact biome's slate family!
	 * - Else selects across all biome records configured for this terrain so every valid family can be drawn.
	 */
	public static Optional<String> selectSlateIdForTerrain(
		ExpeditionTerrain terrain,
		String keepsakeId,
		RandomSource random
	) {
		ExpeditionDataManager.FrostConfig cfg = config();
		List<String> allTerrainSlates = cfg.distinctSlateIdsFor(terrain);
		if (allTerrainSlates.isEmpty()) {
			return Optional.empty();
		}
		if (keepsakeId != null && !keepsakeId.isEmpty()) {
			if (allTerrainSlates.contains(keepsakeId)) {
				return Optional.of(keepsakeId);
			}
			List<String> catalystMatched = cfg.matchingSlateIdsForCatalyst(terrain, keepsakeId);
			if (!catalystMatched.isEmpty()) {
				return Optional.of(catalystMatched.get(random.nextInt(catalystMatched.size())));
			}
		}
		// Weight by the actual 57-biome records in this terrain (every configured family has positive probability)
		List<ExpeditionDataManager.BiomeCatalystRecord> records = cfg.biomesFor(terrain);
		List<String> candidates = new ArrayList<>();
		for (ExpeditionDataManager.BiomeCatalystRecord rec : records) {
			String slateId = cfg.slatesByFamily().get(rec.slateFamily());
			if (slateId != null && !slateId.isBlank()) {
				candidates.add(slateId);
			}
		}
		if (candidates.isEmpty()) {
			return Optional.empty();
		}
		return Optional.of(candidates.get(random.nextInt(candidates.size())));
	}

	/**
	 * Rolls a single optional ConvertTable slate (or Terroir Crystal on Highland if registered).
	 * Both branches enforce the unified quality-ration / artifact-resonance gate, and return empty
	 * whenever ConvertTable is absent or the target item ID is not registered in the loaded version.
	 */
	public static Optional<ItemStack> rollConvertTableCurio(
		ExpeditionTerrain terrain,
		RandomSource random,
		float effectiveRareBonus,
		int laowuValue,
		@Nullable ItemStack keepsake
	) {
		if (!isConvertTableLoaded()) {
			return Optional.empty();
		}
		ExpeditionDataManager.FrostConfig cfg = config();
		if (cfg.biomesFor(terrain).isEmpty()) {
			return Optional.empty();
		}

		String keepsakeId = keepsake == null || keepsake.isEmpty()
			? ""
			: BuiltInRegistries.ITEM.getKey(keepsake.getItem()).toString();
		boolean artifactResonance = isConvertTableArtifactId(keepsakeId);

		// Unified economy guardrail for all ConvertTable curios (both slates and terroir crystal)
		if (effectiveRareBonus < cfg.minRareBonusForCurio() && !artifactResonance) {
			return Optional.empty();
		}

		float slateChance = computeSlateChance(terrain, effectiveRareBonus, laowuValue, artifactResonance);
		if (slateChance > 0.0F && random.nextFloat() < slateChance) {
			Optional<String> chosen = selectSlateIdForTerrain(terrain, keepsakeId, random);
			if (chosen.isPresent()) {
				Optional<Item> item = resolveItem(chosen.get());
				if (item.isPresent()) {
					return Optional.of(new ItemStack(item.get(), 1));
				}
			}
		}

		// Optional 0.4.x Frozen Earth Ecology bonus on Highland — gated by the same quality-ration check!
		if (terrain == ExpeditionTerrain.HIGHLAND
			&& cfg.terroirCrystalItem() != null
			&& !cfg.terroirCrystalItem().isBlank()) {
			float crystalChance = Math.min(cfg.maxSlateChance(),
				cfg.terroirCrystalBaseChance() + effectiveRareBonus * cfg.terroirCrystalRareScale());
			if (random.nextFloat() < crystalChance) {
				Optional<Item> crystal = resolveItem(cfg.terroirCrystalItem());
				if (crystal.isPresent()) {
					return Optional.of(new ItemStack(crystal.get(), 1));
				}
			}
		}

		return Optional.empty();
	}

	/**
	 * Rolls a ConvertTable Frost v0.5 biome catalyst item for the chosen terrain.
	 * Skips unregistered/unavailable item IDs safely and respects each item's maxStackSize (e.g. water_bucket -> 1).
	 */
	public static Optional<ItemStack> rollBiosphereCatalyst(
		ExpeditionTerrain terrain,
		RandomSource random,
		@Nullable ItemStack keepsake
	) {
		List<String> pool = catalystsFor(terrain);
		if (pool.isEmpty()) {
			return Optional.empty();
		}
		if (keepsake != null && !keepsake.isEmpty()) {
			String kid = BuiltInRegistries.ITEM.getKey(keepsake.getItem()).toString();
			if (pool.contains(kid) && random.nextFloat() < 0.45F) {
				Item item = keepsake.getItem();
				int count = Math.min(item.getDefaultMaxStackSize(), 1 + random.nextInt(2));
				return Optional.of(new ItemStack(item, Math.max(1, count)));
			}
		}
		List<Item> registered = new ArrayList<>();
		for (String id : pool) {
			resolveItem(id).ifPresent(registered::add);
		}
		if (registered.isEmpty()) {
			return Optional.empty();
		}
		Item pick = registered.get(random.nextInt(registered.size()));
		int count = Math.min(pick.getDefaultMaxStackSize(), 1 + random.nextInt(2));
		return Optional.of(new ItemStack(pick, Math.max(1, count)));
	}

	public static Optional<Item> resolveItem(String itemId) {
		Identifier id = Identifier.tryParse(itemId);
		if (id == null) {
			return Optional.empty();
		}
		return BuiltInRegistries.ITEM.getOptional(id).filter(item -> item != Items.AIR);
	}
}
