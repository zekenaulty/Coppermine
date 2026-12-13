package dev.mycraft.copperline.client;

import dev.mycraft.copperline.BeltContent;
import dev.mycraft.copperline.BeltMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class BeltScreen extends AbstractContainerScreen<BeltMenu> {
    private Button previous, next, tab, mode, pickup;

    public BeltScreen(BeltMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = 198;
        inventoryLabelY = 106;
    }

    @SubscribeEvent public static void register(RegisterMenuScreensEvent event) {
        event.register(BeltContent.MENU.get(), BeltScreen::new);
    }

    @Override protected void init() {
        super.init();
        previous = button("<", 8, 18, 19, 0);
        next = button(">", 47, 18, 19, 1);
        tab = button("Filter", 72, 18, 43, 2);
        pickup = button("Magnet", 118, 18, 50, 4);
        mode = button("All items", 8, 18, 58, 3);
    }

    private Button button(String label, int x, int y, int width, int id) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> {
            if (minecraft != null && minecraft.gameMode != null)
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }).bounds(leftPos + x, topPos + y, width, 16).build());
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        boolean editing = menu.editingFilters();
        previous.visible = next.visible = !editing;
        previous.active = menu.pageIndex() > 0;
        next.active = menu.pageIndex() + 1 < menu.pages();
        tab.active = pickup.active = menu.radius() > 0;
        tab.setMessage(Component.literal(editing ? "Stock" : "Filter"));
        pickup.setMessage(Component.literal(menu.radius() == 0 ? "Magnet" : menu.pickup() ? menu.radius() + "m on" : menu.radius() + "m off"));
        mode.visible = editing;
        mode.setMessage(Component.literal(switch (menu.filterMode()) {
            case 1 -> "Allow list";
            case 2 -> "Block list";
            default -> "All items";
        }));
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (!editing && hoveredSlot != null && hoveredSlot.index < BeltMenu.GROUPS && menu.count(hoveredSlot.index) > 1
                && menu.getCarried().isEmpty()) {
            graphics.drawString(font, String.format(java.util.Locale.ROOT, "%,d stored", menu.count(hoveredSlot.index)),
                leftPos + 8, topPos + 95, 0x49372a, false);
        }
    }

    @Override protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xff574336);
        graphics.fill(leftPos + 2, topPos + 2, leftPos + imageWidth - 2, topPos + imageHeight - 2, 0xffd5bc95);
        for (var slot : menu.slots) {
            int x = leftPos + slot.x, y = topPos + slot.y;
            graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xff735b45);
            graphics.fill(x, y, x + 16, y + 16, 0xffad9373);
        }
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        if (menu.editingFilters()) graphics.drawString(font, "Sample to set · right-click to clear", 8, 94, 0x49372a, false);
        else if (menu.pages() == 0) graphics.drawString(font, "Fit a Barrel Drawer at a workshop.", 8, 94, 0x49372a, false);
        else graphics.drawString(font, (menu.pageIndex() + 1) + "/" + menu.pages(), 30, 22, 0x49372a, false);
    }
}
