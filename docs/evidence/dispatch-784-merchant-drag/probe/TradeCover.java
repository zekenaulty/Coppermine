package dispatch.qa;

import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Set;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** Temporary client test only. F7 covers the active merchant. F8 samples client state. */
@Mod(value = "dispatchcoverqa", dist = Dist.CLIENT)
public final class TradeCover {
    private MerchantScreen screen;
    private AbstractContainerMenu menu;
    private int session;
    private boolean covered;
    private final Set<Integer> down = new HashSet<>();
    private int drags;
    private int rendered;
    private int tooltips;
    private final Field selected;

    public TradeCover() throws ReflectiveOperationException {
        selected = MerchantScreen.class.getDeclaredField("shopItem");
        selected.setAccessible(true);
        NeoForge.EVENT_BUS.register(this);
    }

    private boolean current(MerchantScreen s) {
        if (s != screen || s.getMenu() != menu) {
            screen = s;
            menu = s.getMenu();
            session++;
            down.clear();
            drags = 0;
            rendered = tooltips = 0;
            covered = false;
        }
        return covered;
    }

    private static String stack(ItemStack s) {
        if (s.isEmpty()) return "-";
        return BuiltInRegistries.ITEM.getKey(s.getItem()) + "*" + s.getCount()
            + (s.isComponentsPatchEmpty() ? "" : s.getComponentsPatch().toString());
    }

