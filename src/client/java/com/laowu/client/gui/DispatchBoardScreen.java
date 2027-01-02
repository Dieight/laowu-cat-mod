package com.laowu.client.gui;

import com.laowu.board.BoardNestEntry;
import com.laowu.board.DispatchBoardMenu;
import com.laowu.cat.LaowuCatNames;
import com.laowu.expedition.ExpeditionDiaryBuilder;
import com.laowu.expedition.ExpeditionTerrain;
import com.laowu.network.LaowuNetworking;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Expandable Unified Dispatch Board management panel (老吴统一派遣看板详情界面):
 * - Left pane: list of all linked Cat Nests with live status pills and pagination
 * - Right pane: detailed card for the selected nest (cat name, temperament, HP bar, food/loot counts,
 *   coordinates, terrain selector, remote Dispatch / Recall, Unbind, and latest diary summary)
 */
public final class DispatchBoardScreen extends AbstractContainerScreen<DispatchBoardMenu> {
	private static final int PAGE_SIZE = 6;

	private final List<Button> listButtons = new ArrayList<>();
	private final List<Button> terrainButtons = new ArrayList<>();
	private Button dispatchOrRecallBtn;
	private Button unbindBtn;
	private Button prevPageBtn;
	private Button nextPageBtn;
	private Button batchDispatchBtn;
	private Button batchRecallBtn;

	private int pageIndex;
	private int selectedIndex;
	private int selectedTerrainId;

	public DispatchBoardScreen(DispatchBoardMenu menu, Inventory playerInventory, Component title) {
		super(menu, playerInventory, title, 256, 220);
		this.titleLabelX = 10;
		this.titleLabelY = 8;
	}

