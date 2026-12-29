package com.laowu.item;

import com.laowu.LaowuAdvancements;
import com.laowu.LaowuSounds;
import com.laowu.cat.LaowuCatAccess;
import java.util.Comparator;
import java.util.List;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * 「古神的低语」(Elder Whisper):
 * Plays iconic multi-variant "老吴~" calls when used:
 * - If 1 adult cat is nearby: triggers head-tilted CONFUSED state looking for the mysterious voice.
 * - If 2+ adult cats are nearby: pairs them into immediate high-energy Laowu Cat Duels (基米斗)
 *   with dramatic fast-jump entry animations!
 */
public final class ElderWhisperItem extends Item {
	public static final double EFFECT_RADIUS = 16.0;

	public ElderWhisperItem(Properties properties) {
		super(properties);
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

		// Broadcast the mysterious "老吴~" whisper sound & eerie echo particles
		float pitch = 0.94F + level.getRandom().nextFloat() * 0.14F;
		serverLevel.playSound(null, player.blockPosition(), LaowuSounds.ELDER_WHISPER, SoundSource.PLAYERS, 1.15F, pitch);
		serverLevel.sendParticles(ParticleTypes.SOUL,
			player.getX(), player.getEyeY() - 0.1, player.getZ(),
			8, 0.45, 0.25, 0.45, 0.04);
		serverLevel.sendParticles(ParticleTypes.NOTE,
			player.getX(), player.getEyeY() + 0.35, player.getZ(),
			5, 0.40, 0.20, 0.40, 0.02);

		AABB area = player.getBoundingBox().inflate(EFFECT_RADIUS, 6.0, EFFECT_RADIUS);
		List<Cat> cats = serverLevel.getEntitiesOfClass(Cat.class, area, cat ->
			cat.isAlive() && !cat.isBaby() && !((LaowuCatAccess) cat).laowu$isDeparting()
		);
		cats.sort(Comparator.comparingDouble(player::distanceToSqr));

		if (cats.isEmpty()) {
			player.sendOverlayMessage(Component.translatable("laowu.whisper.none").withStyle(ChatFormatting.GRAY));
		} else if (cats.size() == 1) {
			Cat lone = cats.getFirst();
			lone.setOrderedToSit(false);
			lone.setInSittingPose(false);
			((LaowuCatAccess) lone).laowu$triggerConfused(player, 64);
			Component name = lone.hasCustomName() ? lone.getCustomName() : Component.translatable("laowu.default_cat_name");
			player.sendOverlayMessage(Component.translatable("laowu.whisper.single", name).withStyle(ChatFormatting.AQUA));
		} else {
			int pairs = 0;
			for (int i = 0; i + 1 < cats.size(); i += 2) {
				Cat a = cats.get(i);
				Cat b = cats.get(i + 1);
				startPairDuel(a, b);
				pairs++;
			}
			// If an odd cat is left watching on the sidelines, make it tilt its head in confusion!
			if (cats.size() % 2 == 1) {
				Cat bystander = cats.getLast();
				((LaowuCatAccess) bystander).laowu$triggerConfused(player, 60);
			}
			if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
				LaowuAdvancements.grant(sp, "cat_duel");
			}
			player.sendOverlayMessage(Component.translatable("laowu.whisper.duel", pairs).withStyle(ChatFormatting.GOLD));
		}

		player.getCooldowns().addCooldown(stack, 40);
		return InteractionResult.CONSUME;
	}

	private static void startPairDuel(Cat a, Cat b) {
		a.setOrderedToSit(false);
		a.setInSittingPose(false);
		b.setOrderedToSit(false);
		b.setInSittingPose(false);

		LaowuCatAccess accA = (LaowuCatAccess) a;
		LaowuCatAccess accB = (LaowuCatAccess) b;
		accA.laowu$setRestingInNest(false);
		accB.laowu$setRestingInNest(false);
		accA.laowu$startCatDuel(b, true);
		accB.laowu$startCatDuel(a, true);
	}
}
