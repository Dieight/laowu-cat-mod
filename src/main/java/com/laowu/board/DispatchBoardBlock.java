package com.laowu.board;

import com.laowu.LaowuBlocksAndItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Unified Laowu Dispatch Board (老吴统一派遣看板):
 * - Craftable wall/table bulletin board that links to one or multiple Cat Nests.
 * - Directly displays concise cat & expedition status on its world surface (like a sign/map!).
 * - Right-click opens the full detail & remote dispatch management panel.
 * - Sneak + right-click any Cat Nest while holding a board item to pre-bind specific nests!
 */
public final class DispatchBoardBlock extends BaseEntityBlock {
	public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;
	private static final String PREBOUND_KEY = "LaowuPreboundNests";

	private static final VoxelShape SHAPE_NORTH = Block.box(0.5, 1.0, 12.5, 15.5, 15.0, 16.0);
	private static final VoxelShape SHAPE_SOUTH = Block.box(0.5, 1.0, 0.0, 15.5, 15.0, 3.5);
	private static final VoxelShape SHAPE_WEST = Block.box(12.5, 1.0, 0.5, 16.0, 15.0, 15.5);
	private static final VoxelShape SHAPE_EAST = Block.box(0.0, 1.0, 0.5, 3.5, 15.0, 15.5);

	public DispatchBoardBlock(Properties properties) {
		super(properties);
		this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof DispatchBoardBlockEntity board) {
			List<BlockPos> prebound = readPreboundNests(stack);
			if (!prebound.isEmpty()) {
				for (BlockPos nestPos : prebound) {
					board.bindNest(nestPos);
				}
			} else {
				// Auto-discover nearby Cat Nests within 16 blocks on fresh placement so the board lights up immediately!
				board.scanAndBindNearbyNests(serverLevel, 16);
			}
			board.refreshAndSync(serverLevel);
		}
	}

	/** Records (or toggles) a Cat Nest position onto a held Dispatch Board item stack. */
	public static InteractionResult handleBindNestWithBoardItem(Level level, BlockPos nestPos, Player player, ItemStack stack) {
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		List<BlockPos> list = new ArrayList<>(readPreboundNests(stack));
		boolean removed = list.remove(nestPos);
		if (!removed) {
			if (list.size() >= DispatchBoardBlockEntity.MAX_LINKED_NESTS) {
				player.sendOverlayMessage(Component.translatable("laowu.board.msg.full", DispatchBoardBlockEntity.MAX_LINKED_NESTS)
					.withStyle(ChatFormatting.RED));
				return InteractionResult.CONSUME;
			}
			list.add(nestPos.immutable());
		}
		writePreboundNests(stack, list);
		player.sendOverlayMessage(Component.translatable(
			removed ? "laowu.board.msg.item_unbound" : "laowu.board.msg.item_bound",
			nestPos.getX(), nestPos.getY(), nestPos.getZ(), list.size()
		).withStyle(removed ? ChatFormatting.YELLOW : ChatFormatting.GREEN));
		return InteractionResult.CONSUME;
	}

	private static List<BlockPos> readPreboundNests(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null) {
			return List.of();
		}
		CompoundTag tag = data.copyTag();
		long[] raw = tag.getLongArray(PREBOUND_KEY).orElse(new long[0]);
		List<BlockPos> out = new ArrayList<>(raw.length);
		for (long packed : raw) {
			BlockPos pos = BlockPos.of(packed);
			if (!out.contains(pos)) {
				out.add(pos);
			}
		}
		return out;
	}

	private static void writePreboundNests(ItemStack stack, List<BlockPos> positions) {
		CustomData existing = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
		CompoundTag tag = existing.copyTag();
		long[] arr = new long[positions.size()];
		for (int i = 0; i < positions.size(); i++) {
			arr[i] = positions.get(i).asLong();
		}
		tag.putLongArray(PREBOUND_KEY, arr);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
	}

	@Override
	protected InteractionResult useItemOn(
		ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit
	) {
		// Sneak + right-click an existing board with a board item that has prebound nests -> merge them in!
		if (player.isShiftKeyDown() && stack.is(LaowuBlocksAndItems.DISPATCH_BOARD_ITEM)) {
			List<BlockPos> prebound = readPreboundNests(stack);
			if (!prebound.isEmpty()) {
				if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof DispatchBoardBlockEntity board) {
					int added = 0;
					for (BlockPos nestPos : prebound) {
						if (board.bindNest(nestPos)) {
							added++;
						}
					}
					board.refreshAndSync(serverLevel);
					player.sendOverlayMessage(Component.translatable("laowu.board.msg.merged", added, board.getBoundNests().size())
						.withStyle(ChatFormatting.GREEN));
				}
				return InteractionResult.SUCCESS;
			}
		}
		return super.useItemOn(stack, state, level, pos, player, hand, hit);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof DispatchBoardBlockEntity board) {
			board.refreshAndSync(serverLevel);
			player.openMenu(board);
		}
		return InteractionResult.CONSUME;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return switch (state.getValue(FACING)) {
			case SOUTH -> SHAPE_SOUTH;
			case WEST -> SHAPE_WEST;
			case EAST -> SHAPE_EAST;
			default -> SHAPE_NORTH;
		};
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.rotate(mirror.getRotation(state.getValue(FACING)));
	}

	@Override
	public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new DispatchBoardBlockEntity(pos, state);
	}

	@Override
	public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(
		Level level, BlockState state, BlockEntityType<T> type
	) {
		return level.isClientSide() ? null : createTickerHelper(type, LaowuBlocksAndItems.DISPATCH_BOARD_BE, DispatchBoardBlockEntity::serverTick);
	}
}