	@Override
	protected void init() {
		super.init();
		this.listButtons.clear();
		this.terrainButtons.clear();

		// Top bar actions: Scan nearby Cat Nests (32 blocks) & Refresh
		this.addRenderableWidget(Button.builder(Component.translatable("laowu.board.btn.scan"), b ->
			sendBoardAction(BlockPos.ZERO, LaowuNetworking.BOARD_SCAN_NEARBY, 0)
		).bounds(this.leftPos + 148, this.topPos + 6, 60, 14).build());

		this.addRenderableWidget(Button.builder(Component.translatable("laowu.board.btn.refresh"), b ->
			sendBoardAction(BlockPos.ZERO, LaowuNetworking.BOARD_REFRESH, 0)
		).bounds(this.leftPos + 211, this.topPos + 6, 36, 14).build());

		// Left list row selector buttons (6 per page)
		for (int i = 0; i < PAGE_SIZE; i++) {
			final int slotInPage = i;
			Button rowBtn = Button.builder(Component.empty(), b -> {
				int idx = this.pageIndex * PAGE_SIZE + slotInPage;
				List<BoardNestEntry> entries = this.menu.syncData().entries();
				if (idx >= 0 && idx < entries.size()) {
					this.selectedIndex = idx;
					this.selectedTerrainId = entries.get(idx).terrainId();
					refreshWidgets();
				}
			}).bounds(this.leftPos + 8, this.topPos + 26 + i * 24, 102, 22).build();
			this.listButtons.add(this.addRenderableWidget(rowBtn));
		}

		// Pagination controls below list
		this.prevPageBtn = this.addRenderableWidget(Button.builder(Component.literal("<"), b -> {
			if (this.pageIndex > 0) {
				this.pageIndex--;
				refreshWidgets();
			}
		}).bounds(this.leftPos + 8, this.topPos + 172, 22, 16).build());

		this.nextPageBtn = this.addRenderableWidget(Button.builder(Component.literal(">"), b -> {
			int totalPages = Math.max(1, (this.menu.syncData().entries().size() + PAGE_SIZE - 1) / PAGE_SIZE);
			if (this.pageIndex + 1 < totalPages) {
				this.pageIndex++;
				refreshWidgets();
			}
		}).bounds(this.leftPos + 88, this.topPos + 172, 22, 16).build());

		// Batch Dispatch & Batch Recall controls for one-click multi-cat management
		this.batchDispatchBtn = this.addRenderableWidget(Button.builder(
			Component.translatable("laowu.board.btn.batch_dispatch"),
			b -> sendBoardAction(BlockPos.ZERO, LaowuNetworking.BOARD_BATCH_DISPATCH, 0)
		).bounds(this.leftPos + 8, this.topPos + 192, 50, 16).build());

		this.batchRecallBtn = this.addRenderableWidget(Button.builder(
			Component.translatable("laowu.board.btn.batch_recall"),
			b -> sendBoardAction(BlockPos.ZERO, LaowuNetworking.BOARD_BATCH_RECALL, 0)
		).bounds(this.leftPos + 60, this.topPos + 192, 50, 16).build());

		// Right detail pane: 6 terrain buttons (2 columns x 3 rows)
		ExpeditionTerrain[] terrains = ExpeditionTerrain.values();
		for (int i = 0; i < terrains.length; i++) {
			ExpeditionTerrain t = terrains[i];
			int col = i % 2;
			int row = i / 2;
			Button tb = Button.builder(Component.translatable(t.titleTranslationKey()), b -> {
				BoardNestEntry sel = currentSelected();
				if (sel != null && !sel.isExpeditionBusy()) {
					this.selectedTerrainId = t.id();
					sendBoardAction(sel.nestPos(), LaowuNetworking.BOARD_REMOTE_TERRAIN, t.id());
				}
			}).bounds(this.leftPos + 120 + col * 64, this.topPos + 96 + row * 18, 62, 16).build();
			this.terrainButtons.add(this.addRenderableWidget(tb));
		}

		// Right detail pane: Remote Dispatch / Recall & Unbind buttons
		this.dispatchOrRecallBtn = this.addRenderableWidget(Button.builder(
			Component.translatable("laowu.nest.btn.dispatch"),
			b -> {
				BoardNestEntry sel = currentSelected();
				if (sel != null) {
					boolean busy = sel.isExpeditionBusy();
					int act = busy
						? LaowuNetworking.BOARD_REMOTE_RECALL
						: LaowuNetworking.BOARD_REMOTE_DISPATCH;
					sendBoardAction(sel.nestPos(), act, this.selectedTerrainId, busy ? "" : sel.targetCatUuid());
				}
			}
		).bounds(this.leftPos + 120, this.topPos + 153, 74, 18).build());

		this.unbindBtn = this.addRenderableWidget(Button.builder(
			Component.translatable("laowu.board.btn.unbind"),
			b -> {
				BoardNestEntry sel = currentSelected();
				if (sel != null) {
					sendBoardAction(sel.nestPos(), LaowuNetworking.BOARD_UNBIND_NEST, 0);
				}
			}
		).bounds(this.leftPos + 198, this.topPos + 153, 48, 18).build());

		syncSelectionBounds();
		refreshWidgets();
	}

	@Override
	protected void containerTick() {
		super.containerTick();
		syncSelectionBounds();
		refreshWidgets();
	}

	private void syncSelectionBounds() {
		List<BoardNestEntry> entries = this.menu.syncData().entries();
		if (entries.isEmpty()) {
			this.selectedIndex = 0;
			this.pageIndex = 0;
			return;
		}
		if (this.selectedIndex >= entries.size()) {
			this.selectedIndex = entries.size() - 1;
		}
		BoardNestEntry cur = entries.get(this.selectedIndex);
		this.selectedTerrainId = cur.terrainId();
	}

