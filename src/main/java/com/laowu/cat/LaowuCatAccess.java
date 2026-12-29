package com.laowu.cat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Duck interface injected into vanilla {@link net.minecraft.world.entity.animal.feline.Cat}.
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
}
