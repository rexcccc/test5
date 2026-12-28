package com.jurassicpay;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.math.BigDecimal;

/**
 * Clean, themed High-Voltage /pay confirmation modal matching the Raptor Squad dashboard.
 * Uses custom dark buttons (zero vanilla grey widgets), bolted rivets, hazard header bar,
 * amount hero box, command preview chip, and an optional 1.5s confirm safety cooldown.
 */
public class ConfirmPayScreen extends Screen {
    private static final long COOLDOWN_MS = 1500L;
    private static final Identifier BG_COMET = Identifier.fromNamespaceAndPath("jurassicpay", "textures/gui/confirm_comet.png");
    private static final Identifier BG_STAR  = Identifier.fromNamespaceAndPath("jurassicpay", "textures/gui/confirm_star.png");
    private static final Identifier BG_OGRE  = Identifier.fromNamespaceAndPath("jurassicpay", "textures/gui/confirm_ogre.png");
    private static final Identifier BG_GRIM  = Identifier.fromNamespaceAndPath("jurassicpay", "textures/gui/confirm_grim.png");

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

        // Drop shadow & main scenic themed card background
        g.fill(mx0 + 4, my0 + 4, mx0 + mw + 4, my0 + mh + 4, 0x99000000);
        drawScenicCardBackground(g, mx0, my0, mw, mh, th, timeSec);
        drawBorder(g, mx0, my0, mw, mh, pulseBd);
        drawCornerBrackets(g, mx0, my0, mw, mh, pulseHdr, pulseBd);

        // Header bar with themed caution ticks
        g.fill(mx0 + 1, my0 + 1, mx0 + mw - 1, my0 + 24, Theme.withAlpha(Theme.mix(th.bg, th.panel, 0.55f), 0.54f));
        g.fill(mx0 + 1, my0 + 24, mx0 + mw - 1, my0 + 25, pulseBd);
        // Clean continuous top accent line (subtle Minecraft bevel highlight)
        g.fill(mx0 + 1, my0 + 1, mx0 + mw - 1, my0 + 2, Theme.withAlpha(pulseHdr, 0.85f));
        g.fill(mx0 + 1, my0 + 2, mx0 + mw - 1, my0 + 3, Theme.withAlpha(0xFFFFFFFF, 0.16f));

        // Warning icon badge
        g.fill(mx0 + 8, my0 + 6, mx0 + 20, my0 + 19, Theme.mix(th.bg, bdA, 0.35f));
        g.fill(mx0 + 13, my0 + 8, mx0 + 15, my0 + 14, pulseHdr);
        g.fill(mx0 + 13, my0 + 16, mx0 + 15, my0 + 18, pulseHdr);

        g.drawString(font, ParkFont.smallCaps("High-Voltage /pay"), mx0 + 25, my0 + 9, pulseHdr, true);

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

        // Amount text floating directly over the scenic backdrop (no opaque inner box hiding the art)
        int hx = mx0 + 14, hy = my0 + 34, hw = mw - 28, hh = 52;
        g.drawCenteredString(font, ParkFont.smallCaps("Sending to " + recipient.toLowerCase()), width / 2, hy + 8, Theme.mix(th.accentSoft, 0xFFFFFFFF, 0.35f));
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
        g.fill(cx, cy, cx + cw, cy + 16, Theme.withAlpha(th.bg, 0.32f));
        drawBorder(g, cx, cy, cw, 16, Theme.withAlpha(th.accentSoft, 0.45f));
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
        g.fill(abortX, abortY, abortX + abortW, abortY + abortH, Theme.withAlpha(abortHov ? Theme.mix(th.panel, Theme.INGEN_RED, 0.28f) : th.panel, 0.56f));
        drawBorder(g, abortX, abortY, abortW, abortH, abortHov ? Theme.INGEN_RED : th.border);
        String abortLbl = ParkFont.smallCaps("Abort");
        g.drawString(font, abortLbl, abortX + (abortW - font.width(abortLbl)) / 2, abortY + 7, abortHov ? 0xFFFFFFFF : Theme.CREAM_TEXT, true);