	private void refreshWidgets() {
		List<BoardNestEntry> entries = this.menu.syncData().entries();
		int totalPages = Math.max(1, (entries.size() + PAGE_SIZE - 1) / PAGE_SIZE);
		if (this.pageIndex >= totalPages) {
			this.pageIndex = totalPages - 1;
		}

		for (int i = 0; i < this.listButtons.size(); i++) {
			int idx = this.pageIndex * PAGE_SIZE + i;
			Button btn = this.listButtons.get(i);
			if (idx < entries.size()) {
				BoardNestEntry e = entries.get(idx);
				String nm = displayEntryName(e);
				btn.setVisible(true);
				btn.active = true;
				btn.setMessage(Component.literal(trim(nm + " · " + shortStatus(e), 94)));
			} else {
				btn.setVisible(false);
			}
		}

		this.prevPageBtn.active = this.pageIndex > 0;
		this.nextPageBtn.active = this.pageIndex + 1 < totalPages;

		boolean anyBatchDispatch = false;
		boolean anyBatchRecall = false;
		for (BoardNestEntry e : entries) {
			if (!e.ownedByOtherPlayer()) {
				if (e.isExpeditionBusy()) {
					anyBatchRecall = true;
				} else if (e.dispatchable() && e.foodValid() && !e.targetCatUuid().isEmpty()) {
					anyBatchDispatch = true;
				}
			}
		}
		this.batchDispatchBtn.active = anyBatchDispatch;
		this.batchRecallBtn.active = anyBatchRecall;

		BoardNestEntry sel = currentSelected();
		boolean usable = sel != null && sel.statusCode() != BoardNestEntry.STATUS_UNLOADED
			&& sel.statusCode() != BoardNestEntry.STATUS_MISSING;
		boolean busy = sel != null && sel.isExpeditionBusy();
		for (Button tb : this.terrainButtons) {
			tb.setVisible(sel != null);
			tb.active = usable && !busy && !sel.ownedByOtherPlayer();
		}
		this.dispatchOrRecallBtn.setVisible(sel != null);
		this.unbindBtn.setVisible(sel != null);
		if (sel != null) {
			if (busy) {
				this.dispatchOrRecallBtn.setMessage(Component.translatable("laowu.nest.btn.recall"));
				this.dispatchOrRecallBtn.active = usable && !sel.ownedByOtherPlayer();
			} else {
				this.dispatchOrRecallBtn.setMessage(Component.translatable("laowu.nest.btn.dispatch"));
				this.dispatchOrRecallBtn.active = usable && sel.foodValid() && sel.dispatchable()
					&& !sel.targetCatUuid().isEmpty();
			}
		}
	}

	private BoardNestEntry currentSelected() {
		List<BoardNestEntry> entries = this.menu.syncData().entries();
		if (entries.isEmpty() || this.selectedIndex < 0 || this.selectedIndex >= entries.size()) {
			return null;
		}
		return entries.get(this.selectedIndex);
	}

	private void sendBoardAction(BlockPos nestPos, int action, int value) {
		sendBoardAction(nestPos, action, value, "");
	}

