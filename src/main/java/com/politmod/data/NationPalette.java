package com.politmod.data;

/**
 * Curated heraldic color palette for nations on maps, badges, and borders.
 */
public final class NationPalette {
    public static final int[] COLORS = {
            0xD4A843, // Imperial Gold
            0xDC2626, // Crimson
            0x2563EB, // Royal Blue
            0x16A34A, // Emerald
            0x9333EA, // Tyrian Purple
            0xEA580C, // Amber Flame
            0x0D9488, // Teal
            0xDB2777, // Rose
            0x991B1B, // Burgundy
            0x1D4ED8, // Cobalt
            0x0284C7, // Azure
            0x059669, // Jade
            0x65A30D, // Olive Lime
            0xCA8A04, // Ochre
            0xB45309, // Bronze
            0x7C3AED, // Violet
            0x4F46E5, // Indigo
            0xC026D3, // Magenta
            0xE11D48, // Scarlet
            0x4D7C0F, // Military Olive
            0x64748B, // Steel Slate
            0x334155, // Gunmetal
            0xCBD5E1, // Titanium Silver
            0x18181B  // Obsidian
    };

    private NationPalette() {
    }

    public static int sanitize(int rgb) {
        int masked = rgb & 0xFFFFFF;
        return masked == 0 ? COLORS[0] : masked;
    }
}
