package com.laowu.expedition;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Optional soft integration with ConvertTable (0.3.x / 0.4.x Frozen Earth Ecology / Frost v0.5 Biosphere spec).
 * Uses zero hard class dependencies: all items are resolved dynamically by Identifier at runtime.
 * If ConvertTable is not installed, every query gracefully returns empty/inactive without errors.
 */
public final class ConvertTableCompat {
	public static final String MOD_ID = "convert_table";

	// Official four biosphere slates from ConvertTable (verified from main & feat/dec-biosphere-spec)
	public static final String SLATE_WOOD = "convert_table:boughbound_reverie";
	public static final String SLATE_WATER = "convert_table:stillwater_palimpsest";
	public static final String SLATE_OPEN = "convert_table:unbroken_cognizance";
	public static final String SLATE_ROCK = "convert_table:unwrought_facet";

	// Optional ConvertTable 0.4.x / Frost v0.5 artifacts recognized as non-consumed keepsakes
	public static final String TERROIR_CRYSTAL = "convert_table:terroir_crystal";
	private static final Set<String> RESONANT_KEEPSAKES = Set.of(
		SLATE_WOOD, SLATE_WATER, SLATE_OPEN, SLATE_ROCK,
		TERROIR_CRYSTAL,
		"convert_table:quaestio_kytiai",     // Frost v0.5 Snow Rite Staff
		"convert_table:snow_rite_staff",     // 0.4.1 Snow Rite Staff
		"convert_table:arcanum_valama",      // Frost v0.5 Biosphere Grimoire
		"convert_table:intuitus_oguna",      // Frost v0.5 Survey Lens
		"convert_table:connection_rod"       // ConvertTable Connection Rod
	);

	/**
	 * Exact biome catalyst pools from ConvertTable Frost v0.5 spec/biosphere/climate_biomes.json,
	 * grouped by the four Overworld landforms (low / high / water / cave).
	 */
	private static final Map<ExpeditionTerrain, List<String>> BIOSPHERE_CATALYSTS = new EnumMap<>(ExpeditionTerrain.class);
	private static final Map<ExpeditionTerrain, List<String>> TERRAIN_SLATES = new EnumMap<>(ExpeditionTerrain.class);

	static {
		BIOSPHERE_CATALYSTS.put(ExpeditionTerrain.LOWLAND, List.of(
			"minecraft:wheat_seeds", "minecraft:yellow_dye", "minecraft:oxeye_daisy",
			"minecraft:oak_sapling", "minecraft:birch_sapling", "minecraft:birch_log",
			"minecraft:brown_mushroom", "minecraft:lily_of_the_valley", "minecraft:orange_tulip",
			"minecraft:spruce_sapling", "minecraft:snow_block", "minecraft:mossy_cobblestone",
			"minecraft:spruce_log", "minecraft:vine", "minecraft:melon_slice", "minecraft:bamboo",
			"minecraft:cactus", "minecraft:terracotta", "minecraft:red_sand", "minecraft:dead_bush",
			"minecraft:acacia_sapling", "minecraft:acacia_log", "minecraft:coarse_dirt",
			"minecraft:snowball", "minecraft:icicle"
		));
		BIOSPHERE_CATALYSTS.put(ExpeditionTerrain.HIGHLAND, List.of(
			"minecraft:cobblestone", "minecraft:gravel", "minecraft:fern", "minecraft:calcite",
			"minecraft:sweet_berries", "minecraft:white_wool", "minecraft:flint",
			"minecraft:snow_block", "minecraft:cornflower", "minecraft:pink_tulip"
		));
		BIOSPHERE_CATALYSTS.put(ExpeditionTerrain.WATERSIDE, List.of(
			"minecraft:sugar_cane", "minecraft:lily_pad", "minecraft:mud",
			"minecraft:snow", "minecraft:snow_block", "minecraft:ice_crystal",
			"minecraft:kelp", "minecraft:dried_kelp", "minecraft:seagrass",
			"minecraft:ink_sac", "minecraft:sand", "minecraft:clay_ball",
			"minecraft:pufferfish", "minecraft:sandstone", "minecraft:snowball",
			"minecraft:andesite", "minecraft:red_mushroom"
		));
		BIOSPHERE_CATALYSTS.put(ExpeditionTerrain.CAVERN, List.of(
			"minecraft:vine", "minecraft:pointed_dripstone", "minecraft:magma_block",
			"minecraft:snowball", "minecraft:cobbled_deepslate",
			"minecraft:moss_block", "minecraft:glow_berries", "minecraft:amethyst_shard"
		));
		BIOSPHERE_CATALYSTS.put(ExpeditionTerrain.NETHER, List.of());
		BIOSPHERE_CATALYSTS.put(ExpeditionTerrain.THE_END, List.of());

		TERRAIN_SLATES.put(ExpeditionTerrain.LOWLAND, List.of(SLATE_WOOD, SLATE_OPEN));
		TERRAIN_SLATES.put(ExpeditionTerrain.HIGHLAND, List.of(SLATE_ROCK, SLATE_OPEN));
		TERRAIN_SLATES.put(ExpeditionTerrain.WATERSIDE, List.of(SLATE_WATER));
		TERRAIN_SLATES.put(ExpeditionTerrain.CAVERN, List.of(SLATE_ROCK, SLATE_WATER));
		TERRAIN_SLATES.put(ExpeditionTerrain.NETHER, List.of());
		TERRAIN_SLATES.put(ExpeditionTerrain.THE_END, List.of());
	}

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

