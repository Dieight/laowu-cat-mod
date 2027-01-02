package com.laowu.client.render;

import com.laowu.board.BoardNestEntry;
import com.laowu.board.DispatchBoardBlock;
import com.laowu.board.DispatchBoardBlockEntity;
import com.laowu.cat.LaowuCatNames;
import com.laowu.client.LaowuClientConfigSync;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * In-world sign/map-style BlockEntityRenderer for {@link DispatchBoardBlockEntity}:
 * renders a live concise overview of all linked Cat Nests directly on the board's parchment face,
 * so players can read expedition timers, loot counts, resting/dueling states at a glance without opening a GUI!
 */
public final class DispatchBoardRenderer implements BlockEntityRenderer<DispatchBoardBlockEntity, DispatchBoardRenderer.BoardRenderState> {
	public static final class BoardRenderState extends BlockEntityRenderState {
		public Direction facing = Direction.NORTH;
		public List<BoardNestEntry> entries = List.of();
	}

	private final Font font;

	public DispatchBoardRenderer(BlockEntityRendererProvider.Context context) {
		this.font = context.font();
	}

	@Override
	public BoardRenderState createRenderState() {
		return new BoardRenderState();
	}

	@Override
	public void extractRenderState(
		DispatchBoardBlockEntity blockEntity,
		BoardRenderState state,
		float partialTick,
		Vec3 cameraPos,
		@Nullable ModelFeatureRenderer.CrumblingOverlay crumblingOverlay
	) {
		BlockEntityRenderState.extractBase(blockEntity, state, crumblingOverlay);
		state.facing = blockEntity.getBlockState().hasProperty(DispatchBoardBlock.FACING)
			? blockEntity.getBlockState().getValue(DispatchBoardBlock.FACING)
			: Direction.NORTH;
		state.entries = List.copyOf(blockEntity.getCachedSummaries());
	}

	@Override
	public void submit(
		BoardRenderState state,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		CameraRenderState camera
	) {
		poseStack.pushPose();
		poseStack.translate(0.5, 0.5, 0.5);

		float yRot = switch (state.facing) {
			case SOUTH -> 0.0F;
			case NORTH -> 180.0F;
			case EAST -> 90.0F;
			case WEST -> -90.0F;
			default -> 0.0F;
		};
		poseStack.rotateDegrees(Axis.YP, yRot);

		// Move forward onto the parchment surface of the board (3.5/16 from back edge -> offset ~ -0.275 in rotated local Z, face points +Z)
		poseStack.translate(0.0, 0.0, -0.275);
		// Scale to crisp sign/map text grid (approx 116px wide x 106px tall on the inner canvas)
		float scale = 0.0072F;
		poseStack.scale(scale, -scale, scale);

		int light = state.lightCoords;
		float left = -55.0F;
		float right = 55.0F;
		float y = -50.0F;

		// Header title & warm divider rule
		String header = Component.translatable("laowu.board.world.header", state.entries.size()).getString();
		drawText(collector, poseStack, trim(header, 108), left, y, 0xFF3A2414, light);
		collector.submitTextBackground(poseStack, left, y + 10.0F, right, y + 11.2F, 0xFF8C6B4A, Font.DisplayMode.POLYGON_OFFSET, light);
		y += 14.0F;

		if (state.entries.isEmpty()) {
			String empty1 = Component.translatable("laowu.board.world.empty1").getString();
			String empty2 = Component.translatable("laowu.board.world.empty2").getString();
			drawText(collector, poseStack, trim(empty1, 108), left, y + 12.0F, 0xFF6B5846, light);
			drawText(collector, poseStack, trim(empty2, 108), left, y + 26.0F, 0xFF7D6956, light);
		} else {
			// When more than 5 nests are linked, prioritize active/occupied nests ahead of empty spare nests
			// on the 5-row world sign face so real cats are never pushed off-screen by empty Cat Nests!
			List<BoardNestEntry> displayList = state.entries;
			if (state.entries.size() > 5) {
				List<BoardNestEntry> ordered = new ArrayList<>(state.entries.size());
				for (BoardNestEntry e : state.entries) {
					if (e.statusCode() != BoardNestEntry.STATUS_EMPTY) {
						ordered.add(e);
					}
				}
				for (BoardNestEntry e : state.entries) {
					if (e.statusCode() == BoardNestEntry.STATUS_EMPTY) {
						ordered.add(e);
					}
				}
				displayList = ordered;
			}
			Set<String> distinctOwners = new HashSet<>();
			for (BoardNestEntry e : state.entries) {
				if (e.ownerName() != null && !e.ownerName().isEmpty() && e.statusCode() != BoardNestEntry.STATUS_EMPTY) {
					distinctOwners.add(e.ownerName());
				}
			}
			Minecraft mc = Minecraft.getInstance();
			String localPlayerName = (mc != null && mc.player != null) ? mc.player.getName().getString() : "";
			boolean showTagsConfig = LaowuClientConfigSync.effectiveShowOwnerTagOnWorldBoard();

			int visible = Math.min(5, displayList.size());
			for (int i = 0; i < visible; i++) {
				BoardNestEntry entry = displayList.get(i);
				// Subtle alternating parchment row stripe + colored status indicator bar
				int rowBg = (i % 2 == 0) ? 0x26A88A66 : 0x1482684B;
				collector.submitTextBackground(poseStack, left, y - 1.0F, right, y + 12.5F, rowBg, Font.DisplayMode.POLYGON_OFFSET, light);
				collector.submitTextBackground(poseStack, left, y - 0.5F, left + 2.8F, y + 12.0F, entry.statusColorArgb(), Font.DisplayMode.POLYGON_OFFSET, light);

				String statusTxt = buildCompactStatus(entry);
				int sw = this.font.width(statusTxt);
				int nameMaxW = Math.max(30, (int) (104.0F - sw - 4.0F));
				String renderedName = formatWorldRowName(
					this.font, entry, distinctOwners.size(), localPlayerName, showTagsConfig, nameMaxW);
				int nameColor = entry.statusCode() == BoardNestEntry.STATUS_EMPTY ? 0xFF6B6258 : 0xFF2E1E12;
				drawText(collector, poseStack, renderedName, left + 4.5F, y + 1.5F, nameColor, light);
				drawText(collector, poseStack, statusTxt, right - sw - 1.5F, y + 1.5F, entry.statusColorArgb(), light);
				y += 15.0F;
			}
			if (state.entries.size() > visible) {
				String more = Component.translatable("laowu.board.world.more", state.entries.size() - visible).getString();
				drawText(collector, poseStack, trim(more, 108), left, y + 1.0F, 0xFF6A533E, light);
			}
		}

		poseStack.popPose();
	}

