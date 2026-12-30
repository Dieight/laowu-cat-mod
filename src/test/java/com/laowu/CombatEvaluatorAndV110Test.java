package com.laowu;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCatNames;
import com.laowu.cat.LaowuCombatEvaluator;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CombatEvaluatorAndV110Test {
	@Test
	void heightAdvantageShiftsScoreAndDecisionMonotonically() {
		var lowGround = LaowuCombatEvaluator.evaluate(new LaowuCombatEvaluator.Context(
			64.0, 67.0, 14.0F, 18.0F, 14.0F, 18.0F, 52, 52, true, false, true
		));
		var levelGround = LaowuCombatEvaluator.evaluate(new LaowuCombatEvaluator.Context(
			64.0, 64.0, 14.0F, 18.0F, 14.0F, 18.0F, 52, 52, true, false, true
		));
		var highGround = LaowuCombatEvaluator.evaluate(new LaowuCombatEvaluator.Context(
			67.0, 64.0, 14.0F, 18.0F, 14.0F, 18.0F, 52, 52, true, false, true
		));

		assertTrue(lowGround.heightFactor() < levelGround.heightFactor(), "Low ground must penalize height factor");
		assertTrue(levelGround.heightFactor() < highGround.heightFactor(), "High ground must boost height factor");
		assertTrue(lowGround.advantageScore() < levelGround.advantageScore());
		assertTrue(levelGround.advantageScore() < highGround.advantageScore());
		assertEquals(LaowuCombatEvaluator.TacticalDecision.ATTACK, highGround.decision(),
			"High ground advantage should empower an attack decision");
	}

	@Test
	void lowHealthTriggersSafeRetreatAndNonLethalDuelFloorProtectsCats() {
		var injured = LaowuCombatEvaluator.evaluate(new LaowuCombatEvaluator.Context(
			64.0, 64.0, 4.0F, 18.0F, 16.0F, 18.0F, 88, 50, true, true, true
		));
		assertTrue(injured.mustYieldDuel(), "Injured cat at <=28% HP must yield cat duel safely");
		assertEquals(LaowuCombatEvaluator.TacticalDecision.RETREAT, injured.decision());

		// Non-lethal damage clamp must NEVER drop a tamed or wild cat to lethal HP even under extreme spikes
		float clampedTamed = LaowuCombatEvaluator.clampNonLethalDuelDamage(5.0F, 18.0F, true, 10.0F);
		assertTrue(5.0F - clampedTamed >= 3.5F, "Tamed cat HP after duel strike must stay safely above floor");
		assertEquals(0.0F, LaowuCombatEvaluator.clampNonLethalDuelDamage(3.0F, 18.0F, true, 5.0F));
		float extremeSpike = LaowuCombatEvaluator.clampNonLethalDuelDamage(22.88F, 22.88F, true, 999.0F);
		assertTrue(22.88F - extremeSpike >= 4.55F, "Extreme cat-to-cat hit must still preserve safe floor");
		float afterFloor = 22.88F - extremeSpike;
		assertEquals(0.0F, LaowuCombatEvaluator.clampNonLethalDuelDamage(afterFloor, 22.88F, true, 10.0F),
			"Repeated strikes at floor must deal 0 damage");
		float clampedWild = LaowuCombatEvaluator.clampNonLethalDuelDamage(3.5F, 10.0F, false, 6.0F);
		assertTrue(3.5F - clampedWild >= 2.0F, "Wild cat HP after duel strike must stay safely non-lethal");
	}

	@Test
	void wildFeralCatsAreFiercerThanTamedHousecatsAndOwnerAffinityScalesDuelChance() {
		// At identical HP and XM away from home, a wild feral cat is fiercer than a tamed housecat
		var wildStray = LaowuCombatEvaluator.evaluate(new LaowuCombatEvaluator.Context(
			64.0, 64.0, 14.0F, 16.0F, 14.0F, 16.0F, 65, 65, false, false, true
		));
		var tameAway = LaowuCombatEvaluator.evaluate(new LaowuCombatEvaluator.Context(
			64.0, 64.0, 14.0F, 16.0F, 14.0F, 16.0F, 65, 65, true, false, true
		));
		var boldHomeTamed = LaowuCombatEvaluator.evaluate(new LaowuCombatEvaluator.Context(
			64.0, 64.0, 16.0F, 18.0F, 14.0F, 18.0F, 92, 50, true, true, true
		));
		assertTrue(wildStray.advantageScore() > tameAway.advantageScore(),
			"Healthy wild stray should be fiercer than an away-from-home tamed cat at equal stats");
		assertEquals(LaowuCombatEvaluator.TacticalDecision.ATTACK, boldHomeTamed.decision());

		// Spontaneous Cat Duel probability: same-owner << different-owner < wild/feral
		float sameOwner = LaowuCombatEvaluator.spontaneousDuelChance(true, true, true, 75, 75);
		float diffOwner = LaowuCombatEvaluator.spontaneousDuelChance(true, true, false, 75, 75);
		float wildVsTame = LaowuCombatEvaluator.spontaneousDuelChance(false, true, false, 75, 75);
		float wildVsWild = LaowuCombatEvaluator.spontaneousDuelChance(false, false, false, 75, 75);
		assertTrue(sameOwner > 0.0F && sameOwner < 0.05F, "Same-owner cats should rarely duel spontaneously: " + sameOwner);
		assertTrue(diffOwner > sameOwner * 4.0F, "Different-owner cats should duel much more readily than same-owner");
		assertTrue(wildVsTame > diffOwner, "Wild stray vs tamed should elevate duel probability further");
		assertTrue(wildVsWild >= wildVsTame, "Two wild strays should have highest territorial duel probability");

		// Feral grab bite-back chance: tamed=0, low XM=0, injured=0, healthy fierce wild > 0.35 and monotonic
		assertEquals(0.0F, LaowuCombatEvaluator.feralGrabBiteChance(true, 95, 1.0F));
		assertEquals(0.0F, LaowuCombatEvaluator.feralGrabBiteChance(false, 45, 1.0F));
		assertEquals(0.0F, LaowuCombatEvaluator.feralGrabBiteChance(false, 90, 0.40F));
		float bite55 = LaowuCombatEvaluator.feralGrabBiteChance(false, 55, 0.85F);
		float bite85 = LaowuCombatEvaluator.feralGrabBiteChance(false, 85, 0.85F);
		float bite100 = LaowuCombatEvaluator.feralGrabBiteChance(false, 100, 1.0F);
		assertTrue(bite55 >= 0.35F && bite85 > bite55 && bite100 > bite85 && bite100 <= 0.86F);
	}

	@Test
	void v120ActionStatesSoundsRecipesAnd9TutorialAdvancementsAreComplete() throws Exception {
		// 17 action states (including STANDOFF, CARRIED & EARTH_SLAM) with 4 distinct duel entry animations
		assertEquals(17, LaowuActionState.values().length);
		assertTrue(LaowuActionState.EARTH_SLAM.isCombatAction(), "EARTH_SLAM must be a combat action");
		int entryCount = 0;
		for (LaowuActionState st : LaowuActionState.values()) {
			assertEquals(st, LaowuActionState.byId(st.id()));
			if (st.isDuelEntry()) entryCount++;
		}
		assertEquals(4, entryCount, "Expected 4 distinct cat duel entry animations");

		// Verify sounds.json references exist as non-empty OGG files on classpath
		try (InputStream in = getClass().getResourceAsStream("/assets/laowu/sounds.json")) {
			assertNotNull(in, "Missing sounds.json");
			JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			assertTrue(root.size() >= 14, "Expected >=14 sound events, got " + root.size());
			int totalFiles = 0;
			for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
				for (JsonElement s : entry.getValue().getAsJsonObject().getAsJsonArray("sounds")) {
					String path = s.getAsString().replace("laowu:", "");
					try (InputStream ogg = getClass().getResourceAsStream("/assets/laowu/sounds/" + path + ".ogg")) {
						assertNotNull(ogg, "Missing OGG resource: " + path);
						byte[] header = ogg.readNBytes(4);
						assertEquals("OggS", new String(header, StandardCharsets.US_ASCII), "Invalid OGG header in " + path);
						totalFiles++;
					}
				}
			}
			assertEquals(62, totalFiles, "Expected all 62 OGG sound files to be referenced and valid");
		}

		// Verify all 11 vanilla tutorial advancements & 3 recipes exist and parse cleanly
		for (String adv : List.of("root", "first_nest", "keepsake_resonance", "grab_and_toss", "big_nest",
			"first_diary", "dispatch_board", "nest_rest", "elder_whisper", "cat_duel", "dog_food_rage")) {
			try (InputStream in = getClass().getResourceAsStream("/data/laowu/advancement/" + adv + ".json")) {
				assertNotNull(in, "Missing tutorial advancement: " + adv);
				JsonObject obj = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
				assertTrue(obj.has("display") && obj.has("criteria"), "Malformed advancement: " + adv);
			}
		}
		for (String rec : List.of("cat_nest", "elder_whisper", "dispatch_board")) {
			try (InputStream in = getClass().getResourceAsStream("/data/laowu/recipe/" + rec + ".json")) {
				assertNotNull(in, "Missing recipe: " + rec);
				JsonObject obj = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
				assertTrue(obj.has("result"), "Malformed recipe: " + rec);
			}
		}
	}

	@Test
	void coatNamesCoverAll11VanillaVariantsDistinctlyAndFallbackCleanly() {
		List<String> variants = List.of(
			"red", "tabby", "calico", "black", "all_black", "white",
			"siamese", "british_shorthair", "persian", "ragdoll", "jellie"
		);
		Set<String> keys = new HashSet<>();
		for (String v : variants) {
			String key = LaowuCatNames.coatKeyForVariantPath(v);
			assertTrue(key.startsWith(LaowuCatNames.COAT_KEY_PREFIX), "Expected coat key for " + v + ", got " + key);
			keys.add(key);
		}
		assertEquals(11, keys.size(), "All 11 vanilla cat variants must map to distinct default coat name keys");
		assertEquals(LaowuCatNames.DEFAULT_KEY, LaowuCatNames.coatKeyForVariantPath("unknown_mod_coat"));
		assertEquals(LaowuCatNames.DEFAULT_KEY, LaowuCatNames.coatKeyForVariantPath(""));
		assertEquals("麻薯大王", LaowuCatNames.resolveDisplayString("麻薯大王"));
	}
}
