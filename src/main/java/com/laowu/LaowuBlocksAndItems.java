package com.laowu;

import com.laowu.nest.CatNestBlock;
import com.laowu.nest.CatNestBlockEntity;
import com.laowu.nest.CatNestMenu;
import com.laowu.nest.CatNestSyncData;
import com.laowu.nest.ExpeditionDiaryItem;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;

public final class LaowuBlocksAndItems {
	public static final Identifier CAT_NEST_ID = Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, "cat_nest");
	public static final Identifier DIARY_ID = Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, "expedition_diary");

	public static final ResourceKey<Block> CAT_NEST_BLOCK_KEY = ResourceKey.create(Registries.BLOCK, CAT_NEST_ID);
	public static final ResourceKey<Item> CAT_NEST_ITEM_KEY = ResourceKey.create(Registries.ITEM, CAT_NEST_ID);
	public static final ResourceKey<Item> DIARY_ITEM_KEY = ResourceKey.create(Registries.ITEM, DIARY_ID);

	public static final CatNestBlock CAT_NEST = Registry.register(
		BuiltInRegistries.BLOCK,
		CAT_NEST_BLOCK_KEY,
		new CatNestBlock(BlockBehaviour.Properties.of()
			.setId(CAT_NEST_BLOCK_KEY)
			.strength(1.8F, 3.0F)
			.sound(BlockSoundSets.WOOD)
			.noOcclusion())
	);

	public static final Item CAT_NEST_ITEM = Registry.register(
		BuiltInRegistries.ITEM,
		CAT_NEST_ITEM_KEY,
		new BlockItem(CAT_NEST, new Item.Properties().setId(CAT_NEST_ITEM_KEY).useBlockDescriptionPrefix())
	);

	public static final Item EXPEDITION_DIARY = Registry.register(
		BuiltInRegistries.ITEM,
		DIARY_ITEM_KEY,
		new ExpeditionDiaryItem(new Item.Properties().setId(DIARY_ITEM_KEY).stacksTo(1))
	);

	public static final BlockEntityType<CatNestBlockEntity> CAT_NEST_BE = Registry.register(
		BuiltInRegistries.BLOCK_ENTITY_TYPE,
		CAT_NEST_ID,
		FabricBlockEntityTypeBuilder.create(CatNestBlockEntity::new, CAT_NEST).build()
	);

	public static final ExtendedMenuType<CatNestMenu, CatNestSyncData> CAT_NEST_MENU = Registry.register(
		BuiltInRegistries.MENU,
		CAT_NEST_ID,
		new ExtendedMenuType<>(CatNestMenu::new, CatNestSyncData.STREAM_CODEC)
	);

	private LaowuBlocksAndItems() {
	}

	public static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(output -> {
			output.accept(CAT_NEST_ITEM);
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> {
			output.accept(EXPEDITION_DIARY);
		});
	}
}