	private void sendBoardAction(BlockPos nestPos, int action, int value, String expectedCatUuid) {
		ClientPlayNetworking.send(new LaowuNetworking.BoardActionPayload(
			this.menu.syncData().boardPos(), nestPos, action, value, expectedCatUuid
		));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		int x = this.leftPos;
		int y = this.topPos;

		// Warm oak outer frame & cozy parchment interior (clean procedural pixel-crisp UI!)
		graphics.fill(x, y, x + this.imageWidth, y + this.imageHeight, 0xFF5A3D28);
		graphics.fill(x + 2, y + 2, x + this.imageWidth - 2, y + this.imageHeight - 2, 0xFF8B6343);
		graphics.fill(x + 4, y + 22, x + this.imageWidth - 4, y + this.imageHeight - 4, 0xFFEADBC4);
		// Left list card & right detail card
		graphics.fill(x + 6, y + 24, x + 112, y + 212, 0xFFDFCCA9);
		graphics.fill(x + 116, y + 24, x + 250, y + 212, 0xFFF2E6D2);

		// Highlight currently selected list row & terrain button
		BoardNestEntry sel = currentSelected();
		if (sel != null) {
			int rel = this.selectedIndex - this.pageIndex * PAGE_SIZE;
			if (rel >= 0 && rel < PAGE_SIZE) {
				graphics.fill(x + 7, y + 25 + rel * 24, x + 111, y + 49 + rel * 24, 0xFFD99636);
			}
			int tIdx = ExpeditionTerrain.byId(this.selectedTerrainId).id();
			int col = tIdx % 2;
			int row = tIdx / 2;
			graphics.fill(x + 119 + col * 64, y + 95 + row * 18, x + 183 + col * 64, y + 113 + row * 18,
				ExpeditionTerrain.byId(this.selectedTerrainId).accentColor());

			// Status accent strip at top of detail card
			graphics.fill(x + 116, y + 24, x + 250, y + 27, sel.statusColorArgb());

			// HP bar when cat health is known
			if (sel.catMaxHealth() > 0.0F) {
				int bx = x + 120;
				int by = y + 56;
				int bw = 126;
				graphics.fill(bx, by, bx + bw, by + 11, 0xFF5A4A3E);
				float ratio = Math.max(0.0F, Math.min(1.0F, sel.catHealth() / sel.catMaxHealth()));
				int hpColor = ratio > 0.5F ? 0xFF4CAF50 : (ratio > 0.25F ? 0xFFE5A020 : 0xFFD64545);
				graphics.fill(bx + 1, by + 1, bx + 1 + Math.round((bw - 2) * ratio), by + 10, hpColor);
			}
		}
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor graphics) {
		graphics.text(this.font, this.title, this.titleLabelX, this.titleLabelY, 0xFFFFF4DE, true);

		List<BoardNestEntry> entries = this.menu.syncData().entries();
		int totalPages = Math.max(1, (entries.size() + PAGE_SIZE - 1) / PAGE_SIZE);
		String pageTxt = (this.pageIndex + 1) + "/" + totalPages;
		graphics.text(this.font, pageTxt, 59 - this.font.width(pageTxt) / 2, 176, 0xFF4A3728, false);

		BoardNestEntry sel = currentSelected();
		if (sel == null) {
			graphics.text(this.font, trim(Component.translatable("laowu.board.empty_detail1").getString(), 126), 122, 60, 0xFF6B5846, false);
			graphics.text(this.font, trim(Component.translatable("laowu.board.empty_detail2").getString(), 126), 122, 76, 0xFF7D6956, false);
			return;
		}

		String name = displayEntryName(sel);
		String vibe = sel.temperamentKey().isEmpty() ? "" : Component.translatable(sel.temperamentKey()).getString();
		int vw = this.font.width(vibe);
		graphics.text(this.font, trim(name, Math.max(40, 124 - vw - 4)), 120, 31, 0xFF3A281A, false);
		if (!vibe.isEmpty()) {
			graphics.text(this.font, vibe, 246 - vw, 31, 0xFF9C4620, false);
		}

		// Status & coordinates
		String statusLine = shortStatus(sel) + "  (" + sel.nestPos().getX() + "," + sel.nestPos().getY() + "," + sel.nestPos().getZ() + ")";
		graphics.text(this.font, trim(statusLine, 126), 120, 44, sel.statusColorArgb(), false);

		// HP label or expedition timer
		if (sel.isExpeditionBusy()) {
			String awayTxt = Component.translatable("laowu.nest.status.away", sel.shortTimerText()).getString();
			graphics.text(this.font, trim(awayTxt, 126), 120, 58, 0xFFB06410, false);
		} else if (sel.catMaxHealth() > 0.0F) {
			String hpTxt = String.format("HP %.0f/%.0f", sel.catHealth(), sel.catMaxHealth());
			graphics.text(this.font, hpTxt, 123, 58, 0xFFFFFFFF, true);
		}

		// Food & Loot counters
		String counts = Component.translatable("laowu.board.counts",
			sel.foodCount(), sel.lootSlotCount(), sel.pendingLootCount()).getString();
		graphics.text(this.font, trim(counts, 126), 120, 71, 0xFF4F3E30, false);

		// Binding status
		String bindNote;
		int bindColor;
		if (sel.boundKittenCount() > 0) {
			bindNote = Component.translatable("laowu.board.bound_kittens", sel.boundKittenCount()).getString();
			bindColor = 0xFF8C3B7E;
		} else if (sel.boundCat()) {
			if (sel.ownedByOtherPlayer()) {
				bindNote = Component.translatable("laowu.board.bound_other_owner").getString();
				bindColor = 0xFF9C4A3A;
			} else {
				bindNote = Component.translatable(sel.dispatchable() || sel.isExpeditionBusy()
					? "laowu.board.bound_yes"
					: "laowu.board.bound_far").getString();
				bindColor = sel.dispatchable() || sel.isExpeditionBusy() ? 0xFF2D6E34 : 0xFF9C5E1A;
			}
		} else if (sel.dispatchable()) {
			bindNote = Component.translatable("laowu.board.bound_no").getString();
			bindColor = 0xFF826A54;
		} else {
			bindNote = Component.translatable("laowu.board.empty_nest_note").getString();
			bindColor = 0xFF7D746B;
		}
		graphics.text(this.font, trim(bindNote, 126), 120, 82, bindColor, false);

		// Compact duel tally & connected large-nest bonus readout above diary snippet
		StringBuilder meta = new StringBuilder();
		if (sel.duelWins() > 0 || sel.duelLosses() > 0) {
			meta.append(Component.translatable("laowu.board.duel_record", sel.duelWins(), sel.duelLosses()).getString());
		}
		if (sel.clusterSize() >= 2) {
			if (!meta.isEmpty()) meta.append(" · ");
			meta.append(Component.translatable("laowu.board.big_nest_bonus", sel.clusterSize()).getString());
		}
		if (!meta.isEmpty()) {
			graphics.text(this.font, trim(meta.toString(), 126), 120, 176, 0xFF8C5320, false);
		}

		// Latest diary snippet at bottom of right card (client-localized!)
		String diary = sel.lastDiarySummary().isEmpty()
			? Component.translatable("laowu.board.no_diary").getString()
			: ExpeditionDiaryBuilder.renderEventComponent(sel.lastDiarySummary()).getString();
		graphics.text(this.font, trim(diary, 126), 120, 192, 0xFF5A4838, false);
	}

