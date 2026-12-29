package com.laowu.cat.ai;

import com.laowu.LaowuSounds;
import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.cat.LaowuCombatEvaluator;
import com.laowu.cat.LaowuTemperament;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Cat-vs-Cat Duel AI (基米斗):
 * - Spontaneous territorial encounters weighted by height advantage, HP, hidden Laowu value & tamed status.
 * - Provoked high-energy duels triggered by 「古神的低语」.
 * - 4 distinct fast-jump entry animations (crab hop, spring vault, low dash, rear strut).
 * - Standoff & mid-battle "chewing gum" jaw-chomp provocation (嚼口香糖), arching hisses, pounces & paw combos.
 * - Non-lethal yield line: losing cat tucks tail and flees back to its bound nest to recover HP!
 */
public final class LaowuDuelGoal extends Goal {
	private final Cat cat;
	private final LaowuCatAccess access;

	private int scanCooldown = 35;
	private int actionCooldown;
	private int entryTicks;
	private boolean entryImpulseApplied;
	private boolean nextLeftSwipe = true;
	private int comboRemaining;
	private int repathTicks;
	private int chewCooldown;

	public LaowuDuelGoal(Cat cat) {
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
		if (cat.isBaby() || cat.isOrderedToSit() || cat.isSleeping() || access.laowu$isDeparting()) {
			return false;
		}
		if (access.laowu$getRetreatTicks() > 0 || access.laowu$getActionState() == LaowuActionState.CONFUSED) {
			return false;
		}
		// Already in an active duel (e.g. triggered by Elder Whisper or rival challenge)
		if (access.laowu$isInDuel()) {
			return resolveOpponent() != null;
		}
		// Spontaneous cat-vs-cat rivalry check when idle, off cooldown, and not peacefully resting in a nest
		if (access.laowu$getDuelCooldown() > 0 || cat.getTarget() != null
			|| access.laowu$isRestingInNest() || access.laowu$getRestDesireTicks() > 0) {
			return false;
		}
		if (--scanCooldown > 0) {
			return false;
		}
		scanCooldown = 50 + cat.getRandom().nextInt(40);
		return tryInitiateSpontaneousEncounter();
	}

	@Override
	public boolean canContinueToUse() {
		if (cat.isOrderedToSit() || access.laowu$isDeparting() || access.laowu$getRetreatTicks() > 0) {
			return false;
		}
		if (!access.laowu$isInDuel() || access.laowu$getDuelTicksRemaining() <= 0) {
			return false;
		}
		Cat opponent = resolveOpponent();
		if (opponent == null || !opponent.isAlive() || ((LaowuCatAccess) opponent).laowu$isDeparting()) {
			return false;
		}
		return cat.distanceToSqr(opponent) <= 324.0;
	}

	@Override
	public void start() {
		Cat opponent = resolveOpponent();
		if (opponent == null) {
			return;
		}
		access.laowu$setRestingInNest(false);
		cat.setInSittingPose(false);
		repathTicks = 0;
		comboRemaining = 0;
		chewCooldown = 30;
		actionCooldown = 10;

		// Launch one of the 4 iconic fast-jump duel entry animations if not already in one!
		LaowuActionState cur = access.laowu$getActionState();
		if (!cur.isDuelEntry()) {
			LaowuActionState entry = LaowuActionState.randomDuelEntry(cat.getRandom());
			access.laowu$startAction(entry, entry.defaultDurationTicks());
		}
		entryTicks = Math.max(8, access.laowu$getActionTicks());
		entryImpulseApplied = false;
	}

	@Override
	public void stop() {
		cat.getNavigation().stop();
		entryTicks = 0;
		entryImpulseApplied = false;
		comboRemaining = 0;
		if (access.laowu$isInDuel() && !canContinueToUse()) {
			access.laowu$endCatDuel(false);
		}
	}

