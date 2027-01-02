package com.laowu.mixin;

import com.laowu.LaowuAdvancements;
import com.laowu.LaowuBlocksAndItems;
import com.laowu.LaowuSounds;
import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCarryHandler;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.cat.LaowuCatNames;
import com.laowu.cat.LaowuCombatEvaluator;
import com.laowu.cat.LaowuTemperament;
import com.laowu.cat.ai.LaowuBystanderGoal;
import com.laowu.cat.ai.LaowuChaseGoal;
import com.laowu.cat.ai.LaowuCombatGoal;
import com.laowu.cat.ai.LaowuConfusedGoal;
import com.laowu.cat.ai.LaowuDepartGoal;
import com.laowu.cat.ai.LaowuDuelGoal;
import com.laowu.cat.ai.LaowuHissGoal;
import com.laowu.cat.ai.LaowuRestInNestGoal;
import com.laowu.cat.ai.LaowuRetreatGoal;
import com.laowu.cat.ai.LaowuTerritorialTargetGoal;
import com.laowu.expedition.FoodBonusRegistry;
import com.laowu.item.CatTeaserItem;
import com.laowu.item.CatnipTreatItem;
import com.laowu.nest.CatNestBlockEntity;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Cat.class)
public abstract class CatMixin extends TamableAnimal implements LaowuCatAccess {
	@Unique
	private static final EntityDataAccessor<Integer> LAOWU_VALUE = SynchedEntityData.defineId(Cat.class, EntityDataSerializers.INT);
	@Unique
	private static final EntityDataAccessor<Integer> LAOWU_ACTION = SynchedEntityData.defineId(Cat.class, EntityDataSerializers.INT);
	@Unique
	private static final EntityDataAccessor<Integer> LAOWU_ACTION_TICKS = SynchedEntityData.defineId(Cat.class, EntityDataSerializers.INT);
	@Unique
	private static final EntityDataAccessor<Integer> LAOWU_ACTION_DURATION = SynchedEntityData.defineId(Cat.class, EntityDataSerializers.INT);
	@Unique
	private static final EntityDataAccessor<Boolean> LAOWU_WEARING_PACK = SynchedEntityData.defineId(Cat.class, EntityDataSerializers.BOOLEAN);
	@Unique
	private static final EntityDataAccessor<Integer> LAOWU_CARRIER_ID = SynchedEntityData.defineId(Cat.class, EntityDataSerializers.INT);

	@Unique
	private boolean laowu$initialized;
	@Unique
	private boolean laowu$tameSoftened;
	@Unique
	private boolean laowu$wasUntamed;
	@Unique
	private int laowu$hissCooldown;
	@Unique
	@Nullable
	private BlockPos laowu$boundNestPos;
	@Unique
	private int laowu$pokeAnnoyance;
	@Unique
	private long laowu$lastPokeTick;

	// v1.1.0 + v1.2.0 runtime combat / standoff duel / whisper / rest / carry-throw state
	@Unique
	@Nullable
	private UUID laowu$duelOpponentUuid;
	@Unique
	private int laowu$duelTicksRemaining;
	@Unique
	private int laowu$duelCooldown;
	@Unique
	private int laowu$standoffTicks;
	@Unique
	@Nullable
	private LivingEntity laowu$confusedFocus;
	@Unique
	@Nullable
	private LivingEntity laowu$retreatThreat;
	@Unique
	private int laowu$retreatTicks;
	@Unique
	@Nullable
	private UUID laowu$chaseTargetUuid;
	@Unique
	private int laowu$chaseTicks;
	@Unique
	private boolean laowu$chaseForced;
	@Unique
	private int laowu$restDesireTicks;
	@Unique
	private boolean laowu$restingInNest;

	// v1.2.0 grab / feral bite-back / forced single-threaded throw state
	@Unique
	private int laowu$thrownDuelTicks;
	@Unique
	@Nullable
	private UUID laowu$throwerUuid;
	@Unique
	@Nullable
	private UUID laowu$preferredThrowTargetUuid;
	@Unique
	private boolean laowu$hasExplicitThrowTarget;
	@Unique
	private boolean laowu$singleThreadLocked;
	@Unique
	@Nullable
	private UUID laowu$grudgePlayerUuid;
	@Unique
	private int laowu$grudgeTicks;
	@Unique
	private int laowu$carryNipTicker;
	@Unique
	private boolean laowu$gravityDisabledByCarry;

	// v1.2.3 signature "老吴撼地掌" (bluff-charge -> hard brake -> double-paw ground slam shockwave)
	@Unique
	private int laowu$duelSessionId;
	@Unique
	private int laowu$earthSlamImpactTicks;
	@Unique
	private boolean laowu$earthSlamInDuel;
	@Unique
	private int laowu$earthSlamDuelSessionId;
	@Unique
	@Nullable
	private UUID laowu$earthSlamTargetUuid;

	// v1.3.0 persistent duel records & petting soothe cooldown
	@Unique
	private int laowu$duelWins;
	@Unique
	private int laowu$duelLosses;
	@Unique
	private String laowu$lastDuelRivalName = "";
	@Unique
	private int laowu$sootheCooldown;

	protected CatMixin(EntityType<? extends TamableAnimal> entityType, Level level) {
		super(entityType, level);
	}

	@Inject(method = "defineSynchedData", at = @At("TAIL"))
	private void laowu$defineSynchedData(SynchedEntityData.Builder builder, CallbackInfo ci) {
		builder.define(LAOWU_VALUE, 50);
		builder.define(LAOWU_ACTION, LaowuActionState.IDLE.id());
		builder.define(LAOWU_ACTION_TICKS, 0);
		builder.define(LAOWU_ACTION_DURATION, 0);
		builder.define(LAOWU_WEARING_PACK, false);
		builder.define(LAOWU_CARRIER_ID, -1);
	}

	@Inject(method = "registerGoals", at = @At("TAIL"))
	private void laowu$registerGoals(CallbackInfo ci) {
		Cat self = (Cat) (Object) this;
		// Environmental-only panic (fire/freezing/drowning) so duel slaps never break Cat Duels
		this.goalSelector.removeAllGoals(g -> g instanceof TamableAnimal.TamableAnimalPanicGoal);
		this.goalSelector.addGoal(1, this.new TamableAnimalPanicGoal(1.5, DamageTypeTags.PANIC_ENVIRONMENTAL_CAUSES));

		this.goalSelector.addGoal(1, new LaowuDepartGoal(self));
		this.goalSelector.addGoal(2, new LaowuRetreatGoal(self));
		this.goalSelector.addGoal(3, new LaowuConfusedGoal(self));
		this.goalSelector.addGoal(3, new LaowuDuelGoal(self));
		this.goalSelector.addGoal(3, new LaowuChaseGoal(self));
		this.goalSelector.addGoal(4, new LaowuCombatGoal(self));
		// Priority 4 (added after vanilla CatTemptGoal at 4, ahead of CatLieOnBedGoal at 5 and FollowOwnerGoal at 6):
		// Fish tempting still calls cats out, while nighttime bound-nest resting won't tug-of-war with bed/follow AI!
		this.goalSelector.addGoal(4, new LaowuRestInNestGoal(self));
		this.goalSelector.addGoal(6, new LaowuHissGoal(self));
		this.goalSelector.addGoal(6, new LaowuBystanderGoal(self));

		this.targetSelector.addGoal(1, new OwnerHurtByTargetGoal(self) {
			@Override
			public boolean canUse() {
				if (CatMixin.this.laowu$isInDuel() || CatMixin.this.laowu$isChasing()
					|| CatMixin.this.laowu$getRetreatTicks() > 0
					|| CatMixin.this.laowu$isDeparting() || CatMixin.this.laowu$singleThreadLocked) {
					return false;
				}
				LivingEntity owner = self.getOwner();
				if (owner != null && owner.getLastHurtByMob() instanceof Cat) {
					return false;
				}
				return super.canUse();
			}
		});
		this.targetSelector.addGoal(2, new OwnerHurtTargetGoal(self) {
			@Override
			public boolean canUse() {
				if (CatMixin.this.laowu$isInDuel() || CatMixin.this.laowu$isChasing()
					|| CatMixin.this.laowu$getRetreatTicks() > 0
					|| CatMixin.this.laowu$isDeparting() || CatMixin.this.laowu$singleThreadLocked) {
					return false;
				}
				LivingEntity owner = self.getOwner();
				if (owner != null && owner.getLastHurtMob() instanceof Cat) {
					return false;
				}
				return super.canUse();
			}
		});
		this.targetSelector.addGoal(3, new HurtByTargetGoal(self) {
			@Override
			public boolean canUse() {
				if (CatMixin.this.laowu$isInDuel() || CatMixin.this.laowu$isChasing()
					|| CatMixin.this.laowu$getRetreatTicks() > 0
					|| CatMixin.this.laowu$isDeparting() || CatMixin.this.laowu$singleThreadLocked
					|| CatMixin.this.laowu$getActionState() == LaowuActionState.CONFUSED) {
					return false;
				}
				LivingEntity attacker = self.getLastHurtByMob();
				if (attacker instanceof Cat) {
					return false;
				}
				if (attacker != null && attacker.getUUID().equals(CatMixin.this.laowu$throwerUuid)
					&& CatMixin.this.laowu$singleThreadLocked) {
					return false;
				}
				return super.canUse();
			}
		});
		this.targetSelector.addGoal(4, new LaowuTerritorialTargetGoal(self));
	}

