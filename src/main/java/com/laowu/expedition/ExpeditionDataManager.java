package com.laowu.expedition;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.laowu.LaowuMod;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Datapack-driven loader for expedition terrain loot tables, roadside curios, and
 * ConvertTable Frost v0.5 biosphere catalyst/slate mappings.
 * Reloaded live on server startup and every {@code /reload}.
 */
public final class ExpeditionDataManager extends SimplePreparableReloadListener<ExpeditionDataManager.DataSnapshot> {
	public static final Identifier RELOAD_ID = Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, "expeditions");
	private static final String BASE_FOLDER = "laowu_expeditions";
	private static final Gson GSON = new Gson();

	public record LootEntry(String itemId, int minCount, int maxCount, int weight) {
	}

	public record TerrainLootConfig(
		ExpeditionTerrain terrain,
		List<LootEntry> common,
		List<LootEntry> rare,
		List<LootEntry> farmersDelightBonus
	) {
	}

	public record BiomeCatalystRecord(
		String biomeId,
		String pool,
		String catalystItemId,
		String slateFamily,
		String label
	) {
	}

	public record FrostConfig(
		float minRareBonusForCurio,
		float maxSlateChance,
		float baseSlateChance,
		float slateRareScale,
		float slateLaowuScale,
		float artifactResonanceBonus,
		String terroirCrystalItem,
		float terroirCrystalBaseChance,
		float terroirCrystalRareScale,
		Map<String, String> slatesByFamily,
		Set<String> resonantKeepsakes,
		Map<ExpeditionTerrain, List<BiomeCatalystRecord>> biomesByTerrain
	) {
		public List<BiomeCatalystRecord> biomesFor(ExpeditionTerrain terrain) {
			return biomesByTerrain.getOrDefault(terrain, List.of());
		}

		public List<String> distinctCatalystsFor(ExpeditionTerrain terrain) {
			Set<String> seen = new LinkedHashSet<>();
			for (BiomeCatalystRecord rec : biomesFor(terrain)) {
				if (rec.catalystItemId() != null && !rec.catalystItemId().isBlank()) {
					seen.add(rec.catalystItemId());
				}
			}
			return List.copyOf(seen);
		}

		public List<String> distinctSlateIdsFor(ExpeditionTerrain terrain) {
			Set<String> seen = new LinkedHashSet<>();
			for (BiomeCatalystRecord rec : biomesFor(terrain)) {
				String slateId = slatesByFamily.get(rec.slateFamily());
				if (slateId != null && !slateId.isBlank()) {
					seen.add(slateId);
				}
			}
			return List.copyOf(seen);
		}

		public List<String> matchingSlateIdsForCatalyst(ExpeditionTerrain terrain, String catalystItemId) {
			Set<String> matched = new LinkedHashSet<>();
			for (BiomeCatalystRecord rec : biomesFor(terrain)) {
				if (rec.catalystItemId().equals(catalystItemId)) {
					String slateId = slatesByFamily.get(rec.slateFamily());
					if (slateId != null && !slateId.isBlank()) {
						matched.add(slateId);
					}
				}
			}
			return List.copyOf(matched);
		}
	}

	public record FoodOverrideRule(String tagId, FoodEffect effect) {
	}

	public record DataSnapshot(
		Map<ExpeditionTerrain, TerrainLootConfig> terrains,
		List<LootEntry> roadsideCurios,
		FrostConfig frost,
		Map<String, FoodEffect> foodExactOverrides,
		List<FoodOverrideRule> foodTagOverrides
	) {
		public TerrainLootConfig terrainConfig(ExpeditionTerrain terrain) {
			return terrains.getOrDefault(terrain, new TerrainLootConfig(terrain, List.of(), List.of(), List.of()));
		}
	}

	private static volatile DataSnapshot activeSnapshot;

	public static DataSnapshot current() {
		DataSnapshot snap = activeSnapshot;
		if (snap == null) {
			snap = loadBundledDefaults();
			activeSnapshot = snap;
		}
		return snap;
	}

	/** Package/test hook to reload directly from a {@link ResourceManager} (mirrors {@code /reload}). */
	public static DataSnapshot reloadFromResourceManager(ResourceManager resourceManager) {
		DataSnapshot parsed = parseFromResourceManager(resourceManager);
		activeSnapshot = parsed;
		return parsed;
	}

	/** Resets back to bundled classpath defaults (primarily for deterministic unit tests). */
	public static void resetToBundledDefaults() {
		activeSnapshot = loadBundledDefaults();
	}

	@Override
	protected DataSnapshot prepare(ResourceManager resourceManager, ProfilerFiller profiler) {
		return parseFromResourceManager(resourceManager);
	}

	@Override
	protected void apply(DataSnapshot prepared, ResourceManager resourceManager, ProfilerFiller profiler) {
		activeSnapshot = prepared;
		int totalBiomes = prepared.frost().biomesByTerrain().values().stream().mapToInt(List::size).sum();
		LaowuMod.LOGGER.info("Loaded Laowu expedition datapack config: {} terrains, {} roadside curios, {} Frost biosphere records, {} exact food overrides, {} tag food rules",
			prepared.terrains().size(), prepared.roadsideCurios().size(), totalBiomes,
			prepared.foodExactOverrides().size(), prepared.foodTagOverrides().size());
	}

	private static DataSnapshot parseFromResourceManager(ResourceManager resourceManager) {
		// Start from bundled defaults so partial datapack overrides only need to supply changed files
		DataSnapshot defaults = loadBundledDefaults();
		Map<ExpeditionTerrain, TerrainLootConfig> terrains = new EnumMap<>(defaults.terrains());
		List<LootEntry> roadside = new ArrayList<>(defaults.roadsideCurios());
		FrostConfig frost = defaults.frost();
		Map<String, FoodEffect> foodExact = new LinkedHashMap<>(defaults.foodExactOverrides());
		Map<String, FoodOverrideRule> foodTagsById = new LinkedHashMap<>();
		for (FoodOverrideRule rule : defaults.foodTagOverrides()) {
			foodTagsById.put(rule.tagId(), rule);
		}

		Map<Identifier, Resource> resources = resourceManager.listResources(BASE_FOLDER, id -> id.getPath().endsWith(".json"));
		// Process deterministic order: laowu namespace first, then external datapack namespaces so overrides win cleanly
		List<Map.Entry<Identifier, Resource>> sorted = new ArrayList<>(resources.entrySet());
		sorted.sort((a, b) -> {
			boolean aSelf = LaowuMod.MOD_ID.equals(a.getKey().getNamespace());
			boolean bSelf = LaowuMod.MOD_ID.equals(b.getKey().getNamespace());
			if (aSelf != bSelf) {
				return aSelf ? -1 : 1;
			}
			return a.getKey().toString().compareTo(b.getKey().toString());
		});

		for (Map.Entry<Identifier, Resource> entry : sorted) {
			Identifier id = entry.getKey();
			String path = id.getPath();
			try (BufferedReader reader = entry.getValue().openAsReader()) {
				JsonObject obj = JsonParser.parseReader(reader).getAsJsonObject();
				if (path.equals(BASE_FOLDER + "/convert_table_frost.json")) {
					frost = parseFrostConfig(obj, frost);
				} else if (path.equals(BASE_FOLDER + "/roadside_curios.json")) {
					roadside = parseLootEntryList(obj.getAsJsonArray("entries"));
				} else if (path.startsWith(BASE_FOLDER + "/terrains/") && path.endsWith(".json")) {
					String key = path.substring((BASE_FOLDER + "/terrains/").length(), path.length() - ".json".length());
					TerrainLootConfig cfg = parseTerrainConfig(key, obj);
					if (cfg != null) {
						terrains.put(cfg.terrain(), cfg);
					}
				} else if (path.startsWith(BASE_FOLDER + "/food_bonuses/") && path.endsWith(".json")) {
					parseFoodBonusesFile(obj, foodExact, foodTagsById);
				}
			} catch (Exception e) {
				LaowuMod.LOGGER.error("Failed to parse Laowu expedition datapack file {}: {}", id, e.getMessage());
			}
		}

		return new DataSnapshot(
			Collections.unmodifiableMap(terrains),
			List.copyOf(roadside),
			frost,
			Collections.unmodifiableMap(foodExact),
			List.copyOf(foodTagsById.values())
		);
	}

	public static DataSnapshot loadBundledDefaults() {
		Map<ExpeditionTerrain, TerrainLootConfig> terrains = new EnumMap<>(ExpeditionTerrain.class);
		for (ExpeditionTerrain terrain : ExpeditionTerrain.values()) {
			String resPath = "/data/laowu/" + BASE_FOLDER + "/terrains/" + terrain.key() + ".json";
			JsonObject obj = readClasspathJson(resPath);
			if (obj != null) {
				TerrainLootConfig cfg = parseTerrainConfig(terrain.key(), obj);
				if (cfg != null) {
					terrains.put(terrain, cfg);
				}
			}
		}

		List<LootEntry> roadside = List.of();
		JsonObject roadsideObj = readClasspathJson("/data/laowu/" + BASE_FOLDER + "/roadside_curios.json");
		if (roadsideObj != null && roadsideObj.has("entries")) {
			roadside = parseLootEntryList(roadsideObj.getAsJsonArray("entries"));
		}

		FrostConfig frost = new FrostConfig(
			0.12F, 0.22F, 0.04F, 0.28F, 0.04F, 0.06F,
			"convert_table:terroir_crystal", 0.08F, 0.20F,
			Map.of(), Set.of(), Map.of()
		);
		JsonObject frostObj = readClasspathJson("/data/laowu/" + BASE_FOLDER + "/convert_table_frost.json");
		if (frostObj != null) {
			frost = parseFrostConfig(frostObj, frost);
		}

		Map<String, FoodEffect> foodExact = new LinkedHashMap<>();
		Map<String, FoodOverrideRule> foodTagsById = new LinkedHashMap<>();
		JsonObject defaultTagsObj = readClasspathJson("/data/laowu/" + BASE_FOLDER + "/food_bonuses/default_tags.json");
		if (defaultTagsObj != null) {
			parseFoodBonusesFile(defaultTagsObj, foodExact, foodTagsById);
		}

		return new DataSnapshot(
			Collections.unmodifiableMap(terrains),
			List.copyOf(roadside),
			frost,
			Collections.unmodifiableMap(foodExact),
			List.copyOf(foodTagsById.values())
		);
	}

	private static JsonObject readClasspathJson(String path) {
		try (InputStream is = ExpeditionDataManager.class.getResourceAsStream(path)) {
			if (is == null) {
				LaowuMod.LOGGER.warn("Bundled expedition config missing on classpath: {}", path);
				return null;
			}
			try (Reader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
				return JsonParser.parseReader(reader).getAsJsonObject();
			}
		} catch (Exception e) {
			LaowuMod.LOGGER.error("Error reading bundled expedition config {}: {}", path, e.getMessage());
			return null;
		}
	}

	private static TerrainLootConfig parseTerrainConfig(String fallbackKey, JsonObject obj) {
		String key = obj.has("terrain") ? obj.get("terrain").getAsString() : fallbackKey;
		ExpeditionTerrain terrain = null;
		for (ExpeditionTerrain candidate : ExpeditionTerrain.values()) {
			if (candidate.key().equals(key)) {
				terrain = candidate;
				break;
			}
		}
		if (terrain == null) {
			return null;
		}
		List<LootEntry> common = obj.has("common") ? parseLootEntryList(obj.getAsJsonArray("common")) : List.of();
		List<LootEntry> rare = obj.has("rare") ? parseLootEntryList(obj.getAsJsonArray("rare")) : List.of();
		List<LootEntry> fd = obj.has("farmers_delight_bonus")
			? parseLootEntryList(obj.getAsJsonArray("farmers_delight_bonus"))
			: List.of();
		return new TerrainLootConfig(terrain, List.copyOf(common), List.copyOf(rare), List.copyOf(fd));
	}

	private static List<LootEntry> parseLootEntryList(JsonArray arr) {
		if (arr == null) {
			return List.of();
		}
		List<LootEntry> list = new ArrayList<>();
		for (JsonElement el : arr) {
			if (!el.isJsonObject()) continue;
			JsonObject o = el.getAsJsonObject();
			String item = o.has("item") ? o.get("item").getAsString() : "";
			int min = o.has("min") ? Math.max(1, o.get("min").getAsInt()) : 1;
			int max = o.has("max") ? Math.max(min, o.get("max").getAsInt()) : min;
			int weight = o.has("weight") ? Math.max(1, o.get("weight").getAsInt()) : 1;
			if (!item.isBlank()) {
				list.add(new LootEntry(item, min, max, weight));
			}
		}
		return List.copyOf(list);
	}

	public static FrostConfig parseFrostConfig(JsonObject obj, FrostConfig fallback) {
		float minRare = getFloat(obj, "min_rare_bonus_for_curio", fallback.minRareBonusForCurio());
		float maxSlate = getFloat(obj, "max_slate_chance", fallback.maxSlateChance());
		float baseSlate = getFloat(obj, "base_slate_chance", fallback.baseSlateChance());
		float rareScale = getFloat(obj, "slate_rare_scale", fallback.slateRareScale());
		float laowuScale = getFloat(obj, "slate_laowu_scale", fallback.slateLaowuScale());
		float resBonus = getFloat(obj, "artifact_resonance_bonus", fallback.artifactResonanceBonus());
		String crystalItem = obj.has("terroir_crystal_item")
			? obj.get("terroir_crystal_item").getAsString()
			: fallback.terroirCrystalItem();
		float crystalBase = getFloat(obj, "terroir_crystal_base_chance", fallback.terroirCrystalBaseChance());
		float crystalRare = getFloat(obj, "terroir_crystal_rare_scale", fallback.terroirCrystalRareScale());

		Map<String, String> slates = new LinkedHashMap<>(fallback.slatesByFamily());
		if (obj.has("slates") && obj.get("slates").isJsonObject()) {
			slates.clear();
			for (Map.Entry<String, JsonElement> e : obj.getAsJsonObject("slates").entrySet()) {
				if (e.getValue().isJsonPrimitive()) {
					slates.put(e.getKey(), e.getValue().getAsString());
				}
			}
		}

		Set<String> resonant = new LinkedHashSet<>(fallback.resonantKeepsakes());
		if (obj.has("resonant_keepsakes") && obj.get("resonant_keepsakes").isJsonArray()) {
			resonant.clear();
			for (JsonElement el : obj.getAsJsonArray("resonant_keepsakes")) {
				if (el.isJsonPrimitive()) {
					resonant.add(el.getAsString());
				}
			}
		}

		Map<ExpeditionTerrain, List<BiomeCatalystRecord>> byTerrain = new EnumMap<>(ExpeditionTerrain.class);
		for (ExpeditionTerrain t : ExpeditionTerrain.values()) {
			byTerrain.put(t, fallback.biomesFor(t));
		}
		if (obj.has("biomes_by_terrain") && obj.get("biomes_by_terrain").isJsonObject()) {
			JsonObject bt = obj.getAsJsonObject("biomes_by_terrain");
			for (ExpeditionTerrain t : ExpeditionTerrain.values()) {
				if (bt.has(t.key()) && bt.get(t.key()).isJsonArray()) {
					List<BiomeCatalystRecord> recs = new ArrayList<>();
					for (JsonElement el : bt.getAsJsonArray(t.key())) {
						if (!el.isJsonObject()) continue;
						JsonObject ro = el.getAsJsonObject();
						String biome = ro.has("biome") ? ro.get("biome").getAsString() : "";
						String pool = ro.has("pool") ? ro.get("pool").getAsString() : "";
						String catalyst = ro.has("catalyst") ? ro.get("catalyst").getAsString() : "";
						String slate = ro.has("slate") ? ro.get("slate").getAsString() : "";
						String label = ro.has("label") ? ro.get("label").getAsString() : "";
						if (!catalyst.isBlank() && !slate.isBlank()) {
							recs.add(new BiomeCatalystRecord(biome, pool, catalyst, slate, label));
						}
					}
					byTerrain.put(t, List.copyOf(recs));
				}
			}
		}

		return new FrostConfig(
			minRare, maxSlate, baseSlate, rareScale, laowuScale, resBonus,
			crystalItem, crystalBase, crystalRare,
			Collections.unmodifiableMap(slates),
			Collections.unmodifiableSet(resonant),
			Collections.unmodifiableMap(byTerrain)
		);
	}

	private static void parseFoodBonusesFile(
		JsonObject obj,
		Map<String, FoodEffect> foodExact,
		Map<String, FoodOverrideRule> foodTagsById
	) {
		if (!obj.has("entries") || !obj.get("entries").isJsonArray()) {
			return;
		}
		for (JsonElement el : obj.getAsJsonArray("entries")) {
			if (!el.isJsonObject()) continue;
			try {
				JsonObject o = el.getAsJsonObject();
				String item = o.has("item") && o.get("item").isJsonPrimitive() ? o.get("item").getAsString().trim() : "";
				String tag = o.has("tag") && o.get("tag").isJsonPrimitive() ? o.get("tag").getAsString().trim() : "";
				if (item.isEmpty() && tag.isEmpty()) {
					continue;
				}
				if (!item.isEmpty() && Identifier.tryParse(item) == null) {
					LaowuMod.LOGGER.warn("Skipping invalid food_bonuses item id: {}", item);
					continue;
				}
				if (!tag.isEmpty()) {
					if (tag.startsWith("#")) tag = tag.substring(1);
					if (Identifier.tryParse(tag) == null) {
						LaowuMod.LOGGER.warn("Skipping invalid food_bonuses tag id: {}", tag);
						continue;
					}
				}
				float durMult = Math.max(0.35F, Math.min(2.5F, getFloat(o, "duration_multiplier", 0.88F)));
				int bonusRolls = o.has("bonus_rolls") && o.get("bonus_rolls").isJsonPrimitive()
					? Math.max(0, Math.min(5, o.get("bonus_rolls").getAsInt())) : 0;
				float rareBonus = Math.max(0.0F, Math.min(0.65F, getFloat(o, "rare_chance_bonus", 0.10F)));
				int laowuDelta = o.has("laowu_delta") && o.get("laowu_delta").isJsonPrimitive()
					? Math.max(-40, Math.min(40, o.get("laowu_delta").getAsInt())) : 0;
				String favKey = o.has("favored_terrain") && o.get("favored_terrain").isJsonPrimitive()
					? o.get("favored_terrain").getAsString().trim() : "";
				ExpeditionTerrain favored = null;
				if (!favKey.isEmpty()) {
					for (ExpeditionTerrain t : ExpeditionTerrain.values()) {
						if (t.key().equals(favKey)) {
							favored = t;
							break;
						}
					}
				}
				float favExtra = Math.max(0.0F, Math.min(0.50F, getFloat(o, "favored_extra_rare_bonus", 0.0F)));
				String flavor = o.has("flavor_key") && o.get("flavor_key").isJsonPrimitive()
					? o.get("flavor_key").getAsString().trim() : "laowu.food.generic";
				if (flavor.isEmpty()) flavor = "laowu.food.generic";
				boolean fdSpec = o.has("farmers_delight_special") && o.get("farmers_delight_special").isJsonPrimitive()
					&& o.get("farmers_delight_special").getAsBoolean();
				boolean provoke = o.has("provoke_food") && o.get("provoke_food").isJsonPrimitive()
					&& o.get("provoke_food").getAsBoolean();

				if (!item.isEmpty()) {
					foodExact.put(item, new FoodEffect(
						item, durMult, bonusRolls, rareBonus, laowuDelta,
						favored, favExtra, flavor, fdSpec, provoke
					));
				} else {
					FoodEffect tagTemplate = new FoodEffect(
						"#" + tag, durMult, bonusRolls, rareBonus, laowuDelta,
						favored, favExtra, flavor, fdSpec, provoke
					);
					foodTagsById.put(tag, new FoodOverrideRule(tag, tagTemplate));
				}
			} catch (Exception e) {
				LaowuMod.LOGGER.warn("Skipping malformed food_bonuses entry: {}", e.getMessage());
			}
		}
	}

	private static float getFloat(JsonObject obj, String key, float def) {
		return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsFloat() : def;
	}
}
