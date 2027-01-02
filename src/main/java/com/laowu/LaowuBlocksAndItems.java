package com.laowu;

import com.laowu.board.DispatchBoardBlock;
import com.laowu.board.DispatchBoardBlockEntity;
import com.laowu.board.DispatchBoardMenu;
import com.laowu.board.DispatchBoardSyncData;
import com.laowu.item.CatTeaserItem;
import com.laowu.item.CatnipTreatItem;
import com.laowu.item.ElderWhisperItem;
import com.laowu.nest.CatNestBlock;
import com.laowu.nest.CatNestBlockEntity;
import com.laowu.nest.CatNestMenu;
import com.laowu.nest.CatNestSyncData;
import com.laowu.nest.ExpeditionDiaryItem;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;

public final class LaowuBlocksAndItems {
	public static final Identifier CAT_NEST_ID = Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, "cat_nest");
	public static final Identifier DIARY_ID = Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, "expedition_diary");
	public static final Identifier ELDER_WHISPER_ID = Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, "elder_whisper");
	public static final Identifier DISPATCH_BOARD_ID = Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, "dispatch_board");
	public static final Identifier CAT_TEASER_ID = Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, "cat_teaser");
	public static final Identifier CATNIP_TREAT_ID = Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, "catnip_treat");

	public static final ResourceKey<Block> CAT_NEST_BLOCK_KEY = ResourceKey.create(Registries.BLOCK, CAT_NEST_ID);
	public static final ResourceKey<Item> CAT_NEST_ITEM_KEY = ResourceKey.create(Registries.ITEM, CAT_NEST_ID);
	public static final ResourceKey<Item> DIARY_ITEM_KEY = ResourceKey.create(Registries.ITEM, DIARY_ID);
	public static final ResourceKey<Item> ELDER_WHISPER_ITEM_KEY = ResourceKey.create(Registries.ITEM, ELDER_WHISPER_ID);
	public static final ResourceKey<Block> DISPATCH_BOARD_BLOCK_KEY = ResourceKey.create(Registries.BLOCK, DISPATCH_BOARD_ID);
	public static final ResourceKey<Item> DISPATCH_BOARD_ITEM_KEY = ResourceKey.create(Registries.ITEM, DISPATCH_BOARD_ID);
	public static final ResourceKey<Item> CAT_TEASER_ITEM_KEY = ResourceKey.create(Registries.ITEM, CAT_TEASER_ID);
	public static final ResourceKey<Item> CATNIP_TREAT_ITEM_KEY = ResourceKey.create(Registries.ITEM, CATNIP_TREAT_ID);

	public static final CatNestBlock CAT_NEST = Registry.register(
		BuiltInRegistries.BLOCK,
		CAT_NEST_BLOCK_KEY,
		new CatNestBlock(BlockBehaviour.Properties.of()
			.setId(CAT_NEST_BLOCK_KEY)
			.strength(1.8F, 3.0F)
			.sound(BlockSoundSets.WOOD)
			.forceSolidOff()
			.noOcclusion())
	);

	public static final Item CAT_NEST_ITEM = Registry.register(
		BuiltInRegistries.ITEM,
		CAT_NEST_ITEM_KEY,
		new BlockItem(CAT_NEST, new Item.Properties().setId(CAT_NEST_ITEM_KEY).useBlockDescriptionPrefix()) {
			@Override
			public void appendHoverText(
				ItemStack stack, TooltipContext ctx, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag
			) {
				tooltip.accept(Component.translatable("laowu.tooltip.cat_nest.1").withStyle(ChatFormatting.GRAY));
				tooltip.accept(Component.translatable("laowu.tooltip.cat_nest.2").withStyle(ChatFormatting.AQUA));
				tooltip.accept(Component.translatable("laowu.tooltip.cat_nest.3").withStyle(ChatFormatting.YELLOW));
			}
		}
	);

	public static final DispatchBoardBlock DISPATCH_BOARD = Registry.register(
		BuiltInRegistries.BLOCK,
		DISPATCH_BOARD_BLOCK_KEY,
		new DispatchBoardBlock(BlockBehaviour.Properties.of()
			.setId(DISPATCH_BOARD_BLOCK_KEY)
			.strength(1.6F, 3.0F)
			.sound(BlockSoundSets.WOOD)
			.noCollision()
			.noOcclusion())
	);

	public static final Item DISPATCH_BOARD_ITEM = Registry.register(
		BuiltInRegistries.ITEM,
		DISPATCH_BOARD_ITEM_KEY,
		new BlockItem(DISPATCH_BOARD, new Item.Properties().setId(DISPATCH_BOARD_ITEM_KEY).useBlockDescriptionPrefix()) {
			@Override
			public void appendHoverText(
				ItemStack stack, TooltipContext ctx, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag
			) {
				tooltip.accept(Component.translatable("laowu.tooltip.dispatch_board.1").withStyle(ChatFormatting.GRAY));
				tooltip.accept(Component.translatable("laowu.tooltip.dispatch_board.2").withStyle(ChatFormatting.YELLOW));
			}
		}
	);

	public static final Item EXPEDITION_DIARY = Registry.register(
		BuiltInRegistries.ITEM,
		DIARY_ITEM_KEY,
		new ExpeditionDiaryItem(new Item.Properties().setId(DIARY_ITEM_KEY).stacksTo(1))
	);

	public static final Item ELDER_WHISPER = Registry.register(
		BuiltInRegistries.ITEM,
		ELDER_WHISPER_ITEM_KEY,
		new ElderWhisperItem(new Item.Properties().setId(ELDER_WHISPER_ITEM_KEY).stacksTo(1))
	);

	public static final Item CAT_TEASER = Registry.register(
		BuiltInRegistries.ITEM,
		CAT_TEASER_ITEM_KEY,
		new CatTeaserItem(new Item.Properties().setId(CAT_TEASER_ITEM_KEY).stacksTo(1))
	);

	public static final Item CATNIP_TREAT = Registry.register(
		BuiltInRegistries.ITEM,
		CATNIP_TREAT_ITEM_KEY,
		new CatnipTreatItem(new Item.Properties().setId(CATNIP_TREAT_ITEM_KEY).stacksTo(64))
	);

	public static final BlockEntityType<CatNestBlockEntity> CAT_NEST_BE = Registry.register(
		BuiltInRegistries.BLOCK_ENTITY_TYPE,
		CAT_NEST_ID,
		FabricBlockEntityTypeBuilder.create(CatNestBlockEntity::new, CAT_NEST).build()
	);

	public static final BlockEntityType<DispatchBoardBlockEntity> DISPATCH_BOARD_BE = Registry.register(
		BuiltInRegistries.BLOCK_ENTITY_TYPE,
		DISPATCH_BOARD_ID,
		FabricBlockEntityTypeBuilder.create(DispatchBoardBlockEntity::new, DISPATCH_BOARD).build()
	);

	public static final ExtendedMenuType<CatNestMenu, CatNestSyncData> CAT_NEST_MENU = Registry.register(
		BuiltInRegistries.MENU,
		CAT_NEST_ID,
		new ExtendedMenuType<>(CatNestMenu::new, CatNestSyncData.STREAM_CODEC)
	);

	public static final ExtendedMenuType<DispatchBoardMenu, DispatchBoardSyncData> DISPATCH_BOARD_MENU = Registry.register(
		BuiltInRegistries.MENU,
		DISPATCH_BOARD_ID,
		new ExtendedMenuType<>(DispatchBoardMenu::new, DispatchBoardSyncData.STREAM_CODEC)
	);

	private LaowuBlocksAndItems() {
	}

	public static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(output -> {
			output.accept(CAT_NEST_ITEM);
			output.accept(DISPATCH_BOARD_ITEM);
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> {
			output.accept(EXPEDITION_DIARY);
			output.accept(ELDER_WHISPER);
			output.accept(CAT_TEASER);
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(output -> {
			output.accept(CATNIP_TREAT);
		});
	}
}
