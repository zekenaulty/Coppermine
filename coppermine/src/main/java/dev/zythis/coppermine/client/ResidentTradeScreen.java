package dev.zythis.coppermine.client;

import dev.zythis.coppermine.CommissionSession;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;

/** One merchant screen and one real menu. The second page has widgets but no trade slots. */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class ResidentTradeScreen extends MerchantScreen {
    private final CommissionSession session;
    private final Set<Integer> held = new HashSet<>();
    private final Notices notices;
    private Button trades, commissions;
    private boolean showing;
    private int tabPress = -1;

    @SubscribeEvent public static void opening(ScreenEvent.Opening event) {
        var player = Minecraft.getInstance().player;
        if (player != null && event.getNewScreen() instanceof MerchantScreen merchant
                && merchant.getClass() == MerchantScreen.class && CommissionSession.of(merchant.getMenu()) != null)
            event.setNewScreen(new ResidentTradeScreen(merchant, player.getInventory()));
    }

    private ResidentTradeScreen(MerchantScreen original, Inventory inventory) {
        super(original.getMenu(), inventory, original.getTitle());
        session = CommissionSession.of(menu);
        notices = new Notices();
    }

    private int tabX() { return (width - imageWidth) / 2; }
    private int tabY() { return Math.max(0, Math.min(topPos, height - CommissionPanel.HEIGHT) - 18); }

    @Override protected void init() {
        super.init();
        trades = addRenderableWidget(StationUi.button(Component.literal("Trades"), b -> {})
            .bounds(tabX(), tabY(), 70, 17).build());
        trades.active = false;
        commissions = addRenderableWidget(StationUi.button(Component.literal("Commissions"), b -> openNotices())
            .bounds(tabX() + 72, tabY(), 150, 17).build());
        notices.init(minecraft, width, height);
        updateTabs();
    }

    private void updateTabs() {
        var data = session.snapshot();
        trades.visible = commissions.visible = !data.isEmpty();
        commissions.setMessage(Component.literal(data.getBoolean("Ready") ? "Commissions · Built" : "Commissions"));
        commissions.active = held.isEmpty() && !isQuickCrafting && menu.getCarried().isEmpty();
    }

    private void openNotices() {
        if (!commissions.visible || !held.isEmpty() || isQuickCrafting || !menu.getCarried().isEmpty()) return;
        hoveredSlot = null;
        setFocused(null);
        notices.panel.sync();
        showing = true;
    }

    @Override protected void containerTick() {
        super.containerTick();
        updateTabs();
        if (showing) notices.panel.sync();
    }

    @Override public void render(GuiGraphics g, int x, int y, float delta) {
        if (showing) notices.renderWithTooltip(g, x, y, delta);
        else super.render(g, x, y, delta);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (showing) {
            notices.mouseClicked(x, y, button);
            if (!showing) tabPress = button;
            return true;
        }
        // Consume the whole tab click, including a release over the inventory. A different held
        // button or carried stack stays on Trades until the player finishes that gesture there.
        if (trades.visible && x >= tabX() && x < tabX() + 222 && y >= tabY() && y < tabY() + 17) {
            tabPress = button;
            updateTabs();
            commissions.mouseClicked(x, y, button);
            return true;
        }
        held.add(button);
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (showing || button == tabPress) return true;
        held.add(button);
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        held.remove(button);
        if (button == tabPress) {
            tabPress = -1;
            return true;
        }
        if (showing) {
            notices.mouseReleased(x, y, button);
            return true;
        }
        return super.mouseReleased(x, y, button);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (!showing) return super.mouseScrolled(x, y, dx, dy);
        notices.mouseScrolled(x, y, dx, dy);
        return true;
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (!showing) return super.keyPressed(key, scan, modifiers);
        if (key == GLFW.GLFW_KEY_ESCAPE || minecraft.options.keyInventory.matches(key, scan)) onClose();
        else notices.keyPressed(key, scan, modifiers);
        return true;
    }

    @Override public boolean keyReleased(int key, int scan, int modifiers) {
        return showing || super.keyReleased(key, scan, modifiers);
    }

    @Override public boolean charTyped(char character, int modifiers) {
        return showing || super.charTyped(character, modifiers);
    }

    /** An embedded widget host, never installed as Minecraft's screen. Closing still belongs to MerchantScreen. */
    private final class Notices extends Screen {
        final CommissionPanel panel;

        Notices() {
            super(Component.literal("Commissions"));
            panel = new CommissionPanel(session, menu.containerId, title, true);
        }

        @Override protected void init() {
            addRenderableWidget(StationUi.button(Component.literal("Trades"), b -> showing = false)
                .bounds(tabX(), tabY(), 70, 17).build());
            addRenderableWidget(StationUi.button(title, b -> {})
                .bounds(tabX() + 72, tabY(), 150, 17).build()).active = false;
            panel.init((width - CommissionPanel.WIDTH) / 2, tabY() + 18, this::addRenderableWidget);
        }

        @Override public void renderBackground(GuiGraphics g, int x, int y, float delta) {
            super.renderBackground(g, x, y, delta);
            panel.draw(g, x, y);
        }

        @Override public void render(GuiGraphics g, int x, int y, float delta) {
            super.render(g, x, y, delta);
            panel.tooltips(g, x, y);
        }

        @Override public boolean mouseClicked(double x, double y, int button) {
            return panel.mouseClicked(x, y, button) || super.mouseClicked(x, y, button);
        }

        @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
            return panel.mouseScrolled(x, y, dx, dy) || super.mouseScrolled(x, y, dx, dy);
        }
    }
}
