package com.laowu.cat.ai;

import com.laowu.LaowuSounds;
import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.cat.LaowuCombatEvaluator;
import com.laowu.cat.LaowuTemperament;
import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Triumphant pursuit AI ("乘胜追击"):
 * When one cat flees/retreats during a Cat Duel (especially a player-thrown forced Cat Duel),
 * the winning/aggressive cat sprints after the fleeing rival, leaping to close the gap and
 * delivering chasing paw swats while strictly respecting the non-lethal yield floor!
 */
public final class LaowuChaseGoal extends Goal {
	private final Cat cat;
	private final LaowuCatAccess access;

	private int repathTicks;
	private int swatCooldown;
	private int pounceCooldown;
	private int snarlCooldown;
	private boolean nextLeftSwipe = true;

	public LaowuChaseGoal(Cat cat) {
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
		if (cat.isBaby() || cat.isOrderedToSit() || cat.isSleeping() || cat.isPassenger()
			|| access.laowu$isCarried() || access.laowu$isDeparting()
			|| access.laowu$isInDuel() || access.laowu$getRetreatTicks() > 0
			|| access.laowu$getActionState() == LaowuActionState.CONFUSED) {
			return false;
		}
		if (!access.laowu$isChasing()) {
			return false;
		}
		if (cat.getHealth() <= cat.getMaxHealth() * 0.35F) {
			access.laowu$cancelChase();
			return false;
		}
		Cat target = resolveTarget();
		return isValidChaseTarget(target);
	}

	@Override
	public boolean canContinueToUse() {
		if (cat.isBaby() || cat.isOrderedToSit() || cat.isSleeping() || cat.isPassenger()
			|| access.laowu$isCarried() || access.laowu$isDeparting()
			|| access.laowu$isInDuel() || access.laowu$getRetreatTicks() > 0
			|| !access.laowu$isChasing()
			|| cat.getHealth() <= cat.getMaxHealth() * 0.35F) {
			return false;
		}
		Cat target = resolveTarget();
		if (!isValidChaseTarget(target)) {
			return false;
		}
		LaowuCatAccess targetAcc = (LaowuCatAccess) target;
		// Stop once the fleeing rival has stopped retreating and safely put distance between them
		if (targetAcc.laowu$getRetreatTicks() <= 0 && cat.distanceToSqr(target) > 100.0) {
			return false;
		}
		return true;
	}

	@Override
	public void start() {
		access.laowu$setRestingInNest(false);
		cat.setInSittingPose(false);
		cat.setSprinting(true);
		access.laowu$startAction(LaowuActionState.CHASE_SPRINT, LaowuActionState.CHASE_SPRINT.defaultDurationTicks());
		repathTicks = 0;
		swatCooldown = 6;
		pounceCooldown = 14;
		snarlCooldown = 18;

		Cat target = resolveTarget();
		if (target != null) {
			cat.getLookControl().setLookAt(target, 45.0F, 40.0F);
			if (cat.onGround() && cat.distanceToSqr(target) > 3.5) {
				Vec3 dir = target.position().subtract(cat.position());
				double h = Math.max(0.05, Math.hypot(dir.x, dir.z));
				cat.setDeltaMovement(dir.x / h * 0.56, 0.22, dir.z / h * 0.56);
				cat.needsSync = true;
			}
			if (cat.level() instanceof ServerLevel serverLevel) {
				serverLevel.playSound(null, cat.blockPosition(), LaowuSounds.CAT_HISS, SoundSource.NEUTRAL,
					0.95F, 0.94F + cat.getRandom().nextFloat() * 0.14F);
				serverLevel.sendParticles(ParticleTypes.ANGRY_VILLAGER,
					cat.getX(), cat.getEyeY() + 0.28, cat.getZ(), 3, 0.18, 0.10, 0.18, 0.02);
			}
		}
	}

	@Override
	public void stop() {
		cat.setSprinting(false);
		cat.getNavigation().stop();
		boolean endedNormally = cat.isAlive() && !access.laowu$isCarried() && !access.laowu$isDeparting()
			&& access.laowu$getRetreatTicks() <= 0 && !access.laowu$isInDuel();
		access.laowu$cancelChase();
		if (endedNormally) {
			access.laowu$triggerVictoryFlourish();
		} else if (access.laowu$getActionState() == LaowuActionState.CHASE_SPRINT) {
			access.laowu$startAction(LaowuActionState.IDLE, 1);
		}
	}

