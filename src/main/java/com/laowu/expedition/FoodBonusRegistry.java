package com.laowu.expedition;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Registry of tailored expedition effects for Vanilla Minecraft and Farmer's Delight Refabricated foods,
 * with graceful tag-based and generic {@link DataComponents#FOOD} fallbacks so no mod is ever required.
 */
public final class FoodBonusRegistry {
	private static final Map<String, FoodEffect> EXACT_EFFECTS = new LinkedHashMap<>();

	private static final TagKey<Item> FD_FEASTS = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("farmersdelight", "feasts"));
	private static final TagKey<Item> FD_MEALS = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("farmersdelight", "meals"));
	private static final TagKey<Item> FD_DRINKS = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("farmersdelight", "drinks"));
	private static final TagKey<Item> FD_SWEETS = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("farmersdelight", "sweets"));
	private static final TagKey<Item> FD_SNACKS = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("farmersdelight", "snacks"));
	private static final TagKey<Item> FD_PIES = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("farmersdelight", "pies"));

	static {
		// ======================== VANILLA FOODS ========================
		// Fish & seafood (classic feline favorites)
		reg("minecraft:cod", 0.94F, 0, 0.06F, -2, ExpeditionTerrain.WATERSIDE, 0.08F, "laowu.food.fish_fresh", false, false);
		reg("minecraft:salmon", 0.90F, 0, 0.10F, -2, ExpeditionTerrain.WATERSIDE, 0.10F, "laowu.food.fish_fresh", false, false);
		reg("minecraft:cooked_cod", 0.88F, 0, 0.10F, -3, ExpeditionTerrain.WATERSIDE, 0.10F, "laowu.food.fish_cooked", false, false);
		reg("minecraft:cooked_salmon", 0.84F, 1, 0.15F, -3, ExpeditionTerrain.WATERSIDE, 0.12F, "laowu.food.fish_cooked", false, false);
		reg("minecraft:tropical_fish", 0.85F, 0, 0.22F, -1, ExpeditionTerrain.WATERSIDE, 0.16F, "laowu.food.tropical", false, false);
		reg("minecraft:pufferfish", 0.72F, 0, 0.14F, +12, ExpeditionTerrain.WATERSIDE, 0.10F, "laowu.food.pufferfish", false, true);

		// Meats (high stamina & harvest volume)
		reg("minecraft:cooked_beef", 0.86F, 1, 0.12F, +1, ExpeditionTerrain.LOWLAND, 0.08F, "laowu.food.hearty_meat", false, false);
		reg("minecraft:cooked_porkchop", 0.86F, 1, 0.12F, +1, ExpeditionTerrain.LOWLAND, 0.08F, "laowu.food.hearty_meat", false, false);
		reg("minecraft:cooked_mutton", 0.88F, 1, 0.10F, 0, ExpeditionTerrain.HIGHLAND, 0.10F, "laowu.food.hearty_meat", false, false);
		reg("minecraft:cooked_chicken", 0.86F, 0, 0.08F, -1, ExpeditionTerrain.LOWLAND, 0.08F, "laowu.food.light_meat", false, false);
		reg("minecraft:cooked_rabbit", 0.80F, 0, 0.14F, +2, ExpeditionTerrain.LOWLAND, 0.12F, "laowu.food.swift_snack", false, false);
		reg("minecraft:rabbit_stew", 0.78F, 1, 0.20F, -2, ExpeditionTerrain.HIGHLAND, 0.14F, "laowu.food.warm_stew", false, false);

		// Sweet / specialty vanilla foods
		reg("minecraft:sweet_berries", 0.90F, 0, 0.05F, -3, ExpeditionTerrain.HIGHLAND, 0.10F, "laowu.food.berries", false, false);
		reg("minecraft:glow_berries", 0.88F, 0, 0.14F, -2, ExpeditionTerrain.CAVERN, 0.16F, "laowu.food.glow", false, false);
		reg("minecraft:honey_bottle", 0.86F, 0, 0.12F, -6, ExpeditionTerrain.LOWLAND, 0.10F, "laowu.food.soothing", false, false);
		reg("minecraft:milk_bucket", 0.92F, 0, 0.08F, -8, ExpeditionTerrain.HIGHLAND, 0.08F, "laowu.food.soothing", false, false);
		reg("minecraft:cookie", 0.82F, 0, 0.06F, -2, null, 0.0F, "laowu.food.swift_snack", false, false);
		reg("minecraft:pumpkin_pie", 0.85F, 1, 0.10F, -3, ExpeditionTerrain.LOWLAND, 0.08F, "laowu.food.sweet_feast", false, false);
		reg("minecraft:mushroom_stew", 0.90F, 0, 0.12F, -2, ExpeditionTerrain.CAVERN, 0.12F, "laowu.food.warm_stew", false, false);
		reg("minecraft:chorus_fruit", 0.76F, 0, 0.18F, +3, ExpeditionTerrain.THE_END, 0.22F, "laowu.food.end_fruit", false, false);
		reg("minecraft:golden_carrot", 0.82F, 1, 0.24F, -2, ExpeditionTerrain.CAVERN, 0.14F, "laowu.food.golden", false, false);
		reg("minecraft:golden_apple", 0.78F, 2, 0.30F, -4, null, 0.0F, "laowu.food.golden", false, false);
		reg("minecraft:enchanted_golden_apple", 0.60F, 3, 0.50F, -8, null, 0.0F, "laowu.food.legendary", false, false);

		// ======================== FARMER'S DELIGHT REFABRICATED (26.4.1) ========================
		// Fish & ocean delights (Laowu's absolute pinnacle!)
		reg("farmersdelight:cod_slice", 0.92F, 0, 0.08F, -1, ExpeditionTerrain.WATERSIDE, 0.08F, "laowu.food.fd_fish", true, false);
		reg("farmersdelight:salmon_slice", 0.88F, 0, 0.12F, -2, ExpeditionTerrain.WATERSIDE, 0.10F, "laowu.food.fd_fish", true, false);
		reg("farmersdelight:cooked_cod_slice", 0.86F, 0, 0.12F, -2, ExpeditionTerrain.WATERSIDE, 0.10F, "laowu.food.fd_fish", true, false);
		reg("farmersdelight:cooked_salmon_slice", 0.82F, 1, 0.16F, -3, ExpeditionTerrain.WATERSIDE, 0.12F, "laowu.food.fd_fish", true, false);
		reg("farmersdelight:cod_roll", 0.80F, 1, 0.18F, -3, ExpeditionTerrain.WATERSIDE, 0.14F, "laowu.food.fd_sushi", true, false);
		reg("farmersdelight:salmon_roll", 0.76F, 1, 0.22F, -4, ExpeditionTerrain.WATERSIDE, 0.16F, "laowu.food.fd_sushi", true, false);
		reg("farmersdelight:kelp_roll", 0.82F, 1, 0.14F, -2, ExpeditionTerrain.WATERSIDE, 0.14F, "laowu.food.fd_sushi", true, false);
		reg("farmersdelight:kelp_roll_slice", 0.88F, 0, 0.10F, -1, ExpeditionTerrain.WATERSIDE, 0.10F, "laowu.food.fd_sushi", true, false);
		reg("farmersdelight:fish_stew", 0.78F, 2, 0.26F, -4, ExpeditionTerrain.WATERSIDE, 0.18F, "laowu.food.fd_fish_feast", true, false);
		reg("farmersdelight:baked_cod_stew", 0.74F, 2, 0.30F, -4, ExpeditionTerrain.WATERSIDE, 0.20F, "laowu.food.fd_fish_feast", true, false);
		reg("farmersdelight:grilled_salmon", 0.70F, 2, 0.34F, -5, ExpeditionTerrain.WATERSIDE, 0.22F, "laowu.food.fd_fish_feast", true, false);
		reg("farmersdelight:squid_ink_pasta", 0.76F, 2, 0.28F, +3, ExpeditionTerrain.CAVERN, 0.16F, "laowu.food.fd_specialty", true, false);

		// Hearty feasts & plated dishes (balanced bonus rolls + rare ConvertTable slate luck)
		reg("farmersdelight:honey_glazed_ham", 0.74F, 2, 0.38F, -5, ExpeditionTerrain.LOWLAND, 0.16F, "laowu.food.fd_feast", true, false);
		reg("farmersdelight:roast_chicken", 0.76F, 2, 0.34F, -4, ExpeditionTerrain.LOWLAND, 0.16F, "laowu.food.fd_feast", true, false);
		reg("farmersdelight:shepherds_pie", 0.75F, 2, 0.34F, -4, ExpeditionTerrain.HIGHLAND, 0.18F, "laowu.food.fd_feast", true, false);
		reg("farmersdelight:steak_and_potatoes", 0.76F, 2, 0.28F, +2, ExpeditionTerrain.CAVERN, 0.14F, "laowu.food.fd_meal", true, false);
		reg("farmersdelight:roasted_mutton_chops", 0.76F, 2, 0.28F, +1, ExpeditionTerrain.HIGHLAND, 0.18F, "laowu.food.fd_meal", true, false);
		reg("farmersdelight:pasta_with_meatballs", 0.78F, 1, 0.26F, 0, ExpeditionTerrain.LOWLAND, 0.12F, "laowu.food.fd_meal", true, false);
		reg("farmersdelight:pasta_with_mutton_chop", 0.78F, 1, 0.26F, 0, ExpeditionTerrain.HIGHLAND, 0.14F, "laowu.food.fd_meal", true, false);
		reg("farmersdelight:beef_stew", 0.80F, 1, 0.22F, -1, ExpeditionTerrain.HIGHLAND, 0.14F, "laowu.food.warm_stew", true, false);
		reg("farmersdelight:chicken_soup", 0.82F, 1, 0.20F, -4, ExpeditionTerrain.HIGHLAND, 0.14F, "laowu.food.warm_stew", true, false);
		reg("farmersdelight:bone_broth", 0.80F, 1, 0.22F, +4, ExpeditionTerrain.CAVERN, 0.16F, "laowu.food.warm_stew", true, false);
		reg("farmersdelight:noodle_soup", 0.80F, 1, 0.20F, -3, ExpeditionTerrain.LOWLAND, 0.12F, "laowu.food.warm_stew", true, false);
		reg("farmersdelight:pumpkin_soup", 0.82F, 1, 0.18F, -3, ExpeditionTerrain.HIGHLAND, 0.14F, "laowu.food.warm_stew", true, false);
		reg("farmersdelight:vegetable_soup", 0.84F, 1, 0.16F, -3, ExpeditionTerrain.LOWLAND, 0.12F, "laowu.food.warm_stew", true, false);
		reg("farmersdelight:onion_soup", 0.84F, 1, 0.16F, -1, ExpeditionTerrain.CAVERN, 0.10F, "laowu.food.warm_stew", true, false);
		reg("farmersdelight:stuffed_pumpkin", 0.78F, 2, 0.26F, -3, ExpeditionTerrain.LOWLAND, 0.14F, "laowu.food.fd_feast", true, false);
		reg("farmersdelight:ratatouille", 0.82F, 1, 0.20F, -2, ExpeditionTerrain.LOWLAND, 0.14F, "laowu.food.fd_meal", true, false);
		reg("farmersdelight:mushroom_rice", 0.82F, 1, 0.20F, -2, ExpeditionTerrain.CAVERN, 0.16F, "laowu.food.fd_meal", true, false);
		reg("farmersdelight:fried_rice", 0.80F, 1, 0.18F, -1, ExpeditionTerrain.LOWLAND, 0.12F, "laowu.food.fd_meal", true, false);
		reg("farmersdelight:vegetable_noodles", 0.82F, 1, 0.18F, -2, ExpeditionTerrain.LOWLAND, 0.12F, "laowu.food.fd_meal", true, false);
		reg("farmersdelight:bacon_and_eggs", 0.78F, 1, 0.20F, +1, null, 0.0F, "laowu.food.fd_meal", true, false);

		// Sandwiches, wraps & portable rations (speedy travel)
		reg("farmersdelight:hamburger", 0.76F, 1, 0.18F, +1, null, 0.0F, "laowu.food.fd_snack", true, false);
		reg("farmersdelight:bacon_sandwich", 0.78F, 1, 0.16F, +1, null, 0.0F, "laowu.food.fd_snack", true, false);
		reg("farmersdelight:chicken_sandwich", 0.78F, 1, 0.16F, -1, null, 0.0F, "laowu.food.fd_snack", true, false);
		reg("farmersdelight:egg_sandwich", 0.82F, 0, 0.14F, -1, null, 0.0F, "laowu.food.fd_snack", true, false);
		reg("farmersdelight:mutton_wrap", 0.76F, 1, 0.18F, 0, ExpeditionTerrain.HIGHLAND, 0.14F, "laowu.food.fd_snack", true, false);
		reg("farmersdelight:dumplings", 0.80F, 1, 0.18F, -2, null, 0.0F, "laowu.food.fd_snack", true, false);
		reg("farmersdelight:barbecue_stick", 0.78F, 1, 0.16F, +3, ExpeditionTerrain.NETHER, 0.14F, "laowu.food.fd_snack", true, false);
		reg("farmersdelight:smoked_ham", 0.80F, 1, 0.20F, +2, ExpeditionTerrain.HIGHLAND, 0.12F, "laowu.food.hearty_meat", true, false);
		reg("farmersdelight:cabbage_rolls", 0.84F, 1, 0.14F, -2, ExpeditionTerrain.LOWLAND, 0.10F, "laowu.food.fd_snack", true, false);
		reg("farmersdelight:stuffed_potato", 0.82F, 1, 0.14F, -1, ExpeditionTerrain.CAVERN, 0.12F, "laowu.food.fd_snack", true, false);

		// Drinks, salads & sweets (terrain specialty + soothing or speed)
		reg("farmersdelight:hot_cocoa", 0.78F, 0, 0.16F, -7, ExpeditionTerrain.HIGHLAND, 0.22F, "laowu.food.fd_warm_drink", true, false);
		reg("farmersdelight:milk_bottle", 0.86F, 0, 0.12F, -8, ExpeditionTerrain.HIGHLAND, 0.12F, "laowu.food.soothing", true, false);
		reg("farmersdelight:apple_cider", 0.72F, 0, 0.16F, +4, ExpeditionTerrain.LOWLAND, 0.14F, "laowu.food.fd_speed_drink", true, false);
		reg("farmersdelight:melon_juice", 0.74F, 0, 0.14F, -3, ExpeditionTerrain.NETHER, 0.16F, "laowu.food.fd_cool_drink", true, false);
		reg("farmersdelight:melon_popsicle", 0.74F, 0, 0.14F, -4, ExpeditionTerrain.NETHER, 0.18F, "laowu.food.fd_cool_drink", true, false);
		reg("farmersdelight:glow_berry_custard", 0.76F, 1, 0.26F, -4, ExpeditionTerrain.CAVERN, 0.24F, "laowu.food.glow", true, false);
		reg("farmersdelight:gleaming_salad", 0.74F, 1, 0.28F, -3, ExpeditionTerrain.THE_END, 0.22F, "laowu.food.fd_specialty", true, false);
		reg("farmersdelight:nether_salad", 0.72F, 1, 0.24F, +5, ExpeditionTerrain.NETHER, 0.26F, "laowu.food.fd_nether", true, false);
		reg("farmersdelight:fruit_salad", 0.82F, 1, 0.16F, -4, ExpeditionTerrain.LOWLAND, 0.12F, "laowu.food.sweet_feast", true, false);
		reg("farmersdelight:mixed_salad", 0.84F, 0, 0.14F, -2, ExpeditionTerrain.LOWLAND, 0.10F, "laowu.food.fd_snack", true, false);
		reg("farmersdelight:sweet_berry_cheesecake_slice", 0.80F, 1, 0.20F, -5, ExpeditionTerrain.HIGHLAND, 0.14F, "laowu.food.sweet_feast", true, false);
		reg("farmersdelight:apple_pie_slice", 0.82F, 1, 0.16F, -4, ExpeditionTerrain.LOWLAND, 0.12F, "laowu.food.sweet_feast", true, false);
		reg("farmersdelight:chocolate_pie_slice", 0.78F, 1, 0.18F, -3, ExpeditionTerrain.HIGHLAND, 0.12F, "laowu.food.sweet_feast", true, false);
		reg("farmersdelight:honey_cookie", 0.78F, 0, 0.12F, -4, ExpeditionTerrain.LOWLAND, 0.10F, "laowu.food.swift_snack", true, false);
		reg("farmersdelight:sweet_berry_cookie", 0.78F, 0, 0.12F, -3, ExpeditionTerrain.HIGHLAND, 0.10F, "laowu.food.swift_snack", true, false);

		// Hilarious XM provoke foods & Laowu signature soothing treat!
		reg("farmersdelight:dog_food", 0.64F, 1, 0.18F, +18, null, 0.0F, "laowu.food.fd_dog_food", true, true);
		reg("farmersdelight:rotten_tomato", 0.78F, 0, 0.05F, +12, null, 0.0F, "laowu.food.fd_rotten", true, true);
		reg("laowu:catnip_treat", 0.80F, 1, 0.18F, -10, null, 0.0F, "laowu.food.catnip", false, false);
	}

	private FoodBonusRegistry() {
	}

	private static void reg(
		String id,
		float durationMultiplier,
		int bonusRolls,
		float rareChanceBonus,
		int laowuDelta,
		@Nullable ExpeditionTerrain favoredTerrain,
		float favoredExtraRareBonus,
		String flavorKey,
		boolean fdSpecial,
		boolean provoke
	) {
		EXACT_EFFECTS.put(id, new FoodEffect(
			id, durationMultiplier, bonusRolls, rareChanceBonus, laowuDelta,
			favoredTerrain, favoredExtraRareBonus, flavorKey, fdSpecial, provoke
		));
	}

	public static Map<String, FoodEffect> exactEffects() {
		return Collections.unmodifiableMap(EXACT_EFFECTS);
	}

	/** Pure ID lookup checking datapack exact overrides first, then curated built-in table. */
	@Nullable
	public static FoodEffect lookupById(String itemId) {
		if (itemId == null || itemId.isEmpty()) {
			return null;
		}
		FoodEffect override = ExpeditionDataManager.current().foodExactOverrides().get(itemId);
		if (override != null) {
			return override;
		}
		return EXACT_EFFECTS.get(itemId);
	}

	/**
	 * Resolves a food effect by item ID including datapack overrides, tag rules, and {@link DataComponents#FOOD} fallbacks
	 * (used for legacy save migration when an expedition predated explicit FoodEffect persistence).
	 */
	public static FoodEffect resolveById(String itemId) {
		if (itemId == null || itemId.isEmpty()) {
			return FoodEffect.NONE;
		}
		FoodEffect exact = lookupById(itemId);
		if (exact != null) {
			return exact;
		}
		return ConvertTableCompat.resolveItem(itemId)
			.map(item -> resolve(new ItemStack(item, 1)))
			.orElse(FoodEffect.NONE);
	}

	public static boolean isProvokeFood(ItemStack stack) {
		return resolve(stack).provokeFood();
	}

	public static boolean isAcceptedExpeditionFood(ItemStack stack) {
		return resolve(stack).isValid();
	}

	public static FoodEffect resolve(ItemStack stack) {
		if (stack.isEmpty()) {
			return FoodEffect.NONE;
		}
		Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
		String idStr = id.toString();

		// 1) Datapack exact item override (reloadable via /reload!)
		ExpeditionDataManager.DataSnapshot data = ExpeditionDataManager.current();
		FoodEffect dpExact = data.foodExactOverrides().get(idStr);
		if (dpExact != null) {
			return dpExact;
		}

		// 2) Curated built-in Vanilla / Farmer's Delight / Laowu table
		FoodEffect exact = EXACT_EFFECTS.get(idStr);
		if (exact != null) {
			return exact;
		}

		// 3) Datapack item-tag rules (zero-code compatibility with Ocean's Delight, Nether's Delight & custom food mods!)
		for (ExpeditionDataManager.FoodOverrideRule rule : data.foodTagOverrides()) {
			Identifier tagId = Identifier.tryParse(rule.tagId());
			if (tagId != null && stack.is(TagKey.create(Registries.ITEM, tagId))) {
				FoodEffect tpl = rule.effect();
				return new FoodEffect(
					idStr, tpl.durationMultiplier(), tpl.bonusRolls(), tpl.rareChanceBonus(), tpl.laowuDelta(),
					tpl.favoredTerrain(), tpl.favoredExtraRareBonus(), tpl.flavorTranslationKey(),
					tpl.farmersDelightSpecial(), tpl.provokeFood()
				);
			}
		}

		// 4) Graceful Farmer's Delight tag-based classification for any additional/addon FD foods
		if (stack.is(FD_FEASTS)) {
			return new FoodEffect(idStr, 0.76F, 2, 0.34F, -4, null, 0.0F, "laowu.food.fd_feast", true, false);
		}
		if (stack.is(FD_MEALS)) {
			return new FoodEffect(idStr, 0.80F, 1, 0.22F, -2, null, 0.0F, "laowu.food.fd_meal", true, false);
		}
		if (stack.is(FD_PIES) || stack.is(FD_SWEETS)) {
			return new FoodEffect(idStr, 0.82F, 1, 0.16F, -4, null, 0.0F, "laowu.food.sweet_feast", true, false);
		}
		if (stack.is(FD_DRINKS)) {
			return new FoodEffect(idStr, 0.78F, 0, 0.14F, -3, null, 0.0F, "laowu.food.fd_speed_drink", true, false);
		}
		if (stack.is(FD_SNACKS)) {
			return new FoodEffect(idStr, 0.82F, 0, 0.12F, 0, null, 0.0F, "laowu.food.fd_snack", true, false);
		}

		// 5) Generic fallback for any edible vanilla or third-party mod food via DataComponents.FOOD
		FoodProperties food = stack.get(DataComponents.FOOD);
		if (food != null) {
			return fromNutrition(idStr, food.nutrition(), food.saturation(), "farmersdelight".equals(id.getNamespace()));
		}

		return FoodEffect.NONE;
	}

	/** Pure nutrition/saturation fallback calculation (shared with unit tests). */
	public static FoodEffect fromNutrition(String itemId, int nutrition, float saturation, boolean farmersDelightNamespace) {
		float score = nutrition + saturation;
		float durMult = Math.max(0.75F, 1.02F - score * 0.012F);
		int bonusRolls = score >= 14.0F ? 1 : 0;
		float rareBonus = Math.min(0.22F, score * 0.011F);
		return new FoodEffect(itemId, durMult, bonusRolls, rareBonus, 0, null, 0.0F,
			farmersDelightNamespace ? "laowu.food.fd_meal" : "laowu.food.generic", farmersDelightNamespace, false);
	}
}
