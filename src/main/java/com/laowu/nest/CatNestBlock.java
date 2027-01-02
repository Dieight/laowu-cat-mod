package com.laowu.nest;

import com.laowu.LaowuAdvancements;
import com.laowu.LaowuBlocksAndItems;
import com.laowu.board.DispatchBoardBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * The Laowu Expedition Cat Nest block.
 * Placing multiple Cat Nests adjacent to each other automatically merges their shared borders into a
 * seamless multi-block Large Cat Nest (连体大猫窝), while keeping each nest's independent cat binding,
 * inventory, hopper/ConvertTable extraction, and cozy resting cushion intact!
 */
public final class CatNestBlock extends BaseEntityBlock {
	public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;
	public static final EnumProperty<CatNestState> NEST_STATE = EnumProperty.create("nest_state", CatNestState.class);
	public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
	public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
	public static final BooleanProperty EAST = BlockStateProperties.EAST;
	public static final BooleanProperty WEST = BlockStateProperties.WEST;

	private static final VoxelShape SHAPE = Block.box(0.0, 0.0, 0.0, 16.0, 8.0, 16.0);
	private static final VoxelShape COLLISION_SHAPE = Block.box(0.0, 0.0, 0.0, 16.0, 3.2, 16.0);

	public CatNestBlock(Properties properties) {
		super(properties);
		this.registerDefaultState(this.stateDefinition.any()
			.setValue(FACING, Direction.NORTH)
			.setValue(NEST_STATE, CatNestState.IDLE)
			.setValue(NORTH, false)
			.setValue(SOUTH, false)
			.setValue(EAST, false)
			.setValue(WEST, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, NEST_STATE, NORTH, SOUTH, EAST, WEST);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		return this.defaultBlockState()
			.setValue(FACING, context.getHorizontalDirection().getOpposite())
			.setValue(NEST_STATE, CatNestState.IDLE)
			.setValue(NORTH, connectsTo(level.getBlockState(pos.north())))
			.setValue(SOUTH, connectsTo(level.getBlockState(pos.south())))
			.setValue(EAST, connectsTo(level.getBlockState(pos.east())))
			.setValue(WEST, connectsTo(level.getBlockState(pos.west())));
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (!level.isClientSide() && placer instanceof ServerPlayer player && isConnectedLargeNest(state)) {
			LaowuAdvancements.grant(player, "big_nest");
		}
	}

	@Override
	protected BlockState updateShape(
		BlockState state,
		LevelReader level,
		ScheduledTickAccess tickAccess,
		BlockPos pos,
		Direction direction,
		BlockPos neighborPos,
		BlockState neighborState,
		RandomSource random
	) {
		boolean connected = connectsTo(neighborState);
		return switch (direction) {
			case NORTH -> state.setValue(NORTH, connected);
			case SOUTH -> state.setValue(SOUTH, connected);
			case EAST -> state.setValue(EAST, connected);
			case WEST -> state.setValue(WEST, connected);
			default -> state;
		};
	}

	public static boolean isConnectedLargeNest(BlockState state) {
		return state.hasProperty(NORTH) && (
			state.getValue(NORTH) || state.getValue(SOUTH) || state.getValue(EAST) || state.getValue(WEST)
		);
	}

	private boolean connectsTo(BlockState neighbor) {
		return neighbor.is(this);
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
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return COLLISION_SHAPE;
	}

	@Override
	protected boolean isPathfindable(BlockState state, PathComputationType type) {
		// Low 0.2-block cushion lets cats step cleanly into their nest and across connected large nests!
		return type == PathComputationType.LAND;
	}

	@Override
	protected boolean hasAnalogOutputSignal(BlockState state) {
		return true;
	}

	@Override
	protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
		if (level.getBlockEntity(pos) instanceof CatNestBlockEntity nest) {
			return nest.getComparatorOutput();
		}
		return 0;
	}

	@Override
	protected InteractionResult useItemOn(
		ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit
	) {
		// Sneak + right-click a Cat Nest while holding a Dispatch Board records this nest onto the board item!
		if (player.isShiftKeyDown() && stack.is(LaowuBlocksAndItems.DISPATCH_BOARD_ITEM)) {
			return DispatchBoardBlock.handleBindNestWithBoardItem(level, pos, player, stack);
		}
		return super.useItemOn(stack, state, level, pos, player, hand, hit);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		BlockEntity be = level.getBlockEntity(pos);
		if (be instanceof CatNestBlockEntity nest) {
			nest.refreshCandidateCat(player);
			player.openMenu(nest);
		}
		return InteractionResult.CONSUME;
	}

	@Override
	public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new CatNestBlockEntity(pos, state);
	}

	@Override
	public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(
		Level level, BlockState state, BlockEntityType<T> type
	) {
		return level.isClientSide() ? null : createTickerHelper(type, LaowuBlocksAndItems.CAT_NEST_BE, CatNestBlockEntity::serverTick);
	}
}
