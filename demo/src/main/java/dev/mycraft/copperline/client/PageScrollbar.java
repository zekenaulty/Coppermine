package dev.mycraft.copperline.client;

import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;

/**
 * A slim scrollbar beside a paged inventory grid (#242). The thumb has one stop per page: drag it, click the track
 * above or below it, or turn the wheel over the bar. It has no tooltip, so it is always a clear place to scroll from
 * however full the grid is. Pages still change on the server; the bar only asks for one.
 */
final class PageScrollbar {
    static final int WIDTH = 6;
    /** How long a requested page is shown before the server's answer, so the thumb does not jump back mid-drag. */
    private static final long PENDING_MS = 600;
    private final int x, y, height;
    private final IntSupplier pages, page;
    private final IntConsumer select;
    private final BooleanSupplier usable, shown;
    private boolean dragging;
    private int grab;
    private int pending = -1;
    private long pendingAt;
    private double wheelRest;
    private long lastWheel;

    /**
     * @param usable whether the page may change now (for example, nothing on the cursor)
     * @param shown whether the grid this bar belongs to is on screen
     */
    PageScrollbar(int x, int y, int height, IntSupplier pages, IntSupplier page, IntConsumer select,
            BooleanSupplier usable, BooleanSupplier shown) {
        this.x = x; this.y = y; this.height = height;
        this.pages = pages; this.page = page; this.select = select; this.usable = usable; this.shown = shown;
    }

    boolean visible() { return shown.getAsBoolean() && pages.getAsInt() > 1; }
    boolean dragging() { return dragging; }
    boolean contains(double mx, double my) { return visible() && mx >= x && mx < x + WIDTH && my >= y && my < y + height; }

    /** The page the thumb shows: the one just asked for until the server answers, otherwise the current one. */
    int shownPage() {
        int n = pages.getAsInt(), actual = Math.clamp(page.getAsInt(), 0, Math.max(0, n - 1));
        if (pending < 0) return actual;
        if (pending == actual || pending >= n || !dragging && Util.getMillis() - pendingAt > PENDING_MS) { pending = -1; return actual; }
        return pending;
    }
    int thumbHeight() {
        int n = Math.max(1, pages.getAsInt());
        return Math.clamp(Math.round(height / (float) n), Math.min(10, height), height);
    }
    int thumbY(int p) {
        int n = pages.getAsInt();
        return n < 2 ? y : y + Math.round((height - thumbHeight()) * p / (float) (n - 1));
    }
    /** The page whose thumb position is nearest a thumb top at this height. */
    int pageAt(double thumbTop) {
        int n = pages.getAsInt(), travel = height - thumbHeight();
        if (n < 2 || travel <= 0) return 0;
        return Math.clamp(Math.round((float) ((thumbTop - y) / travel * (n - 1))), 0, n - 1);
    }

    private void request(int target) {
        int n = pages.getAsInt();
        if (n < 2 || !usable.getAsBoolean()) return;
        target = Math.clamp(target, 0, n - 1);
        if (target == shownPage()) return;
        pending = target; pendingAt = Util.getMillis();
        select.accept(target);
    }

    /** A press on the bar. True when the bar took it, including a press that may not change the page right now. */
    boolean click(double mx, double my, int button) {
        if (!contains(mx, my)) return false;
        if (button != 0 || !usable.getAsBoolean()) return true;
        int top = thumbY(shownPage());
        if (my >= top && my < top + thumbHeight()) { dragging = true; grab = (int) my - top; }
        else request(shownPage() + (my < top ? -1 : 1));
        return true;
    }
    boolean drag(double mx, double my) {
        if (!dragging) return false;
        if (!usable.getAsBoolean()) { dragging = false; return true; }
        request(pageAt(my - grab));
        return true;
    }
    boolean release() {
        if (!dragging) return false;
        dragging = false;
        return true;
    }
    /** The wheel over the bar turns one page per notch, whatever is held. */
    boolean scroll(double mx, double my, double dy) {
        if (!contains(mx, my)) return false;
        if (dy == 0 || !usable.getAsBoolean()) { wheelRest = 0; return true; }
        long now = Util.getMillis();
        if (now - lastWheel > 350 || Math.signum(wheelRest) != Math.signum(dy)) wheelRest = 0;
        lastWheel = now;
        wheelRest += Math.clamp(dy, -1.0, 1.0);
        if (Math.abs(wheelRest) >= .9999) {
            int step = wheelRest > 0 ? -1 : 1;
            wheelRest -= Math.signum(wheelRest);
            request(shownPage() + step);
        }
        return true;
    }

    void render(GuiGraphics g, int mx, int my) {
        if (!visible()) return;
        boolean live = usable.getAsBoolean(), hot = dragging || contains(mx, my);
        // A recessed brass-edged track and a raised thumb, matching the station slots.
        g.fill(x, y, x + WIDTH, y + height, 0xff614638);
        g.fill(x + 1, y + 1, x + WIDTH - 1, y + height - 1, hot ? 0xff3f3128 : 0xff4a3a2f);
        int top = thumbY(shownPage()), bottom = top + thumbHeight();
        int face = !live ? 0xff8a8d7c : dragging ? 0xffffe2a6 : hot ? 0xffe8c98a : 0xffcfae72;
        g.fill(x + 1, top, x + WIDTH - 1, bottom, face);
        g.fill(x + 1, top, x + WIDTH - 1, top + 1, live ? 0xfffff1cc : 0xffb4b6a6);
        g.fill(x + 1, bottom - 1, x + WIDTH - 1, bottom, live ? 0xff8d6c3f : 0xff6d6f61);
        if (thumbHeight() >= 12) {
            int mid = (top + bottom) / 2;
            int grip = live ? 0xff8d6c3f : 0xff6d6f61;
            g.fill(x + 2, mid - 2, x + WIDTH - 2, mid - 1, grip);
            g.fill(x + 2, mid + 1, x + WIDTH - 2, mid + 2, grip);
        }
    }
}
