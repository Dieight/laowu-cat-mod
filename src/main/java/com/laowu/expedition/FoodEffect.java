package com.laowu.expedition;

import org.jetbrains.annotations.Nullable;

/**
 * Expedition buffs granted when feeding a cat a specific vanilla or Farmer's Delight food item.
 */
public record FoodEffect(
	String foodId,
	float durationMultiplier,
	int bonusRolls,
	float rareChanceBonus,
	int laowuDelta,
	@Nullable ExpeditionTerrain favoredTerrain,
	float favoredExtraRareBonus,
	String flavorTranslationKey,
	boolean farmersDelightSpecial,
	boolean provokeFood
) {
	public static final FoodEffect NONE = new FoodEffect(
		"", 1.0F, 0, 0.0F, 0, null, 0.0F, "laowu.food.none", false, false
	);

	public boolean isValid() {
		return !foodId.isEmpty();
	}

	public int effectiveDurationTicks(ExpeditionTerrain terrain, int laowuValue, float catSpeedMultiplier) {
		float mult = durationMultiplier * catSpeedMultiplier;
		if (favoredTerrain != null && favoredTerrain == terrain) {
			mult *= 0.85F; // Extra 15% faster in favored terrain
		}
		return Math.max(400, Math.round(terrain.baseDurationTicks() * mult));
	}

	public float effectiveRareBonus(ExpeditionTerrain terrain) {
		float total = rareChanceBonus;
		if (favoredTerrain != null && favoredTerrain == terrain) {
			total += favoredExtraRareBonus;
		}
		return total;
	}

	public int effectiveBonusRolls(ExpeditionTerrain terrain) {
		return bonusRolls + ((favoredTerrain != null && favoredTerrain == terrain) ? 1 : 0);
	}
}
