package com.laowu.expedition;

import com.laowu.config.LaowuConfig;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

/**
 * Expedition buffs granted when feeding a cat a specific vanilla, Farmer's Delight, or generic edible item.
 * Fully serializable so departure previews and post-reload expedition rewards always use identical stats.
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
		float mult = durationMultiplier * catSpeedMultiplier * LaowuConfig.get().expeditionDurationMultiplier();
		if (favoredTerrain != null && favoredTerrain == terrain) {
			mult *= 0.85F; // Extra 15% faster in favored terrain
		}
		return Math.max(200, Math.round(terrain.baseDurationTicks() * mult));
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

	public void save(ValueOutput out) {
		out.putString("FoodId", foodId);
		out.putFloat("DurationMult", durationMultiplier);
		out.putInt("BonusRolls", bonusRolls);
		out.putFloat("RareBonus", rareChanceBonus);
		out.putInt("LaowuDelta", laowuDelta);
		out.putString("FavoredTerrain", favoredTerrain == null ? "" : favoredTerrain.key());
		out.putFloat("FavoredExtraRare", favoredExtraRareBonus);
		out.putString("FlavorKey", flavorTranslationKey);
		out.putBoolean("FdSpecial", farmersDelightSpecial);
		out.putBoolean("Provoke", provokeFood);
	}

	public static FoodEffect load(ValueInput in) {
		String id = in.getStringOr("FoodId", "");
		if (id.isEmpty()) {
			return NONE;
		}
		String favoredKey = in.getStringOr("FavoredTerrain", "");
		ExpeditionTerrain favored = null;
		if (!favoredKey.isEmpty()) {
			for (ExpeditionTerrain t : ExpeditionTerrain.values()) {
				if (t.key().equals(favoredKey)) {
					favored = t;
					break;
				}
			}
		}
		return new FoodEffect(
			id,
			in.getFloatOr("DurationMult", 1.0F),
			in.getIntOr("BonusRolls", 0),
			in.getFloatOr("RareBonus", 0.0F),
			in.getIntOr("LaowuDelta", 0),
			favored,
			in.getFloatOr("FavoredExtraRare", 0.0F),
			in.getStringOr("FlavorKey", "laowu.food.generic"),
			in.getBooleanOr("FdSpecial", false),
			in.getBooleanOr("Provoke", false)
		);
	}
}