	@Inject(method = "reassessTameGoals", at = @At("TAIL"))
	private void laowu$letFierceWildCatsStandGround(CallbackInfo ci) {
		// Fierce untamed stray "老吴" cats (laowu >= 50) stand their ground and hiss instead of fleeing players on sight!
		if (!this.isTame() && this.laowu$getLaowuValue() >= 50) {
			this.goalSelector.removeAllGoals(g -> g instanceof AvoidEntityGoal<?>);
		}
	}

	@Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
	private void laowu$addAdditionalSaveData(ValueOutput output, CallbackInfo ci) {
		output.putInt("LaowuValue", this.laowu$getLaowuValue());
		output.putBoolean("LaowuInit", this.laowu$initialized);
		output.putBoolean("LaowuTameSoftened", this.laowu$tameSoftened);
		output.putBoolean("LaowuWearingPack", this.laowu$isWearingPack());
		boolean departing = this.laowu$isDeparting();
		output.putBoolean("LaowuDeparting", departing);
		output.putInt("LaowuDepartTicks", departing ? this.laowu$getActionTicks() : 0);
		output.putInt("LaowuRestDesire", this.laowu$restDesireTicks);
		output.putBoolean("LaowuGravityByCarry", this.laowu$gravityDisabledByCarry);
		output.putInt("LaowuDuelWins", this.laowu$duelWins);
		output.putInt("LaowuDuelLosses", this.laowu$duelLosses);
		output.putString("LaowuLastRival", this.laowu$lastDuelRivalName == null ? "" : this.laowu$lastDuelRivalName);
		if (this.laowu$boundNestPos != null) {
			output.putBoolean("LaowuHasNest", true);
			output.putInt("LaowuNestX", this.laowu$boundNestPos.getX());
			output.putInt("LaowuNestY", this.laowu$boundNestPos.getY());
			output.putInt("LaowuNestZ", this.laowu$boundNestPos.getZ());
		} else {
			output.putBoolean("LaowuHasNest", false);
		}
	}

	@Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
	private void laowu$readAdditionalSaveData(ValueInput input, CallbackInfo ci) {
		this.laowu$initialized = input.getBooleanOr("LaowuInit", false);
		this.laowu$tameSoftened = input.getBooleanOr("LaowuTameSoftened", this.isTame());
		this.laowu$wasUntamed = !this.isTame();
		if (this.laowu$initialized) {
			this.laowu$setLaowuValue(input.getIntOr("LaowuValue", 50));
		}
		boolean wearing = input.getBooleanOr("LaowuWearingPack", false);
		boolean departing = input.getBooleanOr("LaowuDeparting", false);
		int departTicks = input.getIntOr("LaowuDepartTicks", 0);
		this.laowu$restDesireTicks = Math.max(0, input.getIntOr("LaowuRestDesire", 0));
		this.laowu$gravityDisabledByCarry = input.getBooleanOr("LaowuGravityByCarry", false);
		this.laowu$duelWins = Math.max(0, input.getIntOr("LaowuDuelWins", 0));
		this.laowu$duelLosses = Math.max(0, input.getIntOr("LaowuDuelLosses", 0));
		this.laowu$lastDuelRivalName = input.getStringOr("LaowuLastRival", "");
		// Transient carry never persists across save/reload/chunk-unload: restore gravity ONLY if this mod disabled it!
		if (this.laowu$gravityDisabledByCarry) {
			this.setNoGravity(false);
			this.laowu$gravityDisabledByCarry = false;
			this.fallDistance = 0.0;
			this.setDeltaMovement(Vec3.ZERO);
			if (this.laowu$getActionState() == LaowuActionState.CARRIED) {
				this.entityData.set(LAOWU_ACTION, LaowuActionState.IDLE.id());
				this.entityData.set(LAOWU_ACTION_TICKS, 0);
			}
		}
		if (input.getBooleanOr("LaowuHasNest", false)) {
			this.laowu$boundNestPos = new BlockPos(
				input.getIntOr("LaowuNestX", 0),
				input.getIntOr("LaowuNestY", 0),
				input.getIntOr("LaowuNestZ", 0)
			);
		} else {
			this.laowu$boundNestPos = null;
		}
		if (departing && this.laowu$boundNestPos != null) {
			int restoredTicks = Math.max(4, Math.min(LaowuActionState.DEPARTING.defaultDurationTicks(),
				departTicks > 0 ? departTicks : 16));
			this.laowu$setWearingPack(true);
			this.entityData.set(LAOWU_ACTION, LaowuActionState.DEPARTING.id());
			this.entityData.set(LAOWU_ACTION_DURATION, LaowuActionState.DEPARTING.defaultDurationTicks());
			this.entityData.set(LAOWU_ACTION_TICKS, restoredTicks);
		} else {
			this.laowu$setWearingPack(wearing && departing);
		}
	}

	@Inject(method = "hiss", at = @At("HEAD"), cancellable = true)
	private void laowu$replaceVanillaHiss(CallbackInfo ci) {
		if (!this.level().isClientSide()) {
			this.laowu$performHiss(null, false);
			ci.cancel();
		}
	}