        boolean cooling = isCooldownActive();
        boolean okHov = !cooling && hit(mouseX, mouseY, okX, okY, okW, okH);
        int okBg = Theme.withAlpha(cooling ? th.panel : (okHov ? Theme.mix(th.bg, Theme.JUNGLE_GREEN, 0.35f) : Theme.mix(th.bg, Theme.JUNGLE_GREEN, 0.22f)), 0.60f);
        int okBd = cooling ? th.border : Theme.JUNGLE_GREEN;
        g.fill(okX, okY, okX + okW, okY + okH, okBg);
        if (cooling) {
            int pw = Math.round(cooldownProgress() * (okW - 2));
            g.fill(okX + 1, okY + okH - 3, okX + 1 + pw, okY + okH - 1, Theme.AMBER_GOLD);
            long left = Math.max(1, (COOLDOWN_MS - (System.currentTimeMillis() - openedMs) + 99) / 100);
            g.drawCenteredString(font, String.format("Wait %.1fs", left / 10.0), okX + okW / 2, okY + 7, Theme.AMBER_GOLD);
        } else {
            String okLbl = ParkFont.smallCaps("Confirm /pay");
            g.drawString(font, okLbl, okX + (okW - font.width(okLbl)) / 2, okY + 7, Theme.JUNGLE_GREEN, true);
        }
        drawBorder(g, okX, okY, okW, okH, okBd);

