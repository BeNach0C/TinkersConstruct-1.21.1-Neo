package slimeknights.tconstruct.smeltery.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;
import slimeknights.mantle.block.InventoryBlock;
import slimeknights.mantle.util.BlockEntityHelper;
import slimeknights.tconstruct.library.utils.Util;
import slimeknights.tconstruct.smeltery.TinkerSmeltery;
import slimeknights.tconstruct.smeltery.block.entity.FilterPipeBlockEntity;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.Map;

/**
 * Fluid pipe that filters outgoing fluids per face using fluid containers (buckets, cans, etc.).
 * Compatible with BuildCraft fluid pipes and any NeoForge IFluidHandler block.
 */
public class FilterPipeBlock extends InventoryBlock {
  public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
  public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
  public static final BooleanProperty EAST = BlockStateProperties.EAST;
  public static final BooleanProperty WEST = BlockStateProperties.WEST;
  public static final BooleanProperty UP = BlockStateProperties.UP;
  public static final BooleanProperty DOWN = BlockStateProperties.DOWN;

  public static final Map<Direction, BooleanProperty> DIRECTION_MAP = Util.make(new EnumMap<>(Direction.class), map -> {
    map.put(Direction.NORTH, NORTH);
    map.put(Direction.SOUTH, SOUTH);
    map.put(Direction.EAST, EAST);
    map.put(Direction.WEST, WEST);
    map.put(Direction.UP, UP);
    map.put(Direction.DOWN, DOWN);
  });

  private static final Map<Direction, VoxelShape> ARM_BOUNDS = Util.make(new EnumMap<>(Direction.class), map -> {
    map.put(Direction.DOWN,  box(4, 0, 4, 12, 4, 12));
    map.put(Direction.UP,    box(4, 12, 4, 12, 16, 12));
    map.put(Direction.NORTH, box(4, 4, 0, 12, 12, 4));
    map.put(Direction.SOUTH, box(4, 4, 12, 12, 12, 16));
    map.put(Direction.WEST,  box(0, 4, 4, 4, 12, 12));
    map.put(Direction.EAST,  box(12, 4, 4, 16, 12, 12));
  });

  private static final VoxelShape CENTER_SHAPE = box(4, 4, 4, 12, 12, 12);
  private static final VoxelShape[] BOUNDS = new VoxelShape[64];

  static {
    for (int mask = 0; mask < 64; mask++) {
      VoxelShape shape = CENTER_SHAPE;
      for (Direction dir : Direction.values()) {
        if ((mask & (1 << dir.get3DDataValue())) != 0) {
          shape = Shapes.or(shape, ARM_BOUNDS.get(dir));
        }
      }
      BOUNDS[mask] = shape;
    }
  }

  public FilterPipeBlock(Properties props) {
    super(props);
    this.registerDefaultState(this.defaultBlockState()
      .setValue(NORTH, false)
      .setValue(SOUTH, false)
      .setValue(EAST, false)
      .setValue(WEST, false)
      .setValue(UP, false)
      .setValue(DOWN, false));
  }

  @Override
  protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
    DIRECTION_MAP.values().forEach(builder::add);
  }

  @Override
  public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
    int mask = 0;
    for (Direction dir : Direction.values()) {
      if (state.getValue(DIRECTION_MAP.get(dir))) {
        mask |= (1 << dir.get3DDataValue());
      }
    }
    return BOUNDS[mask];
  }

  @Override
  public boolean isPathfindable(BlockState state, PathComputationType type) {
    return false;
  }

  /** Checks whether this pipe should visually connect to the neighbor on the given side. */
  public boolean canConnect(LevelAccessor world, BlockPos pos, Direction side) {
    BlockPos neighborPos = pos.relative(side);
    BlockState neighborState = world.getBlockState(neighborPos);
    if (neighborState.getBlock() == this) {
      return true;
    }
    if (world instanceof Level level) {
      return level.getCapability(Capabilities.FluidHandler.BLOCK, neighborPos, side.getOpposite()) != null;
    }
    return false;
  }

  private BlockState updateConnections(BlockState state, LevelAccessor world, BlockPos pos) {
    for (Direction dir : Direction.values()) {
      state = state.setValue(DIRECTION_MAP.get(dir), canConnect(world, pos, dir));
    }
    return state;
  }

  @Nullable
  @Override
  public BlockState getStateForPlacement(BlockPlaceContext context) {
    return updateConnections(this.defaultBlockState(), context.getLevel(), context.getClickedPos());
  }

  @Override
  public BlockState updateShape(BlockState state, Direction facing, BlockState facingState, LevelAccessor world, BlockPos currentPos, BlockPos facingPos) {
    return state.setValue(DIRECTION_MAP.get(facing), canConnect(world, currentPos, facing));
  }

  @Override
  public void neighborChanged(BlockState state, Level world, BlockPos pos, Block block, BlockPos fromPos, boolean isMoving) {
    super.neighborChanged(state, world, pos, block, fromPos, isMoving);
    if (!world.isClientSide) {
      BlockState updated = updateConnections(state, world, pos);
      if (updated != state) {
        world.setBlock(pos, updated, Block.UPDATE_ALL);
      }
    }
  }

  @Override
  public void onRemove(BlockState state, Level worldIn, BlockPos pos, BlockState newState, boolean isMoving) {
    if (!state.is(newState.getBlock()) && worldIn.getBlockEntity(pos) instanceof FilterPipeBlockEntity te) {
      InventoryBlock.dropInventoryItems(worldIn, pos, te.getFilterInventory());
    }
    super.onRemove(state, worldIn, pos, newState, isMoving);
  }

  @Nullable
  @Override
  public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
    return new FilterPipeBlockEntity(pos, state);
  }

  @Nullable
  @Override
  public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> givenType) {
    return level.isClientSide ? null : BlockEntityHelper.castTicker(givenType, TinkerSmeltery.filterPipeEntity.get(), FilterPipeBlockEntity.SERVER_TICKER);
  }
}
