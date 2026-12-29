package com.laowu.mixin;

import com.laowu.LaowuSounds;
import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.cat.LaowuTemperament;
import com.laowu.cat.ai.LaowuCombatGoal;
import com.laowu.cat.ai.LaowuDepartGoal;
import com.laowu.cat.ai.LaowuHissGoal;
import com.laowu.cat.ai.LaowuTerritorialTargetGoal;
import com.laowu.expedition.FoodBonusRegistry;
import com.laowu.nest.CatNestBlockEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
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
	private boolean laowu$initialized;
	@Unique
	private int laowu$hissCooldown;
	@Unique
	@Nullable
	private BlockPos laowu$boundNestPos;
	@Unique
	private int laowu$pokeAnnoyance;
	@Unique
	private long laowu$lastPokeTick;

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
	}

	@Inject(method = "registerGoals", at = @At("TAIL"))
	private void laowu$registerGoals(CallbackInfo ci) {
		Cat self = (Cat) (Object) this;
		this.goalSelector.addGoal(1, new LaowuDepartGoal(self));
		this.goalSelector.addGoal(2, new LaowuCombatGoal(self));
		this.goalSelector.addGoal(3, new LaowuHissGoal(self));

		this.targetSelector.addGoal(1, new OwnerHurtByTargetGoal(self));
		this.targetSelector.addGoal(2, new OwnerHurtTargetGoal(self));
		this.targetSelector.addGoal(3, new HurtByTargetGoal(self));
		this.targetSelector.addGoal(4, new LaowuTerritorialTargetGoal(self));
	}

	@Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
	private void laowu$addAdditionalSaveData(ValueOutput output, CallbackInfo ci) {
		output.putInt("LaowuValue", this.laowu$getLaowuValue());
		output.putBoolean("LaowuInit", this.laowu$initialized);
		output.putBoolean("LaowuWearingPack", this.laowu$isWearingPack());
		boolean departing = this.laowu$isDeparting();
		output.putBoolean("LaowuDeparting", departing);
		output.putInt("LaowuDepartTicks", departing ? this.laowu$getActionTicks() : 0);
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
		if (this.laowu$initialized) {
			this.laowu$setLaowuValue(input.getIntOr("LaowuValue", 50));
		}
		boolean wearing = input.getBooleanOr("LaowuWearingPack", false);
		boolean departing = input.getBooleanOr("LaowuDeparting", false);
		int departTicks = input.getIntOr("LaowuDepartTicks", 0);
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
			// Guard: never restore an orphaned backpack if the cat is not actively departing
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
			if (!this.laowu$initialized) {
				Cat self = (Cat) (Object) this;
				String variantPath = self.getVariant().unwrapKey()
					.map(key -> key.identifier().getPath())
					.orElse("");
				this.laowu$setLaowuValue(LaowuTemperament.initialValue(this.getUUID(), variantPath));
				this.laowu$initialized = true;
			}
			laowu$syncCombatAttributes();

			if (this.laowu$hissCooldown > 0) {
				this.laowu$hissCooldown--;
			}

			// Consistency guard: validate departing/backpack state against bound CatNest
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
				} else if (this.laowu$isWearingPack()) {
					// Never leave a non-departing cat stuck wearing a pack
					this.laowu$setWearingPack(false);
				}
			}

			int ticks = this.entityData.get(LAOWU_ACTION_TICKS);
			if (ticks > 0) {
				ticks--;
				this.entityData.set(LAOWU_ACTION_TICKS, ticks);
				if (ticks == 0 && this.laowu$getActionState() != LaowuActionState.DEPARTING) {
					this.entityData.set(LAOWU_ACTION, LaowuActionState.IDLE.id());
					this.entityData.set(LAOWU_ACTION_DURATION, 0);
				}
			}

			// Emit hissing breath puffs and XM sparks while actively hissing
			if (this.laowu$getActionState() == LaowuActionState.HISS && this.level() instanceof ServerLevel serverLevel) {
				int dur = Math.max(1, this.laowu$getActionDuration());
				int elapsed = dur - ticks;
				if (elapsed >= 2 && elapsed <= 18 && elapsed % 3 == 0) {
					Vec3 look = this.getLookAngle();
					double px = this.getX() + look.x * 0.42;
					double py = this.getEyeY() - 0.08;
					double pz = this.getZ() + look.z * 0.42;
					serverLevel.sendParticles(ParticleTypes.CLOUD, px, py, pz, 1, 0.05, 0.03, 0.05, 0.02);
					if (this.laowu$getLaowuValue() >= 70 && elapsed % 6 == 0) {
						serverLevel.sendParticles(ParticleTypes.ANGRY_VILLAGER, this.getX(), this.getEyeY() + 0.25, this.getZ(),
							1, 0.15, 0.08, 0.15, 0.0);
					}
				}
			}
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

		// Provoke foods (e.g., Farmer's Delight dog_food / rotten_tomato, vanilla pufferfish) trigger instant angry XM hiss!
		if (FoodBonusRegistry.isProvokeFood(held)) {
			if (!this.level().isClientSide()) {
				if (!player.getAbilities().instabuild) {
					held.shrink(1);
				}
				this.laowu$adjustLaowuValue(14);
				this.laowu$performHiss(player, false);
				if (this.level() instanceof ServerLevel serverLevel) {
					serverLevel.sendParticles(ParticleTypes.ANGRY_VILLAGER, this.getX(), this.getEyeY() + 0.2, this.getZ(),
						5, 0.25, 0.18, 0.25, 0.02);
				}
			}
			cir.setReturnValue(InteractionResult.SUCCESS);
			return;
		}

		// Sneak + right-click a tamed owned cat -> open nearby/bound Cat Nest Expedition terminal!
		if (player.isShiftKeyDown() && self.isTame() && self.isOwnedBy(player) && held.isEmpty()) {
			if (!this.level().isClientSide()) {
				CatNestBlockEntity nest = CatNestBlockEntity.findNearestNestForCat(this.level(), self, 12);
				if (nest != null) {
					this.laowu$setBoundNestPos(nest.getBlockPos());
					nest.rememberCandidateCat(self);
					player.openMenu(nest);
					cir.setReturnValue(InteractionResult.SUCCESS);
					return;
				}
			} else {
				CatNestBlockEntity nest = CatNestBlockEntity.findNearestNestForCat(this.level(), self, 12);
				if (nest != null) {
					cir.setReturnValue(InteractionResult.SUCCESS);
					return;
				}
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
			double desired = this.isTame() ? (16.0 + (this.laowu$getLaowuValue() / 25.0) * 2.0) : 10.0;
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
		this.entityData.set(LAOWU_VALUE, LaowuTemperament.clamp(value));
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
			float pitch = 0.92F + this.getRandom().nextFloat() * 0.16F - (laowu >= 80 ? 0.06F : 0.0F);
			serverLevel.playSound(null, this.blockPosition(), LaowuSounds.CAT_HISS, SoundSource.NEUTRAL, 1.0F, pitch);

			Vec3 look = threat != null
				? threat.position().subtract(this.position()).normalize()
				: this.getLookAngle();
			serverLevel.sendParticles(ParticleTypes.CLOUD,
				this.getX() + look.x * 0.45, this.getEyeY() - 0.05, this.getZ() + look.z * 0.45,
				4, 0.10, 0.06, 0.10, 0.03);

			if (applyKnockback) {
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
	public int laowu$getHissCooldown() {
		return this.laowu$hissCooldown;
	}

	@Override
	public void laowu$setHissCooldown(int ticks) {
		this.laowu$hissCooldown = Math.max(0, ticks);
	}
}