	@Inject(method = "tick", at = @At("TAIL"))
	private void laowu$tick(CallbackInfo ci) {
		if (!this.level().isClientSide()) {
			Cat self = (Cat) (Object) this;
			if (!this.laowu$initialized) {
				String variantPath = self.getVariant().unwrapKey()
					.map(key -> key.identifier().getPath())
					.orElse("");
				// Untamed wild cats start naturally fiercer ("野猫更老吴")!
				int initVal = this.isTame()
					? LaowuTemperament.initialValue(this.getUUID(), variantPath)
					: LaowuTemperament.initialWildValue(this.getUUID(), variantPath);
				this.laowu$setLaowuValue(initVal);
				this.laowu$wasUntamed = !this.isTame();
				this.laowu$tameSoftened = this.isTame();
				this.laowu$initialized = true;
				if (!this.isTame() && initVal >= 50) {
					this.goalSelector.removeAllGoals(g -> g instanceof AvoidEntityGoal<?>);
				}
			}

			// Detect real wild -> tamed transition: taming softens hidden Laowu value so housecats become gentler!
			if (this.laowu$wasUntamed && this.isTame() && !this.laowu$tameSoftened) {
				this.laowu$tameSoftened = true;
				this.laowu$wasUntamed = false;
				this.laowu$setLaowuValue(LaowuTemperament.afterTaming(this.laowu$getLaowuValue()));
				this.laowu$grudgePlayerUuid = null;
				this.laowu$grudgeTicks = 0;
				if (this.level() instanceof ServerLevel serverLevel) {
					float pitch = this.isBaby() ? 1.30F : 1.05F;
					serverLevel.playSound(null, this.blockPosition(), LaowuSounds.CAT_CUTE, SoundSource.NEUTRAL, 0.90F, pitch);
					serverLevel.sendParticles(ParticleTypes.HEART,
						this.getX(), this.getEyeY() + 0.3, this.getZ(), 5, 0.25, 0.15, 0.25, 0.02);
					if (this.getOwner() instanceof ServerPlayer ownerSp) {
						Component nm = LaowuCatNames.displayComponent(self);
						ownerSp.sendOverlayMessage(Component.translatable("laowu.tame.softened", nm).withStyle(ChatFormatting.GREEN));
					}
				}
			} else if (!this.isTame()) {
				this.laowu$wasUntamed = true;
			}

			laowu$syncCombatAttributes();

			if (this.laowu$hissCooldown > 0) this.laowu$hissCooldown--;
			if (this.laowu$duelCooldown > 0) this.laowu$duelCooldown--;
			if (this.laowu$sootheCooldown > 0) this.laowu$sootheCooldown--;
			if (this.laowu$restDesireTicks > 0) this.laowu$restDesireTicks--;
			if (this.laowu$grudgeTicks > 0) {
				this.laowu$grudgeTicks--;
				if (this.laowu$grudgeTicks == 0) {
					this.laowu$grudgePlayerUuid = null;
				}
			}
			if (this.laowu$retreatTicks > 0) {
				this.laowu$retreatTicks--;
				if (this.laowu$retreatTicks == 0) {
					this.laowu$retreatThreat = null;
				}
			}
			if (this.laowu$chaseTicks > 0) {
				if (this.isOrderedToSit() || this.laowu$isCarried() || this.laowu$isDeparting() || this.laowu$isInDuel()) {
					this.laowu$cancelChase();
				} else {
					this.laowu$chaseTicks--;
					if (this.laowu$chaseForced) {
						this.laowu$grudgePlayerUuid = null;
						this.laowu$grudgeTicks = 0;
					}
					if (this.laowu$chaseTicks == 0) {
						this.laowu$cancelChase();
					}
				}
			}
			if (this.laowu$duelTicksRemaining > 0) {
				this.laowu$duelTicksRemaining--;
				if (this.laowu$duelTicksRemaining == 0) {
					this.laowu$endCatDuel(false);
				}
			}

			// Delayed "老吴撼地掌" brake & double-paw earth slam impact execution (strictly bound to live duel & eligible target!)
			if (this.laowu$earthSlamImpactTicks > 0 && this.level() instanceof ServerLevel serverLevel) {
				if (this.laowu$isCarried() || this.isOrderedToSit() || this.laowu$isDeparting()
					|| this.laowu$getRetreatTicks() > 0
					|| this.laowu$getActionState() != LaowuActionState.EARTH_SLAM
					|| (this.laowu$earthSlamInDuel && !laowu$isDuelEarthSlamStillValid(serverLevel, self))) {
					laowu$cancelPendingEarthSlam();
				} else {
					this.laowu$earthSlamImpactTicks--;
					if (this.laowu$earthSlamImpactTicks == 6) {
						// Abrupt bluff-charge brake right in front of the opponent before rearing high to slam!
						Vec3 cur = this.getDeltaMovement();
						this.setDeltaMovement(cur.x * 0.12, Math.min(cur.y, 0.04), cur.z * 0.12);
						this.needsSync = true;
					} else if (this.laowu$earthSlamImpactTicks == 0) {
						laowu$executeEarthSlamImpact(serverLevel, self);
					}
				}
			}

			// Carried-by-player tick supervision + smooth chest positioning + occasional wild high-XM nip while held!
			int carrierId = this.laowu$getCarrierId();
			if (carrierId >= 0) {
				Entity carrierEntity = this.level().getEntity(carrierId);
				if (!(carrierEntity instanceof Player carrier) || !carrier.isAlive() || carrier.isSpectator()
					|| carrier.level() != this.level() || this.distanceToSqr(carrier) > 36.0) {
					this.laowu$setCarrierId(-1);
					this.laowu$carryNipTicker = 0;
				} else {
					laowu$snapToCarrierChest(carrier);
					if (this.laowu$getActionState() != LaowuActionState.CARRIED || this.laowu$getActionTicks() < 10) {
						this.laowu$startAction(LaowuActionState.CARRIED, LaowuActionState.CARRIED.defaultDurationTicks());
					}
					if (!this.isTame() && this.laowu$getLaowuValue() >= 68
						&& this.getHealth() >= this.getMaxHealth() * 0.50F && ++this.laowu$carryNipTicker >= 55) {
						this.laowu$carryNipTicker = 0;
						if (this.getRandom().nextFloat() < 0.35F && this.level() instanceof ServerLevel serverLevel
							&& carrier instanceof ServerPlayer sp) {
							if (!sp.getAbilities().instabuild) {
								sp.hurtServer(serverLevel, this.damageSources().mobAttack(self), 1.5F);
							}
							this.laowu$setGrudgePlayer(sp.getUUID(), 200);
							serverLevel.playSound(null, sp.blockPosition(), LaowuSounds.CAT_HISS, SoundSource.NEUTRAL,
								0.95F, this.isBaby() ? 1.32F : 1.0F);
							serverLevel.sendParticles(ParticleTypes.ANGRY_VILLAGER,
								sp.getX(), sp.getEyeY() + 0.25, sp.getZ(), 3, 0.2, 0.15, 0.2, 0.02);
						}
					}
				}
			} else {
				this.laowu$carryNipTicker = 0;
				if (this.laowu$gravityDisabledByCarry) {
					this.setNoGravity(false);
					this.laowu$gravityDisabledByCarry = false;
				}
				if (this.laowu$getActionState() == LaowuActionState.CARRIED) {
					this.entityData.set(LAOWU_ACTION, LaowuActionState.IDLE.id());
					this.entityData.set(LAOWU_ACTION_TICKS, 0);
				}
			}

			// Forced-throw single-threaded matchmaking ("扔到其他动物面前强制进入基米斗，单线程不回头咬扔它的人")!
			if (this.laowu$thrownDuelTicks > 0 && this.level() instanceof ServerLevel serverLevel) {
				if (this.laowu$isCarried() || this.isOrderedToSit() || this.laowu$isRestingInNest()) {
					this.laowu$thrownDuelTicks = 0;
					this.laowu$hasExplicitThrowTarget = false;
					this.laowu$preferredThrowTargetUuid = null;
				} else {
					this.laowu$thrownDuelTicks--;
					if (laowu$tryMatchThrownOpponent(serverLevel, self)) {
						this.laowu$thrownDuelTicks = 0;
						this.laowu$hasExplicitThrowTarget = false;
						this.laowu$preferredThrowTargetUuid = null;
					} else if (this.laowu$thrownDuelTicks == 0) {
						this.laowu$hasExplicitThrowTarget = false;
						this.laowu$preferredThrowTargetUuid = null;
					}
				}
			}

			// Single-threaded lock guard: while locked onto a forced duel/combat target, NEVER attack/bite thrower!
			if (this.laowu$singleThreadLocked) {
				boolean activeFight = this.laowu$isInDuel()
					|| (this.getTarget() != null && this.getTarget().isAlive()
						&& !this.getTarget().getUUID().equals(this.laowu$throwerUuid));
				if (!activeFight) {
					this.laowu$singleThreadLocked = false;
				} else {
					this.laowu$grudgePlayerUuid = null;
					this.laowu$grudgeTicks = 0;
					if (this.getTarget() != null && this.getTarget().getUUID().equals(this.laowu$throwerUuid)) {
						this.setTarget(null);
					}
					if (this.getLastHurtByMob() != null && this.getLastHurtByMob().getUUID().equals(this.laowu$throwerUuid)) {
						this.setLastHurtByMob(null);
					}
				}
			} else if (!this.laowu$isCarried() && this.laowu$thrownDuelTicks <= 0 && this.laowu$grudgeTicks > 0
				&& this.laowu$grudgePlayerUuid != null && !this.laowu$isInDuel()
				&& this.level() instanceof ServerLevel serverLevel) {
				// Feral cat that bit grabber & was NOT thrown at a rival hisses/swipes once if player stays right next to it
				if (serverLevel.getPlayerByUUID(this.laowu$grudgePlayerUuid) instanceof ServerPlayer sp
					&& sp.isAlive() && !sp.isSpectator() && this.distanceToSqr(sp) <= 6.25 && this.laowu$hissCooldown <= 0) {
					this.laowu$performHiss(sp, false);
					if (!sp.getAbilities().instabuild) {
						sp.hurtServer(serverLevel, this.damageSources().mobAttack(self), 1.5F);
					}
					this.laowu$grudgePlayerUuid = null;
					this.laowu$grudgeTicks = 0;
				}
			}

			// Hard target isolation: cats NEVER hold another Cat as a lethal Mob.target,
			// and never retain normal targets during duels or post-duel retreat.
			if (this.getTarget() instanceof Cat) {
				this.setTarget(null);
			}
			if (this.getLastHurtByMob() instanceof Cat) {
				this.setLastHurtByMob(null);
			}
			if ((this.laowu$isInDuel() || this.laowu$isChasing() || this.laowu$getRetreatTicks() > 0) && this.getTarget() != null) {
				this.setTarget(null);
			}

			// Consistency guards: validate departing/backpack & bidirectional Cat/Kitten <-> Nest binding
			if (this.level() instanceof ServerLevel serverLevel) {
				if (this.laowu$isDeparting()) {
					if (this.laowu$boundNestPos == null) {
						this.laowu$cancelDeparture();
					} else if (serverLevel.isLoaded(this.laowu$boundNestPos)) {
						if (!(serverLevel.getBlockEntity(this.laowu$boundNestPos) instanceof CatNestBlockEntity nest)
							|| !nest.isAwaitingCat(this.getUUID())) {
							this.laowu$cancelDeparture();
						}
					}
				} else {
					if (this.laowu$isWearingPack()) {
						this.laowu$setWearingPack(false);
					}
					if (this.laowu$boundNestPos != null && serverLevel.isLoaded(this.laowu$boundNestPos)) {
						if (!(serverLevel.getBlockEntity(this.laowu$boundNestPos) instanceof CatNestBlockEntity nest)
							|| !nest.ownsCatOrKitten(self)) {
							this.laowu$boundNestPos = null;
							this.laowu$restingInNest = false;
						}
					}
				}
			}

			int ticks = this.entityData.get(LAOWU_ACTION_TICKS);
			if (ticks > 0) {
				ticks--;
				this.entityData.set(LAOWU_ACTION_TICKS, ticks);
				if (ticks == 0 && this.laowu$getActionState() != LaowuActionState.DEPARTING) {
					this.entityData.set(LAOWU_ACTION, LaowuActionState.IDLE.id());
					this.entityData.set(LAOWU_ACTION_DURATION, 0);
					this.laowu$confusedFocus = null;
				}
			}

			// Expressive particles during hiss, standoff & chew-gum actions
			LaowuActionState act = this.laowu$getActionState();
			if (act == LaowuActionState.HISS && this.level() instanceof ServerLevel serverLevel) {
				int dur = Math.max(1, this.laowu$getActionDuration());
				int elapsed = dur - ticks;
				if (elapsed >= 2 && elapsed <= 18 && elapsed % 3 == 0) {
					Vec3 look = this.getLookAngle();
					double px = this.getX() + look.x * 0.40;
					double py = this.getEyeY() - 0.06;
					double pz = this.getZ() + look.z * 0.40;
					serverLevel.sendParticles(ParticleTypes.CLOUD, px, py, pz, 1, 0.05, 0.03, 0.05, 0.02);
					if (this.laowu$getLaowuValue() >= 65 && elapsed % 6 == 0) {
						serverLevel.sendParticles(ParticleTypes.ANGRY_VILLAGER, this.getX(), this.getEyeY() + 0.25, this.getZ(),
							1, 0.14, 0.08, 0.14, 0.0);
					}
				}
			} else if ((act == LaowuActionState.CHEW_GUM || act == LaowuActionState.STANDOFF)
				&& this.level() instanceof ServerLevel serverLevel && ticks % 14 == 0) {
				serverLevel.sendParticles(ParticleTypes.ANGRY_VILLAGER, this.getX(), this.getEyeY() + 0.26, this.getZ(),
					1, 0.12, 0.06, 0.12, 0.0);
			}
		} else {
			// Client-side smooth carry follow so held cats stay rock-steady in front of the player's chest
			int carrierId = this.laowu$getCarrierId();
			if (carrierId >= 0 && this.level().getEntity(carrierId) instanceof Player carrier && carrier.isAlive()) {
				laowu$snapToCarrierChest(carrier);
			}
		}
	}

