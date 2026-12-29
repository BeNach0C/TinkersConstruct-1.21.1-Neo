package slimeknights.tconstruct.smeltery.block.entity;

import lombok.Getter;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.ItemStackHandler;
import slimeknights.mantle.block.entity.MantleBlockEntity;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.smeltery.TinkerSmeltery;
import slimeknights.tconstruct.smeltery.menu.FilterPipeMenu;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Block entity for the Filter Pipe.
 * Each of the 6 direction slots (indexed by {@link Direction#get3DDataValue()}) holds an optional
 * fluid container (bucket, can, etc.) acting as a whitelist filter for that exit side.
 * Empty slots allow any fluid through.
 */
public class FilterPipeBlockEntity extends MantleBlockEntity implements MenuProvider {
  public static final int MAX_TRANSFER_PER_TICK = 100;
  public static final int TANK_CAPACITY = 1000;
  private static final Component TITLE = TConstruct.makeTranslation("gui", "filter_pipe");
  private static final String TAG_FILTERS = "filters";
  private static final String TAG_TANK = "tank";
  private static final String TAG_LAST_INPUT = "last_input";

  public static final BlockEntityTicker<FilterPipeBlockEntity> SERVER_TICKER = (level, pos, state, self) -> self.tickServer();

  @Getter
  private final ItemStackHandler filterInventory = new ItemStackHandler(6) {
    @Override
    public int getSlotLimit(int slot) {
      return 1;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
      IFluidHandlerItem cap = stack.getCapability(Capabilities.FluidHandler.ITEM);
      return cap != null && !cap.getFluidInTank(0).isEmpty();
    }

    @Override
    protected void onContentsChanged(int slot) {
      setChangedFast();
    }
  };

  private final FluidTank internalTank = new FluidTank(TANK_CAPACITY) {
    @Override
    protected void onContentsChanged() {
      setChangedFast();
    }
  };

  @Nullable
  private Direction lastInputSide = null;
  private int roundRobinIndex = 0;

  private final Map<Direction, IFluidHandler> sideHandlers = Util.make(new EnumMap<>(Direction.class), map -> {
    for (Direction dir : Direction.values()) {
      map.put(dir, new SideFluidHandler(dir));
    }
  });
  private final IFluidHandler nullSideHandler = new SideFluidHandler(null);

  public FilterPipeBlockEntity(BlockPos pos, BlockState state) {
    this(TinkerSmeltery.filterPipeEntity.get(), pos, state);
  }

  protected FilterPipeBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
    super(type, pos, state);
  }

  @Nullable
  public IFluidHandler getFluidHandler(@Nullable Direction side) {
    return side == null ? nullSideHandler : sideHandlers.get(side);
  }

  /** Gets the filter fluid configured for the given exit side, or empty if unfiltered. */
  public FluidStack getFilterFluid(Direction side) {
    ItemStack stack = filterInventory.getStackInSlot(side.get3DDataValue());
    if (stack.isEmpty()) {
      return FluidStack.EMPTY;
    }
    IFluidHandlerItem cap = stack.getCapability(Capabilities.FluidHandler.ITEM);
    return cap != null ? cap.getFluidInTank(0) : FluidStack.EMPTY;
  }

  /** Returns true if this side has an explicit bucket/container filter. */
  public boolean hasSpecificFilter(Direction side) {
    return !getFilterFluid(side).isEmpty();
  }

  /** Returns true if the given fluid is permitted to exit on the given side. */
  public boolean allowsFluid(Direction side, FluidStack fluid) {
    FluidStack filter = getFilterFluid(side);
    return filter.isEmpty() || FluidStack.isSameFluid(filter, fluid);
  }

  private boolean hasAnyAllowedExit(@Nullable Direction inputSide, FluidStack fluid) {
    boolean hasConnectedCandidate = false;
    boolean hasConnectedAllowed = false;
    boolean hasAnyAllowed = false;

    for (Direction dir : Direction.values()) {
      if (dir == inputSide) {
        continue;
      }
      boolean allowed = allowsFluid(dir, fluid);
      if (allowed) {
        hasAnyAllowed = true;
      }
      if (level != null && level.getCapability(Capabilities.FluidHandler.BLOCK, worldPosition.relative(dir), dir.getOpposite()) != null) {
        hasConnectedCandidate = true;
        if (allowed) {
          hasConnectedAllowed = true;
        }
      }
    }
    return hasConnectedCandidate ? hasConnectedAllowed : hasAnyAllowed;
  }

  private void tickServer() {
    if (level == null || level.isClientSide || internalTank.isEmpty()) {
      return;
    }

    FluidStack current = internalTank.getFluid();
    List<Direction> specificMatches = new ArrayList<>(6);
    List<Direction> unfilteredMatches = new ArrayList<>(6);

    for (Direction dir : Direction.values()) {
      if (dir == lastInputSide) {
        continue;
      }
      if (!allowsFluid(dir, current)) {
        continue;
      }
      IFluidHandler neighbor = level.getCapability(Capabilities.FluidHandler.BLOCK, worldPosition.relative(dir), dir.getOpposite());
      if (neighbor == null) {
        continue;
      }
      if (hasSpecificFilter(dir)) {
        specificMatches.add(dir);
      } else {
        unfilteredMatches.add(dir);
      }
    }

    int budget = Math.min(MAX_TRANSFER_PER_TICK, internalTank.getFluidAmount());
    budget = pushToTargets(specificMatches, budget);
    if (budget > 0 && !internalTank.isEmpty()) {
      pushToTargets(unfilteredMatches, budget);
    }

    if (internalTank.isEmpty()) {
      lastInputSide = null;
    }
  }

  private int pushToTargets(List<Direction> targets, int budget) {
    if (level == null || targets.isEmpty() || budget <= 0) {
      return budget;
    }
    int size = targets.size();
    int start = Math.floorMod(roundRobinIndex, size);
    int pushedCount = 0;

    for (int i = 0; i < size && budget > 0 && !internalTank.isEmpty(); i++) {
      Direction dir = targets.get((start + i) % size);
      IFluidHandler neighbor = level.getCapability(Capabilities.FluidHandler.BLOCK, worldPosition.relative(dir), dir.getOpposite());
      if (neighbor == null) {
        continue;
      }
      FluidStack toSend = internalTank.drain(budget, FluidAction.SIMULATE);
      if (toSend.isEmpty()) {
        break;
      }
      int accepted = neighbor.fill(toSend, FluidAction.SIMULATE);
      if (accepted > 0) {
        FluidStack drained = internalTank.drain(accepted, FluidAction.EXECUTE);
        if (!drained.isEmpty()) {
          int filled = neighbor.fill(drained, FluidAction.EXECUTE);
          if (filled < drained.getAmount()) {
            internalTank.fill(drained.copyWithAmount(drained.getAmount() - filled), FluidAction.EXECUTE);
          }
          budget -= filled;
          pushedCount++;
        }
      }
    }

    if (pushedCount > 0) {
      roundRobinIndex = (start + 1) % size;
    }
    return budget;
  }

  @Override
  public Component getDisplayName() {
    return TITLE;
  }

  @Nullable
  @Override
  public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
    return new FilterPipeMenu(id, inventory, this);
  }

  @Override
  protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
    super.saveAdditional(tag, provider);
    tag.put(TAG_FILTERS, filterInventory.serializeNBT(provider));
    tag.put(TAG_TANK, internalTank.writeToNBT(provider, new CompoundTag()));
    tag.putInt(TAG_LAST_INPUT, lastInputSide != null ? lastInputSide.get3DDataValue() : -1);
  }

  @Override
  public void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
    super.loadAdditional(tag, provider);
    if (tag.contains(TAG_FILTERS, Tag.TAG_COMPOUND)) {
      filterInventory.deserializeNBT(provider, tag.getCompound(TAG_FILTERS));
    }
    if (tag.contains(TAG_TANK, Tag.TAG_COMPOUND)) {
      internalTank.readFromNBT(provider, tag.getCompound(TAG_TANK));
    }
    if (tag.contains(TAG_LAST_INPUT, Tag.TAG_INT)) {
      int dirIndex = tag.getInt(TAG_LAST_INPUT);
      lastInputSide = dirIndex >= 0 && dirIndex < 6 ? Direction.from3DDataValue(dirIndex) : null;
    } else {
      lastInputSide = null;
    }
  }

  private final class SideFluidHandler implements IFluidHandler {
    @Nullable
    private final Direction side;

    private SideFluidHandler(@Nullable Direction side) {
      this.side = side;
    }

    @Override
    public int getTanks() {
      return internalTank.getTanks();
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
      return internalTank.getFluidInTank(tank);
    }

    @Override
    public int getTankCapacity(int tank) {
      return internalTank.getTankCapacity(tank);
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
      if (side != null && !hasAnyAllowedExit(side, stack)) {
        return false;
      }
      return internalTank.isFluidValid(tank, stack);
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
      if (resource.isEmpty()) {
        return 0;
      }
      if (side != null && !hasAnyAllowedExit(side, resource)) {
        return 0;
      }
      int filled = internalTank.fill(resource, action);
      if (action.execute() && filled > 0 && side != null) {
        lastInputSide = side;
      }
      return filled;
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
      if (resource.isEmpty()) {
        return FluidStack.EMPTY;
      }
      if (side != null) {
        if ((lastInputSide != null && side == lastInputSide) || !allowsFluid(side, internalTank.getFluid())) {
          return FluidStack.EMPTY;
        }
      }
      FluidStack drained = internalTank.drain(resource, action);
      if (action.execute() && internalTank.isEmpty()) {
        lastInputSide = null;
      }
      return drained;
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
      if (maxDrain <= 0) {
        return FluidStack.EMPTY;
      }
      if (side != null) {
        if ((lastInputSide != null && side == lastInputSide) || !allowsFluid(side, internalTank.getFluid())) {
          return FluidStack.EMPTY;
        }
      }
      FluidStack drained = internalTank.drain(maxDrain, action);
      if (action.execute() && internalTank.isEmpty()) {
        lastInputSide = null;
      }
      return drained;
    }
  }
}
