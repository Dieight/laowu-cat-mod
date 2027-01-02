package com.laowu.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.laowu.LaowuMod;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Runtime JSON configuration persisted at {@code config/laowu.json}, with strict safe clamping,
 * live {@code /laowu config} inspection/mutation/reload, and deterministic test overrides.
 */
public final class LaowuConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public static final List<String> ALL_KEYS = List.of(
		"hissCooldownMultiplier",
		"spontaneousDuelChanceMultiplier",
		"duelStandoffMultiplier",
		"meleeDamageMultiplier",
		"expeditionDurationMultiplier",
		"expeditionLootMultiplier",
		"enableBystanderReactions",
		"enablePettingSoothe",
		"enableBigNestBonuses",
		"showOwnerTagOnWorldBoard"
	);

	public record Values(
		float hissCooldownMultiplier,
		float spontaneousDuelChanceMultiplier,
		float duelStandoffMultiplier,
		float meleeDamageMultiplier,
		float expeditionDurationMultiplier,
		float expeditionLootMultiplier,
		boolean enableBystanderReactions,
		boolean enablePettingSoothe,
		boolean enableBigNestBonuses,
		boolean showOwnerTagOnWorldBoard
	) {
		public static final Values DEFAULTS = new Values(
			1.0F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F,
			true, true, true, true
		);

		public Values clamped() {
			return new Values(
				clamp(hissCooldownMultiplier, 0.25F, 4.0F),
				clamp(spontaneousDuelChanceMultiplier, 0.0F, 3.0F),
				clamp(duelStandoffMultiplier, 0.4F, 2.0F),
				clamp(meleeDamageMultiplier, 0.25F, 2.5F),
				clamp(expeditionDurationMultiplier, 0.25F, 4.0F),
				clamp(expeditionLootMultiplier, 0.5F, 3.0F),
				enableBystanderReactions,
				enablePettingSoothe,
				enableBigNestBonuses,
				showOwnerTagOnWorldBoard
			);
		}

		public JsonObject toJson() {
			JsonObject obj = new JsonObject();
			obj.addProperty("hissCooldownMultiplier", hissCooldownMultiplier);
			obj.addProperty("spontaneousDuelChanceMultiplier", spontaneousDuelChanceMultiplier);
			obj.addProperty("duelStandoffMultiplier", duelStandoffMultiplier);
			obj.addProperty("meleeDamageMultiplier", meleeDamageMultiplier);
			obj.addProperty("expeditionDurationMultiplier", expeditionDurationMultiplier);
			obj.addProperty("expeditionLootMultiplier", expeditionLootMultiplier);
			obj.addProperty("enableBystanderReactions", enableBystanderReactions);
			obj.addProperty("enablePettingSoothe", enablePettingSoothe);
			obj.addProperty("enableBigNestBonuses", enableBigNestBonuses);
			obj.addProperty("showOwnerTagOnWorldBoard", showOwnerTagOnWorldBoard);
			return obj;
		}

		public static Values fromJson(JsonObject obj) {
			return new Values(
				readFloat(obj, "hissCooldownMultiplier", DEFAULTS.hissCooldownMultiplier),
				readFloat(obj, "spontaneousDuelChanceMultiplier", DEFAULTS.spontaneousDuelChanceMultiplier),
				readFloat(obj, "duelStandoffMultiplier", DEFAULTS.duelStandoffMultiplier),
				readFloat(obj, "meleeDamageMultiplier", DEFAULTS.meleeDamageMultiplier),
				readFloat(obj, "expeditionDurationMultiplier", DEFAULTS.expeditionDurationMultiplier),
				readFloat(obj, "expeditionLootMultiplier", DEFAULTS.expeditionLootMultiplier),
				readBool(obj, "enableBystanderReactions", DEFAULTS.enableBystanderReactions),
				readBool(obj, "enablePettingSoothe", DEFAULTS.enablePettingSoothe),
				readBool(obj, "enableBigNestBonuses", DEFAULTS.enableBigNestBonuses),
				readBool(obj, "showOwnerTagOnWorldBoard", DEFAULTS.showOwnerTagOnWorldBoard)
			).clamped();
		}

		public String formatSummary() {
			return String.format(Locale.ROOT,
				"hissCd=%.2fx, duelChance=%.2fx, standoff=%.2fx, dmg=%.2fx, expDur=%.2fx, expLoot=%.2fx, bystander=%s, pet=%s, bigNest=%s, boardOwner=%s",
				hissCooldownMultiplier, spontaneousDuelChanceMultiplier, duelStandoffMultiplier,
				meleeDamageMultiplier, expeditionDurationMultiplier, expeditionLootMultiplier,
				enableBystanderReactions, enablePettingSoothe, enableBigNestBonuses, showOwnerTagOnWorldBoard);
		}
	}

	private static volatile Values active = Values.DEFAULTS;
	private static volatile Path configPath;
	private static final List<Consumer<Values>> CHANGE_LISTENERS = new CopyOnWriteArrayList<>();

	private LaowuConfig() {
	}

	public static Values get() {
		return active;
	}

	public static void addChangeListener(Consumer<Values> listener) {
		if (listener != null && !CHANGE_LISTENERS.contains(listener)) {
			CHANGE_LISTENERS.add(listener);
		}
	}

	private static void notifyChangeListeners(Values updated) {
		for (Consumer<Values> listener : CHANGE_LISTENERS) {
			try {
				listener.accept(updated);
			} catch (Exception e) {
				LaowuMod.LOGGER.warn("LaowuConfig change listener error: {}", e.getMessage());
			}
		}
	}

	public static Path defaultConfigPath() {
		if (configPath != null) {
			return configPath;
		}
		return FabricLoader.getInstance().getConfigDir().resolve("laowu.json");
	}

	public static Values loadOrCreate() {
		return loadFromPath(defaultConfigPath());
	}

	public static Values loadFromPath(Path path) {
		configPath = path;
		if (Files.isRegularFile(path)) {
			try {
				String raw = Files.readString(path, StandardCharsets.UTF_8);
				JsonElement el = JsonParser.parseString(raw);
				if (el != null && el.isJsonObject()) {
					Values parsed = Values.fromJson(el.getAsJsonObject());
					active = parsed;
					// Rewrite normalized/clamped JSON if any new fields were added in v1.3.0
					saveToPath(path, parsed);
					notifyChangeListeners(parsed);
					return parsed;
				}
			} catch (Exception e) {
				LaowuMod.LOGGER.warn("Failed reading config/laowu.json ({}); falling back to defaults.", e.getMessage());
			}
		}
		active = Values.DEFAULTS;
		saveToPath(path, active);
		notifyChangeListeners(active);
		return active;
	}

	public static Values reload() {
		return loadFromPath(defaultConfigPath());
	}

	public static Values resetToDefaults() {
		active = Values.DEFAULTS;
		if (configPath != null) {
			saveToPath(configPath, active);
		}
		notifyChangeListeners(active);
		return active;
	}

	/** Test hook to apply specific values in-memory without touching disk config. */
	public static void setActiveForTest(Values values) {
		active = values == null ? Values.DEFAULTS : values.clamped();
		notifyChangeListeners(active);
	}

	public static void saveToPath(Path path, Values values) {
		try {
			if (path.getParent() != null) {
				Files.createDirectories(path.getParent());
			}
			Files.writeString(path, GSON.toJson(values.toJson()) + "\n", StandardCharsets.UTF_8);
		} catch (IOException e) {
			LaowuMod.LOGGER.warn("Failed writing Laowu config to {}: {}", path, e.getMessage());
		}
	}

	/**
	 * Updates a single configuration key by name, clamping out-of-range numbers and persisting immediately.
	 * Returns empty Optional on success or an error message if key/value is invalid.
	 */
	public static Optional<String> setOption(String key, String rawValue) {
		if (key == null || rawValue == null) {
			return Optional.of("Missing config key or value");
		}
		Values cur = active;
		try {
			Values updated = switch (key) {
				case "hissCooldownMultiplier" -> new Values(Float.parseFloat(rawValue), cur.spontaneousDuelChanceMultiplier, cur.duelStandoffMultiplier, cur.meleeDamageMultiplier, cur.expeditionDurationMultiplier, cur.expeditionLootMultiplier, cur.enableBystanderReactions, cur.enablePettingSoothe, cur.enableBigNestBonuses, cur.showOwnerTagOnWorldBoard);
				case "spontaneousDuelChanceMultiplier" -> new Values(cur.hissCooldownMultiplier, Float.parseFloat(rawValue), cur.duelStandoffMultiplier, cur.meleeDamageMultiplier, cur.expeditionDurationMultiplier, cur.expeditionLootMultiplier, cur.enableBystanderReactions, cur.enablePettingSoothe, cur.enableBigNestBonuses, cur.showOwnerTagOnWorldBoard);
				case "duelStandoffMultiplier" -> new Values(cur.hissCooldownMultiplier, cur.spontaneousDuelChanceMultiplier, Float.parseFloat(rawValue), cur.meleeDamageMultiplier, cur.expeditionDurationMultiplier, cur.expeditionLootMultiplier, cur.enableBystanderReactions, cur.enablePettingSoothe, cur.enableBigNestBonuses, cur.showOwnerTagOnWorldBoard);
				case "meleeDamageMultiplier" -> new Values(cur.hissCooldownMultiplier, cur.spontaneousDuelChanceMultiplier, cur.duelStandoffMultiplier, Float.parseFloat(rawValue), cur.expeditionDurationMultiplier, cur.expeditionLootMultiplier, cur.enableBystanderReactions, cur.enablePettingSoothe, cur.enableBigNestBonuses, cur.showOwnerTagOnWorldBoard);
				case "expeditionDurationMultiplier" -> new Values(cur.hissCooldownMultiplier, cur.spontaneousDuelChanceMultiplier, cur.duelStandoffMultiplier, cur.meleeDamageMultiplier, Float.parseFloat(rawValue), cur.expeditionLootMultiplier, cur.enableBystanderReactions, cur.enablePettingSoothe, cur.enableBigNestBonuses, cur.showOwnerTagOnWorldBoard);
				case "expeditionLootMultiplier" -> new Values(cur.hissCooldownMultiplier, cur.spontaneousDuelChanceMultiplier, cur.duelStandoffMultiplier, cur.meleeDamageMultiplier, cur.expeditionDurationMultiplier, Float.parseFloat(rawValue), cur.enableBystanderReactions, cur.enablePettingSoothe, cur.enableBigNestBonuses, cur.showOwnerTagOnWorldBoard);
				case "enableBystanderReactions" -> new Values(cur.hissCooldownMultiplier, cur.spontaneousDuelChanceMultiplier, cur.duelStandoffMultiplier, cur.meleeDamageMultiplier, cur.expeditionDurationMultiplier, cur.expeditionLootMultiplier, parseStrictBoolean(rawValue), cur.enablePettingSoothe, cur.enableBigNestBonuses, cur.showOwnerTagOnWorldBoard);
				case "enablePettingSoothe" -> new Values(cur.hissCooldownMultiplier, cur.spontaneousDuelChanceMultiplier, cur.duelStandoffMultiplier, cur.meleeDamageMultiplier, cur.expeditionDurationMultiplier, cur.expeditionLootMultiplier, cur.enableBystanderReactions, parseStrictBoolean(rawValue), cur.enableBigNestBonuses, cur.showOwnerTagOnWorldBoard);
				case "enableBigNestBonuses" -> new Values(cur.hissCooldownMultiplier, cur.spontaneousDuelChanceMultiplier, cur.duelStandoffMultiplier, cur.meleeDamageMultiplier, cur.expeditionDurationMultiplier, cur.expeditionLootMultiplier, cur.enableBystanderReactions, cur.enablePettingSoothe, parseStrictBoolean(rawValue), cur.showOwnerTagOnWorldBoard);
				case "showOwnerTagOnWorldBoard" -> new Values(cur.hissCooldownMultiplier, cur.spontaneousDuelChanceMultiplier, cur.duelStandoffMultiplier, cur.meleeDamageMultiplier, cur.expeditionDurationMultiplier, cur.expeditionLootMultiplier, cur.enableBystanderReactions, cur.enablePettingSoothe, cur.enableBigNestBonuses, parseStrictBoolean(rawValue));
				default -> null;
			};
			if (updated == null) {
				return Optional.of("Unknown config key: " + key + " (allowed: " + String.join(", ", ALL_KEYS) + ")");
			}
			active = updated.clamped();
			if (configPath != null) {
				saveToPath(configPath, active);
			}
			notifyChangeListeners(active);
			return Optional.empty();
		} catch (IllegalArgumentException e) {
			return Optional.of("Invalid value '" + rawValue + "' for " + key);
		}
	}

	private static boolean parseStrictBoolean(String raw) {
		if ("true".equalsIgnoreCase(raw)) return true;
		if ("false".equalsIgnoreCase(raw)) return false;
		throw new IllegalArgumentException("Expected true/false");
	}

	private static float readFloat(JsonObject obj, String key, float fallback) {
		if (!obj.has(key) || !obj.get(key).isJsonPrimitive()) {
			return fallback;
		}
		try {
			float v = obj.get(key).getAsFloat();
			return Float.isFinite(v) ? v : fallback;
		} catch (Exception ignored) {
			return fallback;
		}
	}

	private static boolean readBool(JsonObject obj, String key, boolean fallback) {
		if (!obj.has(key) || !obj.get(key).isJsonPrimitive()) {
			return fallback;
		}
		try {
			return obj.get(key).getAsBoolean();
		} catch (Exception ignored) {
			return fallback;
		}
	}

	private static float clamp(float val, float min, float max) {
		if (!Float.isFinite(val)) return min;
		return Math.max(min, Math.min(max, val));
	}
}
