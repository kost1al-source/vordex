package com.politmod.client.gui;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Pixel-crisp batched rounded rectangle, gradient, and divider helpers for PolitScreen.
 */
public final class GuiPrimitives {
    private GuiPrimitives() {
    }

    public static void fillRoundedRect(GuiGraphics g, int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0) {
            return;
        }
        int r = Math.min(radius, Math.min(w / 2, h / 2));
        if (r <= 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        for (int row = 0; row < r; row++) {
            int inset = cornerInset(row, h, r);
            g.fill(x + inset, y + row, x + w - inset, y + row + 1, color);
            int botRow = h - 1 - row;
            g.fill(x + inset, y + botRow, x + w - inset, y + botRow + 1, color);
        }
        if (h > r * 2) {
            g.fill(x, y + r, x + w, y + h - r, color);
        }
    }

    public static void fillRoundedGradient(GuiGraphics g, int x, int y, int w, int h, int radius, int topColor, int bottomColor) {
        if (w <= 0 || h <= 0) {
            return;
        }
        int r = Math.min(radius, Math.min(w / 2, h / 2));
        if (r <= 0) {
            g.fillGradient(x, y, x + w, y + h, topColor, bottomColor);
            return;
        }
        float denom = Math.max(1f, (float) (h - 1));
        for (int row = 0; row < r; row++) {
            int inset = cornerInset(row, h, r);
            g.fill(x + inset, y + row, x + w - inset, y + row + 1, lerpArgb(topColor, bottomColor, row / denom));
            int botRow = h - 1 - row;
            g.fill(x + inset, y + botRow, x + w - inset, y + botRow + 1, lerpArgb(topColor, bottomColor, botRow / denom));
        }
        if (h > r * 2) {
            int midTop = lerpArgb(topColor, bottomColor, r / denom);
            int midBot = lerpArgb(topColor, bottomColor, (h - r - 1) / denom);
            g.fillGradient(x, y + r, x + w, y + h - r, midTop, midBot);
        }
    }

    public static void drawRoundedOutline(GuiGraphics g, int x, int y, int w, int h, int radius, int color) {
        if (w <= 1 || h <= 1) {
            return;
        }
        int r = Math.min(radius, Math.min(w / 2, h / 2));
        if (r <= 0) {
            g.renderOutline(x, y, w, h, color);
            return;
        }
        for (int row = 0; row < r; row++) {
            int inset = cornerInset(row, h, r);
            if (row == 0) {
                g.fill(x + inset, y, x + w - inset, y + 1, color);
                g.fill(x + inset, y + h - 1, x + w - inset, y + h, color);
            } else {
                int prevInset = cornerInset(row - 1, h, r);
                int span = Math.max(1, prevInset - inset);
                g.fill(x + inset, y + row, x + inset + span, y + row + 1, color);
                g.fill(x + w - inset - span, y + row, x + w - inset, y + row + 1, color);

                int botRow = h - 1 - row;
                g.fill(x + inset, y + botRow, x + inset + span, y + botRow + 1, color);
                g.fill(x + w - inset - span, y + botRow, x + w - inset, y + botRow + 1, color);
            }
        }
        if (h > r * 2) {
            g.fill(x, y + r, x + 1, y + h - r, color);
            g.fill(x + w - 1, y + r, x + w, y + h - r, color);
        }
    }

    public static void drawGoldDivider(GuiGraphics g, int x, int y, int w) {
        if (w <= 8) {
            g.fill(x, y, x + w, y + 1, 0xFF8C6B28);
            return;
        }
        g.fill(x, y, x + w, y + 1, 0xFF7B6024);
        g.fill(x + 1, y, x + Math.max(2, w - 16), y + 1, 0xFFB88D33);
        g.fill(x + w - 10, y, x + w - 8, y + 1, 0xFFD4A843);
        g.fill(x + w - 5, y, x + w - 4, y + 1, 0xFF9C7A2F);
    }

    private static int cornerInset(int row, int h, int r) {
        int dy = -1;
        if (row < r) {
            dy = r - 1 - row;
        } else if (row >= h - r) {
            dy = row - (h - r);
        }
        if (dy < 0) {
            return 0;
        }
        double dist = Math.sqrt((double) r * r - (double) dy * dy);
        return Math.max(0, r - (int) Math.round(dist));
    }

    private static int lerpArgb(int c1, int c2, float t) {
        int a1 = (c1 >>> 24) & 0xFF;
        int r1 = (c1 >>> 16) & 0xFF;
        int g1 = (c1 >>> 8) & 0xFF;
        int b1 = c1 & 0xFF;

        int a2 = (c2 >>> 24) & 0xFF;
        int r2 = (c2 >>> 16) & 0xFF;
        int g2 = (c2 >>> 8) & 0xFF;
        int b2 = c2 & 0xFF;

        int a = Math.round(a1 + (a2 - a1) * t);
        int r = Math.round(r1 + (r2 - r1) * t);
        int g = Math.round(g1 + (g2 - g1) * t);
        int b = Math.round(b1 + (b2 - b1) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