	@Unique
	private void laowu$snapToCarrierChest(Player carrier) {
		float bodyYawRad = carrier.yBodyRot * ((float) Math.PI / 180.0F);
		double fwd = this.isBaby() ? 0.46 : 0.52;
		double fwdX = -Math.sin(bodyYawRad) * fwd;
		double fwdZ = Math.cos(bodyYawRad) * fwd;
		double holdY = carrier.getY() + (this.isBaby()
			? (carrier.isCrouching() ? 0.66 : 0.84)
			: (carrier.isCrouching() ? 0.54 : 0.72));
		this.setPos(carrier.getX() + fwdX, holdY, carrier.getZ() + fwdZ);
		this.setDeltaMovement(Vec3.ZERO);
		this.fallDistance = 0.0;
		this.setYRot(carrier.yBodyRot);
		this.setYBodyRot(carrier.yBodyRot);
		this.setYHeadRot(carrier.yHeadRot);
	}

	@Override
	public void setTarget(@Nullable LivingEntity target) {
		if (target instanceof Cat) {
			super.setTarget(null);
			return;
		}
		// Engine-level single-thread lock guard: while locked in a cat duel or non-cat combat,
		// prevent any external goal (NonTameRandomTargetGoal, territorial scans, third-party aggro)
		// from hijacking the target until the locked fight ends or target is explicitly cleared to null.
		if (target != null && this.laowu$isBusyInLockedFight()) {
			if (this.laowu$isInDuel()) {
				super.setTarget(null);
				return;
			}
			LivingEntity current = this.getTarget();
			if (current != null && current != target && current.isAlive() && !current.isSpectator()) {
				return;
			}
		}
		super.setTarget(target);
	}

	@Override
	public boolean isPickable() {
		if (this.laowu$isCarried()) {
			return false;
		}
		return super.isPickable();
	}

	@Override
	public boolean isPushable() {
		if (this.laowu$isCarried() || this.laowu$isRestingInNest()) {
			return false;
		}
		return super.isPushable();
	}

	@Unique
	private boolean laowu$tryMatchThrownOpponent(ServerLevel serverLevel, Cat self) {
		if (self.isBaby()) {
			this.laowu$hasExplicitThrowTarget = false;
			this.laowu$preferredThrowTargetUuid = null;
			return true;
		}

		// Case 1: Player explicitly clicked a target entity when tossing -> strictly honor that chosen target!
		// NEVER hijack a closer bystander decoy; abort cleanly if the explicit target is unavailable.
		if (this.laowu$hasExplicitThrowTarget) {
			Entity pref = this.laowu$preferredThrowTargetUuid != null ? serverLevel.getEntity(this.laowu$preferredThrowTargetUuid) : null;
			if (pref instanceof Cat rival) {
				LaowuCatAccess rivalAcc = (LaowuCatAccess) rival;
				boolean eligible = rival != self && rival.isAlive() && !rival.isBaby()
					&& !rival.isPassenger() && !rivalAcc.laowu$isCarried()
					&& !rivalAcc.laowu$isDeparting() && !rivalAcc.laowu$isInDuel()
					&& !rivalAcc.laowu$isBusyInLockedFight();
				if (!eligible || self.distanceToSqr(rival) > 196.0) {
					laowu$notifyUnavailableThrowTarget(serverLevel, self);
					return true;
				}
				// Engage exclusively once near the clicked target (<= 8.5 blocks) or landed
				if (self.distanceToSqr(rival) <= 72.25 || self.onGround() || this.laowu$thrownDuelTicks <= 65) {
					laowu$lockForcedCatDuel(serverLevel, self, rival);
					return true;
				}
				return false;
			}
			if (pref instanceof Mob target && !(pref instanceof Cat)) {
				boolean eligible = target != self && target.isAlive() && !(target instanceof Creeper)
					&& !target.isSpectator() && !target.getUUID().equals(this.laowu$throwerUuid);
				if (!eligible || self.distanceToSqr(target) > 196.0) {
					laowu$notifyUnavailableThrowTarget(serverLevel, self);
					return true;
				}
				if (self.distanceToSqr(target) <= 72.25 || self.onGround() || this.laowu$thrownDuelTicks <= 65) {
					laowu$lockForcedMobCombat(serverLevel, self, target);
					return true;
				}
				return false;
			}
			// Explicit target is dead/despawned/player/non-combat -> abort cleanly without hijacking bystanders
			laowu$notifyUnavailableThrowTarget(serverLevel, self);
			return true;
		}

		// Case 2: Pure open-air / ground throw -> wait briefly for forward flight / landing so it matches near landing spot!
		if (!self.onGround() && this.laowu$thrownDuelTicks > 68) {
			return false;
		}

		AABB search = this.getBoundingBox().inflate(4.5, 3.0, 4.5);
		// Priority 1: Nearest FREE adult Cat (never steal a cat already in a duel or single-threaded fight!)
		List<Cat> rivalCats = serverLevel.getEntitiesOfClass(Cat.class, search, other ->
			other != self && other.isAlive() && !other.isBaby() && !other.isPassenger()
				&& !((LaowuCatAccess) other).laowu$isCarried()
				&& !((LaowuCatAccess) other).laowu$isDeparting()
				&& !((LaowuCatAccess) other).laowu$isInDuel()
				&& !((LaowuCatAccess) other).laowu$isBusyInLockedFight()
		);
		if (!rivalCats.isEmpty()) {
			rivalCats.sort(Comparator.comparingDouble(self::distanceToSqr));
			laowu$lockForcedCatDuel(serverLevel, self, rivalCats.getFirst());
			return true;
		}

		// Priority 2: Nearest non-creeper living Mob (excluding thrower & players)
		List<Mob> rivalMobs = serverLevel.getEntitiesOfClass(Mob.class, search, mob ->
			mob != self && mob.isAlive() && !(mob instanceof Cat) && !(mob instanceof Creeper)
				&& !mob.isSpectator() && !mob.getUUID().equals(this.laowu$throwerUuid)
		);
		if (!rivalMobs.isEmpty()) {
			rivalMobs.sort(Comparator.comparingDouble(self::distanceToSqr));
			laowu$lockForcedMobCombat(serverLevel, self, rivalMobs.getFirst());
			return true;
		}
		return false;
	}

	@Unique
	private void laowu$lockForcedCatDuel(ServerLevel serverLevel, Cat self, Cat rival) {
		rival.setOrderedToSit(false);
		rival.setInSittingPose(false);
		this.laowu$singleThreadLocked = true;
		this.laowu$grudgePlayerUuid = null;
		this.laowu$grudgeTicks = 0;
		this.setTarget(null);
		this.setLastHurtByMob(null);
		int rawThrownStandoff = 135 + this.getRandom().nextInt(35); // 6.75s - 8.5s iconic standoff before leaping in!
		int thrownStandoff = Math.max(40, Math.round(rawThrownStandoff * com.laowu.config.LaowuConfig.get().duelStandoffMultiplier()));
		this.laowu$startCatDuel(rival, true, thrownStandoff);
		((LaowuCatAccess) rival).laowu$startCatDuel(self, true, thrownStandoff);
		((LaowuCatAccess) rival).laowu$setSingleThreadLocked(true);

		if (this.laowu$throwerUuid != null && serverLevel.getPlayerByUUID(this.laowu$throwerUuid) instanceof ServerPlayer sp) {
			LaowuAdvancements.grant(sp, "cat_duel");
			Component selfNm = LaowuCatNames.displayComponent(self);
			Component oppNm = LaowuCatNames.displayComponent(rival);
			sp.sendOverlayMessage(Component.translatable("laowu.carry.forced_duel", selfNm, oppNm).withStyle(ChatFormatting.GOLD));
		}
	}

