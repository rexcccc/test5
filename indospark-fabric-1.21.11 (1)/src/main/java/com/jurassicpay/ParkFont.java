package com.jurassicpay;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Bold chunky arcade/pixel typography helpers for Indo'sPark / Jurassic Reborn.
 * Uses Minecraft's native bold pixel glyphs so headers, buttons, and totals
 * stay razor-sharp at every GUI scale with zero blurry TTF artifacts.
 */
public final class ParkFont {
    private ParkFont() {}

    public static MutableComponent bold(String text) {
        return Component.literal(text == null ? "" : text).withStyle(ChatFormatting.BOLD);
    }

    public static int width(net.minecraft.client.gui.Font font, String text) {
        return font.width(bold(text));
    }
}
