package com.laowu.cat.ai;

import com.laowu.LaowuSounds;
import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCatAccess;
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
 * Authentic feline hissing & intimidation AI driven by the cat's hidden Laowu value.
 * Low-to-mid cats hiss defensively when threats crowd them; high-XM cats glare,
 * growl at mid range, and blast fierce arched-back hisses that deter monsters and strangers.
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
		if (cat.isSleeping() || cat.isLying() || access.laowu$isDeparting()) {
			return false;
		}
		if (access.laowu$getActionState() != LaowuActionState.IDLE) {
			return false;
		}
		if (growlCooldown > 0) {
			growlCooldown--;
		}
		if (access.laowu$getHissCooldown() > 0) {
			return false;
		}
		if (cat.getTarget() != null && cat.distanceToSqr(cat.getTarget()) < 6.25) {
			// Let combat goal handle close-range brawls cleanly.
			return false;
		}

		int laowu = access.laowu$getLaowuValue();
		double range = LaowuTemperament.hissTriggerRange(laowu);
		LivingEntity found = findThreat(range, laowu);
		if (found == null) {
			return false;
		}

		double dist = cat.distanceTo(found);
		// Mid-range warning growl before full hiss for high-XM cats
		if (dist > range * 0.68 && laowu >= 55 && growlCooldown <= 0) {
			cat.getLookControl().setLookAt(found, 30.0F, 30.0F);
			if (cat.level() instanceof ServerLevel serverLevel) {
				serverLevel.playSound(null, cat.blockPosition(), LaowuSounds.CAT_GROWL, SoundSource.NEUTRAL,
					0.85F, 0.92F + cat.getRandom().nextFloat() * 0.16F);
			}
			growlCooldown = 70;
			return false;
		}

		this.threat = found;
		return true;
	}

	@Override
	public void start() {
		this.stayTicks = LaowuActionState.HISS.defaultDurationTicks();
		cat.getNavigation().stop();
		access.laowu$performHiss(this.threat, true);
	}

	@Override
	public boolean canContinueToUse() {
		return stayTicks > 0 && threat != null && threat.isAlive() && !access.laowu$isDeparting();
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
		AABB box = cat.getBoundingBox().inflate(range, 2.5, range);
		List<LivingEntity> candidates = cat.level().getEntitiesOfClass(
			LivingEntity.class,
			box,
			entity -> entity != cat && entity.isAlive() && !entity.isSpectator() && cat.hasLineOfSight(entity)
		);

		LivingEntity best = null;
		double bestDistSqr = Double.MAX_VALUE;
		for (LivingEntity candidate : candidates) {
			boolean hostile = candidate instanceof Enemy;
			boolean strangerPlayer = false;
			if (!hostile && candidate instanceof Player player && !player.isCreative() && !player.isSpectator()) {
				boolean isOwner = cat.isTame() && cat.isOwnedBy(player);
				if (!isOwner && LaowuTemperament.hissesAtStrangers(laowu) && cat.distanceToSqr(player) <= 10.24) {
					strangerPlayer = true;
				}
			}
			if (!hostile && !strangerPlayer) {
				continue;
			}
			double d2 = cat.distanceToSqr(candidate);
			if (hostile) {
				// Always prioritize actual monsters over curious strangers
				d2 *= 0.5;
			}
			if (d2 < bestDistSqr) {
				bestDistSqr = d2;
				best = candidate;
			}
		}
		return best;
	}
}
