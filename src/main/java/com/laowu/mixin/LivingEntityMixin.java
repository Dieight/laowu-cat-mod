package com.laowu.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.laowu.cat.LaowuCombatEvaluator;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.feline.Cat;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Engine-level non-lethal safety invariant for Cat-vs-Cat encounters (基米斗):
 * Guarantees that no cat-to-cat attack (whether via LaowuDuelGoal, vanilla OcelotAttackGoal,
 * or any retaliation path) can ever reduce a cat below its safe yield floor or leak into
 * lethal cat-vs-cat targeting via {@code lastHurtByMob} / {@code target}.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	@WrapMethod(method = "hurtServer")
	private boolean laowu$guardCatToCatNonLethal(
		ServerLevel level, DamageSource source, float amount, Operation<Boolean> original
	) {
		if ((Object) this instanceof Cat victim && isCatSource(source)) {
			float safeDamage = LaowuCombatEvaluator.clampNonLethalDuelDamage(
				victim.getHealth(), victim.getMaxHealth(), victim.isTame(), amount
			);
			boolean hurt = safeDamage > 0.01F && original.call(level, source, safeDamage);
			if (victim.getLastHurtByMob() instanceof Cat) {
				victim.setLastHurtByMob(null);
			}
			if (victim.getTarget() instanceof Cat) {
				victim.setTarget(null);
			}
			return hurt;
		}
		return original.call(level, source, amount);
	}

	private static boolean isCatSource(DamageSource source) {
		return source != null && (source.getEntity() instanceof Cat || source.getDirectEntity() instanceof Cat);
	}
}
