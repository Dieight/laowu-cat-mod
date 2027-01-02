package com.laowu.expedition;

import com.laowu.LaowuBlocksAndItems;
import com.laowu.cat.LaowuCatNames;
import com.laowu.cat.LaowuTemperament;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.WrittenBookContent;
import org.jetbrains.annotations.Nullable;

/**
 * Crafts a readable, fully internationalized {@code laowu:expedition_diary} item populated with
 * translatable {@link WrittenBookContent} pages + Lore so every client renders the diary in its
 * own active language (zh_cn, en_us, or custom language packs), including duel records and ConvertTable notes!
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
		return createDiary(catName, laowuValue, terrain, foodDisplayName, outcome, 0, 0, "");
	}

	public static ItemStack createDiary(
		String catName,
		int laowuValue,
		ExpeditionTerrain terrain,
		String foodDisplayName,
		ExpeditionLootGenerator.ExpeditionOutcome outcome,
		int duelWins,
		int duelLosses,
		String lastRivalName
	) {
		return createDiary(
			catName, laowuValue, terrain,
			resolveFoodComponent(null, null, foodDisplayName),
			outcome, duelWins, duelLosses, lastRivalName
		);
	}

	public static ItemStack createDiary(
		String catName,
		int laowuValue,
		ExpeditionTerrain terrain,
		Component foodComponent,
		ExpeditionLootGenerator.ExpeditionOutcome outcome,
		int duelWins,
		int duelLosses,
		String lastRivalName
	) {
		ItemStack stack = new ItemStack(LaowuBlocksAndItems.EXPEDITION_DIARY);
		Component catDisplayComp = LaowuCatNames.renderComponent(catName);
		String safeName = LaowuCatNames.resolveDisplayString(catName);
		if (safeName.isBlank()) {
			safeName = "Laowu";
		}
		String rawTitle = Component.translatable("laowu.diary.title", safeName).getString();
		if (rawTitle.length() > WrittenBookContent.TITLE_MAX_LENGTH) {
			rawTitle = rawTitle.substring(0, WrittenBookContent.TITLE_MAX_LENGTH);
		}

		List<Component> lootLines = new ArrayList<>(outcome.loot().size());
		for (ItemStack drop : outcome.loot()) {
			lootLines.add(Component.empty().append("• ").append(drop.getHoverName()).append(" ×" + drop.getCount()));
		}
		List<Component> rawPages = buildPages(
			catName, laowuValue, terrain, foodComponent,
			outcome.diaryEvents(), lootLines, outcome.foundConvertTableCurio(),
			duelWins, duelLosses, lastRivalName
		);

		List<Filterable<Component>> pages = List.of(
			Filterable.passThrough(rawPages.get(0)),
			Filterable.passThrough(rawPages.get(1))
		);

		WrittenBookContent bookContent = new WrittenBookContent(
			Filterable.passThrough(rawTitle),
			safeName,
			0,
			pages,
			true
		);
		stack.set(DataComponents.WRITTEN_BOOK_CONTENT, bookContent);
		stack.set(DataComponents.CUSTOM_NAME, Component.translatable("laowu.diary.title", catDisplayComp).withStyle(ChatFormatting.GOLD));

		List<Component> lore = new ArrayList<>();
		lore.add(Component.translatable("laowu.diary.lore.dest",
			Component.translatable(terrain.titleTranslationKey()).withStyle(ChatFormatting.AQUA)).withStyle(ChatFormatting.GRAY));
		lore.add(Component.translatable("laowu.diary.lore.hint").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
		stack.set(DataComponents.LORE, new ItemLore(lore));
		return stack;
	}

	/**
	 * Resolves the ration display component so standard/mod foods dynamically follow the reader's
	 * active client language (e.g. {@code item.minecraft.bread} -> "面包" / "Bread"), while preserving
	 * player anvil custom names and legacy literal strings from older saved worlds!
	 */
	public static Component resolveFoodComponent(
		@Nullable String foodItemId,
		@Nullable String customName,
		@Nullable String legacyDisplay
	) {
		if (customName != null && !customName.isBlank()) {
			return Component.literal(customName);
		}
		if (foodItemId != null && !foodItemId.isBlank()) {
			Identifier id = Identifier.tryParse(foodItemId);
			if (id != null) {
				Optional<Item> opt = BuiltInRegistries.ITEM.getOptional(id);
				if (opt.isPresent() && opt.get() != Items.AIR) {
					return Component.translatable(opt.get().getDescriptionId());
				}
				return Component.translatable("item." + id.getNamespace() + "." + id.getPath());
			}
		}
		if (legacyDisplay != null && !legacyDisplay.isBlank()) {
			return Component.literal(legacyDisplay);
		}
		return Component.translatable("laowu.diary.default_food");
	}

	/** Pure component builder for the two localized diary pages (legacy string overload). */
	public static List<Component> buildPages(
		String catName,
		int laowuValue,
		ExpeditionTerrain terrain,
		String foodDisplayName,
		List<String> diaryEvents,
		List<Component> lootLines,
		boolean foundConvertTableCurio,
		int duelWins,
		int duelLosses,
		String lastRivalName
	) {
		return buildPages(
			catName, laowuValue, terrain,
			resolveFoodComponent(null, null, foodDisplayName),
			diaryEvents, lootLines, foundConvertTableCurio,
			duelWins, duelLosses, lastRivalName
		);
	}

	/** Pure component builder for the two localized diary pages (shared with unit tests). */
	public static List<Component> buildPages(
		String catName,
		int laowuValue,
		ExpeditionTerrain terrain,
		Component foodComponent,
		List<String> diaryEvents,
		List<Component> lootLines,
		boolean foundConvertTableCurio,
		int duelWins,
		int duelLosses,
		String lastRivalName
	) {
		Component catDisplayComp = LaowuCatNames.renderComponent(catName);
		LaowuTemperament.Tier tier = LaowuTemperament.tier(laowuValue);
		Component foodComp = foodComponent == null
			? Component.translatable("laowu.diary.default_food")
			: foodComponent;

		MutableComponent page1 = Component.empty()
			.append(Component.translatable("laowu.diary.page1.header")).append("\n")
			.append(Component.translatable("laowu.diary.page1.cat", catDisplayComp)).append("\n")
			.append(Component.translatable("laowu.diary.page1.terrain", Component.translatable(terrain.titleTranslationKey()))).append("\n")
			.append(Component.translatable("laowu.diary.page1.food", foodComp)).append("\n")
			.append(Component.translatable("laowu.diary.page1.temperament", Component.translatable(tier.translationKey()))).append("\n");
		if (duelWins > 0 || duelLosses > 0) {
			if (lastRivalName != null && !lastRivalName.isBlank()) {
				page1.append(Component.translatable("laowu.diary.page1.record_rival",
					duelWins, duelLosses, LaowuCatNames.renderComponent(lastRivalName))).append("\n");
			} else {
				page1.append(Component.translatable("laowu.diary.page1.record", duelWins, duelLosses)).append("\n");
			}
		}
		page1.append("\n");
		for (String ev : diaryEvents) {
			page1.append("· ").append(renderEventComponent(ev)).append("\n");
		}

		MutableComponent page2 = Component.empty()
			.append(Component.translatable("laowu.diary.page2.header")).append("\n\n");
		for (Component line : lootLines) {
			page2.append(line).append("\n");
		}
		if (foundConvertTableCurio) {
			page2.append("\n").append(Component.translatable("laowu.diary.page2.ct_curio"));
		}
		return List.of(page1, page2);
	}

	/**
	 * Renders a stored diary event key (with optional {@code |argKey} translation argument) into a
	 * client-localized {@link Component}, while cleanly preserving legacy/custom literal strings.
	 */
	public static Component renderEventComponent(String raw) {
		if (raw == null || raw.isBlank()) {
			return Component.empty();
		}
		if (raw.startsWith("laowu.")) {
			int sep = raw.indexOf('|');
			if (sep > 0 && sep + 1 < raw.length()) {
				String key = raw.substring(0, sep);
				String arg = raw.substring(sep + 1);
				Component argComp = arg.startsWith("laowu.") ? Component.translatable(arg) : Component.literal(arg);
				return Component.translatable(key, argComp);
			}
			return Component.translatable(raw);
		}
		return Component.literal(raw);
	}
}
