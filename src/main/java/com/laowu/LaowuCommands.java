package com.laowu;

import com.laowu.cat.LaowuCatAccess;
import com.laowu.cat.LaowuTemperament;
import com.laowu.config.LaowuConfig;
import com.laowu.nest.CatNestBlockEntity;
import com.laowu.network.LaowuNetworking;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.phys.AABB;

/**
 * Operator/testing commands under {@code /laowu} for verifying hidden Laowu value tiers,
 * triggering hiss/chew/duel showcases, and fast-forwarding nearby cat nest expeditions.
 */
public final class LaowuCommands {
	private LaowuCommands() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			dispatcher.register(Commands.literal("laowu")
				.then(Commands.literal("get").executes(ctx -> {
					ServerPlayer player = ctx.getSource().getPlayerOrException();
					Cat cat = findNearestCat(player, 12.0);
					if (cat == null) {
						ctx.getSource().sendFailure(Component.literal("附近 12 格内没有猫喵。"));
						return 0;
					}
					int val = ((LaowuCatAccess) cat).laowu$getLaowuValue();
					LaowuTemperament.Tier tier = LaowuTemperament.tier(val);
					ctx.getSource().sendSuccess(() -> Component.literal("最近猫猫隐藏老吴值 = " + val + " (")
						.append(Component.translatable(tier.translationKey())).append(")"), false);
					return val;
				}))
				.then(Commands.literal("set")
					.then(Commands.argument("value", IntegerArgument.integer(0, 100))
						.executes(ctx -> {
							ServerPlayer player = ctx.getSource().getPlayerOrException();
							Cat cat = findNearestCat(player, 12.0);
							if (cat == null) {
								ctx.getSource().sendFailure(Component.literal("附近 12 格内没有猫喵。"));
								return 0;
							}
							int val = IntegerArgumentType.getInteger(ctx, "value");
							((LaowuCatAccess) cat).laowu$setLaowuValue(val);
							LaowuTemperament.Tier tier = LaowuTemperament.tier(val);
							ctx.getSource().sendSuccess(() -> Component.literal("已将最近猫猫的老吴值设为 " + val + " (")
								.append(Component.translatable(tier.translationKey())).append(")"), true);
							return val;
						})))
				.then(Commands.literal("hiss").executes(ctx -> {
					ServerPlayer player = ctx.getSource().getPlayerOrException();
					Cat cat = findNearestCat(player, 12.0);
					if (cat == null) {
						ctx.getSource().sendFailure(Component.literal("附近 12 格内没有猫喵。"));
						return 0;
					}
					((LaowuCatAccess) cat).laowu$performHiss(player, true);
					ctx.getSource().sendSuccess(() -> Component.literal("已触发老吴哈气威慑喵！"), false);
					return 1;
				}))
				.then(Commands.literal("chew").executes(ctx -> {
					ServerPlayer player = ctx.getSource().getPlayerOrException();
					Cat cat = findNearestCat(player, 12.0);
					if (cat == null) {
						ctx.getSource().sendFailure(Component.literal("附近 12 格内没有猫喵。"));
						return 0;
					}
					((LaowuCatAccess) cat).laowu$playChewGum(player);
					ctx.getSource().sendSuccess(() -> Component.literal("老吴开始嚼口香糖对峙啦喵！"), false);
					return 1;
				}))
				.then(Commands.literal("slam").executes(ctx -> {
					ServerPlayer player = ctx.getSource().getPlayerOrException();
					Cat cat = findNearestCat(player, 12.0);
					if (cat == null) {
						ctx.getSource().sendFailure(Component.literal("附近 12 格内没有猫喵。"));
						return 0;
					}
					((LaowuCatAccess) cat).laowu$performEarthSlam(player, false);
					ctx.getSource().sendSuccess(() -> Component.literal("老吴使出了「老吴撼地掌」拍地震慑喵！"), false);
					return 1;
				}))
				.then(Commands.literal("standoff").executes(ctx -> {
					ServerPlayer player = ctx.getSource().getPlayerOrException();
					List<Cat> cats = findNearestAdultCats(player, 14.0);
					if (cats.size() < 2) {
						ctx.getSource().sendFailure(Component.literal("附近 14 格内至少需要 2 只成年猫才能开启对峙前摇喵。"));
						return 0;
					}
					Cat a = cats.get(0);
					Cat b = cats.get(1);
					a.setOrderedToSit(false);
					b.setOrderedToSit(false);
					((LaowuCatAccess) a).laowu$startCatDuel(b, true, 160);
					((LaowuCatAccess) b).laowu$startCatDuel(a, true, 160);
					ctx.getSource().sendSuccess(() -> Component.literal("两只基米开始歪头斜眼吴叫对峙前摇啦喵！"), false);
					return 1;
				}))
				.then(Commands.literal("duel").executes(ctx -> {
					ServerPlayer player = ctx.getSource().getPlayerOrException();
					List<Cat> cats = findNearestAdultCats(player, 14.0);
					if (cats.size() < 2) {
						ctx.getSource().sendFailure(Component.literal("附近 14 格内至少需要 2 只猫才能开启基米斗喵。"));
						return 0;
					}
					Cat a = cats.get(0);
					Cat b = cats.get(1);
					a.setOrderedToSit(false);
					b.setOrderedToSit(false);
					((LaowuCatAccess) a).laowu$startCatDuel(b, true);
					((LaowuCatAccess) b).laowu$startCatDuel(a, true);
					LaowuAdvancements.grant(player, "cat_duel");
					ctx.getSource().sendSuccess(() -> Component.literal("基米斗开幕喵！"), false);
					return 1;
				}))
				.then(Commands.literal("finish_nest").executes(ctx -> {
					ServerPlayer player = ctx.getSource().getPlayerOrException();
					BlockPos center = player.blockPosition();
					for (BlockPos pos : BlockPos.betweenClosed(center.offset(-8, -3, -8), center.offset(8, 3, 8))) {
						if (player.level().getBlockEntity(pos) instanceof CatNestBlockEntity nest && nest.forceCompleteNow()) {
							ctx.getSource().sendSuccess(() -> Component.literal("附近猫窝的派遣已立即凯旋结算喵！"), true);
							return 1;
						}
					}
					ctx.getSource().sendFailure(Component.literal("附近 8 格内没有正在外出派遣的猫窝。"));
					return 0;
				}))
				.then(Commands.literal("config")
					.then(Commands.literal("get").executes(ctx -> {
						ctx.getSource().sendSuccess(() -> Component.literal("Laowu Config: " + LaowuConfig.get().formatSummary()), false);
						return 1;
					}))
					.then(Commands.literal("reload")
						.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
						.executes(ctx -> {
							if (!hasConfigWritePermission(ctx.getSource())) {
								ctx.getSource().sendFailure(Component.literal("需要管理员权限才能重载老吴服务端配置。"));
								return 0;
							}
							LaowuConfig.Values reloaded = LaowuConfig.reload();
							LaowuNetworking.broadcastClientConfig(ctx.getSource().getServer());
							ctx.getSource().sendSuccess(() -> Component.literal("已重新加载 config/laowu.json: " + reloaded.formatSummary()), true);
							return 1;
						}))
					.then(Commands.literal("reset")
						.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
						.executes(ctx -> {
							if (!hasConfigWritePermission(ctx.getSource())) {
								ctx.getSource().sendFailure(Component.literal("需要管理员权限才能重置老吴服务端配置。"));
								return 0;
							}
							LaowuConfig.Values reset = LaowuConfig.resetToDefaults();
							LaowuNetworking.broadcastClientConfig(ctx.getSource().getServer());
							ctx.getSource().sendSuccess(() -> Component.literal("已重置 config/laowu.json 为默认值: " + reset.formatSummary()), true);
							return 1;
						}))
					.then(buildConfigSetNode()))
			);
		});
	}

	public static boolean hasConfigWritePermission(CommandSourceStack source) {
		return source != null && CommandPermissionLevels.LEVEL_GAMEMASTERS.check(source.permissions());
	}

	private static LiteralArgumentBuilder<CommandSourceStack> buildConfigSetNode() {
		LiteralArgumentBuilder<CommandSourceStack> setNode = Commands.literal("set")
			.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS));
		for (String key : LaowuConfig.ALL_KEYS) {
			setNode.then(Commands.literal(key)
				.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
				.then(Commands.argument("value", StringArgument.word())
					.executes(ctx -> {
						if (!hasConfigWritePermission(ctx.getSource())) {
							ctx.getSource().sendFailure(Component.literal("需要管理员权限才能修改老吴服务端配置。"));
							return 0;
						}
						String val = StringArgument.getString(ctx, "value");
						Optional<String> err = LaowuConfig.setOption(key, val);
						if (err.isPresent()) {
							ctx.getSource().sendFailure(Component.literal(err.get()));
							return 0;
						}
						LaowuNetworking.broadcastClientConfig(ctx.getSource().getServer());
						ctx.getSource().sendSuccess(() -> Component.literal("已更新 " + key + " -> " + LaowuConfig.get().formatSummary()), true);
						return 1;
					})));
		}
		return setNode;
	}

	private static Cat findNearestCat(ServerPlayer player, double radius) {
		AABB box = player.getBoundingBox().inflate(radius);
		List<Cat> cats = player.level().getEntitiesOfClass(Cat.class, box, Cat::isAlive);
		cats.sort(Comparator.comparingDouble(player::distanceToSqr));
		return cats.isEmpty() ? null : cats.getFirst();
	}

	private static List<Cat> findNearestAdultCats(ServerPlayer player, double radius) {
		AABB box = player.getBoundingBox().inflate(radius);
		List<Cat> cats = player.level().getEntitiesOfClass(Cat.class, box, c -> c.isAlive() && !c.isBaby());
		cats.sort(Comparator.comparingDouble(player::distanceToSqr));
		return cats;
	}
}
