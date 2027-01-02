package com.laowu.cat.ai;

import com.laowu.LaowuSounds;
import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.cat.LaowuCombatEvaluator;
import com.laowu.cat.LaowuTemperament;
import java.util.EnumSet;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.phys.Vec3;

/**
 * Realistic feline melee & pounce combat AI against hostile mobs:
 * - Evaluates height advantage, self HP, hidden Laowu value & tamed status via {@link LaowuCombatEvaluator}
 * - Retreats safely with tucked tail if heavily injured / outmatched
 * - Opening intimidation hiss, mid-range crouch-and-pounce leap, alternating left/right paw slap combos
 * - Occasional iconic mid-battle "chewing gum" jaw-chomp stare-down between combos!
 */
public final class LaowuCombatGoal extends Goal {
	private final Cat cat;
	private final LaowuCatAccess access;
	private int attackCooldown;
	private int pounceCooldown;
	private int earthSlamCooldown;
	private int chewCooldown;
	private int comboRemaining;
	private boolean nextLeftSwipe = true;
	private int pounceWindupTicks;
	private boolean pounceHitApplied;
	private int engagedTargetId = -1;
	private int repathTicks;

	public LaowuCombatGoal(Cat cat) {
		this.cat = cat;
		this.access = (LaowuCatAccess) cat;
		this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
	}

	@Override
	public boolean canUse() {
		if (cat.isPassenger() || access.laowu$isCarried() || cat.isOrderedToSit() || cat.isSleeping()
			|| access.laowu$isDeparting() || access.laowu$isInDuel() || access.laowu$isChasing()) {
			return false;
		}
		if (access.laowu$getRetreatTicks() > 0 || access.laowu$getActionState() == LaowuActionState.CONFUSED) {
			return false;
		}
		LivingEntity target = cat.getTarget();
		if (target instanceof Cat) {
			// Cat-vs-cat encounters are strictly handled non-lethally by LaowuDuelGoal
			cat.setTarget(null);
			return false;
		}
		if (target != null && access.laowu$isSingleThreadLocked()
			&& target.getUUID().equals(access.laowu$getThrowerUuid())) {
			cat.setTarget(null);
			return false;
		}
		return target != null && target.isAlive() && !target.isSpectator();
	}

	@Override
	public boolean canContinueToUse() {
		if (cat.isPassenger() || access.laowu$isCarried() || cat.isOrderedToSit()
			|| access.laowu$isDeparting() || access.laowu$isInDuel() || access.laowu$isChasing()
			|| access.laowu$getRetreatTicks() > 0) {
			return false;
		}
		LivingEntity target = cat.getTarget();
		if (target instanceof Cat) {
			cat.setTarget(null);
			return false;
		}
		if (target == null || !target.isAlive() || target.isSpectator()) {
			return false;
		}
		if (access.laowu$isSingleThreadLocked() && target.getUUID().equals(access.laowu$getThrowerUuid())) {
			cat.setTarget(null);
			return false;
		}
		double maxDistSqr = access.laowu$isSingleThreadLocked() ? 576.0 : 324.0;
		return cat.distanceToSqr(target) < maxDistSqr;
	}

	@Override
	public void start() {
		access.laowu$setRestingInNest(false);
		LivingEntity target = cat.getTarget();
		if (target != null && target.getId() != engagedTargetId) {
			engagedTargetId = target.getId();
			if (access.laowu$getHissCooldown() <= 0 && cat.distanceToSqr(target) > 6.0
				&& access.laowu$getActionState() == LaowuActionState.IDLE) {
				access.laowu$performHiss(target, false);
				attackCooldown = 14;
			}
		}
		repathTicks = 0;
		pounceWindupTicks = 0;
		pounceHitApplied = false;
	}

	@Override
	public void stop() {
		cat.setSprinting(false);
		cat.getNavigation().stop();
		LivingEntity target = cat.getTarget();
		double maxDistSqr = access.laowu$isSingleThreadLocked() ? 576.0 : 324.0;
		if (target != null && (!target.isAlive() || target.isSpectator() || cat.distanceToSqr(target) >= maxDistSqr)) {
			cat.setTarget(null);
		}
		comboRemaining = 0;
		pounceWindupTicks = 0;
		pounceHitApplied = false;
	}

