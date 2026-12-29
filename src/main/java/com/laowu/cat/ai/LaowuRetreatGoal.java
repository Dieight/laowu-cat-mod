package com.laowu.cat.ai;

import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.nest.CatNestBlockEntity;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.phys.Vec3;

/**
 * Tucked-tail tactical retreat AI:
 * Triggered when a cat yields a Cat Duel (基米斗) or faces an overwhelming tactical disadvantage
 * (low HP, high-ground enemy, low XM). Flees rapidly away from the threat—preferring its bound Cat Nest
 * or owner—and then desires nest rest to recover health.
 */
public final class LaowuRetreatGoal extends Goal {
	private final Cat cat;
	private final LaowuCatAccess access;
	private int repathTicks;

	public LaowuRetreatGoal(Cat cat) {
		this.cat = cat;
		this.access = (LaowuCatAccess) cat;
		this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
	}

	@Override
	public boolean requiresUpdateEveryTick() {
		return true;
	}

	@Override
	public boolean canUse() {
		return !cat.isPassenger() && !access.laowu$isCarried() && !access.laowu$isDeparting() && access.laowu$getRetreatTicks() > 0;
	}

	@Override
	public boolean canContinueToUse() {
		return canUse();
	}

	@Override
	public void start() {
		cat.setTarget(null);
		cat.setOrderedToSit(false);
		cat.setInSittingPose(false);
		access.laowu$setRestingInNest(false);
		access.laowu$startAction(LaowuActionState.FLEE, Math.max(20, access.laowu$getRetreatTicks()));
		repathTicks = 0;
	}

	@Override
	public void tick() {
		if (access.laowu$getActionState() != LaowuActionState.FLEE) {
			access.laowu$startAction(LaowuActionState.FLEE, Math.max(12, access.laowu$getRetreatTicks()));
		}
		if (--repathTicks > 0) {
			return;
		}
		repathTicks = 8;

		LivingEntity threat = access.laowu$getRetreatThreat();
		BlockPos nest = access.laowu$getBoundNestPos();

		// Prefer bolting straight back to our OWN bound Cat Nest (adult or shared kitten nest!) if it puts distance between us and the threat
		boolean ownsNest = nest != null && cat.level().isLoaded(nest)
			&& cat.level().getBlockEntity(nest) instanceof CatNestBlockEntity nestBe
			&& nestBe.ownsCatOrKitten(cat);
		if (ownsNest && (threat == null || nest.distToCenterSqr(threat.position()) > 9.0)) {
			cat.getNavigation().moveTo(nest.getX() + 0.5, nest.getY() + 0.2, nest.getZ() + 0.5, 1.45);
			return;
		}
		// Otherwise run directly away from threat (or toward owner if tamed)
		LivingEntity owner = cat.getOwner();
		if (owner != null && owner.isAlive() && cat.distanceToSqr(owner) < 400.0
			&& (threat == null || owner.distanceToSqr(threat) > 9.0)) {
			cat.getNavigation().moveTo(owner, 1.45);
			return;
		}
		if (threat != null && threat.isAlive()) {
			Vec3 away = cat.position().subtract(threat.position());
			double horiz = Math.max(0.05, Math.hypot(away.x, away.z));
			double tx = cat.getX() + (away.x / horiz) * 9.0;
			double tz = cat.getZ() + (away.z / horiz) * 9.0;
			cat.getNavigation().moveTo(tx, cat.getY(), tz, 1.45);
		}
	}

	@Override
	public void stop() {
		// After fleeing to safety, seek bound Cat Nest to curl up and recover
		if (access.laowu$getRestDesireTicks() < 360) {
			access.laowu$setRestDesireTicks(420);
		}
	}
}
