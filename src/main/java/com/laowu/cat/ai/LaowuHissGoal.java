package com.laowu.cat.ai;

import com.laowu.LaowuSounds;
import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.cat.LaowuCombatEvaluator;
import com.laowu.cat.LaowuTemperament;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/**
 * Authentic feline hissing & intimidation AI for BOTH adult cats AND baby kittens (tamed & wild strays!).
 * Wild untamed cats hiss boldly at approaching players & rivals; perched high-ground cats hiss down eagerly.
 */
public final class LaowuHissGoal extends Goal {
	private final Cat cat;
	private final LaowuCatAccess access;
	private LivingEntity threat;
	private int stayTicks;
	private int growlCooldown;

	public LaowuHissGoal(Cat cat) {
		this.cat = cat;
		this.access = (LaowuCatAccess) cat;
		this.setFlags(EnumSet.of(Flag.LOOK, Flag.MOVE));
	}

	@Override
	public boolean canUse() {
		if (cat.isSleeping() || cat.isLying() || cat.isPassenger() || access.laowu$isCarried() || access.laowu$isDeparting()
			|| access.laowu$isInDuel() || access.laowu$isRestingInNest() || access.laowu$isBusyInLockedFight()) {
			return false;
		}
		if (access.laowu$getActionState() != LaowuActionState.IDLE || access.laowu$getRetreatTicks() > 0) {
			return false;
		}
		if (growlCooldown > 0) {
			growlCooldown--;
		}
		if (access.laowu$getHissCooldown() > 0) {
			return false;
		}
		if (cat.getTarget() != null && cat.distanceToSqr(cat.getTarget()) < 6.25) {
			return false;
		}

		int laowu = access.laowu$getLaowuValue();
		double range = LaowuTemperament.hissTriggerRange(laowu);
		LivingEntity found = findThreat(range, laowu);
		if (found == null) {
			return false;
		}

		LaowuCombatEvaluator.Assessment eval = LaowuDuelGoal.evaluateAgainst(cat, found, found instanceof Cat);
		double dist = cat.distanceTo(found);
		double growlThreshold = eval.heightFactor() >= 0.14F ? range * 0.85 : range * 0.68;
		if (dist > growlThreshold && laowu >= 58 && growlCooldown <= 0) {
			cat.getLookControl().setLookAt(found, 30.0F, 30.0F);
			if (cat.level() instanceof ServerLevel serverLevel) {
				float pitch = (cat.isBaby() ? 1.26F : 0.96F) + cat.getRandom().nextFloat() * 0.14F;
				serverLevel.playSound(null, cat.blockPosition(), LaowuSounds.CAT_GROWL, SoundSource.NEUTRAL, 0.85F, pitch);
			}
			growlCooldown = 110;
			return false;
		}

		this.threat = found;
		return true;
	}

	@Override
	public void start() {
		this.stayTicks = LaowuActionState.HISS.defaultDurationTicks();
		cat.getNavigation().stop();
		access.laowu$performHiss(this.threat, !(this.threat instanceof Cat));
	}

	@Override
	public boolean canContinueToUse() {
		return stayTicks > 0 && threat != null && threat.isAlive() && !cat.isPassenger() && !access.laowu$isCarried() && !access.laowu$isDeparting();
	}

	@Override
	public void tick() {
		stayTicks--;
		if (threat != null) {
			cat.getLookControl().setLookAt(threat, 40.0F, 35.0F);
		}
	}

	@Override
	public void stop() {
		this.threat = null;
	}

	private LivingEntity findThreat(double range, int laowu) {
		AABB box = cat.getBoundingBox().inflate(range, 3.5, range);
		List<LivingEntity> candidates = cat.level().getEntitiesOfClass(
			LivingEntity.class,
			box,
			entity -> entity != cat && entity.isAlive() && !entity.isSpectator() && cat.hasLineOfSight(entity)
		);

		LivingEntity best = null;
		double bestDistSqr = Double.MAX_VALUE;
		for (LivingEntity candidate : candidates) {
			boolean hostile = candidate instanceof Enemy;
			boolean rivalCat = false;
			boolean strangerPlayer = false;
			if (!hostile && candidate instanceof Cat otherCat) {
				// Do not interrupt nighttime bound housecats heading to/waiting for their nest with casual cat-vs-cat hisses
				if (LaowuDuelGoal.isProtectedNighttimeHomecat(cat, access)
					|| LaowuDuelGoal.isProtectedNighttimeHomecat(otherCat, (LaowuCatAccess) otherCat)) {
					continue;
				}
				// Both wild strays and spicy cats hiss at rival cats!
				if (laowu >= 58 || !cat.isTame() || (cat.getY() - otherCat.getY() >= 0.8 && laowu >= 40)) {
					if (cat.distanceToSqr(otherCat) <= 20.25) {
						rivalCat = true;
					}
				}
			} else if (!hostile && candidate instanceof Player player && !player.isSpectator()) {
				boolean isOwner = cat.isTame() && cat.isOwnedBy(player);
				// Wild cats hiss boldly at approaching players (even in Creative when testing!),
				// while tamed cats only hiss at non-owner strangers if high XM!
				if (!cat.isTame() && laowu >= 45 && cat.distanceToSqr(player) <= 25.0) {
					strangerPlayer = true;
				} else if (!isOwner && !player.isCreative() && LaowuTemperament.hissesAtStrangers(laowu) && cat.distanceToSqr(player) <= 10.24) {
					strangerPlayer = true;
				}
			}
			if (!hostile && !rivalCat && !strangerPlayer) {
				continue;
			}
			double d2 = cat.distanceToSqr(candidate);
			if (hostile) {
				d2 *= 0.5;
			} else if (rivalCat && cat.getY() > candidate.getY() + 0.5) {
				d2 *= 0.75;
			}
			if (d2 < bestDistSqr) {
				bestDistSqr = d2;
				best = candidate;
			}
		}
		return best;
	}
}
