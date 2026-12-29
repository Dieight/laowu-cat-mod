package com.laowu.cat.ai;

import com.laowu.cat.LaowuCatAccess;
import com.laowu.cat.LaowuTemperament;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Creeper;

/**
 * Allows high-XM tamed cats (Laowu >= 45) to proactively defend their home against nearby monsters,
 * while avoiding suicidal fights against creepers (preferring to hiss creepers away instead!).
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
			// Creepers already flee cats and get hissed away — don't blow up the cat's house!
			return false;
		}
		if (!target.isAlive() || target.isSpectator()) {
			return false;
		}
		LaowuCatAccess access = (LaowuCatAccess) cat;
		int laowu = access.laowu$getLaowuValue();
		if (!LaowuTemperament.canProactivelyDefend(laowu)) {
			return false;
		}
		double radius = LaowuTemperament.territorialRadius(laowu);
		return cat.distanceToSqr(target) <= radius * radius;
	}

	@Override
	public boolean canUse() {
		if (!cat.isTame() || cat.isOrderedToSit() || cat.isSleeping() || access.laowu$isDeparting()) {
			return false;
		}
		if (cat.getHealth() < cat.getMaxHealth() * 0.45F) {
			return false;
		}
		return LaowuTemperament.canProactivelyDefend(access.laowu$getLaowuValue()) && super.canUse();
	}
}
