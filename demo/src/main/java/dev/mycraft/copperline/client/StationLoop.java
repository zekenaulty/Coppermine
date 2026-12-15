package dev.mycraft.copperline.client;

/** Independent whole numbers of turns per minute keep every layer continuous at the seam. */
final class StationLoop {
    static final int PERIOD = 60_000;

    interface Paint {
        void fill(int left, int top, int right, int bottom, int argb);
    }

    static void draw(Paint paint, long millis, int x, int y, int w, int h, int color, boolean portrait) {
        double minute = Math.floorMod(millis, PERIOD) / (double) PERIOD;
        int unit = Math.max(1, Math.min(w, h) / 60);
        // Two highlights chase each other along the copper inlay.
        int perimeter = 2 * (w + h);
        for (int i = 0; i < 2; i++) {
            int head = (int) ((minute * (5 + i * 2) + i * 0.42) * perimeter);
            for (int j = 0; j < 7; j++) {
                int d = Math.floorMod(head - j * unit, perimeter);
                int u = d < w ? d : d < w + h ? w - unit : d < 2*w + h ? 2*w + h - d - unit : 0;
                int v = d < w ? 0 : d < w + h ? d - w : d < 2*w + h ? h - unit : perimeter - d - unit;
                int a = x + Math.clamp(u, 0, w - unit), b = y + Math.clamp(v, 0, h - unit);
                paint.fill(a, b, a + unit, b + unit, ((210 - j * 30) << 24) | 0xffdc89);
            }
        }
        if (!portrait) return;
        for (int i = 0; i < 9; i++) {
            double phase = (minute * (11 + i) + i * 0.618) % 1;
            double glow = Math.sin(Math.PI * phase);
            int alpha = (int) (245 * glow * glow);
            if (alpha < 8) continue;
            int a = x + (int) (w * (0.1 + (i * 0.317 % 0.8) + 0.045 * Math.sin(phase * 6.283 + i)));
            int b = y + (int) (h * (0.91 - phase * 0.81));
            int halo = ((alpha / 3) << 24) | color;
            paint.fill(a - unit, b, a + 2*unit, b + unit, halo);
            paint.fill(a, b - unit, a + unit, b + 2*unit, halo);
            paint.fill(a, b, a + unit, b + unit, (alpha << 24) | color);
        }
    }
}
