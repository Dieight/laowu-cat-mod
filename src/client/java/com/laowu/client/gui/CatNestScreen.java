package com.laowu.client.gui;

import com.laowu.LaowuMod;
import com.laowu.cat.LaowuCatNames;
import com.laowu.expedition.ConvertTableCompat;
import com.laowu.expedition.ExpeditionTerrain;
import com.laowu.expedition.FoodBonusRegistry;
import com.laowu.expedition.FoodEffect;
import com.laowu.nest.CatNestMenu;
import com.laowu.nest.CatNestSyncData;
import com.laowu.network.LaowuNetworking;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Custom 26.4.1 container screen for the Laowu Cat Nest Expedition terminal.
 */
public final class CatNestScreen extends AbstractContainerScreen<CatNestMenu> {
	private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(LaowuMod.MOD_ID, "textures/gui/cat_nest.png");

	private final List<Button> terrainButtons = new ArrayList<>();
	private Button actionButton;
	private int selectedTerrainId;

	public CatNestScreen(CatNestMenu menu, Inventory playerInventory, Component title) {
		super(menu, playerInventory, title, 248, 216);
		this.selectedTerrainId = menu.getSelectedTerrainId();
		this.titleLabelX = 10;
		this.titleLabelY = 9;
		this.inventoryLabelX = 44;
		this.inventoryLabelY = 123;
	}

	@Override
	protected void init() {
		super.init();
		this.terrainButtons.clear();
		this.selectedTerrainId = this.menu.getSelectedTerrainId();

		ExpeditionTerrain[] terrains = ExpeditionTerrain.values();
		for (int i = 0; i < terrains.length; i++) {
			ExpeditionTerrain terrain = terrains[i];
			int col = i % 2;
			int row = i / 2;
			int bx = this.leftPos + 11 + col * 63;
			int by = this.topPos + 53 + row * 19;
			Button btn = Button.builder(Component.translatable(terrain.titleTranslationKey()), b -> {
				if (!this.menu.isExpeditionActive() && !this.menu.isAwaitingDeparture()) {
					this.selectedTerrainId = terrain.id();
					ClientPlayNetworking.send(new LaowuNetworking.NestActionPayload(
						this.menu.syncData().pos(), LaowuNetworking.ACTION_SELECT_TERRAIN, terrain.id()
					));
				}
			}).bounds(bx, by, 61, 17)
				.tooltip(Component.translatable(terrain.descTranslationKey()))
				.build();
			this.terrainButtons.add(this.addRenderableWidget(btn));
		}

		this.actionButton = this.addRenderableWidget(Button.builder(
			Component.translatable("laowu.nest.btn.dispatch"),
			b -> {
				boolean busy = this.menu.isExpeditionActive() || this.menu.isAwaitingDeparture();
				int action = busy ? LaowuNetworking.ACTION_RECALL : LaowuNetworking.ACTION_DISPATCH;
				String expectedUuid = busy ? "" : this.menu.syncData().targetCatUuid();
				ClientPlayNetworking.send(new LaowuNetworking.NestActionPayload(
					this.menu.syncData().pos(), action, this.selectedTerrainId, expectedUuid
				));
			}
		).bounds(this.leftPos + 198, this.topPos + 36, 39, 18).build());

		// Compact "?" help badge explaining keepsake resonance & grab/toss/bind keybinds right inside the GUI
		Button helpBtn = Button.builder(Component.literal("?"), b -> {})
			.bounds(this.leftPos + 140, this.topPos + 6, 13, 13)
			.tooltip(Component.translatable("laowu.guide.nest_help_tooltip"))
			.build();
		helpBtn.active = true;
		this.addRenderableWidget(helpBtn);

		refreshButtonStates();
	}

	@Override
	protected void containerTick() {
		super.containerTick();
		if (this.menu.isExpeditionActive() || this.menu.isAwaitingDeparture()) {
			this.selectedTerrainId = this.menu.getSelectedTerrainId();
		}
		refreshButtonStates();
	}

