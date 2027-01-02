package com.laowu.cat.ai;

import com.laowu.LaowuSounds;
import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.cat.LaowuCatNames;
import com.laowu.cat.LaowuCombatEvaluator;
import com.laowu.cat.LaowuTemperament;
import com.laowu.config.LaowuConfig;
import com.laowu.nest.CatNestBlockEntity;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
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
 * Cat-vs-Cat Duel AI (基米斗) v1.2.0:
 * - Phase 1 (Extended Psychological Standoff, 4.5-6.25s): slow sideways circling, tilted head &
 *   deliberate averted sidelong glare ("不注视的注视"), alternating long "老吴~~~" yowls & chew-gum taunts!
 * - Phase 2 (Explosive Jump Entry): 4 dramatic entry animations (crab hop, spring vault, low dash, rear strut).
 * - Phase 3 (Multi-Round Paced Combat): softer per-slap damage for authentic multi-exchange duels,
 *   mid-battle chew-gum / standoff breathers, and strict non-lethal yield with aggrieved whine -> nest recovery!
 * - Owner-aware spontaneous duel probability: same-owner housemates rarely fight spontaneously,
 *   while different-owner or feral stray cats engage much more readily!
 */
public final class LaowuDuelGoal extends Goal {
	private final Cat cat;
	private final LaowuCatAccess access;