	@Override
	public void tick() {
		Cat opponent = resolveOpponent();
		if (opponent == null || !opponent.isAlive()) {
			access.laowu$endCatDuel(true);
			return;
		}

		cat.getLookControl().setLookAt(opponent, 45.0F, 40.0F);
		if (actionCooldown > 0) actionCooldown--;
		if (chewCooldown > 0) chewCooldown--;

		// Phase 1: Execute dramatic fast-jump entry physics & vocalization
		if (entryTicks > 0) {
			entryTicks--;
			if (!entryImpulseApplied && entryTicks <= access.laowu$getActionDuration() - 3) {
				entryImpulseApplied = true;
				applyEntryPhysics(opponent, access.laowu$getActionState());
			}
			return;
		}

		// Phase 2: Real-time weighted tactical evaluation (height delta, HP, hidden Laowu, tamed/home)
		LaowuCombatEvaluator.Assessment eval = evaluateAgainst(cat, opponent, true);
		if (eval.mustYieldDuel() || eval.decision() == LaowuCombatEvaluator.TacticalDecision.RETREAT) {
			// Defeated or outmatched -> yield cleanly without dying, tuck tail & flee to bound nest!
			access.laowu$endCatDuel(false);
			((LaowuCatAccess) opponent).laowu$endCatDuel(true);
			access.laowu$triggerRetreat(opponent, 65);
			if (cat.level() instanceof ServerLevel serverLevel) {
				serverLevel.playSound(null, cat.blockPosition(), LaowuSounds.CAT_HISS, SoundSource.NEUTRAL, 0.9F, 1.18F);
			}
			return;
		}

		int laowu = access.laowu$getLaowuValue();
		double distSqr = cat.distanceToSqr(opponent);

		// Wait briefly while finishing a chew-gum taunt or hiss animation
		LaowuActionState curState = access.laowu$getActionState();
		if ((curState == LaowuActionState.CHEW_GUM || curState == LaowuActionState.HISS) && access.laowu$getActionTicks() > 4) {
			cat.getNavigation().stop();
			return;
		}

		// Standoff chew-gum ("嚼口香糖") or intimidation hiss when in balanced/cautious stance!
		if (eval.decision() == LaowuCombatEvaluator.TacticalDecision.CHEW_STANCE && distSqr >= 4.0 && distSqr <= 30.0) {
			if (chewCooldown <= 0 && actionCooldown <= 0) {
				access.laowu$playChewGum(opponent);
				chewCooldown = 65;
				actionCooldown = 26;
				return;
			}
		} else if (eval.decision() == LaowuCombatEvaluator.TacticalDecision.INTIMIDATE_HISS && distSqr <= 25.0) {
			if (access.laowu$getHissCooldown() <= 0 && actionCooldown <= 0) {
				access.laowu$performHiss(opponent, false);
				actionCooldown = 26;
				return;
			}
		}

		// Advance toward opponent (or sidestep into optimal melee distance)
		if (--repathTicks <= 0) {
			repathTicks = 5;
			double speed = 1.26 + (laowu / 100.0) * 0.20;
			cat.getNavigation().moveTo(opponent, speed);
		}

		// Mid-range pounce leap
		if (actionCooldown <= 0 && cat.onGround() && distSqr >= 7.5 && distSqr <= 26.0 && cat.getRandom().nextFloat() < 0.35F) {
			access.laowu$startAction(LaowuActionState.POUNCE, LaowuActionState.POUNCE.defaultDurationTicks());
			Vec3 dir = opponent.position().subtract(cat.position());
			double h = Math.max(0.05, Math.hypot(dir.x, dir.z));
			cat.setDeltaMovement(dir.x / h * 0.68, 0.38, dir.z / h * 0.68);
			cat.needsSync = true;
			if (cat.level() instanceof ServerLevel serverLevel) {
				serverLevel.playSound(null, cat.blockPosition(), LaowuSounds.CAT_POUNCE, SoundSource.NEUTRAL, 0.9F, 0.95F + cat.getRandom().nextFloat() * 0.14F);
			}
			actionCooldown = 16;
			return;
		}

		// Close-range rapid cat-slap duel exchange + iconic mid-battle chew-gum pause!
		double reachSqr = 5.2;
		if (distSqr <= reachSqr && actionCooldown <= 0) {
			LaowuActionState swipe = nextLeftSwipe ? LaowuActionState.SWIPE_LEFT : LaowuActionState.SWIPE_RIGHT;
			nextLeftSwipe = !nextLeftSwipe;
			access.laowu$startAction(swipe, swipe.defaultDurationTicks());
			applyNonLethalDuelStrike(opponent, laowu);

			if (comboRemaining <= 0) {
				comboRemaining = Math.max(0, LaowuTemperament.swipeComboCount(laowu) - 1);
			} else {
				comboRemaining--;
			}

			if (comboRemaining > 0) {
				actionCooldown = 6;
			} else {
				// Backstep + 35% chance to break into iconic mid-fight "chewing gum" stare-down!
				if (cat.onGround()) {
					Vec3 away = cat.position().subtract(opponent.position());
					double h = Math.max(0.05, Math.hypot(away.x, away.z));
					cat.setDeltaMovement(away.x / h * 0.32, 0.20, away.z / h * 0.32);
					cat.needsSync = true;
				}
				if (chewCooldown <= 0 && cat.getRandom().nextFloat() < 0.38F) {
					access.laowu$playChewGum(opponent);
					chewCooldown = 70;
					actionCooldown = 28;
				} else {
					actionCooldown = Math.max(12, LaowuTemperament.attackCooldownTicks(laowu));
				}
			}
		}
	}

