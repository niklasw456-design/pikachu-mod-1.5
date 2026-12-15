package de.texturemixer.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Gemeinsame Zeichenhelfer für den modernen Glas-Look: runde Ecken, durchsichtige Flächen und weiche Leuchtränder.
 * Alles nur mit Rechtecken gezeichnet, deshalb unabhängig von Texturen.
 */
final class Fx {
    private Fx() {
    }

    /** Skaliert die Deckkraft einer ARGB-Farbe. */
    static int alpha(int argb, float f) {
        f = f < 0f ? 0f : Math.min(f, 1f);
        int a = Math.round((argb >>> 24) * f);
        return (a << 24) | (argb & 0xFFFFFF);
    }

    /** Wie weit die Ecke in Zeile d (0 = Kante) nach innen gerückt ist. */
    private static int inset(int d, int r) {
        double dy = r - d - 0.5;
        return r - (int) Math.round(Math.sqrt(Math.max(0.0, r * r - dy * dy)));
    }

    /** Gefülltes Rechteck mit runden Ecken (oben und/oder unten). */
    static void roundRect(GuiGraphicsExtractor c, int x, int y, int w, int h, int r, int color,
                          boolean top, boolean bottom) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        r = Math.min(r, (Math.min(w, h) - 1) / 2);
        if (r < 2) {
            c.fill(x, y, x + w, y + h, color);
            return;
        }
        int rt = top ? r : 0;
        int rb = bottom ? r : 0;
        for (int row = 0; row < rt; row++) {
            int in = inset(row, r);
            c.fill(x + in, y + row, x + w - in, y + row + 1, color);
        }
        if (h - rt - rb > 0) c.fill(x, y + rt, x + w, y + h - rb, color);
        for (int row = 0; row < rb; row++) {
            int in = inset(row, r);
            c.fill(x + in, y + h - 1 - row, x + w - in, y + h - row, color);
        }
    }

    static void roundRect(GuiGraphicsExtractor c, int x, int y, int w, int h, int r, int color) {
        roundRect(c, x, y, w, h, r, color, true, true);
    }

    /** Fläche mit 1 px Rand und runden Ecken; Füllung und Rand dürfen durchsichtig sein. */
    static void panel(GuiGraphicsExtractor c, int x, int y, int w, int h, int fill, int border, int r) {
        r = Math.min(r, (Math.min(w, h) - 1) / 2);
        if (r < 2) {
            if ((fill >>> 24) != 0) c.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
            if ((border >>> 24) != 0) {
                c.fill(x, y, x + w, y + 1, border);
                c.fill(x, y + h - 1, x + w, y + h, border);
                c.fill(x, y + 1, x + 1, y + h - 1, border);
                c.fill(x + w - 1, y + 1, x + w, y + h - 1, border);
            }
            return;
        }
        for (int d = 0; d < r; d++) {
            int in = inset(d, r);
            int[] rows = {y + d, y + h - 1 - d};
            for (int ry : rows) {
                if (d == 0) {
                    c.fill(x + in, ry, x + w - in, ry + 1, border);
                } else {
                    int bEnd = Math.max(in + 1, inset(d - 1, r));
                    c.fill(x + in, ry, x + bEnd, ry + 1, border);
                    c.fill(x + w - bEnd, ry, x + w - in, ry + 1, border);
                    c.fill(x + bEnd, ry, x + w - bEnd, ry + 1, fill);
                }
            }
        }
        c.fill(x, y + r, x + 1, y + h - r, border);
        c.fill(x + w - 1, y + r, x + w, y + h - r, border);
        c.fill(x + 1, y + r, x + w - 1, y + h - r, fill);
    }

    /** Weicher Leuchtrand um eine Fläche (mehrere durchsichtige runde Schichten). */
    static void glow(GuiGraphicsExtractor c, int x, int y, int w, int h, int r, int color, float strength) {
        if (strength <= 0.01f) return;
        for (int i = 7; i >= 1; i--) {
            int e = i * 2;
            roundRect(c, x - e, y - e, w + 2 * e, h + 2 * e, r + e, alpha(color, 0.045f * strength));
        }
    }

    static float clamp01(float t) {
        return t < 0f ? 0f : Math.min(t, 1f);
    }

    static float easeOut(float t) {
        t = clamp01(t);
        float u = 1f - t;
        return 1f - u * u * u;
    }
}