	private void drawText(SubmitNodeCollector collector, PoseStack poseStack, String text, float x, float y, int color, int light) {
		FormattedCharSequence seq = Component.literal(text).getVisualOrderText();
		collector.submitText(poseStack, x, y, seq, false, Font.DisplayMode.POLYGON_OFFSET, light, color, 0, 0);
	}

	private static String buildCompactStatus(BoardNestEntry entry) {
		return switch (entry.statusCode()) {
			case BoardNestEntry.STATUS_DEPARTING -> Component.translatable("laowu.board.st.departing").getString();
			case BoardNestEntry.STATUS_AWAY -> {
				String t = Component.translatable(entry.terrain().titleTranslationKey()).getString();
				if (t.length() > 2) t = t.substring(0, 2);
				yield t + " " + entry.shortTimerText();
			}
			case BoardNestEntry.STATUS_READY -> Component.translatable("laowu.board.st.ready_count",
				entry.lootSlotCount() + entry.pendingLootCount()).getString();
			case BoardNestEntry.STATUS_RESTING -> Component.translatable("laowu.board.st.resting").getString();
			case BoardNestEntry.STATUS_DUELING -> Component.translatable("laowu.board.st.dueling").getString();
			case BoardNestEntry.STATUS_UNLOADED -> Component.translatable("laowu.board.st.unloaded").getString();
			case BoardNestEntry.STATUS_MISSING -> Component.translatable("laowu.board.st.missing").getString();
			case BoardNestEntry.STATUS_EMPTY -> Component.translatable("laowu.board.st.empty").getString();
			case BoardNestEntry.STATUS_KITTEN_NURSERY -> Component.translatable("laowu.board.st.kittens").getString();
			default -> Component.translatable("laowu.board.st.idle").getString();
		};
	}

	/**
	 * Formats the world-space row label using server-synced {@code showOwnerTag}:
	 * appends compact {@code [Owner]} suffix when enabled on multi-owner or non-local-owner boards,
	 * reserving exact pixel width for the closing bracket so it is never truncated.
	 */
	public static String formatWorldRowName(
		Font font,
		BoardNestEntry entry,
		int distinctOwnerCount,
		String localPlayerName,
		boolean showOwnerTag,
		int nameMaxW
	) {
		String name;
		if (!entry.catName().isEmpty()) {
			name = LaowuCatNames.resolveDisplayString(entry.catName());
		} else if (entry.boundKittenCount() > 0) {
			name = Component.translatable("laowu.board.kitten_nest_name", entry.boundKittenCount()).getString();
		} else {
			name = Component.translatable("laowu.board.unnamed_nest").getString();
		}
		String ownerSuffix = "";
		if (showOwnerTag
			&& entry.ownerName() != null && !entry.ownerName().isEmpty()
			&& entry.statusCode() != BoardNestEntry.STATUS_EMPTY
			&& (distinctOwnerCount > 1 || (!localPlayerName.isEmpty() && !entry.ownerName().equals(localPlayerName)))) {
			String tag = entry.ownerName().length() > 5 ? entry.ownerName().substring(0, 5) : entry.ownerName();
			ownerSuffix = "[" + tag + "]";
		}
		if (!ownerSuffix.isEmpty()) {
			int suffixW = font.width(ownerSuffix);
			int catW = Math.max(18, nameMaxW - suffixW);
			return trimWithFont(font, name, catW) + ownerSuffix;
		}
		return trimWithFont(font, name, nameMaxW);
	}

	private String trim(String text, int maxWidth) {
		return trimWithFont(this.font, text, maxWidth);
	}

	private static String trimWithFont(Font font, String text, int maxWidth) {
		if (font.width(text) <= maxWidth) {
			return text;
		}
		String t = text;
		while (t.length() > 1 && font.width(t + "…") > maxWidth) {
			t = t.substring(0, t.length() - 1);
		}
		return t + "…";
	}
}
