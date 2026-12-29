package com.laowu.cat.ai;

import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.nest.CatNestBlockEntity;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.phys.Vec3;

/**
 * Animated departure walk when a tamed cat is dispatched from a Cat Nest.
 * The cat wears its 3D expedition pack, trots briskly outward for ~2 seconds leaving cheerful puffs,
 * then hands its full NBT snapshot to the CatNestBlockEntity and safely departs the world.
 */
public final class LaowuDepartGoal extends Goal {
	private final Cat cat;
	private final LaowuCatAccess access;
	private int departTicks;
	private Vec3 destination;

	public LaowuDepartGoal(Cat cat) {
		this.cat = cat;
		this.access = (LaowuCatAccess) cat;
		this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
	}

	@Override
	public boolean requiresUpdateEveryTick() {
		return true;
	}

	@Override
	public boolean canUse() {
		return access.laowu$isDeparting();
	}

	@Override
	public void start() {
		int existingTicks = access.laowu$getActionTicks();
		this.departTicks = existingTicks > 0
			? Math.min(LaowuActionState.DEPARTING.defaultDurationTicks(), existingTicks)
			: LaowuActionState.DEPARTING.defaultDurationTicks();
		cat.setOrderedToSit(false);
		cat.setInSittingPose(false);
		cat.setTarget(null);

		BlockPos nestPos = access.laowu$getBoundNestPos();
		double angle = cat.getRandom().nextDouble() * Math.PI * 2.0;
		if (nestPos != null) {
			Vec3 away = cat.position().subtract(Vec3.atCenterOf(nestPos));
			if (away.horizontalDistanceSqr() > 0.25) {
				angle = Math.atan2(away.z, away.x);
			}
		}
		this.destination = cat.position().add(Math.cos(angle) * 7.5, 0.0, Math.sin(angle) * 7.5);
		cat.getNavigation().moveTo(destination.x, destination.y, destination.z, 1.25);
	}

	@Override
	public boolean canContinueToUse() {
		return access.laowu$isDeparting() && departTicks > 0;
	}

	@Override
	public void tick() {
		departTicks--;
		if (destination != null && departTicks % 8 == 0) {
			cat.getNavigation().moveTo(destination.x, destination.y, destination.z, 1.25);
		}
		if (cat.level() instanceof ServerLevel serverLevel && departTicks % 5 == 0) {
			serverLevel.sendParticles(ParticleTypes.CLOUD, cat.getX(), cat.getY() + 0.12, cat.getZ(),
				2, 0.18, 0.05, 0.18, 0.01);
		}
		if (departTicks <= 0) {
			finishDeparture();
		}
	}

	private void finishDeparture() {
		BlockPos nestPos = access.laowu$getBoundNestPos();
		if (nestPos != null && cat.level() instanceof ServerLevel serverLevel
			&& serverLevel.getBlockEntity(nestPos) instanceof CatNestBlockEntity nest
			&& nest.acceptDepartingCat(cat)) {
			serverLevel.sendParticles(ParticleTypes.POOF, cat.getX(), cat.getY(0.5), cat.getZ(),
				10, 0.3, 0.25, 0.3, 0.03);
			cat.remove(Entity.RemovalReason.DISCARDED);
		} else {
			// Nest disappeared mid-walk — abort cleanly so the player never loses their cat!
			access.laowu$cancelDeparture();
		}
	}
}