	private static String displayEntryName(BoardNestEntry e) {
		if (!e.catName().isEmpty()) {
			return LaowuCatNames.resolveDisplayString(e.catName());
		}
		if (e.boundKittenCount() > 0) {
			return Component.translatable("laowu.board.kitten_nest_name", e.boundKittenCount()).getString();
		}
		return Component.translatable("laowu.board.unnamed_nest").getString();
	}

	private static String shortStatus(BoardNestEntry e) {
		return switch (e.statusCode()) {
			case BoardNestEntry.STATUS_DEPARTING -> Component.translatable("laowu.board.st.departing").getString();
			case BoardNestEntry.STATUS_AWAY -> e.shortTimerText();
			case BoardNestEntry.STATUS_READY -> Component.translatable("laowu.board.st.ready").getString();
			case BoardNestEntry.STATUS_RESTING -> Component.translatable("laowu.board.st.resting").getString();
			case BoardNestEntry.STATUS_DUELING -> Component.translatable("laowu.board.st.dueling").getString();
			case BoardNestEntry.STATUS_UNLOADED -> Component.translatable("laowu.board.st.unloaded").getString();
			case BoardNestEntry.STATUS_MISSING -> Component.translatable("laowu.board.st.missing").getString();
			case BoardNestEntry.STATUS_EMPTY -> Component.translatable("laowu.board.st.empty").getString();
			case BoardNestEntry.STATUS_KITTEN_NURSERY -> Component.translatable("laowu.board.st.kittens").getString();
			default -> Component.translatable("laowu.board.st.idle").getString();
		};
	}

	private String trim(String text, int maxWidth) {
		if (this.font.width(text) <= maxWidth) {
			return text;
		}
		String t = text;
		while (t.length() > 1 && this.font.width(t + "…") > maxWidth) {
			t = t.substring(0, t.length() - 1);
		}
		return t + "…";
	}
}
