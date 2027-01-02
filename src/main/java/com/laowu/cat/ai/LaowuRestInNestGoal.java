package com.laowu.cat.ai;

import com.laowu.LaowuAdvancements;
import com.laowu.LaowuBlocksAndItems;
import com.laowu.LaowuSounds;
import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.config.LaowuConfig;
import com.laowu.nest.CatNestBlockEntity;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Allows bound cats AND shared baby kittens (up to 4 kittens sharing one Cat Nest!) to proactively walk
 * back to their bound Cat Nest and curl up into a zero-clipping loaf to rest & regenerate health:
 * - After returning from an expedition
 * - After finishing a Cat Duel (基米斗)
 * - During nighttime (level.isDarkOutside())
 * - Whenever injured (health < maxHealth)
 *
 * Uses full A* pathfinding all the way into the nest footprint (avoiding boards/walls/obstacles) with
 * graceful unreachable/stuck backoff so cats never jitter or butt against blocked paths at night.
 */
public final class LaowuRestInNestGoal extends Goal {
	private final Cat cat;
	private final LaowuCatAccess access;
	private int repathTicks;
	private int restTicks;
	private int stuckTicks;
	private long nextPathAttemptTick;
	private double lastCheckX;
	private double lastCheckZ;

	public LaowuRestInNestGoal(Cat cat) {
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
		if (cat.level().getGameTime() < nextPathAttemptTick) {
			return false;
		}
		if (cat.isOrderedToSit() || cat.isPassenger() || access.laowu$isCarried()
			|| access.laowu$isDeparting() || access.laowu$isInDuel() || access.laowu$isChasing()) {
			return false;
		}
		if (!cat.isTame() && !cat.isBaby()) {
			return false;
		}
		if (cat.getTarget() != null || access.laowu$getRetreatTicks() > 0 || access.laowu$getThrownDuelTicks() > 0) {
			return false;
		}
		if (access.laowu$getActionState() == LaowuActionState.CONFUSED) {
			return false;
		}
		BlockPos nestPos = access.laowu$getBoundNestPos();
		if (nestPos == null || !isValidLoadedNest(nestPos)) {
			return false;
		}
		if (nestPos.distToCenterSqr(cat.position()) > 625.0) { // within 25 blocks
			return false;
		}
		if (!wantsRestNow()) {
			return false;
		}
		// If already on the nest footprint, start immediately; otherwise verify the nest is plausibly pathable
		// so cats don't pace frantically against closed doors or walled-off rooms all night!
		double cx = nestPos.getX() + 0.5;
		double cz = nestPos.getZ() + 0.5;
		double horizSqr = (cx - cat.getX()) * (cx - cat.getX()) + (cz - cat.getZ()) * (cz - cat.getZ());
		if (horizSqr > 0.64) {
			// GroundPathNavigation#canUpdatePath() requires onGround(); never penalize a freshly spawned or mid-jump cat!
			if (!cat.onGround()) {
				return false;
			}
			Path path = cat.getNavigation().createPath(nestPos, 0);
			if (path == null || path.getEndNode() == null
				|| path.getEndNode().asBlockPos().distSqr(nestPos) > 4.0) {
				nextPathAttemptTick = cat.level().getGameTime() + 40L;
				return false;
			}
		}
		return true;
	}

	@Override
	public boolean canContinueToUse() {
		if (cat.level().getGameTime() < nextPathAttemptTick) {
			return false;
		}
		if (cat.isOrderedToSit() || cat.isPassenger() || access.laowu$isCarried()
			|| access.laowu$isDeparting() || access.laowu$isInDuel() || access.laowu$isChasing()) {
			return false;
		}
		if (!cat.isTame() && !cat.isBaby()) {
			return false;
		}
		if (cat.getTarget() != null || access.laowu$getRetreatTicks() > 0 || access.laowu$getThrownDuelTicks() > 0) {
			return false;
		}
		if (access.laowu$getActionState() == LaowuActionState.CONFUSED) {
			return false;
		}
		BlockPos nestPos = access.laowu$getBoundNestPos();
		return nestPos != null && isValidLoadedNest(nestPos)
			&& nestPos.distToCenterSqr(cat.position()) <= 625.0
			&& wantsRestNow();
	}

