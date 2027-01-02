package com.laowu.item;

import com.laowu.LaowuAdvancements;
import com.laowu.LaowuSounds;
import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuCatAccess;
import com.laowu.cat.LaowuCatNames;
import com.laowu.cat.LaowuTemperament;
import com.laowu.config.LaowuConfig;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * 「猫薄荷小鱼干」(Catnip Treat):
 * - Feed to ANY cat (even fierce high-XM wild strays!) to deeply soothe (-10 XM), heal +4 HP,
 *   and immediately clear feral bite-back grudge!
 * - Also serves as a premium soothing expedition ration (-20% duration, +1 roll, +18% rare, -10 XM).
 */
public final class CatnipTreatItem extends Item {
	public CatnipTreatItem(Properties properties) {
		super(properties);
	}

	@Override
	public void appendHoverText(
		ItemStack stack, TooltipContext ctx, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag
	) {
		tooltip.accept(Component.translatable("laowu.tooltip.catnip_treat.1").withStyle(ChatFormatting.GREEN));
		tooltip.accept(Component.translatable("laowu.tooltip.catnip_treat.2").withStyle(ChatFormatting.YELLOW));
	}

	/** Invoked from {@code CatMixin#laowu$mobInteract} when feeding a cat this treat. */
	public static InteractionResult handleFeedCat(Player player, ItemStack stack, Cat cat) {
		if (cat.level().isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		if (!(cat.level() instanceof ServerLevel serverLevel)) {
			return InteractionResult.PASS;
		}
		if (!player.getAbilities().instabuild) {
			stack.shrink(1);
		}
		LaowuCatAccess acc = (LaowuCatAccess) cat;
		if (LaowuConfig.get().enablePettingSoothe()) {
			acc.laowu$adjustLaowuValue(-10);
			acc.laowu$setGrudgePlayer(null, 0);
		}
		cat.heal(4.0F);
		acc.laowu$startAction(LaowuActionState.VICTORY_GROOM, 32);
		serverLevel.playSound(null, cat.blockPosition(), LaowuSounds.CAT_REST_PURR, SoundSource.NEUTRAL,
			0.95F, (cat.isBaby() ? 1.28F : 0.96F) + cat.getRandom().nextFloat() * 0.12F);
		serverLevel.sendParticles(ParticleTypes.HEART,
			cat.getX(), cat.getEyeY() + 0.25, cat.getZ(), 6, 0.26, 0.18, 0.26, 0.02);
		serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER,
			cat.getX(), cat.getEyeY() + 0.15, cat.getZ(), 6, 0.28, 0.18, 0.28, 0.02);
		if (player instanceof ServerPlayer sp) {
			LaowuAdvancements.grant(sp, "gentle_petting");
			Component name = LaowuCatNames.displayComponent(cat);
			Component tier = Component.translatable(LaowuTemperament.tier(acc.laowu$getLaowuValue()).translationKey());
			sp.sendOverlayMessage(Component.translatable("laowu.pet.catnip_calm", name, tier).withStyle(ChatFormatting.GREEN));
		}
		return InteractionResult.SUCCESS;
	}
}