	@Unique
	private void laowu$lockForcedMobCombat(ServerLevel serverLevel, Cat self, Mob target) {
		this.laowu$singleThreadLocked = false;
		super.setTarget(null);
		this.laowu$singleThreadLocked = true;
		this.laowu$grudgePlayerUuid = null;
		this.laowu$grudgeTicks = 0;
		this.laowu$retreatTicks = 0;
		this.laowu$retreatThreat = null;
		this.laowu$restingInNest = false;
		this.setLastHurtByMob(null);
		super.setTarget(target);
		this.laowu$performHiss(target, false);
		if (this.laowu$throwerUuid != null && serverLevel.getPlayerByUUID(this.laowu$throwerUuid) instanceof ServerPlayer sp) {
			Component selfNm = LaowuCatNames.displayComponent(self);
			sp.sendOverlayMessage(Component.translatable("laowu.carry.forced_duel", selfNm, target.getDisplayName()).withStyle(ChatFormatting.GOLD));
		}
	}

	@Unique
	private void laowu$notifyUnavailableThrowTarget(ServerLevel serverLevel, Cat self) {
		if (this.laowu$throwerUuid != null && serverLevel.getPlayerByUUID(this.laowu$throwerUuid) instanceof ServerPlayer sp) {
			Component selfNm = LaowuCatNames.displayComponent(self);
			sp.sendOverlayMessage(Component.translatable("laowu.carry.target_unavailable", selfNm).withStyle(ChatFormatting.YELLOW));
		}
	}

	@Inject(method = "mobInteract", at = @At("HEAD"), cancellable = true)
	private void laowu$mobInteract(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
		Cat self = (Cat) (Object) this;
		ItemStack held = player.getItemInHand(hand);

		if (this.laowu$isDeparting()) {
			cir.setReturnValue(InteractionResult.PASS);
			return;
		}

		// v1.3.0: Cat Teaser Wand & Catnip Treat gentle petting / soothing (works on tame & feral cats!)
		if (held.is(LaowuBlocksAndItems.CAT_TEASER)) {
			cir.setReturnValue(CatTeaserItem.handlePetCat(player, self));
			return;
		}
		if (held.is(LaowuBlocksAndItems.CATNIP_TREAT)) {
			cir.setReturnValue(CatnipTreatItem.handleFeedCat(player, held, self));
			return;
		}

		// Provoke foods (e.g., Farmer's Delight dog_food / rotten_tomato, vanilla pufferfish) trigger instant angry XM hiss!
		if (FoodBonusRegistry.isProvokeFood(held)) {
			if (!this.level().isClientSide()) {
				if (!player.getAbilities().instabuild) {
					held.shrink(1);
				}
				this.laowu$adjustLaowuValue(14);
				this.laowu$performHiss(player, false);
				if (player instanceof ServerPlayer sp) {
					LaowuAdvancements.grant(sp, "dog_food_rage");
				}
				if (this.level() instanceof ServerLevel serverLevel) {
					serverLevel.sendParticles(ParticleTypes.ANGRY_VILLAGER, this.getX(), this.getEyeY() + 0.2, this.getZ(),
						5, 0.25, 0.18, 0.25, 0.02);
				}
			}
			cir.setReturnValue(InteractionResult.SUCCESS);
			return;
		}

		// Sneak + empty-hand right-click ANY cat (tamed or wild, adult or baby!) -> scoop up the cat!
		// While carrying: right-click Cat Nest places & binds (adults 1-to-1 / multi-kitten bundle);
		// right-click air or mob tosses the cat into forced single-threaded Cat Duel!
		if (player.isShiftKeyDown() && held.isEmpty() && hand == InteractionHand.MAIN_HAND
			&& !this.laowu$isCarried() && LaowuCarryHandler.getCarriedCat(player) == null) {
			if (!this.level().isClientSide() && player instanceof ServerPlayer sp) {
				if (LaowuCarryHandler.tryGrabCat(sp, self)) {
					cir.setReturnValue(InteractionResult.SUCCESS);
					return;
				}
			} else {
				cir.setReturnValue(InteractionResult.SUCCESS);
				return;
			}
		}

		// Repeatedly poking a high-XM sitting/idle cat empty-handed elicits a grumpy hiss!
		if (!this.level().isClientSide() && held.isEmpty() && !player.isShiftKeyDown() && this.laowu$getLaowuValue() >= 65) {
			long now = this.level().getGameTime();
			if (now - this.laowu$lastPokeTick < 60L) {
				this.laowu$pokeAnnoyance++;
			} else {
				this.laowu$pokeAnnoyance = 1;
			}
			this.laowu$lastPokeTick = now;
			if (this.laowu$pokeAnnoyance >= 2 && this.laowu$hissCooldown <= 0) {
				this.laowu$pokeAnnoyance = 0;
				this.laowu$adjustLaowuValue(2);
				this.laowu$performHiss(player, false);
			}
		}
	}

	@Unique
	private void laowu$syncCombatAttributes() {
		AttributeInstance maxHealth = this.getAttribute(Attributes.MAX_HEALTH);
		if (maxHealth != null) {
			// Wild cats also have decent alley-cat resilience (14..20 HP) so wild duels & hisses feel lively!
			double desired = this.isTame()
				? (16.0 + (this.laowu$getLaowuValue() / 25.0) * 2.0)
				: (14.0 + (this.laowu$getLaowuValue() / 25.0) * 1.5);
			if (Math.abs(maxHealth.getBaseValue() - desired) > 0.25) {
				double ratio = this.getHealth() / Math.max(1.0, maxHealth.getValue());
				maxHealth.setBaseValue(desired);
				this.setHealth((float) Math.min(desired, Math.max(1.0, desired * ratio)));
			}
		}
	}

	@Override
	public int laowu$getLaowuValue() {
		return LaowuTemperament.clamp(this.entityData.get(LAOWU_VALUE));
	}

	@Override
	public void laowu$setLaowuValue(int value) {
		this.laowu$initialized = true;
		int clamped = LaowuTemperament.clamp(value);
		this.entityData.set(LAOWU_VALUE, clamped);
		if (!this.isTame() && clamped >= 50) {
			this.goalSelector.removeAllGoals(g -> g instanceof AvoidEntityGoal<?>);
		}
	}

	@Override
	public void laowu$adjustLaowuValue(int delta) {
		this.laowu$setLaowuValue(this.laowu$getLaowuValue() + delta);
	}

	@Override
	public LaowuActionState laowu$getActionState() {
		return LaowuActionState.byId(this.entityData.get(LAOWU_ACTION));
	}

	@Override
	public int laowu$getActionTicks() {
		return this.entityData.get(LAOWU_ACTION_TICKS);
	}

	@Override
	public int laowu$getActionDuration() {
		return this.entityData.get(LAOWU_ACTION_DURATION);
	}

	@Override
	public void laowu$startAction(LaowuActionState state, int durationTicks) {
		this.entityData.set(LAOWU_ACTION, state.id());
		this.entityData.set(LAOWU_ACTION_DURATION, Math.max(1, durationTicks));
		this.entityData.set(LAOWU_ACTION_TICKS, Math.max(1, durationTicks));
	}

	@Override
	public boolean laowu$isWearingPack() {
		return this.entityData.get(LAOWU_WEARING_PACK);
	}

	@Override
	public void laowu$setWearingPack(boolean wearing) {
		this.entityData.set(LAOWU_WEARING_PACK, wearing);
	}

	@Override
	public @Nullable BlockPos laowu$getBoundNestPos() {
		return this.laowu$boundNestPos;
	}

	@Override
	public void laowu$setBoundNestPos(@Nullable BlockPos pos) {
		this.laowu$boundNestPos = pos == null ? null : pos.immutable();
	}

	@Override
	public boolean laowu$isDeparting() {
		return this.laowu$getActionState() == LaowuActionState.DEPARTING;
	}

	@Override
	public void laowu$beginExpeditionDeparture(BlockPos nestPos) {
		if (this.isBaby() || this.laowu$isCarried()) {
			return;
		}
		laowu$cancelPendingEarthSlam();
		this.laowu$cancelChase();
		this.laowu$endCatDuel(false);
		this.laowu$setRestingInNest(false);
		this.laowu$setBoundNestPos(nestPos);
		this.laowu$setWearingPack(true);
		this.laowu$startAction(LaowuActionState.DEPARTING, LaowuActionState.DEPARTING.defaultDurationTicks());
		if (this.level() instanceof ServerLevel serverLevel) {
			serverLevel.playSound(null, this.blockPosition(), LaowuSounds.CAT_PACK_RUSTLE, SoundSource.NEUTRAL, 0.95F, 1.0F);
		}
	}

	@Override
	public void laowu$resumeExpeditionDeparture(BlockPos nestPos, int remainingTicks) {
		this.laowu$setBoundNestPos(nestPos);
		this.laowu$setWearingPack(true);
		int clamped = Math.max(4, Math.min(LaowuActionState.DEPARTING.defaultDurationTicks(), remainingTicks));
		this.entityData.set(LAOWU_ACTION, LaowuActionState.DEPARTING.id());
		this.entityData.set(LAOWU_ACTION_DURATION, LaowuActionState.DEPARTING.defaultDurationTicks());
		this.entityData.set(LAOWU_ACTION_TICKS, clamped);
	}

	@Override
	public void laowu$cancelDeparture() {
		this.laowu$setWearingPack(false);
		this.entityData.set(LAOWU_ACTION, LaowuActionState.IDLE.id());
		this.entityData.set(LAOWU_ACTION_TICKS, 0);
		this.entityData.set(LAOWU_ACTION_DURATION, 0);
	}

