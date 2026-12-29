package com.laowu;

import com.laowu.expedition.ConvertTableCompat;
import com.laowu.expedition.ExpeditionDataManager;
import com.laowu.expedition.ExpeditionTerrain;
import com.laowu.expedition.FoodBonusRegistry;
import com.laowu.expedition.FoodEffect;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FoodAndCompatTest {

	@BeforeAll
	static void bootstrapRegistries() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@BeforeEach
	void resetData() {
		ExpeditionDataManager.resetToBundledDefaults();
	}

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
	void genericFallbackFoodLikeBreadPreservesExactBuffAcrossSerializationAndCrossesSlateGate() {
		// Vanilla bread has nutrition=5, saturation=6.0 -> rareChanceBonus = (5 + 6) * 0.011 = 0.121 (>= 0.12 slate gate)
		FoodEffect breadResolved = FoodBonusRegistry.fromNutrition("minecraft:bread", 5, 6.0F, false);
		FoodEffect cookie = FoodBonusRegistry.lookupById("minecraft:cookie");

		assertTrue(breadResolved.isValid());
		assertNotNull(cookie);
		assertEquals(0.121F, breadResolved.rareChanceBonus(), 0.0005F);
		assertTrue(breadResolved.rareChanceBonus() >= 0.12F,
			"Bread rare bonus should cross 0.12 slate gate, got " + breadResolved.rareChanceBonus());

		// NBT save/load round-trip preserves every single field identically without downgrading to 0.08
		TagValueOutput out = TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
		breadResolved.save(out);
		CompoundTag saved = out.buildResult();
		FoodEffect loaded = FoodEffect.load(TagValueInput.create(
			ProblemReporter.DISCARDING, HolderLookup.Provider.create(Stream.empty()), saved));
		assertEquals(breadResolved, loaded);

		// Bread qualifies for slate chance (>0), while low-tier cookie (0.06 < 0.12) does not
		assertTrue(ConvertTableCompat.computeSlateChance(ExpeditionTerrain.LOWLAND,
			loaded.effectiveRareBonus(ExpeditionTerrain.LOWLAND), 50, false) > 0.0F);
		assertEquals(0.0F, ConvertTableCompat.computeSlateChance(ExpeditionTerrain.LOWLAND,
			cookie.effectiveRareBonus(ExpeditionTerrain.LOWLAND), 80, false));
	}

	@Test
	void convertTableFrostBiosphereLandformsAndEconomyCapsAreRespected() {
		assertEquals("low", ExpeditionTerrain.LOWLAND.convertTableLandform());
		assertEquals("high", ExpeditionTerrain.HIGHLAND.convertTableLandform());
		assertEquals("water", ExpeditionTerrain.WATERSIDE.convertTableLandform());
		assertEquals("cave", ExpeditionTerrain.CAVERN.convertTableLandform());
		assertFalse(ExpeditionTerrain.NETHER.hasConvertTableBiosphere());
		assertFalse(ExpeditionTerrain.THE_END.hasConvertTableBiosphere());

		// Economy guardrail: cheap rations without artifact resonance never drop slates; max chance capped at 0.22
		assertEquals(0.0F, ConvertTableCompat.computeSlateChance(ExpeditionTerrain.LOWLAND, 0.05F, 80, false));
		assertEquals(0.0F, ConvertTableCompat.computeSlateChance(ExpeditionTerrain.NETHER, 0.50F, 100, true));

		float highQualityChance = ConvertTableCompat.computeSlateChance(ExpeditionTerrain.WATERSIDE, 0.40F, 95, true);
		assertTrue(highQualityChance > 0.08F && highQualityChance <= 0.22F,
			"Slate chance must stay strictly capped at 0.22, got " + highQualityChance);

		// Keepsake resonance detects both ConvertTable artifacts & matching terrain catalysts
		assertTrue(ConvertTableCompat.isResonantKeepsakeId("convert_table:quaestio_kytiai", ExpeditionTerrain.HIGHLAND));
		assertTrue(ConvertTableCompat.isResonantKeepsakeId("minecraft:pink_tulip", ExpeditionTerrain.HIGHLAND));
		assertTrue(ConvertTableCompat.isResonantKeepsakeId("minecraft:water_bucket", ExpeditionTerrain.CAVERN));
		assertFalse(ConvertTableCompat.isResonantKeepsakeId("minecraft:cobblestone", ExpeditionTerrain.WATERSIDE));
	}
}
