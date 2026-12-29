package com.laowu;

import com.laowu.expedition.ConvertTableCompat;
import com.laowu.expedition.ExpeditionTerrain;
import com.laowu.expedition.FoodBonusRegistry;
import com.laowu.expedition.FoodEffect;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FoodAndCompatTest {

	@Test
	void vanillaAndFarmersDelightFoodsGrantDistinctBuffs() {
		FoodEffect cod = FoodBonusRegistry.lookupById("minecraft:cooked_cod");
		FoodEffect grilledSalmon = FoodBonusRegistry.lookupById("farmersdelight:grilled_salmon");
		FoodEffect hotCocoa = FoodBonusRegistry.lookupById("farmersdelight:hot_cocoa");
		FoodEffect netherSalad = FoodBonusRegistry.lookupById("farmersdelight:nether_salad");
		FoodEffect dogFood = FoodBonusRegistry.lookupById("farmersdelight:dog_food");

		assertNotNull(cod);
		assertNotNull(grilledSalmon);
		assertNotNull(hotCocoa);
		assertNotNull(netherSalad);
		assertNotNull(dogFood);

		// Farmer's Delight grilled salmon beats basic cooked cod on waterside expeditions
		assertTrue(grilledSalmon.effectiveRareBonus(ExpeditionTerrain.WATERSIDE)
			> cod.effectiveRareBonus(ExpeditionTerrain.WATERSIDE));
		assertTrue(grilledSalmon.effectiveBonusRolls(ExpeditionTerrain.WATERSIDE)
			> cod.effectiveBonusRolls(ExpeditionTerrain.WATERSIDE));
		assertTrue(grilledSalmon.durationMultiplier() < cod.durationMultiplier());

		// Hot cocoa favors frost highlands & lowers Laowu grumpiness
		assertEquals(ExpeditionTerrain.HIGHLAND, hotCocoa.favoredTerrain());
		assertTrue(hotCocoa.laowuDelta() < 0);
		assertTrue(hotCocoa.effectiveRareBonus(ExpeditionTerrain.HIGHLAND)
			> hotCocoa.effectiveRareBonus(ExpeditionTerrain.LOWLAND));

		// Nether salad favors Nether expeditions
		assertEquals(ExpeditionTerrain.NETHER, netherSalad.favoredTerrain());
		assertTrue(netherSalad.effectiveDurationTicks(ExpeditionTerrain.NETHER, 50, 1.0F)
			< netherSalad.effectiveDurationTicks(ExpeditionTerrain.THE_END, 50, 1.0F));

		// Dog food provokes massive Laowu XM spike + furious sprint speed!
		assertTrue(dogFood.provokeFood());
		assertTrue(dogFood.laowuDelta() >= 15);
		assertTrue(dogFood.durationMultiplier() <= 0.70F);
	}

	@Test
	void convertTableFrostBiosphereLandformsAndEconomyCapsAreRespected() {
		// Overworld terrains map 1:1 onto ConvertTable Frost v0.5 landforms
		assertEquals("low", ExpeditionTerrain.LOWLAND.convertTableLandform());
		assertEquals("high", ExpeditionTerrain.HIGHLAND.convertTableLandform());
		assertEquals("water", ExpeditionTerrain.WATERSIDE.convertTableLandform());
		assertEquals("cave", ExpeditionTerrain.CAVERN.convertTableLandform());
		assertFalse(ExpeditionTerrain.NETHER.hasConvertTableBiosphere());
		assertFalse(ExpeditionTerrain.THE_END.hasConvertTableBiosphere());

		// All four Overworld terrains expose Frost v0.5 catalysts & official slate IDs
		for (ExpeditionTerrain t : new ExpeditionTerrain[]{
			ExpeditionTerrain.LOWLAND, ExpeditionTerrain.HIGHLAND,
			ExpeditionTerrain.WATERSIDE, ExpeditionTerrain.CAVERN
		}) {
			assertFalse(ConvertTableCompat.catalystsFor(t).isEmpty(), "Catalysts missing for " + t);
			assertFalse(ConvertTableCompat.slatesFor(t).isEmpty(), "Slates missing for " + t);
		}

		// Official Frost v0.5 slate IDs match GYPp1us/ConvertTable spec
		assertTrue(ConvertTableCompat.slatesFor(ExpeditionTerrain.LOWLAND).contains("convert_table:boughbound_reverie"));
		assertTrue(ConvertTableCompat.slatesFor(ExpeditionTerrain.WATERSIDE).contains("convert_table:stillwater_palimpsest"));
		assertTrue(ConvertTableCompat.slatesFor(ExpeditionTerrain.HIGHLAND).contains("convert_table:unwrought_facet"));
		assertTrue(ConvertTableCompat.slatesFor(ExpeditionTerrain.LOWLAND).contains("convert_table:unbroken_cognizance"));

		// Economy guardrail: cheap rations without artifact resonance never drop slates; max chance capped at 0.22
		assertEquals(0.0F, ConvertTableCompat.computeSlateChance(ExpeditionTerrain.LOWLAND, 0.05F, 80, false));
		assertEquals(0.0F, ConvertTableCompat.computeSlateChance(ExpeditionTerrain.NETHER, 0.50F, 100, true));

		float highQualityChance = ConvertTableCompat.computeSlateChance(ExpeditionTerrain.WATERSIDE, 0.40F, 95, true);
		assertTrue(highQualityChance > 0.08F && highQualityChance <= 0.22F,
			"Slate chance must stay strictly capped at 0.22, got " + highQualityChance);

		// Keepsake resonance detects both ConvertTable artifacts & matching terrain catalysts
		assertTrue(ConvertTableCompat.isResonantKeepsakeId("convert_table:quaestio_kytiai", ExpeditionTerrain.HIGHLAND));
		assertTrue(ConvertTableCompat.isResonantKeepsakeId("minecraft:pink_tulip", ExpeditionTerrain.HIGHLAND));
		assertFalse(ConvertTableCompat.isResonantKeepsakeId("minecraft:cobblestone", ExpeditionTerrain.WATERSIDE));
	}
}
