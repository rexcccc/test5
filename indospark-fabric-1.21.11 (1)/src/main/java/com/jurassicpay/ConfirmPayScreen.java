package com.jurassicpay;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.math.BigDecimal;

/**
 * Clean, themed High-Voltage /pay confirmation modal matching the Raptor Squad dashboard.
 * Uses custom dark buttons (zero vanilla grey widgets), bolted rivets, hazard header bar,
 * amount hero box, command preview chip, and an optional 1.5s confirm safety cooldown.
 */
public class ConfirmPayScreen extends Screen {
    private static final long COOLDOWN_MS = 1500L;

    private final Screen parent;
    private final String recipient;
    private final BigDecimal amount;
    private final String rawCommand;
    private final long openedMs;

    private int mx0, my0, mw, mh;
    private int abortX, abortY, abortW, abortH;
    private int okX, okY, okW, okH;
    private int closeX, closeY;

    public ConfirmPayScreen(Screen parent, String recipient, BigDecimal amount, String rawCommand) {
        super(Component.literal("High-Voltage Transfer"));
        this.parent = parent;
        this.recipient = recipient;
        this.amount = amount;
        this.rawCommand = rawCommand.startsWith("/") ? rawCommand.substring(1) : rawCommand;
        this.openedMs = System.currentTimeMillis();
    }

    private boolean isCooldownActive() {
        return JurassicPayConfig.get().confirmCooldown && (System.currentTimeMillis() - openedMs) < COOLDOWN_MS;
    }