	@Override
	public void tick() {
		LivingEntity target = cat.getTarget();
		if (target == null) {
			return;
		}
		cat.getLookControl().setLookAt(target, 35.0F, 35.0F);

		if (attackCooldown > 0) attackCooldown--;
		if (pounceCooldown > 0) pounceCooldown--;
		if (earthSlamCooldown > 0) earthSlamCooldown--;
		if (chewCooldown > 0) chewCooldown--;

		// Tactical advantage check (height delta + HP + hidden Laowu + tamed/home)
		LaowuCombatEvaluator.Assessment eval = LaowuDuelGoal.evaluateAgainst(cat, target, false);
		float retreatHpRatio = access.laowu$isSingleThreadLocked() ? 0.25F : 0.35F;
		if (eval.decision() == LaowuCombatEvaluator.TacticalDecision.RETREAT && cat.getHealth() <= cat.getMaxHealth() * retreatHpRatio) {
			cat.setTarget(null);
			access.laowu$triggerRetreat(target, 60);
			return;
		}

		int laowu = access.laowu$getLaowuValue();
		double distSqr = cat.distanceToSqr(target);

		// Handle active pounce wind-up and mid-air leap hit
		if (pounceWindupTicks > 0) {
			pounceWindupTicks--;
			cat.getNavigation().stop();
			if (pounceWindupTicks == 0) {
				Vec3 dir = target.position().subtract(cat.position());
				double horizLen = Math.max(0.01, Math.hypot(dir.x, dir.z));
				double speed = 0.72 + (laowu / 100.0) * 0.22;
				cat.setDeltaMovement(dir.x / horizLen * speed, 0.42, dir.z / horizLen * speed);
				cat.needsSync = true;
				if (cat.level() instanceof ServerLevel serverLevel) {
					serverLevel.playSound(null, cat.blockPosition(), LaowuSounds.CAT_POUNCE, SoundSource.NEUTRAL,
						0.95F, 0.94F + cat.getRandom().nextFloat() * 0.14F);
				}
			}
			return;
		}

		if (access.laowu$getActionState() == LaowuActionState.POUNCE && !pounceHitApplied && distSqr <= 4.8) {
			pounceHitApplied = true;
			applyCatStrike(target, laowu, 1.25F, true);
			comboRemaining = Math.max(0, LaowuTemperament.swipeComboCount(laowu) - 1);
			attackCooldown = 8;
			return;
		}

		if ((access.laowu$getActionState() == LaowuActionState.CHEW_GUM
			|| access.laowu$getActionState() == LaowuActionState.EARTH_SLAM)
			&& access.laowu$getActionTicks() > 4) {
			cat.getNavigation().stop();
			return;
		}

		// Navigate swiftly toward target (extra relentless sprint pursuit for forced thrown duels & fleeing prey!)
		boolean fastPursuit = access.laowu$isSingleThreadLocked() || distSqr > 9.0;
		cat.setSprinting(fastPursuit && distSqr > 4.0);
		if (--repathTicks <= 0) {
			repathTicks = fastPursuit ? 3 : 5;
			double moveSpeed = (fastPursuit ? 1.42 : 1.28) + (laowu / 100.0) * 0.16;
			cat.getNavigation().moveTo(target, moveSpeed);
		}

		// Signature "老吴撼地掌" (bluff-charge burst -> rear up -> double-paw ground slam shockwave!)
		if (earthSlamCooldown <= 0 && attackCooldown <= 0 && cat.onGround()
			&& laowu >= 35 && distSqr >= 4.0 && distSqr <= 21.5 && cat.getRandom().nextFloat() < 0.36F) {
			access.laowu$performEarthSlam(target, false);
			earthSlamCooldown = Math.max(85, 135 - laowu / 2);
			attackCooldown = 28;
			return;
		}

		// Mid-range crouch-and-pounce (extra eager when holding high ground!)
		double pounceMin = eval.heightFactor() >= 0.14F ? 5.0 : 6.8;
		if (pounceCooldown <= 0 && attackCooldown <= 0 && cat.onGround() && distSqr >= pounceMin && distSqr <= 34.0) {
			access.laowu$startAction(LaowuActionState.POUNCE, LaowuActionState.POUNCE.defaultDurationTicks());
			pounceWindupTicks = 5;
			pounceHitApplied = false;
			pounceCooldown = Math.max(50, 110 - laowu / 2);
			return;
		}

		// Close-range rapid paw slap combo!
		double reachSqr = Math.pow(cat.getBbWidth() * 2.0 + target.getBbWidth() + 0.9, 2.0);
		if (distSqr <= reachSqr && attackCooldown <= 0) {
			LaowuActionState swipe = nextLeftSwipe ? LaowuActionState.SWIPE_LEFT : LaowuActionState.SWIPE_RIGHT;
			nextLeftSwipe = !nextLeftSwipe;
			access.laowu$startAction(swipe, swipe.defaultDurationTicks());
			applyCatStrike(target, laowu, 1.0F, false);

			if (comboRemaining <= 0) {
				comboRemaining = LaowuTemperament.swipeComboCount(laowu) - 1;
			} else {
				comboRemaining--;
			}

			if (comboRemaining > 0) {
				attackCooldown = 7;
			} else {
				attackCooldown = LaowuTemperament.attackCooldownTicks(laowu);
				if (cat.onGround() && cat.getRandom().nextFloat() < 0.45F) {
					Vec3 away = cat.position().subtract(target.position()).normalize();
					cat.setDeltaMovement(away.x * 0.28, 0.18, away.z * 0.28);
				}
				// Iconic mid-battle chew-gum pause for sassy/high-XM cats (skip if target is actively bolting away!)
				if (chewCooldown <= 0 && laowu >= 50 && distSqr <= 6.25 && cat.getRandom().nextFloat() < 0.28F) {
					access.laowu$playChewGum(target);
					chewCooldown = 80;
					attackCooldown = Math.max(attackCooldown, 24);
				}
			}
		}
	}

