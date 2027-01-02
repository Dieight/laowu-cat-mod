package com.laowu.cat.ai;

import com.laowu.LaowuSounds;
import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.config.LaowuConfig;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Cat Duel Bystander AI ("吃瓜看戏 / 胆小绕道"):
 * When an active Cat Duel breaks out nearby, idle bystander cats react authentically without ever
 * interfering or hijacking either duelist:
 * - Curious cats (laowu >= 35 and healthy): pause at a safe spectator ring (3.8..6.8m), tilt their head,
 *   and watch the duel intently with occasional soft squeaks.
 * - Timid or injured cats (laowu < 35 or <= 50% HP): calmly back off to a safe distance (>= 7.5m).
 */
public final class LaowuBystanderGoal extends Goal {
	private final Cat cat;
	private final LaowuCatAccess access;

	@Nullable
	private Cat watchedDuelist;
	private int scanCooldown = 16;
	private int watchTicks;
	private int commentCooldown;
	private boolean timidMode;

	public LaowuBystanderGoal(Cat cat) {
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
		if (!LaowuConfig.get().enableBystanderReactions()) {
			return false;
		}
		if (cat.isOrderedToSit() || cat.isSleeping() || cat.isPassenger()
			|| access.laowu$isCarried() || access.laowu$isDeparting()
			|| access.laowu$isInDuel() || access.laowu$isChasing()
			|| access.laowu$getRetreatTicks() > 0 || access.laowu$isBusyInLockedFight()
			|| access.laowu$isRestingInNest() || cat.getTarget() != null) {
			return false;
		}
		if (--scanCooldown > 0) {
			return false;
		}
		scanCooldown = 12 + cat.getRandom().nextInt(10);

		AABB box = cat.getBoundingBox().inflate(12.0, 4.0, 12.0);
		List<Cat> duelists = cat.level().getEntitiesOfClass(Cat.class, box, other ->
			other != cat && other.isAlive() && ((LaowuCatAccess) other).laowu$isInDuel()
		);
		if (duelists.isEmpty()) {
			return false;
		}
		duelists.sort(Comparator.comparingDouble(cat::distanceToSqr));
		this.watchedDuelist = duelists.getFirst();
		int laowu = access.laowu$getLaowuValue();
		this.timidMode = laowu < 35 || cat.getHealth() <= cat.getMaxHealth() * 0.50F;
		return true;
	}

	@Override
	public boolean canContinueToUse() {
		if (!LaowuConfig.get().enableBystanderReactions() || watchTicks <= 0) {
			return false;
		}
		if (cat.isOrderedToSit() || cat.isSleeping() || cat.isPassenger()
			|| access.laowu$isCarried() || access.laowu$isDeparting()
			|| access.laowu$isInDuel() || access.laowu$isChasing()
			|| access.laowu$getRetreatTicks() > 0 || access.laowu$isBusyInLockedFight()
			|| cat.getTarget() != null) {
			return false;
		}
		return watchedDuelist != null && watchedDuelist.isAlive()
			&& ((LaowuCatAccess) watchedDuelist).laowu$isInDuel()
			&& cat.distanceToSqr(watchedDuelist) <= 225.0;
	}

	@Override
	public void start() {
		watchTicks = 100 + cat.getRandom().nextInt(60);
		commentCooldown = 25 + cat.getRandom().nextInt(30);
		if (!timidMode && watchedDuelist != null) {
			access.laowu$triggerConfused(watchedDuelist, 45);
		}
	}

	@Override
	public void stop() {
		watchedDuelist = null;
		cat.getNavigation().stop();
	}

	@Override
	public void tick() {
		if (watchedDuelist == null || !watchedDuelist.isAlive()) {
			watchTicks = 0;
			return;
		}
		watchTicks--;
		cat.getLookControl().setLookAt(watchedDuelist, 35.0F, 35.0F);
		double distSqr = cat.distanceToSqr(watchedDuelist);

		if (timidMode) {
			// Timid / injured bystander steps calmly away from the duel to >= 7.5 blocks
			if (distSqr < 56.25) {
				if (watchTicks % 8 == 0 || cat.getNavigation().isDone()) {
					Vec3 away = cat.position().subtract(watchedDuelist.position());
					double h = Math.max(0.05, Math.hypot(away.x, away.z));
					double tx = cat.getX() + (away.x / h) * 5.0;
					double tz = cat.getZ() + (away.z / h) * 5.0;
					cat.getNavigation().moveTo(tx, cat.getY(), tz, 1.22);
				}
			} else {
				cat.getNavigation().stop();
			}
			return;
		}

		// Curious spectator holds a respectful viewing ring (3.8..6.8 blocks) without ever colliding into duelists!
		if (distSqr < 14.44) { // closer than 3.8 blocks -> step back gently
			Vec3 away = cat.position().subtract(watchedDuelist.position());
			double h = Math.max(0.05, Math.hypot(away.x, away.z));
			cat.getNavigation().moveTo(cat.getX() + (away.x / h) * 2.5, cat.getY(), cat.getZ() + (away.z / h) * 2.5, 1.05);
		} else if (distSqr > 49.0) { // farther than 7.0 blocks -> stroll closer to watch
			if (watchTicks % 15 == 0) {
				cat.getNavigation().moveTo(watchedDuelist, 0.95);
			}
		} else {
			cat.getNavigation().stop();
			if (access.laowu$getActionState() == LaowuActionState.IDLE) {
				access.laowu$triggerConfused(watchedDuelist, 36);
			}
			if (--commentCooldown <= 0 && cat.level() instanceof ServerLevel serverLevel) {
				commentCooldown = 60 + cat.getRandom().nextInt(50);
				float pitch = (cat.isBaby() ? 1.28F : 1.02F) + cat.getRandom().nextFloat() * 0.14F;
				serverLevel.playSound(null, cat.blockPosition(),
					cat.getRandom().nextBoolean() ? LaowuSounds.CAT_CONFUSED : LaowuSounds.CAT_CUTE,
					SoundSource.NEUTRAL, 0.55F, pitch);
			}
		}
	}
}
