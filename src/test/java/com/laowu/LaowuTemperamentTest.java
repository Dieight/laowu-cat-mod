package com.laowu;

import com.laowu.cat.LaowuTemperament;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LaowuTemperamentTest {

	@Test
	void clampAndTiersCoverFullRange() {
		assertEquals(0, LaowuTemperament.clamp(-25));
		assertEquals(100, LaowuTemperament.clamp(199));
		assertEquals(LaowuTemperament.Tier.GENTLE, LaowuTemperament.tier(0));
		assertEquals(LaowuTemperament.Tier.GENTLE, LaowuTemperament.tier(24));
		assertEquals(LaowuTemperament.Tier.SASSY, LaowuTemperament.tier(25));
		assertEquals(LaowuTemperament.Tier.HISS_MASTER, LaowuTemperament.tier(50));
		assertEquals(LaowuTemperament.Tier.EXTREME_XM, LaowuTemperament.tier(75));
		assertEquals(LaowuTemperament.Tier.LEGENDARY_LAOWU, LaowuTemperament.tier(90));
		assertEquals(LaowuTemperament.Tier.LEGENDARY_LAOWU, LaowuTemperament.tier(100));
	}

	@Test
	void higherLaowuValueScalesAggressionAndCombatMonotonically() {
		int low = 10;
		int mid = 55;
		int high = 95;

		assertTrue(LaowuTemperament.hissTriggerRange(high) > LaowuTemperament.hissTriggerRange(mid));
		assertTrue(LaowuTemperament.hissTriggerRange(mid) > LaowuTemperament.hissTriggerRange(low));

		assertTrue(LaowuTemperament.hissCooldownTicks(high) < LaowuTemperament.hissCooldownTicks(low));
		assertTrue(LaowuTemperament.hissCooldownTicks(100) >= 140, "Calmer hiss cooldown floor must be >= 140 ticks (7s)");
		assertFalse(LaowuTemperament.canSameOwnerCatsHissCasually(85, 0.0), "Ordinary same-owner cats must not casually hiss");
		assertFalse(LaowuTemperament.canSameOwnerCatsHissCasually(98, 0.0), "Level-ground same-owner cats must not casually hiss");
		assertTrue(LaowuTemperament.canSameOwnerCatsHissCasually(95, 1.5), "Extreme XM perched same-owner cat may rarely warn");
		assertTrue(LaowuTemperament.meleeDamageBonus(high) > LaowuTemperament.meleeDamageBonus(mid));
		assertTrue(LaowuTemperament.meleeDamageBonus(mid) > LaowuTemperament.meleeDamageBonus(low));
		// Balanced claw damage ceiling: base 1.5 + max bonus 2.0 <= 3.5 HP
		assertEquals(0.0F, LaowuTemperament.meleeDamageBonus(0), 0.001F);
		assertEquals(2.0F, LaowuTemperament.meleeDamageBonus(100), 0.001F);

		assertEquals(1, LaowuTemperament.swipeComboCount(low));
		assertEquals(2, LaowuTemperament.swipeComboCount(mid));
		assertEquals(3, LaowuTemperament.swipeComboCount(high));

		assertFalse(LaowuTemperament.canProactivelyDefend(low));
		assertTrue(LaowuTemperament.canProactivelyDefend(mid));
		assertFalse(LaowuTemperament.hissesAtStrangers(mid));
		assertTrue(LaowuTemperament.hissesAtStrangers(high));

		assertEquals(0.0F, LaowuTemperament.baselineEarFlatten(low));
		assertTrue(LaowuTemperament.baselineEarFlatten(high) > LaowuTemperament.baselineEarFlatten(mid));
	}

	@Test
	void initialValueIsDeterministicAndSkewsHigherForOrangeTabby() {
		UUID sample = UUID.fromString("12345678-1234-4321-8765-abcdefabcdef");
		int orange = LaowuTemperament.initialValue(sample, "red");
		int orangeAgain = LaowuTemperament.initialValue(sample, "red");
		int white = LaowuTemperament.initialValue(sample, "white");

		assertEquals(orange, orangeAgain);
		assertTrue(orange >= 0 && orange <= 100);
		assertTrue(white >= 0 && white <= 100);
		assertTrue(orange > white, "Orange tabby coat should skew higher Laowu XM value");
	}

	@Test
	void wildCatsStartFiercerAndTamingSoftensTemperament() {
		UUID sample = UUID.fromString("87654321-4321-1234-5678-abcdef123456");
		int tamedBase = LaowuTemperament.initialValue(sample, "tabby");
		int wildStart = LaowuTemperament.initialWildValue(sample, "tabby");
		assertTrue(wildStart > tamedBase, "Untamed wild stray cat must start fiercer than tamed base");
		assertEquals(LaowuTemperament.clamp(tamedBase + LaowuTemperament.WILD_FIERCENESS_BONUS), wildStart);

		int afterTame = LaowuTemperament.afterTaming(wildStart);
		assertTrue(afterTame < wildStart, "Taming a wild cat must lower its hidden Laowu XM value");
		assertEquals(LaowuTemperament.clamp(wildStart + LaowuTemperament.TAME_SOOTHE_DELTA), afterTame);
		assertEquals(0, LaowuTemperament.afterTaming(10), "Taming drop must clamp cleanly at 0");
	}
}