	private boolean tryInitiateSpontaneousEncounter() {
		if (!(cat.level() instanceof ServerLevel serverLevel)) {
			return false;
		}
		int selfLaowu = access.laowu$getLaowuValue();
		if (cat.getHealth() < cat.getMaxHealth() * 0.45F) {
			return false;
		}
		AABB box = cat.getBoundingBox().inflate(6.5, 3.0, 6.5);
		List<Cat> rivals = serverLevel.getEntitiesOfClass(Cat.class, box, other ->
			other != cat && other.isAlive() && !other.isBaby() && !other.isOrderedToSit()
				&& !((LaowuCatAccess) other).laowu$isDeparting()
				&& !((LaowuCatAccess) other).laowu$isInDuel()
				&& ((LaowuCatAccess) other).laowu$getDuelCooldown() <= 0
		);
		if (rivals.isEmpty()) {
			return false;
		}
		Cat rival = rivals.get(cat.getRandom().nextInt(rivals.size()));
		LaowuCombatEvaluator.Assessment eval = evaluateAgainst(cat, rival, true);

		// Low-advantage cat confronted by a fierce/high-ground rival spontaneously hisses & retreats!
		if (eval.decision() == LaowuCombatEvaluator.TacticalDecision.RETREAT) {
			access.laowu$performHiss(rival, false);
			access.laowu$triggerRetreat(rival, 45);
			return false;
		}

		// Require meaningful XM or strong high-ground advantage so gentle housecats don't brawl nonstop
		if (selfLaowu < 52 && eval.heightFactor() < 0.14F) {
			return false;
		}
		if (eval.advantageScore() < 0.05F) {
			// Mid-range warning chew/hiss without starting a full brawl yet
			if (access.laowu$getHissCooldown() <= 0 && cat.getRandom().nextFloat() < 0.35F) {
				access.laowu$performHiss(rival, false);
			}
			return false;
		}
		if (cat.getRandom().nextFloat() > 0.30F) {
			return false;
		}

		access.laowu$startCatDuel(rival, false);
		((LaowuCatAccess) rival).laowu$startCatDuel(cat, false);
		return true;
	}

	private void applyEntryPhysics(Cat opponent, LaowuActionState entryStyle) {
		Vec3 toOpp = opponent.position().subtract(cat.position());
		double h = Math.max(0.05, Math.hypot(toOpp.x, toOpp.z));
		double nx = toOpp.x / h;
		double nz = toOpp.z / h;
		// Perpendicular vector for authentic sideways crab-hop!
		double side = cat.getRandom().nextBoolean() ? 1.0 : -1.0;
		double px = -nz * side;
		double pz = nx * side;

		switch (entryStyle) {
			case ENTRY_CRAB_HOP -> cat.setDeltaMovement(nx * 0.38 + px * 0.36, 0.36, nz * 0.38 + pz * 0.36);
			case ENTRY_SPRING_VAULT -> cat.setDeltaMovement(nx * 0.72, 0.48, nz * 0.72);
			case ENTRY_LOW_DASH -> cat.setDeltaMovement(nx * 0.86, 0.14, nz * 0.86);
			case ENTRY_REAR_STRUT -> cat.setDeltaMovement(nx * 0.28, 0.30, nz * 0.28);
			default -> cat.setDeltaMovement(nx * 0.50, 0.34, nz * 0.50);
		}
		cat.needsSync = true;
		if (cat.level() instanceof ServerLevel serverLevel) {
			serverLevel.playSound(null, cat.blockPosition(), LaowuSounds.CAT_DUEL_YOWL, SoundSource.NEUTRAL,
				0.95F, 0.90F + cat.getRandom().nextFloat() * 0.22F);
			serverLevel.sendParticles(ParticleTypes.CLOUD,
				cat.getX(), cat.getY() + 0.1, cat.getZ(), 5, 0.18, 0.05, 0.18, 0.04);
		}
	}

