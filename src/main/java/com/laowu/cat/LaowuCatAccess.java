package com.laowu.cat;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/**
 * Duck interface injected into vanilla {@link Cat}.
 */
public interface LaowuCatAccess {
	int laowu$getLaowuValue();

	void laowu$setLaowuValue(int value);

	void laowu$adjustLaowuValue(int delta);

	LaowuActionState laowu$getActionState();

	int laowu$getActionTicks();

	int laowu$getActionDuration();

	void laowu$startAction(LaowuActionState state, int durationTicks);

	boolean laowu$isWearingPack();

	void laowu$setWearingPack(boolean wearing);

	@Nullable
	BlockPos laowu$getBoundNestPos();

	void laowu$setBoundNestPos(@Nullable BlockPos pos);

	boolean laowu$isDeparting();

	void laowu$beginExpeditionDeparture(BlockPos nestPos);

	void laowu$resumeExpeditionDeparture(BlockPos nestPos, int remainingTicks);

	void laowu$cancelDeparture();

	void laowu$performHiss(@Nullable LivingEntity threat, boolean applyKnockback);

	/** Signature "老吴撼地掌": sudden bluff-charge burst -> rear up -> double-paw ground slam shockwave! */
	void laowu$performEarthSlam(@Nullable LivingEntity target, boolean catDuel);

	int laowu$getHissCooldown();

	void laowu$setHissCooldown(int ticks);

	// === v1.1.0: Cat-vs-Cat Duels, Elder Whisper Confused, Tactical Retreat, Chew-Gum & Nest Resting ===

	@Nullable
	UUID laowu$getDuelOpponentUuid();

	boolean laowu$isInDuel();

	int laowu$getDuelTicksRemaining();

	int laowu$getDuelCooldown();

	void laowu$startCatDuel(Cat opponent, boolean provokedByWhisper);

	void laowu$startCatDuel(Cat opponent, boolean provokedByWhisper, int standoffTicks);

	void laowu$endCatDuel(boolean won);

	void laowu$triggerConfused(@Nullable LivingEntity source, int durationTicks);

	@Nullable
	LivingEntity laowu$getConfusedFocus();

	void laowu$triggerRetreat(@Nullable LivingEntity threat, int durationTicks);

	@Nullable
	LivingEntity laowu$getRetreatThreat();

	int laowu$getRetreatTicks();

	// === v1.2.5: Post-duel & Forced-duel Triumphant Chase ("一方逃跑另一方追击") ===

	@Nullable
	UUID laowu$getChaseTargetUuid();

	int laowu$getChaseTicks();

	boolean laowu$isChasing();

	void laowu$startDuelChase(Cat fleeingTarget, int durationTicks, boolean forcedDuel);

	void laowu$cancelChase();

	void laowu$playChewGum(@Nullable LivingEntity focus);

	int laowu$getRestDesireTicks();

	void laowu$setRestDesireTicks(int ticks);

	boolean laowu$isRestingInNest();

	void laowu$setRestingInNest(boolean resting);

	// === v1.2.0: Extended Standoff, Grab/Throw Forced Single-Threaded Duel & Feral Grudge ===

	int laowu$getStandoffTicks();

	void laowu$setStandoffTicks(int ticks);

	boolean laowu$isSingleThreadLocked();

	void laowu$setSingleThreadLocked(boolean locked);

	boolean laowu$isBusyInLockedFight();

	@Nullable
	UUID laowu$getThrowerUuid();

	int laowu$getThrownDuelTicks();

	void laowu$launchForcedDuelThrow(Player thrower);

	void laowu$launchForcedDuelThrow(Player thrower, @Nullable UUID preferredTargetUuid, boolean explicitTarget);

	@Nullable
	UUID laowu$getGrudgePlayerUuid();

	void laowu$setGrudgePlayer(@Nullable UUID playerUuid, int ticks);

	int laowu$getCarrierId();

	void laowu$setCarrierId(int entityId);

	boolean laowu$isCarried();

	// === v1.3.0: Persistent Duel Records, Victory Flourish & Petting Soothe Cooldown ===

	int laowu$getDuelWins();

	int laowu$getDuelLosses();

	String laowu$getLastDuelRivalName();

	void laowu$recordDuelResult(boolean won, String rivalName);

	void laowu$triggerVictoryFlourish();

	int laowu$getSootheCooldown();

	void laowu$setSootheCooldown(int ticks);
}
