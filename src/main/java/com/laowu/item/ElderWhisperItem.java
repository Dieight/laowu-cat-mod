package com.laowu.item;

import com.laowu.LaowuAdvancements;
import com.laowu.LaowuSounds;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.cat.LaowuCatNames;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * 「古神的低语」(Elder Whisper):
 * Plays iconic multi-variant "老吴~" calls when used:
 * - If 1 adult cat (or only baby kittens) is nearby: triggers head-tilted CONFUSED state looking for the voice.
 * - If 2+ adult cats are nearby: pairs them into extended-standoff Laowu Cat Duels (基米斗)
 *   with averted sidelong glares, long alternating "老吴~~~" yowls, chew-gum, and dramatic jump entries!
 */
public final class ElderWhisperItem extends Item {
	public static final double EFFECT_RADIUS = 16.0;

	public ElderWhisperItem(Properties properties) {
		super(properties);
	}

	@Override
	public void appendHoverText(
		ItemStack stack, TooltipContext ctx, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag
	) {
		tooltip.accept(Component.translatable("laowu.tooltip.elder_whisper.1").withStyle(ChatFormatting.AQUA));
		tooltip.accept(Component.translatable("laowu.tooltip.elder_whisper.2").withStyle(ChatFormatting.YELLOW));
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		if (!(level instanceof ServerLevel serverLevel)) {
			return InteractionResult.PASS;
		}

		float pitch = 0.94F + level.getRandom().nextFloat() * 0.12F;
		serverLevel.playSound(null, player.blockPosition(), LaowuSounds.ELDER_WHISPER, SoundSource.PLAYERS, 1.15F, pitch);
		serverLevel.sendParticles(ParticleTypes.SOUL,
			player.getX(), player.getEyeY() - 0.1, player.getZ(),
			8, 0.45, 0.25, 0.45, 0.04);
		serverLevel.sendParticles(ParticleTypes.NOTE,
			player.getX(), player.getEyeY() + 0.35, player.getZ(),
			5, 0.40, 0.20, 0.40, 0.02);

		AABB area = player.getBoundingBox().inflate(EFFECT_RADIUS, 6.0, EFFECT_RADIUS);
		List<Cat> allCats = serverLevel.getEntitiesOfClass(Cat.class, area, cat -> {
			LaowuCatAccess acc = (LaowuCatAccess) cat;
			return cat.isAlive() && !cat.isPassenger() && !acc.laowu$isCarried()
				&& !acc.laowu$isDeparting() && !acc.laowu$isInDuel() && !acc.laowu$isBusyInLockedFight();
		});
		allCats.sort(Comparator.comparingDouble(player::distanceToSqr));

		List<Cat> adults = new ArrayList<>();
		List<Cat> kittens = new ArrayList<>();
		for (Cat c : allCats) {
			if (c.isBaby()) {
				kittens.add(c);
			} else {
				adults.add(c);
			}
		}

		// Baby kittens always tilt their little heads in adorable confusion!
		for (Cat k : kittens) {
			k.setOrderedToSit(false);
			k.setInSittingPose(false);
			((LaowuCatAccess) k).laowu$triggerConfused(player, 64);
		}

		if (adults.isEmpty() && kittens.isEmpty()) {
			player.sendOverlayMessage(Component.translatable("laowu.whisper.none").withStyle(ChatFormatting.GRAY));
		} else if (adults.size() == 1) {
			Cat lone = adults.getFirst();
			lone.setOrderedToSit(false);
			lone.setInSittingPose(false);
			((LaowuCatAccess) lone).laowu$triggerConfused(player, 64);
			Component name = LaowuCatNames.displayComponent(lone);
			player.sendOverlayMessage(Component.translatable("laowu.whisper.single", name).withStyle(ChatFormatting.AQUA));
		} else if (adults.size() >= 2) {
			int pairs = 0;
			int rawStandoff = 150 + level.getRandom().nextInt(35); // 7.5s - 9.25s classic extended standoff!
			int standoff = Math.max(40, Math.round(rawStandoff * com.laowu.config.LaowuConfig.get().duelStandoffMultiplier()));
			for (int i = 0; i + 1 < adults.size(); i += 2) {
				Cat a = adults.get(i);
				Cat b = adults.get(i + 1);
				startPairDuel(a, b, standoff);
				pairs++;
			}
			if (adults.size() % 2 == 1) {
				Cat bystander = adults.getLast();
				((LaowuCatAccess) bystander).laowu$triggerConfused(player, 64);
			}
			if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
				LaowuAdvancements.grant(sp, "cat_duel");
			}
			player.sendOverlayMessage(Component.translatable("laowu.whisper.duel", pairs).withStyle(ChatFormatting.GOLD));
		} else {
			Cat firstKit = kittens.getFirst();
			Component name = LaowuCatNames.displayComponent(firstKit);
			player.sendOverlayMessage(Component.translatable("laowu.whisper.single", name).withStyle(ChatFormatting.AQUA));
		}

		player.getCooldowns().addCooldown(stack, 40);
		return InteractionResult.CONSUME;
	}

	private static void startPairDuel(Cat a, Cat b, int standoffTicks) {
		a.setOrderedToSit(false);
		a.setInSittingPose(false);
		b.setOrderedToSit(false);
		b.setInSittingPose(false);

		LaowuCatAccess accA = (LaowuCatAccess) a;
		LaowuCatAccess accB = (LaowuCatAccess) b;
		accA.laowu$setRestingInNest(false);
		accB.laowu$setRestingInNest(false);
		accA.laowu$startCatDuel(b, true, standoffTicks);
		accB.laowu$startCatDuel(a, true, standoffTicks);
	}
}
