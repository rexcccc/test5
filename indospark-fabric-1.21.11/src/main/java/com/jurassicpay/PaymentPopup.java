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
        if (activeAlert.meteorShower() && t >= 0.84f && t <= 1.0f) {
            float decay = 1f - ((t - 0.84f) / 0.16f);
            shakeX = (float) Math.sin(age * 0.21) * 5.5f * decay;
            shakeY = (float) Math.cos(age * 0.27) * 4.0f * decay;
        } else if (!activeAlert.meteorShower() && t >= 0.10f && t <= 0.45f) {
            float decay = 1f - ((t - 0.10f) / 0.35f);
            shakeX = (float) Math.sin(age * 0.11) * 1.8f * decay;
            shakeY = (float) Math.cos(age * 0.15) * 1.2f * decay;
        }

        g.pose().pushMatrix();
        g.pose().translate(shakeX, shakeY);

        Theme.SquadTheme evtTheme = activeAlert.theme();
        // Heavy full-screen cutscenes removed for FPS; only the finale effect + big payout readout remain below.

        // Black hole + planets + Apex Payout banner + "<user> paid you <amount>" for ALL themes
        // At t >= 0.58f, the black hole sucks EVERYTHING in (planets, stars, readout, and top banner)!
        boolean isBig = activeAlert.meteorShower();
        int cx = sw / 2;
        int cy = sh / 2 + 10;

        float suck = isBig && t >= 0.52f ? Math.min(1f, (t - 0.52f) / 0.32f) : 0f;
        float suckEase = suck * suck; // accelerates inward
        float collapse = isBig && t >= 0.84f ? Math.min(1f, (t - 0.84f) / 0.16f) : 0f;
        float bhAlpha = alpha * (1f - Math.min(1f, collapse * 1.4f));

        if (isBig) {
            renderBlackHoleWithPlanets(g, sw, sh, cx, cy, t, suck, suckEase, collapse, age, bhAlpha);
        }

        // Banner card (shrinks & gets sucked straight into the black hole at t >= 0.58f!)
        int w = 244;
        int h = 52;
        int x = (sw - w) / 2;
        int y = Math.round(20 + slide);

        Theme.SquadTheme th = Theme.active();
        if (!isBig) {
            switch (th) {
                case ECHO -> renderStarPterodactylPayout(g, x, y, w, h, age, t, alpha);
                case DELTA -> renderOgreJunglePayout(g, x, y, w, h, age, t, alpha);
                case CHARLIE -> renderGrimMosasaurPayout(g, x, y, w, h, age, t, alpha);
                default -> renderFlankingTRexRoar(g, x, y, w, h, age, t, alpha);
            }
        }

        int topBar = isBig ? 0xFFFB923C : switch (th) {
            case ECHO -> 0xFFF59E0B;
            case DELTA -> 0xFF4ADE80;
            case CHARLIE -> 0xFF2DD4BF;
            default -> 0xFFFB923C;
        };
        int botBar = isBig ? 0xFFEF4444 : switch (th) {
            case ECHO -> 0xFFEA580C;
            case DELTA -> 0xFF15803D;
            case CHARLIE -> 0xFF0284C7;
            default -> 0xFFEF4444;
        };
        int sideBar = isBig ? Theme.AMBER_GOLD : switch (th) {
            case ECHO -> 0xFFFDE047;
            case DELTA -> 0xFF86EFAC;
            case CHARLIE -> 0xFF67E8F9;
            default -> Theme.AMBER_GOLD;
        };
        int headCol = sideBar;
        int subCol = isBig ? 0xFFFDBA74 : th.accentSoft;

        float bannerScale = isBig ? Math.max(0.02f, 1f - suckEase * 0.98f) : 1f;
        float bannerAlpha = isBig ? alpha * Math.max(0f, 1f - suckEase * 1.15f) : alpha;
        float bannerCenterX = x + w / 2f;
        float bannerCenterY = y + h / 2f;
        float btx = isBig ? bannerCenterX + (cx - bannerCenterX) * suckEase : bannerCenterX;
        float bty = isBig ? bannerCenterY + (cy - bannerCenterY) * suckEase : bannerCenterY;

        if (!isBig && bannerAlpha > 0.02f && bannerScale > 0.04f) {
            g.pose().pushMatrix();
            g.pose().translate(btx, bty);
            g.pose().scale(bannerScale, bannerScale);
            if (isBig && suck > 0f) {
                g.pose().rotate(suckEase * 0.45f);
            }
            g.pose().translate(-w / 2f, -h / 2f);

            int bgTop = isBig ? 0xFF211133 : th.panel;
            int bgBot = isBig ? 0xFF0C0616 : th.stripBg;
            // Drop shadow + dark interior
            g.fill(-2, -1, w + 2, h + 3, Theme.withAlpha(0xFF000000, bannerAlpha * 0.42f));
            for (int bi = 0; bi < 4; bi++) {
                int by0 = (bi * h) / 4;
                int by1 = ((bi + 1) * h) / 4;
                g.fill(0, by0, w, by1, Theme.withAlpha(Theme.mix(bgTop, bgBot, bi / 3f), bannerAlpha * 0.96f));
            }
            // Crisp outer frame bars
            g.fill(0, 0, w, 3, Theme.withAlpha(topBar, bannerAlpha));
            g.fill(0, h - 3, w, h, Theme.withAlpha(botBar, bannerAlpha));
            g.fill(0, 0, 2, h, Theme.withAlpha(sideBar, bannerAlpha * 0.88f));
            g.fill(w - 2, 0, w, h, Theme.withAlpha(sideBar, bannerAlpha * 0.88f));

            drawPayerAvatar(g, 8, 10, 32, activeAlert.player(), bannerAlpha, activeAlert.theme());
            int textCenterX = w / 2 + 17;
            g.drawCenteredString(mc.font, ParkFont.bold(activeAlert.headline()), textCenterX, 8, Theme.withAlpha(headCol, bannerAlpha));
            g.drawCenteredString(mc.font, ParkFont.bold(activeAlert.amountText()), textCenterX, 21, Theme.withAlpha(0xFFFFF8DC, bannerAlpha));
            g.drawCenteredString(mc.font, activeAlert.subline(), textCenterX, 35, Theme.withAlpha(subCol, bannerAlpha));

            g.pose().popMatrix();
        }

        // Centered "<username> paid you" + BIG "<amount>" right over the black hole (also gets sucked in!)
        if (isBig) {
            float readScale = Math.max(0.02f, (t < 0.14f ? (0.86f + 0.14f * (t / 0.14f)) : 1f) * (1f - suckEase * 0.98f));
            float readAlpha = alpha * Math.max(0f, 1f - suckEase * 1.12f);
            float rSpiral = (1f - suck) * suck * 22f;
            float rAng = suck * 6.5f;
            float rx = cx + (float) Math.cos(rAng) * rSpiral;
            float ry = cy + (float) Math.sin(rAng) * rSpiral * 0.55f;

            if (readAlpha > 0.02f && readScale > 0.04f) {
                g.pose().pushMatrix();
                g.pose().translate(rx, ry);
                g.pose().scale(readScale, readScale);
                if (suck > 0f) {
                    g.pose().rotate(-suckEase * 0.65f);
                }

                String whoPaid = activeAlert.player() + " paid you";
                g.pose().pushMatrix();
                g.pose().translate(0, -24);
                g.pose().scale(1.25f, 1.25f);
                g.drawCenteredString(mc.font, ParkFont.bold(whoPaid), 1, 1, Theme.withAlpha(0xFF000000, readAlpha * 0.85f));
                g.drawCenteredString(mc.font, ParkFont.bold(whoPaid), 0, 0, Theme.withAlpha(0xFFFDBA74, readAlpha));
                g.pose().popMatrix();

                g.pose().pushMatrix();
                g.pose().translate(0, -2);
                g.pose().scale(2.55f, 2.55f);
                g.drawCenteredString(mc.font, ParkFont.bold(activeAlert.amountText()), 1, 1, Theme.withAlpha(0xFF000000, readAlpha * 0.90f));
                g.drawCenteredString(mc.font, ParkFont.bold(activeAlert.amountText()), 0, 0, Theme.withAlpha(0xFFFFF8DC, readAlpha));
                g.pose().popMatrix();

                g.pose().popMatrix();
            }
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

    /**
     * STAR (ECHO) 500M+ Cinematic: EXHIBIT MALFUNCTION!
     * Industrial Exhibit 9 containment bay with floodlit interior fog, hazard chevrons,
     * lifting riveted steel gate, sweeping Pterodactyls, and detailed stampeding dinosaurs.
     */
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

    /** Black hole cutscene matching the reference style, with orbiting planets & full suck-in at the end. */
    private static void renderBlackHoleWithPlanets(GuiGraphics g, int sw, int sh, int cx, int cy,
                                                   float t, float suck, float suckEase, float collapse,
                                                   long age, float alpha) {
        float spin = (float) (age * 0.0038);
        float grow = Math.min(1f, t / 0.25f);
        int bhR = Math.max(4, Math.round((22 + grow * 18f + suck * 14f) * (1f - collapse * 0.90f)));

        // Dark cosmic space backdrop
        g.fill(0, 0, sw, sh, Theme.withAlpha(0xFF04020B, Math.min(0.86f, 0.80f * grow) * (1f - collapse * 0.65f)));

        // Soft warm purple-amber radial bloom (matches the clean concentric rings from the preview)
        for (int r = bhR + 58; r >= bhR + 8; r -= 12) {
            float nf = 1f - (r - bhR) / 62f;
            int col = r > bhR + 30 ? 0xFF6B21A8 : 0xFFEA580C;
            for (int dy = -r; dy <= r; dy += 6) {
                int hw = (int) Math.round(Math.sqrt(Math.max(0.0, r * r - dy * dy)) * 1.45);
                g.fill(cx - hw, cy + dy, cx + hw, cy + dy + 6, Theme.withAlpha(col, alpha * nf * 0.075f));
            }
        }

        // Warped starlight streaks swirling inward (accelerates during suck phase!)
        for (int i = 0; i < 20; i++) {
            double baseA = i * (Math.PI * 2.0 / 20.0) + spin * 1.3 + suckEase * 5.2;
            float baseDist = (i % 4) * 32f + 74f;
            float r = baseDist * (1f - suckEase * 0.94f);
            int col = (i % 3 == 0) ? 0xFFFFFBEB : (i % 3 == 1 ? 0xFF67E8F9 : 0xFFA855F7);
            for (int s = 0; s < 4; s++) {
                double ta = baseA - s * 0.06;
                float tr = r + s * 6f;
                int px = cx + (int) Math.round(Math.cos(ta) * tr * 1.38);
                int py = cy + (int) Math.round(Math.sin(ta) * tr * 0.72);
                int sz = (s == 0) ? 2 : 1;
                g.fill(px, py, px + sz, py + sz, Theme.withAlpha(col, alpha * (1f - s / 4.5f) * 0.88f));
            }
        }

        // 4 detailed planets (atmospheric halo, directional rim lighting, gas bands, 3D front/back ring) spiraling into the black hole!
        // {orbitRX, orbitRY, radius, speed, angleOffset, hiCol, midCol, darkCol, haloCol, ringed}
        double[][] planets = {
            {148, 66, 13,  0.50, 0.25, 0xFFFDE68A, 0xFFD97706, 0xFF451A03, 0xFFFB923C, 1}, // Ringed Saturn
            {118, 52,  9, -0.72, 2.05, 0xFFFCA5A5, 0xFF991B1B, 0xFF2B0707, 0xFFEF4444, 0}, // Crimson volcanic
            {162, 74, 11,  0.46, 3.65, 0xFFBAE6FD, 0xFF0369A1, 0xFF082F49, 0xFF38BDF8, 0}, // Icy Azure giant
            {128, 58,  8, -0.62, 5.05, 0xFFE9D5FF, 0xFF6B21A8, 0xFF240938, 0xFFA855F7, 0}, // Nebula Violet
        };
        for (int i = 0; i < planets.length; i++) {
            double[] p = planets[i];
            float pSuck = Math.max(0f, Math.min(1f, (suck - i * 0.04f) / 0.82f));
            float pEase = pSuck * pSuck;
            double ang = p[4] + spin * p[3] * (1.0 + pEase * 4.5);
            double orx = p[0] * (1.0 - pEase * 0.98);
            double ory = p[1] * (1.0 - pEase * 0.98);
            int px = cx + (int) Math.round(Math.cos(ang) * orx);
            int py = cy + (int) Math.round(Math.sin(ang) * ory);
            int pr = Math.max(1, (int) Math.round(p[2] * (1.0 - pEase * 0.88)));
            float pa = alpha * Math.max(0f, 1f - pEase * 1.05f);
            if (pa < 0.04f || pr <= 1) continue;

            int hiCol = (int) p[5], midCol = (int) p[6], darkCol = (int) p[7], haloCol = (int) p[8];
            boolean ringed = p[9] > 0.5;
            // Light direction points from planet toward the bright black hole center
            int lightDirX = (cx >= px) ? 1 : -1;

            // Soft atmospheric outer glow halo
            int hr = pr + 3;
            for (int dy = -hr; dy <= hr; dy += 2) {
                int hw = (int) Math.round(Math.sqrt(Math.max(0.0, hr * hr - dy * dy)));
                g.fill(px - hw, py + dy, px + hw + 1, py + dy + 2, Theme.withAlpha(haloCol, pa * 0.16f));
            }

            // Back half of 3D curved tilted elliptical ring
            if (ringed && pr >= 4) {
                float rrx = pr * 2.05f, rry = pr * 0.42f;
                for (int k = 0; k <= 20; k++) {
                    double ra = Math.PI + (Math.PI * k / 20.0);
                    double ox = Math.cos(ra) * rrx;
                    double oy = Math.sin(ra) * rry;
                    int rpx = px + (int) Math.round(ox * 0.96 - oy * 0.28);
                    int rpy = py + (int) Math.round(ox * 0.28 + oy * 0.96);
                    g.fill(rpx - 1, rpy - 1, rpx + 2, rpy + 1, Theme.withAlpha(0xFFFDE68A, pa * 0.52f));
                }
            }

            // Banded sphere with dark terminator shadow on the far side away from the black hole
            for (int dy = -pr; dy <= pr; dy++) {
                int hw = (int) Math.round(Math.sqrt(Math.max(0.0, pr * pr - dy * dy)));
                boolean bandAlt = (Math.abs(dy + pr) / Math.max(2, pr / 3)) % 2 == 0;
                int baseCol = bandAlt ? midCol : Theme.mix(midCol, hiCol, 0.28f);
                g.fill(px - hw, py + dy, px + hw + 1, py + dy + 1, Theme.withAlpha(baseCol, pa * 0.96f));
                // Dark shadow crescent on the far side
                int shW = Math.max(1, (hw * 3) / 4);
                if (lightDirX > 0) {
                    g.fill(px - hw, py + dy, px - hw + shW, py + dy + 1, Theme.withAlpha(darkCol, pa * 0.72f));
                } else {
                    g.fill(px + hw - shW + 1, py + dy, px + hw + 1, py + dy + 1, Theme.withAlpha(darkCol, pa * 0.72f));
                }
                // Bright sunlit crescent rim facing the black hole accretion disk
                if (hw >= 3) {
                    int rimX = lightDirX > 0 ? (px + hw - 2) : (px - hw);
                    g.fill(rimX, py + dy, rimX + 2, py + dy + 1, Theme.withAlpha(hiCol, pa * 0.85f));
                }
            }

            // Front half of 3D curved tilted elliptical ring sweeping in front of the sphere
            if (ringed && pr >= 4) {
                float rrx = pr * 2.05f, rry = pr * 0.42f;
                for (int k = 0; k <= 20; k++) {
                    double ra = (Math.PI * k / 20.0);
                    double ox = Math.cos(ra) * rrx;
                    double oy = Math.sin(ra) * rry;
                    int rpx = px + (int) Math.round(ox * 0.96 - oy * 0.28);
                    int rpy = py + (int) Math.round(ox * 0.28 + oy * 0.96);
                    int rc = (k % 3 == 0) ? 0xFFFFFFFF : 0xFFFDBA74;
                    g.fill(rpx - 1, rpy - 1, rpx + 2, rpy + 1, Theme.withAlpha(rc, pa * 0.82f));
                }
            }
        }

                // Back accretion disk
        for (int band = 3; band >= 0; band--) {
            float rx = bhR * (1.7f + band * 0.44f);
            float ry = bhR * (0.34f + band * 0.13f);
            int col = band == 0 ? 0xFFFFFFFF : (band == 1 ? 0xFFFEF08A : (band == 2 ? 0xFFFB923C : 0xFF9333EA));
            float aMul = band == 0 ? 0.92f : (band == 1 ? 0.84f : (band == 2 ? 0.72f : 0.45f));
            for (int k = 0; k <= 36; k++) {
                double ang = Math.PI + (Math.PI * k / 36.0);
                int px = cx + (int) Math.round(Math.cos(ang) * rx);
                int py = cy + (int) Math.round(Math.sin(ang) * ry);
                g.fill(px - 2, py - 1, px + 2, py + 2, Theme.withAlpha(col, alpha * aMul));
            }
        }

        // Gravitational lensing ring
        for (int ring = 0; ring < 2; ring++) {
            float lr = bhR + 3 + ring * 2.5f;
            int lCol = ring == 0 ? 0xFFFFFBEB : 0xFFA855F7;
            for (int k = 0; k < 36; k++) {
                double ang = Math.PI * 2.0 * k / 36.0;
                int px = cx + (int) Math.round(Math.cos(ang) * lr);
                int py = cy + (int) Math.round(Math.sin(ang) * lr * 0.96f);
                g.fill(px - 1, py - 1, px + 2, py + 2, Theme.withAlpha(lCol, alpha * (0.88f - ring * 0.25f)));
            }
        }

        // Pitch-black event horizon void
        for (int dy = -bhR; dy <= bhR; dy += 2) {
            int hw = (int) Math.round(Math.sqrt(Math.max(0.0, bhR * bhR - dy * dy)));
            g.fill(cx - hw, cy + dy, cx + hw + 1, cy + dy + 2, Theme.withAlpha(0xFF010105, alpha));
        }

        // Front accretion disk wrapping over the black hole
        for (int band = 2; band >= 0; band--) {
            float rx = bhR * (1.65f + band * 0.44f);
            float ry = bhR * (0.32f + band * 0.14f);
            int col = band == 0 ? 0xFFFFFFFF : (band == 1 ? 0xFFFEF08A : 0xFFFB923C);
            float aMul = band == 0 ? 0.95f : (band == 1 ? 0.85f : 0.65f);
            for (int k = 0; k <= 36; k++) {
                double ang = Math.PI * k / 36.0;
                int px = cx + (int) Math.round(Math.cos(ang) * rx);
                int py = cy + (int) Math.round(Math.sin(ang) * ry);
                g.fill(px - 2, py - 1, px + 2, py + 2, Theme.withAlpha(col, alpha * aMul));
            }
        }

        // BLACK HOLE EXPLOSION (dark singularity rupture, relativistic violet/cyan shockwaves, accretion shards)
        if (collapse > 0.005f) {
            float boom = collapse; // 0..1
            float inv = 1f - boom;
            float maxBlast = (float) Math.hypot(sw, sh) * 0.62f;

            // 1. Subtle deep-violet gravitational pulse (NO blinding white full-screen flash)
            if (boom < 0.30f) {
                float pl = 1f - (boom / 0.30f);
                g.fill(0, 0, sw, sh, Theme.withAlpha(0xFF1A0633, pl * pl * 0.42f));
            }

            // 2. Dark expanding void-core with thin glowing horizon rim (black hole bursting open)
            int voidR = (int) Math.round(10 + Math.pow(boom, 0.58) * 64f);
            float voidA = inv * 0.92f;
            for (int dy = -voidR; dy <= voidR; dy += 4) {
                int hw = (int) Math.round(Math.sqrt(Math.max(0.0, voidR * voidR - dy * dy)) * 1.06);
                g.fill(cx - hw, cy + dy, cx + hw, cy + dy + 4, Theme.withAlpha(0xFF020108, voidA * 0.88f));
            }
            // Razor-thin glowing rupture rim around the dark core
            for (int k = 0; k < 40; k++) {
                double ang = Math.PI * 2.0 * k / 40.0 + boom * 0.6;
                int px = cx + (int) Math.round(Math.cos(ang) * (voidR * 1.06));
                int py = cy + (int) Math.round(Math.sin(ang) * voidR);
                int rimCol = (k % 3 == 0) ? 0xFF38BDF8 : (k % 3 == 1 ? 0xFFC084FC : 0xFFF59E0B);
                g.fill(px - 2, py - 2, px + 2, py + 2, Theme.withAlpha(rimCol, inv * 0.85f));
            }

            // Compact centered rupture glint right as it breaks (subtle, not screen-blinding)
            if (boom < 0.18f) {
                float gl = 1f - (boom / 0.18f);
                int gr = Math.round(6 + gl * 18f);
                g.fill(cx - gr, cy - 2, cx + gr, cy + 2, Theme.withAlpha(0xFFE9D5FF, gl * 0.55f));
                g.fill(cx - 2, cy - gr, cx + 2, cy + gr, Theme.withAlpha(0xFFBAE6FD, gl * 0.45f));
            }

            // 3. Triple relativistic black-hole shockwave rings (cyan inner, magenta-purple mid, deep violet outer)
            float[] ringSc = {0.52f, 0.78f, 1.06f};
            int[] ringCols = {0xFF38BDF8, 0xFFC084FC, 0xFF7C3AED};
            for (int ri = 0; ri < 3; ri++) {
                float rr = 14f + (float) Math.pow(boom, 0.70) * maxBlast * ringSc[ri];
                float ra = Math.max(0f, inv * (0.88f - ri * 0.16f));
                int sz = ri == 2 ? 4 : 3;
                for (int k = 0; k < 44; k++) {
                    double ang = Math.PI * 2.0 * k / 44.0 + ri * 0.12;
                    int px = cx + (int) Math.round(Math.cos(ang) * rr);
                    int py = cy + (int) Math.round(Math.sin(ang) * rr * 0.68);
                    // Faint dark wake behind shockwave for spacetime ripple look
                    int wx = cx + (int) Math.round(Math.cos(ang) * (rr - 6f));
                    int wy = cy + (int) Math.round(Math.sin(ang) * (rr - 6f) * 0.68);
                    g.fill(wx - 2, wy - 2, wx + 2, wy + 2, Theme.withAlpha(0xFF0A0318, ra * 0.55f));
                    g.fill(px - sz, py - sz, px + sz, py + sz, Theme.withAlpha(ringCols[ri], ra));
                }
            }

            // 4. 28 shattered event-horizon & accretion shards blasting outward
            for (int i = 0; i < 28; i++) {
                double ang = i * (Math.PI * 2.0 / 28.0) + (i % 3) * 0.06;
                float spd = (i % 3 == 0) ? 1.12f : (i % 3 == 1 ? 0.86f : 0.60f);
                float dist = 14f + (float) Math.pow(boom, 0.66) * maxBlast * spd;
                int trailCol = (i % 4 == 0) ? 0xFFF59E0B : (i % 4 == 1 ? 0xFF38BDF8 : (i % 4 == 2 ? 0xFFC084FC : 0xFF7C3AED));
                for (int s = 0; s < 4; s++) {
                    float td = Math.max(0f, dist - s * 9f);
                    int px = cx + (int) Math.round(Math.cos(ang) * td);
                    int py = cy + (int) Math.round(Math.sin(ang) * td * 0.72);
                    int sz = s == 0 ? 3 : 2;
                    int sc = (s == 0 && i % 2 == 0) ? 0xFF090314 : trailCol;
                    g.fill(px - sz, py - sz, px + sz, py + sz, Theme.withAlpha(sc, inv * (1f - s * 0.20f) * 0.92f));
                }
            }

            // 5. Tilted horizontal relativistic jet blast along the shattered accretion plane
            float jetW = 24f + (float) Math.pow(boom, 0.60) * sw * 0.46f;
            float jetA = inv * 0.70f;
            g.fill(cx - (int) jetW, cy - 3, cx + (int) jetW, cy + 3, Theme.withAlpha(0xFF7C3AED, jetA * 0.55f));
            g.fill(cx - (int) (jetW * 0.72f), cy - 1, cx + (int) (jetW * 0.72f), cy + 1, Theme.withAlpha(0xFFC084FC, jetA * 0.85f));
            g.fill(cx - (int) (jetW * 0.35f), cy - 1, cx + (int) (jetW * 0.35f), cy + 1, Theme.withAlpha(0xFF38BDF8, jetA));
        }
    }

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
