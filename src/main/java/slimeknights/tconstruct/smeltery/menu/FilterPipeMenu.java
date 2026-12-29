package slimeknights.tconstruct.smeltery.menu;

import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import slimeknights.mantle.inventory.SmartItemHandlerSlot;
import slimeknights.tconstruct.shared.inventory.TriggeringBaseContainerMenu;
import slimeknights.tconstruct.smeltery.TinkerSmeltery;
import slimeknights.tconstruct.smeltery.block.entity.FilterPipeBlockEntity;

import javax.annotation.Nullable;

/** Container menu for configuring per-side fluid filters on a {@link FilterPipeBlockEntity}. */
public class FilterPipeMenu extends TriggeringBaseContainerMenu<FilterPipeBlockEntity> {
  public static final Direction[] SLOT_ORDER = {
    Direction.NORTH,
    Direction.SOUTH,
    Direction.WEST,
    Direction.EAST,
    Direction.UP,
    Direction.DOWN
  };
  public static final int SLOT_START_X = 15;
  public static final int SLOT_SPACING_X = 26;
  public static final int SLOT_Y = 34;

  public FilterPipeMenu(int id, @Nullable Inventory inv, @Nullable FilterPipeBlockEntity te) {
    super(TinkerSmeltery.filterPipeContainer.get(), id, inv, te);
    if (te != null) {
      for (int i = 0; i < SLOT_ORDER.length; i++) {
        Direction dir = SLOT_ORDER[i];
        this.addSlot(new SmartItemHandlerSlot(te.getFilterInventory(), dir.get3DDataValue(), SLOT_START_X + i * SLOT_SPACING_X, SLOT_Y));
      }
      this.addInventorySlots();
    }
  }

  public FilterPipeMenu(int id, Inventory inv, FriendlyByteBuf buf) {
    this(id, inv, getTileEntityFromBuf(buf, FilterPipeBlockEntity.class));
  }

  @Override
  protected int getInventoryYOffset() {
    return 84;
  }
}
