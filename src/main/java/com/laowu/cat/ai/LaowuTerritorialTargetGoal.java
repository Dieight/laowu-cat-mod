package com.laowu.cat.ai;

import com.laowu.cat.LaowuCatAccess;
import com.laowu.cat.LaowuCombatEvaluator;
import com.laowu.cat.LaowuTemperament;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;

/**
 * Allows bold cats to proactively defend their home against nearby monsters,
 * incorporating height advantage, health, hidden Laowu value & domestication via {@link LaowuCombatEvaluator},
 * while avoiding suicidal fights against creepers (hissing them away instead).
 */
public final class LaowuTerritorialTargetGoal extends NearestAttackableTargetGoal<LivingEntity> {
	private final Cat cat;
	private final LaowuCatAccess access;

	public LaowuTerritorialTargetGoal(Cat cat) {
		super(cat, LivingEntity.class, 12, true, false, (target, level) -> isValidTerritorialTarget(cat, target));
		this.cat = cat;
		this.access = (LaowuCatAccess) cat;
	}

	private static boolean isValidTerritorialTarget(Cat cat, LivingEntity target) {
		if (!(target instanceof Enemy) || target instanceof Creeper) {
			return false;
		}
		if (!target.isAlive() || target.isSpectator()) {
			return false;
		}
		LaowuCatAccess access = (LaowuCatAccess) cat;
		int laowu = access.laowu$getLaowuValue();
		LaowuCombatEvaluator.Assessment eval = LaowuDuelGoal.evaluateAgainst(cat, target, false);
		// High ground can empower slightly calmer cats to ambush, while strong disadvantage holds them back
		if (eval.decision() == LaowuCombatEvaluator.TacticalDecision.RETREAT) {
			return false;
		}
		if (!LaowuTemperament.canProactivelyDefend(laowu) && eval.heightFactor() < 0.14F) {
			return false;
		}
		double radius = Math.max(6.0, LaowuTemperament.territorialRadius(laowu) + (eval.heightFactor() > 0.1F ? 2.5 : 0.0));
		return cat.distanceToSqr(target) <= radius * radius;
	}

	@Override
	public boolean canUse() {
		if (cat.isBaby() || cat.isPassenger() || access.laowu$isCarried() || cat.isOrderedToSit() || cat.isSleeping()
			|| access.laowu$isDeparting() || access.laowu$isInDuel() || access.laowu$isChasing()
			|| access.laowu$isBusyInLockedFight() || access.laowu$isSingleThreadLocked()) {
			return false;
		}
		// Tamed cats defend their home; fierce wild strays (XM >= 68) also chase off nearby monsters!
		if (!cat.isTame() && access.laowu$getLaowuValue() < 68) {
			return false;
		}
		if (access.laowu$getRetreatTicks() > 0 || cat.getHealth() < cat.getMaxHealth() * 0.40F) {
			return false;
		}
		return super.canUse();
	}
}