	private void applyCatStrike(LivingEntity target, int laowu, float damageMultiplier, boolean pounce) {
		if (!(cat.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		float baseDamage = LaowuTemperament.scaleCombatDamage(1.5F) + LaowuTemperament.meleeDamageBonus(laowu);
		float totalDamage = baseDamage * damageMultiplier;
		if (target instanceof Cat targetCat) {
			totalDamage = LaowuCombatEvaluator.clampNonLethalDuelDamage(
				targetCat.getHealth(), targetCat.getMaxHealth(), targetCat.isTame(), totalDamage
			);
			if (totalDamage <= 0.05F) {
				cat.setTarget(null);
				return;
			}
		}
		boolean hurt = target.hurtServer(serverLevel, cat.damageSources().mobAttack(cat), totalDamage);

		serverLevel.playSound(null, target.blockPosition(), LaowuSounds.CAT_SWIPE, SoundSource.NEUTRAL,
			pounce ? 1.0F : 0.88F, 0.92F + cat.getRandom().nextFloat() * 0.18F);

		if (hurt) {
			Vec3 push = target.position().subtract(cat.position());
			double len = Math.max(0.01, Math.hypot(push.x, push.z));
			double kb = pounce ? 0.42 : 0.22;
			target.push(push.x / len * kb, pounce ? 0.22 : 0.10, push.z / len * kb);

			serverLevel.sendParticles(
				pounce || laowu >= 75 ? ParticleTypes.CRIT : ParticleTypes.SWEEP_ATTACK,
				target.getX(), target.getY(0.55), target.getZ(),
				pounce ? 6 : 2, 0.25, 0.25, 0.25, 0.05
			);

			if (!target.isAlive()) {
				access.laowu$adjustLaowuValue(2);
			}
		}
	}
}
