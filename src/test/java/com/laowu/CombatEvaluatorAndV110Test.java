package com.laowu;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCombatEvaluator;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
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
	void laowuValueAndTamedHomeTurfWeightCombatCourage() {
		var timidWild = LaowuCombatEvaluator.evaluate(new LaowuCombatEvaluator.Context(
			64.0, 64.0, 8.0F, 10.0F, 14.0F, 18.0F, 15, 75, false, false, true
		));
		var boldHomeTamed = LaowuCombatEvaluator.evaluate(new LaowuCombatEvaluator.Context(
			64.0, 64.0, 16.0F, 18.0F, 14.0F, 18.0F, 92, 50, true, true, true
		));
		assertTrue(timidWild.advantageScore() < boldHomeTamed.advantageScore());
		assertEquals(LaowuCombatEvaluator.TacticalDecision.RETREAT, timidWild.decision());
		assertEquals(LaowuCombatEvaluator.TacticalDecision.ATTACK, boldHomeTamed.decision());
	}

	@Test
	void v110ActionStatesSoundsRecipesAnd9TutorialAdvancementsAreComplete() throws Exception {
		// 14 action states with 4 distinct duel entry animations
		assertEquals(14, LaowuActionState.values().length);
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
			assertTrue(root.size() >= 11, "Expected >=11 sound events, got " + root.size());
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
			assertEquals(23, totalFiles, "Expected all 23 OGG sound files to be referenced and valid");
		}

		// Verify all 9 vanilla tutorial advancements & 3 recipes exist and parse cleanly
		for (String adv : List.of("root", "first_nest", "big_nest", "first_diary", "dispatch_board",
			"nest_rest", "elder_whisper", "cat_duel", "dog_food_rage")) {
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
}