	private void refreshButtonStates() {
		boolean busy = this.menu.isExpeditionActive() || this.menu.isAwaitingDeparture();
		CatNestSyncData data = this.menu.syncData();
		for (int i = 0; i < this.terrainButtons.size(); i++) {
			this.terrainButtons.get(i).active = !busy;
		}
		if (this.actionButton != null) {
			if (busy) {
				this.actionButton.setMessage(Component.translatable("laowu.nest.btn.recall"));
				this.actionButton.active = !data.ownedByOtherPlayer();
			} else {
				this.actionButton.setMessage(Component.translatable("laowu.nest.btn.dispatch"));
				boolean hasFood = FoodBonusRegistry.isAcceptedExpeditionFood(this.menu.getFoodStack());
				this.actionButton.active = data.hasCandidateCat() && !data.targetCatUuid().isEmpty() && hasFood;
			}
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		graphics.blit(GuiPipeline.TEXTURED, TEXTURE, this.leftPos, this.topPos, 0.0F, 0.0F,
			this.imageWidth, this.imageHeight, 256, 256);

		CatNestSyncData data = this.menu.syncData();
		ExpeditionTerrain terrain = ExpeditionTerrain.byId(this.selectedTerrainId);

		// Highlight selected terrain button border in bright amber gold
		int idx = terrain.id();
		int col = idx % 2;
		int row = idx / 2;
		int hx = this.leftPos + 10 + col * 63;
		int hy = this.topPos + 52 + row * 19;
		graphics.fill(hx, hy, hx + 63, hy + 19, terrain.accentColor());

		// Progress bar when expedition is active
		boolean busy = this.menu.isExpeditionActive() || this.menu.isAwaitingDeparture();
		if (busy) {
			int barX = this.leftPos + 12;
			int barY = this.topPos + 40;
			int barW = 121;
			graphics.fill(barX, barY, barX + barW, barY + 8, 0xFF5A4E42);
			int total = Math.max(1, this.menu.getTotalTicks());
			int rem = Math.max(0, this.menu.getRemainingTicks());
			float progress = this.menu.isAwaitingDeparture() ? 0.04F : Math.max(0.0F, Math.min(1.0F, 1.0F - rem / (float) total));
			int fillW = Math.round((barW - 2) * progress);
			graphics.fill(barX + 1, barY + 1, barX + 1 + fillW, barY + 7, 0xFFE69B38);
		} else {
			// Subtle divider line inside left card
			graphics.fill(this.leftPos + 12, this.topPos + 48, this.leftPos + 133, this.topPos + 49, 0xFF9A8B78);
		}

		// Tiny live resonance indicator dot next to keepsake slot if resonant
		ItemStack keepsake = this.menu.getKeepsakeStack();
		if (!keepsake.isEmpty() && ConvertTableCompat.isResonantKeepsake(keepsake, terrain)) {
			graphics.fill(this.leftPos + 176, this.topPos + 35, this.leftPos + 194, this.topPos + 36, 0xFF58D4E8);
		}
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor graphics) {
		// Title bar
		graphics.text(this.font, this.title, this.titleLabelX, this.titleLabelY, 0xFF3A2C20, false);

		CatNestSyncData data = this.menu.syncData();
		ExpeditionTerrain terrain = ExpeditionTerrain.byId(this.selectedTerrainId);

		// Compact compat badges on right side of header bar
		int badgeRight = this.imageWidth - 9;
		if (data.convertTableLoaded()) {
			Component ct = Component.literal("CT").withStyle(ChatFormatting.DARK_AQUA);
			int w = this.font.width(ct);
			graphics.text(this.font, ct, badgeRight - w, 9, 0xFF287488, false);
			badgeRight -= w + 5;
		}
		if (data.farmersDelightLoaded()) {
			Component fd = Component.literal("FD").withStyle(ChatFormatting.DARK_GREEN);
			int w = this.font.width(fd);
			graphics.text(this.font, fd, badgeRight - w, 9, 0xFF2F7A32, false);
			badgeRight -= w + 5;
		}
		if (data.clusterSize() >= 2) {
			Component big = Component.translatable("laowu.nest.badge.big_nest");
			int w = this.font.width(big);
			graphics.text(this.font, big, badgeRight - w, 9, 0xFF9E6810, false);
		}

		// Left card: Cat name & hidden-value-derived playful temperament vibe (never raw number!)
		if (data.hasCandidateCat()) {
			String rawName = data.catName().isEmpty()
				? Component.translatable("laowu.default_cat_name").getString()
				: LaowuCatNames.resolveDisplayString(data.catName());
			String vibeStr = data.temperamentKey().isEmpty() ? "" : Component.translatable(data.temperamentKey()).getString();
			String fitVibe = trimToWidth(vibeStr, 62);
			int vw = this.font.width(fitVibe);
			int nameMaxW = Math.max(36, 122 - vw - 4);
			graphics.text(this.font, trimToWidth(rawName, nameMaxW), 12, 27, 0xFF3B2D20, false);
			if (!fitVibe.isEmpty()) {
				graphics.text(this.font, fitVibe, 134 - vw, 27, 0xFF9C4620, false);
			}
		} else if (data.boundKittenCount() > 0) {
			graphics.text(this.font, trimToWidth(Component.translatable("laowu.nest.kitten_nursery_header", data.boundKittenCount()).getString(), 122), 12, 27, 0xFF8C3B7E, false);
		} else if (data.hasBoundAdult() && !data.catName().isEmpty()) {
			String boundName = LaowuCatNames.resolveDisplayString(data.catName());
			graphics.text(this.font, trimToWidth(Component.translatable("laowu.nest.bound_away_header", boundName).getString(), 122), 12, 27, 0xFF8C5220, false);
		} else {
			graphics.text(this.font, trimToWidth(Component.translatable("laowu.nest.no_cat_short").getString(), 122), 12, 27, 0xFF8C3A32, false);
		}

		// Status line / timer below cat header
		boolean busy = this.menu.isExpeditionActive() || this.menu.isAwaitingDeparture();
		if (busy) {
			if (this.menu.isAwaitingDeparture()) {
				graphics.text(this.font, trimToWidth(Component.translatable("laowu.nest.status.departing").getString(), 116), 14, 40, 0xFFFFF8E8, true);
			} else {
				int sec = Math.max(0, (this.menu.getRemainingTicks() + 19) / 20);
				String timeStr = String.format("%d:%02d", sec / 60, sec % 60);
				graphics.text(this.font, trimToWidth(Component.translatable("laowu.nest.status.away", timeStr).getString(), 116), 14, 40, 0xFFFFF8E8, true);
			}
		} else if (data.boundKittenCount() > 0) {
			graphics.text(this.font, trimToWidth(Component.translatable("laowu.nest.status.kitten_nursery").getString(), 122), 12, 38, 0xFF7B4874, false);
		} else if (data.hasBoundAdult() && !data.hasCandidateCat()) {
			String key = data.ownedByOtherPlayer()
				? "laowu.nest.status.other_owner"
				: "laowu.nest.status.bound_unavailable";
			graphics.text(this.font, trimToWidth(Component.translatable(key).getString(), 122), 12, 38, 0xFF7A5636, false);
		} else if (!data.hasCandidateCat()) {
			graphics.text(this.font, trimToWidth(Component.translatable("laowu.nest.status.empty_nest").getString(), 122), 12, 38, 0xFF6B5D50, false);
		} else {
			String readyLine = (data.duelWins() > 0 || data.duelLosses() > 0)
				? Component.translatable("laowu.nest.status.ready_record", data.duelWins(), data.duelLosses()).getString()
				: Component.translatable("laowu.nest.status.ready").getString();
			graphics.text(this.font, trimToWidth(readyLine, 122), 12, 38, 0xFF5A4A3A, false);
		}

		// Footer inside left card: terrain trait / ConvertTable landform note
		String footerKey = terrain.hasConvertTableBiosphere() && data.convertTableLoaded()
			? "laowu.nest.ct_linked." + terrain.convertTableLandform()
			: terrain.descTranslationKey();
		Component footer = Component.translatable(footerKey);
		graphics.text(this.font, trimToWidth(footer.getString(), 122), 12, 113, 0xFF4F4032, false);

		// Right card slot headers centered cleanly above each 18px slot
		String foodLbl = Component.translatable("laowu.nest.slot.food").getString();
		String keepLbl = Component.translatable("laowu.nest.slot.keepsake").getString();
		graphics.text(this.font, foodLbl, 161 - this.font.width(foodLbl) / 2, 26, 0xFF4A3B2D, false);
		graphics.text(this.font, keepLbl, 185 - this.font.width(keepLbl) / 2, 26, 0xFF4A3B2D, false);

		// Compact live food buff stats in the right sidebar next to 3x3 loot slots (x = 208..239)
		int pending = this.menu.getPendingLootCount();
		FoodEffect food = FoodBonusRegistry.resolve(this.menu.getFoodStack());
		if (food.isValid()) {
			int speedPct = Math.round((1.0F - food.durationMultiplier()) * 100.0F);
			String speedTxt = (speedPct >= 0 ? "-" : "+") + Math.abs(speedPct) + "%";
			graphics.text(this.font, speedTxt, 209, 65, 0xFF286E34, false);
			graphics.text(this.font, "+" + food.effectiveBonusRolls(terrain) + "x", 209, 77, 0xFF3E4C8A, false);
			int rarePct = Math.round(food.effectiveRareBonus(terrain) * 100.0F);
			graphics.text(this.font, "+" + rarePct + "%", 209, 89, 0xFF9C5418, false);
			if (pending > 0) {
				graphics.text(this.font, "+" + pending + "!", 209, 102, 0xFF8C4618, false);
			} else if (food.provokeFood()) {
				graphics.text(this.font, "XM!", 209, 102, 0xFFB82828, false);
			} else if (food.favoredTerrain() == terrain) {
				graphics.text(this.font, Component.translatable("laowu.nest.badge.favored"), 209, 102, 0xFF9E6810, false);
			} else if (food.farmersDelightSpecial()) {
				graphics.text(this.font, Component.translatable("laowu.nest.badge.delight"), 209, 102, 0xFF2E7838, false);
			}
		} else if (pending > 0) {
			graphics.text(this.font, trimToWidth(Component.translatable("laowu.nest.sidebar.pending").getString(), 29), 209, 74, 0xFF8C4618, false);
			graphics.text(this.font, "+" + pending, 209, 86, 0xFF8C4618, false);
		} else {
			graphics.text(this.font, trimToWidth(Component.translatable("laowu.nest.sidebar.empty1").getString(), 29), 209, 74, 0xFF7A6D5E, false);
			graphics.text(this.font, trimToWidth(Component.translatable("laowu.nest.sidebar.empty2").getString(), 29), 209, 86, 0xFF7A6D5E, false);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		int mx = graphics.mouseX();
		int my = graphics.mouseY();
		int relX = mx - this.leftPos;
		int relY = my - this.topPos;
		ExpeditionTerrain terrain = ExpeditionTerrain.byId(this.selectedTerrainId);

		// Hovering Keepsake label (always) or empty Keepsake slot -> clear in-game Keepsake tutorial tooltip!
		boolean onKeepsakeLabel = relX >= 172 && relX <= 198 && relY >= 24 && relY <= 36;
		boolean onEmptyKeepsakeSlot = relX >= 176 && relX <= 194 && relY >= 36 && relY <= 54
			&& this.menu.getKeepsakeStack().isEmpty();
		if (onKeepsakeLabel || onEmptyKeepsakeSlot) {
			List<Component> lines = new ArrayList<>();
			lines.add(Component.translatable("laowu.guide.keepsake.title").withStyle(ChatFormatting.AQUA));
			lines.add(Component.translatable("laowu.guide.keepsake.line1").withStyle(ChatFormatting.GRAY));
			lines.add(Component.translatable("laowu.guide.keepsake.line2").withStyle(ChatFormatting.GRAY));
			lines.add(Component.translatable("laowu.guide.keepsake.examples." + terrain.key()).withStyle(ChatFormatting.YELLOW));
			ItemStack keepsake = this.menu.getKeepsakeStack();
			if (!keepsake.isEmpty()) {
				if (ConvertTableCompat.isResonantKeepsake(keepsake, terrain)) {
					lines.add(Component.translatable("laowu.guide.keepsake.active",
						Component.translatable(terrain.titleTranslationKey())).withStyle(ChatFormatting.GREEN));
				} else {
					lines.add(Component.translatable("laowu.guide.keepsake.inactive").withStyle(ChatFormatting.DARK_GRAY));
				}
			}
			graphics.setComponentTooltipForNextFrame(this.font, lines, mx, my);
			return;
		}

		// Hovering Food label (always) or empty Food slot -> clear ration guide tooltip!
		boolean onFoodLabel = relX >= 148 && relX <= 172 && relY >= 24 && relY <= 36;
		boolean onEmptyFoodSlot = relX >= 152 && relX <= 170 && relY >= 36 && relY <= 54
			&& this.menu.getFoodStack().isEmpty();
		if (onFoodLabel || onEmptyFoodSlot) {
			List<Component> lines = List.of(
				Component.translatable("laowu.guide.food.title").withStyle(ChatFormatting.GOLD),
				Component.translatable("laowu.guide.food.line1").withStyle(ChatFormatting.GRAY),
				Component.translatable("laowu.guide.food.line2").withStyle(ChatFormatting.YELLOW)
			);
			graphics.setComponentTooltipForNextFrame(this.font, lines, mx, my);
		}
	}

	private String trimToWidth(String text, int maxWidth) {
		if (this.font.width(text) <= maxWidth) {
			return text;
		}
		String ellipsis = "…";
		String trimmed = text;
		while (trimmed.length() > 1 && this.font.width(trimmed + ellipsis) > maxWidth) {
			trimmed = trimmed.substring(0, trimmed.length() - 1);
		}
		return trimmed + ellipsis;
	}
}