	@Override
	public void start() {
		repathTicks = 0;
		restTicks = 0;
		stuckTicks = 0;
		lastCheckX = cat.getX();
		lastCheckZ = cat.getZ();
	}

	@Override
	public void stop() {
		access.laowu$setRestingInNest(false);
		if (access.laowu$getActionState() == LaowuActionState.NEST_REST) {
			access.laowu$startAction(LaowuActionState.IDLE, 1);
		}
		cat.getNavigation().stop();
	}

	@Override
	public void tick() {
		BlockPos nestPos = access.laowu$getBoundNestPos();
		if (nestPos == null) {
			return;
		}
		double ox = 0.5;
		double oz = 0.5;
		float targetYaw = Float.NaN;
		if (cat.isBaby() && cat.level().getBlockEntity(nestPos) instanceof CatNestBlockEntity nest) {
			int idx = nest.getKittenNestSlotIndex(cat.getUUID());
			if (idx >= 0) {
				double[] slot = CatNestBlockEntity.getKittenSlotOffset(idx);
				ox = slot[0];
				oz = slot[1];
				targetYaw = CatNestBlockEntity.getKittenSlotYaw(idx);
			}
		}
		double cx = nestPos.getX() + ox;
		double cy = nestPos.getY() + 0.21;
		double cz = nestPos.getZ() + oz;
		double horizDistSqr = (cx - cat.getX()) * (cx - cat.getX()) + (cz - cat.getZ()) * (cz - cat.getZ());
		double vertDist = Math.abs(cat.getY() - cy);

		// Only switch from A* navigation into curled resting once genuinely onto the nest footprint
		// (hysteresis prevents flickering at the rim, and never triggers through a wall or board 1+ block away!)
		boolean alreadyResting = access.laowu$isRestingInNest();
		double arriveHorizSqr = alreadyResting ? 0.56 : 0.36; // 0.60 block radius to enter, 0.75 to stay
		boolean onNest = horizDistSqr <= arriveHorizSqr && vertDist <= 0.60;

		if (!onNest) {
			access.laowu$setRestingInNest(false);
			if (access.laowu$getActionState() == LaowuActionState.NEST_REST) {
				access.laowu$startAction(LaowuActionState.IDLE, 1);
			}

			// Track stalled progress while pathing so an unexpectedly blocked route backs off calmly
			double movedSqr = (cat.getX() - lastCheckX) * (cat.getX() - lastCheckX)
				+ (cat.getZ() - lastCheckZ) * (cat.getZ() - lastCheckZ);
			if (movedSqr > 0.04) {
				stuckTicks = 0;
				lastCheckX = cat.getX();
				lastCheckZ = cat.getZ();
			} else {
				stuckTicks++;
				if (stuckTicks >= 60) {
					cat.getNavigation().stop();
					nextPathAttemptTick = cat.level().getGameTime() + 80L;
					return;
				}
			}

			if (--repathTicks <= 0 || cat.getNavigation().isDone()) {
				if (!cat.onGround()) {
					repathTicks = 2;
					return;
				}
				repathTicks = 30;
				Path path = cat.getNavigation().createPath(nestPos, 0);
				if (path == null || path.getEndNode() == null
					|| path.getEndNode().asBlockPos().distSqr(nestPos) > 4.0) {
					// If literally right beside the open nest rim (<= 1.05 blocks) with same elevation and unobstructed sightline, step onto cushion
					boolean clearRim = horizDistSqr <= 1.10 && vertDist <= 0.45
						&& cat.level().clip(new ClipContext(
							cat.getEyePosition(), new Vec3(cx, cy + 0.25, cz),
							ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, cat
						)).getType() == HitResult.Type.MISS;
					if (clearRim) {
						cat.getNavigation().moveTo(cx, cy, cz, 1.05);
					} else {
						cat.getNavigation().stop();
						nextPathAttemptTick = cat.level().getGameTime() + 60L;
						return;
					}
				} else {
					cat.getNavigation().moveTo(path, 1.10);
				}
			}
			return;
		}

		// Curled up snugly inside the bound Cat Nest cushion!
		stuckTicks = 0;
		cat.getNavigation().stop();
		if (cat.isBaby()) {
			// Strictly converge baby kittens onto their distinct 4 quadrants (0.0004 = 0.02 block tolerance)
			// so multiple kittens NEVER stack at center or overlap AABBs!
			if (horizDistSqr > 0.0004) {
				double step = 0.35;
				double nx = cat.getX() + (cx - cat.getX()) * step;
				double nz = cat.getZ() + (cz - cat.getZ()) * step;
				double ny = Math.max(cat.getY(), nestPos.getY() + 0.205);
				cat.setPos(nx, ny, nz);
				cat.setDeltaMovement(0.0, 0.0, 0.0);
			} else {
				cat.setDeltaMovement(0.0, Math.min(0.0, cat.getDeltaMovement().y), 0.0);
			}
			if (!Float.isNaN(targetYaw)) {
				cat.setYRot(targetYaw);
				cat.setYBodyRot(targetYaw);
				cat.setYHeadRot(targetYaw);
			}
		} else if (horizDistSqr > 0.01) {
			cat.setDeltaMovement((cx - cat.getX()) * 0.22, cat.getDeltaMovement().y, (cz - cat.getZ()) * 0.22);
		} else {
			cat.setDeltaMovement(0.0, Math.min(0.0, cat.getDeltaMovement().y), 0.0);
		}
		access.laowu$setRestingInNest(true);
		if (access.laowu$getActionState() != LaowuActionState.NEST_REST || access.laowu$getActionTicks() < 20) {
			access.laowu$startAction(LaowuActionState.NEST_REST, LaowuActionState.NEST_REST.defaultDurationTicks());
		}

		restTicks++;
		if (cat.level() instanceof ServerLevel serverLevel) {
			if (restTicks == 20 && cat.getOwner() instanceof net.minecraft.server.level.ServerPlayer ownerSp) {
				LaowuAdvancements.grant(ownerSp, "nest_rest");
			}
			boolean bigNestBonus = LaowuConfig.get().enableBigNestBonuses()
				&& CatNestBlockEntity.getConnectedClusterSize(serverLevel, nestPos) >= 2;
			// Connected Large Cat Nest heals +54% faster (every 26 ticks vs 40 ticks) and gently speeds kitten growth!
			int healInterval = bigNestBonus ? 26 : 40;
			if (restTicks % healInterval == 0 && cat.getHealth() < cat.getMaxHealth()) {
				cat.heal(1.0F);
				serverLevel.sendParticles(ParticleTypes.HEART,
					cat.getX(), cat.getEyeY() + 0.25, cat.getZ(),
					bigNestBonus ? 3 : 2, 0.18, 0.10, 0.18, 0.02);
			}
			if (bigNestBonus && cat.isBaby() && restTicks % 6 == 0) {
				cat.ageUp(1);
			}
			// Soft cozy purr periodically (higher pitch for baby kittens!)
			if (restTicks % 110 == 20) {
				float pitch = (cat.isBaby() ? 1.28F : 0.94F) + cat.getRandom().nextFloat() * 0.12F;
				serverLevel.playSound(null, cat.blockPosition(), LaowuSounds.CAT_REST_PURR, SoundSource.NEUTRAL,
					0.55F, pitch);
			}
		}
	}

	private boolean wantsRestNow() {
		// Baby kittens bound to a nest also love napping there whenever idle or tired!
		return access.laowu$getRestDesireTicks() > 0
			|| cat.getHealth() < cat.getMaxHealth()
			|| cat.level().isDarkOutside()
			|| cat.isBaby();
	}

	private boolean isValidLoadedNest(BlockPos pos) {
		if (!cat.level().isLoaded(pos)) {
			return false;
		}
		BlockState state = cat.level().getBlockState(pos);
		if (!state.is(LaowuBlocksAndItems.CAT_NEST)) {
			return false;
		}
		// Strictly verify mutual ownership AND adult-exclusive vs kitten-nursery separation!
		if (!(cat.level().getBlockEntity(pos) instanceof CatNestBlockEntity nest) || !nest.ownsCatOrKitten(cat)) {
			return false;
		}
		return cat.isBaby() ? nest.getBoundCatUuid() == null : nest.getBoundKittenUuids().isEmpty();
	}
}