        super.render(g, mouseX, mouseY, partialTick);
    }


    /** Draws a rich, FPS-friendly scenic landscape backdrop inside the confirm payment card for each theme. */
    /** Blits the painted cinematic theme backdrop + lightweight live ambient motion inside the card. */
    private void drawScenicCardBackground(GuiGraphics g, int x, int y, int w, int h, Theme.SquadTheme th, double t) {
        int topCol = switch (th) {
            case ECHO -> 0xFF1A0D2E;
            case DELTA -> 0xFF0A2417;
            case CHARLIE -> 0xFF062130;
            default -> 0xFF0C1829;
        };
        int botCol = switch (th) {
            case ECHO -> 0xFF0B0612;
            case DELTA -> 0xFF040F0A;
            case CHARLIE -> 0xFF020C14;
            default -> 0xFF060A12;
        };
        int bands = 8;
        for (int i = 0; i < bands; i++) {
            int y0 = y + (i * h) / bands;
            int y1 = y + ((i + 1) * h) / bands;
            g.fill(x, y0, x + w, y1, Theme.mix(topCol, botCol, i / (float) (bands - 1)));
        }
        drawInsideSceneMotion(g, x, y, w, h, th, t);
    }

    /** Rich, FPS-friendly live animation layered directly over each painted scene so the artwork comes alive. */
    private void drawInsideSceneMotion(GuiGraphics g, int x, int y, int w, int h, Theme.SquadTheme th, double t) {
        switch (th) {
            case ECHO -> {
                // STAR: Orbiting ring glint on Saturn, drifting nebula haze wisps, 4-point twinkling stars & cosmic dust
                // 1. Soft drifting purple/amber nebula haze wisps
                for (int n = 0; n < 3; n++) {
                    int nx = x + 12 + (int) Math.round(((t * (7 + n * 3) + n * 86) % Math.max(1, w - 70)));
                    int ny = y + 36 + n * 28 + (int) Math.round(Math.sin(t * 0.9 + n * 2.1) * 4.0);
                    float na = (float) (0.06 + 0.05 * Math.sin(t * 1.4 + n));
                    g.fill(nx, ny, nx + 54, ny + 6, Theme.withAlpha(n % 2 == 0 ? 0xFFA855F7 : 0xFFFB923C, na));
                    g.fill(nx + 10, ny + 1, nx + 44, ny + 5, Theme.withAlpha(n % 2 == 0 ? 0xFFC084FC : 0xFFFDE68A, na * 0.85f));
                }
                // 2. Orbiting golden sparkle sweeping across the ringed planet (upper-right area)
                double ringP = (t * 0.55) % (Math.PI * 2.0);
                int prx = x + (int) Math.round(w * 0.75) + (int) Math.round(Math.cos(ringP) * 44.0);
                int pry = y + (int) Math.round(h * 0.34) + (int) Math.round(Math.sin(ringP) * 14.0 - Math.cos(ringP) * 12.0);
                float rpA = (float) (0.35 + 0.65 * Math.max(0.0, Math.sin(ringP)));
                g.fill(prx - 3, pry, prx + 4, pry + 1, Theme.withAlpha(0xFFFEF08A, rpA * 0.70f));
                g.fill(prx, pry - 3, prx + 1, pry + 4, Theme.withAlpha(0xFFFEF08A, rpA * 0.70f));
                g.fill(prx - 1, pry - 1, prx + 2, pry + 2, Theme.withAlpha(0xFFFFFFFF, rpA));
                // 3. Twinkling 4-point cross-stars
                for (int i = 0; i < 16; i++) {
                    int sx = x + 12 + ((i * 53) % (w - 24));
                    int sy = y + 28 + ((i * 29) % (h - 46));
                    float tw = (float) (0.25 + 0.75 * Math.sin(t * 2.8 + i * 1.9));
                    if (tw < 0.25f) continue;
                    int col = (i % 3 == 0) ? 0xFFFDE68A : ((i % 4 == 0) ? 0xFF93C5FD : 0xFFFFFFFF);
                    g.fill(sx, sy, sx + 1, sy + 1, Theme.withAlpha(col, tw * 0.94f));
                    if (i % 4 == 0 && tw > 0.62f) {
                        g.fill(sx - 2, sy, sx + 3, sy + 1, Theme.withAlpha(col, tw * 0.45f));
                        g.fill(sx, sy - 2, sx + 1, sy + 3, Theme.withAlpha(col, tw * 0.45f));
                    }
                }
                // 4. Slow drifting amber stardust motes
                for (int d = 0; d < 10; d++) {
                    float p = (float) ((t * (0.06 + (d % 3) * 0.025) + d * 0.13) % 1.0);
                    int dx = x + 10 + Math.round(p * (w - 20));
                    int dy = y + 34 + ((d * 19) % (h - 54)) + (int) Math.round(Math.sin(t * 1.4 + d) * 4.0);
                    g.fill(dx, dy, dx + 2, dy + 2, Theme.withAlpha(0xFFFDBA74, 0.30f + 0.40f * (float) Math.sin(p * Math.PI)));
                }
            }
            case DELTA -> {
                // OGRE (Aurora): Shimmering waving aurora curtains, swaying green river reflections, mist & fireflies
                // 1. Live undulating aurora light ribbons flowing right across the sky
                for (int col = 0; col < 18; col++) {
                    int ax = x + 12 + col * 14;
                    double wave = Math.sin(t * 1.9 + col * 0.52) * 8.0 + Math.cos(t * 1.1 - col * 0.31) * 5.0;
                    int ay = y + 32 + (int) Math.round(wave);
                    int ah = 18 + (int) Math.round((0.5 + 0.5 * Math.sin(t * 2.4 + col * 0.7)) * 18.0);
                    float aa = (float) (0.07 + 0.09 * Math.max(0.0, Math.sin(t * 1.7 + col * 0.45)));
                    g.fill(ax, ay, ax + 6, ay + ah, Theme.withAlpha(col % 3 == 0 ? 0xFFBEF264 : 0xFF4ADE80, aa));
                    g.fill(ax + 1, ay + ah / 2, ax + 5, ay + ah, Theme.withAlpha(0xFF86EFAC, aa * 0.90f));
                }
                // 2. Matching swaying emerald reflections shimmering on the glassy river below
                for (int r = 0; r < 10; r++) {
                    int rx = x + 18 + ((r * 25) % (w - 48)) + (int) Math.round(Math.sin(t * 1.6 + r * 1.4) * 7.0);
                    int ry = y + h - 32 + (r % 4) * 7;
                    float ra = (float) (0.10 + 0.14 * Math.max(0.0, Math.sin(t * 2.2 + r * 1.1)));
                    g.fill(rx, ry, rx + 22, ry + 2, Theme.withAlpha(r % 2 == 0 ? 0xFF4ADE80 : 0xFF86EFAC, ra));
                }
                // 3. Soft drifting mist wisps skimming over the waterline
                for (int m = 0; m < 4; m++) {
                    int mx = x + 6 + (int) Math.round(((t * (9 + m * 3) + m * 76) % Math.max(1, w - 46)));
                    int my = y + h - 42 + (m % 2) * 5;
                    g.fill(mx, my, mx + 40, my + 2, Theme.withAlpha(0xFFD1FAE5, 0.09f));
                }
                // 4. Twinkling tiny stars high above the aurora + rising golden fireflies
                for (int f = 0; f < 10; f++) {
                    float p = (float) ((t * (0.09 + (f % 3) * 0.03) + f * 0.19) % 1.0);
                    int fx = x + 16 + ((f * 43) % (w - 32)) + (int) Math.round(Math.sin(t * 1.5 + f * 2.1) * 7.0);
                    int fy = y + h - 18 - Math.round(p * (h - 52));
                    float pulse = (float) (0.35 + 0.65 * Math.sin(t * 3.4 + f * 1.7));
                    float fade = (float) Math.sin(p * Math.PI);
                    int col = (f % 3 == 0) ? 0xFFBEF264 : 0xFFFEF08A;
                    g.fill(fx - 1, fy - 1, fx + 3, fy + 3, Theme.withAlpha(col, 0.24f * pulse * fade));
                    g.fill(fx, fy, fx + 1, fy + 1, Theme.withAlpha(0xFFFFFFFF, 0.88f * pulse * fade));
                }
            }
            case CHARLIE -> {
                // GRIM (Abyss): Sweeping diagonal volumetric god-rays, pulsing jellyfish glows, caustic surface & bubbles
                // 1. Gently swaying diagonal cyan volumetric god-rays
                for (int r = 0; r < 5; r++) {
                    int rxBase = x + 28 + r * 48 + (int) Math.round(Math.sin(t * 0.9 + r * 1.6) * 8.0);
                    float rayA = (float) (0.06 + 0.06 * Math.sin(t * 1.6 + r * 1.4));
                    for (int st = 0; st < 7; st++) {
                        int ry0 = y + 26 + st * 17;
                        int rx = rxBase + st * 4;
                        int rw = 10 + st * 2;
                        g.fill(rx, ry0, rx + rw, Math.min(y + h - 2, ry0 + 18), Theme.withAlpha(r % 2 == 0 ? 0xFF67E8F9 : 0xFF2DD4BF, rayA * (1f - st * 0.11f)));
                    }
                }
                // 2. Shimmering surface caustic light ribbons at the top
                for (int c = 0; c < 6; c++) {
                    int cx = x + 16 + (int) Math.round(((t * 12 + c * 46) % Math.max(1, w - 44)));
                    int cy = y + 27 + (c % 2) * 5;
                    float ca = (float) (0.12 + 0.10 * Math.sin(t * 2.8 + c));
                    g.fill(cx, cy, cx + 26, cy + 2, Theme.withAlpha(0xFFA5F3FC, ca));
                }
                // 3. Soft pulsing bioluminescent plankton / jellyfish glow halos
                for (int j = 0; j < 6; j++) {
                    int jx = x + (j < 3 ? 22 + j * 14 : w - 52 + (j - 3) * 14);
                    int jy = y + 66 + (j % 3) * 22 + (int) Math.round(Math.sin(t * 1.8 + j * 1.5) * 4.0);
                    float ja = (float) (0.12 + 0.16 * Math.max(0.0, Math.sin(t * 2.3 + j)));
                    g.fill(jx - 5, jy - 4, jx + 5, jy + 4, Theme.withAlpha(0xFF2DD4BF, ja));
                    g.fill(jx - 2, jy - 1, jx + 2, jy + 1, Theme.withAlpha(0xFFE0F2FE, ja * 1.4f));
                }
                // 4. Glossy rising specular bubbles
                for (int b = 0; b < 16; b++) {
                    float p = (float) ((t * (0.14 + (b % 3) * 0.05) + b * 0.13) % 1.0);
                    int bx = x + 14 + ((b * 47) % (w - 28)) + (int) Math.round(Math.sin(t * 2.0 + b * 1.4) * 5.0);
                    int by = y + h - 8 - Math.round(p * (h - 36));
                    int sz = (b % 4 == 0) ? 3 : 2;
                    float a = (0.40f + 0.42f * (1f - p));
                    g.fill(bx, by, bx + sz, by + sz, Theme.withAlpha(0xFF67E8F9, a * 0.45f));
                    g.fill(bx, by, bx + 1, by + 1, Theme.withAlpha(0xFFFFFFFF, a * 0.92f));
                }
            }
            default -> {
                // COMET (Shooting Star): Pulsing comet core glow, flowing energy tail sparks, live shooting stars & lake ripples
                // 1. Live pulsing cyan-white glow + streaming energy sparks off the main painted comet!
                float cPulse = (float) (0.5 + 0.5 * Math.sin(t * 4.6));
                int headX = x + Math.round(w * 0.39f);
                int headY = y + Math.round(h * 0.36f);
                g.fill(headX - 10, headY - 8, headX + 10, headY + 8, Theme.withAlpha(0xFF38BDF8, 0.12f + 0.10f * cPulse));
                g.fill(headX - 4, headY - 4, headX + 4, headY + 4, Theme.withAlpha(0xFFE0F2FE, 0.28f + 0.22f * cPulse));
                for (int sp = 0; sp < 10; sp++) {
                    float p = (float) ((t * (0.48 + (sp % 3) * 0.14) + sp * 0.11) % 1.0);
                    int sx = headX + Math.round(p * 112f);
                    int sy = headY - Math.round(p * 34f) + (sp % 3 - 1) * 3;
                    float sa = (float) Math.sin(p * Math.PI);
                    g.fill(sx, sy, sx + (sp % 3 == 0 ? 3 : 2), sy + 1, Theme.withAlpha(sp % 2 == 0 ? 0xFFFFFFFF : 0xFF7DD3FC, sa * 0.85f));
                }
                // 2. Twinkling upper sky stars
                for (int i = 0; i < 14; i++) {
                    int sx = x + 16 + ((i * 59) % (w - 32));
                    int sy = y + 28 + ((i * 19) % 42);
                    float tw = (float) (0.25 + 0.72 * Math.sin(t * 2.6 + i * 2.1));
                    g.fill(sx, sy, sx + 1, sy + 1, Theme.withAlpha(0xFFE0F2FE, tw * 0.88f));
                }
                // 3. Secondary live shooting star gliding across the upper-right sky
                float sp = (float) ((t * 0.30) % 1.0);
                if (sp < 0.65f) {
                    float u = sp / 0.65f;
                    int stx = x + w - 26 - Math.round(u * (w * 0.56f));
                    int sty = y + 28 + Math.round(u * 24f);
                    float sa = (float) Math.sin(u * Math.PI);
                    for (int k = 0; k < 10; k++) {
                        g.fill(stx + k * 3, sty - k, stx + k * 3 + 3, sty - k + 1,
                                Theme.withAlpha(k < 3 ? 0xFFFFFFFF : 0xFF38BDF8, sa * (1f - k / 10f) * 0.86f));
                    }
                    g.fill(stx - 1, sty - 1, stx + 2, sty + 2, Theme.withAlpha(0xFFFFFFFF, sa));
                }
                // 4. Drifting mist along the waterline & animated cyan lake reflection ripples
                for (int m = 0; m < 3; m++) {
                    int mx = x + 18 + (int) Math.round(((t * (8 + m * 3) + m * 70) % Math.max(1, w - 70)));
                    int my = y + h - 44 + m * 3;
                    g.fill(mx, my, mx + 38, my + 2, Theme.withAlpha(0xFFBAE6FD, 0.08f));
                }
                for (int r = 0; r < 8; r++) {
                    int rx = x + 52 + ((r * 27) % (w - 104)) + (int) Math.round(Math.sin(t * 2.1 + r * 1.6) * 7.0);
                    int ry = y + h - 36 + (r % 4) * 7;
                    float ra = (float) (0.14 + 0.16 * Math.max(0.0, Math.sin(t * 2.6 + r * 1.3)));
                    g.fill(rx, ry, rx + 16, ry + 1, Theme.withAlpha(0xFF7DD3FC, ra));
                }
            }
        }
    }

    /** Classic Minecraft pixel-art corner ore/gem studs (Diamond, Gold/Amethyst, Emerald, Prismarine). */
    private void drawCornerBrackets(GuiGraphics g, int x, int y, int w, int h, int colA, int colB) {
        int[][] corners = {
            { x - 2, y - 2 },
            { x + w - 3, y - 2 },
            { x - 2, y + h - 3 },
            { x + w - 3, y + h - 3 }
        };
        for (int[] c : corners) {
            int cx = c[0], cy = c[1];
            // Dark obsidian outline (5x5 pixel gem socket)
            g.fill(cx, cy, cx + 5, cy + 5, 0xFF0A0E14);
            // Faceted theme gem interior (3x3)
            g.fill(cx + 1, cy + 1, cx + 4, cy + 4, colB);
            g.fill(cx + 1, cy + 1, cx + 3, cy + 2, colA);
            // Crisp top-left Minecraft pixel specular glint
            g.fill(cx + 1, cy + 1, cx + 2, cy + 2, 0xFFFFFFFF);
        }
    }

    /** Minecraft-themed beveled pixel border with enchanting glint sweep & iconic MC particles. */
    private void drawThemedFrame(GuiGraphics g, int x, int y, int w, int h, Theme.SquadTheme th, double t) {
        int outerRim, rimMid, glintA, glintB;
        switch (th) {
            case ECHO -> {
                // Gold + Amethyst / End Rod shimmer
                outerRim = 0xFF1F1229; rimMid = 0xFF9333EA; glintA = 0xFFFDE68A; glintB = 0xFFC084FC;
            }
            case DELTA -> {
                // Emerald + Moss / Villager sparkle
                outerRim = 0xFF091F14; rimMid = 0xFF15803D; glintA = 0xFF86EFAC; glintB = 0xFF4ADE80;
            }
            case CHARLIE -> {
                // Prismarine + Sea Lantern / Bubble shimmer
                outerRim = 0xFF061E26; rimMid = 0xFF0E7490; glintA = 0xFFE0F2FE; glintB = 0xFF2DD4BF;
            }
            default -> {
                // Diamond + Soul Fire shimmer
                outerRim = 0xFF071929; rimMid = 0xFF0284C7; glintA = 0xFFE0F2FE; glintB = 0xFF38BDF8;
            }
        }

        // 1. Classic Minecraft beveled 3-layer pixel border (dark outline -> colored bevel -> soft highlight)
        g.fill(x - 3, y - 3, x + w + 3, y + h + 3, Theme.withAlpha(outerRim, 0.90f));
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, Theme.withAlpha(rimMid, 0.72f));
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, Theme.withAlpha(0xFF080C14, 0.95f));

        // 2. Subtle Minecraft enchantment glint band sweeping horizontally across top & bottom bevels
        float gp = (float) ((t * 0.28) % 1.0);
        int gx = x - 12 + Math.round(gp * (w + 24));
        int gx0 = Math.max(x - 2, gx);
        int gx1 = Math.min(x + w + 2, gx + 34);
        if (gx1 > gx0) {
            g.fill(gx0, y - 2, gx1, y - 1, Theme.withAlpha(glintB, 0.85f));
            g.fill(gx0, y + h + 1, gx1, y + h + 2, Theme.withAlpha(glintB, 0.75f));
            int hx0 = Math.max(gx0, gx + 10);
            int hx1 = Math.min(gx1, gx + 24);
            if (hx1 > hx0) {
                g.fill(hx0, y - 2, hx1, y - 1, Theme.withAlpha(glintA, 0.98f));
                g.fill(hx0, y + h + 1, hx1, y + h + 2, Theme.withAlpha(glintA, 0.92f));
            }
        }

        // 3. Subtle iconic Minecraft pixel particles drifting off the card edges
        for (int i = 0; i < 12; i++) {
            double ph = (t * (0.22 + (i % 3) * 0.08) + i * 0.19) % 1.0;
            float fade = (float) Math.sin(ph * Math.PI);
            int side = i % 4;
            int px, py;
            if (side == 0) {
                px = x + 16 + ((i * 53) % (w - 32));
                py = y - 6 - (int) Math.round(ph * 12.0);
            } else if (side == 1) {
                px = x + 16 + ((i * 61) % (w - 32));
                py = y + h + 5 + (int) Math.round(ph * 10.0);
            } else if (side == 2) {
                px = x - 8 - (int) Math.round(Math.sin(t * 1.8 + i) * 3.0);
                py = y + h - 18 - (int) Math.round(ph * (h - 32));
            } else {
                px = x + w + 5 + (int) Math.round(Math.cos(t * 1.8 + i) * 3.0);
                py = y + h - 18 - (int) Math.round(ph * (h - 32));
            }
            if (th == Theme.SquadTheme.DELTA && i % 2 == 0) {
                // Classic Minecraft emerald happy-villager '+' pixel sparkle!
                g.fill(px - 1, py, px + 2, py + 1, Theme.withAlpha(0xFF4ADE80, fade * 0.95f));
                g.fill(px, py - 1, px + 1, py + 2, Theme.withAlpha(0xFF86EFAC, fade * 0.95f));
            } else if (th == Theme.SquadTheme.CHARLIE && i % 2 == 0) {
                // Classic Minecraft hollow square water bubble!
                drawBorder(g, px, py, 3, 3, Theme.withAlpha(0xFF67E8F9, fade * 0.92f));
                g.fill(px, py, px + 1, py + 1, Theme.withAlpha(0xFFFFFFFF, fade * 0.95f));
            } else if (th == Theme.SquadTheme.ECHO && i % 2 == 0) {
                // Classic Minecraft End Rod / Nether Star pixel sparkle
                g.fill(px - 1, py, px + 2, py + 1, Theme.withAlpha(0xFFFDE68A, fade * 0.95f));
                g.fill(px, py - 1, px + 1, py + 2, Theme.withAlpha(0xFFFFFFFF, fade * 0.95f));
            } else {
                // Crisp 2x2 pixel ember / portal / diamond speck
                g.fill(px, py, px + 2, py + 2, Theme.withAlpha(i % 2 == 0 ? glintA : glintB, fade * 0.88f));
            }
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
