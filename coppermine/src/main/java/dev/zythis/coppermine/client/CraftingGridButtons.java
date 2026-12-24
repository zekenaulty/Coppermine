package dev.zythis.coppermine.client;

import dev.zythis.coppermine.CraftingGridAction;
import dev.zythis.coppermine.CraftingGridPayload;
import dev.zythis.coppermine.ProjectTableMenu;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid="coppermine", value=Dist.CLIENT)
public final class CraftingGridButtons {
    private CraftingGridButtons() {}

    @SubscribeEvent
    public static void init(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof ProjectTableScreen || event.getScreen() instanceof CraftingScreen)) return;
        var screen = (AbstractContainerScreen<?>) event.getScreen();
        for (var action : CraftingGridAction.values()) event.addListener(new GridButton(screen, action));
    }

    private static final class GridButton extends Button {
        private final AbstractContainerScreen<?> screen;
        private final CraftingGridAction action;
        private static final String PREFIX = "gui.coppermine.grid_action.";

        GridButton(AbstractContainerScreen<?> screen, CraftingGridAction action) {
            super(0, 0, 12, 12, Component.translatable(PREFIX + action.name().toLowerCase(Locale.ROOT)),
                    b -> PacketDistributor.sendToServer(new CraftingGridPayload(screen.getMenu().containerId, action)),
                    DEFAULT_NARRATION);
            this.screen = screen;
            this.action = action;
            String suffix = action == CraftingGridAction.EMPTY && screen instanceof ProjectTableScreen ? ".drawer" : ".tip";
            setTooltip(Tooltip.create(Component.translatable(PREFIX + action.name().toLowerCase(Locale.ROOT) + suffix)));
            updatePlacement();
        }

        private void updatePlacement() {
            boolean project = screen instanceof ProjectTableScreen;
            // Vanilla moves the whole grid when the recipe book opens or closes.
            setPosition(screen.getGuiLeft() + (project ? 4 : 156), screen.getGuiTop() + 16 + action.ordinal() * 13);
            // Item sides covers the table's grid, so its buttons must go too.
            visible = !(screen instanceof CraftingScreen vanilla && screen.width < 379 && vanilla.getRecipeBookComponent().isVisible())
                    && !(screen.getMenu() instanceof ProjectTableMenu shown && shown.showingSides());
            active = screen.getMenu().getCarried().isEmpty() && !(action == CraftingGridAction.ROTATE
                    && screen.getMenu() instanceof ProjectTableMenu table && table.isPinned());
        }

        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float dt) {
            int x = getX(), y = getY();
            boolean highlight = active && isHoveredOrFocused();
            int ink = active ? 0xfff3e5bf : 0xffb3afa3;
            g.fill(x,y,x+12,y+12,0xff403c35);
            g.fill(x+1,y+1,x+11,y+11,highlight ? 0xff55847c : active ? 0xff3d6059 : 0xff68655d);
            x += 2; y += 2;
            switch (action) {
                case SPREAD -> {
                    for (int dx=0; dx<=6; dx+=3) for (int dy=0; dy<=6; dy+=3)
                        g.fill(x+dx,y+dy,x+dx+2,y+dy+2,ink);
                }
                case BALANCE -> {
                    g.fill(x,y+2,x+8,y+3,ink);
                    g.fill(x,y+5,x+8,y+6,ink);
                }
                case ROTATE -> {
                    g.fill(x+1,y+2,x+2,y+7,ink);
                    g.fill(x+2,y+1,x+6,y+2,ink);
                    g.fill(x+6,y+2,x+7,y+4,ink);
                    g.fill(x+4,y+3,x+8,y+4,ink);
                    g.fill(x+5,y+4,x+7,y+5,ink);
                }
                case EMPTY -> {
                    g.fill(x+3,y,x+5,y+4,ink);
                    g.fill(x+1,y+3,x+7,y+4,ink);
                    g.fill(x+2,y+4,x+6,y+5,ink);
                    g.fill(x+3,y+5,x+5,y+6,ink);
                    g.fill(x,y+7,x+8,y+8,ink);
                }
            }
        }
    }

    @SubscribeEvent
    public static void position(ScreenEvent.Render.Pre event) {
        if (!(event.getScreen() instanceof ProjectTableScreen || event.getScreen() instanceof CraftingScreen)) return;
        for (var child : event.getScreen().children()) if (child instanceof GridButton button) button.updatePlacement();
    }
}