	public static List<String> catalystsFor(ExpeditionTerrain terrain) {
		return BIOSPHERE_CATALYSTS.getOrDefault(terrain, List.of());
	}

	public static List<String> slatesFor(ExpeditionTerrain terrain) {
		return TERRAIN_SLATES.getOrDefault(terrain, List.of());
	}

	/**
	 * Returns true if the given non-consumed keepsake item resonates with ConvertTable Frost v0.5
	 * (either a ConvertTable tool/slate or a recognized biome catalyst for this terrain).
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
		return RESONANT_KEEPSAKES.contains(itemId) || catalystsFor(terrain).contains(itemId);
	}

	public static boolean isConvertTableArtifactId(String itemId) {
		return RESONANT_KEEPSAKES.contains(itemId);
	}

	/**
	 * Computes the strictly balanced probability (capped at 0.22) of discovering a ConvertTable biosphere slate.
	 * Requires quality rations (effectiveRareBonus >= 0.12) or a ConvertTable artifact keepsake so cheap spam
	 * never undercuts ConvertTable's 16W biosphere economy.
	 */
	public static float computeSlateChance(
		ExpeditionTerrain terrain,
		float effectiveRareBonus,
		int laowuValue,
		boolean artifactResonance
	) {
		if (!terrain.hasConvertTableBiosphere()) {
			return 0.0F;
		}
		if (effectiveRareBonus < 0.12F && !artifactResonance) {
			return 0.0F;
		}
		float base = 0.04F + effectiveRareBonus * 0.28F + (laowuValue / 100.0F) * 0.04F;
		if (artifactResonance) {
			base += 0.06F;
		}
		return Math.min(0.22F, Math.max(0.0F, base));
	}

	/**
	 * Rolls a single optional ConvertTable slate (or Terroir Crystal on Highland if registered).
	 * Returns empty when ConvertTable is absent or items are not registered in the active version.
	 */
	public static Optional<ItemStack> rollConvertTableCurio(
		ExpeditionTerrain terrain,
		RandomSource random,
		float effectiveRareBonus,
		int laowuValue,
		@Nullable ItemStack keepsake
	) {
		if (!isConvertTableLoaded() || !terrain.hasConvertTableBiosphere()) {
			return Optional.empty();
		}
		String keepsakeId = keepsake == null || keepsake.isEmpty()
			? ""
			: BuiltInRegistries.ITEM.getKey(keepsake.getItem()).toString();
		boolean artifactResonance = isConvertTableArtifactId(keepsakeId);

		float slateChance = computeSlateChance(terrain, effectiveRareBonus, laowuValue, artifactResonance);
		if (slateChance > 0.0F && random.nextFloat() < slateChance) {
			List<String> slates = slatesFor(terrain);
			if (!slates.isEmpty()) {
				// If holding a slate keepsake matching one in this terrain, bias towards that family
				String chosen = slates.contains(keepsakeId)
					? keepsakeId
					: slates.get(random.nextInt(slates.size()));
				Optional<Item> item = resolveItem(chosen);
				if (item.isPresent()) {
					return Optional.of(new ItemStack(item.get(), 1));
				}
			}
		}

		// Optional 0.4.1 Frozen Earth Ecology bonus: Terroir Crystal on snowy Highland expeditions
		if (terrain == ExpeditionTerrain.HIGHLAND && random.nextFloat() < (0.08F + effectiveRareBonus * 0.20F)) {
			Optional<Item> crystal = resolveItem(TERROIR_CRYSTAL);
			if (crystal.isPresent()) {
				return Optional.of(new ItemStack(crystal.get(), 1));
			}
		}

		return Optional.empty();
	}

	/**
	 * Rolls a ConvertTable Frost v0.5 biome catalyst item for the chosen Overworld terrain.
	 * If the player placed a valid catalyst sample in the keepsake slot, gives a strong 45% chance
	 * to bring back matching specimens (non-abusive count 1..2).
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
				return Optional.of(new ItemStack(keepsake.getItem(), 1 + random.nextInt(2)));
			}
		}
		String pick = pool.get(random.nextInt(pool.size()));
		return resolveItem(pick).map(item -> new ItemStack(item, 1 + random.nextInt(2)));
	}

	public static Optional<Item> resolveItem(String itemId) {
		Identifier id = Identifier.tryParse(itemId);
		if (id == null) {
			return Optional.empty();
		}
		return BuiltInRegistries.ITEM.getOptional(id);
	}
}
