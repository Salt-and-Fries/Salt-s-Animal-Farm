package org.betterLostItems.salts_animal_farm.client.config;

import net.minecraft.client.gui.Font;

final class ConfigScreenStyle {
    static final int NORMAL_TEXT = 0xFFE8E8E8;
    static final int MUTED_TEXT = 0xFFA9A9A9;
    static final int ERROR_TEXT = 0xFFFF5555;
    static final int SECTION_TEXT = 0xFFFFD966;
    static final int ROW_BACKGROUND = 0x44101010;
    static final int ROW_HOVER_BACKGROUND = 0x66303030;
    static final int SELECTED_GREEN = 0xFF55DD77;
    static final int DARK_OUTLINE = 0xFF4D4D4D;
    static final int CARD_BACKGROUND = 0x77151515;
    static final int CARD_HOVER_BACKGROUND = 0x99282828;

    private ConfigScreenStyle() {
    }

    static String trimToWidth(Font font, String text, int width) {
        if (font.width(text) <= width) {
            return text;
        }

        return font.plainSubstrByWidth(text, Math.max(0, width - 9)) + "...";
    }
}