	@Override
	public void tick() {
		if (!access.laowu$isChasing()) {
			return;
		}
		Cat target = resolveTarget();
		if (!isValidChaseTarget(target)) {
			access.laowu$cancelChase();
			return;
		}
		cat.setSprinting(true);
		cat.getLookControl().setLookAt(target, 45.0F, 40.0F);
		LaowuActionState curAct = access.laowu$getActionState();
		if (curAct != LaowuActionState.POUNCE && curAct != LaowuActionState.SWIPE_LEFT && curAct != LaowuActionState.SWIPE_RIGHT
			&& (curAct != LaowuActionState.CHASE_SPRINT || access.laowu$getActionTicks() < 8)) {
			access.laowu$startAction(LaowuActionState.CHASE_SPRINT, LaowuActionState.CHASE_SPRINT.defaultDurationTicks());
		}

		if (swatCooldown > 0) swatCooldown--;
		if (pounceCooldown > 0) pounceCooldown--;
		if (snarlCooldown > 0) snarlCooldown--;

		int laowu = access.laowu$getLaowuValue();
		double distSqr = cat.distanceToSqr(target);

		// Rapid pursuit pathing (faster than LaowuRetreatGoal's 1.45 so the chaser genuinely closes the gap!)
		if (--repathTicks <= 0) {
			repathTicks = 3;
			double chaseSpeed = 1.48 + (laowu / 100.0) * 0.16;
			cat.getNavigation().moveTo(target, chaseSpeed);
		}

		// Periodic angry chase yowl / hiss particles while running
		if (snarlCooldown <= 0 && cat.level() instanceof ServerLevel serverLevel) {
			snarlCooldown = 28 + cat.getRandom().nextInt(16);
			serverLevel.playSound(null, cat.blockPosition(), LaowuSounds.CAT_GROWL, SoundSource.NEUTRAL,
				0.82F, 0.96F + cat.getRandom().nextFloat() * 0.16F);
			serverLevel.sendParticles(ParticleTypes.ANGRY_VILLAGER,
				cat.getX(), cat.getEyeY() + 0.26, cat.getZ(), 2, 0.16, 0.08, 0.16, 0.01);
		}

		// Mid-range pursuit pounce to cut off the fleeing rival!
		if (pounceCooldown <= 0 && cat.onGround() && distSqr >= 6.25 && distSqr <= 25.0) {
			access.laowu$startAction(LaowuActionState.POUNCE, LaowuActionState.POUNCE.defaultDurationTicks());
			Vec3 dir = target.position().subtract(cat.position());
			double h = Math.max(0.05, Math.hypot(dir.x, dir.z));
			cat.setDeltaMovement(dir.x / h * 0.72, 0.34, dir.z / h * 0.72);
			cat.needsSync = true;
			if (cat.level() instanceof ServerLevel serverLevel) {
				serverLevel.playSound(null, cat.blockPosition(), LaowuSounds.CAT_POUNCE, SoundSource.NEUTRAL,
					0.90F, 0.96F + cat.getRandom().nextFloat() * 0.14F);
				serverLevel.sendParticles(ParticleTypes.CLOUD,
					cat.getX(), cat.getY() + 0.1, cat.getZ(), 4, 0.16, 0.05, 0.16, 0.04);
			}
			pounceCooldown = 36;
			return;
		}

		// Catch-up chasing paw swat ("追尾猫猫拳"): strictly clamped by non-lethal duel floor!
		if (distSqr <= 4.8 && swatCooldown <= 0) {
			LaowuActionState swipe = nextLeftSwipe ? LaowuActionState.SWIPE_LEFT : LaowuActionState.SWIPE_RIGHT;
			nextLeftSwipe = !nextLeftSwipe;
			access.laowu$startAction(swipe, swipe.defaultDurationTicks());
			applyNonLethalChaseSwat(target, laowu);
			swatCooldown = 14;
		}
	}

	private void applyNonLethalChaseSwat(Cat target, int laowu) {
		if (!(cat.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		float raw = LaowuTemperament.scaleCombatDamage(0.70F + (laowu / 100.0F) * 0.75F);
		float safeDamage = LaowuCombatEvaluator.clampNonLethalDuelDamage(
			target.getHealth(), target.getMaxHealth(), target.isTame(), raw);
		if (safeDamage > 0.05F) {
			target.hurtServer(serverLevel, cat.damageSources().mobAttack(cat), safeDamage);
		}
		// Maintain hard Cat-vs-Cat Mob.target isolation!
		if (target.getLastHurtByMob() instanceof Cat) {
			target.setLastHurtByMob(null);
		}
		if (target.getTarget() instanceof Cat) {
			target.setTarget(null);
		}
		serverLevel.playSound(null, target.blockPosition(), LaowuSounds.CAT_SWIPE, SoundSource.NEUTRAL,
			0.88F, 0.98F + cat.getRandom().nextFloat() * 0.18F);

		Vec3 push = target.position().subtract(cat.position());
		double h = Math.max(0.05, Math.hypot(push.x, push.z));
		target.push(push.x / h * 0.34, 0.16, push.z / h * 0.34);
		serverLevel.sendParticles(ParticleTypes.CRIT,
			target.getX(), target.getY(0.55), target.getZ(), 3, 0.20, 0.18, 0.20, 0.04);
	}

	private boolean isValidChaseTarget(@Nullable Cat target) {
		if (target == null || target == cat || !target.isAlive() || target.isPassenger() || target.isBaby()) {
			return false;
		}
		LaowuCatAccess targetAcc = (LaowuCatAccess) target;
		if (targetAcc.laowu$isCarried() || targetAcc.laowu$isDeparting() || targetAcc.laowu$isRestingInNest()) {
			return false;
		}
		return cat.distanceToSqr(target) <= 484.0; // within 22 blocks
	}

	@Nullable
	private Cat resolveTarget() {
		UUID targetId = access.laowu$getChaseTargetUuid();
		if (targetId == null || !(cat.level() instanceof ServerLevel serverLevel)) {
			return null;
		}
		Entity e = serverLevel.getEntity(targetId);
		return e instanceof Cat other ? other : null;
	}
}
