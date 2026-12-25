package com.jurassicpay;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Animated incoming-only Jurassic Park payout banner.
 * For 500M+ incoming payouts, triggers the full cinematic Meteor Shower:
 * widescreen letterbox bars, atmospheric sunset-to-inferno sky gradient,
 * hero blazing Chicxulub meteor + shockwave ring + impact flash + subtle screen shake,
 * fleeing Pterodactyls, prehistoric ridge, upgraded dinosaur silhouettes, and rising embers.
 */
public final class PaymentPopup {
    private static final long SHOW_MS = 4800L;
    private static final Random RNG = new Random();
    private static Alert activeAlert;
    private static final List<Particle> PARTICLES = new ArrayList<>();

    private record Alert(String player, String headline, String subline, String amountText, int accent, long startMs, boolean meteorShower, Theme.SquadTheme theme) {}
    private static class Particle {
        float x, y, vx, vy, life, maxLife;
        int color;
    }

    private PaymentPopup() {}

    public static void trigger(boolean incoming, String player, BigDecimal amount) {
        trigger(incoming, player, amount, false, false);
    }

    public static void triggerTest(boolean forceBig, String player, BigDecimal amount) {
        trigger(true, player, amount, true, forceBig);
    }

    private static void trigger(boolean incoming, String player, BigDecimal amount, boolean bypassThreshold, boolean forceBig) {
        // Outgoing payments never trigger an animation
        JurassicPayConfig cfg = JurassicPayConfig.get();
        if (!incoming || !cfg.popupEnabled || amount == null) return;
        BigDecimal minApex = cfg.getMinApexPopupThresholdValue();
        BigDecimal bigMin = cfg.getBigPopupThresholdValue();
        boolean meteor = bypassThreshold ? forceBig : (amount.compareTo(bigMin) >= 0);
        if (!bypassThreshold && !meteor && amount.compareTo(minApex) < 0) return;
        Theme.SquadTheme th = Theme.active();
        String headline;
        String subline;
        if (meteor) {
            headline = switch (th) {
                case ECHO -> "EXHIBIT MALFUNCTION!";
                case DELTA -> "GENTLE GIANTS!";
                case CHARLIE -> "FLOOD ALERT!";
                default -> "METEOR SHOWER PAYOUT!";
            };
            subline = switch (th) {
                case ECHO -> player + " has released Exhibit 9!";
                case DELTA -> player + " has fed the Brachiosaurus herd!";
                case CHARLIE -> player + " has unleashed the abyss!";
                default -> player + " has dropped an extinction meteor!";
            };
        } else {
            headline = "APEX PAYOUT!";
            subline = "From " + player + " • Amber Vault";
        }
        int accent = th.accent;
        activeAlert = new Alert(player, headline, subline, Money.formatSigned(amount), accent, System.currentTimeMillis(), meteor, th);

        Minecraft mc = Minecraft.getInstance();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        int count = meteor ? (int) (36 + JurassicPayConfig.get().animationIntensity * 44) : 28;
        PARTICLES.clear();
        for (int i = 0; i < count; i++) {
            Particle p = new Particle();
            p.x = meteor ? RNG.nextFloat() * sw : (sw / 2f + (RNG.nextFloat() - 0.5f) * 140f);
            p.y = meteor ? (sh * 0.55f + RNG.nextFloat() * sh * 0.4f) : (46 + (RNG.nextFloat() - 0.5f) * 18f);
            p.vx = (RNG.nextFloat() - 0.5f) * 1.4f;
            p.vy = -0.6f - RNG.nextFloat() * 1.8f;
            p.maxLife = 50f + RNG.nextFloat() * 45f;
            p.life = p.maxLife;
            p.color = switch (RNG.nextInt(3)) {
                case 0 -> 0xFFFFE599;
                case 1 -> 0xFFFB923C;
                default -> 0xFFF87171;
            };
            PARTICLES.add(p);
        }
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        if (activeAlert == null) return;
        long age = System.currentTimeMillis() - activeAlert.startMs();
        if (age > SHOW_MS) {
            activeAlert = null;
            PARTICLES.clear();
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        float t = age / (float) SHOW_MS;
        float alpha = t < 0.10f ? (t / 0.10f) : (t > 0.80f ? (1f - t) / 0.20f : 1f);
        alpha = Math.max(0f, Math.min(1f, alpha));
        float slide = t < 0.12f ? (1f - (t / 0.12f)) * -22f : 0f;

        // Subtle screen shake: peak roar for Apex Payout, peak impact for Meteor Shower
        float shakeX = 0f, shakeY = 0f;
        if (activeAlert.meteorShower() && t >= 0.30f && t <= 0.56f) {
            float decay = 1f - ((t - 0.30f) / 0.26f);
            shakeX = (float) Math.sin(age * 0.09) * 3.0f * decay;
            shakeY = (float) Math.cos(age * 0.13) * 2.0f * decay;
        } else if (!activeAlert.meteorShower() && t >= 0.10f && t <= 0.45f) {
            float decay = 1f - ((t - 0.10f) / 0.35f);
            shakeX = (float) Math.sin(age * 0.11) * 1.8f * decay;
            shakeY = (float) Math.cos(age * 0.15) * 1.2f * decay;
        }

        g.pose().pushMatrix();
        g.pose().translate(shakeX, shakeY);

        Theme.SquadTheme evtTheme = activeAlert.theme();
        if (activeAlert.meteorShower()) {
            switch (evtTheme) {
                case ECHO -> renderExhibitMalfunction(g, sw, sh, age, t, alpha);
                case DELTA -> renderOgreCageBreach(g, sw, sh, age, t, alpha);
                case CHARLIE -> renderGrimFloodHunt(g, sw, sh, age, t, alpha);
                default -> renderCinematicMeteorShower(g, sw, sh, age, t, alpha);
            }
        }

        // Banner card
        int w = activeAlert.meteorShower() ? 268 : 244;
        int h = 52;
        int x = (sw - w) / 2;
        int y = Math.round((activeAlert.meteorShower() ? 34 : 20) + slide);

        Theme.SquadTheme th = Theme.active();
        if (!activeAlert.meteorShower()) {
            switch (th) {
                case ECHO -> renderStarPterodactylPayout(g, x, y, w, h, age, t, alpha);
                case DELTA -> renderOgreJunglePayout(g, x, y, w, h, age, t, alpha);
                case CHARLIE -> renderGrimMosasaurPayout(g, x, y, w, h, age, t, alpha);
                default -> renderFlankingTRexRoar(g, x, y, w, h, age, t, alpha);
            }
        }

        int topBar = activeAlert.meteorShower() ? 0xFFFB923C : switch (th) {
            case ECHO -> 0xFFF59E0B;
            case DELTA -> 0xFF4ADE80;
            case CHARLIE -> 0xFF2DD4BF;
            default -> 0xFFFB923C;
        };
        int botBar = activeAlert.meteorShower() ? 0xFFEF4444 : switch (th) {
            case ECHO -> 0xFFEA580C;
            case DELTA -> 0xFF15803D;
            case CHARLIE -> 0xFF0284C7;
            default -> 0xFFEF4444;
        };
        int sideBar = activeAlert.meteorShower() ? Theme.AMBER_GOLD : switch (th) {
            case ECHO -> 0xFFFDE047;
            case DELTA -> 0xFF86EFAC;
            case CHARLIE -> 0xFF67E8F9;
            default -> Theme.AMBER_GOLD;
        };
        int headCol = activeAlert.meteorShower() ? Theme.AMBER_GOLD : sideBar;
        int subCol = activeAlert.meteorShower() ? 0xFFFDBA74 : th.accentSoft;

        g.fill(x, y, x + w, y + h, Theme.withAlpha(activeAlert.meteorShower() ? 0x120A0C : th.bg, alpha * 0.92f));
        g.fill(x, y, x + w, y + 3, Theme.withAlpha(topBar, alpha));
        g.fill(x, y + h - 3, x + w, y + h, Theme.withAlpha(botBar, alpha));
        g.fill(x, y, x + 2, y + h, Theme.withAlpha(sideBar, alpha * 0.88f));
        g.fill(x + w - 2, y, x + w, y + h, Theme.withAlpha(sideBar, alpha * 0.88f));

        // Theme-specific effects wrapping around the payment banner box itself
        drawBannerThemeEffects(g, x, y, w, h, evtTheme, age, alpha);

        // Always render payer's avatar face badge on the left side of the banner for ALL themes
        drawPayerAvatar(g, x + 8, y + 10, 32, activeAlert.player(), alpha, evtTheme);
        int textCenterX = sw / 2 + 17;
        g.drawCenteredString(mc.font, ParkFont.bold(activeAlert.headline()), textCenterX, y + 8, Theme.withAlpha(headCol, alpha));
        g.drawCenteredString(mc.font, ParkFont.bold(activeAlert.amountText()), textCenterX, y + 21, Theme.withAlpha(0xFFFFF8DC, alpha));
        g.drawCenteredString(mc.font, activeAlert.subline(), textCenterX, y + 35, Theme.withAlpha(subCol, alpha));

        // Big Finale Effect at the end of Big FX cinematics only (no finale on Apex Payout)
        if (activeAlert.meteorShower() && t >= 0.72f) {
            renderBigFinale(g, sw, sh, evtTheme, (t - 0.72f) / 0.28f, age, alpha);
        }

        // Rising embers / sparkles
        Iterator<Particle> it = PARTICLES.iterator();
        while (it.hasNext()) {
            Particle p = it.next();
            p.x += p.vx;
            p.y += p.vy;
            p.life -= 1f;
            if (p.life <= 0) {
                it.remove();
            } else {
                float pa = (p.life / p.maxLife) * alpha;
                int px = Math.round(p.x);
                int py = Math.round(p.y);
                g.fill(px, py, px + 2, py + 2, Theme.withAlpha(p.color, pa));
            }
        }

        g.pose().popMatrix();
    }

    private static void renderCinematicMeteorShower(GuiGraphics g, int sw, int sh, long age, float t, float alpha) {
        // 1. Atmospheric sunset-to-inferno sky gradient (banded for crisp 60fps rendering)
        int bands = 14;
        for (int i = 0; i < bands; i++) {
            float k = i / (float) (bands - 1);
            int y0 = (i * sh) / bands;
            int y1 = ((i + 1) * sh) / bands;
            int col = k < 0.45f ? 0x1E0D1C : (k < 0.72f ? 0x6B1D1B : (k < 0.88f ? 0xB83C16 : 0xEB6B1F));
            g.fill(0, y0, sw, y1, Theme.withAlpha(col, alpha * (0.28f + k * 0.40f)));
        }

        // 2. Background meteor shower (depth layers)
        for (int i = 0; i < 9; i++) {
            float spd = 0.08f + (i % 3) * 0.04f;
            float mx = ((i * 157f + age * spd) % (sw + 140)) - 60f;
            float my = ((i * 61f + age * (spd * 0.68f)) % (sh * 0.70f));
            for (int s = 0; s < 12; s++) {
                float k = 1f - s / 12f;
                int tx = Math.round(mx - s * 4.5f);
                int ty = Math.round(my - s * 3.0f);
                int c = s < 2 ? 0xFFFFF5CC : (s < 5 ? 0xFFFBBF24 : 0xFFEA580C);
                int sz = s < 2 ? 3 : 2;
                g.fill(tx, ty, tx + sz, ty + sz, Theme.withAlpha(c, alpha * k * 0.85f));
            }
        }

        // 3. Hero blazing Chicxulub meteor streaking across sky
        float hx = sw * 0.14f + t * (sw * 0.72f);
        float hy = sh * 0.12f + t * (sh * 0.44f);
        for (int s = 0; s < 26; s++) {
            float k = 1f - s / 26f;
            int tx = Math.round(hx - s * 6.5f);
            int ty = Math.round(hy - s * 4.2f);
            int rad = Math.max(2, Math.round(10 * k));
            int c = s < 3 ? 0xFFFFFCE8 : (s < 8 ? 0xFFFCD34D : (s < 16 ? 0xFFF97316 : 0xFFB91C1C));
            g.fill(tx - rad, ty - rad, tx + rad, ty + rad, Theme.withAlpha(c, alpha * k * 0.88f));
        }
        // White-hot core
        g.fill(Math.round(hx) - 8, Math.round(hy) - 8, Math.round(hx) + 8, Math.round(hy) + 8, Theme.withAlpha(0xFFFB923C, alpha));
        g.fill(Math.round(hx) - 5, Math.round(hy) - 5, Math.round(hx) + 5, Math.round(hy) + 5, Theme.withAlpha(0xFFFFFCE8, alpha));

        // 4. Impact flash burst (t = 0.28..0.44)
        if (t >= 0.28f && t <= 0.44f) {
            float f = 1f - Math.abs(t - 0.34f) / 0.10f;
            if (f > 0f) g.fill(0, 0, sw, sh, Theme.withAlpha(0xFFFFE4A0, f * 0.24f * alpha));
        }

        // 5. Exploding volcano + distant ridge + prehistoric ground
        int groundY = sh - 34;
        int sil = Theme.withAlpha(0x0A0609, alpha * 0.96f);
        renderExplodingVolcano(g, Math.round(sw * 0.72f), groundY - 4, Math.max(56, Math.round(sh * 0.34f)), age, t, alpha);

        g.fill(0, groundY - 10, sw, sh, Theme.withAlpha(0x220A0E, alpha * 0.85f));
        g.fill(0, groundY, sw, sh, sil);

        // Fleeing Pterodactyl silhouettes
        for (int i = 0; i < 4; i++) {
            int px = Math.round(((i * 185f + age * (0.06f + (i % 2) * 0.02f)) % (sw + 60)) - 30);
            int py = (int) Math.round(sh * 0.38f + i * 19 + Math.sin(age * 0.008 + i) * 5);
            int wing = Math.sin(age * 0.017 + i) > 0 ? -3 : 2;
            g.fill(px - 6, py + wing, px, py + 2, sil);
            g.fill(px, py, px + 8, py + 2, sil);
            g.fill(px + 2, py - wing, px + 9, py + 1, sil);
        }

        // Stampeding dinosaurs running across the horizon away from the eruption
        int gy = groundY;
        float fleeShift = t * (sw * 0.55f);
        int dustCol = Theme.withAlpha(0xFF8A5A44, alpha * 0.45f);

        // Running Brachiosaurus (lumbering left -> right / across valley)
        int bx = Math.round(((sw * 0.10f) + fleeShift * 0.45f) % (sw + 70)) - 35;
        drawRunningBrach(g, bx, gy, age, sil, dustCol);

        // Sprinting T-Rex (fast stride fleeing right -> left from volcano)
        int rx = Math.round(((sw * 0.72f) - fleeShift * 0.85f + sw * 2) % (sw + 80)) - 40;
        drawRunningTRex(g, rx, gy, age, sil, dustCol);

        // Charging Triceratops (fleeing left)
        int cx = Math.round(((sw * 0.90f) - fleeShift * 0.70f + sw * 2) % (sw + 70)) - 35;
        drawRunningTrike(g, cx, gy, age, sil, dustCol);

        // Pack of 2 panicked Velociraptors sprinting fast
        int vx1 = Math.round(((sw * 0.55f) - fleeShift * 1.15f + sw * 2) % (sw + 60)) - 30;
        int vx2 = Math.round(((sw * 0.62f) - fleeShift * 1.15f + sw * 2) % (sw + 60)) - 30;
        drawRunningRaptor(g, vx1, gy, age, sil, dustCol, 0f);
        drawRunningRaptor(g, vx2, gy, age, sil, dustCol, 1.7f);

        // 6. Cinematic widescreen letterbox bars (slide in smoothly)
        int barH = Math.round(22 * Math.min(1f, t / 0.14f) * Math.min(1f, (1f - t) / 0.16f));
        if (barH > 0) {
            g.fill(0, 0, sw, barH, 0xF5050406);
            g.fill(0, sh - barH, sw, sh, 0xF5050406);
            g.fill(0, barH, sw, barH + 1, Theme.withAlpha(Theme.AMBER_GOLD, alpha * 0.7f));
            g.fill(0, sh - barH - 1, sw, sh - barH, Theme.withAlpha(Theme.AMBER_GOLD, alpha * 0.7f));
        }
    }

    /**
     * STAR (ECHO) 500M+ Cinematic: EXHIBIT MALFUNCTION!
     * Industrial Exhibit 9 containment bay with floodlit interior fog, hazard chevrons,
     * lifting riveted steel gate, sweeping Pterodactyls, and detailed stampeding dinosaurs.
     */
    private static void renderExhibitMalfunction(GuiGraphics g, int sw, int sh, long age, float t, float alpha) {
        // Atmospheric dark industrial dusk sky
        int bands = 14;
        for (int i = 0; i < bands; i++) {
            float k = i / (float) (bands - 1);
            int col = k < 0.4f ? 0xFF140B10 : (k < 0.72f ? 0xFF2B1214 : 0xFF522015);
            g.fill(0, (i * sh) / bands, sw, ((i + 1) * sh) / bands + 1, Theme.withAlpha(col, alpha * (0.55f + k * 0.35f)));
        }

        // Soft pulsing alarm wash left/right
        float beacon = (float) (0.5 + 0.5 * Math.sin(age * 0.015));
        for (int r = 0; r < 4; r++) {
            float a = alpha * (0.045f * (4 - r) / 4f);
            g.fill(0, 0, Math.round(sw * (0.14f + r * 0.07f)), sh, Theme.withAlpha(0xFFDC2626, a * beacon));
            g.fill(sw - Math.round(sw * (0.14f + r * 0.07f)), 0, sw, sh, Theme.withAlpha(0xFFF59E0B, a * (1f - beacon)));
        }

        int groundY = sh - 32;
        int sil = Theme.withAlpha(0xFF0A0608, alpha * 0.98f);
        int dustCol = Theme.withAlpha(0xFFEA580C, alpha * 0.32f);

        // Exhibit 9 Steel Containment Bay
        int gateW = Math.min(220, Math.round(sw * 0.48f));
        int gateH = Math.max(82, Math.round(sh * 0.36f));
        int gx = (sw - gateW) / 2;
        int gy = groundY - gateH;

        // Warm misty backlight glowing from inside the breached enclosure
        g.fill(gx + 6, gy + 8, gx + gateW - 6, groundY, Theme.withAlpha(0xFF090405, alpha * 0.96f));
        for (int h = 0; h < 6; h++) {
            int y0 = groundY - (h + 1) * (gateH / 7);
            int y1 = groundY - h * (gateH / 7);
            g.fill(gx + 10, y0, gx + gateW - 10, y1, Theme.withAlpha(h < 2 ? 0xFF9A3412 : 0xFF451A03, alpha * (0.38f - h * 0.055f)));
        }

        // Reinforced steel pillars with inner shadow & metallic bevel
        int steelDark = Theme.withAlpha(0xFF1E293B, alpha * 0.98f);
        int steelMid = Theme.withAlpha(0xFF334155, alpha * 0.98f);
        int steelHi = Theme.withAlpha(0xFF64748B, alpha * 0.90f);
        g.fill(gx - 12, gy - 6, gx + 12, groundY, steelDark);
        g.fill(gx - 8, gy - 4, gx + 8, groundY, steelMid);
        g.fill(gx - 6, gy - 4, gx - 3, groundY, steelHi);
        g.fill(gx + gateW - 12, gy - 6, gx + gateW + 12, groundY, steelDark);
        g.fill(gx + gateW - 8, gy - 4, gx + gateW + 8, groundY, steelMid);
        g.fill(gx + gateW - 6, gy - 4, gx + gateW - 3, groundY, steelHi);

        // Top reinforced lintel beam
        g.fill(gx - 14, gy - 14, gx + gateW + 14, gy + 12, steelDark);
        g.fill(gx - 10, gy - 10, gx + gateW + 10, gy + 9, steelMid);
        g.fill(gx - 10, gy - 10, gx + gateW + 10, gy - 7, steelHi);

        // Crisp alternating hazard stripe band
        for (int sx = gx; sx < gx + gateW - 4; sx += 12) {
            g.fill(sx, gy + 2, Math.min(gx + gateW, sx + 7), gy + 7, Theme.withAlpha(0xFFF59E0B, alpha));
            g.fill(Math.min(gx + gateW, sx + 7), gy + 2, Math.min(gx + gateW, sx + 12), gy + 7, Theme.withAlpha(0xFF0F172A, alpha));
        }

        // Soft glowing warning beacons on gate corners
        int[] bxArr = { gx - 2, gx + gateW + 2 };
        for (int bi = 0; bi < 2; bi++) {
            float bv = bi == 0 ? beacon : (1f - beacon);
            int bc = bxArr[bi];
            g.fill(bc - 12, gy - 26, bc + 12, gy - 8, Theme.withAlpha(0xFFEF4444, alpha * 0.16f * bv));
            g.fill(bc - 7, gy - 22, bc + 7, gy - 12, Theme.withAlpha(0xFFF97316, alpha * 0.35f * bv));
            g.fill(bc - 4, gy - 19, bc + 4, gy - 14, Theme.withAlpha(bv > 0.45f ? 0xFFFEE2E2 : 0xFF7F1D1D, alpha));
        }

        // Lifting vertical steel bars + glowing short-circuit spark arc
        float openFrac = Math.max(0f, Math.min(1f, (t - 0.06f) / 0.40f));
        int barBottom = groundY - Math.round(openFrac * (gateH - 22));
        if (barBottom > gy + 12) {
            for (int bx = gx + 18; bx < gx + gateW - 14; bx += 13) {
                g.fill(bx, gy + 12, bx + 4, barBottom, steelDark);
                g.fill(bx + 1, gy + 12, bx + 2, barBottom, steelHi);
            }
            g.fill(gx + 10, barBottom - 5, gx + gateW - 10, barBottom, Theme.withAlpha(0xFFEA580C, alpha));
            g.fill(gx + 12, barBottom - 4, gx + gateW - 12, barBottom - 2, Theme.withAlpha(0xFFFDE047, alpha * 0.85f));
        }

        // Rolling dark foreground ground
        g.fill(0, groundY - 4, sw, sh, Theme.withAlpha(0xFF1A0A0A, alpha * 0.72f));
        g.fill(0, groundY, sw, sh, sil);

        // Sweeping detailed Pterodactyls soaring up and out
        for (int i = 0; i < 5; i++) {
            float p = Math.max(0f, Math.min(1f, (t - 0.08f - i * 0.04f) / 0.78f));
            float dir = (i % 2 == 0) ? -1f : 1f;
            int px = sw / 2 + Math.round(dir * p * (sw * 0.46f) + (i - 2f) * 18f);
            int py = (int) Math.round(gy + 20 - p * (sh * 0.56f) + Math.sin(age * 0.016 + i) * 5);
            int flap = Math.sin(age * 0.022 + i * 1.4) > 0 ? -5 : 4;
            drawDetailedPterodactyl(g, px, py, dir > 0, flap, alpha, i % 2 == 0);
        }

        // Stampeding detailed dinosaurs pouring out of the gate
        float outDist = Math.max(0f, (t - 0.10f) * (sw * 0.65f));
        drawRunningTRex(g, sw / 2 - 22 - Math.round(outDist * 0.85f), groundY, age, sil, dustCol);
        drawRunningTrike(g, sw / 2 + 14 + Math.round(outDist * 0.72f), groundY, age, sil, dustCol);
        drawRunningRaptor(g, sw / 2 - 4 - Math.round(outDist * 1.15f), groundY, age, sil, dustCol, 0.5f);
        drawRunningRaptor(g, sw / 2 + 6 + Math.round(outDist * 1.05f), groundY, age, sil, dustCol, 1.8f);

        // Widescreen letterbox
        int barH = Math.round(20 * Math.min(1f, t / 0.14f) * Math.min(1f, (1f - t) / 0.16f));
        if (barH > 0) {
            g.fill(0, 0, sw, barH, 0xF5070405);
            g.fill(0, sh - barH, sw, sh, 0xF5070405);
            g.fill(0, barH, sw, barH + 1, Theme.withAlpha(0xFFF59E0B, alpha * 0.85f));
            g.fill(0, sh - barH - 1, sw, sh - barH, Theme.withAlpha(0xFFF59E0B, alpha * 0.85f));
        }
    }

    private static void drawDetailedPterodactyl(GuiGraphics g, int cx, int cy, boolean faceRight, int flap, float alpha, boolean orangeTint) {
        int dir = faceRight ? 1 : -1;
        int dark = Theme.withAlpha(orangeTint ? 0xFF7C2D12 : 0xFF1F1210, alpha * 0.96f);
        int mid = Theme.withAlpha(orangeTint ? 0xFFEA580C : 0xFF3F1D18, alpha * 0.96f);
        int hi = Theme.withAlpha(0xFFFDE047, alpha * 0.75f);
        // Inner swept wings
        g.fill(cx - 10, cy - 2 + flap / 2, cx - 2, cy + 2, mid);
        g.fill(cx + 2, cy - 2 + flap / 2, cx + 10, cy + 2, mid);
        // Outer arched wingtips
        g.fill(cx - 18, cy - 5 + flap, cx - 9, cy - 1 + flap / 2, dark);
        g.fill(cx - 16, cy - 4 + flap, cx - 9, cy - 2 + flap / 2, mid);
        g.fill(cx + 9, cy - 5 + flap, cx + 18, cy - 1 + flap / 2, dark);
        g.fill(cx + 9, cy - 4 + flap, cx + 16, cy - 2 + flap / 2, mid);
        // Body + swept crest + pointed beak
        g.fill(cx - 3, cy - 2, cx + 3, cy + 3, dark);
        g.fill(Math.min(cx, cx - dir * 6), cy - 5, Math.max(cx, cx - dir * 6), cy - 2, dark);
        g.fill(Math.min(cx + dir * 2, cx + dir * 10), cy - 2, Math.max(cx + dir * 2, cx + dir * 10), cy + 1, hi);
    }

    /**
     * OGRE (DELTA) 500M+ Cinematic: CONTAINMENT BREACH!
     * Dark storm screen slashed by 3 razor-tapered glowing crimson claw marks,
     * followed by a massive shaded T-Rex smashing steel doors apart and roaring!
     */
    private static void renderOgreCageBreach(GuiGraphics g, int sw, int sh, long age, float t, float alpha) {
        // Warm misty emerald-morning jungle sky gradient
        int bands = 14;
        for (int i = 0; i < bands; i++) {
            float k = i / (float) (bands - 1);
            int col = k < 0.30f ? 0xFF0A241A : (k < 0.62f ? 0xFF14422D : (k < 0.85f ? 0xFF1E5F3E : 0xFF2D7A4C));
            g.fill(0, (i * sh) / bands, sw, ((i + 1) * sh) / bands + 1, Theme.withAlpha(col, alpha * (0.68f + k * 0.24f)));
        }

        // Soft golden sunlight rays filtering down through the jungle canopy
        for (int r = 0; r < 5; r++) {
            int baseX = (int) Math.round(sw * (0.12f + r * 0.19f) + Math.sin(age * 0.0008 + r) * 8);
            for (int st = 0; st < 10; st++) {
                float k = st / 9f;
                int y0 = (st * sh) / 11;
                int y1 = y0 + sh / 10 + 2;
                g.fill(baseX + st * 4, y0, baseX + st * 4 + 14 + st * 2, y1,
                        Theme.withAlpha(0xFFFEF08A, alpha * (0.065f * (1f - k * 0.72f))));
            }
        }

        int groundY = sh - 30;
        int sway = (int) Math.round(Math.sin(age * 0.003) * 2.5);

        // Tall lush prehistoric jungle trees (left, center-right, far-right)
        drawJungleTree(g, Math.round(sw * 0.15f), groundY, Math.round(sh * 0.56f), sway, alpha);
        drawJungleTree(g, Math.round(sw * 0.52f), groundY, Math.round(sh * 0.62f), -sway, alpha);
        drawJungleTree(g, Math.round(sw * 0.86f), groundY, Math.round(sh * 0.54f), sway, alpha);

        // Calm herd of Brachiosauruses gently eating leaves from the treetops
        int nib1 = (int) Math.round(Math.sin(age * 0.011) * 2.5);
        int nib2 = (int) Math.round(Math.cos(age * 0.009 + 1.4) * 2.5);
        drawChillBrachiosaurus(g, Math.round(sw * 0.25f), groundY, 1.0f, false, nib1, age, alpha);
        drawChillBrachiosaurus(g, Math.round(sw * 0.70f), groundY, 0.90f, true, nib2, age + 600, alpha);

        // Gently drifting falling leaves & golden forest pollen
        for (int i = 0; i < 16; i++) {
            float p = ((age * 0.00055f + i * 0.17f) % 1f);
            int lx = (int) Math.round((i * 53) % sw + Math.sin(age * 0.004 + i * 2.1) * 12);
            int ly = Math.round(sh * 0.22f + p * (groundY - sh * 0.20f));
            int col = i % 3 == 0 ? 0xFFFEF08A : (i % 2 == 0 ? 0xFF86EFAC : 0xFF4ADE80);
            int sz = (i % 3 == 0) ? 2 : 3;
            g.fill(lx, ly, lx + sz, ly + 2, Theme.withAlpha(col, alpha * (0.85f - p * 0.45f)));
        }

        // Lush mossy forest floor & fern tufts
        g.fill(0, groundY - 4, sw, groundY + 2, Theme.withAlpha(0xFF15803D, alpha * 0.92f));
        g.fill(0, groundY, sw, sh, Theme.withAlpha(0xFF071F14, alpha * 0.98f));
        for (int fx = 12; fx < sw; fx += 28) {
            int fh = 5 + (fx % 5);
            g.fill(fx, groundY - fh, fx + 4, groundY, Theme.withAlpha(0xFF22C55E, alpha * 0.85f));
            g.fill(fx - 3, groundY - fh + 2, fx + 7, groundY - fh + 4, Theme.withAlpha(0xFF4ADE80, alpha * 0.80f));
        }

        // Soft widescreen letterbox bars
        int barH = Math.round(20 * Math.min(1f, t / 0.14f) * Math.min(1f, (1f - t) / 0.16f));
        if (barH > 0) {
            g.fill(0, 0, sw, barH, 0xF5040B08);
            g.fill(0, sh - barH, sw, sh, 0xF5040B08);
            g.fill(0, barH, sw, barH + 1, Theme.withAlpha(0xFF4ADE80, alpha * 0.80f));
            g.fill(0, sh - barH - 1, sw, sh - barH, Theme.withAlpha(0xFF4ADE80, alpha * 0.80f));
        }
    }

    private static void drawJungleTree(GuiGraphics g, int cx, int groundY, int height, int sway, float alpha) {
        int barkDark = Theme.withAlpha(0xFF2C1810, alpha * 0.96f);
        int barkMid = Theme.withAlpha(0xFF4A2B1D, alpha * 0.96f);
        int barkHi = Theme.withAlpha(0xFF6B422E, alpha * 0.88f);
        int leafDeep = Theme.withAlpha(0xFF0B3D24, alpha * 0.95f);
        int leafMid = Theme.withAlpha(0xFF15803D, alpha * 0.95f);
        int leafBright = Theme.withAlpha(0xFF4ADE80, alpha * 0.88f);
        int leafHi = Theme.withAlpha(0xFF86EFAC, alpha * 0.80f);

        int topY = groundY - height;
        // Flared roots & thick shaded trunk
        g.fill(cx - 14, groundY - 8, cx + 14, groundY, barkDark);
        g.fill(cx - 8, topY + 20, cx + 8, groundY, barkDark);
        g.fill(cx - 5, topY + 20, cx + 6, groundY, barkMid);
        g.fill(cx - 3, topY + 22, cx, groundY - 2, barkHi);
        // Outstretched branches
        g.fill(cx - 26, topY + 28, cx - 4, topY + 34, barkDark);
        g.fill(cx + 4, topY + 24, cx + 28, topY + 30, barkDark);

        // Layered rounded prehistoric canopy crown
        g.fill(cx - 46 + sway, topY - 4, cx + 46 + sway, topY + 30, leafDeep);
        g.fill(cx - 38 + sway, topY - 14, cx + 38 + sway, topY + 22, leafMid);
        g.fill(cx - 26 + sway, topY - 20, cx + 26 + sway, topY + 12, leafBright);
        g.fill(cx - 16 + sway, topY - 22, cx + 18 + sway, topY + 2, leafHi);
    }

    private static void drawChillBrachiosaurus(GuiGraphics g, int x, int groundY, float scale, boolean faceLeft, int nib, long age, float alpha) {
        int dir = faceLeft ? -1 : 1;
        int dDark = Theme.withAlpha(0xFF092E1F, alpha * 0.98f);
        int dMid = Theme.withAlpha(0xFF156032, alpha * 0.98f);
        int dSoft = Theme.withAlpha(0xFF22C55E, alpha * 0.92f);
        int dBelly = Theme.withAlpha(0xFF86EFAC, alpha * 0.78f);

        int s = Math.max(1, Math.round(scale * 2));
        int hipY = groundY - 14 * s;
        int shY = groundY - 19 * s; // Brachiosaurus shoulders sit HIGHER than hips!

        // 4 sturdy tapered legs (front legs taller than hind legs)
        // Rear legs
        g.fill(x - dir * 12 * s, groundY - 10 * s, x - dir * 8 * s, groundY, dDark);
        g.fill(x - dir * 7 * s, groundY - 9 * s, x - dir * 3 * s, groundY, dMid);
        // Front taller legs
        g.fill(x + dir * 4 * s, groundY - 14 * s, x + dir * 8 * s, groundY, dDark);
        g.fill(x + dir * 9 * s, groundY - 13 * s, x + dir * 13 * s, groundY, dMid);

        // Gently swaying long tapered tail dropping downward behind hips
        int tSway = (int) Math.round(Math.sin(age * 0.005) * 2);
        int[] txOffsets = { -14, -20, -26, -32 };
        int[] tyOffsets = { 2, 4, 7, 9 };
        int[] tHeights = { 6, 4, 3, 2 };
        for (int i = 0; i < txOffsets.length; i++) {
            int txA = x + dir * txOffsets[i] * s;
            int txB = x + dir * (txOffsets[i] + 7) * s;
            int yTop = hipY + tyOffsets[i] * s + (i >= 2 ? tSway : 0);
            g.fill(Math.min(txA, txB), yTop, Math.max(txA, txB), yTop + tHeights[i] * s, i < 2 ? dDark : dMid);
        }

        // Sloped real Brachiosaurus torso (higher chest/shoulders sloping down to hips)
        int bodyMinX = Math.min(x - dir * 11 * s, x + dir * 12 * s);
        int bodyMaxX = Math.max(x - dir * 11 * s, x + dir * 12 * s);
        g.fill(bodyMinX, hipY, bodyMaxX, groundY - 9 * s, dDark);
        g.fill(Math.min(x - dir * 4 * s, x + dir * 12 * s), shY, Math.max(x - dir * 4 * s, x + dir * 12 * s), groundY - 9 * s, dDark);
        g.fill(Math.min(x - dir * 8 * s, x + dir * 10 * s), shY + 2 * s, Math.max(x - dir * 8 * s, x + dir * 10 * s), groundY - 10 * s, dMid);
        // Gentle rounded back ridge & soft pale belly highlight
        g.fill(Math.min(x - dir * 6 * s, x + dir * 10 * s), shY + s, Math.max(x - dir * 6 * s, x + dir * 10 * s), shY + 4 * s, dSoft);
        g.fill(Math.min(x - dir * 6 * s, x + dir * 9 * s), groundY - 11 * s, Math.max(x - dir * 6 * s, x + dir * 9 * s), groundY - 9 * s, dBelly);

        // Graceful smoothly arched S-curved tapered neck reaching up into the treetops
        int[] nxOff = { 9, 10, 11, 13, 14, 16 };
        int[] nyTop = { shY - 5 * s, shY - 10 * s, shY - 15 * s, shY - 20 * s, shY - 24 * s, shY - 27 * s };
        int[] nWidth = { 6, 5, 4, 4, 3, 3 };
        for (int i = 0; i < nxOff.length; i++) {
            int cx = x + dir * nxOff[i] * s;
            int y0 = nyTop[i] + (i >= 3 ? nib : nib / 2);
            int y1 = y0 + 7 * s;
            int hw = Math.max(1, (nWidth[i] * s) / 2);
            g.fill(cx - hw, y0, cx + hw + 1, y1, i % 2 == 0 ? dMid : dDark);
            g.fill(cx - hw + 1, y0, cx + hw, y1 - s, i < 4 ? dMid : dSoft);
        }

        // Iconic domed Brachiosaurus head crest + gentle sloping snout + eye + nibbled leaf
        int hx = x + dir * 18 * s;
        int hy = shY - 27 * s + nib;
        // Back of skull + tall rounded crest dome
        g.fill(hx - 3 * s, hy - 3 * s, hx + 3 * s, hy + 2 * s, dMid);
        g.fill(hx - 2 * s, hy - 5 * s, hx + 2 * s, hy - 2 * s, dSoft);
        g.fill(hx - s, hy - 6 * s, hx + s, hy - 4 * s, dBelly);
        // Gentle tapered snout
        int sx0 = hx + dir * 2 * s;
        int sx1 = hx + dir * 6 * s;
        g.fill(Math.min(sx0, sx1), hy - s, Math.max(sx0, sx1), hy + 2 * s, dSoft);
        // Soft calm eye with tiny white highlight
        int ex = hx + dir * s;
        g.fill(ex, hy - 3 * s, ex + 2, hy - 2 * s + 2, Theme.withAlpha(0xFF042214, alpha));
        g.fill(ex, hy - 3 * s, ex + 1, hy - 3 * s + 1, Theme.withAlpha(0xFFECFDF5, alpha * 0.8f));
        // Leaf sprig being gently eaten
        int lx = hx + dir * 7 * s;
        g.fill(lx - 2, hy, lx + 3, hy + 3, Theme.withAlpha(0xFF86EFAC, alpha));
    }

    /**
     * GRIM (CHARLIE) 500M+ Cinematic: FLOOD ALERT!
     * Ocean floods smoothly with shimmering foamy waves (zero dark stripes!),
     * and a sleek tapered Mosasaurus swims by chomping a detailed Great White Shark!
     */
    private static void renderGrimFloodHunt(GuiGraphics g, int sw, int sh, long age, float t, float alpha) {
        float floodP = Math.min(1f, t / 0.28f);
        int waterTop = Math.round(sh * (1f - 0.86f * floodP));
        int waterH = Math.max(1, sh - waterTop);

        // Deep atmospheric lagoon gradient (bright surface teal -> deep abyss navy)
        int bands = 16;
        for (int i = 0; i < bands; i++) {
            float k = i / (float) (bands - 1);
            int y0 = waterTop + (i * waterH) / bands;
            int y1 = waterTop + ((i + 1) * waterH) / bands + 1;
            int col = k < 0.16f ? 0xFF06B6D4 : (k < 0.36f ? 0xFF0891B2 : (k < 0.65f ? 0xFF0B3F56 : 0xFF021420));
            g.fill(0, y0, sw, y1, Theme.withAlpha(col, alpha * (0.76f + k * 0.20f)));
        }

        // Soft glowing aqua underwater light rays drifting diagonally
        for (int r = 0; r < 5; r++) {
            int baseRx = (int) Math.round(((r * 112 + age * 0.012) % (sw + 80)) - 40);
            for (int st = 0; st < 12; st++) {
                float k = st / 11f;
                int ry0 = waterTop + (st * waterH) / 14;
                int ry1 = ry0 + waterH / 12 + 2;
                int rx = baseRx + st * 4;
                int rw = 14 + st * 2;
                g.fill(rx, ry0, rx + rw, ry1, Theme.withAlpha(0xFFA5F3FC, alpha * (0.095f * (1f - k * 0.80f))));
            }
        }

        // Animated foamy wave crest along the rising surface
        for (int wx = 0; wx < sw; wx += 6) {
            int wy = waterTop + (int) Math.round(Math.sin(age * 0.012 + wx * 0.055) * 4);
            g.fill(wx, wy - 2, wx + 6, wy + 4, Theme.withAlpha(0xFF67E8F9, alpha * 0.90f));
            g.fill(wx + 1, wy - 4, wx + 5, wy - 1, Theme.withAlpha(0xFFE0F2FE, alpha * 0.88f));
        }

        // Distant faint coral/rock seabed ridge for depth
        g.fill(0, sh - 18, sw, sh, Theme.withAlpha(0xFF020E16, alpha * 0.88f));
        for (int rx = 18; rx < sw; rx += 54) {
            int rh = 8 + (rx % 10);
            g.fill(rx, sh - 18 - rh, rx + 26, sh - 16, Theme.withAlpha(0xFF031521, alpha * 0.85f));
        }

        // Sleek menacing Mosasaurus gliding silently across the flooded abyss (closed streamlined silhouette!)
        float swimP = Math.max(0f, Math.min(1f, (t - 0.10f) / 0.78f));
        int mosaX = Math.round(-160 + swimP * (sw + 320));
        int mosaY = waterTop + Math.max(76, Math.round(waterH * 0.54f)) + (int) Math.round(Math.sin(age * 0.008) * 6);
        int wag = (int) Math.round(Math.sin(age * 0.014) * 8);

        drawGlidingMosasaurus(g, mosaX, mosaY, wag, alpha);

        // Trailing shimmering bubble wake behind tail & flippers
        for (int i = 0; i < 16; i++) {
            float bp = ((age * 0.0018f + i * 0.15f) % 1f);
            int bx = mosaX - 40 - Math.round(bp * 85f);
            int by = mosaY + (int) Math.round(Math.sin(i * 2.2 + age * 0.01) * 14) - Math.round(bp * 20f);
            int sz = (i % 3 == 0) ? 4 : 2;
            g.fill(bx, by, bx + sz, by + sz, Theme.withAlpha(i % 2 == 0 ? 0xFFE0F2FE : 0xFF67E8F9, alpha * (1f - bp * 0.75f)));
        }

        // Ambient rising ocean bubbles across the entire flooded screen
        for (int b = 0; b < 24; b++) {
            float p = ((age * 0.0008f + b * 0.23f) % 1f);
            int bx = (b * 47) % sw + (int) Math.round(Math.sin(age * 0.006 + b) * 4);
            int by = sh - Math.round(p * waterH);
            int sz = (b % 4 == 0) ? 4 : 2;
            g.fill(bx, by, bx + sz, by + sz, Theme.withAlpha(0xFFA5F3FC, alpha * 0.55f * (1f - p * 0.4f)));
        }

        // Letterbox bars
        int barH = Math.round(20 * Math.min(1f, t / 0.14f) * Math.min(1f, (1f - t) / 0.16f));
        if (barH > 0) {
            g.fill(0, 0, sw, barH, 0xF5020A10);
            g.fill(0, sh - barH, sw, sh, 0xF5020A10);
            g.fill(0, barH, sw, barH + 1, Theme.withAlpha(0xFF2DD4BF, alpha * 0.85f));
            g.fill(0, sh - barH - 1, sw, sh - barH, Theme.withAlpha(0xFF2DD4BF, alpha * 0.85f));
        }
    }

    /**
     * Sleek, streamlined Jurassic World–style Mosasaurus silhouette gliding silently through the abyss.
     * Smooth tapered body, swept crescent fluke, diamond hydrofoil flippers, and a single gleaming cyan eye.
     */
    private static void drawGlidingMosasaurus(GuiGraphics g, int x, int y, int wag, float alpha) {
        int sil = Theme.withAlpha(0xFF031A26, alpha * 0.97f);
        int mid = Theme.withAlpha(0xFF083F55, alpha * 0.96f);
        int rim = Theme.withAlpha(0xFF2DD4BF, alpha * 0.88f);
        int belly = Theme.withAlpha(0xFF67E8F9, alpha * 0.55f);

        // Sweeping forked crescent tail fluke
        g.fill(x - 102, y - 20 + wag, x - 92, y - 6 + wag, sil);
        g.fill(x - 96, y - 10 + wag, x - 84, y + 1 + wag, sil);
        g.fill(x - 98, y + 7 + wag, x - 88, y + 19 + wag, sil);
        g.fill(x - 92, y + 1 + wag, x - 82, y + 9 + wag, sil);

        // Smoothly curved S-tapered tail segments
        int[] tx = { -84, -68, -50, -30, -10 };
        int[] tw = { 18, 20, 22, 24, 26 };
        int[] th = { 6, 10, 14, 19, 24 };
        for (int i = 0; i < tx.length; i++) {
            int yo = Math.round(wag * ((5 - i) / 6f));
            g.fill(x + tx[i], y - th[i] / 2 + yo, x + tx[i] + tw[i], y + th[i] / 2 + yo, i < 2 ? sil : mid);
            g.fill(x + tx[i], y - th[i] / 2 + yo, x + tx[i] + tw[i], y - th[i] / 2 + 2 + yo, rim);
        }

        // Massive streamlined torso with subtle teal top rim-light
        g.fill(x + 8, y - 15, x + 78, y + 14, sil);
        g.fill(x + 12, y - 13, x + 76, y + 8, mid);
        g.fill(x + 16, y - 16, x + 72, y - 12, rim);
        g.fill(x + 16, y + 8, x + 72, y + 13, belly);

        // Rear swept diamond paddle
        g.fill(x + 6, y + 10, x + 22, y + 20, sil);
        g.fill(x + 0, y + 18, x + 16, y + 28, mid);
        g.fill(x - 4, y + 25, x + 8, y + 31, sil);

        // Front powerful swept diamond flipper
        g.fill(x + 48, y + 8, x + 68, y + 22, sil);
        g.fill(x + 40, y + 18, x + 60, y + 32, mid);
        g.fill(x + 34, y + 28, x + 50, y + 38, sil);
        g.fill(x + 56, y + 10, x + 66, y + 14, rim);

        // Sleek closed predatory skull tapering cleanly to a sharp snout
        g.fill(x + 76, y - 13, x + 102, y + 9, sil);
        g.fill(x + 80, y - 11, x + 114, y + 6, mid);
        g.fill(x + 110, y - 7, x + 130, y + 4, sil);
        g.fill(x + 126, y - 4, x + 140, y + 2, mid);
        g.fill(x + 82, y - 13, x + 116, y - 10, rim);
        // Subtle lower jaw contour line
        g.fill(x + 84, y + 4, x + 132, y + 6, Theme.withAlpha(0xFF0E7490, alpha * 0.9f));

        // Single menacing glowing icy-cyan slit eye
        g.fill(x + 92, y - 8, x + 98, y - 5, Theme.withAlpha(0xFF67E8F9, alpha));
        g.fill(x + 95, y - 8, x + 96, y - 5, Theme.withAlpha(0xFF020617, alpha));
    }

    /**
     * Theme-specific animated effects wrapping directly around the payment banner card:
     * - VELO (Blue): Molten lava drips, glowing magma crust & rising embers
     * - STAR (Pterodactyl): Twinkling stars, shooting star streaks & cosmic stardust
     * - OGRE (T-Rex): Jungle vines, emerald leaf clusters & drifting fireflies
     * - GRIM (Mosasaurus): Shimmering water droplets, splash foam & rising bubbles
     */
    private static void drawBannerThemeEffects(GuiGraphics g, int bx, int by, int bw, int bh, Theme.SquadTheme th, long age, float alpha) {
        switch (th) {
            case ECHO -> {
                // STAR: Stars & space stardust orbiting the banner
                for (int i = 0; i < 14; i++) {
                    double ang = (age * 0.0014) + i * (Math.PI * 2.0 / 14.0);
                    int sx = bx + bw / 2 + (int) Math.round(Math.cos(ang) * (bw / 2.0 + 12));
                    int sy = by + bh / 2 + (int) Math.round(Math.sin(ang) * (bh / 2.0 + 10));
                    float twinkle = (float) (0.45 + 0.55 * Math.sin(age * 0.015 + i * 2.1));
                    int col = (i % 3 == 0) ? 0xFFFFFFFF : ((i % 3 == 1) ? 0xFFFDE047 : 0xFFFB923C);
                    // Cross-shaped twinkle star for larger stars
                    if (i % 2 == 0) {
                        g.fill(sx - 2, sy, sx + 3, sy + 1, Theme.withAlpha(col, alpha * twinkle));
                        g.fill(sx, sy - 2, sx + 1, sy + 3, Theme.withAlpha(col, alpha * twinkle));
                    } else {
                        g.fill(sx, sy, sx + 2, sy + 2, Theme.withAlpha(col, alpha * twinkle));
                    }
                }
                // Mini shooting stars darting past top/bottom of banner
                float sp = (age % 900L) / 900f;
                int stx = bx + Math.round(sp * bw);
                for (int s = 0; s < 6; s++) {
                    g.fill(stx - s * 4, by - 7 - s, stx - s * 4 + 2, by - 5 - s,
                            Theme.withAlpha(s < 2 ? 0xFFFFFFFF : 0xFFFDE047, alpha * (1f - s / 6f)));
                }
            }
            case DELTA -> {
                // OGRE: Forest vines, emerald fern clusters & glowing jungle fireflies
                int vDark = Theme.withAlpha(0xFF14532D, alpha * 0.96f);
                int vMid = Theme.withAlpha(0xFF22C55E, alpha * 0.95f);
                int vHi = Theme.withAlpha(0xFF86EFAC, alpha * 0.90f);
                // Corner leaf clusters draping over top corners
                g.fill(bx - 5, by - 4, bx + 12, by + 3, vDark);
                g.fill(bx - 3, by - 3, bx + 8, by + 2, vMid);
                g.fill(bx + 2, by - 5, bx + 7, by - 1, vHi);
                g.fill(bx + bw - 12, by - 4, bx + bw + 5, by + 3, vDark);
                g.fill(bx + bw - 8, by - 3, bx + bw + 3, by + 2, vMid);
                g.fill(bx + bw - 7, by - 5, bx + bw - 2, by - 1, vHi);
                // Swaying hanging vines dropping below the banner
                for (int i = 0; i < 6; i++) {
                    int vx = bx + 14 + i * ((bw - 28) / 5);
                    int vLen = 7 + (i % 3) * 4;
                    int sway = (int) Math.round(Math.sin(age * 0.008 + i * 1.4) * 2);
                    g.fill(vx, by + bh, vx + 2, by + bh + vLen / 2, vDark);
                    g.fill(vx + sway, by + bh + vLen / 2, vx + sway + 2, by + bh + vLen, vMid);
                    g.fill(vx + sway - 2, by + bh + vLen - 2, vx + sway + 4, by + bh + vLen, vHi);
                }
                // Drifting golden-green jungle fireflies
                for (int f = 0; f < 8; f++) {
                    int fx = bx - 10 + ((f * 41) % (bw + 20)) + (int) Math.round(Math.sin(age * 0.006 + f * 1.8) * 5);
                    int fy = by - 8 + ((f * 23) % (bh + 18)) + (int) Math.round(Math.cos(age * 0.007 + f) * 4);
                    float glow = (float) (0.4 + 0.6 * Math.sin(age * 0.014 + f));
                    g.fill(fx, fy, fx + 2, fy + 2, Theme.withAlpha(f % 2 == 0 ? 0xFFA3E635 : 0xFFFEF08A, alpha * glow));
                }
            }
            case CHARLIE -> {
                // GRIM: Bubbles, shimmering water droplets & splash crests around banner
                int wMid = Theme.withAlpha(0xFF0891B2, alpha * 0.88f);
                int wHi = Theme.withAlpha(0xFF67E8F9, alpha * 0.92f);
                int wFoam = Theme.withAlpha(0xFFE0F2FE, alpha * 0.92f);
                // Rippling foamy water rim along top & bottom of banner
                for (int wx = 0; wx < bw; wx += 8) {
                    int wy = (int) Math.round(Math.sin(age * 0.014 + wx * 0.12) * 2);
                    g.fill(bx + wx, by - 3 + wy, bx + wx + 7, by, wMid);
                    g.fill(bx + wx + 1, by - 4 + wy, bx + wx + 5, by - 2 + wy, wFoam);
                }
                // Floating bubbles around all edges of the banner
                for (int b = 0; b < 12; b++) {
                    float p = ((age * 0.0016f + b * 0.19f) % 1f);
                    int bxx = (b < 6) ? (bx - 10 + (b % 3) * 4 - 4) : (bx + bw + 4 + (b % 3) * 4);
                    int byy = by + bh + 6 - Math.round(p * (bh + 22));
                    int sz = (b % 3 == 0) ? 4 : 3;
                    g.fill(bxx, byy, bxx + sz, byy + sz, wHi);
                    g.fill(bxx + 1, byy + 1, bxx + Math.max(2, sz - 1), byy + Math.max(2, sz - 1), wFoam);
                }
            }
            default -> {
                // VELO (Blue): Meteor Shower lava drips, molten glow & rising embers around banner
                int lDark = Theme.withAlpha(0xFF991B1B, alpha * 0.92f);
                int lMid = Theme.withAlpha(0xFFF97316, alpha * 0.95f);
                int lHot = Theme.withAlpha(0xFFFDE047, alpha * 0.95f);
                // Flickering lava drips hanging off bottom edge
                for (int i = 0; i < 8; i++) {
                    int lx = bx + 12 + i * ((bw - 24) / 7);
                    int drip = 4 + (int) Math.round((0.5 + 0.5 * Math.sin(age * 0.011 + i * 1.9)) * 7);
                    g.fill(lx, by + bh, lx + 4, by + bh + drip, lDark);
                    g.fill(lx + 1, by + bh, lx + 3, by + bh + Math.max(2, drip - 1), lMid);
                    g.fill(lx + 1, by + bh + drip - 2, lx + 2, by + bh + drip, lHot);
                }
                // Rising glowing lava embers floating off the top & sides
                for (int e = 0; e < 12; e++) {
                    float p = ((age * 0.0020f + e * 0.17f) % 1f);
                    int ex = bx + 6 + ((e * 37) % Math.max(1, bw - 12)) + (int) Math.round(Math.sin(age * 0.01 + e) * 4);
                    int ey = by - 2 - Math.round(p * 18);
                    g.fill(ex, ey, ex + 2, ey + 2, Theme.withAlpha(e % 2 == 0 ? 0xFFFDE047 : 0xFFF97316, alpha * (1f - p * 0.7f)));
                }
            }
        }
    }

    /**
     * BIG FINALE EFFECT playing across the whole screen at the end of EVERY payment animation (f = 0 -> 1).
     */
    private static void renderBigFinale(GuiGraphics g, int sw, int sh, Theme.SquadTheme th, float f, long age, float alpha) {
        int cx = sw / 2;
        int cy = sh / 2;
        float flash = Math.max(0f, 1f - Math.abs(f - 0.18f) / 0.22f);
        float ring = Math.min(1f, f * 1.25f);
        float fade = Math.max(0f, 1f - f);

        int flashCol = switch (th) {
            case ECHO -> 0xFFFFF8DC;
            case DELTA -> 0xFFBBF7D0;
            case CHARLIE -> 0xFFE0F2FE;
            default -> 0xFFFFE4A0;
        };
        int ringCol = switch (th) {
            case ECHO -> 0xFFFDE047;
            case DELTA -> 0xFF4ADE80;
            case CHARLIE -> 0xFF2DD4BF;
            default -> 0xFFF97316;
        };

        // 1) Dramatic screen-wide peak flash
        if (flash > 0f) {
            g.fill(0, 0, sw, sh, Theme.withAlpha(flashCol, flash * 0.34f));
        }

        // 2) Massive expanding radial shockwave frame (2 concentric rings)
        for (int k = 0; k < 2; k++) {
            float rr = Math.max(0f, Math.min(1f, ring - k * 0.16f));
            if (rr <= 0f) continue;
            int rw = Math.round(rr * sw * 0.56f);
            int rh = Math.round(rr * sh * 0.56f);
            int col = Theme.withAlpha(k == 0 ? flashCol : ringCol, fade * 0.85f);
            g.fill(cx - rw, cy - rh, cx + rw, cy - rh + 3, col);
            g.fill(cx - rw, cy + rh - 3, cx + rw, cy + rh, col);
            g.fill(cx - rw, cy - rh, cx - rw + 3, cy + rh, col);
            g.fill(cx + rw - 3, cy - rh, cx + rw, cy + rh, col);
        }

        // 3) Radial burst particles exploding outward in 16 directions
        for (int i = 0; i < 16; i++) {
            double ang = i * (Math.PI * 2.0 / 16.0);
            int dist = Math.round(24 + ring * Math.min(sw, sh) * 0.62f);
            int px = cx + (int) Math.round(Math.cos(ang) * dist);
            int py = cy + (int) Math.round(Math.sin(ang) * dist);
            int sz = (i % 2 == 0) ? 5 : 3;
            g.fill(px - sz / 2, py - sz / 2, px + sz / 2 + 1, py + sz / 2 + 1,
                    Theme.withAlpha(i % 2 == 0 ? flashCol : ringCol, fade * 0.92f));
        }
    }

    /**
     * Crisp deterministic 8x8 pixel Minecraft player avatar face badge for Exhibit 9 payouts.
     */
    private static void drawPayerAvatar(GuiGraphics g, int x, int y, int size, String username, float alpha, Theme.SquadTheme th) {
        int h = username == null ? 0 : username.hashCode();
        int skin = 0xFFE0B48A;
        int hairPalette[] = { 0xFF3B2416, 0xFF1E293B, 0xFF7C2D12, 0xFF854D0E, 0xFF374151 };
        int eyePalette[] = { 0xFF0284C7, 0xFF16A34A, 0xFF7C3AED, 0xFFB45309 };
        int hair = hairPalette[Math.abs(h) % hairPalette.length];
        int eye = eyePalette[Math.abs(h >> 4) % eyePalette.length];
        int shirt = 0xFFEA580C;

        g.fill(x - 2, y - 2, x + size + 2, y + size + 2, Theme.withAlpha(th.accent, alpha));
        g.fill(x - 1, y - 1, x + size + 1, y + size + 1, Theme.withAlpha(0xFF0A0F14, alpha));
        int cell = Math.max(1, size / 8);
        for (int gy = 0; gy < 8; gy++) {
            for (int gx = 0; gx < 8; gx++) {
                int c = skin;
                if (gy <= 1 || (gy == 2 && (gx == 0 || gx == 7))) c = hair;
                else if (gy == 4 && (gx == 1 || gx == 6)) c = 0xFFFFFFFF;
                else if (gy == 4 && (gx == 2 || gx == 5)) c = eye;
                else if (gy == 6 && gx >= 2 && gx <= 5) c = 0xFF9A6A4E;
                else if (gy == 7 && (gx == 0 || gx == 7)) c = shirt;
                g.fill(x + gx * cell, y + gy * cell, x + (gx + 1) * cell, y + (gy + 1) * cell, Theme.withAlpha(c, alpha));
            }
        }
    }

    private static void renderExplodingVolcano(GuiGraphics g, int cx, int baseY, int vH, long age, float t, float alpha) {
        int baseHalfW = Math.round(vH * 1.25f);
        int craterHalfW = Math.max(10, Math.round(vH * 0.22f));
        int topY = baseY - vH;
        float erupt = Math.max(0f, Math.min(1f, (t - 0.12f) / 0.22f));

        // 1) Soft stepped glow halo behind volcano peak (no boxy edges)
        if (erupt > 0f) {
            int pulse = (int) Math.round(Math.sin(age * 0.015) * 4);
            for (int r = 4; r >= 1; r--) {
                int hw = Math.round((craterHalfW * 0.9f + r * 14 + pulse) * (0.65f + 0.35f * erupt));
                int hh = Math.round((10 + r * 9) * (0.65f + 0.35f * erupt));
                int col = r > 2 ? 0xFFDC2626 : 0xFFF97316;
                float a = alpha * (0.08f + (5 - r) * 0.04f) * erupt;
                g.fill(cx - hw, topY - hh + 4, cx + hw, topY + hh / 3, Theme.withAlpha(col, a));
                g.fill(cx - hw + 8, topY - hh, cx + hw - 8, topY + hh / 3, Theme.withAlpha(col, a * 0.8f));
            }
        }

        // 2) Billowing fiery eruption plume + ash cloud + lava bombs
        if (erupt > 0f) {
            int plumeH = Math.round(vH * (0.30f + 0.65f * erupt));
            int colW = Math.max(6, Math.round(craterHalfW * (0.75f + 0.35f * erupt)));
            for (int py = 0; py < plumeH; py += 5) {
                float k = py / (float) Math.max(1, plumeH);
                int spread = colW + Math.round(k * k * 24f);
                int wob = (int) Math.round(Math.sin(age * 0.012 + py * 0.16) * 3);
                // Fiery orange/yellow/crimson gradient -> dark volcanic ash at top
                int outerC = k < 0.35f ? 0xFFEA580C : (k < 0.68f ? 0xFFB91C1C : 0xFF2B181E);
                int innerC = k < 0.42f ? 0xFFFDE047 : (k < 0.72f ? 0xFFF97316 : 0xFF7F1D1D);
                g.fill(cx - spread + wob, topY - py - 5, cx + spread + wob, topY - py + 1,
                        Theme.withAlpha(outerC, alpha * (0.88f - k * 0.25f)));
                int innerW = Math.max(2, spread - 4);
                g.fill(cx - innerW + wob, topY - py - 4, cx + innerW + wob, topY - py + 1,
                        Theme.withAlpha(innerC, alpha * (0.90f - k * 0.35f)));
            }

            // Ash cloud cap at top of plume
            int capY = topY - plumeH;
            int capW = Math.round(24 + erupt * 30);
            g.fill(cx - capW, capY - 6, cx + capW, capY + 6, Theme.withAlpha(0xFF1F1218, alpha * 0.80f));
            g.fill(cx - capW + 8, capY - 12, cx + capW - 8, capY + 2, Theme.withAlpha(0xFF451A1C, alpha * 0.72f));

            // Arcing volcanic lava bombs blasting outward
            for (int i = 0; i < 14; i++) {
                float p = ((t * 2.4f + i * 0.19f) % 1f);
                float side = (i % 2 == 0 ? 1f : -1f) * (0.40f + (i % 3) * 0.34f);
                int bx = cx + Math.round(side * p * (vH * 1.35f));
                int by = topY - Math.round((4f * p * (1f - p)) * (vH * 0.95f));
                int bCol = i % 3 == 0 ? 0xFFFDE047 : 0xFFF97316;
                g.fill(bx - 2, by - 2, bx + 2, by + 2, Theme.withAlpha(bCol, alpha * (1f - p * 0.5f)));
            }
        }

        // 3) Stepped volcanic mountain cone (dark basalt + glowing rim)
        int coneSteps = Math.max(12, vH / 4);
        int rock = Theme.withAlpha(0xFF1A0B0F, alpha * 0.96f);
        int rim = Theme.withAlpha(0xFF7C2D12, alpha * 0.75f);
        for (int s = 0; s < coneSteps; s++) {
            float k = s / (float) (coneSteps - 1);
            int y0 = topY + (s * vH) / coneSteps;
            int y1 = topY + ((s + 1) * vH) / coneSteps + 1;
            int hw = craterHalfW + Math.round((baseHalfW - craterHalfW) * (k * k * 0.35f + k * 0.65f));
            g.fill(cx - hw, y0, cx + hw, y1, rock);
            // Warm orange glow along crater slopes
            if (k < 0.45f) {
                g.fill(cx - hw, y0, cx - hw + 3, y1, rim);
                g.fill(cx + hw - 3, y0, cx + hw, y1, rim);
            }
        }

        // 4) Molten lava rivers streaming down the volcano
        int lavaFlow = Math.round(vH * Math.min(1f, 0.25f + erupt * 0.85f));
        int lavaCol = Theme.withAlpha(0xFFF97316, alpha * 0.92f);
        int hotCol = Theme.withAlpha(0xFFFDE047, alpha * 0.92f);
        for (int ly = 0; ly < lavaFlow; ly += 4) {
            float k = ly / (float) Math.max(1, vH);
            int lx1 = cx - Math.round(4 + k * (baseHalfW * 0.42f) + (float) Math.sin(ly * 0.22) * 3);
            int lx2 = cx + Math.round(2 + k * (baseHalfW * 0.30f) + (float) Math.cos(ly * 0.19) * 3);
            g.fill(lx1, topY + ly, lx1 + 3, topY + ly + 5, lavaCol);
            g.fill(lx2, topY + ly, lx2 + 2, topY + ly + 5, lavaCol);
            if (ly < lavaFlow * 0.45f) {
                g.fill(lx1 + 1, topY + ly, lx1 + 2, topY + ly + 3, hotCol);
            }
        }

        // Bright glowing crater mouth
        g.fill(cx - craterHalfW, topY - 2, cx + craterHalfW, topY + 4, Theme.withAlpha(0xFFF97316, alpha));
        g.fill(cx - craterHalfW + 3, topY - 1, cx + craterHalfW - 3, topY + 2, Theme.withAlpha(0xFFFFFCE8, alpha));
    }

    private static void drawRunningTRex(GuiGraphics g, int x, int gy, long age, int sil, int dust) {
        int bob = (int) Math.round(Math.abs(Math.sin(age * 0.022)) * 2.5);
        int leg = (int) Math.round(Math.sin(age * 0.022) * 5);
        // Dust puff behind feet
        g.fill(x + 16, gy - 3, x + 21, gy, dust);
        // Legs (animated stride)
        g.fill(x + 2 + leg, gy - 8, x + 6 + leg, gy, sil);
        g.fill(x + 8 - leg, gy - 8, x + 12 - leg, gy, sil);
        // Torso & tail (facing left, running from volcano)
        g.fill(x, gy - 15 - bob, x + 14, gy - 6 - bob, sil);
        g.fill(x + 12, gy - 12 - bob, x + 28, gy - 7 - bob, sil);
        // Neck & roaring head facing left
        g.fill(x - 6, gy - 23 - bob, x + 6, gy - 13 - bob, sil);
        g.fill(x - 14, gy - 22 - bob, x - 4, gy - 16 - bob, sil);
    }

    private static void drawRunningTrike(GuiGraphics g, int x, int gy, long age, int sil, int dust) {
        int bob = (int) Math.round(Math.abs(Math.sin(age * 0.019 + 1.1)) * 1.5);
        int leg = (int) Math.round(Math.sin(age * 0.019 + 1.1) * 4);
        g.fill(x + 20, gy - 3, x + 25, gy, dust);
        // Legs
        g.fill(x + 2 + leg, gy - 6, x + 6 + leg, gy, sil);
        g.fill(x + 12 - leg, gy - 6, x + 16 - leg, gy, sil);
        // Body & tail (facing left)
        g.fill(x, gy - 13 - bob, x + 19, gy - 5 - bob, sil);
        g.fill(x + 17, gy - 10 - bob, x + 26, gy - 6 - bob, sil);
        // Frill & horns
        g.fill(x - 5, gy - 19 - bob, x + 1, gy - 7 - bob, sil);
        g.fill(x - 12, gy - 14 - bob, x - 4, gy - 7 - bob, sil);
        g.fill(x - 14, gy - 16 - bob, x - 9, gy - 13 - bob, sil);
    }

    private static void drawRunningRaptor(GuiGraphics g, int x, int gy, long age, int sil, int dust, float phase) {
        int bob = (int) Math.round(Math.abs(Math.sin(age * 0.032 + phase)) * 2.5);
        int leg = (int) Math.round(Math.sin(age * 0.032 + phase) * 4);
        g.fill(x + 12, gy - 2, x + 16, gy, dust);
        // Fast legs
        g.fill(x + 1 + leg, gy - 6, x + 3 + leg, gy, sil);
        g.fill(x + 5 - leg, gy - 6, x + 7 - leg, gy, sil);
        // Sleek leaning body & long tail (facing left)
        g.fill(x - 2, gy - 10 - bob, x + 9, gy - 5 - bob, sil);
        g.fill(x + 8, gy - 9 - bob, x + 20, gy - 7 - bob, sil);
        // Head
        g.fill(x - 9, gy - 13 - bob, x - 1, gy - 9 - bob, sil);
    }

    private static void drawRunningBrach(GuiGraphics g, int x, int gy, long age, int sil, int dust) {
        int sway = (int) Math.round(Math.sin(age * 0.012) * 3);
        int leg = (int) Math.round(Math.sin(age * 0.014) * 3);
        g.fill(x - 5, gy - 3, x, gy, dust);
        // Legs
        g.fill(x + 2 + leg, gy - 7, x + 6 + leg, gy, sil);
        g.fill(x + 12 - leg, gy - 7, x + 16 - leg, gy, sil);
        // Body & tail (lumbering right)
        g.fill(x, gy - 14, x + 19, gy - 5, sil);
        g.fill(x - 12, gy - 10, x + 2, gy - 5, sil);
        // Long swaying neck & head
        g.fill(x + 15 + sway, gy - 34, x + 21 + sway, gy - 12, sil);
        g.fill(x + 19 + sway, gy - 37, x + 30 + sway, gy - 32, sil);
    }

    /**
     * Two roaring pixel-art T-Rex heads flanking the Apex Payout banner,
     * with pulsing sonic roar arcs and amber energy bursts toward the center.
     */
    private static void renderFlankingTRexRoar(GuiGraphics g, int bx, int by, int bw, int bh, long age, float t, float alpha) {
        int green = Theme.withAlpha(0x228B4C, alpha);
        int bright = Theme.withAlpha(0x4ADE80, alpha);
        int dark = Theme.withAlpha(0x14532D, alpha);
        int mouthIn = Theme.withAlpha(0x7F1D1D, alpha);
        int tongue = Theme.withAlpha(0xF87171, alpha);
        int teeth = Theme.withAlpha(0xFFFFFF, alpha);
        int eye = Theme.withAlpha(0xFBBF24, alpha);
        int pupil = Theme.withAlpha(0x0A0A0C, alpha);

        int jawPulse = (t > 0.08f && t < 0.72f) ? (int) Math.round(Math.abs(Math.sin(age * 0.018)) * 2.0) : 0;
        int slideIn = Math.round((1f - Math.min(1f, t / 0.14f)) * 26f);

        // 1) Fiery amber side energy glow framing left & right edges of the box
        float glowPulse = (float) (0.5 + 0.5 * Math.sin(age * 0.012));
        for (int p = 1; p <= 4; p++) {
            float ga = alpha * (0.30f - p * 0.055f) * (0.80f + 0.25f * glowPulse);
            int gCol = Theme.withAlpha(p <= 2 ? 0xFFF97316 : 0xFFDC2626, ga);
            g.fill(bx - p * 2, by - p, bx, by + bh + p, gCol);
            g.fill(bx + bw, by - p, bx + bw + p * 2, by + bh + p, gCol);
        }

        // 2) Flickering corner claw/flame flares hugging the side edges
        int cy = by + bh / 2;
        for (int yOff = 2; yOff < bh - 2; yOff += 5) {
            double nL = Math.sin(age * 0.025 + yOff * 0.45) * 0.6 + Math.cos(age * 0.017 - yOff * 0.28) * 0.4;
            double nR = Math.sin(age * 0.027 - yOff * 0.41) * 0.6 + Math.cos(age * 0.019 + yOff * 0.31) * 0.4;
            int fL = 3 + (int) Math.round((nL + 1.0) * 3.5);
            int fR = 3 + (int) Math.round((nR + 1.0) * 3.5);
            g.fill(bx - fL, by + yOff, bx, by + yOff + 3, Theme.withAlpha(0xFFEA580C, alpha * 0.85f));
            g.fill(bx - Math.max(1, fL / 2), by + yOff + 1, bx, by + yOff + 2, Theme.withAlpha(0xFFFEF08A, alpha * 0.90f));
            g.fill(bx + bw, by + yOff, bx + bw + fR, by + yOff + 3, Theme.withAlpha(0xFFEA580C, alpha * 0.85f));
            g.fill(bx + bw, by + yOff + 1, bx + bw + Math.max(1, fR / 2), by + yOff + 2, Theme.withAlpha(0xFFFEF08A, alpha * 0.90f));
        }

        // 3) Electric-fence lightning streaks cracking along both vertical edges
        long step = age / 70L;
        for (int side = -1; side <= 1; side += 2) {
            int baseEdge = side < 0 ? (bx - 2) : (bx + bw + 2);
            int py = by + 3;
            int px = baseEdge;
            while (py < by + bh - 4) {
                int segH = 6 + (int) ((step * 17 + py * 3 + side) & 3);
                int jitter = ((int) Math.sin(step * 1.9 + py * 0.5 + side * 2) > 0 ? 1 : -1) * (1 + (py % 2));
                int nx = baseEdge + side * Math.abs(jitter);
                g.fill(Math.min(px, nx), py, Math.max(px, nx) + 1, Math.min(by + bh - 2, py + segH),
                        Theme.withAlpha(0xFFFDE047, alpha * 0.85f));
                g.fill(Math.min(px, nx), py, Math.max(px, nx) + 2, Math.min(by + bh - 2, py + segH / 2 + 1),
                        Theme.withAlpha(0xFFFFFFFF, alpha * 0.55f));
                px = nx;
                py += segH;
            }
        }

        // Left T-Rex (facing right -> roaring inward)
        drawRoaringTRexHead(g, bx - 72 - slideIn, by + 2, 2, true, jawPulse, green, bright, dark, mouthIn, tongue, teeth, eye, pupil);
        // Right T-Rex (facing left -> roaring inward)
        drawRoaringTRexHead(g, bx + bw + 28 + slideIn, by + 2, 2, false, jawPulse, green, bright, dark, mouthIn, tongue, teeth, eye, pupil);

        // 4) Curved pulsing sonic roar shockwave arcs ((( )))
        float pulse = (age % 620L) / 620f;
        for (int i = 0; i < 3; i++) {
            float k = (pulse + i * 0.33f) % 1f;
            float wa = alpha * (1f - k) * 0.92f;
            int off = 3 + Math.round(k * 24f);
            int halfH = 5 + Math.round(k * 15f);
            int col = Theme.withAlpha(i == 0 ? 0xFFFEF08A : (i == 1 ? 0xFFFBBF24 : 0xFFF97316), wa);
            // Left arc bulging toward banner
            int lx = bx - 29 + off;
            g.fill(lx, cy - halfH + 3, lx + 2, cy + halfH - 3, col);
            g.fill(lx - 2, cy - halfH, lx, cy - halfH + 4, col);
            g.fill(lx - 2, cy + halfH - 4, lx, cy + halfH, col);
            // Right arc bulging toward banner
            int rx = bx + bw + 27 - off;
            g.fill(rx, cy - halfH + 3, rx + 2, cy + halfH - 3, col);
            g.fill(rx + 2, cy - halfH, rx + 4, cy - halfH + 4, col);
            g.fill(rx + 2, cy + halfH - 4, rx + 4, cy + halfH, col);
        }

        // 5) Horizontal roar-blast spark particles shooting from mouths into box edges
        for (int s = 0; s < 6; s++) {
            float p = ((age * 0.0022f + s * 0.21f) % 1f);
            int yOff = (int) Math.round(Math.sin(s * 2.4 + age * 0.01) * 10);
            int col = Theme.withAlpha(s % 2 == 0 ? 0xFFFEF08A : 0xFFF97316, alpha * (1f - p * 0.7f));
            int lx = bx - 28 + Math.round(p * 26f);
            int rx = bx + bw + 26 - Math.round(p * 26f);
            g.fill(lx, cy + yOff, lx + 2, cy + yOff + 2, col);
            g.fill(rx, cy - yOff, rx + 2, cy - yOff + 2, col);
        }
    }

    /**
     * STAR (Pterodactyl / Sunset) theme payout:
     * Flanking swooping Pterodactyls flapping inward, sunset wind-gust streaks, and amber flares.
     */
    private static void renderStarPterodactylPayout(GuiGraphics g, int bx, int by, int bw, int bh, long age, float t, float alpha) {
        int slideIn = Math.round((1f - Math.min(1f, t / 0.14f)) * 28f);
        int cy = by + bh / 2;
        float glowPulse = (float) (0.5 + 0.5 * Math.sin(age * 0.011));

        // Warm sunset side glow
        for (int p = 1; p <= 4; p++) {
            float ga = alpha * (0.28f - p * 0.052f) * (0.80f + 0.25f * glowPulse);
            int gCol = Theme.withAlpha(p <= 2 ? 0xFFF59E0B : 0xFFEA580C, ga);
            g.fill(bx - p * 2, by - p, bx, by + bh + p, gCol);
            g.fill(bx + bw, by - p, bx + bw + p * 2, by + bh + p, gCol);
        }

        // Fast horizontal sunset wind-gust streaks shooting off both sides
        for (int i = 0; i < 6; i++) {
            float k = ((age * 0.0028f + i * 0.19f) % 1f);
            int yy = by + 6 + (i * 8) % (bh - 10);
            int len = 8 + (i % 3) * 5;
            int lx = bx - Math.round(k * 28f) - len;
            int rx = bx + bw + Math.round(k * 28f);
            int col = Theme.withAlpha(i % 2 == 0 ? 0xFFFDE68A : 0xFFFB923C, alpha * (1f - k) * 0.85f);
            g.fill(lx, yy, lx + len, yy + 2, col);
            g.fill(rx, yy, rx + len, yy + 2, col);
        }

        // Flapping Pterodactyl silhouettes flanking both sides
        int flap = (int) Math.round(Math.sin(age * 0.022) * 5);
        int swoop = (int) Math.round(Math.cos(age * 0.010) * 3);
        drawPterodactylFlank(g, bx - 44 - slideIn, cy - 6 + swoop, true, flap, alpha);
        drawPterodactylFlank(g, bx + bw + 44 + slideIn, cy - 6 - swoop, false, -flap, alpha);

        // Golden feather / ember diamonds
        for (int s = 0; s < 6; s++) {
            float p = ((age * 0.002f + s * 0.23f) % 1f);
            int yOff = (int) Math.round(Math.sin(s * 2.1 + age * 0.009) * 14);
            int col = Theme.withAlpha(s % 2 == 0 ? 0xFFFDE047 : 0xFFFB923C, alpha * (1f - p * 0.7f));
            g.fill(bx - 10 - Math.round(p * 24f), cy + yOff, bx - 7 - Math.round(p * 24f), cy + yOff + 2, col);
            g.fill(bx + bw + 7 + Math.round(p * 24f), cy - yOff, bx + bw + 10 + Math.round(p * 24f), cy - yOff + 2, col);
        }
    }

    private static void drawPterodactylFlank(GuiGraphics g, int cx, int cy, boolean faceRight, int flap, float alpha) {
        int dir = faceRight ? 1 : -1;
        int dark = Theme.withAlpha(0xFF7C2D12, alpha);
        int body = Theme.withAlpha(0xFFEA580C, alpha);
        int wing = Theme.withAlpha(0xFFFB923C, alpha);
        int crest = Theme.withAlpha(0xFFFDE047, alpha);
        int eye = Theme.withAlpha(0xFFFFFFFF, alpha);

        // Wings
        g.fill(cx - 18, cy - 4 + flap, cx - 6, cy + 2 + flap / 2, dark);
        g.fill(cx - 16, cy - 3 + flap, cx - 5, cy + 2 + flap / 2, wing);
        g.fill(cx + 6, cy - 4 + flap, cx + 18, cy + 2 + flap / 2, dark);
        g.fill(cx + 5, cy - 3 + flap, cx + 16, cy + 2 + flap / 2, wing);
        // Body
        g.fill(cx - 6, cy - 2, cx + 6, cy + 6, body);
        // Beak pointing toward banner + head crest
        int hx = cx + dir * 6;
        g.fill(Math.min(hx, hx + dir * 10), cy - 3, Math.max(hx, hx + dir * 10), cy + 1, crest);
        g.fill(Math.min(cx, cx - dir * 7), cy - 6, Math.max(cx, cx - dir * 7), cy - 2, dark);
        g.fill(hx + dir * 2, cy - 2, hx + dir * 4, cy, eye);
    }

    /**
     * OGRE (T-Rex / Emerald Bio-Storm) theme payout:
     * Flanking roaring T-Rex heads in bio-toxic green, crackling emerald acid lightning, and seismic shockwaves.
     */
    private static void renderOgreJunglePayout(GuiGraphics g, int bx, int by, int bw, int bh, long age, float t, float alpha) {
        int slideIn = Math.round((1f - Math.min(1f, t / 0.14f)) * 26f);
        int jawPulse = (t > 0.08f && t < 0.72f) ? (int) Math.round(Math.abs(Math.sin(age * 0.018)) * 2.0) : 0;
        int cy = by + bh / 2;
        float glowPulse = (float) (0.5 + 0.5 * Math.sin(age * 0.013));

        // Emerald bio-glow along sides
        for (int p = 1; p <= 4; p++) {
            float ga = alpha * (0.28f - p * 0.055f) * (0.80f + 0.25f * glowPulse);
            int gCol = Theme.withAlpha(p <= 2 ? 0xFF4ADE80 : 0xFF15803D, ga);
            g.fill(bx - p * 2, by - p, bx, by + bh + p, gCol);
            g.fill(bx + bw, by - p, bx + bw + p * 2, by + bh + p, gCol);
        }

        // Acid/bio lightning snapping along both edges
        long step = age / 65L;
        for (int side = -1; side <= 1; side += 2) {
            int baseEdge = side < 0 ? (bx - 2) : (bx + bw + 2);
            int py = by + 2;
            int px = baseEdge;
            while (py < by + bh - 4) {
                int segH = 6 + (int) ((step * 19 + py * 5 + side) & 3);
                int jitter = ((int) Math.sin(step * 2.1 + py * 0.55 + side) > 0 ? 1 : -1) * (1 + (py % 3));
                int nx = baseEdge + side * Math.abs(jitter);
                g.fill(Math.min(px, nx), py, Math.max(px, nx) + 1, Math.min(by + bh - 2, py + segH),
                        Theme.withAlpha(0xFF86EFAC, alpha * 0.90f));
                g.fill(Math.min(px, nx), py, Math.max(px, nx) + 2, Math.min(by + bh - 2, py + segH / 2 + 1),
                        Theme.withAlpha(0xFFFFFFFF, alpha * 0.55f));
                px = nx;
                py += segH;
            }
        }

        // Bio-armored T-Rex heads (darker obsidian-green with glowing lime eyes)
        drawRoaringTRexHead(g, bx - 72 - slideIn, by + 2, 2, true, jawPulse,
                Theme.withAlpha(0x166534, alpha), Theme.withAlpha(0x4ADE80, alpha), Theme.withAlpha(0x052E16, alpha),
                Theme.withAlpha(0x3F0E16, alpha), Theme.withAlpha(0x86EFAC, alpha), Theme.withAlpha(0xFFFFFF, alpha),
                Theme.withAlpha(0x84CC16, alpha), Theme.withAlpha(0x052E16, alpha));
        drawRoaringTRexHead(g, bx + bw + 28 + slideIn, by + 2, 2, false, jawPulse,
                Theme.withAlpha(0x166534, alpha), Theme.withAlpha(0x4ADE80, alpha), Theme.withAlpha(0x052E16, alpha),
                Theme.withAlpha(0x3F0E16, alpha), Theme.withAlpha(0x86EFAC, alpha), Theme.withAlpha(0xFFFFFF, alpha),
                Theme.withAlpha(0x84CC16, alpha), Theme.withAlpha(0x052E16, alpha));

        // Emerald seismic shockwave arcs
        float pulse = (age % 620L) / 620f;
        for (int i = 0; i < 3; i++) {
            float k = (pulse + i * 0.33f) % 1f;
            float wa = alpha * (1f - k) * 0.92f;
            int off = 3 + Math.round(k * 24f);
            int halfH = 5 + Math.round(k * 15f);
            int col = Theme.withAlpha(i == 0 ? 0xFFBBF7D0 : (i == 1 ? 0xFF4ADE80 : 0xFF16A34A), wa);
            int lx = bx - 29 + off;
            g.fill(lx, cy - halfH + 3, lx + 2, cy + halfH - 3, col);
            g.fill(lx - 2, cy - halfH, lx, cy - halfH + 4, col);
            g.fill(lx - 2, cy + halfH - 4, lx, cy + halfH, col);
            int rx = bx + bw + 27 - off;
            g.fill(rx, cy - halfH + 3, rx + 2, cy + halfH - 3, col);
            g.fill(rx + 2, cy - halfH, rx + 4, cy - halfH + 4, col);
            g.fill(rx + 2, cy + halfH - 4, rx + 4, cy + halfH, col);
        }

        // Flying toxic bio-sparks
        for (int s = 0; s < 6; s++) {
            float p = ((age * 0.0023f + s * 0.21f) % 1f);
            int yOff = (int) Math.round(Math.sin(s * 2.3 + age * 0.011) * 11);
            int col = Theme.withAlpha(s % 2 == 0 ? 0xFFBBF7D0 : 0xFF4ADE80, alpha * (1f - p * 0.7f));
            g.fill(bx - 28 + Math.round(p * 26f), cy + yOff, bx - 26 + Math.round(p * 26f), cy + yOff + 2, col);
            g.fill(bx + bw + 26 - Math.round(p * 26f), cy - yOff, bx + bw + 28 - Math.round(p * 26f), cy - yOff + 2, col);
        }
    }

    /**
     * GRIM (Mosasaurus / Deep Ocean) theme payout:
     * Flanking aquatic Mosasaurus jaws lunging inward, cyan tidal splash waves, and rising bioluminescent bubbles.
     */
    private static void renderGrimMosasaurPayout(GuiGraphics g, int bx, int by, int bw, int bh, long age, float t, float alpha) {
        int slideIn = Math.round((1f - Math.min(1f, t / 0.14f)) * 26f);
        int jawPulse = (t > 0.08f && t < 0.72f) ? (int) Math.round(Math.abs(Math.sin(age * 0.016)) * 2.0) : 0;
        int cy = by + bh / 2;
        float glowPulse = (float) (0.5 + 0.5 * Math.sin(age * 0.011));

        // Aquatic cyan/teal aura flanking both edges
        for (int p = 1; p <= 4; p++) {
            float ga = alpha * (0.30f - p * 0.055f) * (0.80f + 0.25f * glowPulse);
            int gCol = Theme.withAlpha(p <= 2 ? 0xFF2DD4BF : 0xFF0284C7, ga);
            g.fill(bx - p * 2, by - p, bx, by + bh + p, gCol);
            g.fill(bx + bw, by - p, bx + bw + p * 2, by + bh + p, gCol);
        }

        // Animated tidal splash wave crests hugging left & right edges
        for (int yOff = 2; yOff < bh - 2; yOff += 5) {
            double nL = Math.sin(age * 0.018 + yOff * 0.38) * 0.6 + Math.cos(age * 0.012 - yOff * 0.24) * 0.4;
            double nR = Math.sin(age * 0.019 - yOff * 0.36) * 0.6 + Math.cos(age * 0.013 + yOff * 0.27) * 0.4;
            int wL = 3 + (int) Math.round((nL + 1.0) * 3.5);
            int wR = 3 + (int) Math.round((nR + 1.0) * 3.5);
            g.fill(bx - wL, by + yOff, bx, by + yOff + 3, Theme.withAlpha(0xFF0891B2, alpha * 0.85f));
            g.fill(bx - Math.max(1, wL / 2), by + yOff + 1, bx, by + yOff + 2, Theme.withAlpha(0xFFA5F3FC, alpha * 0.90f));
            g.fill(bx + bw, by + yOff, bx + bw + wR, by + yOff + 3, Theme.withAlpha(0xFF0891B2, alpha * 0.85f));
            g.fill(bx + bw, by + yOff + 1, bx + bw + Math.max(1, wR / 2), by + yOff + 2, Theme.withAlpha(0xFFA5F3FC, alpha * 0.90f));
        }

        // Giant deep-sea Mosasaurus heads (teal/navy with glowing icy-cyan eyes)
        drawRoaringTRexHead(g, bx - 72 - slideIn, by + 2, 2, true, jawPulse,
                Theme.withAlpha(0x0E7490, alpha), Theme.withAlpha(0x2DD4BF, alpha), Theme.withAlpha(0x083344, alpha),
                Theme.withAlpha(0x042F2E, alpha), Theme.withAlpha(0x67E8F9, alpha), Theme.withAlpha(0xE0F2FE, alpha),
                Theme.withAlpha(0x22D3EE, alpha), Theme.withAlpha(0x020617, alpha));
        drawRoaringTRexHead(g, bx + bw + 28 + slideIn, by + 2, 2, false, jawPulse,
                Theme.withAlpha(0x0E7490, alpha), Theme.withAlpha(0x2DD4BF, alpha), Theme.withAlpha(0x083344, alpha),
                Theme.withAlpha(0x042F2E, alpha), Theme.withAlpha(0x67E8F9, alpha), Theme.withAlpha(0xE0F2FE, alpha),
                Theme.withAlpha(0x22D3EE, alpha), Theme.withAlpha(0x020617, alpha));

        // Expanding sonar / ripple arcs
        float pulse = (age % 700L) / 700f;
        for (int i = 0; i < 3; i++) {
            float k = (pulse + i * 0.33f) % 1f;
            float wa = alpha * (1f - k) * 0.90f;
            int off = 3 + Math.round(k * 24f);
            int halfH = 5 + Math.round(k * 15f);
            int col = Theme.withAlpha(i == 0 ? 0xFFA5F3FC : (i == 1 ? 0xFF2DD4BF : 0xFF0284C7), wa);
            int lx = bx - 29 + off;
            g.fill(lx, cy - halfH + 3, lx + 2, cy + halfH - 3, col);
            g.fill(lx - 2, cy - halfH, lx, cy - halfH + 4, col);
            g.fill(lx - 2, cy + halfH - 4, lx, cy + halfH, col);
            int rx = bx + bw + 27 - off;
            g.fill(rx, cy - halfH + 3, rx + 2, cy + halfH - 3, col);
            g.fill(rx + 2, cy - halfH, rx + 4, cy - halfH + 4, col);
            g.fill(rx + 2, cy + halfH - 4, rx + 4, cy + halfH, col);
        }

        // Rising bioluminescent bubbles flanking the box
        for (int s = 0; s < 8; s++) {
            float p = ((age * 0.0014f + s * 0.17f) % 1f);
            int sway = (int) Math.round(Math.sin(age * 0.008 + s * 1.9) * 4);
            int yPos = by + bh + 4 - Math.round(p * (bh + 18));
            int sz = (s % 3 == 0) ? 3 : 2;
            int col = Theme.withAlpha(s % 2 == 0 ? 0xFFA5F3FC : 0xFF2DD4BF, alpha * (1f - p * 0.55f));
            g.fill(bx - 12 + sway - (s % 2) * 8, yPos, bx - 12 + sway - (s % 2) * 8 + sz, yPos + sz, col);
            g.fill(bx + bw + 10 - sway + (s % 2) * 8, yPos, bx + bw + 10 - sway + (s % 2) * 8 + sz, yPos + sz, col);
        }
    }

    private static void drawRoaringTRexHead(GuiGraphics g, int ox, int oy, int s, boolean faceRight, int jawOpen,
                                            int green, int bright, int dark, int mouthIn, int tongue, int teeth, int eye, int pupil) {
        // Thick neck
        trexPx(g, ox, oy, s, 0, 6, 7, 14, dark, faceRight);
        trexPx(g, ox, oy, s, 1, 5, 6, 13, green, faceRight);
        trexPx(g, ox, oy, s, 3, 8, 4, 9, bright, faceRight);
        // Upper skull / snout
        trexPx(g, ox, oy, s, 5, 1, 13, 6, green, faceRight);
        trexPx(g, ox, oy, s, 6, 0, 10, 2, dark, faceRight);
        trexPx(g, ox, oy, s, 14, 2, 6, 4, green, faceRight);
        trexPx(g, ox, oy, s, 18, 3, 2, 2, dark, faceRight);
        // Glowing amber eye
        trexPx(g, ox, oy, s, 10, 2, 3, 2, eye, faceRight);
        trexPx(g, ox, oy, s, 11, 2, 1, 2, pupil, faceRight);
        // Upper teeth
        for (int tx : new int[]{10, 12, 14, 16, 18}) {
            trexPx(g, ox, oy, s, tx, 6, 1, 2, teeth, faceRight);
        }
        // Wide-open roaring mouth & tongue
        trexPx(g, ox, oy, s, 6, 7, 11, 5 + jawOpen, mouthIn, faceRight);
        trexPx(g, ox, oy, s, 8, 10 + jawOpen, 6, 2, tongue, faceRight);
        // Lower jaw
        trexPx(g, ox, oy, s, 6, 12 + jawOpen, 13, 3, green, faceRight);
        trexPx(g, ox, oy, s, 7, 14 + jawOpen, 11, 2, dark, faceRight);
        // Lower teeth
        for (int tx : new int[]{10, 13, 16}) {
            trexPx(g, ox, oy, s, tx, 10 + jawOpen, 1, 2, teeth, faceRight);
        }
    }

    private static void trexPx(GuiGraphics g, int ox, int oy, int s, int gx, int gy, int gw, int gh, int col, boolean faceRight) {
        int rx = faceRight ? gx : (22 - gx - gw);
        g.fill(ox + rx * s, oy + gy * s, ox + (rx + gw) * s, oy + (gy + gh) * s, col);
    }
}