	private void applyNonLethalDuelStrike(Cat opponent, int laowu) {
		if (!(cat.level() instanceof ServerLevel serverLevel) || !access.laowu$isInDuel()) {
			return;
		}
		float raw = 1.6F + (laowu / 100.0F) * 2.2F;
		float safeDamage = LaowuCombatEvaluator.clampNonLethalDuelDamage(
			opponent.getHealth(), opponent.getMaxHealth(), opponent.isTame(), raw);
		if (safeDamage > 0.05F) {
			opponent.hurtServer(serverLevel, cat.damageSources().mobAttack(cat), safeDamage);
		}
		// Never allow a duel slap to leak into vanilla retaliation targeting
		if (opponent.getLastHurtByMob() instanceof Cat) {
			opponent.setLastHurtByMob(null);
		}
		if (opponent.getTarget() instanceof Cat) {
			opponent.setTarget(null);
		}
		serverLevel.playSound(null, opponent.blockPosition(), LaowuSounds.CAT_SWIPE, SoundSource.NEUTRAL,
			0.90F, 0.95F + cat.getRandom().nextFloat() * 0.20F);

		Vec3 push = opponent.position().subtract(cat.position());
		double h = Math.max(0.05, Math.hypot(push.x, push.z));
		opponent.push(push.x / h * 0.28, 0.16, push.z / h * 0.28);
		serverLevel.sendParticles(ParticleTypes.CRIT,
			opponent.getX(), opponent.getY(0.55), opponent.getZ(), 4, 0.22, 0.20, 0.22, 0.04);

		// Check immediately if opponent reached the safe yield line or must retreat!
		LaowuCombatEvaluator.Assessment oppEval = evaluateAgainst(opponent, cat, true);
		if (oppEval.mustYieldDuel() || oppEval.decision() == LaowuCombatEvaluator.TacticalDecision.RETREAT) {
			((LaowuCatAccess) opponent).laowu$endCatDuel(false);
			((LaowuCatAccess) opponent).laowu$triggerRetreat(cat, 70);
			access.laowu$endCatDuel(true);
		}
	}

	@Nullable
	private Cat resolveOpponent() {
		UUID oppId = access.laowu$getDuelOpponentUuid();
		if (oppId == null || !(cat.level() instanceof ServerLevel serverLevel)) {
			return null;
		}
		Entity e = serverLevel.getEntity(oppId);
		return e instanceof Cat other ? other : null;
	}

	public static LaowuCombatEvaluator.Assessment evaluateAgainst(Cat self, LivingEntity target, boolean catDuel) {
		LaowuCatAccess selfAcc = (LaowuCatAccess) self;
		int oppLaowu = target instanceof LaowuCatAccess other ? other.laowu$getLaowuValue() : 50;
		boolean nearHome = false;
		if (self.isTame()) {
			LivingEntity owner = self.getOwner();
			if (owner != null && owner.isAlive() && self.distanceToSqr(owner) <= 144.0) {
				nearHome = true;
			}
			BlockPos nest = selfAcc.laowu$getBoundNestPos();
			if (nest != null && nest.distToCenterSqr(self.position()) <= 144.0) {
				nearHome = true;
			}
		}
		return LaowuCombatEvaluator.evaluate(new LaowuCombatEvaluator.Context(
			self.getY(),
			target.getY(),
			self.getHealth(),
			self.getMaxHealth(),
			target.getHealth(),
			target.getMaxHealth(),
			selfAcc.laowu$getLaowuValue(),
			oppLaowu,
			self.isTame(),
			nearHome,
			catDuel
		));
	}
}
