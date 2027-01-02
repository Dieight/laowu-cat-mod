package com.laowu;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCatNames;
import com.laowu.cat.LaowuCombatEvaluator;
import com.laowu.nest.CatNestMatcher;
import net.minecraft.core.BlockPos;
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
		// 19 action states (including STANDOFF, CARRIED, EARTH_SLAM, CHASE_SPRINT & VICTORY_GROOM) with 4 distinct duel entries
		assertEquals(19, LaowuActionState.values().length);
		assertTrue(LaowuActionState.EARTH_SLAM.isCombatAction(), "EARTH_SLAM must be a combat action");
		assertTrue(LaowuActionState.CHASE_SPRINT.isAggressiveStance(), "CHASE_SPRINT must be an aggressive stance");
		int entryCount = 0;
		for (LaowuActionState st : LaowuActionState.values()) {
			assertEquals(st, LaowuActionState.byId(st.id()));
			if (st.isDuelEntry()) entryCount++;
		}
		assertEquals(4, entryCount, "Expected 4 distinct cat duel entry animations");

		// Verify sounds.json references exist as non-empty OGG files on classpath (all 62 unchanged per user instruction!)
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

		// Verify all 12 vanilla tutorial advancements & 5 recipes exist and parse cleanly
		for (String adv : List.of("root", "first_nest", "keepsake_resonance", "grab_and_toss", "big_nest",
			"first_diary", "dispatch_board", "nest_rest", "elder_whisper", "cat_duel", "dog_food_rage", "gentle_petting")) {
			try (InputStream in = getClass().getResourceAsStream("/data/laowu/advancement/" + adv + ".json")) {
				assertNotNull(in, "Missing tutorial advancement: " + adv);
				JsonObject obj = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
				assertTrue(obj.has("display") && obj.has("criteria"), "Malformed advancement: " + adv);
			}
		}
		for (String rec : List.of("cat_nest", "elder_whisper", "dispatch_board", "cat_teaser", "catnip_treat")) {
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

	@Test
	void catNestMatcherNeverDuplicatesSingleCatAcrossMultipleNestsAndPrioritizesFedNests() {
		BlockPos n1 = new BlockPos(0, 64, 0);
		BlockPos n2 = new BlockPos(1, 64, 0);
		BlockPos n3 = new BlockPos(0, 64, 1);
		BlockPos n4 = new BlockPos(1, 64, 1);
		java.util.UUID cat1 = java.util.UUID.fromString("00000000-0000-0000-0000-000000000001");
		java.util.UUID cat2 = java.util.UUID.fromString("00000000-0000-0000-0000-000000000002");

		// A) 4 empty nests, 1 unbound cat closest to n1 -> ONLY n1 gets cat1; 3 nests stay vacant!
		List<CatNestMatcher.UnboundNestSlot> fourUnfed = List.of(
			new CatNestMatcher.UnboundNestSlot(n1, false),
			new CatNestMatcher.UnboundNestSlot(n2, false),
			new CatNestMatcher.UnboundNestSlot(n3, false),
			new CatNestMatcher.UnboundNestSlot(n4, false)
		);
		Map<BlockPos, java.util.UUID> oneCatMatch = CatNestMatcher.matchOneToOne(
			fourUnfed,
			List.of(new CatNestMatcher.UnboundCatCandidate(cat1, 0.3, 64.0, 0.2))
		);
		assertEquals(1, oneCatMatch.size(), "1 cat must match at most 1 of 4 empty nests");
		assertEquals(cat1, oneCatMatch.get(n1));

		// B) 4 empty nests, 2 unbound cats -> 2 distinct nests matched to 2 distinct cats!
		Map<BlockPos, java.util.UUID> twoCatMatch = CatNestMatcher.matchOneToOne(
			fourUnfed,
			List.of(
				new CatNestMatcher.UnboundCatCandidate(cat1, 0.4, 64.0, 0.4),
				new CatNestMatcher.UnboundCatCandidate(cat2, 0.6, 64.0, 1.4)
			)
		);
		assertEquals(2, twoCatMatch.size());
		assertEquals(2, new HashSet<>(twoCatMatch.values()).size(), "Each cat UUID must be assigned at most once");
		assertEquals(cat1, twoCatMatch.get(n1));
		assertEquals(cat2, twoCatMatch.get(n3));

		// C) 4 nests where ONLY n4 has valid food + 1 cat sitting right on n1 -> fed n4 claims cat1 uniquely!
		List<CatNestMatcher.UnboundNestSlot> n4Fed = List.of(
			new CatNestMatcher.UnboundNestSlot(n1, false),
			new CatNestMatcher.UnboundNestSlot(n2, false),
			new CatNestMatcher.UnboundNestSlot(n3, false),
			new CatNestMatcher.UnboundNestSlot(n4, true)
		);
		Map<BlockPos, java.util.UUID> fedMatch = CatNestMatcher.matchOneToOne(
			n4Fed,
			List.of(new CatNestMatcher.UnboundCatCandidate(cat1, 0.5, 64.0, 0.5))
		);
		assertEquals(1, fedMatch.size());
		assertEquals(cat1, fedMatch.get(n4), "Fed unbound nest should claim the lone unbound cat without cloning");
		assertNull(fedMatch.get(n1));

		// D) All 4 nests fed + 1 cat -> nearest nest wins, still strictly 1 match!
		List<CatNestMatcher.UnboundNestSlot> allFed = List.of(
			new CatNestMatcher.UnboundNestSlot(n1, true),
			new CatNestMatcher.UnboundNestSlot(n2, true),
			new CatNestMatcher.UnboundNestSlot(n3, true),
			new CatNestMatcher.UnboundNestSlot(n4, true)
		);
		Map<BlockPos, java.util.UUID> allFedMatch = CatNestMatcher.matchOneToOne(
			allFed,
			List.of(new CatNestMatcher.UnboundCatCandidate(cat1, 1.6, 64.0, 0.4))
		);
		assertEquals(1, allFedMatch.size());
		assertEquals(cat1, allFedMatch.get(n2));

		// E) Out-of-range cat matches 0 nests
		Map<BlockPos, java.util.UUID> farMatch = CatNestMatcher.matchOneToOne(
			fourUnfed,
			List.of(new CatNestMatcher.UnboundCatCandidate(cat1, 20.0, 64.0, 0.0))
		);
		assertTrue(farMatch.isEmpty());
	}

	@Test
	void catNestMatcherEnforcesExactSphericalRangesIncludingDiagonals() {
		BlockPos nest = new BlockPos(0, -60, 3); // center = (0.5, -59.5, 3.5)
		java.util.UUID cat = java.util.UUID.fromString("00000000-0000-0000-0000-000000000099");

		// Exact P5-C diagonal boundary: dx=9.3, dy=-0.5, dz=9.3 -> distSqr=173.23 > 110.25 (10.5^2) => MUST be out of range!
		assertFalse(CatNestMatcher.isUnboundInRange(nest, 9.8, -60.0, 12.8),
			"Diagonal (9.8, -60, 12.8) from (0, -60, 3) has distSqr=173.23 and must be outside 10.5m unbound sphere");
		assertTrue(CatNestMatcher.matchOneToOne(
			List.of(new CatNestMatcher.UnboundNestSlot(nest, true)),
			List.of(new CatNestMatcher.UnboundCatCandidate(cat, 9.8, -60.0, 12.8))
		).isEmpty(), "matchOneToOne must reject diagonal cat outside canonical 10.5m sphere");

		// Diagonal inside 10.5m sphere: dx=7.0, dy=-0.5, dz=7.0 -> distSqr=98.25 <= 110.25 => MUST match!
		assertTrue(CatNestMatcher.isUnboundInRange(nest, 7.5, -60.0, 10.5));
		assertEquals(cat, CatNestMatcher.matchOneToOne(
			List.of(new CatNestMatcher.UnboundNestSlot(nest, true)),
			List.of(new CatNestMatcher.UnboundCatCandidate(cat, 7.5, -60.0, 10.5))
		).get(nest));

		// Vertical guard: |dy| = 6.0 > 5.5 must be rejected even when 3D distSqr=36 <= 110.25
		assertFalse(CatNestMatcher.isUnboundInRange(nest, 0.5, -53.5, 3.5));

		// Bound 16.0m sphere check (256.0 sqr)
		assertTrue(CatNestMatcher.isBoundInRange(nest, 16.0, -59.5, 3.5));
		assertFalse(CatNestMatcher.isBoundInRange(nest, 17.0, -59.5, 3.5));
	}

	@Test
	void catNestMatcherConnectedComponentInvarianceMatchesCrossChunkChain() {
		// Exact P5-E 4-nest / 3-cat chain spanning 4 chunks: (15,-60,3), (29,-60,3), (41,-60,3), (51,-60,3)
		BlockPos n15 = new BlockPos(15, -60, 3);
		BlockPos n29 = new BlockPos(29, -60, 3);
		BlockPos n41 = new BlockPos(41, -60, 3);
		BlockPos n51 = new BlockPos(51, -60, 3);
		java.util.UUID chainA = java.util.UUID.fromString("00000000-0000-0000-0000-0000000000a1");
		java.util.UUID chainB = java.util.UUID.fromString("00000000-0000-0000-0000-0000000000b2");
		java.util.UUID chainC = java.util.UUID.fromString("00000000-0000-0000-0000-0000000000c3");

		List<CatNestMatcher.UnboundNestSlot> chainNests = List.of(
			new CatNestMatcher.UnboundNestSlot(n15, true),
			new CatNestMatcher.UnboundNestSlot(n29, true),
			new CatNestMatcher.UnboundNestSlot(n41, true),
			new CatNestMatcher.UnboundNestSlot(n51, true)
		);
		List<CatNestMatcher.UnboundCatCandidate> chainCats = List.of(
			new CatNestMatcher.UnboundCatCandidate(chainA, 22.8, -60.0, 3.5),
			new CatNestMatcher.UnboundCatCandidate(chainB, 35.8, -60.0, 3.5),
			new CatNestMatcher.UnboundCatCandidate(chainC, 46.8, -60.0, 3.5)
		);

		Map<BlockPos, java.util.UUID> match = CatNestMatcher.matchOneToOne(chainNests, chainCats);
		assertEquals(3, match.size());
		assertNull(match.get(n15), "x15 must remain unmatched when full connected chain is solved");
		assertEquals(chainA, match.get(n29));
		assertEquals(chainB, match.get(n41));
		assertEquals(chainC, match.get(n51));

		// Invariance under order permutation AND adding a disjoint component far away!
		BlockPos nFar = new BlockPos(200, -60, 3);
		java.util.UUID catFar = java.util.UUID.fromString("00000000-0000-0000-0000-0000000000f9");
		List<CatNestMatcher.UnboundNestSlot> withDisjoint = List.of(
			new CatNestMatcher.UnboundNestSlot(nFar, true),
			new CatNestMatcher.UnboundNestSlot(n51, true),
			new CatNestMatcher.UnboundNestSlot(n29, true),
			new CatNestMatcher.UnboundNestSlot(n15, true),
			new CatNestMatcher.UnboundNestSlot(n41, true)
		);
		List<CatNestMatcher.UnboundCatCandidate> catsWithDisjoint = List.of(
			new CatNestMatcher.UnboundCatCandidate(catFar, 201.0, -60.0, 3.5),
			new CatNestMatcher.UnboundCatCandidate(chainC, 46.8, -60.0, 3.5),
			new CatNestMatcher.UnboundCatCandidate(chainA, 22.8, -60.0, 3.5),
			new CatNestMatcher.UnboundCatCandidate(chainB, 35.8, -60.0, 3.5)
		);
		Map<BlockPos, java.util.UUID> match2 = CatNestMatcher.matchOneToOne(withDisjoint, catsWithDisjoint);
		assertNull(match2.get(n15));
		assertEquals(chainA, match2.get(n29));
		assertEquals(chainB, match2.get(n41));
		assertEquals(chainC, match2.get(n51));
		assertEquals(catFar, match2.get(nFar));
	}
}