    private void observe(String event, int x, int y) {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null) return;
        var live = p.containerMenu;
        var log = new JsonObject();
        log.addProperty("tick", p.level().getGameTime());
        log.addProperty("event", event);
        log.addProperty("id", live.containerId);
        log.addProperty("cursor", stack(live.getCarried()));
        var inv = new JsonObject();
        for (int i = 0; i < p.getInventory().getContainerSize(); ++i) {
            var s = p.getInventory().getItem(i);
            if (!s.isEmpty()) inv.addProperty(Integer.toString(i), stack(s));
        }
        log.add("inventory", inv);
        if (mc.screen instanceof MerchantScreen s) {
            log.addProperty("covered", current(s));
            log.addProperty("session", session);
            log.addProperty("held", down.size());
            log.addProperty("dragEvents", drags);
            log.addProperty("renders", rendered);
            log.addProperty("tooltips", tooltips);
            log.addProperty("sameMenu", live == menu);
            log.addProperty("screenRef", System.identityHashCode(s));
            log.addProperty("menuRef", System.identityHashCode(menu));
            log.addProperty("hover", s.getSlotUnderMouse() == null ? -1 : s.getSlotUnderMouse().index);
            if (x >= 0) { log.addProperty("x", x); log.addProperty("y", y); }
            int row;
            try { row = selected.getInt(s); }
            catch (IllegalAccessException e) { throw new IllegalStateException(e); }
            log.addProperty("selected", row);
            var offers = s.getMenu().getOffers();
            if (row >= 0 && row < offers.size()) {
                var offer = offers.get(row);
                log.addProperty("price", stack(offer.getCostA()));
                log.addProperty("result", stack(offer.getResult()));
                log.addProperty("uses", offer.getUses());
            }
            for (int i = 0; i < 3; ++i) log.addProperty("slot" + i, stack(live.getSlot(i).getItem()));
        }
        System.out.println("MERCHANT_QA " + log);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void key(ScreenEvent.KeyPressed.Pre e) {
        int code = e.getKeyCode();
        if (code == GLFW.GLFW_KEY_F8 && e.getScreen() instanceof AbstractContainerScreen<?>) {
            e.setCanceled(true);
            observe("sample", -1, -1);
        } else if (e.getScreen() instanceof MerchantScreen s) {
            current(s);
            if (code == GLFW.GLFW_KEY_F7) {
                e.setCanceled(true);
                if (!down.isEmpty() || !s.getMenu().getCarried().isEmpty()) {
                    observe(!down.isEmpty() ? "refuse-down" : "refuse-cursor", -1, -1);
                    return;
                }
                covered = !covered;
                observe(covered ? "cover" : "return", -1, -1);
            } else {
                if (covered && code != GLFW.GLFW_KEY_ESCAPE) e.setCanceled(true);
                observe((e.isCanceled() ? "blocked-key-" : "pass-key-") + code, -1, -1);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void mouse(ScreenEvent.MouseButtonPressed.Pre e) {
        if (e.getScreen() instanceof MerchantScreen s) {
            if (current(s)) e.setCanceled(true);
            if (down.isEmpty()) drags = 0;
            down.add(e.getButton());
            observe((e.isCanceled() ? "blocked-mouse-" : "pass-mouse-") + e.getButton(),
                (int)e.getMouseX(), (int)e.getMouseY());
        }
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void up(ScreenEvent.MouseButtonReleased.Pre e) {
        if (e.getScreen() instanceof MerchantScreen s) {
            if (current(s)) e.setCanceled(true);
            down.remove(e.getButton());
            observe((e.isCanceled() ? "blocked-up-" : "pass-up-") + e.getButton(),
                (int)e.getMouseX(), (int)e.getMouseY());
        }
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void drag(ScreenEvent.MouseDragged.Pre e) {
        if (e.getScreen() instanceof MerchantScreen s) {
            if (current(s)) e.setCanceled(true);
            down.add(e.getMouseButton());
            drags++;
        }
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void scroll(ScreenEvent.MouseScrolled.Pre e) {
        if (e.getScreen() instanceof MerchantScreen s && current(s)) e.setCanceled(true);
    }

    // A direct screen click skips NeoForge's mouse events. Consume it before vanilla's slots.
    @SubscribeEvent
    public void shield(ScreenEvent.Init.Pre e) {
        if (!(e.getScreen() instanceof MerchantScreen s)) return;
        e.addListener(new GuiEventListener() {
            @Override public boolean mouseClicked(double x, double y, int button) {
                if (!current(s)) return false;
                observe("shield-click-" + button, (int) x, (int) y);
                return true;
            }
            @Override public void setFocused(boolean value) {}
            @Override public boolean isFocused() { return false; }
        });
    }

    // Count tooltip events without interfering with their drawing.
    @SubscribeEvent
    public void tooltip(RenderTooltipEvent.Pre e) {
        if (Minecraft.getInstance().screen == screen && screen != null) tooltips++;
    }

    // The dummy panel has no interactive content. Render its underlying merchant
    // once, with no hover, retaining the real pointer position for the next view.
    @SubscribeEvent
    public void hideHover(ScreenEvent.Render.Pre e) {
        if (e.getScreen() instanceof MerchantScreen s && current(s)) {
            e.setCanceled(true);
            s.renderWithTooltip(e.getGuiGraphics(), -1000, -1000, e.getPartialTick());
        }
    }

    @SubscribeEvent
    public void draw(ScreenEvent.Render.Post e) {
        if (!(e.getScreen() instanceof MerchantScreen s)) return;
        int x = s.getGuiLeft(), y = s.getGuiTop();
        var g = e.getGuiGraphics();
        var font = Minecraft.getInstance().font;
        boolean hold = current(s);
        rendered++;
        g.pose().pushPose();
        g.pose().translate(0, 0, 800);
        g.fill(x, y - 21, x + 276, y - 2, 0xff202828);
        g.drawString(font, "QA  /  " + (hold ? "Covered" : "Trades") + "   ·   menu " + menu.containerId
            + "   ·   F7 switch view", x + 7, y - 15, 0xfff8db9e, false);
        if (hold) {
            g.fill(x + 4, y + 4, x + 101, y + 160, 0xff30443e);
            g.drawString(font, "Dummy panel", x + 10, y + 12, 0xffffffff, false);
            g.drawString(font, "F7 to return", x + 10, y + 30, 0xffecd9ba, false);
            g.fill(x + 106, y + 28, x + 270, y + 63, 0xff404445);
            g.drawCenteredString(font, "Trade slots covered", x + 188, y + 42, 0xffffffff);
        }
        g.pose().popPose();
    }
}