	@Override
	public void laowu$performHiss(@Nullable LivingEntity threat, boolean applyKnockback) {
		int laowu = this.laowu$getLaowuValue();
		this.laowu$startAction(LaowuActionState.HISS, LaowuActionState.HISS.defaultDurationTicks());
		this.laowu$hissCooldown = LaowuTemperament.hissCooldownTicks(laowu);

		if (this.level() instanceof ServerLevel serverLevel) {
			float basePitch = this.isBaby() ? 1.32F : 0.94F;
			float pitch = basePitch + this.getRandom().nextFloat() * 0.14F - (!this.isBaby() && laowu >= 80 ? 0.05F : 0.0F);
			serverLevel.playSound(null, this.blockPosition(), LaowuSounds.CAT_HISS, SoundSource.NEUTRAL, 1.0F, pitch);

			Vec3 look = threat != null
				? threat.position().subtract(this.position()).normalize()
				: this.getLookAngle();
			serverLevel.sendParticles(ParticleTypes.CLOUD,
				this.getX() + look.x * 0.42, this.getEyeY() - 0.05, this.getZ() + look.z * 0.42,
				4, 0.10, 0.06, 0.10, 0.03);

			if (applyKnockback && !this.isBaby()) {
				double radius = Math.min(5.0, LaowuTemperament.hissTriggerRange(laowu));
				AABB cone = this.getBoundingBox().inflate(radius, 2.0, radius);
				List<LivingEntity> mobs = serverLevel.getEntitiesOfClass(LivingEntity.class, cone,
					e -> e instanceof Enemy && e.isAlive() && !e.isSpectator());
				float strength = LaowuTemperament.hissKnockbackStrength(laowu);
				int fearTicks = LaowuTemperament.hissFearDurationTicks(laowu);
				for (LivingEntity mob : mobs) {
					Vec3 delta = mob.position().subtract(this.position());
					double dist = Math.max(0.1, Math.hypot(delta.x, delta.z));
					mob.push(delta.x / dist * strength, 0.16, delta.z / dist * strength);
					mob.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, fearTicks, laowu >= 75 ? 1 : 0));
					if (laowu >= 75) {
						mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, fearTicks, 0));
					}
				}
			}
		}
	}

	@Override
	public void laowu$performEarthSlam(@Nullable LivingEntity target, boolean catDuel) {
		if (this.laowu$isCarried() || this.isOrderedToSit() || this.laowu$isDeparting()) {
			return;
		}
		if (catDuel) {
			if (!this.laowu$isInDuel() || this.laowu$duelOpponentUuid == null) {
				return;
			}
			if (target instanceof Cat targetCat && !this.laowu$duelOpponentUuid.equals(targetCat.getUUID())) {
				return;
			}
			if (this.level() instanceof ServerLevel sl) {
				Entity oppEnt = sl.getEntity(this.laowu$duelOpponentUuid);
				if (!(oppEnt instanceof Cat opp) || !opp.isAlive() || opp.isPassenger() || opp.isOrderedToSit()
					|| ((LaowuCatAccess) opp).laowu$isCarried() || ((LaowuCatAccess) opp).laowu$isDeparting()
					|| !((LaowuCatAccess) opp).laowu$isInDuel()
					|| !this.getUUID().equals(((LaowuCatAccess) opp).laowu$getDuelOpponentUuid())) {
					return;
				}
			}
		}
		this.laowu$startAction(LaowuActionState.EARTH_SLAM, LaowuActionState.EARTH_SLAM.defaultDurationTicks());
		this.laowu$earthSlamImpactTicks = 13; // exact double-paw ground slam frame (~50% of 26t action)
		this.laowu$earthSlamInDuel = catDuel;
		this.laowu$earthSlamDuelSessionId = catDuel ? this.laowu$duelSessionId : 0;
		this.laowu$earthSlamTargetUuid = catDuel
			? this.laowu$duelOpponentUuid
			: (target != null ? target.getUUID() : null);
		this.getNavigation().stop();

		// Phase 1: sudden cougar-style bluff-charge burst toward opponent!
		Vec3 dir = target != null
			? target.position().subtract(this.position())
			: this.getLookAngle();
		double h = Math.max(0.05, Math.hypot(dir.x, dir.z));
		if (this.onGround()) {
			this.setDeltaMovement(dir.x / h * 0.40, 0.13, dir.z / h * 0.40);
			this.needsSync = true;
		}
		if (target != null) {
			this.getLookControl().setLookAt(target, 45.0F, 40.0F);
		}
		if (this.level() instanceof ServerLevel serverLevel) {
			float pitch = (this.isBaby() ? 1.28F : 0.94F) + this.getRandom().nextFloat() * 0.12F;
			serverLevel.playSound(null, this.blockPosition(), LaowuSounds.CAT_GROWL, SoundSource.NEUTRAL, 0.85F, pitch);
			serverLevel.sendParticles(ParticleTypes.CLOUD,
				this.getX(), this.getY() + 0.08, this.getZ(), 4, 0.15, 0.04, 0.15, 0.04);
		}
	}

	@Unique
	private void laowu$cancelPendingEarthSlam() {
		this.laowu$earthSlamImpactTicks = 0;
		this.laowu$earthSlamInDuel = false;
		this.laowu$earthSlamDuelSessionId = 0;
		this.laowu$earthSlamTargetUuid = null;
		if (this.laowu$getActionState() == LaowuActionState.EARTH_SLAM) {
			this.entityData.set(LAOWU_ACTION, LaowuActionState.IDLE.id());
			this.entityData.set(LAOWU_ACTION_TICKS, 0);
			this.entityData.set(LAOWU_ACTION_DURATION, 0);
		}
	}

	@Unique
	private boolean laowu$isDuelEarthSlamStillValid(ServerLevel serverLevel, Cat self) {
		if (!this.laowu$isInDuel()
			|| this.laowu$duelSessionId != this.laowu$earthSlamDuelSessionId
			|| this.laowu$duelOpponentUuid == null
			|| !this.laowu$duelOpponentUuid.equals(this.laowu$earthSlamTargetUuid)) {
			return false;
		}
		Entity oppEnt = serverLevel.getEntity(this.laowu$duelOpponentUuid);
		if (!(oppEnt instanceof Cat opp) || !opp.isAlive() || opp.isPassenger() || opp.isOrderedToSit()) {
			return false;
		}
		LaowuCatAccess oppAcc = (LaowuCatAccess) opp;
		return !oppAcc.laowu$isCarried()
			&& !oppAcc.laowu$isDeparting()
			&& !oppAcc.laowu$isRestingInNest()
			&& oppAcc.laowu$isInDuel()
			&& self.getUUID().equals(oppAcc.laowu$getDuelOpponentUuid());
	}

	@Unique
	private void laowu$executeEarthSlamImpact(ServerLevel serverLevel, Cat self) {
		if (this.laowu$earthSlamInDuel && !laowu$isDuelEarthSlamStillValid(serverLevel, self)) {
			laowu$cancelPendingEarthSlam();
			return;
		}

		int laowu = this.laowu$getLaowuValue();
		Vec3 look = this.getLookAngle();
		double lh = Math.max(0.05, Math.hypot(look.x, look.z));
		double fx = look.x / lh;
		double fz = look.z / lh;
		double impactX = this.getX() + fx * (this.isBaby() ? 0.35 : 0.55);
		double impactY = this.getY() + 0.08;
		double impactZ = this.getZ() + fz * (this.isBaby() ? 0.35 : 0.55);

		// Play unmistakable double-paw ground pound + fiery hiss impact sound!
		float pitch = (this.isBaby() ? 1.26F : 0.95F) + this.getRandom().nextFloat() * 0.12F;
		serverLevel.playSound(null, this.blockPosition(), LaowuSounds.CAT_EARTH_SLAM, SoundSource.NEUTRAL, 1.05F, pitch);

		// Radial shockwave dust ring kicked up from the actual block underfoot!
		BlockState under = serverLevel.getBlockState(this.blockPosition().below());
		if (under.isAir()) {
			under = Blocks.DIRT.defaultBlockState();
		}
		BlockParticleOption dust = new BlockParticleOption(ParticleTypes.BLOCK, under);
		for (int i = 0; i < 12; i++) {
			double ang = (Math.PI * 2.0 * i) / 12.0;
			double rx = Math.cos(ang) * 0.85;
			double rz = Math.sin(ang) * 0.85;
			serverLevel.sendParticles(dust, impactX + rx * 0.5, impactY + 0.05, impactZ + rz * 0.5,
				2, 0.08, 0.06, 0.08, 0.12);
			if (i % 2 == 0) {
				serverLevel.sendParticles(ParticleTypes.CLOUD, impactX + rx * 0.65, impactY + 0.06, impactZ + rz * 0.65,
					1, 0.04, 0.02, 0.04, 0.03);
			}
		}

		// Shockwave impact against opponent(s) within 3.5 blocks of front-paw slam center
		if (this.laowu$earthSlamInDuel) {
			UUID oppId = this.laowu$duelOpponentUuid;
			if (oppId != null && serverLevel.getEntity(oppId) instanceof Cat opponent && opponent.isAlive()
				&& !opponent.isPassenger() && !opponent.isOrderedToSit()
				&& !((LaowuCatAccess) opponent).laowu$isCarried()
				&& !((LaowuCatAccess) opponent).laowu$isDeparting()
				&& ((LaowuCatAccess) opponent).laowu$isInDuel()
				&& self.getUUID().equals(((LaowuCatAccess) opponent).laowu$getDuelOpponentUuid())
				&& opponent.distanceToSqr(impactX, impactY, impactZ) <= 12.25) {
				float raw = LaowuTemperament.scaleCombatDamage(1.25F + (laowu / 100.0F) * 1.00F); // balanced heavy duel shockwave (1.25..2.25)
				float safeDmg = LaowuCombatEvaluator.clampNonLethalDuelDamage(
					opponent.getHealth(), opponent.getMaxHealth(), opponent.isTame(), raw);
				if (safeDmg > 0.05F) {
					opponent.hurtServer(serverLevel, this.damageSources().mobAttack(self), safeDmg);
				}
				if (opponent.getLastHurtByMob() instanceof Cat) {
					opponent.setLastHurtByMob(null);
				}
				if (opponent.getTarget() instanceof Cat) {
					opponent.setTarget(null);
				}
				Vec3 push = opponent.position().subtract(self.position());
				double ph = Math.max(0.05, Math.hypot(push.x, push.z));
				opponent.push(push.x / ph * 0.52, 0.24, push.z / ph * 0.52);
				serverLevel.sendParticles(ParticleTypes.CRIT,
					opponent.getX(), opponent.getY(0.55), opponent.getZ(), 6, 0.24, 0.20, 0.24, 0.06);

				LaowuCombatEvaluator.Assessment oppEval = LaowuDuelGoal.evaluateAgainst(opponent, self, true);
				if (oppEval.mustYieldDuel() || oppEval.decision() == LaowuCombatEvaluator.TacticalDecision.RETREAT) {
					LaowuDuelGoal.concludeDuelWithRetreatAndChase(opponent, self);
				}
			}
		} else {
			AABB area = new AABB(impactX, impactY, impactZ, impactX, impactY, impactZ).inflate(2.8, 1.5, 2.8);
			LivingEntity explicitTarget = this.laowu$earthSlamTargetUuid != null
				&& serverLevel.getEntity(this.laowu$earthSlamTargetUuid) instanceof LivingEntity lv ? lv : null;
			List<LivingEntity> victims = serverLevel.getEntitiesOfClass(LivingEntity.class, area, e ->
				e != self && e.isAlive() && !e.isSpectator() && !e.isPassenger()
					&& !(e instanceof Cat)
					&& !(e instanceof Player)
					&& (e instanceof Enemy
						|| e == this.getTarget()
						|| (e == explicitTarget && (this.getTarget() == null || this.getTarget() == explicitTarget)))
			);
			float slamDmg = LaowuTemperament.scaleCombatDamage(1.5F) * 1.25F + LaowuTemperament.meleeDamageBonus(laowu) * 1.25F;
			for (LivingEntity victim : victims) {
				boolean hurt = victim.hurtServer(serverLevel, this.damageSources().mobAttack(self), slamDmg);
				Vec3 push = victim.position().subtract(self.position());
				double ph = Math.max(0.05, Math.hypot(push.x, push.z));
				victim.push(push.x / ph * 0.62, 0.28, push.z / ph * 0.62);
				victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 0));
				serverLevel.sendParticles(ParticleTypes.CRIT,
					victim.getX(), victim.getY(0.55), victim.getZ(), 5, 0.24, 0.20, 0.24, 0.06);
				if (hurt && !victim.isAlive()) {
					this.laowu$adjustLaowuValue(2);
				}
			}
		}
		this.laowu$earthSlamInDuel = false;
		this.laowu$earthSlamDuelSessionId = 0;
		this.laowu$earthSlamTargetUuid = null;
	}

	@Override
	public int laowu$getHissCooldown() {
		return this.laowu$hissCooldown;
	}

	@Override
	public void laowu$setHissCooldown(int ticks) {
		this.laowu$hissCooldown = Math.max(0, ticks);
	}

	@Override
	public @Nullable UUID laowu$getDuelOpponentUuid() {
		return this.laowu$duelOpponentUuid;
	}

	@Override
	public boolean laowu$isInDuel() {
		return this.laowu$duelOpponentUuid != null && this.laowu$duelTicksRemaining > 0;
	}

	@Override
	public int laowu$getDuelTicksRemaining() {
		return this.laowu$duelTicksRemaining;
	}

	@Override
	public int laowu$getDuelCooldown() {
		return this.laowu$duelCooldown;
	}

	@Override
	public void laowu$startCatDuel(Cat opponent, boolean provokedByWhisper) {
		// Extended classic pre-fight standoff ("歪头 + 不注视的注视 + 多次内个内个长呜对峙", 7.0s - 9.25s!)
		int defaultStandoff = provokedByWhisper ? (145 + this.getRandom().nextInt(40)) : (140 + this.getRandom().nextInt(45));
		laowu$startCatDuel(opponent, provokedByWhisper, defaultStandoff);
	}

	@Override
	public void laowu$startCatDuel(Cat opponent, boolean provokedByWhisper, int standoffTicks) {
		if (opponent == (Object) this || this.laowu$isDeparting() || this.isBaby() || this.laowu$isCarried()) {
			return;
		}
		// Belt-and-suspenders protection: spontaneous encounters never drag a nighttime bound housecat into a duel
		// (explicit thrown duels & Elder Whisper set provokedByWhisper=true and continue working as designed).
		if (!provokedByWhisper) {
			Cat self = (Cat) (Object) this;
			if (LaowuDuelGoal.isProtectedNighttimeHomecat(self, this)
				|| LaowuDuelGoal.isProtectedNighttimeHomecat(opponent, (LaowuCatAccess) opponent)) {
				return;
			}
		}
		// Never allow any cat to hijack a participant locked in a single-threaded fight (cat duel OR non-cat combat)!
		if (this.laowu$isBusyInLockedFight()
			&& (this.laowu$duelOpponentUuid == null || !this.laowu$duelOpponentUuid.equals(opponent.getUUID()))) {
			return;
		}
		laowu$cancelPendingEarthSlam();
		this.laowu$cancelChase();
		this.setTarget(null);
		this.setLastHurtByMob(null);
		this.laowu$retreatTicks = 0;
		this.laowu$retreatThreat = null;
		this.laowu$restingInNest = false;
		this.laowu$duelSessionId++;
		this.laowu$duelOpponentUuid = opponent.getUUID();
		this.laowu$standoffTicks = Math.max(20, standoffTicks);
		// Longer total duel ceiling (29s-34s) to accommodate full extended standoff + multi-round exchanges!
		this.laowu$duelTicksRemaining = (provokedByWhisper ? 680 : 580);
		this.laowu$duelCooldown = 0;

		this.laowu$startAction(LaowuActionState.STANDOFF, this.laowu$standoffTicks);
		if (provokedByWhisper && this.level() instanceof ServerLevel serverLevel) {
			serverLevel.sendParticles(ParticleTypes.ANGRY_VILLAGER,
				this.getX(), this.getEyeY() + 0.30, this.getZ(), 4, 0.20, 0.12, 0.20, 0.02);
		}
	}

	@Override
	public void laowu$endCatDuel(boolean won) {
		boolean wasDueling = this.laowu$duelOpponentUuid != null;
		if (wasDueling || this.laowu$earthSlamInDuel) {
			laowu$cancelPendingEarthSlam();
		}
		this.laowu$duelOpponentUuid = null;
		this.laowu$duelTicksRemaining = 0;
		this.laowu$standoffTicks = 0;
		this.laowu$singleThreadLocked = false;
		if (this.getTarget() instanceof Cat) {
			this.setTarget(null);
		}
		if (this.getLastHurtByMob() instanceof Cat) {
			this.setLastHurtByMob(null);
		}
		if (wasDueling) {
			this.laowu$duelCooldown = 220;
			this.laowu$restDesireTicks = Math.max(this.laowu$restDesireTicks, won ? 360 : 520);
			if (won) {
				this.laowu$adjustLaowuValue(2);
				if (this.level() instanceof ServerLevel serverLevel) {
					serverLevel.playSound(null, this.blockPosition(), LaowuSounds.CAT_GROWL, SoundSource.NEUTRAL, 0.90F, 0.96F);
				}
			}
		}
	}

	@Override
	public void laowu$triggerConfused(@Nullable LivingEntity source, int durationTicks) {
		if (this.laowu$isBusyInLockedFight()) {
			return;
		}
		this.laowu$cancelChase();
		this.laowu$endCatDuel(false);
		this.setTarget(null);
		this.laowu$restingInNest = false;
		this.laowu$confusedFocus = source;
		this.laowu$startAction(LaowuActionState.CONFUSED, Math.max(20, durationTicks));
		if (this.level() instanceof ServerLevel serverLevel) {
			float pitch = (this.isBaby() ? 1.28F : 0.96F) + this.getRandom().nextFloat() * 0.14F;
			serverLevel.playSound(null, this.blockPosition(), LaowuSounds.CAT_CONFUSED, SoundSource.NEUTRAL, 0.95F, pitch);
			serverLevel.sendParticles(ParticleTypes.NOTE,
				this.getX(), this.getEyeY() + 0.35, this.getZ(), 3, 0.18, 0.10, 0.18, 0.02);
		}
	}

	@Override
	public @Nullable LivingEntity laowu$getConfusedFocus() {
		return this.laowu$confusedFocus;
	}

	@Override
	public void laowu$triggerRetreat(@Nullable LivingEntity threat, int durationTicks) {
		this.laowu$cancelChase();
		this.laowu$endCatDuel(false);
		this.setTarget(null);
		this.setLastHurtByMob(null);
		this.laowu$singleThreadLocked = false;
		this.laowu$restingInNest = false;
		this.laowu$retreatThreat = threat;
		this.laowu$retreatTicks = Math.max(20, durationTicks);
		this.laowu$startAction(LaowuActionState.FLEE, this.laowu$retreatTicks);
		if (this.level() instanceof ServerLevel serverLevel) {
			float pitch = (this.isBaby() ? 1.28F : 0.98F) + this.getRandom().nextFloat() * 0.12F;
			serverLevel.playSound(null, this.blockPosition(), LaowuSounds.CAT_AGGRIEVED, SoundSource.NEUTRAL, 0.95F, pitch);
		}
	}

	@Override
	public @Nullable LivingEntity laowu$getRetreatThreat() {
		return this.laowu$retreatThreat;
	}

	@Override
	public int laowu$getRetreatTicks() {
		return this.laowu$retreatTicks;
	}

	@Override
	public @Nullable UUID laowu$getChaseTargetUuid() {
		return this.laowu$chaseTargetUuid;
	}

	@Override
	public int laowu$getChaseTicks() {
		return this.laowu$chaseTicks;
	}

	@Override
	public boolean laowu$isChasing() {
		return this.laowu$chaseTargetUuid != null && this.laowu$chaseTicks > 0;
	}

	@Override
	public void laowu$startDuelChase(Cat fleeingTarget, int durationTicks, boolean forcedDuel) {
		if (fleeingTarget == (Object) this || !fleeingTarget.isAlive() || this.isBaby()
			|| this.isOrderedToSit() || this.isPassenger() || this.laowu$isCarried() || this.laowu$isDeparting()
			|| this.getHealth() <= this.getMaxHealth() * 0.35F) {
			return;
		}
		this.setTarget(null);
		this.setLastHurtByMob(null);
		this.laowu$restingInNest = false;
		this.laowu$chaseTargetUuid = fleeingTarget.getUUID();
		this.laowu$chaseTicks = Math.max(20, durationTicks);
		this.laowu$chaseForced = forcedDuel;
		if (forcedDuel) {
			this.laowu$grudgePlayerUuid = null;
			this.laowu$grudgeTicks = 0;
		}
	}

	@Override
	public void laowu$cancelChase() {
		this.laowu$chaseTargetUuid = null;
		this.laowu$chaseTicks = 0;
		this.laowu$chaseForced = false;
	}

	@Override
	public void laowu$playChewGum(@Nullable LivingEntity focus) {
		this.laowu$startAction(LaowuActionState.CHEW_GUM, LaowuActionState.CHEW_GUM.defaultDurationTicks());
		if (this.level() instanceof ServerLevel serverLevel) {
			serverLevel.playSound(null, this.blockPosition(), LaowuSounds.CAT_CHEW, SoundSource.NEUTRAL,
				0.92F, 0.95F + this.getRandom().nextFloat() * 0.12F);
			serverLevel.sendParticles(ParticleTypes.ANGRY_VILLAGER,
				this.getX(), this.getEyeY() + 0.25, this.getZ(), 2, 0.15, 0.10, 0.15, 0.0);
		}
	}

	@Override
	public int laowu$getRestDesireTicks() {
		return this.laowu$restDesireTicks;
	}

	@Override
	public void laowu$setRestDesireTicks(int ticks) {
		this.laowu$restDesireTicks = Math.max(0, ticks);
	}

	@Override
	public boolean laowu$isRestingInNest() {
		return this.laowu$restingInNest;
	}

	@Override
	public void laowu$setRestingInNest(boolean resting) {
		this.laowu$restingInNest = resting;
	}

	@Override
	public int laowu$getStandoffTicks() {
		return this.laowu$standoffTicks;
	}

	@Override
	public void laowu$setStandoffTicks(int ticks) {
		this.laowu$standoffTicks = Math.max(0, ticks);
	}

	@Override
	public boolean laowu$isSingleThreadLocked() {
		return this.laowu$singleThreadLocked;
	}

	@Override
	public void laowu$setSingleThreadLocked(boolean locked) {
		this.laowu$singleThreadLocked = locked;
	}

	@Override
	public boolean laowu$isBusyInLockedFight() {
		if (!this.laowu$singleThreadLocked) {
			return false;
		}
		if (this.laowu$isInDuel()) {
			return true;
		}
		LivingEntity tgt = this.getTarget();
		return tgt != null && tgt.isAlive() && !tgt.isSpectator()
			&& !tgt.getUUID().equals(this.laowu$throwerUuid);
	}

	@Override
	public @Nullable UUID laowu$getThrowerUuid() {
		return this.laowu$throwerUuid;
	}

	@Override
	public int laowu$getThrownDuelTicks() {
		return this.laowu$thrownDuelTicks;
	}

	@Override
	public void laowu$launchForcedDuelThrow(Player thrower) {
		laowu$launchForcedDuelThrow(thrower, null, false);
	}

	@Override
	public void laowu$launchForcedDuelThrow(Player thrower, @Nullable UUID preferredTargetUuid, boolean explicitTarget) {
		this.laowu$throwerUuid = thrower.getUUID();
		this.laowu$preferredThrowTargetUuid = preferredTargetUuid;
		this.laowu$hasExplicitThrowTarget = explicitTarget;
		this.laowu$thrownDuelTicks = 75;
		this.laowu$startAction(LaowuActionState.POUNCE, 18);
	}

	@Override
	public @Nullable UUID laowu$getGrudgePlayerUuid() {
		return this.laowu$grudgePlayerUuid;
	}

	@Override
	public void laowu$setGrudgePlayer(@Nullable UUID playerUuid, int ticks) {
		this.laowu$grudgePlayerUuid = playerUuid;
		this.laowu$grudgeTicks = playerUuid == null ? 0 : Math.max(0, ticks);
	}

	@Override
	public int laowu$getCarrierId() {
		return this.entityData.get(LAOWU_CARRIER_ID);
	}

	@Override
	public void laowu$setCarrierId(int entityId) {
		this.entityData.set(LAOWU_CARRIER_ID, entityId);
		if (entityId >= 0) {
			laowu$cancelPendingEarthSlam();
			this.laowu$cancelChase();
			// Record whether THIS mod disabled gravity so we never clobber a legitimate vanilla NoGravity cat!
			if (!this.laowu$gravityDisabledByCarry && !this.isNoGravity()) {
				this.setNoGravity(true);
				this.laowu$gravityDisabledByCarry = true;
			}
		} else {
			if (this.laowu$gravityDisabledByCarry) {
				this.setNoGravity(false);
				this.laowu$gravityDisabledByCarry = false;
			}
			if (this.laowu$getActionState() == LaowuActionState.CARRIED) {
				this.entityData.set(LAOWU_ACTION, LaowuActionState.IDLE.id());
				this.entityData.set(LAOWU_ACTION_TICKS, 0);
			}
		}
		this.fallDistance = 0.0;
	}

	@Override
	public boolean laowu$isCarried() {
		return this.entityData.get(LAOWU_CARRIER_ID) >= 0;
	}

	@Override
	public int laowu$getDuelWins() {
		return this.laowu$duelWins;
	}

	@Override
	public int laowu$getDuelLosses() {
		return this.laowu$duelLosses;
	}

	@Override
	public String laowu$getLastDuelRivalName() {
		return this.laowu$lastDuelRivalName == null ? "" : this.laowu$lastDuelRivalName;
	}

	@Override
	public void laowu$recordDuelResult(boolean won, String rivalName) {
		if (won) {
			this.laowu$duelWins++;
		} else {
			this.laowu$duelLosses++;
		}
		if (rivalName != null && !rivalName.isBlank()) {
			this.laowu$lastDuelRivalName = rivalName;
		}
	}

	@Override
	public void laowu$triggerVictoryFlourish() {
		this.laowu$startAction(LaowuActionState.VICTORY_GROOM, LaowuActionState.VICTORY_GROOM.defaultDurationTicks());
		if (this.level() instanceof ServerLevel serverLevel) {
			float pitch = (this.isBaby() ? 1.26F : 0.98F) + this.getRandom().nextFloat() * 0.12F;
			serverLevel.playSound(null, this.blockPosition(), LaowuSounds.CAT_CUTE, SoundSource.NEUTRAL, 0.72F, pitch);
			serverLevel.sendParticles(ParticleTypes.NOTE,
				this.getX(), this.getEyeY() + 0.25, this.getZ(), 2, 0.18, 0.10, 0.18, 0.02);
		}
	}

	@Override
	public int laowu$getSootheCooldown() {
		return this.laowu$sootheCooldown;
	}

	@Override
	public void laowu$setSootheCooldown(int ticks) {
		this.laowu$sootheCooldown = Math.max(0, ticks);
	}
}
