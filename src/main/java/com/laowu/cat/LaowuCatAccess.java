package com.laowu.cat;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.feline.Cat;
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

	int laowu$getHissCooldown();

	void laowu$setHissCooldown(int ticks);

	// === v2.0: Cat-vs-Cat Duels, Elder Whisper Confused, Tactical Retreat, Chew-Gum & Nest Resting ===

	@Nullable
	UUID laowu$getDuelOpponentUuid();

	boolean laowu$isInDuel();

	int laowu$getDuelTicksRemaining();

	int laowu$getDuelCooldown();

	void laowu$startCatDuel(Cat opponent, boolean provokedByWhisper);

	void laowu$endCatDuel(boolean won);

	void laowu$triggerConfused(@Nullable LivingEntity source, int durationTicks);

	@Nullable
	LivingEntity laowu$getConfusedFocus();

	void laowu$triggerRetreat(@Nullable LivingEntity threat, int durationTicks);

	@Nullable
	LivingEntity laowu$getRetreatThreat();

	int laowu$getRetreatTicks();

	void laowu$playChewGum(@Nullable LivingEntity focus);

	int laowu$getRestDesireTicks();

	void laowu$setRestDesireTicks(int ticks);

	boolean laowu$isRestingInNest();

	void laowu$setRestingInNest(boolean resting);
}
