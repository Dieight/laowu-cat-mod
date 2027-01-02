package com.laowu.cat;

import com.laowu.config.LaowuConfig;
import java.util.UUID;

/**
 * Pure domain math translating a cat's hidden "Laowu Value" (0..100, higher = more XM/fierce)
 * into observable behavior, animation intensity, combat potency, and expedition aptitude.
 */
public final class LaowuTemperament {
	public static final int MIN_VALUE = 0;
	public static final int MAX_VALUE = 100;
	/** Wild stray cats start naturally fiercer (+18 XM), and mellow out (-22 XM) once tamed! */
	public static final int WILD_FIERCENESS_BONUS = 18;
	public static final int TAME_SOOTHE_DELTA = -22;

	public enum Tier {
		GENTLE("gentle", 0, 24),
		SASSY("sassy", 25, 49),
		HISS_MASTER("hiss_master", 50, 74),
		EXTREME_XM("extreme_xm", 75, 89),
		LEGENDARY_LAOWU("legendary_laowu", 90, 100);

		private final String key;
		private final int min;
		private final int max;

		Tier(String key, int min, int max) {
			this.key = key;
			this.min = min;
			this.max = max;
		}

		public String key() {
			return key;
		}

		public String translationKey() {
			return "laowu.temperament." + key;
		}

		public String hintTranslationKey() {
			return "laowu.temperament." + key + ".hint";
		}

		public static Tier of(int value) {
			int v = clamp(value);
			for (Tier tier : values()) {
				if (v >= tier.min && v <= tier.max) {
					return tier;
				}
			}
			return SASSY;
		}
	}

	private LaowuTemperament() {
	}

	public static int clamp(int value) {
		return Math.max(MIN_VALUE, Math.min(MAX_VALUE, value));
	}

	/**
	 * Deterministic initial hidden Laowu value based on cat UUID and coat variant.
	 * Orange/tabby/calico/tuxedo coats naturally skew higher XM while keeping full variety.
	 */
	public static int initialValue(UUID uuid, String variantPath) {
		long mixed = uuid.getMostSignificantBits() ^ (uuid.getLeastSignificantBits() * 31L);
		int roll = (int) Math.floorMod(mixed, 56L); // 0..55
		int coatBias = switch (variantPath == null ? "" : variantPath) {
			case "red", "tabby" -> 34;          // Classic orange/tabby Laowu energy (34..89)
			case "calico", "black", "tuxedo" -> 28; // Feisty coats (28..83)
			case "siamese", "all_black", "jellie" -> 22;
			default -> 16;                      // Sweeter coats still have range (16..71)
		};
		return clamp(roll + coatBias);
	}

	/** Untamed wild stray cats start noticeably fiercer ("野猫天生更老吴") before being tamed. */
	public static int initialWildValue(UUID uuid, String variantPath) {
		return clamp(initialValue(uuid, variantPath) + WILD_FIERCENESS_BONUS);
	}

	/** Taming a wild cat softens its feral edge so housecats become gentler than untamed strays. */
	public static int afterTaming(int wildLaowuValue) {
		return clamp(wildLaowuValue + TAME_SOOTHE_DELTA);
	}

	public static Tier tier(int laowuValue) {
		return Tier.of(laowuValue);
	}

	public static double hissTriggerRange(int laowuValue) {
		int v = clamp(laowuValue);
		return 3.4 + (v / 100.0) * 3.8; // 3.4 .. 7.2 blocks
	}

	public static int hissCooldownTicks(int laowuValue) {
		int v = clamp(laowuValue);
		// Calm, natural hiss rhythm: ~18s (360t) for gentle cats down to ~8s (160t) for extreme XM!
		int base = Math.max(140, 360 - v * 2);
		return Math.max(40, Math.round(base * LaowuConfig.get().hissCooldownMultiplier()));
	}

	/**
	 * Same-owner housecats live peacefully together and almost NEVER hiss at each other casually,
	 * except ultra-extreme XM cats asserting clear high-ground dominance.
	 */
	public static boolean canSameOwnerCatsHissCasually(int laowuValue, double heightDelta) {
		return clamp(laowuValue) >= 92 && heightDelta >= 1.2;
	}

	public static int hissFearDurationTicks(int laowuValue) {
		int v = clamp(laowuValue);
		return 35 + (v / 2); // 35 .. 85 ticks
	}

	public static float hissKnockbackStrength(int laowuValue) {
		int v = clamp(laowuValue);
		return 0.35f + (v / 100.0f) * 0.55f; // 0.35 .. 0.90
	}

	/** Bonus melee damage added on top of cat's base 1.5 attack damage (scaled by config). */
	public static float meleeDamageBonus(int laowuValue) {
		int v = clamp(laowuValue);
		return (v / 100.0f) * 2.0f * LaowuConfig.get().meleeDamageMultiplier();
	}

	/** Scales total non-duel/duel strike damage cleanly with {@link LaowuConfig#meleeDamageMultiplier()}. */
	public static float scaleCombatDamage(float rawDamage) {
		return rawDamage * LaowuConfig.get().meleeDamageMultiplier();
	}

	/** Number of rapid paw swipes in a melee combo. */
	public static int swipeComboCount(int laowuValue) {
		int v = clamp(laowuValue);
		if (v >= 85) return 3;
		if (v >= 45) return 2;
		return 1;
	}

	public static int attackCooldownTicks(int laowuValue) {
		int v = clamp(laowuValue);
		return Math.max(12, 26 - (v / 7)); // 26 .. 12 ticks
	}

	public static boolean canProactivelyDefend(int laowuValue) {
		return clamp(laowuValue) >= 45;
	}

	public static boolean hissesAtStrangers(int laowuValue) {
		return clamp(laowuValue) >= 70;
	}

	public static double territorialRadius(int laowuValue) {
		int v = clamp(laowuValue);
		if (v < 45) return 0.0;
		return 6.0 + ((v - 45) / 55.0) * 6.0; // 6 .. 12 blocks
	}

	/** Idle baseline airplane-ear fold (0.0 upright .. 0.45 permanently wary XM). */
	public static float baselineEarFlatten(int laowuValue) {
		int v = clamp(laowuValue);
		if (v < 45) return 0.0f;
		return ((v - 45) / 55.0f) * 0.45f;
	}

	/** Extra rare loot bonus on expeditions from sheer Laowu combat prowess (0.0 .. +0.10). */
	public static float expeditionRareBonus(int laowuValue) {
		int v = clamp(laowuValue);
		return (v / 100.0f) * 0.10f;
	}

	/** Speed bonus on expeditions for bold high-XM cats (1.0 .. 0.85 duration multiplier). */
	public static float expeditionSpeedMultiplier(int laowuValue) {
		int v = clamp(laowuValue);
		return 1.0f - (v / 100.0f) * 0.15f;
	}
}
