package com.laowu.item;

import com.laowu.LaowuAdvancements;
import com.laowu.LaowuBlocksAndItems;
import com.laowu.LaowuSounds;
import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.cat.LaowuCatNames;
import com.laowu.cat.LaowuTemperament;
import com.laowu.config.LaowuConfig;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * 「逗猫棒」(Cat Teaser Wand):
 * - Right-click any cat: playful petting & gentle soothe (-4 XM, +2 HP on 10s cooldown, reveals temperament tier).
 * - Right-click air: waves the feather wand to gently summon nearby idle cats toward the player.
 * - Right-click a Cat Nest: beckons nearby idle cats over to gather/rest around the nest.
 */
public final class CatTeaserItem extends Item {
	public CatTeaserItem(Properties properties) {
		super(properties);
	}

	@Override
	public void appendHoverText(
		ItemStack stack, TooltipContext ctx, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag
	) {
		tooltip.accept(Component.translatable("laowu.tooltip.cat_teaser.1").withStyle(ChatFormatting.AQUA));
		tooltip.accept(Component.translatable("laowu.tooltip.cat_teaser.2").withStyle(ChatFormatting.YELLOW));
	}

	/** Invoked from {@code CatMixin#laowu$mobInteract} when right-clicking a cat with the teaser wand. */
	public static InteractionResult handlePetCat(Player player, Cat cat) {
		if (cat.level().isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		if (!(cat.level() instanceof ServerLevel serverLevel)) {
			return InteractionResult.PASS;
		}
		LaowuCatAccess acc = (LaowuCatAccess) cat;
		Component name = LaowuCatNames.displayComponent(cat);

		if (!LaowuConfig.get().enablePettingSoothe()) {
			serverLevel.playSound(null, cat.blockPosition(), LaowuSounds.CAT_CUTE, SoundSource.NEUTRAL,
				0.75F, (cat.isBaby() ? 1.28F : 1.0F) + cat.getRandom().nextFloat() * 0.10F);
			serverLevel.sendParticles(ParticleTypes.NOTE, cat.getX(), cat.getEyeY() + 0.25, cat.getZ(), 2, 0.2, 0.1, 0.2, 0.02);
			return InteractionResult.SUCCESS;
		}

		boolean onCooldown = acc.laowu$getSootheCooldown() > 0;
		if (!onCooldown) {
			acc.laowu$adjustLaowuValue(-4);
			acc.laowu$setSootheCooldown(200); // 10s calm cooldown per cat
			if (cat.getHealth() < cat.getMaxHealth()) {
				cat.heal(2.0F);
			}
			if (cat.isTame() && player.getUUID().equals(acc.laowu$getGrudgePlayerUuid())) {
				acc.laowu$setGrudgePlayer(null, 0);
			}
			acc.laowu$startAction(LaowuActionState.VICTORY_GROOM, 24);
			serverLevel.playSound(null, cat.blockPosition(), LaowuSounds.CAT_REST_PURR, SoundSource.NEUTRAL,
				0.85F, (cat.isBaby() ? 1.28F : 0.96F) + cat.getRandom().nextFloat() * 0.12F);
			serverLevel.sendParticles(ParticleTypes.HEART,
				cat.getX(), cat.getEyeY() + 0.25, cat.getZ(), 5, 0.24, 0.16, 0.24, 0.02);
			if (player instanceof ServerPlayer sp) {
				LaowuAdvancements.grant(sp, "gentle_petting");
				Component tier = Component.translatable(LaowuTemperament.tier(acc.laowu$getLaowuValue()).translationKey());
				sp.sendOverlayMessage(Component.translatable("laowu.pet.teaser_soothe", name, tier).withStyle(ChatFormatting.GREEN));
			}
		} else {
			acc.laowu$triggerConfused(player, 32);
			serverLevel.playSound(null, cat.blockPosition(), LaowuSounds.CAT_CUTE, SoundSource.NEUTRAL,
				0.80F, (cat.isBaby() ? 1.30F : 1.02F) + cat.getRandom().nextFloat() * 0.12F);
			serverLevel.sendParticles(ParticleTypes.NOTE,
				cat.getX(), cat.getEyeY() + 0.28, cat.getZ(), 3, 0.20, 0.12, 0.20, 0.02);
			if (player instanceof ServerPlayer sp) {
				Component tier = Component.translatable(LaowuTemperament.tier(acc.laowu$getLaowuValue()).translationKey());
				sp.sendOverlayMessage(Component.translatable("laowu.pet.teaser_playful", name, tier).withStyle(ChatFormatting.AQUA));
			}
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		Player player = context.getPlayer();
		if (player == null || !level.getBlockState(pos).is(LaowuBlocksAndItems.CAT_NEST)) {
			return super.useOn(context);
		}
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		if (level instanceof ServerLevel serverLevel) {
			int called = beckonCatsTo(serverLevel, player, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, true);
			player.sendOverlayMessage(Component.translatable(
				called > 0 ? "laowu.pet.teaser_call_nest" : "laowu.pet.teaser_none", called
			).withStyle(called > 0 ? ChatFormatting.AQUA : ChatFormatting.GRAY));
			player.getCooldowns().addCooldown(context.getItemInHand(), 25);
		}
		return InteractionResult.CONSUME;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		if (level instanceof ServerLevel serverLevel) {
			int called = beckonCatsTo(serverLevel, player, player.getX(), player.getY(), player.getZ(), false);
			serverLevel.playSound(null, player.blockPosition(), LaowuSounds.CAT_CUTE, SoundSource.PLAYERS, 0.75F, 1.15F);
			serverLevel.sendParticles(ParticleTypes.NOTE,
				player.getX(), player.getEyeY(), player.getZ(), 4, 0.35, 0.20, 0.35, 0.02);
			player.sendOverlayMessage(Component.translatable(
				called > 0 ? "laowu.pet.teaser_beckon" : "laowu.pet.teaser_none", called
			).withStyle(called > 0 ? ChatFormatting.AQUA : ChatFormatting.GRAY));
			player.getCooldowns().addCooldown(stack, 25);
		}
		return InteractionResult.CONSUME;
	}

	private static int beckonCatsTo(ServerLevel level, Player player, double tx, double ty, double tz, boolean encourageRest) {
		AABB box = new AABB(tx, ty, tz, tx, ty, tz).inflate(10.0, 4.0, 10.0);
		List<Cat> cats = level.getEntitiesOfClass(Cat.class, box, c -> {
			LaowuCatAccess acc = (LaowuCatAccess) c;
			return c.isAlive() && !c.isOrderedToSit() && !c.isPassenger()
				&& !acc.laowu$isCarried() && !acc.laowu$isDeparting()
				&& !acc.laowu$isInDuel() && !acc.laowu$isChasing() && !acc.laowu$isBusyInLockedFight();
		});
		int count = 0;
		for (Cat c : cats) {
			LaowuCatAccess acc = (LaowuCatAccess) c;
			c.getNavigation().moveTo(tx, ty, tz, 1.15);
			c.getLookControl().setLookAt(tx, ty + 0.5, tz, 35.0F, 35.0F);
			if (encourageRest && acc.laowu$getBoundNestPos() != null) {
				acc.laowu$setRestDesireTicks(Math.max(acc.laowu$getRestDesireTicks(), 260));
			}
			count++;
		}
		return count;
	}
}
