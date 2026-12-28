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

    private static final String SMALL_CAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";

    /** Converts lowercase letters to small-caps matching Qrafty's Capitalized Font style natively in Minecraft. */
    public static String smallCaps(String text) {
        if (text == null || text.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 'a' && c <= 'z') {
                sb.append(SMALL_CAPS.charAt(c - 'a'));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