    private float cooldownProgress() {
        if (!JurassicPayConfig.get().confirmCooldown) return 1f;
        return Math.max(0f, Math.min(1f, (System.currentTimeMillis() - openedMs) / (float) COOLDOWN_MS));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();

        if (hit(mx, my, closeX, closeY, 16, 16) || hit(mx, my, abortX, abortY, abortW, abortH)) {
            Minecraft.getInstance().setScreen(parent);
            return true;
        }
        if (hit(mx, my, okX, okY, okW, okH)) {
            if (!isCooldownActive()) {
                Minecraft mc = Minecraft.getInstance();
                JurassicPayClient.allowNextPay = true;
                if (mc.getConnection() != null) {
                    mc.getConnection().sendCommand(rawCommand);
                }
                mc.setScreen(parent);
            }
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Theme.SquadTheme th = Theme.active();
        JurassicPayConfig cfg = JurassicPayConfig.get();

        // Dim live world
        g.fill(0, 0, width, height, 0x99000000);

        mw = 264;
        mh = 148;
        mx0 = (width - mw) / 2;
        my0 = (height - mh) / 2;

        // Theme-matched animated GFX aura around the box (Velo=fire, Star=space, Ogre=forest, Grim=water)
        double timeSec = (System.currentTimeMillis() - openedMs) / 1000.0;
        float textPulse = (float) (0.5 + 0.5 * Math.sin(timeSec * 3.8));
        drawThemedFrame(g, mx0, my0, mw, mh, th, timeSec);

        // Clean solid pulsing border & header color per theme (no blurry halo!)
        int bdA = switch (th) {
            case ECHO -> 0xFFFB923C;
            case DELTA -> 0xFF22C55E;
            case CHARLIE -> 0xFF06B6D4;
            default -> 0xFFDC2626;
        };
        int bdB = switch (th) {
            case ECHO -> 0xFFFDE68A;
            case DELTA -> 0xFF86EFAC;
            case CHARLIE -> 0xFF67E8F9;
            default -> 0xFFF97316;
        };
        int hdrA = switch (th) {
            case ECHO -> 0xFFFDE68A;
            case DELTA -> 0xFF4ADE80;
            case CHARLIE -> 0xFF67E8F9;
            default -> 0xFFFBBF24;
        };
        int hdrB = switch (th) {
            case ECHO -> 0xFFFFFBEB;
            case DELTA -> 0xFFFDE68A;
            case CHARLIE -> 0xFFA5F3FC;
            default -> 0xFFEF4444;
        };
        int pulseBd = Theme.mix(bdA, bdB, (float) (0.5 + 0.5 * Math.sin(timeSec * 4.5)));
        int pulseHdr = Theme.mix(hdrA, hdrB, textPulse);

        // Drop shadow & main translucent paddock card
        g.fill(mx0 + 4, my0 + 4, mx0 + mw + 4, my0 + mh + 4, 0x99000000);
        g.fill(mx0, my0, mx0 + mw, my0 + mh, Theme.withAlpha(th.bg, Math.max(0.85f, cfg.getPopupOpacity())));
        drawBorder(g, mx0, my0, mw, mh, pulseBd);

        // Header bar with themed caution ticks
        g.fill(mx0 + 1, my0 + 1, mx0 + mw - 1, my0 + 24, Theme.mix(th.bg, th.panel, 0.75f));
        g.fill(mx0 + 1, my0 + 24, mx0 + mw - 1, my0 + 25, pulseBd);
        for (int sx = mx0 + 2; sx < mx0 + mw - 8; sx += 18) {
            g.fill(sx, my0 + 1, sx + 8, my0 + 3, pulseHdr);
        }

        // Warning icon badge
        g.fill(mx0 + 8, my0 + 6, mx0 + 20, my0 + 19, Theme.mix(th.bg, bdA, 0.35f));
        g.fill(mx0 + 13, my0 + 8, mx0 + 15, my0 + 14, pulseHdr);
        g.fill(mx0 + 13, my0 + 16, mx0 + 15, my0 + 18, pulseHdr);

        g.drawString(font, ParkFont.bold("HIGH-VOLTAGE /PAY"), mx0 + 25, my0 + 9, pulseHdr, false);

        // Top-right X close button
        closeX = mx0 + mw - 20;
        closeY = my0 + 4;
        boolean closeHov = hit(mouseX, mouseY, closeX, closeY, 16, 16);
        g.fill(closeX, closeY, closeX + 16, closeY + 16, closeHov ? Theme.INGEN_RED : th.panel);
        drawBorder(g, closeX, closeY, 16, 16, closeHov ? Theme.INGEN_RED : th.border);
        g.drawString(font, "X", closeX + 8 - font.width("X") / 2, closeY + 4, closeHov ? 0xFFFFFFFF : Theme.CREAM_TEXT, false);

        // Bolted corner rivets
        int rivet = Theme.mix(th.bg, Theme.INGEN_RED, 0.65f);
        g.fill(mx0 + 5, my0 + mh - 7, mx0 + 7, my0 + mh - 5, rivet);
        g.fill(mx0 + mw - 7, my0 + mh - 7, mx0 + mw - 5, my0 + mh - 5, rivet);

        // Amount hero card
        int hx = mx0 + 14, hy = my0 + 34, hw = mw - 28, hh = 52;
        g.fill(hx, hy, hx + hw, hy + hh, th.sparkBg);
        drawBorder(g, hx, hy, hw, hh, th.border);
        g.fill(hx, hy, hx + 3, hy + hh, Theme.AMBER_GOLD);

        g.drawCenteredString(font, "SENDING TO " + recipient.toUpperCase(), width / 2, hy + 8, th.muted);
        // Scale amount cleanly with MC 1.21.11 Matrix3x2fStack
        String amtStr = Money.format(amount);
        g.pose().pushMatrix();
        float sc = 1.6f;
        g.pose().translate(width / 2f - (ParkFont.width(font, amtStr) * sc) / 2f, hy + 21);
        g.pose().scale(sc, sc);
        g.drawString(font, ParkFont.bold(amtStr), 0, 0, Theme.mix(Theme.CREAM_TEXT, hdrB, textPulse * 0.45f), true);
        g.pose().popMatrix();

        // Command preview chip
        int cy = hy + hh + 7;
        String cmdStr = "/" + rawCommand;
        int cw = Math.min(hw, font.width(cmdStr) + 18);
        int cx = (width - cw) / 2;
        g.fill(cx, cy, cx + cw, cy + 16, th.panel);
        drawBorder(g, cx, cy, cw, 16, th.border);
        g.drawCenteredString(font, cmdStr, width / 2, cy + 4, th.accentSoft);

        // Custom dark action buttons (Abort left, Confirm right)
        abortW = (hw - 10) / 2;
        abortH = 22;
        abortX = hx;
        abortY = my0 + mh - abortH - 12;

        okW = abortW;
        okH = abortH;
        okX = hx + abortW + 10;
        okY = abortY;

        boolean abortHov = hit(mouseX, mouseY, abortX, abortY, abortW, abortH);
        g.fill(abortX, abortY, abortX + abortW, abortY + abortH, abortHov ? Theme.mix(th.panel, Theme.INGEN_RED, 0.28f) : th.panel);
        drawBorder(g, abortX, abortY, abortW, abortH, abortHov ? Theme.INGEN_RED : th.border);
        g.drawString(font, "Abort", abortX + (abortW - font.width("Abort")) / 2, abortY + 7, abortHov ? 0xFFFFFFFF : Theme.CREAM_TEXT, false);

        boolean cooling = isCooldownActive();
        boolean okHov = !cooling && hit(mouseX, mouseY, okX, okY, okW, okH);
        int okBg = cooling ? th.panel : (okHov ? Theme.mix(th.bg, Theme.JUNGLE_GREEN, 0.35f) : Theme.mix(th.bg, Theme.JUNGLE_GREEN, 0.20f));
        int okBd = cooling ? th.border : Theme.JUNGLE_GREEN;
        g.fill(okX, okY, okX + okW, okY + okH, okBg);
        if (cooling) {
            int pw = Math.round(cooldownProgress() * (okW - 2));
            g.fill(okX + 1, okY + okH - 3, okX + 1 + pw, okY + okH - 1, Theme.AMBER_GOLD);
            long left = Math.max(1, (COOLDOWN_MS - (System.currentTimeMillis() - openedMs) + 99) / 100);
            g.drawCenteredString(font, String.format("Wait %.1fs", left / 10.0), okX + okW / 2, okY + 7, Theme.AMBER_GOLD);
        } else {
            g.drawString(font, ParkFont.bold("Confirm /pay"), okX + (okW - ParkFont.width(font, "Confirm /pay")) / 2, okY + 7, Theme.JUNGLE_GREEN, false);
        }
        drawBorder(g, okX, okY, okW, okH, okBd);

        super.render(g, mouseX, mouseY, partialTick);
    }

    private void drawThemedFrame(GuiGraphics g, int x, int y, int w, int h, Theme.SquadTheme th, double t) {
        switch (th) {
            case ECHO -> drawSpaceFrame(g, x, y, w, h, t);
            case DELTA -> drawForestFrame(g, x, y, w, h, t);
            case CHARLIE -> drawWaterFrame(g, x, y, w, h, t);
            default -> drawFieryFrame(g, x, y, w, h, t);
        }
    }

    private void drawSpaceFrame(GuiGraphics g, int x, int y, int w, int h, double t) {
        float pulse = (float) (0.5 + 0.5 * Math.sin(t * 2.4));
        // Layered deep-space nebula halos (indigo, violet, warm amber)
        g.fill(x - 22, y - 20, x + w + 22, y + h + 20, Theme.withAlpha(0xFF0F172A, 0.42f));
        g.fill(x - 16, y - 14, x + w / 2 + 20, y + h / 2 + 10, Theme.withAlpha(0xFF4338CA, 0.20f + 0.06f * pulse));
        g.fill(x + w / 2 - 20, y + h / 2 - 12, x + w + 16, y + h + 14, Theme.withAlpha(0xFF7C2D12, 0.18f + 0.06f * pulse));
        g.fill(x - 6, y - 6, x + w + 6, y + h + 6, Theme.withAlpha(0xFFFB923C, 0.14f + 0.08f * pulse));
        // Mini ringed planet tucked off top-left corner
        int px = x - 14, py = y - 12;
        g.fill(px - 6, py - 1, px + 7, py + 1, Theme.withAlpha(0xFFFDBA74, 0.65f));
        g.fill(px - 3, py - 3, px + 4, py + 4, 0xFFEA580C);
        g.fill(px - 2, py - 2, px + 1, py + 1, 0xFFFDE68A);
        // Dense twinkling starfield strictly around the border frame
        for (int i = 0; i < 36; i++) {
            int side = i % 4;
            int sx, sy;
            if (side == 0) {
                sx = x - 18 + ((i * 53) % (w + 36));
                sy = y - 6 - ((i * 11) % 14);
            } else if (side == 1) {
                sx = x - 18 + ((i * 61) % (w + 36));
                sy = y + h + 4 + ((i * 9) % 14);
            } else if (side == 2) {
                sx = x - 6 - ((i * 7) % 15);
                sy = y - 10 + ((i * 37) % (h + 20));
            } else {
                sx = x + w + 4 + ((i * 7) % 15);
                sy = y - 10 + ((i * 41) % (h + 20));
            }
            float tw = (float) (0.35 + 0.65 * Math.sin(t * 4.2 + i * 1.7));
            int col = Theme.withAlpha((i % 5 == 0) ? 0xFFFDE68A : ((i % 2 == 0) ? 0xFFFFFFFF : 0xFF93C5FD), tw);
            if (i % 7 == 0) {
                g.fill(sx - 3, sy, sx + 4, sy + 1, col);
                g.fill(sx, sy - 3, sx + 1, sy + 4, col);
                g.fill(sx - 1, sy - 1, sx + 2, sy + 2, Theme.withAlpha(0xFFFFFFFF, tw));
            } else {
                g.fill(sx, sy, sx + (i % 3 == 0 ? 2 : 1), sy + (i % 3 == 0 ? 2 : 1), col);
            }
        }
        // Bright diagonal shooting star with fading tail across top-right
        float sp = (float) ((t * 0.36) % 1.0);
        int stx = x + 10 + Math.round(sp * (w - 20));
        int sty = y - 16 + Math.round(sp * 8);
        for (int k = 1; k <= 8; k++) {
            g.fill(stx - k * 3, sty - k / 2, stx - k * 3 + 3, sty - k / 2 + 1, Theme.withAlpha(0xFFFDE68A, 0.55f * (1f - k / 9f)));
        }
        g.fill(stx - 1, sty - 1, stx + 2, sty + 2, 0xFFFFFFFF);
    }

    private void drawForestFrame(GuiGraphics g, int x, int y, int w, int h, double t) {
        float pulse = (float) (0.5 + 0.5 * Math.sin(t * 2.2));
        // Soft mossy forest glow
        g.fill(x - 10, y - 10, x + w + 10, y + h + 10, Theme.withAlpha(0xFF052E16, 0.38f));
        g.fill(x - 5, y - 5, x + w + 5, y + h + 5, Theme.withAlpha(0xFF16A34A, 0.16f + 0.06f * pulse));
        // Organic overlapping canopy clusters along the top corners & edge (varied heights, not uniform bricks)
        int[] cOff = {4, 24, 52, 84, 118, 152, 188, 218, 242};
        int[] cRad = {12, 9, 7, 10, 6, 8, 11, 8, 12};
        for (int i = 0; i < cOff.length; i++) {
            int cx = x + cOff[i];
            int r = cRad[i];
            g.fill(cx - r, y - r / 2, cx + r, y + 2, 0xFF14532D);
            g.fill(cx - r + 2, y - r + 1, cx + r - 2, y + 1, 0xFF15803D);
            g.fill(cx - r / 2, y - r - 1, cx + r / 2, y - r / 2 + 2, 0xFF4ADE80);
            if (i % 2 == 0) g.fill(cx - 2, y - r, cx + 2, y - r + 2, 0xFF86EFAC);
        }
        // Draped trailing vines hanging asymmetrically down left & right sides with leaf sprigs
        for (int side = 0; side < 2; side++) {
            int vxBase = (side == 0) ? (x - 4) : (x + w + 1);
            int vineLen = (side == 0) ? h - 22 : h - 38;
            for (int vy = 0; vy < vineLen; vy += 6) {
                int sw = (int) Math.round(Math.sin(t * 2.1 + vy * 0.06 + side * 2.0) * 2.0);
                g.fill(vxBase + sw, y + vy, vxBase + 3 + sw, y + vy + 6, 0xFF166534);
                if (vy % 12 == 0) {
                    int lx = (side == 0) ? (vxBase + sw - 4) : (vxBase + sw + 2);
                    g.fill(lx, y + vy + 1, lx + 5, y + vy + 4, 0xFF22C55E);
                    g.fill(lx + 1, y + vy + 1, lx + 3, y + vy + 2, 0xFF86EFAC);
                }
            }
        }
        // Subtle mossy base strip at bottom corners
        g.fill(x - 4, y + h - 2, x + 56, y + h + 4, 0xFF166534);
        g.fill(x + w - 56, y + h - 2, x + w + 4, y + h + 4, 0xFF166534);
        g.fill(x + 2, y + h - 1, x + 38, y + h + 2, 0xFF4ADE80);
        g.fill(x + w - 38, y + h - 1, x + w - 2, y + h + 2, 0xFF4ADE80);
        // Drifting golden fireflies with soft halos
        for (int f = 0; f < 10; f++) {
            int side = f % 2;
            int fx = (side == 0 ? x - 16 : x + w + 8) + (int) Math.round(Math.sin(t * 1.6 + f * 1.9) * 5);
            int fy = y + 8 + ((f * 27) % Math.max(1, h - 10)) + (int) Math.round(Math.cos(t * 1.3 + f) * 4);
            float fa = (float) (0.35 + 0.65 * Math.sin(t * 3.4 + f * 2.1));
            g.fill(fx - 1, fy - 1, fx + 3, fy + 3, Theme.withAlpha(0xFF84CC16, 0.28f * fa));
            g.fill(fx, fy, fx + 2, fy + 2, Theme.withAlpha(0xFFFEF08A, fa));
        }
    }

    private void drawWaterFrame(GuiGraphics g, int x, int y, int w, int h, double t) {
        float pulse = (float) (0.5 + 0.5 * Math.sin(t * 2.8));
        // Layered abyssal teal glow
        g.fill(x - 12, y - 10, x + w + 12, y + h + 10, Theme.withAlpha(0xFF082F49, 0.38f));
        g.fill(x - 6, y - 6, x + w + 6, y + h + 6, Theme.withAlpha(0xFF06B6D4, 0.16f + 0.08f * pulse));
        // Dual-layer rolling tidal wave crest across the top edge with translucent foam
        for (int wx = x - 6; wx < x + w + 6; wx += 3) {
            int wBack = (int) Math.round(Math.sin(t * 3.4 + wx * 0.075) * 3.5);
            int wFront = (int) Math.round(Math.cos(t * 4.2 + wx * 0.095) * 3.0);
            g.fill(wx, y - 9 + wBack, wx + 3, y + 1, Theme.withAlpha(0xFF0369A1, 0.85f));
            g.fill(wx, y - 6 + wFront, wx + 3, y + 1, Theme.withAlpha(0xFF06B6D4, 0.90f));
            g.fill(wx, y - 8 + wFront, wx + 3, y - 5 + wFront, Theme.withAlpha(0xFFE0F2FE, 0.92f));
        }
        // Glossy multi-size bubbles with crisp white specular glint rising up sides
        for (int b = 0; b < 18; b++) {
            float p = (float) (((t * (0.28 + (b % 3) * 0.10)) + b * 0.065) % 1.0);
            int side = b % 2;
            int bx = (side == 0 ? x - 16 + (b % 3) * 4 : x + w + 6 + (b % 3) * 4) + (int) Math.round(Math.sin(t * 2.6 + b * 1.3) * 3);
            int by = y + h + 4 - Math.round(p * (h + 26));
            int sz = (b % 4 == 0) ? 7 : ((b % 2 == 0) ? 5 : 3);
            float ba = (0.45f + 0.45f * (1f - p));
            g.fill(bx, by, bx + sz, by + sz, Theme.withAlpha(0xFF06B6D4, 0.25f * ba));
            drawBorder(g, bx, by, sz, sz, Theme.withAlpha(0xFF67E8F9, ba));
            if (sz >= 5) g.fill(bx + 1, by + 1, bx + 2, by + 2, Theme.withAlpha(0xFFFFFFFF, 0.92f * ba));
        }
        // Shimmering water pool edge along the bottom
        g.fill(x - 4, y + h, x + w + 4, y + h + 4, Theme.withAlpha(0xFF0E7490, 0.72f));
        for (int sx = x; sx < x + w; sx += 16) {
            int off = (int) Math.round(Math.sin(t * 3.0 + sx * 0.1) * 3);
            g.fill(sx + off, y + h + 1, sx + off + 8, y + h + 2, Theme.withAlpha(0xFFA5F3FC, 0.65f));
        }
    }

    private void drawFieryFrame(GuiGraphics g, int x, int y, int w, int h, double t) {
        // 1) Soft pulsing corner-rounded heat glow behind the flames
        float pulse = (float) (0.5 + 0.5 * Math.sin(t * 5.2));
        for (int p = 6; p >= 1; p--) {
            float a = (0.045f + 0.025f * pulse) * (7 - p) / 3f;
            int col = Theme.withAlpha(p > 3 ? 0xFFB91C1C : 0xFFEA580C, Math.min(0.32f, a));
            g.fill(x - p, y - p + 1, x + w + p, y + h + p - 1, col);
            g.fill(x - p + 1, y - p, x + w + p - 1, y + h + p, col);
        }

        // 2) Tapered flickering flame tongues along top edge
        for (int i = 0; i < w - 4; i += 6) {
            double n = Math.sin(t * 9.2 + i * 0.19) * 0.5
                     + Math.sin(t * 13.7 - i * 0.33) * 0.35
                     + Math.cos(t * 5.8 + i * 0.11) * 0.15;
            int fh = 6 + (int) Math.round((n + 1.0) * 7.5);
            float edge = Math.min(1f, Math.min(i, w - i) / 26f + 0.4f);
            fh = Math.max(4, Math.round(fh * edge));
            int fx = x + i;
            // Base ember -> orange body -> bright yellow core
            g.fill(fx, y - Math.max(2, fh / 3), fx + 6, y, 0xCC991B1B);
            g.fill(fx + 1, y - (fh * 2) / 3, fx + 5, y, 0xDDEA580C);
            if (fh > 5) {
                g.fill(fx + 2, y - fh, fx + 4, y - 1, 0xEEF97316);
            }
            if (fh > 8) {
                g.fill(fx + 2, y - fh + 3, fx + 4, y - 2, 0xF5FEF08A);
            }
        }

        // 3) Tapered shorter flames along bottom edge
        for (int i = 2; i < w - 6; i += 7) {
            double n = Math.sin(t * 8.4 + i * 0.25) * 0.6 + Math.cos(t * 12.1 + i * 0.17) * 0.4;
            int fh = 3 + (int) Math.round((n + 1.0) * 3.5);
            int fx = x + i;
            g.fill(fx, y + h, fx + 6, y + h + Math.max(2, fh / 2), 0xBB991B1B);
            g.fill(fx + 1, y + h, fx + 5, y + h + fh, 0xDDF97316);
            if (fh > 4) {
                g.fill(fx + 2, y + h, fx + 4, y + h + fh - 3, 0xEEFAAD14);
            }
        }

        // 4) Dancing side flames along left and right edges
        for (int j = 2; j < h - 6; j += 7) {
            double nl = Math.sin(t * 9.8 + j * 0.29) * 0.6 + Math.cos(t * 7.2 - j * 0.19) * 0.4;
            double nr = Math.sin(t * 10.3 - j * 0.27) * 0.6 + Math.cos(t * 7.9 + j * 0.21) * 0.4;
            int fl = 3 + (int) Math.round((nl + 1.0) * 4.5);
            int fr = 3 + (int) Math.round((nr + 1.0) * 4.5);
            g.fill(x - fl, y + j + 1, x, y + j + 5, 0xCCDC2626);
            g.fill(x - Math.max(2, (fl * 2) / 3), y + j + 2, x, y + j + 4, 0xEEF97316);
            g.fill(x + w, y + j + 1, x + w + fr, y + j + 5, 0xCCDC2626);
            g.fill(x + w, y + j + 2, x + w + Math.max(2, (fr * 2) / 3), y + j + 4, 0xEEF97316);
        }

        // 5) Rising floating ember sparks drifting around the box
        for (int s = 0; s < 20; s++) {
            double phase = (t * (0.42 + (s % 4) * 0.13) + s * 0.37) % 1.0;
            int sx;
            int sy;
            if (s < 12) {
                sx = x + 6 + ((s * 37) % Math.max(1, w - 12)) + (int) Math.round(Math.sin(t * 4.0 + s) * 4.0);
                sy = y - 8 - (int) Math.round(phase * 28.0);
            } else if (s < 16) {
                sx = x - 8 - (int) Math.round(Math.sin(t * 3.5 + s) * 5.0);
                sy = y + h - 8 - (int) Math.round(phase * (h + 14));
            } else {
                sx = x + w + 6 + (int) Math.round(Math.cos(t * 3.7 + s) * 5.0);
                sy = y + h - 8 - (int) Math.round(phase * (h + 14));
            }
            float alpha = (float) Math.max(0.0, 1.0 - phase);
            int scol = Theme.withAlpha(s % 3 == 0 ? 0xFFFEF08A : 0xFFF97316, alpha);
            int sz = (s % 4 == 0 && phase < 0.6) ? 3 : 2;
            g.fill(sx, sy, sx + sz, sy + sz, scol);
        }
    }

    private void drawBorder(GuiGraphics g, int x, int y, int w, int h, int col) {
        g.fill(x, y, x + w, y + 1, col);
        g.fill(x, y + h - 1, x + w, y + h, col);
        g.fill(x, y, x + 1, y + h, col);
        g.fill(x + w - 1, y, x + w, y + h, col);
    }

    private boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
