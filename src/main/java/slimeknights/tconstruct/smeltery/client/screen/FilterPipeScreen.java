package slimeknights.tconstruct.smeltery.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.smeltery.menu.FilterPipeMenu;

/** Screen for configuring per-side fluid filters on a Filter Pipe. */
public class FilterPipeScreen extends AbstractContainerScreen<FilterPipeMenu> {
  private static final ResourceLocation BACKGROUND = TConstruct.getResource("textures/gui/blank.png");
  private static final Component HINT = Component.literal("Empty = allow all");

  public FilterPipeScreen(FilterPipeMenu menu, Inventory inventory, Component title) {
    super(menu, inventory, title);
    this.imageWidth = 176;
    this.imageHeight = 166;
    this.inventoryLabelY = this.imageHeight - 94;
  }

  @Override
  protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
    int x = this.leftPos;
    int y = this.topPos;
    graphics.blit(BACKGROUND, x, y, 0, 0, this.imageWidth, this.imageHeight);

    // Draw standard 18x18 slot frames for the 6 direction filter slots
    for (int i = 0; i < FilterPipeMenu.SLOT_ORDER.length; i++) {
      int sx = x + FilterPipeMenu.SLOT_START_X + i * FilterPipeMenu.SLOT_SPACING_X - 1;
      int sy = y + FilterPipeMenu.SLOT_Y - 1;
      graphics.fill(sx, sy, sx + 18, sy + 18, 0xFF8B8B8B);
      graphics.fill(sx, sy, sx + 17, sy + 1, 0xFF373737);
      graphics.fill(sx, sy, sx + 1, sy + 17, 0xFF373737);
      graphics.fill(sx + 1, sy + 17, sx + 18, sy + 18, 0xFFFFFFFF);
      graphics.fill(sx + 17, sy + 1, sx + 18, sy + 18, 0xFFFFFFFF);
    }
  }

  @Override
  protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
    super.renderLabels(graphics, mouseX, mouseY);
    for (int i = 0; i < FilterPipeMenu.SLOT_ORDER.length; i++) {
      String label = shortName(FilterPipeMenu.SLOT_ORDER[i]);
      int centerX = FilterPipeMenu.SLOT_START_X + i * FilterPipeMenu.SLOT_SPACING_X + 8;
      int labelX = centerX - this.font.width(label) / 2;
      graphics.drawString(this.font, label, labelX, FilterPipeMenu.SLOT_Y - 12, 0x404040, false);
    }
    int hintX = (this.imageWidth - this.font.width(HINT)) / 2;
    graphics.drawString(this.font, HINT, hintX, FilterPipeMenu.SLOT_Y + 23, 0x555555, false);
  }

  @Override
  public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    super.render(graphics, mouseX, mouseY, partialTick);
    this.renderTooltip(graphics, mouseX, mouseY);
  }

  private static String shortName(Direction dir) {
    return switch (dir) {
      case NORTH -> "N";
      case SOUTH -> "S";
      case WEST -> "W";
      case EAST -> "E";
      case UP -> "U";
      case DOWN -> "D";
    };
  }
}
