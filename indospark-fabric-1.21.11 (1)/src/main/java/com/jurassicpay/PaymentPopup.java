package com.jurassicpay;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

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
    private static final Identifier TEX_SIDES_COMET = Identifier.fromNamespaceAndPath("jurassicpay", "textures/gui/finale_sides_comet.png");
    private static final Identifier TEX_SIDES_STAR = Identifier.fromNamespaceAndPath("jurassicpay", "textures/gui/finale_sides_star.png");
    private static final Identifier TEX_SIDES_OGRE = Identifier.fromNamespaceAndPath("jurassicpay", "textures/gui/finale_sides_ogre.png");
    private static final Identifier TEX_SIDES_GRIM = Identifier.fromNamespaceAndPath("jurassicpay", "textures/gui/finale_sides_grim.png");
    private static final Identifier TEX_BLACKHOLE = Identifier.fromNamespaceAndPath("jurassicpay", "textures/gui/finale_blackhole.png");
    private static final Identifier TEX_WHIRLPOOL_WATER = Identifier.fromNamespaceAndPath("jurassicpay", "textures/gui/finale_whirlpool_water.png");
    private static final Identifier TEX_WHIRLPOOL_GREEN = Identifier.fromNamespaceAndPath("jurassicpay", "textures/gui/finale_whirlpool_green.png");
    private static final Identifier TEX_COMET_IMPACT = Identifier.fromNamespaceAndPath("jurassicpay", "textures/gui/finale_comet_impact.png");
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
        // Big payouts skip heavy cutscenes and play ONLY the finale effect + big "<user> paid you <amount>" readout
        boolean meteor = bypassThreshold ? forceBig : (amount.compareTo(bigMin) >= 0);
        if (!bypassThreshold && !meteor && amount.compareTo(minApex) < 0) return;
        Theme.SquadTheme th = Theme.active();
        String headline;
        String subline;
        if (meteor) {
            headline = switch (th) {
                case ECHO -> "COSMIC SHOOTOUT!";
                case DELTA -> "BREEZY ENVIRONMENT!";
                case CHARLIE -> "FLOODED ABYSS!";
                default -> "ABSOLUTE DESTRUCTION!";
            };
            subline = switch (th) {
                case ECHO -> player + " launched the dinos into space!";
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
        int count = 16;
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
        // Heavy full-screen cutscenes removed for FPS; only the finale effect + big payout readout remain below.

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
        int headCol = sideBar;
        int subCol = th.accentSoft;

        if (!activeAlert.meteorShower()) {
        // Soft drop shadow so the payout banner pops cleanly off bright sky/terrain
        g.fill(x - 2, y - 1, x + w + 2, y + h + 3, Theme.withAlpha(0x000000, alpha * 0.42f));
        g.fill(x - 1, y, x + w + 1, y + h + 2, Theme.withAlpha(0x000000, alpha * 0.30f));

        // Layered themed gradient background inside the payout banner (lightweight: 4 bands + sheen)
        int bgTop, bgBot, glowCol;
        if (activeAlert.meteorShower()) {
            bgTop = switch (evtTheme) {
                case ECHO -> 0xFF211133;
                case DELTA -> 0xFF0A2417;
                case CHARLIE -> 0xFF05202D;
                default -> 0xFF261014;
            };
            bgBot = switch (evtTheme) {
                case ECHO -> 0xFF0C0616;
                case DELTA -> 0xFF04100A;
                case CHARLIE -> 0xFF020C14;
                default -> 0xFF100608;
            };
            glowCol = switch (evtTheme) {
                case ECHO -> 0xFFF59E0B;
                case DELTA -> 0xFF4ADE80;
                case CHARLIE -> 0xFF2DD4BF;
                default -> 0xFFFB923C;
            };
        } else {
            bgTop = th.panel;
            bgBot = th.stripBg;
            glowCol = th.accent;
        }
        int bgBands = 4;
        for (int bi = 0; bi < bgBands; bi++) {
            float bk = bi / (float) (bgBands - 1);
            int by0 = y + (bi * h) / bgBands;
            int by1 = y + ((bi + 1) * h) / bgBands;
            g.fill(x, by0, x + w, by1, Theme.withAlpha(Theme.mix(bgTop, bgBot, bk), alpha * 0.96f));
        }
        // Subtle radial/center accent wash & top highlight sheen for depth
        g.fill(x + 2, y + 3, x + w - 2, y + h / 2, Theme.withAlpha(glowCol, alpha * 0.08f));
        g.fill(x + 2, y + 3, x + w - 2, y + 4, Theme.withAlpha(0xFFFFFF, alpha * 0.14f));
        // Subtle inner inset border framing the card content
        g.fill(x + 3, y + 4, x + w - 3, y + 5, Theme.withAlpha(sideBar, alpha * 0.24f));
        g.fill(x + 3, y + h - 5, x + w - 3, y + h - 4, Theme.withAlpha(sideBar, alpha * 0.18f));
        // Slow subtle highlight glint sweeping horizontally across the card
        int glintX = x + 6 + Math.round(((age * 0.08f) % Math.max(1, w + 48)) - 24);
        int gx0 = Math.max(x + 2, glintX);
        int gx1 = Math.min(x + w - 2, glintX + 18);
        if (gx1 > gx0) {
            g.fill(gx0, y + 3, gx1, y + h - 3, Theme.withAlpha(0xFFFFFF, alpha * 0.06f));
        }

        // Crisp outer themed frame bars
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
        }

        // Clean theme-distinct finale effect:
        // - Main 256x256 GPU shader animation centered slightly below middle
        // - Lightweight theme-matched side effects flanking left & right
        // - Crisp payout text box positioned ABOVE the animation with an animated rainbow glow
        if (activeAlert.meteorShower()) {
            float finT = Math.min(1f, t);
            float finAlpha = Math.max(0f, Math.min(1f, alpha * (finT < 0.08f ? (finT / 0.08f) : (finT > 0.90f ? (1f - finT) / 0.10f : 1f))));
            renderCustomThemeFinale(g, sw, sh, evtTheme, finT, age, finAlpha);

            int fcx = sw / 2;
            int boxW = 216;
            int boxH = 54;
            int bx = fcx - boxW / 2;
            int by = Math.max(10, (sh / 2) - 134);
            float pop = finT < 0.14f ? (0.90f + 0.10f * (finT / 0.14f)) : 1.0f;

            // Sleek theme-matched glowing rim (replaces rainbow)
            float pulse = 0.78f + 0.22f * (float) Math.sin(age * 0.006);
            int cTop = switch (evtTheme) {
                case ECHO -> 0xFFFB923C;
                case DELTA -> 0xFF4ADE80;
                case CHARLIE -> 0xFF2DD4BF;
                default -> 0xFF38BDF8;
            };
            int cBot = switch (evtTheme) {
                case ECHO -> 0xFF9333EA;
                case DELTA -> 0xFF15803D;
                case CHARLIE -> 0xFF0284C7;
                default -> 0xFFEA580C;
            };
            int cLeft = Theme.mix(cTop, cBot, 0.5f + 0.4f * (float) Math.sin(age * 0.004));
            int cRight = Theme.mix(cBot, cTop, 0.5f + 0.4f * (float) Math.sin(age * 0.004));
            finAlpha *= (0.94f + 0.06f * pulse);

            g.pose().pushMatrix();
            g.pose().translate(fcx, by + boxH / 2f);
            g.pose().scale(pop, pop);
            g.pose().translate(-boxW / 2f, -boxH / 2f);

            // Soft ambient outer bloom + grounded drop shadow
            g.fill(-6, -5, boxW + 6, boxH + 7, Theme.withAlpha(cTop, finAlpha * 0.10f));
            g.fill(-2, -1, boxW + 2, boxH + 4, Theme.withAlpha(0xFF000000, finAlpha * 0.48f));

            // Layered vertical gradient glass body (tinted dark top -> deep obsidian bottom)
            int cardTop = Theme.mix(0xFF0B1018, cTop, 0.14f);
            int cardBot = 0xFF06090F;
            for (int bi = 0; bi < 4; bi++) {
                int y0 = (bi * boxH) / 4;
                int y1 = ((bi + 1) * boxH) / 4;
                g.fill(0, y0, boxW, y1, Theme.withAlpha(Theme.mix(cardTop, cardBot, bi / 3f), finAlpha * 0.94f));
            }
            // Subtle top glass sheen highlight
            g.fill(2, 2, boxW - 2, 3, Theme.withAlpha(0xFFFFFFFF, finAlpha * 0.16f));

            // Refined thin outer border + gradient top/bottom accent bars
            g.fill(0, 0, boxW, 1, Theme.withAlpha(cTop, finAlpha * 0.72f));
            g.fill(0, boxH - 1, boxW, boxH, Theme.withAlpha(cBot, finAlpha * 0.72f));
            g.fill(0, 0, 1, boxH, Theme.withAlpha(cLeft, finAlpha * 0.42f));
            g.fill(boxW - 1, 0, boxW, boxH, Theme.withAlpha(cRight, finAlpha * 0.42f));

            // Crisp glowing corner L-brackets
            int brk = 8;
            g.fill(-1, -1, brk, 1, Theme.withAlpha(cTop, finAlpha));
            g.fill(-1, -1, 1, brk, Theme.withAlpha(cTop, finAlpha));
            g.fill(boxW - brk, -1, boxW + 1, 1, Theme.withAlpha(cTop, finAlpha));
            g.fill(boxW - 1, -1, boxW + 1, brk, Theme.withAlpha(cTop, finAlpha));
            g.fill(-1, boxH - 1, brk, boxH + 1, Theme.withAlpha(cBot, finAlpha));
            g.fill(-1, boxH - brk, 1, boxH + 1, Theme.withAlpha(cBot, finAlpha));
            g.fill(boxW - brk, boxH - 1, boxW + 1, boxH + 1, Theme.withAlpha(cBot, finAlpha));
            g.fill(boxW - 1, boxH - brk, boxW + 1, boxH + 1, Theme.withAlpha(cBot, finAlpha));

            int tagCol = switch (evtTheme) {
                case ECHO -> 0xFFFDBA74;
                case DELTA -> 0xFF86EFAC;
                case CHARLIE -> 0xFF67E8F9;
                default -> 0xFF7DD3FC;
            };
            String themeTag = switch (evtTheme) {
                case ECHO -> "STAR • BLACK HOLE";
                case DELTA -> "OGRE • WHIRLPOOL";
                case CHARLIE -> "GRIM • ABYSS";
                default -> "COMET • IMPACT";
            };
            int amtCol = switch (evtTheme) {
                case ECHO -> 0xFFFFF8DC;
                case DELTA -> 0xFFECFDF5;
                case CHARLIE -> 0xFFECFEFF;
                default -> 0xFFF0F9FF;
            };

            // Theme tag line
            g.pose().pushMatrix();
            g.pose().translate(boxW / 2f, 6);
            g.pose().scale(0.75f, 0.75f);
            g.drawCenteredString(mc.font, ParkFont.smallCaps(themeTag), 0, 0, Theme.withAlpha(tagCol, finAlpha * 0.92f));
            g.pose().popMatrix();

            // "<username> paid you"
            String whoPaid = activeAlert.player() + " paid you";
            g.drawCenteredString(mc.font, whoPaid, boxW / 2, 16, Theme.withAlpha(0xFFE2E8F0, finAlpha));

            // Subtle centered hairline divider above amount
            g.fill(boxW / 2 - 44, 27, boxW / 2 + 44, 28, Theme.withAlpha(cTop, finAlpha * 0.36f));

            // BIG amount inside box
            g.pose().pushMatrix();
            g.pose().translate(boxW / 2f, 31);
            g.pose().scale(1.85f, 1.85f);
            g.drawCenteredString(mc.font, ParkFont.bold(activeAlert.amountText()), 1, 1, Theme.withAlpha(0xFF000000, finAlpha * 0.80f));
            g.drawCenteredString(mc.font, ParkFont.bold(activeAlert.amountText()), 0, 0, Theme.withAlpha(amtCol, finAlpha));
            g.pose().popMatrix();

            g.pose().popMatrix();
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
    /**
     * STAR (ECHO) Unreal Payout Cinematic: COSMIC PAYOUT!
     * Deep-space galaxy with drifting purple/amber nebulae, twinkling cross-glint starfield,
     * shooting stars, giant tilted Saturn + distant blue planet, soaring space Pterodactyls,
     * tumbling asteroids, and zero-gravity T-Rex & Raptor wearing glossy astronaut helmet bubbles!
     */
    private static void renderExhibitMalfunction(GuiGraphics g, int sw, int sh, long age, float t, float alpha) {
        // 1. Deep-space cosmos gradient (midnight obsidian -> royal violet -> warm cosmic dusk)
        int bands = 42;
        for (int i = 0; i < bands; i++) {
            float k = i / (float) (bands - 1);
            int r = Math.round(3 + 34 * k * k);
            int gr = Math.round(2 + 10 * k);
            int b = Math.round(14 + 42 * (float) Math.sin(k * Math.PI * 0.85));
            int col = 0xFF000000 | (r << 16) | (gr << 8) | b;
            g.fill(0, (i * sh) / bands, sw, ((i + 1) * sh) / bands + 1, Theme.withAlpha(col, alpha * 0.94f));
        }

        // 2. Sweeping diagonal Milky Way galactic band (bottom-left -> upper-right)
        for (int i = 0; i < 24; i++) {
            float u = i / 23f;
            int gx = Math.round(u * sw);
            int gy = Math.round(sh * (0.82f - u * 0.62f));
            int spread = 24 + Math.round((float) Math.sin(u * Math.PI) * 32f);
            for (int dy = -spread; dy <= spread; dy += 4) {
                float nf = 1f - Math.abs(dy) / (float) spread;
                int gcol = (i % 3 == 0) ? 0xFF7E22CE : (i % 3 == 1 ? 0xFF0E7490 : 0xFFEA580C);
                g.fill(gx - 22, gy + dy, gx + 22, gy + dy + 4, Theme.withAlpha(gcol, alpha * nf * nf * 0.085f));
            }
        }

        // 3. Layered drifting nebula clouds
        int neb1x = Math.round(sw * 0.24f + (float) Math.sin(age * 0.0005) * 10f);
        int neb1y = Math.round(sh * 0.34f);
        for (int dy = -48; dy <= 48; dy += 4) {
            float ny = dy / 48f;
            int hw = Math.round((float) Math.sqrt(Math.max(0f, 1f - ny * ny)) * 124f);
            g.fill(neb1x - hw, neb1y + dy, neb1x + hw, neb1y + dy + 4,
                    Theme.withAlpha(0xFF6B21A8, alpha * (1f - Math.abs(ny)) * 0.16f));
        }
        int neb2x = Math.round(sw * 0.78f - (float) Math.sin(age * 0.0004) * 10f);
        int neb2y = Math.round(sh * 0.64f);
        for (int dy = -44; dy <= 44; dy += 4) {
            float ny = dy / 44f;
            int hw = Math.round((float) Math.sqrt(Math.max(0f, 1f - ny * ny)) * 116f);
            g.fill(neb2x - hw, neb2y + dy, neb2x + hw, neb2y + dy + 4,
                    Theme.withAlpha(0xFF0E7490, alpha * (1f - Math.abs(ny)) * 0.14f));
        }

        // 4. Naturally scattered twinkling starfield (50 hashed stars + golden/cyan cross-glints)
        for (int i = 0; i < 50; i++) {
            int h1 = (i + 1) * 73856093 ^ (i + 7) * 19349663;
            int h2 = (i + 3) * 83492791 ^ (i + 11) * 297121507;
            int sx = Math.abs(h1) % Math.max(1, sw);
            int sy = Math.abs(h2) % Math.max(1, sh);
            float tw = 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(age * 0.0045 + i * 1.9));
            int col = (i % 5 == 0) ? 0xFFFEF08A : ((i % 7 == 0) ? 0xFF67E8F9 : 0xFFFFFFFF);
            g.fill(sx, sy, sx + 1, sy + 1, Theme.withAlpha(col, alpha * tw * 0.94f));
            if (i % 6 == 0 && tw > 0.52f) {
                g.fill(sx - 2, sy, sx + 3, sy + 1, Theme.withAlpha(col, alpha * tw * 0.45f));
                g.fill(sx, sy - 2, sx + 1, sy + 3, Theme.withAlpha(col, alpha * tw * 0.45f));
            }
        }

        // 5. Fast diagonal warp shooting stars across the galaxy
        for (int i = 0; i < 6; i++) {
            float spd = 0.15f + (i % 3) * 0.04f;
            float mx = ((i * 190f + age * spd) % (sw + 180)) - 90f;
            float my = ((i * 61f + age * spd * 0.40f) % (sh * 0.85f));
            for (int s = 0; s < 16; s++) {
                float k = 1f - s / 16f;
                int tx = Math.round(mx - s * 4.8f);
                int ty = Math.round(my - s * 1.9f);
                int c = s < 3 ? 0xFFFFFFFF : (s < 8 ? 0xFFFEF08A : 0xFF67E8F9);
                int sz = s < 2 ? 2 : 1;
                g.fill(tx, ty, tx + sz, ty + sz, Theme.withAlpha(c, alpha * k * 0.85f));
            }
        }

        // 6. Distant ice-blue ringed moon/planet on upper-left with atmospheric glow
        int mpX = Math.round(sw * 0.14f);
        int mpY = Math.round(sh * 0.29f);
        int mpR = 15;
        for (int dy = -mpR - 5; dy <= mpR + 5; dy += 2) {
            float ny = dy / (float) (mpR + 5);
            int hw = Math.round((float) Math.sqrt(Math.max(0f, 1f - ny * ny)) * (mpR + 6));
            g.fill(mpX - hw, mpY + dy, mpX + hw, mpY + dy + 2, Theme.withAlpha(0xFF38BDF8, alpha * (1f - Math.abs(ny)) * 0.16f));
        }
        for (int dy = -mpR; dy <= mpR; dy++) {
            int hw = (int) Math.round(Math.sqrt(Math.max(0, mpR * mpR - dy * dy)));
            int pcol = dy < -4 ? 0xFF67E8F9 : (dy < 4 ? 0xFF0284C7 : 0xFF0C4A6E);
            g.fill(mpX - hw, mpY + dy, mpX + hw + 1, mpY + dy + 1, Theme.withAlpha(pcol, alpha * 0.94f));
        }
        g.fill(mpX - 7, mpY - 8, mpX - 2, mpY - 4, Theme.withAlpha(0xFFE0F2FE, alpha * 0.45f));

        // 7. Hero giant tilted Saturn + blazing anamorphic lens flare behind horizon!
        int satX = Math.round(sw * 0.83f);
        int satY = Math.round(sh * 0.44f);
        int satR = Math.max(22, Math.min(32, Math.round(sh * 0.12f)));

        // Atmospheric solar halo behind Saturn
        for (int dy = -satR - 20; dy <= satR + 20; dy += 2) {
            float ny = dy / (float) (satR + 20);
            int hw = Math.round((float) Math.sqrt(Math.max(0f, 1f - ny * ny)) * (satR + 28));
            g.fill(satX - hw, satY + dy, satX + hw, satY + dy + 2, Theme.withAlpha(0xFFFB923C, alpha * (1f - Math.abs(ny)) * 0.13f));
        }

        // Anamorphic horizontal Interstellar lens flare streaking across the screen!
        int flX = satX - satR + 6;
        int flY = satY - satR + 10;
        g.fill(0, flY - 1, sw, flY + 2, Theme.withAlpha(0xFF38BDF8, alpha * 0.16f));
        g.fill(Math.max(0, flX - 150), flY, Math.min(sw, flX + 150), flY + 1, Theme.withAlpha(0xFFFEF08A, alpha * 0.52f));
        g.fill(Math.max(0, flX - 60), flY - 2, Math.min(sw, flX + 60), flY + 3, Theme.withAlpha(0xFFFFFFFF, alpha * 0.28f));
        g.fill(flX - 5, flY - 5, flX + 6, flY + 6, Theme.withAlpha(0xFFFFFFFF, alpha * 0.38f));
        g.fill(flX - 2, flY - 2, flX + 3, flY + 3, Theme.withAlpha(0xFFFFFFFF, alpha * 0.92f));

        // Back ring
        for (int k = 0; k <= 36; k++) {
            double a = Math.PI + (Math.PI * k / 36.0);
            double lx = Math.cos(a) * (satR * 2.20);
            double ly = Math.sin(a) * (satR * 0.50);
            int rx = satX + (int) Math.round(lx * 0.91 - ly * 0.41);
            int ry = satY + (int) Math.round(lx * 0.41 + ly * 0.91);
            g.fill(rx - 1, ry, rx + 2, ry + 2, Theme.withAlpha(0xFFD97706, alpha * 0.72f));
            g.fill(rx, ry - 1, rx + 1, ry + 1, Theme.withAlpha(0xFFFEF08A, alpha * 0.62f));
        }
        // Shaded banded Saturn sphere with crescent night-side shadow
        for (int dy = -satR; dy <= satR; dy++) {
            int hw = (int) Math.round(Math.sqrt(Math.max(0, satR * satR - dy * dy)));
            int pcol;
            if (dy < -satR / 2) pcol = 0xFFFDBA74;
            else if (dy < -satR / 6) pcol = 0xFFFB923C;
            else if (dy < satR / 6) pcol = 0xFFFED7AA;
            else if (dy < satR / 2) pcol = 0xFFEA580C;
            else pcol = 0xFF9A3412;
            g.fill(satX - hw, satY + dy, satX + hw + 1, satY + dy + 1, Theme.withAlpha(pcol, alpha * 0.98f));
            // Subtle crescent shadow on bottom-right side
            int shStart = satX + Math.round(hw * 0.15f + dy * 0.25f);
            if (shStart < satX + hw) {
                g.fill(Math.max(satX - hw, shStart), satY + dy, satX + hw + 1, satY + dy + 1, Theme.withAlpha(0xFF0A0414, alpha * 0.42f));
            }
        }
        // Front ring
        for (int k = 0; k <= 36; k++) {
            double a = (Math.PI * k / 36.0);
            double lx = Math.cos(a) * (satR * 2.20);
            double ly = Math.sin(a) * (satR * 0.50);
            int rx = satX + (int) Math.round(lx * 0.91 - ly * 0.41);
            int ry = satY + (int) Math.round(lx * 0.41 + ly * 0.91);
            g.fill(rx - 1, ry, rx + 2, ry + 2, Theme.withAlpha(0xFFFEF08A, alpha * 0.94f));
            g.fill(rx, ry + 1, rx + 1, ry + 2, Theme.withAlpha(0xFFFB923C, alpha * 0.65f));
        }
        // Expanding golden supernova shockwave ring pulsing out from Saturn!
        float ringP = (t * 1.4f) % 1.0f;
        int sr = satR + Math.round(ringP * 68f);
        float sAlpha = (1f - ringP) * 0.42f * alpha;
        for (int i = 0; i < 28; i++) {
            double ang = (Math.PI * 2.0 * i) / 28.0;
            int px = satX + (int) Math.round(Math.cos(ang) * sr);
            int py = satY + (int) Math.round(Math.sin(ang) * (sr * 0.58));
            if (px >= 1 && px < sw - 1 && py >= 1 && py < sh - 1) {
                g.fill(px, py, px + 1, py + 1, Theme.withAlpha(i % 2 == 0 ? 0xFFFEF08A : 0xFF67E8F9, sAlpha));
            }
        }

        // Orbiting moon beside Saturn
        double moonAng = age * 0.0022;
        int mnx = satX + (int) Math.round(Math.cos(moonAng) * (satR + 24));
        int mny = satY + (int) Math.round(Math.sin(moonAng) * (satR * 0.72));
        g.fill(mnx - 3, mny - 3, mnx + 3, mny + 3, Theme.withAlpha(0xFFCBD5E1, alpha * 0.92f));
        g.fill(mnx - 2, mny - 2, mnx, mny, Theme.withAlpha(0xFFFFFFFF, alpha * 0.85f));

        // 8. Tumbling mid-ground pixel asteroids
        int[][] ast = { { 18, 78, 5 }, { 42, 84, 3 }, { 64, 79, 4 }, { 88, 82, 5 } };
        for (int i = 0; i < ast.length; i++) {
            int ax = Math.round(((sw * (ast[i][0] / 100f)) + age * (0.015f + (i % 2) * 0.01f)) % (sw + 40)) - 20;
            int ay = Math.round(sh * (ast[i][1] / 100f) + (float) Math.sin(age * 0.002 + i * 2) * 4f);
            int r = ast[i][2];
            g.fill(ax - r, ay - r + 1, ax + r, ay + r - 1, Theme.withAlpha(0xFF334155, alpha * 0.92f));
            g.fill(ax - r + 1, ay - r, ax + r - 1, ay + r, Theme.withAlpha(0xFF475569, alpha * 0.92f));
            g.fill(ax - r + 1, ay - r + 1, ax, ay, Theme.withAlpha(0xFF94A3B8, alpha * 0.65f));
        }

        // 9. Peak payout golden-violet supernova flash (t = 0.28..0.44)
        if (t >= 0.28f && t <= 0.44f) {
            float f = 1f - Math.abs(t - 0.34f) / 0.10f;
            if (f > 0f) g.fill(0, 0, sw, sh, Theme.withAlpha(0xFFFEF08A, f * 0.18f * alpha));
        }

        // 10. Soaring space Pterodactyls with glowing wing membranes & stardust trails
        for (int i = 0; i < 4; i++) {
            float spd = 0.055f + (i % 2) * 0.025f;
            int px = Math.round(((i * 170f + age * spd) % (sw + 80)) - 40);
            int py = (int) Math.round(sh * (0.38f + (i % 3) * 0.12f) + Math.sin(age * 0.007 + i * 1.6) * 7);
            int flap = Math.sin(age * 0.018 + i * 1.3) > 0 ? -5 : 4;
            for (int tr = 1; tr <= 6; tr++) {
                g.fill(px - tr * 5, py + (tr % 2), px - tr * 5 + 2, py + (tr % 2) + 1,
                        Theme.withAlpha(i % 2 == 0 ? 0xFF67E8F9 : 0xFFFEF08A, alpha * (1f - tr / 7f) * 0.65f));
            }
            drawDetailedPterodactyl(g, px, py, true, flap, alpha, i % 2 == 0);
        }

        // 11. Fierce helmeted T-Rex & Velociraptor soaring through space!
        int trexX = Math.round(sw * 0.25f + (float) Math.sin(age * 0.0012) * 12f + t * 18f);
        int trexY = Math.round(sh * 0.67f + (float) Math.cos(age * 0.0018) * 9f);
        drawSpaceAstronautDino(g, trexX, trexY, true, alpha, age);

        int rapX = Math.round(sw * 0.66f - (float) Math.cos(age * 0.0015) * 10f - t * 15f);
        int rapY = Math.round(sh * 0.72f + (float) Math.sin(age * 0.0021) * 8f);
        drawSpaceAstronautDino(g, rapX, rapY, false, alpha, age);

        // 12. Dark foreground asteroid ridge corners for depth framing
        g.fill(0, sh - 34, 48, sh, Theme.withAlpha(0xFF04020B, alpha * 0.92f));
        g.fill(10, sh - 40, 32, sh - 34, Theme.withAlpha(0xFF0B0818, alpha * 0.92f));
        g.fill(sw - 54, sh - 32, sw, sh, Theme.withAlpha(0xFF04020B, alpha * 0.92f));
        g.fill(sw - 38, sh - 38, sw - 12, sh - 32, Theme.withAlpha(0xFF0B0818, alpha * 0.92f));

        // 13. Subtle outer dark vignette framing
        g.fill(0, 0, 16, sh, Theme.withAlpha(0xFF020108, alpha * 0.40f));
        g.fill(sw - 16, 0, sw, sh, Theme.withAlpha(0xFF020108, alpha * 0.40f));

        // 14. Cinematic widescreen letterbox bars (gold/cyan cosmic trim)
        int barH = Math.round(22 * Math.min(1f, t / 0.14f) * Math.min(1f, (1f - t) / 0.16f));
        if (barH > 0) {
            g.fill(0, 0, sw, barH, 0xF8030109);
            g.fill(0, sh - barH, sw, sh, 0xF8030109);
            g.fill(0, barH, sw, barH + 1, Theme.withAlpha(0xFFFEF08A, alpha * 0.90f));
            g.fill(0, barH + 1, sw, barH + 2, Theme.withAlpha(0xFFEA580C, alpha * 0.35f));
            g.fill(0, sh - barH - 1, sw, sh - barH, Theme.withAlpha(0xFF67E8F9, alpha * 0.85f));
            g.fill(0, sh - barH - 2, sw, sh - barH - 1, Theme.withAlpha(0xFF0284C7, alpha * 0.35f));
        }
    }

    /** Fierce obsidian cosmic-rim-lit apex dinosaur wearing a sleek translucent astronaut glass helmet! */
    private static void drawSpaceAstronautDino(GuiGraphics g, int cx, int cy, boolean isTRex, float alpha, long age) {
        // Subtle supernova rim aura behind ferocious predator silhouette
        int auraCol = isTRex ? 0xFFEA580C : 0xFF38BDF8;
        int rx = isTRex ? 34 : 26;
        int ry = isTRex ? 18 : 14;
        for (int dy = -ry; dy <= ry; dy += 2) {
            float ny = dy / (float) ry;
            int hw = Math.round((float) Math.sqrt(Math.max(0f, 1f - ny * ny)) * rx);
            g.fill(cx - hw, cy + dy, cx + hw, cy + dy + 2, Theme.withAlpha(auraCol, alpha * (1f - Math.abs(ny)) * 0.14f));
        }
        drawPixelSprite(g, isTRex ? SPACE_TREX : SPACE_RAPTOR, cx, cy, 2, alpha, false);

        // Sleek curved translucent glass astronaut helmet dome cleanly framing the head (teeth & eye glow right through!)
        int hx = cx + (isTRex ? 26 : 19);
        int hy = cy - (isTRex ? 14 : 9);
        int hrX = isTRex ? 20 : 16;
        int hrY = isTRex ? 15 : 12;
        int rimCol = isTRex ? 0xFF67E8F9 : 0xFF7DD3FC;
        // Soft tinted glass dome interior
        for (int dy = -hrY + 1; dy < hrY; dy++) {
            float ny = dy / (float) hrY;
            int hw = Math.round((float) Math.sqrt(Math.max(0f, 1f - ny * ny)) * hrX);
            g.fill(hx - hw, hy + dy, hx + hw, hy + dy + 1, Theme.withAlpha(rimCol, alpha * 0.13f));
        }
        // Crisp 24-point curved helmet rim + metallic neck collar seal
        for (int i = 0; i < 36; i++) {
            double ang = (Math.PI * 2.0 * i) / 36.0;
            int px = hx + (int) Math.round(Math.cos(ang) * hrX);
            int py = hy + (int) Math.round(Math.sin(ang) * hrY);
            g.fill(px, py, px + 2, py + 2, Theme.withAlpha(rimCol, alpha * 0.88f));
        }
        // Curved white specular glass reflection arc (top-left of dome)
        for (int i = 0; i < 9; i++) {
            double ang = Math.PI * (1.12 + i * 0.055);
            int gx = hx + (int) Math.round(Math.cos(ang) * (hrX - 4));
            int gy = hy + (int) Math.round(Math.sin(ang) * (hrY - 3));
            g.fill(gx, gy, gx + 2, gy + 1, Theme.withAlpha(0xFFFFFFFF, alpha * (i < 5 ? 0.90f : 0.55f)));
        }
        // Sleek dark metallic collar band at base of helmet
        g.fill(hx - hrX + 5, hy + hrY - 2, hx + hrX - 8, hy + hrY + 1, Theme.withAlpha(0xFF475569, alpha * 0.92f));
        g.fill(hx - hrX + 5, hy + hrY - 2, hx + hrX - 8, hy + hrY - 1, Theme.withAlpha(0xFFCBD5E1, alpha * 0.85f));
    }

    private static final String[] SPACE_TREX = {
        "                              AAAAAAAAAAAA ",
        "                            AADDDDDDDDDDDDA",
        "                           ADBBBBBBBBBBBBBD",
        "                          ADBBBBBYYBBBBBBBD",
        "                          ADBBTTTTTTTTTWWWD",
        "                         ADBBBTTW W W W   D",
        "                         ADBBBTTT          ",
        "                         ADBBBBTTW W W WWD ",
        "                         ADBBBBBTTTTTTTTDD ",
        "                        ADBBBBBBBBDDDDDD   ",
        "                      AADBBBBBBBBBB        ",
        "                   AAADBBBBBBBBBBBBAA      ",
        "      A          AADBBBBBBBBBBBBBBBAA      ",
        "    AAAA       AADBBBBBBBBBBBBBBBB         ",
        "  AAABBBAA   AADBBBBBBBBBBBBBBBBB          ",
        " AABBBBBBBAAADBBBBBBBBBBBBBBBBBB           ",
        "ABBBBBBBBBBBBBBBBBBBBBBBBBBBBBB            ",
        " BBBBBBBBBBBBBBBBBBBBBBBBBBBBB             ",
        "   BBBBBBBBBBBBBBBBBBBBBBBBBB              ",
        "     BBBBBBBBBBBBBBBBBBBBBB                ",
        "        BBBBBBBBBBBBBBBBB                  ",
        "          BBBBB     BBBB                   ",
        "          BBBB       BBBB                  ",
        "          BBB         BBB                  ",
        "         BBBB         BBBB                 ",
        "        BB  B        BB  B                 ",
    };

    private static final String[] SPACE_RAPTOR = {
        "                          CCCCCCCCCC",
        "                        CCLLLLLLLLLC",
        "                       CLBBBBBYYBBBC",
        "                      CLBBBBTTTTWWWC",
        "                      CLBBBBTTT    C",
        "                      CLBBBBTTTWWWCC",
        "                     CCBBBBBBCCCC   ",
        "                   CCBBBBBBBB       ",
        "  CCC            CCBBBBBBBBBBCC     ",
        " CBBBBCCCCCCCCCCBBBBBBBBBBBBB       ",
        "CBBBBBBBBBBBBBBBBBBBBBBBBBBB        ",
        " CBBBBBBBBBBBBBBBBBBBBBBBB          ",
        "   BBBBBBBBBBBBBBBBBBBBBB           ",
        "      BBBBBBBBBBBBBBBB              ",
        "        BBBB     BBBB               ",
        "       BBB        BBB               ",
        "      BB  C       BB  C             ",
        "     BB  CC      BB  CC             ",
    };

    private static final String[] PTERO_UP = {
        "Y                            Y",
        "YO                          OY",
        "YOO                        OOY",
        " OOO                      OOO ",
        "  OOOO                  OOOO  ",
        "   OOOOO              OOOOO   ",
        "    OOOOOOBB      BBOOOOOO    ",
        "      OOOOOBBBBBBBBOOOOO      ",
        "        OOOBBBBBBBBBYYY       ",
        "           BBBBBBBBYY         ",
        "            BBBBBB            ",
    };

    private static final String[] PTERO_DOWN = {
        "            BBBBBB            ",
        "           BBBBBBBB           ",
        "        OOOBBBBBBBBBYYY       ",
        "      OOOOOBBBBBBBBOOOOO      ",
        "    OOOOOOBB      BBOOOOOO    ",
        "   OOOOO              OOOOO   ",
        "  OOOO                  OOOO  ",
        " OOO                      OOO ",
        "YOO                        OOY",
        "YO                          OY",
        "Y                            Y",
    };

    private static void drawPixelSprite(GuiGraphics g, String[] rows, int cx, int cy, int scale, float alpha, boolean orangeTint) {
        int h = rows.length;
        int w = rows[0].length();
        int ox = cx - (w * scale) / 2;
        int oy = cy - (h * scale) / 2;
        for (int r = 0; r < h; r++) {
            String row = rows[r];
            for (int c = 0; c < row.length(); c++) {
                char ch = row.charAt(c);
                if (ch == ' ') continue;
                int col;
                float a = alpha;
                switch (ch) {
                    case 'B' -> col = 0xFF0A0D16; // obsidian dark apex silhouette
                    case 'T' -> col = 0xFF1F2937; // armored dark steel-slate inner
                    case 'D' -> col = 0xFF334155; // metallic jaw/ridge highlight
                    case 'A' -> col = 0xFFFB923C; // molten amber cosmic rim light
                    case 'C' -> col = 0xFF38BDF8; // electric cyan cosmic rim light
                    case 'L' -> col = 0xFF1E3A8A; // deep midnight-blue raptor scales
                    case 'Y' -> col = 0xFFFEF08A; // fierce glowing eye / tip
                    case 'W' -> col = 0xFFFFFFFF; // razor fangs / claws / visor glint
                    case 'O' -> col = orangeTint ? 0xFFEA580C : 0xFF0284C7; // glowing wing membrane
                    default -> col = 0xFFFFFFFF;
                }
                g.fill(ox + c * scale, oy + r * scale, ox + (c + 1) * scale, oy + (r + 1) * scale, Theme.withAlpha(col, a));
            }
        }
    }

    private static void drawDetailedPterodactyl(GuiGraphics g, int cx, int cy, boolean faceRight, int flap, float alpha, boolean orangeTint) {
        String[] spr = (flap < 0) ? PTERO_UP : PTERO_DOWN;
        drawPixelSprite(g, spr, cx, cy, 2, alpha, orangeTint);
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
     * GRIM (CHARLIE) Unreal Payout Cinematic: FLOODED ABYSS!
     * Smooth 36-band storm-to-trench ocean gradient, volumetric god-rays, swaying kelp forest,
     * glowing bioluminescent jellyfish, hashed specular bubbles, sea-spray wave crest,
     * sonar pressure rings, and an upgraded colossal abyssal Mosasaurus with glowing dorsal spines!
     */
    private static void renderGrimFloodHunt(GuiGraphics g, int sw, int sh, long age, float t, float alpha) {
        float floodP = Math.min(1f, t / 0.24f);
        float floodEase = 1f - (1f - floodP) * (1f - floodP);
        int waterTop = Math.round(sh * (1f - 0.88f * floodEase));
        int waterH = Math.max(1, sh - waterTop);

        // 1. Smooth 36-band abyssal gradient (stormy turquoise surface -> deep cyan -> midnight trench)
        int bands = 18;
        for (int i = 0; i < bands; i++) {
            float k = i / (float) (bands - 1);
            int y0 = waterTop + (i * waterH) / bands;
            int y1 = waterTop + ((i + 1) * waterH) / bands + 1;
            int col;
            if (k < 0.18f) {
                col = Theme.mix(0xFF0EA5E9, 0xFF0891B2, k / 0.18f);
            } else if (k < 0.48f) {
                col = Theme.mix(0xFF0891B2, 0xFF0A3A52, (k - 0.18f) / 0.30f);
            } else if (k < 0.78f) {
                col = Theme.mix(0xFF0A3A52, 0xFF031B2B, (k - 0.48f) / 0.30f);
            } else {
                col = Theme.mix(0xFF031B2B, 0xFF010A12, (k - 0.78f) / 0.22f);
            }
            g.fill(0, y0, sw, y1, Theme.withAlpha(col, alpha * (0.82f + k * 0.16f)));
        }

        // 2. Overhead underwater caustic light shimmer ribbons near the surface
        for (int c = 0; c < 18; c++) {
            int cx = ((c * 73 + (int) (age * 0.03)) % (sw + 60)) - 30;
            int cw = 18 + (c % 4) * 10;
            int cy = waterTop + 5 + (c % 3) * 5 + (int) Math.round(Math.sin(age * 0.008 + c * 1.7) * 2);
            float ca = (0.14f + 0.10f * (float) Math.sin(age * 0.009 + c)) * alpha;
            g.fill(cx, cy, cx + cw, cy + 2, Theme.withAlpha(0xFFBAE6FD, ca));
        }

        // 3. Sweeping volumetric god-rays piercing diagonally down from the surface
        for (int r = 0; r < 6; r++) {
            int baseRx = (int) Math.round(((r * 98 + age * 0.015) % (sw + 100)) - 50);
            for (int st = 0; st < 10; st++) {
                float k = st / 9f;
                int ry0 = waterTop + (st * waterH) / 10;
                int ry1 = ry0 + waterH / 9 + 2;
                int rx = baseRx + st * 5;
                int rw = 16 + st * 3;
                float rayA = alpha * 0.11f * (1f - k * 0.82f) * (0.75f + 0.25f * (float) Math.sin(age * 0.004 + r * 2.1));
                g.fill(rx, ry0, rx + rw, ry1, Theme.withAlpha(r % 2 == 0 ? 0xFF67E8F9 : 0xFFA5F3FC, rayA));
            }
        }

        // 4. Drifting bioluminescent deep-sea jellyfish (depth parallax layer behind the Mosasaurus)
        for (int j = 0; j < 4; j++) {
            int jx = ((j * 137 + 55) % Math.max(80, sw - 40)) + (int) Math.round(Math.sin(age * 0.0018 + j * 2.1) * 14);
            int jy = waterTop + Math.round(waterH * (0.28f + 0.16f * j)) + (int) Math.round(Math.sin(age * 0.0042 + j * 1.6) * 8);
            float pulse = 0.72f + 0.28f * (float) Math.sin(age * 0.006 + j * 1.9);
            int bw = 12 + (j % 2) * 4;
            int bh = 6 + (j % 2) * 2;
            // Soft outer bioluminescent aura
            g.fill(jx - bw / 2 - 4, jy - bh / 2 - 3, jx + bw / 2 + 4, jy + bh / 2 + 3, Theme.withAlpha(0xFF06B6D4, alpha * 0.18f * pulse));
            // Bell dome
            g.fill(jx - bw / 2, jy - bh / 2 + 1, jx + bw / 2, jy + bh / 2, Theme.withAlpha(0xFF2DD4BF, alpha * 0.62f * pulse));
            g.fill(jx - bw / 2 + 2, jy - bh / 2 - 1, jx + bw / 2 - 2, jy + 1, Theme.withAlpha(0xFFA5F3FC, alpha * 0.76f * pulse));
            // Trailing glowing tentacles
            for (int tn = -2; tn <= 2; tn++) {
                int tx = jx + tn * 3;
                for (int sg = 0; sg < 4; sg++) {
                    int sway = (int) Math.round(Math.sin(age * 0.008 + j + tn + sg * 0.9) * 2);
                    g.fill(tx + sway, jy + bh / 2 + sg * 4, tx + sway + 1, jy + bh / 2 + sg * 4 + 3,
                            Theme.withAlpha(sg < 2 ? 0xFF67E8F9 : 0xFF2DD4BF, alpha * (0.48f - sg * 0.09f)));
                }
            }
        }

        // 5. Distant layered trench cliffs & swaying giant kelp silhouettes
        int floorY = sh - 18;
        g.fill(0, floorY, sw, sh, Theme.withAlpha(0xFF010810, alpha * 0.96f));
        for (int rx = 0; rx < sw; rx += 38) {
            int rh = 10 + ((rx * 13) % 18);
            g.fill(rx, floorY - rh, rx + 30, floorY + 2, Theme.withAlpha(0xFF02111B, alpha * 0.92f));
            g.fill(rx + 2, floorY - rh, rx + 26, floorY - rh + 2, Theme.withAlpha(0xFF0B4F66, alpha * 0.45f));
        }
        for (int k = 0; k < 10; k++) {
            int baseKx = (k * (sw / 10) + 18) % sw;
            int kH = 38 + (k % 3) * 18;
            for (int sg = 0; sg < kH; sg += 5) {
                int sway = (int) Math.round(Math.sin(age * 0.004 + k * 1.4 + sg * 0.09) * (sg * 0.08));
                int kx = baseKx + sway;
                int ky = sh - 16 - sg;
                g.fill(kx, ky - 5, kx + 3, ky, Theme.withAlpha(0xFF04262E, alpha * 0.85f));
                if ((sg / 5) % 2 == 0) {
                    g.fill(kx + (sway >= 0 ? 3 : -4), ky - 4, kx + (sway >= 0 ? 7 : 0), ky - 1, Theme.withAlpha(0xFF0E4B55, alpha * 0.72f));
                }
            }
        }

        // 6. Thick stormy ocean surface crest with dual cyan/white foam & airborne spray droplets
        for (int wx = 0; wx < sw; wx += 5) {
            int wy = waterTop + (int) Math.round(Math.sin(age * 0.011 + wx * 0.048) * 4 + Math.cos(age * 0.007 + wx * 0.09) * 2);
            g.fill(wx, wy - 2, wx + 5, wy + 5, Theme.withAlpha(0xFF22D3EE, alpha * 0.88f));
            g.fill(wx, wy - 4, wx + 5, wy - 1, Theme.withAlpha(0xFFE0F2FE, alpha * 0.92f));
            if (wx % 35 == 0) {
                int spY = wy - 8 - (int) Math.abs(Math.sin(age * 0.015 + wx) * 8);
                g.fill(wx + 1, spY, wx + 3, spY + 2, Theme.withAlpha(0xFFF0F9FF, alpha * 0.80f));
            }
        }

        // 7. FLASHY CLIMAX: Glowing Abyssal Rift Geyser + Storm Lightning + Piercing Leviathan Eyes!
        int centerX = sw / 2;
        int centerY = waterTop + Math.round(waterH * 0.56f);
        float surgeP = Math.max(0f, Math.min(1f, (t - 0.14f) / 0.28f));
        float surgeEase = 1f - (1f - surgeP) * (1f - surgeP);
        // Periodic electric lightning flash from the storm down into the trench
        float strikeWave = (float) Math.sin(t * 22.0);
        float flashStr = strikeWave > 0.72f ? (strikeWave - 0.72f) / 0.28f : 0f;
        if (flashStr > 0.01f) {
            g.fill(0, 0, sw, sh, Theme.withAlpha(0xFFBAE6FD, alpha * flashStr * 0.28f));
        }

        // Giant erupting glowing aqua rift pillar shooting up from the trench floor
        if (surgeEase > 0.02f) {
            int pTop = Math.round(sh - 18 - (waterH + 14) * surgeEase);
            int halfW = (int) Math.round(14 + 28 * surgeEase + Math.sin(age * 0.018) * 5);
            g.fill(centerX - halfW - 14, pTop, centerX + halfW + 14, sh - 16, Theme.withAlpha(0xFF06B6D4, alpha * 0.22f * surgeEase));
            g.fill(centerX - halfW, pTop, centerX + halfW, sh - 16, Theme.withAlpha(0xFF2DD4BF, alpha * 0.42f * surgeEase));
            g.fill(centerX - halfW / 2, pTop, centerX + halfW / 2, sh - 16, Theme.withAlpha(0xFF67E8F9, alpha * 0.62f * surgeEase));
            g.fill(centerX - 4, pTop, centerX + 4, sh - 16, Theme.withAlpha(0xFFE0F2FE, alpha * 0.85f * surgeEase));
        }

        // Subtle, haunting ghostly shadow of a massive front-facing Mosasaurus lurking deep in the abyss!
        float emergeP = Math.max(0f, Math.min(1f, (t - 0.14f) / 0.28f));
        float emergeEase = 1f - (1f - emergeP) * (1f - emergeP);
        int monsterShiftY = Math.round((1f - emergeEase) * 28f);
        if (emergeEase > 0.05f) {
            // Low-opacity shadow so the rift, god-rays, and ocean stay visible through the murk!
            int mSil = Theme.withAlpha(0xFF010A14, alpha * (0.34f * emergeEase));
            int mDeep = Theme.withAlpha(0xFF021322, alpha * (0.44f * emergeEase));
            int mRim = Theme.withAlpha(flashStr > 0.1f ? 0xFF67E8F9 : 0xFF0E7490, alpha * (flashStr > 0.1f ? 0.38f : 0.18f) * emergeEase);
            int my = centerY - 6 + monsterShiftY;

            // Sleek broad-cheeked reptilian upper skull sloping above the eyes
            for (int dy = -34; dy <= 12; dy += 2) {
                float ny = dy / 34f;
                int hw = dy < 0
                        ? Math.round(98f * (float) Math.sqrt(Math.max(0f, 1f - ny * ny * 0.78f)))
                        : Math.round(98f - dy * 1.4f);
                g.fill(centerX - hw, my + dy, centerX + hw, my + dy + 2, mSil);
                if (dy < -16) {
                    g.fill(centerX - hw, my + dy, centerX - hw + 3, my + dy + 2, mRim);
                    g.fill(centerX + hw - 3, my + dy, centerX + hw, my + dy + 2, mRim);
                }
            }
            // Faint dorsal skull ridge down center forehead
            for (int dy = -42; dy <= 4; dy += 4) {
                int hw = Math.max(4, 18 - Math.abs(dy + 16) / 3);
                g.fill(centerX - hw, my + dy, centerX + hw, my + dy + 4, mDeep);
            }

            // Swept-back subtle neck & side pectoral flippers fading into the abyss
            for (int side = -1; side <= 1; side += 2) {
                for (int s = 0; s < 14; s++) {
                    int fx = centerX + side * (86 + s * 6);
                    int fy = my + 12 + s * 4;
                    int fh = Math.max(4, 24 - s);
                    g.fill(fx - 4, fy, fx + 4, fy + fh, mSil);
                }
            }

            // Menacing upper jaw tapering forward below the eyes + ghostly curved fangs
            for (int dy = 12; dy <= 34; dy += 2) {
                int hw = Math.max(26, Math.round(82f - (dy - 12) * 2.1f));
                g.fill(centerX - hw, my + dy, centerX + hw, my + dy + 2, mSil);
                g.fill(centerX - hw, my + dy, centerX - hw + 2, my + dy + 2, mRim);
                g.fill(centerX + hw - 2, my + dy, centerX + hw, my + dy + 2, mRim);
            }
            // Upper jaw conical tooth row catching faint blue rift glow
            for (int tIdx = -4; tIdx <= 4; tIdx++) {
                int tx = centerX + tIdx * 13;
                int archY = my + 30 + Math.abs(tIdx) * 1;
                int th = (Math.abs(tIdx) % 2 == 0) ? 10 : 7;
                g.fill(tx - 2, archY, tx + 2, archY + th - 2, Theme.withAlpha(0xFF0E7490, alpha * 0.28f * emergeEase));
                g.fill(tx - 1, archY + th - 4, tx + 1, archY + th, Theme.withAlpha(0xFF67E8F9, alpha * 0.42f * emergeEase));
            }

            // Lower jaw gaping wide deep below with faint opposing tooth row
            for (int dy = 56; dy <= 82; dy += 2) {
                int hw = Math.max(24, Math.round(76f - (dy - 56) * 1.9f));
                g.fill(centerX - hw, my + dy, centerX + hw, my + dy + 2, mSil);
                g.fill(centerX - hw, my + dy, centerX - hw + 2, my + dy + 2, mRim);
                g.fill(centerX + hw - 2, my + dy, centerX + hw, my + dy + 2, mRim);
            }
            for (int tIdx = -3; tIdx <= 3; tIdx++) {
                int tx = centerX + tIdx * 15;
                int archY = my + 56 - Math.abs(tIdx);
                int th = (Math.abs(tIdx) % 2 == 0) ? 9 : 6;
                g.fill(tx - 2, archY - th + 2, tx + 2, archY, Theme.withAlpha(0xFF0E7490, alpha * 0.26f * emergeEase));
                g.fill(tx - 1, archY - th, tx + 1, archY - th + 4, Theme.withAlpha(0xFF67E8F9, alpha * 0.38f * emergeEase));
            }
            // Dim dark throat cavity bridging upper & lower jaws
            g.fill(centerX - 64, my + 30, centerX + 64, my + 60, Theme.withAlpha(0xFF01060D, alpha * 0.22f * emergeEase));
        }

        // Piercing colossal slanted abyssal eyes glaring out of the dark deep behind the rift!
        float eyeOpen = Math.max(0f, Math.min(1f, (t - 0.22f) / 0.18f));
        if (eyeOpen > 0.05f) {
            int eyeY = centerY - 6 + monsterShiftY;
            int eyeOff = 62;
            int halfW2 = 24;
            for (int side = -1; side <= 1; side += 2) {
                int ex = centerX + side * eyeOff;
                // Sleek angled almond/predator eye shape (tapered points, fierce inward slant!)
                for (int dx = -halfW2; dx <= halfW2; dx += 2) {
                    float nx = dx / (float) halfW2;
                    float curve = Math.max(0f, 1f - nx * nx);
                    int hh = Math.max(1, Math.round(curve * 11f * eyeOpen));
                    int slant = Math.round((-side * nx) * 5f); // fierce angled glare inward!
                    int cy2 = eyeY + slant;
                    g.fill(ex + dx, cy2 - hh - 4, ex + dx + 2, cy2 + hh + 4, Theme.withAlpha(0xFF06B6D4, alpha * 0.26f * eyeOpen));
                    g.fill(ex + dx, cy2 - hh - 1, ex + dx + 2, cy2 + hh + 1, Theme.withAlpha(0xFF2DD4BF, alpha * 0.72f * eyeOpen));
                    g.fill(ex + dx, cy2 - hh, ex + dx + 2, cy2 + hh, Theme.withAlpha(0xFF67E8F9, alpha * 0.96f * eyeOpen));
                    if (Math.abs(dx) < halfW2 - 6) {
                        g.fill(ex + dx, cy2 - hh + 2, ex + dx + 2, cy2 + hh - 2, Theme.withAlpha(0xFFE0F2FE, alpha * 0.92f * eyeOpen));
                    }
                }
                // Razor-thin vertical obsidian predator slit pupil + white glint dot
                int pH = Math.max(2, Math.round(11 * eyeOpen));
                g.fill(ex - 2, eyeY - pH, ex + 2, eyeY + pH, Theme.withAlpha(0xFF010810, alpha * 0.98f * eyeOpen));
                if (eyeOpen > 0.55f) {
                    g.fill(ex - 1, eyeY - pH + 3, ex + 2, eyeY - pH + 6, Theme.withAlpha(0xFFFFFFFF, alpha * 0.98f));
                }
            }
        }

        // Sleek high-voltage jagged diagonal lightning bolts piercing from the storm into the trench!
        int boltCount = (flashStr > 0.1f) ? 3 : 2;
        for (int b = 0; b < boltCount; b++) {
            float bAlpha = alpha * (flashStr > 0.1f ? 0.96f : 0.52f);
            int bx = centerX + (b == 0 ? 0 : (b == 1 ? -118 : 118));
            int by = waterTop;
            int stepH = Math.max(10, waterH / 14);
            for (int seg = 0; seg < 14; seg++) {
                int jx = ((b * 41 + seg * 59 + (int) (age / 45L) * 19) % 27) - 13;
                int nx = bx + jx;
                int ny = by + stepH;
                int sub = 7;
                for (int s = 0; s <= sub; s++) {
                    float f = s / (float) sub;
                    int lx = Math.round(bx + (nx - bx) * f);
                    int ly = Math.round(by + (ny - by) * f);
                    g.fill(lx - 4, ly - 1, lx + 5, ly + 2, Theme.withAlpha(0xFF06B6D4, bAlpha * 0.25f));
                    g.fill(lx - 2, ly - 1, lx + 3, ly + 2, Theme.withAlpha(0xFF67E8F9, bAlpha * 0.72f));
                    g.fill(lx, ly, lx + 2, ly + 2, Theme.withAlpha(0xFFFFFFFF, bAlpha));
                }
                bx = nx;
                by = ny;
            }
        }

        // Expanding high-energy shockwave rings radiating outward from the eruption!
        for (int rg = 0; rg < 3; rg++) {
            float rp = ((t * 1.65f + rg * 0.33f) % 1f);
            float radX = 24f + rp * (sw * 0.44f);
            float radY = 12f + rp * (waterH * 0.40f);
            float ra = alpha * (1f - rp) * 0.68f;
            int steps = 40;
            for (int i = 0; i < steps; i++) {
                double ang = (Math.PI * 2.0 * i) / steps;
                int px = centerX + (int) Math.round(Math.cos(ang) * radX);
                int py = centerY + (int) Math.round(Math.sin(ang) * radY);
                g.fill(px - 1, py - 1, px + 2, py + 2, Theme.withAlpha(0xFF2DD4BF, ra * 0.55f));
                g.fill(px, py, px + 1, py + 1, Theme.withAlpha(0xFFE0F2FE, ra));
            }
        }

        // 7b. Iconic Minecraft Ocean Monument rising in the middle of the flooded trench!
        int monBaseY = sh - 18;
        int prismDark = Theme.withAlpha(0xFF1A4342, alpha * 0.96f);
        int prismMid = Theme.withAlpha(0xFF2B6F6B, alpha * 0.96f);
        int prismLight = Theme.withAlpha(0xFF4CA8A1, alpha * 0.92f);
        int lanternCore = Theme.withAlpha(0xFFF0FDFA, alpha * 0.98f);
        int lanternGlow = Theme.withAlpha(0xFF5EEAD4, alpha * 0.34f);

        // Wide stepped prismarine foundation & symmetrical wings
        g.fill(centerX - 88, monBaseY - 12, centerX + 88, monBaseY, prismDark);
        g.fill(centerX - 84, monBaseY - 22, centerX + 84, monBaseY - 12, prismMid);
        g.fill(centerX - 84, monBaseY - 23, centerX + 84, monBaseY - 22, prismLight);
        // Left & right wing pillar temples
        for (int side = -1; side <= 1; side += 2) {
            int wx = centerX + side * 66;
            g.fill(wx - 18, monBaseY - 36, wx + 18, monBaseY - 22, prismDark);
            g.fill(wx - 16, monBaseY - 38, wx + 16, monBaseY - 36, prismLight);
            for (int px = -12; px <= 12; px += 8) {
                g.fill(wx + px - 2, monBaseY - 36, wx + px + 2, monBaseY - 12, prismLight);
            }
            // Corner sea lantern
            g.fill(wx - 5, monBaseY - 34, wx + 5, monBaseY - 24, lanternGlow);
            g.fill(wx - 2, monBaseY - 31, wx + 2, monBaseY - 27, lanternCore);
        }
        // Central stepped Minecraft prismarine pyramid (4 tiers)
        int[] tierW = { 62, 46, 32, 18 };
        int[] tierH = { 12, 10, 9, 8 };
        int ty = monBaseY - 22;
        for (int ti = 0; ti < tierW.length; ti++) {
            int hw = tierW[ti];
            int th = tierH[ti];
            g.fill(centerX - hw, ty - th, centerX + hw, ty, ti % 2 == 0 ? prismDark : prismMid);
            g.fill(centerX - hw, ty - th, centerX + hw, ty - th + 1, prismLight);
            ty -= th;
        }
        // Front monument entrance archway & glowing sea lanterns!
        g.fill(centerX - 16, monBaseY - 28, centerX + 16, monBaseY, Theme.withAlpha(0xFF021118, alpha * 0.96f));
        g.fill(centerX - 20, monBaseY - 32, centerX - 14, monBaseY, prismLight);
        g.fill(centerX + 14, monBaseY - 32, centerX + 20, monBaseY, prismLight);
        g.fill(centerX - 20, monBaseY - 34, centerX + 20, monBaseY - 30, prismMid);
        g.fill(centerX - 20, monBaseY - 35, centerX + 20, monBaseY - 33, prismLight);
        // Glowing sea-lantern blocks flanking archway & monument crown!
        int[][] lanterns = {
            { centerX - 17, monBaseY - 26 },
            { centerX + 17, monBaseY - 26 },
            { centerX - 8,  monBaseY - 40 },
            { centerX + 8,  monBaseY - 40 },
            { centerX,      ty - 2 }
        };
        for (int[] ln : lanterns) {
            g.fill(ln[0] - 6, ln[1] - 6, ln[0] + 6, ln[1] + 6, lanternGlow);
            g.fill(ln[0] - 3, ln[1] - 3, ln[0] + 3, ln[1] + 3, Theme.withAlpha(0xFF99F6E4, alpha * 0.85f));
            g.fill(ln[0] - 2, ln[1] - 2, ln[0] + 2, ln[1] + 2, lanternCore);
        }

        // 7c. Panic-fleeing schools of fish & glowing jellyfish swimming AWAY from the Mosasaurus shadow!
        for (int side = -1; side <= 1; side += 2) {
            for (int scIdx = 0; scIdx < 2; scIdx++) {
                float fleeP = ((t * 1.15f + scIdx * 0.42f + (side > 0 ? 0.15f : 0f)) % 1f);
                int baseFx = centerX + side * Math.round(52f + fleeP * (sw * 0.44f));
                int baseFy = waterTop + Math.round(waterH * (scIdx == 0 ? 0.34f : 0.62f)) + (int) Math.round(Math.sin(age * 0.01 + scIdx + side) * 5);
                for (int f = 0; f < 5; f++) {
                    int fx = baseFx + side * ((f % 3) * 9 - 8);
                    int fy = baseFy + (f % 2 == 0 ? -5 : 5) + (f / 3) * 4;
                    int fCol = (f % 2 == 0) ? 0xFF67E8F9 : 0xFF2DD4BF;
                    // Streamlined darting fish body
                    g.fill(fx, fy, fx + 5, fy + 2, Theme.withAlpha(fCol, alpha * 0.85f));
                    // Tail fin pointing back toward the shadow
                    int tailX = side > 0 ? fx - 3 : fx + 5;
                    g.fill(tailX, fy - 1, tailX + 3, fy + 3, Theme.withAlpha(0xFF0E7490, alpha * 0.78f));
                    // Tiny specular eye fleeing away
                    int eyeX = side > 0 ? fx + 4 : fx;
                    g.fill(eyeX, fy, eyeX + 1, fy + 1, Theme.withAlpha(0xFFFFFFFF, alpha * 0.90f));
                }
            }
            // Extra fleeing glowing jellyfish pulsing outward away from the center shadow!
            for (int jf = 0; jf < 2; jf++) {
                float jp = ((t * 0.72f + jf * 0.48f + (side > 0 ? 0.22f : 0f)) % 1f);
                int jx = centerX + side * Math.round(78f + jp * (sw * 0.36f));
                int jy = waterTop + Math.round(waterH * (jf == 0 ? 0.26f : 0.56f)) - Math.round(jp * 16f);
                float pulse = 0.75f + 0.25f * (float) Math.sin(age * 0.008 + jf * 2.1 + side);
                g.fill(jx - 9, jy - 6, jx + 9, jy + 6, Theme.withAlpha(0xFF06B6D4, alpha * 0.20f * pulse));
                g.fill(jx - 6, jy - 3, jx + 6, jy + 3, Theme.withAlpha(0xFF2DD4BF, alpha * 0.70f * pulse));
                g.fill(jx - 4, jy - 5, jx + 4, jy, Theme.withAlpha(0xFFA5F3FC, alpha * 0.85f * pulse));
                for (int tn = -2; tn <= 2; tn++) {
                    int sway = side * -2 + (int) Math.round(Math.sin(age * 0.01 + tn) * 2);
                    g.fill(jx + tn * 2 + sway, jy + 3, jx + tn * 2 + sway + 1, jy + 11, Theme.withAlpha(0xFF67E8F9, alpha * 0.52f));
                }
            }
        }

        // 8. Twin hydrothermal vents + glowing radial burst sparks blasting away from center!
        for (int v = 0; v < 2; v++) {
            int vx = v == 0 ? Math.round(sw * 0.22f) : Math.round(sw * 0.78f);
            int vy = sh - 20;
            float vp = 0.65f + 0.35f * (float) Math.sin(age * 0.006 + v * 2.7);
            g.fill(vx - 10, vy - 18, vx + 10, vy + 2, Theme.withAlpha(0xFF06B6D4, alpha * 0.22f * vp));
            g.fill(vx - 5, vy - 10, vx + 5, vy + 2, Theme.withAlpha(0xFF67E8F9, alpha * 0.36f * vp));
            for (int p = 0; p < 10; p++) {
                float bp = ((age * 0.0012f + p * 0.14f + v * 0.3f) % 1f);
                int bx = vx + (int) Math.round(Math.sin(age * 0.007 + p * 1.9) * (6 + bp * 12));
                int by = vy - Math.round(bp * (waterH * 0.62f));
                int sz = (p % 3 == 0) ? 3 : 2;
                g.fill(bx, by, bx + sz, by + sz, Theme.withAlpha(p % 2 == 0 ? 0xFFA5F3FC : 0xFF2DD4BF, alpha * (1f - bp * 0.72f) * 0.72f));
            }
        }

        // 9. Hashed ambient rising specular bubbles + energy sparks blasting outward!
        for (int sp = 0; sp < 16; sp++) {
            float ang = (float) (sp * (Math.PI * 2.0 / 16.0) + t * 0.8);
            float dist = (28f + (sp % 4) * 20f) + ((t * 180f + sp * 11f) % 140f);
            int px = centerX + Math.round((float) Math.cos(ang) * dist);
            int py = centerY + Math.round((float) Math.sin(ang) * dist * 0.55f);
            int sz = (sp % 3 == 0) ? 3 : 2;
            g.fill(px, py, px + sz, py + sz, Theme.withAlpha(sp % 2 == 0 ? 0xFFFFFFFF : 0xFF67E8F9, alpha * 0.82f));
        }
        for (int b = 0; b < 22; b++) {
            int hx = Math.abs((b + 1) * 73856093 ^ (b + 7) * 19349663) % Math.max(1, sw);
            float p = ((age * 0.0007f + (b * 0.173f)) % 1f);
            int bx = hx + (int) Math.round(Math.sin(age * 0.005 + b) * 4);
            int by = sh - Math.round(p * waterH);
            int sz = (b % 5 == 0) ? 4 : (b % 2 == 0 ? 2 : 1);
            int col = (b % 4 == 0) ? 0xFF2DD4BF : 0xFFA5F3FC;
            g.fill(bx, by, bx + sz, by + sz, Theme.withAlpha(col, alpha * (0.48f + 0.30f * (1f - p))));
            if (sz >= 4) {
                g.fill(bx, by, bx + 1, by + 1, Theme.withAlpha(0xFFFFFFFF, alpha * 0.85f));
            }
        }

        // 10. Double-trimmed cinema letterbox bars
        int barH = Math.round(20 * Math.min(1f, t / 0.14f) * Math.min(1f, (1f - t) / 0.16f));
        if (barH > 0) {
            g.fill(0, 0, sw, barH, 0xF5010810);
            g.fill(0, sh - barH, sw, sh, 0xF5010810);
            g.fill(0, barH, sw, barH + 1, Theme.withAlpha(0xFF2DD4BF, alpha * 0.90f));
            g.fill(0, barH + 1, sw, barH + 2, Theme.withAlpha(0xFFA5F3FC, alpha * 0.45f));
            g.fill(0, sh - barH - 1, sw, sh - barH, Theme.withAlpha(0xFF2DD4BF, alpha * 0.90f));
            g.fill(0, sh - barH - 2, sw, sh - barH - 1, Theme.withAlpha(0xFFA5F3FC, alpha * 0.45f));
        }
    }

    /**
     * Sleek, colossal abyssal Mosasaurus silhouette gliding through the flooded trench.
     * Glowing bioluminescent dorsal spines, swept crescent tail fluke, hydrofoil flippers, and piercing eye flare.
     */
    private static void drawGlidingMosasaurus(GuiGraphics g, int x, int y, int wag, float alpha) {
        int sil = Theme.withAlpha(0xFF02131E, alpha * 0.98f);
        int mid = Theme.withAlpha(0xFF07364B, alpha * 0.97f);
        int rim = Theme.withAlpha(0xFF2DD4BF, alpha * 0.94f);
        int glow = Theme.withAlpha(0xFF67E8F9, alpha * 0.85f);
        int belly = Theme.withAlpha(0xFF38BDF8, alpha * 0.52f);

        // Sweeping forked crescent tail fluke with ice rim
        g.fill(x - 106, y - 22 + wag, x - 94, y - 6 + wag, sil);
        g.fill(x - 106, y - 22 + wag, x - 103, y - 8 + wag, glow);
        g.fill(x - 98, y - 11 + wag, x - 84, y + 1 + wag, sil);
        g.fill(x - 100, y + 7 + wag, x - 88, y + 21 + wag, sil);
        g.fill(x - 92, y + 1 + wag, x - 82, y + 10 + wag, sil);

        // Smoothly curved S-tapered tail segments with bioluminescent ridge spines
        int[] tx = { -84, -68, -50, -30, -10 };
        int[] tw = { 18, 20, 22, 24, 26 };
        int[] th = { 6, 10, 14, 19, 24 };
        for (int i = 0; i < tx.length; i++) {
            int yo = Math.round(wag * ((5 - i) / 6f));
            g.fill(x + tx[i], y - th[i] / 2 + yo, x + tx[i] + tw[i], y + th[i] / 2 + yo, i < 2 ? sil : mid);
            g.fill(x + tx[i], y - th[i] / 2 + yo, x + tx[i] + tw[i], y - th[i] / 2 + 2 + yo, rim);
            // Glowing dorsal fin spine notch
            g.fill(x + tx[i] + 5, y - th[i] / 2 - 2 + yo, x + tx[i] + 9, y - th[i] / 2 + yo, glow);
        }

        // Massive streamlined torso with glowing dorsal spines & counter-shaded belly
        g.fill(x + 8, y - 16, x + 80, y + 15, sil);
        g.fill(x + 12, y - 14, x + 78, y + 8, mid);
        g.fill(x + 16, y - 17, x + 74, y - 13, rim);
        g.fill(x + 16, y + 8, x + 74, y + 14, belly);
        for (int sx = 20; sx <= 68; sx += 12) {
            g.fill(x + sx, y - 20, x + sx + 4, y - 16, glow);
            g.fill(x + sx + 1, y - 22, x + sx + 3, y - 20, Theme.withAlpha(0xFFE0F2FE, alpha * 0.90f));
        }

        // Rear swept diamond paddle
        g.fill(x + 6, y + 10, x + 22, y + 21, sil);
        g.fill(x + 0, y + 19, x + 16, y + 29, mid);
        g.fill(x - 4, y + 26, x + 8, y + 32, sil);

        // Front powerful swept diamond flipper with aqua leading edge
        g.fill(x + 48, y + 8, x + 70, y + 23, sil);
        g.fill(x + 40, y + 19, x + 62, y + 33, mid);
        g.fill(x + 34, y + 29, x + 52, y + 39, sil);
        g.fill(x + 58, y + 10, x + 70, y + 15, glow);

        // Sleek predatory skull tapering cleanly to a sharp snout with subtle teeth & cyan eye flare
        g.fill(x + 76, y - 14, x + 106, y + 10, sil);
        g.fill(x + 80, y - 12, x + 118, y + 7, mid);
        g.fill(x + 112, y - 8, x + 134, y + 4, sil);
        g.fill(x + 128, y - 4, x + 144, y + 2, mid);
        g.fill(x + 82, y - 14, x + 118, y - 11, rim);
        // Subtle glowing jaw contour + sharp gleaming teeth
        g.fill(x + 84, y + 4, x + 134, y + 6, Theme.withAlpha(0xFF0E7490, alpha * 0.95f));
        for (int tx2 = 96; tx2 <= 130; tx2 += 7) {
            g.fill(x + tx2, y + 2, x + tx2 + 2, y + 5, Theme.withAlpha(0xFFE0F2FE, alpha * 0.88f));
        }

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
    private static int rainbowColor(float hue, float sat, float bri) {
        int rgb = java.awt.Color.HSBtoRGB(hue, sat, bri);
        return 0xFF000000 | (rgb & 0x00FFFFFF);
    }

    /** Rich, asymmetric theme-specific scenery & props surrounding the main finale animation. */
    private static void drawFinaleSideEffects(GuiGraphics g, int sw, int sh, Theme.SquadTheme th, float f, long age, float alpha) {
        int cx = sw / 2;
        int cy = sh / 2 + 22;
        float t = (float) (age * 0.0022);

        switch (th) {
            case ECHO -> {
                // STAR: Mini ringed planet (top-left), asteroid shards (right), cosmic dust & varied stars
                int px = Math.max(46, cx - 156);
                int py = Math.max(58, cy - 42 + (int) Math.round(Math.sin(t * 0.8) * 5.0));
                // Ring behind planet
                for (int rx = -24; rx <= 24; rx += 3) {
                    int ry = (int) Math.round(rx * -0.25);
                    g.fill(px + rx, py + ry, px + rx + 3, py + ry + 2, Theme.withAlpha(0xFFFEF08A, alpha * 0.45f));
                }
                for (int dy = -11; dy <= 11; dy += 2) {
                    int hw = (int) Math.round(Math.sqrt(Math.max(0.0, 121.0 - dy * dy)));
                    g.fill(px - hw, py + dy, px + hw, py + dy + 2,
                            Theme.withAlpha(dy < -3 ? 0xFFFDBA74 : (dy < 4 ? 0xFFEA580C : 0xFF7C2D12), alpha * 0.90f));
                }
                // Drifting asteroid chunks pulled toward black hole (right side)
                int[][] rocks = {{cx + 132, cy - 34, 7}, {cx + 168, cy - 6, 5}, {cx + 148, cy + 32, 6}, {cx - 134, cy + 44, 5}};
                for (int i = 0; i < rocks.length; i++) {
                    int rx = rocks[i][0] + (int) Math.round(Math.sin(t * 1.1 + i * 2.0) * 6.0);
                    int ry = rocks[i][1] + (int) Math.round(Math.cos(t * 0.9 + i) * 4.0);
                    int rs = rocks[i][2];
                    g.fill(rx - rs, ry - rs / 2, rx + rs, ry + rs / 2 + 1, Theme.withAlpha(0xFF334155, alpha * 0.90f));
                    g.fill(rx - rs + 1, ry - rs / 2, rx + rs - 2, ry, Theme.withAlpha(0xFF94A3B8, alpha * 0.85f));
                }
                // Asymmetric twinkling starfield
                int[][] stars = {{cx - 188, cy - 12}, {cx - 120, cy - 64}, {cx + 118, cy - 60}, {cx + 186, cy + 16}, {cx - 170, cy + 60}, {cx + 164, cy + 56}};
                for (int i = 0; i < stars.length; i++) {
                    float tw = 0.45f + 0.55f * (float) Math.sin(t * 3.5 + i * 1.9);
                    int sx = stars[i][0], sy = stars[i][1];
                    g.fill(sx - 1, sy, sx + 2, sy + 1, Theme.withAlpha(0xFFFFFFFF, alpha * tw));
                    g.fill(sx, sy - 1, sx + 1, sy + 2, Theme.withAlpha(i % 2 == 0 ? 0xFFFDBA74 : 0xFFC084FC, alpha * tw));
                }
            }
            case CHARLIE -> {
                // GRIM: Soft sunlight rays from top + coral sprigs + swaying kelp + orbiting tiny fish
                for (int i = 0; i < 3; i++) {
                    int rx = cx + (i == 0 ? -160 : (i == 1 ? 132 : -118));
                    int rw = 16 + i * 4;
                    g.fill(rx, 0, rx + rw, cy + 70, Theme.withAlpha(0xFF67E8F9, alpha * 0.06f));
                }
                // Swaying deep-sea kelp fronds on bottom edges
                int[] kxs = {Math.max(18, cx - 186), Math.max(36, cx - 160), Math.min(sw - 36, cx + 160), Math.min(sw - 18, cx + 186)};
                for (int i = 0; i < kxs.length; i++) {
                    int kh = 48 + (i % 2) * 18;
                    for (int y = sh; y > sh - kh; y -= 6) {
                        int sway = (int) Math.round(Math.sin(t * 1.5 + i + (sh - y) * 0.06) * 4.0);
                        g.fill(kxs[i] + sway, y - 6, kxs[i] + sway + 3, y, Theme.withAlpha(i % 2 == 0 ? 0xFF0F766E : 0xFF14B8A6, alpha * 0.72f));
                    }
                }
                // Coral sprigs left & right
                int clx = Math.max(44, cx - 138), crx = Math.min(sw - 44, cx + 138);
                g.fill(clx, sh - 22, clx + 4, sh, Theme.withAlpha(0xFFDB2777, alpha * 0.85f));
                g.fill(clx - 6, sh - 18, clx, sh - 14, Theme.withAlpha(0xFFF472B6, alpha * 0.85f));
                g.fill(crx, sh - 24, crx + 4, sh, Theme.withAlpha(0xFFD97706, alpha * 0.85f));
                g.fill(crx + 4, sh - 19, crx + 10, sh - 15, Theme.withAlpha(0xFFFBBF24, alpha * 0.85f));
                // 3 tiny fish swimming around the whirlpool
                for (int i = 0; i < 3; i++) {
                    double a = t * (i % 2 == 0 ? 0.9 : -0.8) + i * 2.1;
                    int fx = cx + (int) Math.round(Math.cos(a) * 145.0);
                    int fy = cy + (int) Math.round(Math.sin(a) * 58.0);
                    g.fill(fx - 4, fy - 2, fx + 4, fy + 2, Theme.withAlpha(0xFF2DD4BF, alpha * 0.85f));
                    g.fill(fx - 7, fy - 3, fx - 4, fy + 3, Theme.withAlpha(0xFF0E7490, alpha * 0.80f));
                    g.fill(fx + 1, fy - 1, fx + 3, fy, Theme.withAlpha(0xFFCFFAFE, alpha));
                }
            }
            case DELTA -> {
                // OGRE: Hanging jungle vines top edges + pine silhouettes bottom edges + arched ferns + fireflies
                int[] vxs = {Math.max(24, cx - 178), Math.max(48, cx - 142), Math.min(sw - 48, cx + 142), Math.min(sw - 24, cx + 178)};
                for (int i = 0; i < vxs.length; i++) {
                    int vl = 66 + (i % 2) * 28;
                    for (int y = 0; y < vl; y += 8) {
                        int sway = (int) Math.round(Math.sin(t * 1.3 + i + y * 0.04) * 3.5);
                        int vx = vxs[i] + sway;
                        g.fill(vx, y, vx + 2, y + 8, Theme.withAlpha(0xFF22C55E, alpha * 0.65f));
                        if (y % 16 == 0) {
                            g.fill(vx - 3, y + 1, vx + 5, y + 4, Theme.withAlpha(0xFF4ADE80, alpha * 0.72f));
                        }
                    }
                }
                // Stepped pine tree silhouettes framing bottom corners
                int[] pxs = {Math.max(26, cx - 176), Math.min(sw - 26, cx + 176)};
                for (int px : pxs) {
                    g.fill(px - 2, sh - 46, px + 2, sh, Theme.withAlpha(0xFF281A10, alpha * 0.90f));
                    g.fill(px - 18, sh - 16, px + 18, sh - 6, Theme.withAlpha(0xFF0F4A2B, alpha * 0.90f));
                    g.fill(px - 13, sh - 28, px + 13, sh - 16, Theme.withAlpha(0xFF15803D, alpha * 0.90f));
                    g.fill(px - 8, sh - 40, px + 8, sh - 28, Theme.withAlpha(0xFF22C55E, alpha * 0.88f));
                }
                // Organic drifting fireflies
                int[][] flies = {{cx - 128, cy - 22}, {cx - 154, cy + 28}, {cx + 130, cy - 28}, {cx + 158, cy + 20}, {cx - 118, cy + 52}, {cx + 124, cy + 48}};
                for (int i = 0; i < flies.length; i++) {
                    int fx = flies[i][0] + (int) Math.round(Math.sin(t * 2.0 + i * 1.4) * 8.0);
                    int fy = flies[i][1] + (int) Math.round(Math.cos(t * 1.7 + i) * 7.0);
                    float glow = 0.55f + 0.45f * (float) Math.sin(t * 4.5 + i * 1.6);
                    g.fill(fx - 2, fy - 2, fx + 3, fy + 3, Theme.withAlpha(0xFFBEF264, alpha * glow * 0.35f));
                    g.fill(fx, fy, fx + 2, fy + 2, Theme.withAlpha(0xFFFEF08A, alpha * glow));
                }
            }
            default -> {
                // COMET (BLUE): Jagged volcanic debris chunks + crackling cyan lightning bolt (left) + background mini meteor (right)
                int[][] debris = {
                    {cx - 142, cy - 28, 7}, {cx - 166, cy + 22, 6}, {cx + 144, cy - 18, 8},
                    {cx + 172, cy + 30, 5}, {cx + 126, cy + 48, 6}, {cx - 124, cy + 46, 5}
                };
                for (int i = 0; i < debris.length; i++) {
                    int dx = debris[i][0] + (int) Math.round((i % 2 == 0 ? 1 : -1) * Math.sin(t * 0.9 + i) * 6.0);
                    int dy = debris[i][1] + (int) Math.round(Math.cos(t * 1.1 + i) * 5.0);
                    int s = debris[i][2];
                    g.fill(dx - s, dy - s / 2, dx + s, dy + s / 2 + 2, Theme.withAlpha(0xFF1E293B, alpha * 0.92f));
                    g.fill(dx - s + 1, dy - s / 2, dx + s - 1, dy - s / 2 + 2, Theme.withAlpha(i % 2 == 0 ? 0xFFFB923C : 0xFF38BDF8, alpha * 0.85f));
                }
                // Crackling electric cyan lightning bolt down the left side
                int lx = Math.max(36, cx - 154);
                for (int y = 0; y < 96; y += 8) {
                    int off = ((y / 8) % 2 == 0) ? -4 : 5;
                    g.fill(lx + off - 1, y, lx + off + 2, y + 8, Theme.withAlpha(0xFF38BDF8, alpha * 0.45f));
                    g.fill(lx + off, y, lx + off + 1, y + 8, Theme.withAlpha(0xFFE0F2FE, alpha * 0.92f));
                }
                // Small blazing meteor streaking in the upper-right sky
                float mp = (t * 0.65f) % 1.0f;
                int mx = Math.min(sw - 32, cx + 178) - Math.round(mp * 44f);
                int my = 32 + Math.round(mp * 36f);
                for (int k = 5; k >= 1; k--) {
                    g.fill(mx + k * 5, my - k * 4, mx + k * 5 + 3, my - k * 4 + 3,
                            Theme.withAlpha(k <= 2 ? 0xFFFB923C : 0xFF38BDF8, alpha * (1f - k / 6f) * 0.85f));
                }
                g.fill(mx - 2, my - 2, mx + 3, my + 3, Theme.withAlpha(0xFFFFFBEB, alpha));
            }
        }
    }

    /** Ultra-light, cinema-grade finale using pre-rendered 256x256 transparent shader textures (1 GPU blit/frame). */
    private static void renderCustomThemeFinale(GuiGraphics g, int sw, int sh, Theme.SquadTheme th, float f, long age, float alpha) {
        int cx = sw / 2;
        int cy = sh / 2 + 22;
        float spin = (float) (age * 0.0022);
        float fadeOut = f > 0.86f ? (1f - f) / 0.14f : 1f;
        float cf = alpha * fadeOut;

        // Smooth atmospheric side-effects overlay (1 GPU blit, zero blocky clip art)
        Identifier sideTex = switch (th) {
            case ECHO -> TEX_SIDES_STAR;
            case DELTA -> TEX_SIDES_OGRE;
            case CHARLIE -> TEX_SIDES_GRIM;
            default -> TEX_SIDES_COMET;
        };
        float sidePulse = 0.96f + 0.04f * (float) Math.sin(age * 0.0028);
        g.pose().pushMatrix();
        g.pose().translate(sw / 2f, sh / 2f);
        g.pose().scale((sw / 512f) * sidePulse, (sh / 288f) * sidePulse);
        g.blit(RenderPipelines.GUI_TEXTURED, sideTex, -256, -144, 0, 0, 512, 288, 512, 288);
        g.pose().popMatrix();

        switch (th) {
            case ECHO -> {
                // STAR: Gargantua black hole texture + subtle darkening vignette
                g.fill(0, 0, sw, sh, Theme.withAlpha(0xFF04010C, 0.56f * cf));
                float grow = 0.88f + 0.52f * Math.min(1f, f / 0.55f);
                float collapse = f > 0.85f ? (1f - (f - 0.85f) / 0.15f) : 1f;
                float sc = grow * collapse;
                int sz = 256;
                g.pose().pushMatrix();
                g.pose().translate(cx, cy);
                g.pose().rotate(spin * 0.18f);
                g.pose().scale(sc * 1.12f, sc * 0.96f);
                g.blit(RenderPipelines.GUI_TEXTURED, TEX_BLACKHOLE, -sz / 2, -sz / 2, 0, 0, sz, sz, sz, sz);
                g.pose().popMatrix();
            }
            case CHARLIE -> {
                // GRIM: Turbulent abyssal water whirlpool texture rotating smoothly
                g.fill(0, 0, sw, sh, Theme.withAlpha(0xFF02111A, 0.52f * cf));
                float sc = (0.94f + 0.44f * (float) Math.sin(Math.min(1f, f) * Math.PI * 0.85f)) * fadeOut;
                int sz = 256;
                g.pose().pushMatrix();
                g.pose().translate(cx, cy);
                g.pose().rotate(spin * 1.45f);
                g.pose().scale(sc * 1.15f, sc * 0.90f);
                g.blit(RenderPipelines.GUI_TEXTURED, TEX_WHIRLPOOL_WATER, -sz / 2, -sz / 2, 0, 0, sz, sz, sz, sz);
                g.pose().popMatrix();
            }
            case DELTA -> {
                // OGRE: Lush emerald whirlpool texture rotating smoothly
                g.fill(0, 0, sw, sh, Theme.withAlpha(0xFF03140A, 0.52f * cf));
                float sc = (0.94f + 0.44f * (float) Math.sin(Math.min(1f, f) * Math.PI * 0.85f)) * fadeOut;
                int sz = 256;
                g.pose().pushMatrix();
                g.pose().translate(cx, cy);
                g.pose().rotate(spin * 1.45f);
                g.pose().scale(sc * 1.15f, sc * 0.90f);
                g.blit(RenderPipelines.GUI_TEXTURED, TEX_WHIRLPOOL_GREEN, -sz / 2, -sz / 2, 0, 0, sz, sz, sz, sz);
                g.pose().popMatrix();
            }
            default -> {
                // COMET (BLUE): Blazing meteor crash flying diagonally into screen -> incandescent starburst impact!
                g.fill(0, 0, sw, sh, Theme.withAlpha(0xFF06101E, 0.50f * cf));
                int sz = 256;
                if (f < 0.42f) {
                    float mt = f / 0.42f;
                    float ease = mt * mt;
                    float mx = (sw * 0.08f) + ease * (cx - sw * 0.08f);
                    float my = (-30f) + ease * (cy + 30f);
                    float sc = 0.28f + ease * 0.72f;
                    g.pose().pushMatrix();
                    g.pose().translate(mx, my);
                    g.pose().rotate(spin * 2.2f);
                    g.pose().scale(sc, sc);
                    g.blit(RenderPipelines.GUI_TEXTURED, TEX_COMET_IMPACT, -sz / 2, -sz / 2, 0, 0, sz, sz, sz, sz);
                    g.pose().popMatrix();
                } else {
                    float it = Math.min(1f, (f - 0.42f) / 0.58f);
                    if (it < 0.20f) {
                        g.fill(0, 0, sw, sh, Theme.withAlpha(0xFFE0F2FE, (1f - it / 0.20f) * 0.50f * cf));
                    }
                    float sc = 0.85f + it * 0.85f;
                    g.pose().pushMatrix();
                    g.pose().translate(cx, cy);
                    g.pose().rotate(it * 0.45f);
                    g.pose().scale(sc, sc);
                    g.blit(RenderPipelines.GUI_TEXTURED, TEX_COMET_IMPACT, -sz / 2, -sz / 2, 0, 0, sz, sz, sz, sz);
                    g.pose().popMatrix();
                }
            }
        }
    }

    private static void renderBigFinale(GuiGraphics g, int sw, int sh, Theme.SquadTheme th, float f, long age, float alpha) {
        int cx = sw / 2;
        int cy = sh / 2;
        float maxR = (float) Math.hypot(cx, cy);
        float spin = (float) (age * 0.012);

        switch (th) {
            case ECHO -> {
                // STAR FINALE UPGRADED: Full Interstellar Gargantua black hole with continuous glowing disk & lensing!
                float pull = Math.min(1f, f / 0.85f);
                float collapse = f > 0.80f ? (f - 0.80f) / 0.20f : 0f;
                float cf = 1f - collapse;
                int bhR = Math.max(6, Math.round((16 + (float) Math.sin(pull * Math.PI) * 32f) * cf));

                // Deep cosmic pull fade + warm purple-amber radial bloom
                g.fill(0, 0, sw, sh, Theme.withAlpha(0xFF03010A, Math.min(0.80f, pull * 0.84f) * cf));
                for (int r = bhR + 54; r >= bhR + 8; r -= 12) {
                    float nf = 1f - (r - bhR) / 56f;
                    int col = r > bhR + 30 ? 0xFF6B21A8 : 0xFFEA580C;
                    for (int dy = -r; dy <= r; dy += 5) {
                        int hw = (int) Math.round(Math.sqrt(Math.max(0, r * r - dy * dy)) * 1.45);
                        g.fill(cx - hw, cy + dy, cx + hw, cy + dy + 5, Theme.withAlpha(col, cf * nf * 0.07f));
                    }
                }

                // 44 warped starlight streaks getting sucked directly into the singularity!
                for (int i = 0; i < 28; i++) {
                    double baseA = i * (Math.PI * 2.0 / 28.0);
                    double a = baseA + spin * 1.4 + pull * 5.0;
                    float r = maxR * (1f - pull * 0.90f) * (0.30f + (i % 4) * 0.22f);
                    int col = (i % 3 == 0) ? 0xFFFFFBEB : (i % 3 == 1 ? 0xFF67E8F9 : 0xFFA855F7);
                    for (int s = 0; s < 5; s++) {
                        double ta = a - s * 0.045;
                        float tr = r + s * 4.5f;
                        int px = cx + (int) Math.round(Math.cos(ta) * tr);
                        int py = cy + (int) Math.round(Math.sin(ta) * tr * 0.72f);
                        g.fill(px, py, px + (s == 0 ? 2 : 1), py + (s == 0 ? 2 : 1), Theme.withAlpha(col, cf * (1f - s / 5.5f) * 0.90f));
                    }
                }

                // Continuous solid BACK accretion disk + upper/lower gravitational lensing halo
                for (int band = 4; band >= 0; band--) {
                    float rx = bhR * (1.7f + band * 0.42f);
                    float ry = bhR * (0.36f + band * 0.13f);
                    int col = band == 0 ? 0xFFFFFFFF : (band == 1 ? 0xFFFEF08A : (band == 2 ? 0xFFFB923C : (band == 3 ? 0xFFEA580C : 0xFF7E22CE)));
                    float aMul = band == 0 ? 0.95f : (band == 1 ? 0.88f : (band == 2 ? 0.76f : (band == 3 ? 0.56f : 0.34f)));
                    for (int k = 0; k <= 64; k++) {
                        double ang = Math.PI + (Math.PI * k / 64.0);
                        int px = cx + (int) Math.round(Math.cos(ang) * rx);
                        int py = cy + (int) Math.round(Math.sin(ang) * ry);
                        g.fill(px - 1, py - 1, px + 2, py + 2, Theme.withAlpha(col, cf * aMul));
                    }
                }
                // Upper & lower gravitational lensing arcs curving right around the void
                for (int ring = 0; ring < 3; ring++) {
                    float lr = bhR + 3 + ring * 2.5f;
                    int lCol = ring == 0 ? 0xFFFFFBEB : (ring == 1 ? 0xFFFB923C : 0xFF9333EA);
                    for (int k = 0; k <= 44; k++) {
                        double ang = (Math.PI * 2.0 * k) / 44.0;
                        int px = cx + (int) Math.round(Math.cos(ang) * lr);
                        int py = cy + (int) Math.round(Math.sin(ang) * lr * 0.96f);
                        g.fill(px - 1, py - 1, px + 1, py + 1, Theme.withAlpha(lCol, cf * (0.88f - ring * 0.24f)));
                    }
                }

                // Pitch-black event horizon void
                for (int dy = -bhR; dy <= bhR; dy += 2) {
                    int hw = (int) Math.round(Math.sqrt(Math.max(0, bhR * bhR - dy * dy)));
                    g.fill(cx - hw, cy + dy, cx + hw + 1, cy + dy + 2, Theme.withAlpha(0xFF010105, cf));
                }

                // Continuous solid FRONT accretion disk wrapping across the black hole!
                for (int band = 3; band >= 0; band--) {
                    float rx = bhR * (1.65f + band * 0.44f);
                    float ry = bhR * (0.34f + band * 0.14f);
                    int col = band == 0 ? 0xFFFFFFFF : (band == 1 ? 0xFFFEF08A : (band == 2 ? 0xFFFB923C : 0xFFEA580C));
                    float aMul = band == 0 ? 0.96f : (band == 1 ? 0.85f : (band == 2 ? 0.68f : 0.42f));
                    for (int k = 0; k <= 64; k++) {
                        double ang = (Math.PI * k / 64.0);
                        int px = cx + (int) Math.round(Math.cos(ang) * rx);
                        int py = cy + (int) Math.round(Math.sin(ang) * ry);
                        g.fill(px - 1, py - 1, px + 2, py + 2, Theme.withAlpha(col, cf * aMul));
                    }
                }
                if (f > 0.78f) {
                    float sf = 1f - Math.abs(f - 0.88f) / 0.12f;
                    if (sf > 0f) g.fill(0, 0, sw, sh, Theme.withAlpha(0xFFFFFFFF, sf * 0.65f));
                }
            }
            case CHARLIE -> {
                // GRIM FINALE UPGRADED: Dense raging ocean maelstrom with continuous foam spiral arms!
                float pull = Math.min(1f, f / 0.88f);
                float fade = 1f - (f > 0.78f ? (f - 0.78f) / 0.22f : 0f);
                g.fill(0, 0, sw, sh, Theme.withAlpha(0xFF022628, Math.min(0.76f, pull * 0.78f) * fade));

                // Concentric deep-water funnel pressure rings
                for (int r = 108; r >= 22; r -= 14) {
                    float rf = 1f - r / 120f;
                    for (int k = 0; k <= 42; k++) {
                        double a = (Math.PI * 2.0 * k) / 42.0;
                        int px = cx + (int) Math.round(Math.cos(a) * r * 1.25);
                        int py = cy + (int) Math.round(Math.sin(a) * r * 0.78);
                        g.fill(px - 1, py - 1, px + 2, py + 2, Theme.withAlpha(0xFF0E7490, fade * rf * 0.42f));
                    }
                }

                // 8 thick continuous swirling aqua/cyan/white foam vortex ribbons!
                for (int arm = 0; arm < 8; arm++) {
                    double baseA = arm * (Math.PI * 2.0 / 8.0);
                    for (int s = 0; s < 32; s++) {
                        float u = s / 31f;
                        double a = baseA + spin * 1.9 + u * 4.4;
                        float r = 14f + u * Math.min(sw, sh) * 0.64f;
                        int px = cx + (int) Math.round(Math.cos(a) * r * 1.15f);
                        int py = cy + (int) Math.round(Math.sin(a) * r * 0.74f);
                        int col = (s < 8) ? 0xFFFFFFFF : ((s < 17) ? 0xFF67E8F9 : ((s < 26) ? 0xFF2DD4BF : 0xFF0D9488));
                        int sz = s < 9 ? 3 : 2;
                        g.fill(px - 1, py - 1, px + sz, py + sz, Theme.withAlpha(col, fade * (1f - u * 0.48f) * 0.90f));
                    }
                }
                // 28 glossy bubbles whipping down the funnel
                for (int i = 0; i < 28; i++) {
                    double a = i * 0.45 + spin * 1.3 + pull * 4.8;
                    float r = maxR * (1f - pull * 0.85f) * (0.24f + (i % 5) * 0.18f);
                    int px = cx + (int) Math.round(Math.cos(a) * r);
                    int py = cy + (int) Math.round(Math.sin(a) * r * 0.74f);
                    g.fill(px, py, px + 4, py + 4, Theme.withAlpha(0xFF67E8F9, fade * 0.78f));
                    g.fill(px, py, px + 2, py + 2, Theme.withAlpha(0xFFFFFFFF, fade * 0.95f));
                }
                // Deep abyssal whirlpool center drain + white foam rim
                int drainR = Math.max(6, Math.round((14 + (float) Math.sin(pull * Math.PI) * 24f) * fade));
                for (int k = 0; k < 34; k++) {
                    double a = (Math.PI * 2.0 * k) / 34.0 + spin;
                    int px = cx + (int) Math.round(Math.cos(a) * (drainR + 2));
                    int py = cy + (int) Math.round(Math.sin(a) * (drainR + 2) * 0.82);
                    g.fill(px - 1, py - 1, px + 2, py + 2, Theme.withAlpha(0xFFCFFAFE, fade * 0.90f));
                }
                for (int dy = -drainR; dy <= drainR; dy++) {
                    int hw = (int) Math.round(Math.sqrt(Math.max(0, drainR * drainR - dy * dy)));
                    g.fill(cx - hw, cy + dy, cx + hw + 1, cy + dy + 1, Theme.withAlpha(0xFF011418, fade * 0.98f));
                }
            }
            case DELTA -> {
                // OGRE FINALE UPGRADED: Continuous emerald canopy cyclone with thick wind ribbons & leaf storm!
                float pull = Math.min(1f, f / 0.88f);
                float fade = 1f - (f > 0.78f ? (f - 0.78f) / 0.22f : 0f);
                g.fill(0, 0, sw, sh, Theme.withAlpha(0xFF042612, Math.min(0.76f, pull * 0.78f) * fade));

                // Soft glowing emerald portal aura
                for (int r = 74; r >= 18; r -= 10) {
                    float rf = 1f - r / 84f;
                    for (int dy = -r; dy <= r; dy += 2) {
                        int hw = (int) Math.round(Math.sqrt(Math.max(0, r * r - dy * dy)));
                        g.fill(cx - hw, cy + dy, cx + hw, cy + dy + 2, Theme.withAlpha(0xFF16A34A, fade * rf * 0.08f));
                    }
                }
                // 6 thick continuous swirling emerald/lime wind ribbons!
                for (int arm = 0; arm < 6; arm++) {
                    double baseA = arm * (Math.PI * 2.0 / 6.0);
                    for (int s = 0; s < 28; s++) {
                        float u = s / 27f;
                        double a = baseA + spin * 1.7 + u * 4.2;
                        float r = 16f + u * Math.min(sw, sh) * 0.62f;
                        int px = cx + (int) Math.round(Math.cos(a) * r * 1.12f);
                        int py = cy + (int) Math.round(Math.sin(a) * r * 0.78f);
                        int col = (s < 7) ? 0xFFBEF264 : ((s < 16) ? 0xFF4ADE80 : 0xFF15803D);
                        g.fill(px - 1, py - 1, px + 2, py + 2, Theme.withAlpha(col, fade * (1f - u * 0.48f) * 0.85f));
                    }
                }
                // 44 spinning multi-pixel leaves + bright golden firefly spores
                for (int i = 0; i < 28; i++) {
                    double a = i * (Math.PI * 2.0 / 28.0) + spin * 1.4 + pull * 4.6;
                    float r = maxR * (1f - pull * 0.82f) * (0.18f + (i % 5) * 0.19f);
                    int px = cx + (int) Math.round(Math.cos(a) * r);
                    int py = cy + (int) Math.round(Math.sin(a) * r * 0.78f);
                    if (i % 4 == 0) {
                        g.fill(px - 1, py - 1, px + 3, py + 3, Theme.withAlpha(0xFFBEF264, fade * 0.45f));
                        g.fill(px, py, px + 2, py + 2, Theme.withAlpha(0xFFFEF08A, fade * 0.96f));
                    } else {
                        int col = (i % 2 == 0) ? 0xFF4ADE80 : 0xFF15803D;
                        g.fill(px, py, px + 5, py + 3, Theme.withAlpha(col, fade * 0.94f));
                        g.fill(px + 1, py, px + 4, py + 1, Theme.withAlpha(0xFF86EFAC, fade * 0.85f));
                    }
                }
                // Glowing misty canopy portal core
                int pr = Math.max(6, Math.round((16 + (float) Math.sin(pull * Math.PI) * 26f) * fade));
                for (int k = 0; k < 32; k++) {
                    double a = (Math.PI * 2.0 * k) / 32.0 + spin;
                    int px = cx + (int) Math.round(Math.cos(a) * pr);
                    int py = cy + (int) Math.round(Math.sin(a) * pr * 0.86);
                    g.fill(px - 1, py - 1, px + 2, py + 2, Theme.withAlpha(k % 2 == 0 ? 0xFFBEF264 : 0xFF4ADE80, fade * 0.92f));
                }
                for (int dy = -pr + 3; dy <= pr - 3; dy++) {
                    int hw = (int) Math.round(Math.sqrt(Math.max(0, (pr - 3) * (pr - 3) - dy * dy)));
                    g.fill(cx - hw, cy + dy, cx + hw + 1, cy + dy + 1, Theme.withAlpha(0xFF031A0C, fade * 0.95f));
                }
            }
            default -> {
                // VELO FINALE UPGRADED: Massive magma shockwave + branching dual-glow shatter cracks + fire shrapnel!
                if (f < 0.45f) {
                    float approach = f / 0.45f;
                    float ease = approach * approach;
                    int mr = Math.max(8, Math.round(8 + ease * (Math.min(sw, sh) * 0.46f)));
                    for (int dy = -mr - 14; dy <= mr + 14; dy += 2) {
                        int r2 = mr + 14;
                        int hw = (int) Math.round(Math.sqrt(Math.max(0, r2 * r2 - dy * dy)));
                        g.fill(cx - hw, cy + dy, cx + hw + 1, cy + dy + 2, Theme.withAlpha(0xFFEA580C, 0.58f + ease * 0.36f));
                    }
                    for (int dy = -mr; dy <= mr; dy += 2) {
                        int hw = (int) Math.round(Math.sqrt(Math.max(0, mr * mr - dy * dy)));
                        int col = Math.abs(dy) < mr * 0.42f ? 0xFFFEF08A : 0xFFF97316;
                        g.fill(cx - hw, cy + dy, cx + hw + 1, cy + dy + 2, col);
                    }
                    int cr = Math.max(3, mr / 3);
                    g.fill(cx - cr, cy - cr, cx + cr, cy + cr, 0xFFFFFFFF);
                } else {
                    float ep = (f - 0.45f) / 0.55f;
                    float fade = Math.max(0f, 1f - ep);
                    if (ep < 0.32f) {
                        float fl = 1f - ep / 0.32f;
                        g.fill(0, 0, sw, sh, Theme.withAlpha(0xFFFFFBEB, fl * 0.88f));
                    }
                    // Dark scorched impact vignette + glowing center magma crater flash
                    g.fill(0, 0, sw, sh, Theme.withAlpha(0xFF1A0908, fade * 0.65f));
                    int blastR = Math.round(14 + ep * Math.min(sw, sh) * 0.58f);
                    for (int k = 0; k < 36; k++) {
                        double a = (Math.PI * 2.0 * k) / 36.0;
                        int px = cx + (int) Math.round(Math.cos(a) * blastR);
                        int py = cy + (int) Math.round(Math.sin(a) * blastR * 0.78);
                        g.fill(px - 2, py - 2, px + 3, py + 3, Theme.withAlpha(0xFFFB923C, fade * 0.65f));
                        g.fill(px - 1, py - 1, px + 1, py + 1, Theme.withAlpha(0xFFFEF08A, fade * 0.90f));
                    }
                    // Glowing core crater ring
                    for (int dy = -20; dy <= 20; dy += 2) {
                        int hw = (int) Math.round(Math.sqrt(Math.max(0, 400 - dy * dy)) * (1.2 - ep * 0.5));
                        g.fill(cx - hw, cy + dy, cx + hw, cy + dy + 2, Theme.withAlpha(0xFFF97316, fade * 0.55f));
                    }
                    // 12 thick jagged dual-layer glass shatter cracks (white core + cyan/amber glow edge!)
                    for (int i = 0; i < 12; i++) {
                        double a = i * (Math.PI * 2.0 / 12.0) + 0.14;
                        int glowC = (i % 2 == 0) ? 0xFF38BDF8 : 0xFFFB923C;
                        for (int s = 1; s <= 28; s++) {
                            float dist = s * (maxR / 28f) * (0.45f + ep * 0.65f);
                            double jit = Math.sin(s * 2.3 + i * 3.9) * 0.085;
                            int kx = cx + (int) Math.round(Math.cos(a + jit) * dist);
                            int ky = cy + (int) Math.round(Math.sin(a + jit) * dist);
                            g.fill(kx - 2, ky - 2, kx + 3, ky + 3, Theme.withAlpha(glowC, fade * 0.55f));
                            g.fill(kx - 1, ky - 1, kx + 2, ky + 2, Theme.withAlpha(0xFFFFFFFF, fade * 0.95f));
                            // Secondary side fracture fork!
                            if (s == 14) {
                                double ba = a + (i % 2 == 0 ? 0.36 : -0.36);
                                for (int bs = 1; bs <= 9; bs++) {
                                    int bx = kx + (int) Math.round(Math.cos(ba) * bs * 5);
                                    int by = ky + (int) Math.round(Math.sin(ba) * bs * 5);
                                    g.fill(bx, by, bx + 2, by + 2, Theme.withAlpha(0xFFFEF08A, fade * 0.80f));
                                }
                            }
                        }
                    }
                    // 36 blazing streaking shrapnel chunks blasting outward with fiery tails!
                    for (int i = 0; i < 36; i++) {
                        double a = i * (Math.PI * 2.0 / 36.0) + 0.09;
                        float dist = 16f + ep * maxR * (0.55f + (i % 4) * 0.20f);
                        int sx = cx + (int) Math.round(Math.cos(a) * dist);
                        int sy = cy + (int) Math.round(Math.sin(a) * dist);
                        int sc = (i % 3 == 0) ? 0xFFF97316 : (i % 3 == 1 ? 0xFFEF4444 : 0xFF38BDF8);
                        for (int tr = 1; tr <= 4; tr++) {
                            int tx = cx + (int) Math.round(Math.cos(a) * Math.max(0, dist - tr * 5));
                            int ty = cy + (int) Math.round(Math.sin(a) * Math.max(0, dist - tr * 5));
                            g.fill(tx, ty, tx + 2, ty + 2, Theme.withAlpha(sc, fade * (1f - tr / 5f) * 0.72f));
                        }
                        int sz = (i % 2 == 0) ? 5 : 3;
                        g.fill(sx - sz / 2, sy - sz / 2, sx + sz / 2 + 1, sy + sz / 2 + 1, Theme.withAlpha(0xFFFFFBEB, fade * 0.95f));
                    }
                }
            }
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
