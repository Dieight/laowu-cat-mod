package com.laowu.cat.ai;

import com.laowu.LaowuAdvancements;
import com.laowu.LaowuBlocksAndItems;
import com.laowu.LaowuSounds;
import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.nest.CatNestBlockEntity;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Allows tamed cats to proactively walk back to their bound Cat Nest and curl up to rest & regenerate health:
 * - After returning from an expedition
 * - After finishing a Cat Duel (基米斗)
 * - During nighttime (level.isDarkOutside())
 * - Whenever injured (health < maxHealth)
 */
public final class LaowuRestInNestGoal extends Goal {
	private final Cat cat;
	private final LaowuCatAccess access;
	private int repathTicks;
	private int restTicks;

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
		if (!cat.isTame() || cat.isOrderedToSit() || access.laowu$isDeparting() || access.laowu$isInDuel()) {
			return false;
		}
		if (cat.getTarget() != null || access.laowu$getRetreatTicks() > 0) {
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
		return wantsRestNow();
	}

	@Override
	public boolean canContinueToUse() {
		if (!cat.isTame() || cat.isOrderedToSit() || access.laowu$isDeparting() || access.laowu$isInDuel()) {
			return false;
		}
		if (cat.getTarget() != null || access.laowu$getRetreatTicks() > 0) {
			return false;
		}
		if (access.laowu$getActionState() == LaowuActionState.CONFUSED) {
			return false;
		}
		BlockPos nestPos = access.laowu$getBoundNestPos();
		return nestPos != null && isValidLoadedNest(nestPos) && wantsRestNow();
	}

	@Override
	public void start() {
		repathTicks = 0;
		restTicks = 0;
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
		double cx = nestPos.getX() + 0.5;
		double cy = nestPos.getY() + 0.22;
		double cz = nestPos.getZ() + 0.5;
		double distSqr = cat.distanceToSqr(cx, cy, cz);

		if (distSqr > 1.35) {
			access.laowu$setRestingInNest(false);
			if (--repathTicks <= 0) {
				repathTicks = 12;
				cat.getNavigation().moveTo(cx, cy, cz, 1.12);
			}
			return;
		}

		// Curled up snugly inside the bound Cat Nest cushion!
		cat.getNavigation().stop();
		if (distSqr > 0.14) {
			cat.setDeltaMovement((cx - cat.getX()) * 0.18, cat.getDeltaMovement().y, (cz - cat.getZ()) * 0.18);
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
			// Heal 1.0 HP every 2 seconds while resting in bound nest!
			if (restTicks % 40 == 0 && cat.getHealth() < cat.getMaxHealth()) {
				cat.heal(1.0F);
				serverLevel.sendParticles(ParticleTypes.HEART,
					cat.getX(), cat.getEyeY() + 0.25, cat.getZ(),
					2, 0.20, 0.12, 0.20, 0.02);
			}
			// Soft cozy purr periodically
			if (restTicks % 110 == 20) {
				serverLevel.playSound(null, cat.blockPosition(), LaowuSounds.CAT_REST_PURR, SoundSource.NEUTRAL,
					0.55F, 0.94F + cat.getRandom().nextFloat() * 0.12F);
			}
		}
	}

	private boolean wantsRestNow() {
		return access.laowu$getRestDesireTicks() > 0
			|| cat.getHealth() < cat.getMaxHealth()
			|| cat.level().isDarkOutside();
	}

	private boolean isValidLoadedNest(BlockPos pos) {
		if (!cat.level().isLoaded(pos)) {
			return false;
		}
		BlockState state = cat.level().getBlockState(pos);
		if (!state.is(LaowuBlocksAndItems.CAT_NEST)) {
			return false;
		}
		// Strictly verify mutual 1-to-1 ownership so a displaced cat never rests in another cat's nest
		return cat.level().getBlockEntity(pos) instanceof CatNestBlockEntity nest
			&& cat.getUUID().equals(nest.getBoundCatUuid());
	}
}
