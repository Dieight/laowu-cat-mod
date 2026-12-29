package com.laowu.cat.ai;

import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCatAccess;
import java.util.EnumSet;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.feline.Cat;

/**
 * Triggered when a lone cat hears 「古神的低语」 ("老吴~"):
 * pauses in place, tilts its head curiously with asymmetric ears, and scans for the voice.
 */
public final class LaowuConfusedGoal extends Goal {
	private final Cat cat;
	private final LaowuCatAccess access;

	public LaowuConfusedGoal(Cat cat) {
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
		return !access.laowu$isCarried()
			&& !access.laowu$isDeparting()
			&& access.laowu$getActionState() == LaowuActionState.CONFUSED
			&& access.laowu$getActionTicks() > 0;
	}

	@Override
	public boolean canContinueToUse() {
		return canUse();
	}

	@Override
	public void start() {
		cat.getNavigation().stop();
	}

	@Override
	public void tick() {
		cat.getNavigation().stop();
		LivingEntity focus = access.laowu$getConfusedFocus();
		if (focus != null && focus.isAlive()) {
			cat.getLookControl().setLookAt(focus, 28.0F, 28.0F);
		}
		int ticks = access.laowu$getActionTicks();
		if (ticks % 14 == 0 && cat.level() instanceof ServerLevel serverLevel) {
			serverLevel.sendParticles(ParticleTypes.ENCHANT,
				cat.getX(), cat.getEyeY() + 0.32, cat.getZ(),
				2, 0.14, 0.08, 0.14, 0.01);
		}
	}
}
