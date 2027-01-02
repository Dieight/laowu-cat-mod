package com.laowu.cat;

import com.laowu.LaowuAdvancements;
import com.laowu.LaowuBlocksAndItems;
import com.laowu.LaowuSounds;
import com.laowu.nest.CatNestBlockEntity;
import com.laowu.network.LaowuNetworking;
import java.util.List;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Handles grabbing cats (tamed or wild, adult or baby) via dedicated synced carrier state
 * (compatible with MC 26.4.1's non-serializable Player entity rules), feral high-XM bite-back retaliation,
 * placing carried cats/kittens gently into Cat Nests, gentle ground put-down, and tossing a cat
 * right in front of another cat or mob to force a single-threaded Cat Duel ("捉住基米并扔进场强制基米斗").
 */
public final class LaowuCarryHandler {
	private LaowuCarryHandler() {
	}

	/** Returns the Cat currently carried in {@code player}'s arms, or null if empty-armed. */
	public static @Nullable Cat getCarriedCat(Player player) {
		int pid = player.getId();
		List<Cat> cats = player.level().getEntitiesOfClass(
			Cat.class,
			player.getBoundingBox().inflate(4.0),
			c -> c.isAlive() && ((LaowuCatAccess) c).laowu$getCarrierId() == pid
		);
		return cats.isEmpty() ? null : cats.getFirst();
	}

	public static void registerCallbacks() {
		// Cross-dimension & disconnect instant detach guarantee: never strand a carried cat with NoGravity=true
		// even if the player changes dimension or disconnects right before the origin chunk unloads!
		ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, origin, destination) -> {
			detachCarriedCatInLevel(player, origin);
			detachCarriedCatInLevel(player, destination);
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			ServerPlayer player = handler.getPlayer();
			if (player != null && player.level() instanceof ServerLevel sl) {
				detachCarriedCatInLevel(player, sl);
			}
		});

		// While carrying a cat: right-click Cat Nest -> place & bind; sneak+click ground -> put down gently;
		// normal empty-hand right-click ground/block -> toss cat forward!
		UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
			if (hand != InteractionHand.MAIN_HAND) {
				return InteractionResult.PASS;
			}
			if (getCarriedCat(player) == null) {
				return InteractionResult.PASS;
			}
			BlockPos pos = hitResult.getBlockPos();
			if (world.getBlockState(pos).is(LaowuBlocksAndItems.CAT_NEST)) {
				if (!world.isClientSide() && player instanceof ServerPlayer sp
					&& world.getBlockEntity(pos) instanceof CatNestBlockEntity nest) {
					placeCarriedCatInNest(sp, nest);
				}
				return InteractionResult.SUCCESS;
			}
			if (!player.getItemInHand(hand).isEmpty()) {
				return InteractionResult.PASS;
			}
			if (player.isShiftKeyDown()) {
				if (!world.isClientSide() && player instanceof ServerPlayer sp) {
					putDownGently(sp, pos);
				}
				return InteractionResult.SUCCESS;
			}
			if (!world.isClientSide() && player instanceof ServerPlayer sp) {
				throwCarriedCat(sp, null);
			}
			return InteractionResult.SUCCESS;
		});

		// While carrying a cat: empty-hand right-click another cat or living mob -> toss carried cat directly at it!
		UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
			if (hand != InteractionHand.MAIN_HAND || !player.getItemInHand(hand).isEmpty()) {
				return InteractionResult.PASS;
			}
			Cat carried = getCarriedCat(player);
			if (carried == null || entity == carried) {
				return InteractionResult.PASS;
			}
			if (entity instanceof LivingEntity target && target.isAlive()) {
				if (!world.isClientSide() && player instanceof ServerPlayer sp) {
					throwCarriedCat(sp, target);
				}
				return InteractionResult.SUCCESS;
			}
			return InteractionResult.PASS;
		});
	}

	/** Attempts to scoop up {@code cat} (adult or baby, tamed or wild) into {@code player}'s arms. */
	public static boolean tryGrabCat(ServerPlayer player, Cat cat) {
		if (!cat.isAlive() || cat.isPassenger() || getCarriedCat(player) != null) {
			return false;
		}
		LaowuCatAccess access = (LaowuCatAccess) cat;
		if (access.laowu$isDeparting() || access.laowu$isCarried()) {
			return false;
		}
		// Interrupt sit/rest/duel cleanly when picked up — and immediately end the rival's duel too so any
		// delayed attack windup (e.g. EARTH_SLAM) against the rescued cat cancels on the exact same tick!
		java.util.UUID priorDuelOpponent = access.laowu$getDuelOpponentUuid();
		cat.setOrderedToSit(false);
		cat.setInSittingPose(false);
		access.laowu$setRestingInNest(false);
		access.laowu$endCatDuel(false);
		if (priorDuelOpponent != null && player.level() instanceof ServerLevel sl
			&& sl.getEntity(priorDuelOpponent) instanceof Cat rivalCat
			&& cat.getUUID().equals(((LaowuCatAccess) rivalCat).laowu$getDuelOpponentUuid())) {
			((LaowuCatAccess) rivalCat).laowu$endCatDuel(false);
		}
		cat.setTarget(null);
		cat.getNavigation().stop();

		access.laowu$setCarrierId(player.getId());
		float bodyYawRad = player.yBodyRot * ((float) Math.PI / 180.0F);
		double fwd = cat.isBaby() ? 0.46 : 0.52;
		double holdY = player.getY() + (cat.isBaby()
			? (player.isCrouching() ? 0.66 : 0.84)
			: (player.isCrouching() ? 0.54 : 0.72));
		cat.setPos(
			player.getX() - Math.sin(bodyYawRad) * fwd,
			holdY,
			player.getZ() + Math.cos(bodyYawRad) * fwd
		);
		cat.setDeltaMovement(Vec3.ZERO);
		cat.needsSync = true;
		access.laowu$startAction(LaowuActionState.CARRIED, LaowuActionState.CARRIED.defaultDurationTicks());
		LaowuAdvancements.grant(player, "grab_and_toss");

		Component catName = LaowuCatNames.displayComponent(cat);
		ServerLevel serverLevel = (ServerLevel) player.level();
		int laowu = access.laowu$getLaowuValue();
		float hpRatio = cat.getHealth() / Math.max(1.0F, cat.getMaxHealth());
		float biteChance = LaowuCombatEvaluator.feralGrabBiteChance(cat.isTame(), laowu, hpRatio);

		if (biteChance > 0.0F && cat.getRandom().nextFloat() < biteChance) {
			// Fierce high-XM healthy wild cat bites the hand that grabbed it!
			if (!player.getAbilities().instabuild) {
				player.hurtServer(serverLevel, cat.damageSources().mobAttack(cat), 2.0F);
			}
			access.laowu$setGrudgePlayer(player.getUUID(), 220);
			float pitch = (cat.isBaby() ? 1.30F : 0.96F) + cat.getRandom().nextFloat() * 0.14F;
			serverLevel.playSound(null, player.blockPosition(), LaowuSounds.CAT_HISS, SoundSource.NEUTRAL, 1.0F, pitch);
			serverLevel.sendParticles(ParticleTypes.ANGRY_VILLAGER,
				player.getX(), player.getEyeY() + 0.25, player.getZ(), 5, 0.25, 0.15, 0.25, 0.02);
			player.sendOverlayMessage(Component.translatable("laowu.carry.feral_bite", catName).withStyle(ChatFormatting.RED));
		} else {
			float pitch = (cat.isBaby() ? 1.28F : 1.0F) + cat.getRandom().nextFloat() * 0.12F;
			serverLevel.playSound(null, player.blockPosition(),
				(cat.isTame() && laowu < 65) ? LaowuSounds.CAT_CUTE : LaowuSounds.CAT_CONFUSED,
				SoundSource.NEUTRAL, 0.85F, pitch);
			player.sendOverlayMessage(Component.translatable("laowu.carry.picked", catName).withStyle(ChatFormatting.AQUA));
		}
		return true;
	}

	/** Gently places the carried cat/kitten onto {@code nest} and binds it (supports 4 separated kitten quadrants!). */
	public static boolean placeCarriedCatInNest(ServerPlayer player, CatNestBlockEntity nest) {
		Cat carried = getCarriedCat(player);
		if (carried == null) {
			return false;
		}
		if (!nest.canBindCat(carried)) {
			String key;
			if (carried.isBaby() && nest.getBoundCatUuid() != null) {
				key = "laowu.carry.nest_has_adult";
			} else if (!carried.isBaby() && !nest.getBoundKittenUuids().isEmpty()) {
				key = "laowu.carry.nest_has_kittens";
			} else {
				key = "laowu.carry.nest_busy";
			}
			player.sendOverlayMessage(Component.translatable(key).withStyle(ChatFormatting.YELLOW));
			return false;
		}
		LaowuCatAccess access = (LaowuCatAccess) carried;
		Component catName = LaowuCatNames.displayComponent(carried);
		ServerLevel serverLevel = (ServerLevel) player.level();

		if (nest.bindCat(carried)) {
			access.laowu$setCarrierId(-1);
			BlockPos pos = nest.getBlockPos();
			if (carried.isBaby()) {
				int slot = Math.max(0, nest.getKittenNestSlotIndex(carried.getUUID()));
				double[] off = CatNestBlockEntity.getKittenSlotOffset(slot);
				float yaw = CatNestBlockEntity.getKittenSlotYaw(slot);
				carried.setPos(pos.getX() + off[0], pos.getY() + 0.21, pos.getZ() + off[1]);
				carried.setYRot(yaw);
				carried.setYBodyRot(yaw);
				carried.setYHeadRot(yaw);
			} else {
				carried.setPos(pos.getX() + 0.5, pos.getY() + 0.25, pos.getZ() + 0.5);
			}
			carried.setDeltaMovement(Vec3.ZERO);
			carried.needsSync = true;
			access.laowu$startAction(LaowuActionState.IDLE, 1);
			access.laowu$setRestDesireTicks(480);
			access.laowu$setGrudgePlayer(null, 0);
			serverLevel.playSound(null, pos, LaowuSounds.CAT_CUTE, SoundSource.NEUTRAL,
				0.85F, carried.isBaby() ? 1.32F : 1.02F);
			serverLevel.sendParticles(ParticleTypes.HEART,
				pos.getX() + 0.5, pos.getY() + 0.65, pos.getZ() + 0.5, 4, 0.22, 0.15, 0.22, 0.02);
			if (carried.isBaby()) {
				player.sendOverlayMessage(Component.translatable("laowu.carry.placed_kitten",
					catName, nest.getBoundKittenUuids().size()).withStyle(ChatFormatting.GREEN));
			} else {
				player.sendOverlayMessage(Component.translatable("laowu.carry.placed_nest", catName).withStyle(ChatFormatting.GREEN));
			}
			return true;
		}
		player.sendOverlayMessage(Component.translatable("laowu.carry.nest_busy").withStyle(ChatFormatting.YELLOW));
		return false;
	}

	/** Gently sets the carried cat down on the ground without launching a forced duel throw. */
	public static boolean putDownGently(ServerPlayer player, BlockPos clickedBlock) {
		Cat carried = getCarriedCat(player);
		if (carried == null) {
			return false;
		}
		LaowuCatAccess access = (LaowuCatAccess) carried;
		access.laowu$setCarrierId(-1);
		carried.setPos(clickedBlock.getX() + 0.5, clickedBlock.getY() + 1.05, clickedBlock.getZ() + 0.5);
		carried.setDeltaMovement(Vec3.ZERO);
		carried.needsSync = true;
		access.laowu$startAction(LaowuActionState.IDLE, 1);

		Component catName = LaowuCatNames.displayComponent(carried);
		player.sendOverlayMessage(Component.translatable("laowu.carry.put_down", catName).withStyle(ChatFormatting.GRAY));
		return true;
	}

	/**
	 * Launches the carried cat forward (or directly toward {@code aimedTarget}) so it enters a forced
	 * single-threaded Cat Duel / brawl against the nearby cat/mob without turning back on the thrower!
	 */
	public static boolean throwCarriedCat(ServerPlayer player, @Nullable Entity aimedTarget) {
		Cat carried = getCarriedCat(player);
		if (carried == null) {
			return false;
		}
		ServerLevel serverLevel = (ServerLevel) player.level();
		LaowuCatAccess access = (LaowuCatAccess) carried;
		access.laowu$setCarrierId(-1);

		Vec3 look;
		boolean hasExplicitTarget = false;
		java.util.UUID preferredTargetUuid = null;
		if (aimedTarget != null && aimedTarget != player && aimedTarget != carried) {
			hasExplicitTarget = true;
			if (aimedTarget instanceof LivingEntity lv && lv.isAlive() && !lv.isSpectator()) {
				preferredTargetUuid = lv.getUUID();
				Vec3 diff = lv.position().add(0.0, lv.getBbHeight() * 0.4, 0.0).subtract(player.getEyePosition());
				look = diff.lengthSqr() > 0.01 ? diff.normalize() : player.getLookAngle();
			} else {
				look = player.getLookAngle();
			}
		} else {
			look = player.getLookAngle();
		}

		Vec3 launchOrigin = player.getEyePosition().add(look.scale(0.85));
		carried.setPos(launchOrigin.x, Math.max(player.getY() + 0.25, launchOrigin.y - 0.15), launchOrigin.z);
		carried.setDeltaMovement(look.x * 0.88, Math.max(0.24, look.y * 0.65 + 0.26), look.z * 0.88);
		carried.needsSync = true;
		carried.fallDistance = 0.0;

		access.laowu$launchForcedDuelThrow(player, preferredTargetUuid, hasExplicitTarget);
		LaowuNetworking.broadcastThrowSwing(player);

		float pitch = (carried.isBaby() ? 1.28F : 0.96F) + carried.getRandom().nextFloat() * 0.14F;
		serverLevel.playSound(null, player.blockPosition(), LaowuSounds.CAT_POUNCE, SoundSource.NEUTRAL, 0.95F, pitch);
		serverLevel.sendParticles(ParticleTypes.CLOUD,
			launchOrigin.x, launchOrigin.y, launchOrigin.z, 5, 0.15, 0.10, 0.15, 0.04);

		Component catName = LaowuCatNames.displayComponent(carried);
		player.sendOverlayMessage(Component.translatable("laowu.carry.thrown", catName).withStyle(ChatFormatting.GOLD));
		return true;
	}

	/**
	 * Immediately detaches any cat carried by {@code player} inside {@code searchLevel}, restoring
	 * temporary carry NoGravity and setting it cleanly down without losing or duplicating the cat.
	 */
	public static int detachCarriedCatInLevel(ServerPlayer player, ServerLevel searchLevel) {
		int pid = player.getId();
		int detached = 0;
		for (Entity e : searchLevel.getAllEntities()) {
			if (e instanceof Cat cat && cat.isAlive() && ((LaowuCatAccess) cat).laowu$getCarrierId() == pid) {
				LaowuCatAccess acc = (LaowuCatAccess) cat;
				acc.laowu$setCarrierId(-1);
				cat.setDeltaMovement(Vec3.ZERO);
				cat.fallDistance = 0.0;
				cat.needsSync = true;
				detached++;
			}
		}
		return detached;
	}
}
