package com.laowu.expedition;

import com.laowu.LaowuBlocksAndItems;
import com.laowu.cat.LaowuCatNames;
import com.laowu.cat.LaowuTemperament;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.WrittenBookContent;

/**
 * Crafts a readable {@code laowu:expedition_diary} item populated with WrittenBookContent + Lore
 * summarizing the cat's journey, temperament vibe, roadside encounters, and loot haul.
 */
public final class ExpeditionDiaryBuilder {
	private ExpeditionDiaryBuilder() {
	}

	public static ItemStack createDiary(
		String catName,
		int laowuValue,
		ExpeditionTerrain terrain,
		String foodDisplayName,
		ExpeditionLootGenerator.ExpeditionOutcome outcome
	) {
		ItemStack stack = new ItemStack(LaowuBlocksAndItems.EXPEDITION_DIARY);
		String safeName = LaowuCatNames.resolveDisplayString(catName);
		if (safeName.isBlank()) {
			safeName = "老吴";
		}
		String title = safeName + "的旅途小记";
		if (title.length() > WrittenBookContent.TITLE_MAX_LENGTH) {
			title = title.substring(0, WrittenBookContent.TITLE_MAX_LENGTH);
		}

		LaowuTemperament.Tier tier = LaowuTemperament.tier(laowuValue);
		StringBuilder page1 = new StringBuilder();
		page1.append("【老吴派遣手记】\n");
		page1.append("探险猫猫：").append(safeName).append("\n");
		page1.append("目的地：").append(Component.translatable(terrain.titleTranslationKey()).getString()).append("\n");
		page1.append("携带干粮：").append(foodDisplayName).append("\n");
		page1.append("沿途气场：").append(Component.translatable(tier.translationKey()).getString()).append("\n\n");
		for (String ev : outcome.diaryEvents()) {
			page1.append("· ").append(ev).append("\n");
		}

		StringBuilder page2 = new StringBuilder();
		page2.append("【小包袱收获清单】\n\n");
		for (ItemStack drop : outcome.loot()) {
			page2.append("• ").append(drop.getHoverName().getString()).append(" ×").append(drop.getCount()).append("\n");
		}
		if (outcome.foundConvertTableCurio()) {
			page2.append("\n★ 触发 ConvertTable 雪线共鸣，带回了珍稀生态遗物！");
		}

		List<Filterable<Component>> pages = List.of(
			Filterable.passThrough(Component.literal(page1.toString())),
			Filterable.passThrough(Component.literal(page2.toString()))
		);

		WrittenBookContent bookContent = new WrittenBookContent(
			Filterable.passThrough(title),
			safeName,
			0,
			pages,
			true
		);
		stack.set(DataComponents.WRITTEN_BOOK_CONTENT, bookContent);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal(title).withStyle(ChatFormatting.GOLD));

		List<Component> lore = new ArrayList<>();
		lore.add(Component.literal("目的地：").withStyle(ChatFormatting.GRAY)
			.append(Component.translatable(terrain.titleTranslationKey()).withStyle(ChatFormatting.AQUA)));
		lore.add(Component.literal("右键翻阅完整猫猫旅途见闻").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
		stack.set(DataComponents.LORE, new ItemLore(lore));
		return stack;
	}
}