	private int scanCooldown = 35;
	private int actionCooldown;
	private int entryTicks;
	private boolean entryStarted;
	private boolean entryImpulseApplied;
	private boolean nextLeftSwipe = true;
	private int comboRemaining;
	private int repathTicks;
	private int chewCooldown;
	private int yowlCooldown;
	private int earthSlamCooldown;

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
		if (cat.isBaby() || cat.isOrderedToSit() || cat.isSleeping() || cat.isPassenger() || access.laowu$isCarried() || access.laowu$isDeparting()) {
			return false;
		}
		if (access.laowu$getRetreatTicks() > 0 || access.laowu$isChasing()
			|| access.laowu$getActionState() == LaowuActionState.CONFUSED) {
			return false;
		}
		if (access.laowu$isBusyInLockedFight() && !access.laowu$isInDuel()) {
			return false;
		}
		if (access.laowu$isInDuel()) {
			return resolveOpponent() != null;
		}
		if (access.laowu$getDuelCooldown() > 0 || cat.getTarget() != null
			|| access.laowu$isRestingInNest() || access.laowu$getRestDesireTicks() > 0
			|| isProtectedNighttimeHomecat(cat, access)) {
			return false;
		}
		if (--scanCooldown > 0) {
			return false;
		}
		scanCooldown = 45 + cat.getRandom().nextInt(35);
		return tryInitiateSpontaneousEncounter();
	}

	@Override
	public boolean canContinueToUse() {
		if (cat.isOrderedToSit() || cat.isPassenger() || access.laowu$isCarried() || access.laowu$isDeparting() || access.laowu$getRetreatTicks() > 0) {
			return false;
		}
		if (!access.laowu$isInDuel() || access.laowu$getDuelTicksRemaining() <= 0) {
			return false;
		}
		Cat opponent = resolveOpponent();
		if (opponent == null || !opponent.isAlive() || opponent.isPassenger() || ((LaowuCatAccess) opponent).laowu$isCarried() || ((LaowuCatAccess) opponent).laowu$isDeparting()) {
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
		chewCooldown = 35;
		actionCooldown = 10;
		// Stagger initial yowl between the two rivals so they alternate calling "老吴~~~" at each other!
		yowlCooldown = (cat.getId() & 1) == 0 ? 4 : 26;
		entryStarted = false;
		entryTicks = 0;
		entryImpulseApplied = false;

		if (access.laowu$getStandoffTicks() > 0) {
			access.laowu$startAction(LaowuActionState.STANDOFF, Math.max(20, access.laowu$getStandoffTicks()));
		}
	}

	@Override
	public void stop() {
		cat.getNavigation().stop();
		entryTicks = 0;
		entryStarted = false;
		entryImpulseApplied = false;
		comboRemaining = 0;
		if (access.laowu$isInDuel() && !canContinueToUse()) {
			access.laowu$endCatDuel(false);
		}
	}

	@Override
	public void tick() {
		if (!access.laowu$isInDuel()) {
			return;
		}
		Cat opponent = resolveOpponent();
		if (opponent == null || !opponent.isAlive()) {
			access.laowu$endCatDuel(true);
			return;
		}

		if (actionCooldown > 0) actionCooldown--;
		if (chewCooldown > 0) chewCooldown--;
		if (yowlCooldown > 0) yowlCooldown--;
		if (earthSlamCooldown > 0) earthSlamCooldown--;

		// ==================== PHASE 1: Extended Classic Psychological Standoff ====================
		// Tilted head + averted sidelong glare ("不注视的注视") + alternating long "老吴~~~" yowls + chew-gum!
		int standoff = access.laowu$getStandoffTicks();
		if (standoff > 0) {
			LaowuCombatEvaluator.Assessment preEval = evaluateAgainst(cat, opponent, true);
			if (preEval.mustYieldDuel()) {
				concludeDuelWithRetreatAndChase(cat, opponent);
				return;
			}
			access.laowu$setStandoffTicks(standoff - 1);
			tickStandoffPhase(opponent, standoff);
			return;
		}

		// ==================== PHASE 2: Explosive Fast-Jump Duel Entry ====================
		if (!entryStarted) {
			entryStarted = true;
			LaowuActionState entry = LaowuActionState.randomDuelEntry(cat.getRandom());
			access.laowu$startAction(entry, entry.defaultDurationTicks());
			entryTicks = Math.max(10, entry.defaultDurationTicks());
			entryImpulseApplied = false;
		}
		cat.getLookControl().setLookAt(opponent, 45.0F, 40.0F);
		if (entryTicks > 0) {
			entryTicks--;
			if (!entryImpulseApplied && entryTicks <= access.laowu$getActionDuration() - 3) {
				entryImpulseApplied = true;
				applyEntryPhysics(opponent, access.laowu$getActionState());
			}
			return;
		}

		// ==================== PHASE 3: Multi-Round Paced Cat-Fight ====================
		LaowuCombatEvaluator.Assessment eval = evaluateAgainst(cat, opponent, true);
		if (eval.mustYieldDuel() || eval.decision() == LaowuCombatEvaluator.TacticalDecision.RETREAT) {
			concludeDuelWithRetreatAndChase(cat, opponent);
			return;
		}

		int laowu = access.laowu$getLaowuValue();
		double distSqr = cat.distanceToSqr(opponent);

		// Finish active chew-gum, earth-slam, hiss or mid-fight standoff breather before re-engaging
		LaowuActionState curState = access.laowu$getActionState();
		if ((curState == LaowuActionState.CHEW_GUM || curState == LaowuActionState.HISS
			|| curState == LaowuActionState.STANDOFF || curState == LaowuActionState.EARTH_SLAM)
			&& access.laowu$getActionTicks() > 4) {
			cat.getNavigation().stop();
			return;
		}

		if (eval.decision() == LaowuCombatEvaluator.TacticalDecision.CHEW_STANCE && distSqr >= 4.0 && distSqr <= 30.0) {
			if (chewCooldown <= 0 && actionCooldown <= 0) {
				access.laowu$playChewGum(opponent);
				chewCooldown = 70;
				actionCooldown = 32;
				return;
			}
		} else if (eval.decision() == LaowuCombatEvaluator.TacticalDecision.INTIMIDATE_HISS && distSqr <= 25.0) {
			if (access.laowu$getHissCooldown() <= 0 && actionCooldown <= 0) {
				access.laowu$performHiss(opponent, false);
				actionCooldown = 28;
				return;
			}
		}

		if (--repathTicks <= 0) {
			repathTicks = 5;
			double speed = 1.24 + (laowu / 100.0) * 0.18;
			cat.getNavigation().moveTo(opponent, speed);
		}

		// Signature "老吴撼地掌" intimidating double-paw ground slam during Cat Duels!
		if (earthSlamCooldown <= 0 && actionCooldown <= 0 && cat.onGround()
			&& distSqr >= 3.2 && distSqr <= 20.5 && cat.getRandom().nextFloat() < 0.34F) {
			access.laowu$performEarthSlam(opponent, true);
			earthSlamCooldown = 110;
			actionCooldown = 28;
			return;
		}

		// Mid-range pounce leap
		if (actionCooldown <= 0 && cat.onGround() && distSqr >= 7.5 && distSqr <= 26.0 && cat.getRandom().nextFloat() < 0.32F) {
			access.laowu$startAction(LaowuActionState.POUNCE, LaowuActionState.POUNCE.defaultDurationTicks());
			Vec3 dir = opponent.position().subtract(cat.position());
			double h = Math.max(0.05, Math.hypot(dir.x, dir.z));
			cat.setDeltaMovement(dir.x / h * 0.65, 0.36, dir.z / h * 0.65);
			cat.needsSync = true;
			if (cat.level() instanceof ServerLevel serverLevel) {
				serverLevel.playSound(null, cat.blockPosition(), LaowuSounds.CAT_POUNCE, SoundSource.NEUTRAL,
					0.90F, 0.95F + cat.getRandom().nextFloat() * 0.14F);
			}
			actionCooldown = 18;
			return;
		}

		// Close-range rapid cat-slap exchange + mid-fight chew-gum / standoff breathers!
		double reachSqr = 5.2;
		if (distSqr <= reachSqr && actionCooldown <= 0) {
			LaowuActionState swipe = nextLeftSwipe ? LaowuActionState.SWIPE_LEFT : LaowuActionState.SWIPE_RIGHT;
			nextLeftSwipe = !nextLeftSwipe;
			access.laowu$startAction(swipe, swipe.defaultDurationTicks());
			applyNonLethalDuelStrike(opponent, laowu);

			if (comboRemaining <= 0) {
				comboRemaining = Math.max(0, Math.min(2, LaowuTemperament.swipeComboCount(laowu) - 1));
			} else {
				comboRemaining--;
			}

			if (comboRemaining > 0) {
				actionCooldown = 7;
			} else {
				// Backstep to create dramatic breathing room between rounds
				if (cat.onGround()) {
					Vec3 away = cat.position().subtract(opponent.position());
					double h = Math.max(0.05, Math.hypot(away.x, away.z));
					cat.setDeltaMovement(away.x / h * 0.36, 0.20, away.z / h * 0.36);
					cat.needsSync = true;
				}
				float roll = cat.getRandom().nextFloat();
				if (chewCooldown <= 0 && roll < 0.36F) {
					access.laowu$playChewGum(opponent);
					chewCooldown = 75;
					actionCooldown = 36;
				} else if (yowlCooldown <= 0 && roll < 0.56F) {
					// Brief mid-fight "老吴~" standoff breather before round 2!
					access.laowu$startAction(LaowuActionState.STANDOFF, 30);
					playStandoffYowl();
					yowlCooldown = 65;
					actionCooldown = 32;
				} else {
					actionCooldown = Math.max(16, LaowuTemperament.attackCooldownTicks(laowu) + 5);
				}
			}
		}
	}

	private void tickStandoffPhase(Cat opponent, int remaining) {
		Vec3 toOpp = opponent.position().subtract(cat.position());
		double dist = Math.max(0.1, Math.hypot(toOpp.x, toOpp.z));
		double nx = toOpp.x / dist;
		double nz = toOpp.z / dist;
		// Sideways vector for averted sidelong gaze ("互相不注视的注视") & subtle broadside circling
		double side = (cat.getId() & 1) == 0 ? 1.0 : -1.0;
		double px = -nz * side;
		double pz = nx * side;

		// Aim look control ~32 degrees off-axis from opponent so the cat visibly glares sideways!
		double lookX = cat.getX() + (nx * 0.80 + px * 0.60) * 4.0;
		double lookZ = cat.getZ() + (nz * 0.80 + pz * 0.60) * 4.0;
		cat.getLookControl().setLookAt(lookX, opponent.getEyeY(), lookZ, 22.0F, 22.0F);

		// Keep iconic 2.4 - 3.8 block standoff spacing with tense slow sidestepping
		if (--repathTicks <= 0) {
			repathTicks = 12;
			if (dist > 4.2) {
				cat.getNavigation().moveTo(opponent.getX() - nx * 2.6, opponent.getY(), opponent.getZ() - nz * 2.6, 0.72);
			} else if (dist < 1.9) {
				cat.getNavigation().moveTo(cat.getX() - nx * 1.4 + px * 0.8, cat.getY(), cat.getZ() - nz * 1.4 + pz * 0.8, 0.62);
			} else {
				// Tense slow sideways crab-circle step
				cat.getNavigation().moveTo(cat.getX() + px * 1.1, cat.getY(), cat.getZ() + pz * 1.1, 0.55);
			}
		}

		// Keep STANDOFF pose active unless temporarily chewing gum mid-standoff
		LaowuActionState cur = access.laowu$getActionState();
		if (cur != LaowuActionState.CHEW_GUM && (cur != LaowuActionState.STANDOFF || access.laowu$getActionTicks() < 8)) {
			access.laowu$startAction(LaowuActionState.STANDOFF, Math.max(16, remaining));
		}

		// Alternating long iconic "老吴~~~ / 内个内个" standoff yowls (3-5 lively exchanges during 7-9s standoff!)
		if (yowlCooldown <= 0) {
			playStandoffYowl();
			yowlCooldown = 34 + cat.getRandom().nextInt(14);
		} else if (chewCooldown <= 0 && remaining > 28 && remaining < 120 && cat.getRandom().nextFloat() < 0.35F) {
			access.laowu$playChewGum(opponent);
			chewCooldown = 60;
		}
	}

	private void playStandoffYowl() {
		if (cat.level() instanceof ServerLevel serverLevel) {
			serverLevel.playSound(null, cat.blockPosition(), LaowuSounds.CAT_DUEL_YOWL, SoundSource.NEUTRAL,
				0.96F, 0.94F + cat.getRandom().nextFloat() * 0.14F);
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
		AABB box = cat.getBoundingBox().inflate(7.5, 3.0, 7.5);
		List<Cat> rivals = serverLevel.getEntitiesOfClass(Cat.class, box, other -> {
			LaowuCatAccess otherAcc = (LaowuCatAccess) other;
			return other != cat && other.isAlive() && !other.isBaby() && !other.isOrderedToSit() && !other.isPassenger()
				&& !otherAcc.laowu$isCarried()
				&& !otherAcc.laowu$isDeparting()
				&& !otherAcc.laowu$isInDuel()
				&& !otherAcc.laowu$isBusyInLockedFight()
				&& !otherAcc.laowu$isRestingInNest()
				&& otherAcc.laowu$getRestDesireTicks() <= 0
				&& !isProtectedNighttimeHomecat(other, otherAcc)
				&& other.getTarget() == null
				&& otherAcc.laowu$getDuelCooldown() <= 0;
		});
		if (rivals.isEmpty()) {
			return false;
		}
		Cat rival = rivals.get(cat.getRandom().nextInt(rivals.size()));
		UUID myOwner = cat.getOwnerReference() != null ? cat.getOwnerReference().getUUID() : null;
		UUID oppOwner = rival.getOwnerReference() != null ? rival.getOwnerReference().getUUID() : null;
		boolean sameOwner = cat.isTame() && rival.isTame() && myOwner != null && Objects.equals(myOwner, oppOwner);
		double heightDelta = cat.getY() - rival.getY();
		LaowuCombatEvaluator.Assessment eval = evaluateAgainst(cat, rival, true);

		// Unified same-owner peace policy BEFORE any spontaneous retreat, hiss, or duel roll:
		// Same-owner housecats on level ground live peacefully without random hissing, fleeing, or brawling;
		// only extreme XM cats perched clearly above (>= 1.2 blocks) may rarely assert dominance!
		if (sameOwner && !LaowuTemperament.canSameOwnerCatsHissCasually(selfLaowu, heightDelta)) {
			return false;
		}

		if (eval.decision() == LaowuCombatEvaluator.TacticalDecision.RETREAT) {
			if (!sameOwner && access.laowu$getHissCooldown() <= 0) {
				access.laowu$performHiss(rival, false);
				access.laowu$triggerRetreat(rival, 45);
			}
			return false;
		}

		// Owner-aware spontaneous duel probability: same-owner cats rarely brawl; different-owner & wild strays brawl readily!
		int oppLaowu = ((LaowuCatAccess) rival).laowu$getLaowuValue();
		float chance = LaowuCombatEvaluator.spontaneousDuelChance(cat.isTame(), rival.isTame(), sameOwner, selfLaowu, oppLaowu);
		chance *= LaowuConfig.get().spontaneousDuelChanceMultiplier();
		if (LaowuConfig.get().enableBigNestBonuses()
			&& CatNestBlockEntity.isNearConnectedBigNest(cat.level(), cat.blockPosition(), 6)) {
			// Connected Large Cat Nest cozy calm aura significantly reduces spontaneous friction!
			chance *= 0.40F;
		}
		if (chance <= 0.0F) {
			return false;
		}

		if (!sameOwner && selfLaowu < 42 && eval.heightFactor() < 0.14F) {
			return false;
		}
		if (eval.advantageScore() < 0.02F) {
			if (!sameOwner && access.laowu$getHissCooldown() <= 0 && cat.getRandom().nextFloat() < 0.18F) {
				access.laowu$performHiss(rival, false);
			}
			return false;
		}
		if (cat.getRandom().nextFloat() > chance) {
			return false;
		}

		int rawStandoff = 140 + cat.getRandom().nextInt(45); // 7.0s - 9.25s iconic extended standoff!
		int standoff = Math.max(40, Math.round(rawStandoff * LaowuConfig.get().duelStandoffMultiplier()));
		access.laowu$startCatDuel(rival, false, standoff);
		((LaowuCatAccess) rival).laowu$startCatDuel(cat, false, standoff);
		return true;
	}

	private void applyEntryPhysics(Cat opponent, LaowuActionState entryStyle) {
		Vec3 toOpp = opponent.position().subtract(cat.position());
		double h = Math.max(0.05, Math.hypot(toOpp.x, toOpp.z));
		double nx = toOpp.x / h;
		double nz = toOpp.z / h;
		double side = cat.getRandom().nextBoolean() ? 1.0 : -1.0;
		double px = -nz * side;
		double pz = nx * side;

		switch (entryStyle) {
			case ENTRY_CRAB_HOP -> cat.setDeltaMovement(nx * 0.38 + px * 0.36, 0.36, nz * 0.38 + pz * 0.36);
			case ENTRY_SPRING_VAULT -> cat.setDeltaMovement(nx * 0.70, 0.46, nz * 0.70);
			case ENTRY_LOW_DASH -> cat.setDeltaMovement(nx * 0.84, 0.14, nz * 0.84);
			case ENTRY_REAR_STRUT -> cat.setDeltaMovement(nx * 0.28, 0.30, nz * 0.28);
			default -> cat.setDeltaMovement(nx * 0.50, 0.34, nz * 0.50);
		}
		cat.needsSync = true;
		if (cat.level() instanceof ServerLevel serverLevel) {
			serverLevel.playSound(null, cat.blockPosition(), LaowuSounds.CAT_HISS, SoundSource.NEUTRAL,
				0.95F, 0.92F + cat.getRandom().nextFloat() * 0.18F);
			serverLevel.sendParticles(ParticleTypes.CLOUD,
				cat.getX(), cat.getY() + 0.1, cat.getZ(), 5, 0.18, 0.05, 0.18, 0.04);
		}
	}

	private void applyNonLethalDuelStrike(Cat opponent, int laowu) {
		if (!(cat.level() instanceof ServerLevel serverLevel) || !access.laowu$isInDuel()) {
			return;
		}
		// Tuned multi-round duel slap damage (0.85..1.85, config-scaled) so duels play out over 4-7 lively exchanges!
		float raw = LaowuTemperament.scaleCombatDamage(0.85F + (laowu / 100.0F) * 1.00F);
		float safeDamage = LaowuCombatEvaluator.clampNonLethalDuelDamage(
			opponent.getHealth(), opponent.getMaxHealth(), opponent.isTame(), raw);
		if (safeDamage > 0.05F) {
			opponent.hurtServer(serverLevel, cat.damageSources().mobAttack(cat), safeDamage);
		}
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
		opponent.push(push.x / h * 0.28, 0.15, push.z / h * 0.28);
		serverLevel.sendParticles(ParticleTypes.CRIT,
			opponent.getX(), opponent.getY(0.55), opponent.getZ(), 4, 0.22, 0.20, 0.22, 0.04);

		// Check immediately if opponent reached the safe yield line or must retreat!
		LaowuCombatEvaluator.Assessment oppEval = evaluateAgainst(opponent, cat, true);
		if (oppEval.mustYieldDuel() || oppEval.decision() == LaowuCombatEvaluator.TacticalDecision.RETREAT) {
			concludeDuelWithRetreatAndChase(opponent, cat);
		}
	}

	/**
	 * Concludes a Cat Duel when {@code loser} yields/flees from {@code winner}:
	 * ends both duel states, launches {@code loser}'s tucked-tail retreat, AND launches
	 * {@code winner}'s active non-lethal pursuit ("乘胜追击") — longer & fiercer in player-thrown forced duels!
	 */
	public static void concludeDuelWithRetreatAndChase(Cat loser, Cat winner) {
		LaowuCatAccess loserAcc = (LaowuCatAccess) loser;
		LaowuCatAccess winnerAcc = (LaowuCatAccess) winner;
		boolean wasForced = loserAcc.laowu$isSingleThreadLocked() || winnerAcc.laowu$isSingleThreadLocked();
		int retreatTicks = wasForced ? 85 : 70;
		int chaseTicks = wasForced ? 85 : 55;

		loserAcc.laowu$recordDuelResult(false, LaowuCatNames.storedName(winner));
		winnerAcc.laowu$recordDuelResult(true, LaowuCatNames.storedName(loser));

		loserAcc.laowu$endCatDuel(false);
		loserAcc.laowu$triggerRetreat(winner, retreatTicks);
		winnerAcc.laowu$endCatDuel(true);
		winnerAcc.laowu$startDuelChase(loser, chaseTicks, wasForced);
	}

	/**
	 * Protects tamed housecats with a valid loaded bound Cat Nest during nighttime from spontaneous duels
	 * on BOTH initiator and opponent sides (whether resting, walking home, or waiting outside a closed route).
	 * Explicit player-thrown duels & Elder Whisper remain unaffected.
	 */
	public static boolean isProtectedNighttimeHomecat(Cat candidate, LaowuCatAccess acc) {
		if (!candidate.isTame() || !candidate.level().isDarkOutside()) {
			return false;
		}
		BlockPos nestPos = acc.laowu$getBoundNestPos();
		if (nestPos == null || !candidate.level().isLoaded(nestPos)) {
			return false;
		}
		return candidate.level().getBlockEntity(nestPos) instanceof CatNestBlockEntity nest
			&& nest.ownsCatOrKitten(candidate);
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
