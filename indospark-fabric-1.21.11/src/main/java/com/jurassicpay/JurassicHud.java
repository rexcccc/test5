package com.jurassicpay;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.math.BigDecimal;
import java.util.List;

/**
 * Heavily themed Raptor Squad Park Profit HUD (full paddock card + compact bar mode),
 * with bolted rivets, amber fossil badge, darkened sparkline w/ T-Rex & Triceratops tip,
 * and integrated animated creature strip (Blue raptor, Echo Pterodactyl, Delta bush dino, Charlie Mosasaurus).
 */
public final class JurassicHud {
    public static final int PROFIT_W = 216, PROFIT_H = 88;
    public static final int COMPACT_W = 196, COMPACT_H = 18;
    public static final int STREAK_W = 216, STREAK_H = 36;
    public static final int TAX_W    = 160, TAX_H    = 34;
    public static final int GIVEAWAY_W = 204, GIVEAWAY_H = 122;
    public static final int BALANCE_W = 172, BALANCE_H = 34;

    // Hunt Streak +1 gain animation state
    private static final long STREAK_GAIN_MS = 900L;
    private static int lastSeenStreak = -1;
    private static long streakGainAtMs = 0L;
    private static boolean streakGainWasBest = false;

    // 5+ Hunt Streak loss cutscene state (5.2s, restores firebox automatically)
    private static final long STREAK_LOSS_MS = 5200L;
    private static long streakLossStartMs = 0L;
    private static String streakLossPlayer = "";

    public static void triggerStreakLossCutscene(String player) {
        if (true) return; // Cutscenes disabled for FPS
        streakLossStartMs = System.currentTimeMillis();
        streakLossPlayer = (player == null || player.isBlank()) ? "someone" : player.trim();
    }

    // Dinosaur strip payment hype reaction (2.2s speed burst + glow + sparks!)
    private static final long DINO_HYPE_MS = 2200L;
    private static long dinoHypeAtMs = 0L;

    // 500M+ outgoing payment cutscene ONLY on the Balance card (per-theme)
    private static final long BALANCE_LOSS_MS = 5000L;
    private static long balanceLossStartMs = 0L;
    private static long balanceDeltaAtMs = 0L;
    private static BigDecimal balanceDeltaAmount = BigDecimal.ZERO;
    private static final long BALANCE_DELTA_MS = 3000L;
    private static final long CROSSHAIR_INTERACT_MS = 380L;
    private static volatile long crosshairInteractMs = 0L;

    public static void triggerBalanceDelta(BigDecimal signedDelta) {
        if (signedDelta == null || signedDelta.signum() == 0) return;
        balanceDeltaAmount = signedDelta;
        balanceDeltaAtMs = System.currentTimeMillis();
    }
    private static String balanceLossPlayer = "";
    private static String balanceLossAmountText = "";

    public static void triggerBalanceLossCutscene(String player, BigDecimal amount) {
        if (true) return; // Cutscenes disabled for FPS
        balanceLossStartMs = System.currentTimeMillis();
        balanceLossPlayer = (player == null || player.isBlank()) ? "someone" : player.trim();
        balanceLossAmountText = (amount != null) ? ("-" + Money.format(amount)) : "";
    }
    private static boolean dinoHypeBig = false;

    public static void triggerDinoHype(boolean big) {
        dinoHypeAtMs = System.currentTimeMillis();
        dinoHypeBig = big;
    }

    public static void triggerStreakGain(boolean newBest) {
        streakGainAtMs = System.currentTimeMillis();
        streakGainWasBest = newBest;
    }

    private JurassicHud() {}

    public static void renderAll(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        JurassicPayConfig cfg = JurassicPayConfig.get();
        ProfitTracker pt = ProfitTracker.get();
        if (cfg.showProfitHud) {
            float ps = cfg.getProfitHudScale();
            if (cfg.compactProfitHud) {
                drawCompactProfitBar(g, mc, cfg.profitHudX, cfg.profitHudY, pt, cfg.taxPercent, ps);
            } else {
                drawProfitCard(g, mc, cfg.profitHudX, cfg.profitHudY, pt, ps);
            }
        }
        if (cfg.showStreakHud) {
            drawStreakCard(g, mc, cfg.streakHudX, cfg.streakHudY, pt, cfg.getStreakHudScale());
        }
        if (cfg.showTaxHud) {
            drawTaxCard(g, mc, cfg.taxHudX, cfg.taxHudY, pt, cfg.taxPercent, cfg.getTaxHudScale());
        }
        if (cfg.showGiveawayHud) {
            drawGiveawayCard(g, mc, cfg.giveawayHudX, cfg.giveawayHudY, cfg.getGiveawayHudScale());
        }
        if (cfg.showBalanceHud) {
            drawBalanceCard(g, mc, cfg.balanceHudX, cfg.balanceHudY, pt, cfg.getBalanceHudScale());
        }

        // Toast notifications (bottom-right)
        List<Notices.NoteView> notes = Notices.active();
        if (!notes.isEmpty()) {
            int sw = mc.getWindow().getGuiScaledWidth();
            int sh = mc.getWindow().getGuiScaledHeight();
            int ny = sh - 28;
            Theme.SquadTheme th = Theme.active();
            for (Notices.NoteView n : notes) {
                int tw = mc.font.width(n.text()) + 16;
                int nx = sw - tw - 10;
                g.fill(nx, ny, nx + tw, ny + 18, Theme.withAlpha(th.bg, n.alpha() * 0.92f));
                g.fill(nx, ny, nx + 3, ny + 18, Theme.withAlpha(n.accentColor(), n.alpha()));
                g.drawString(mc.font, n.text(), nx + 8, ny + 5, Theme.withAlpha(Theme.CREAM_TEXT, n.alpha()), false);
                ny -= 22;
            }
        }
    }

    public static void drawProfitCard(GuiGraphics g, Minecraft mc, int x, int y, ProfitTracker pt, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);

        Theme.SquadTheme th = Theme.active();
        BigDecimal net = pt.getGraphProfit();
        boolean isDown = net.signum() < 0;
        int accent = isDown ? Theme.INGEN_RED : th.accent;
        int valCol = isDown ? Theme.INGEN_RED : th.accentSoft;

        // Drop shadow + base paddock frame
        g.fill(2, 2, PROFIT_W + 2, PROFIT_H + 2, 0x66000000);
        g.fill(0, 0, PROFIT_W, PROFIT_H, th.bg);

        // Subtle corner texture per Raptor Squad theme
        drawCornerTexture(g, th, isDown);

        // Outer border + thick left electric bar
        g.fill(0, 0, PROFIT_W, 1, accent);
        g.fill(0, PROFIT_H - 1, PROFIT_W, PROFIT_H, accent);
        g.fill(0, 0, 1, PROFIT_H, accent);
        g.fill(PROFIT_W - 1, 0, PROFIT_W, PROFIT_H, accent);
        g.fill(0, 3, 4, PROFIT_H - 3, accent);

        // Bolted corner rivets
        int rivet = Theme.mix(th.bg, accent, 0.72f);
        g.fill(6, 4, 8, 6, rivet);
        g.fill(PROFIT_W - 6, 4, PROFIT_W - 4, 6, rivet);
        g.fill(6, PROFIT_H - 6, 8, PROFIT_H - 4, rivet);
        g.fill(PROFIT_W - 6, PROFIT_H - 6, PROFIT_W - 4, PROFIT_H - 4, rivet);

        // Amber fossil mosquito-gem badge
        g.fill(9, 6, 19, 16, Theme.mix(th.bg, accent, 0.22f));
        g.fill(12, 8, 16, 14, Theme.AMBER_GOLD);
        g.fill(13, 10, 15, 12, 0xFF78350F);

        String hdrTitle = th.id + "  •  PARK PROFIT";
        g.drawString(mc.font, hdrTitle, 23, 7, th.accent, false);

        // LIVE / DOWN pill
        String liveTxt = !pt.tracking ? "PAUSED" : (isDown ? "DOWN" : "LIVE");
        int liveCol = !pt.tracking ? Theme.AMBER_GOLD : (isDown ? Theme.INGEN_RED : Theme.JUNGLE_GREEN);
        int pw = mc.font.width(liveTxt) + 12;
        int px = PROFIT_W - pw - 8;

        // Mini stacked "profit today" + today's actual net (starting from $0) right next to PARK PROFIT
        int miniX = 23 + mc.font.width(hdrTitle) + 4;
        int miniAvail = px - 3 - miniX;
        if (miniAvail >= 16) {
            String miniLbl = "profit today";
            float lblScale = Math.min(0.50f, miniAvail / (float) Math.max(1, mc.font.width(miniLbl)));
            g.pose().pushMatrix();
            g.pose().translate(miniX, 5f);
            g.pose().scale(lblScale, lblScale);
            g.drawString(mc.font, miniLbl, 0, 0, Theme.withAlpha(Theme.CREAM_TEXT, 0.62f), false);
            g.pose().popMatrix();

            BigDecimal todayNet = pt.getNetProfit();
            String todayStr = Money.formatSigned(todayNet);
            int todayCol = todayNet.signum() > 0 ? Theme.JUNGLE_GREEN : (todayNet.signum() < 0 ? Theme.INGEN_RED : Theme.CREAM_TEXT);
            float valScale = Math.min(0.58f, miniAvail / (float) Math.max(1, mc.font.width(todayStr)));
            g.pose().pushMatrix();
            g.pose().translate(miniX, 11f);
            g.pose().scale(valScale, valScale);
            g.drawString(mc.font, todayStr, 0, 0, todayCol, false);
            g.pose().popMatrix();
        }
        g.fill(px, 6, px + pw, 16, Theme.mix(th.bg, liveCol, 0.16f));
        g.fill(px + 3, 10, px + 5, 12, liveCol);
        g.drawString(mc.font, liveTxt, px + 8, 7, liveCol, false);

        String mode = JurassicPayConfig.get().profitHudMode;
        if ("Graph Only".equalsIgnoreCase(mode)) {
            // Full-width expanded sparkline graph with net profit overlaid right on the graph
            int gx = 9, gy = 20, gw = PROFIT_W - 17, gh = 42;
            drawMiniSparkline(g, gx, gy, gw, gh, th, accent, isDown);
            String netStr = Money.formatSigned(net);
            int nw = ParkFont.width(mc.font, netStr) + 8;
            g.fill(gx + 3, gy + 3, gx + 3 + nw, gy + 15, Theme.withAlpha(0xFF060A10, 0.72f));
            g.fill(gx + 3, gy + 3, gx + 4, gy + 15, accent);
            g.drawString(mc.font, ParkFont.bold(netStr), gx + 7, gy + 5, valCol, true);
        } else if ("Money Only".equalsIgnoreCase(mode)) {
            // Clean money focus (no sparkline)
            g.drawString(mc.font, ParkFont.bold(Money.formatSigned(net)), 9, 23, valCol, true);
            g.drawString(mc.font, isDown ? "▼ Fence Alert" : "▲ Paddock Active", 9, 36, Theme.mix(th.bg, Theme.CREAM_TEXT, 0.68f), false);
            g.fill(8, 52, PROFIT_W - 8, 53, Theme.mix(th.bg, accent, 0.35f));
            String sIn  = "IN " + Money.format(pt.getReceived().add(pt.getSellTotal()));
            String sOut = "OUT " + Money.format(pt.getSent());
            g.drawString(mc.font, sIn, 9, 56, Theme.JUNGLE_GREEN, false);
            g.drawString(mc.font, sOut, PROFIT_W - 8 - mc.font.width(sOut), 56, Theme.INGEN_RED, false);
        } else {
            // Both: amount + flashy themed sparkline + clean IN / OUT row (S & B removed)
            g.drawString(mc.font, Money.formatSigned(net), 9, 22, valCol, true);
            g.drawString(mc.font, isDown ? "▼ Fence Alert" : "▲ Paddock Active", 9, 34, Theme.mix(th.bg, Theme.CREAM_TEXT, 0.65f), false);
            drawMiniSparkline(g, PROFIT_W - 88, 20, 80, 29, th, accent, isDown);
            g.fill(8, 52, PROFIT_W - 8, 53, Theme.mix(th.bg, accent, 0.35f));
            String sIn  = "IN " + Money.format(pt.getReceived().add(pt.getSellTotal()));
            String sOut = "OUT " + Money.format(pt.getSent());
            g.drawString(mc.font, sIn, 9, 56, Theme.JUNGLE_GREEN, false);
            g.drawString(mc.font, sOut, PROFIT_W - 8 - mc.font.width(sOut), 56, Theme.INGEN_RED, false);
        }

        // Integrated animated bottom creature strip (18px tall)
        int stripY = PROFIT_H - 19;
        g.fill(4, stripY, PROFIT_W - 1, PROFIT_H - 1, th.stripBg);
        g.fill(4, stripY, PROFIT_W - 1, stripY + 1, Theme.mix(th.bg, accent, 0.42f));
        drawThemeCreatureStrip(g, 4, stripY + 1, PROFIT_W - 5, 17, th, false);

        g.pose().popMatrix();
    }

    public static void drawCompactProfitBar(GuiGraphics g, Minecraft mc, int x, int y, ProfitTracker pt, double taxPct, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);

        Theme.SquadTheme th = Theme.active();
        BigDecimal net = pt.getGraphProfit();
        boolean isDown = net.signum() < 0;
        int accent = isDown ? Theme.INGEN_RED : th.accent;
        int gem = isDown ? Theme.INGEN_RED : Theme.JUNGLE_GREEN;

        g.fill(0, 0, COMPACT_W, COMPACT_H, th.bg);
        g.fill(0, 0, COMPACT_W, 1, accent);
        g.fill(0, COMPACT_H - 1, COMPACT_W, COMPACT_H, accent);
        g.fill(0, 0, 1, COMPACT_H, accent);
        g.fill(COMPACT_W - 1, 0, COMPACT_W, COMPACT_H, accent);
        g.fill(5, 6, 10, 11, gem);

        String line = th.id + "  " + Money.formatSigned(net) + " | STR " + pt.streak + "W | TAX " + String.format("%.0f%%", taxPct);
        g.drawString(mc.font, line, 14, 5, isDown ? Theme.INGEN_RED : th.accentSoft, false);

        g.pose().popMatrix();
    }

    public static void drawStreakCard(GuiGraphics g, Minecraft mc, int x, int y, ProfitTracker pt, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);

        Theme.SquadTheme th = Theme.active();
        int cur = pt.streak;
        int best = Math.max(pt.bestStreak, cur);
        boolean isNewBest = cur > 0 && cur >= pt.bestStreak;
        boolean isHot = cur >= 3;
        boolean isApex = cur >= 5;

        long nowMs = System.currentTimeMillis();
        double now = (nowMs % 86_400_000L) / 1000.0;
        if (lastSeenStreak == -1) {
            lastSeenStreak = cur;
        } else if (cur > lastSeenStreak) {
            streakGainAtMs = nowMs;
            streakGainWasBest = isNewBest;
            lastSeenStreak = cur;
        } else if (cur < lastSeenStreak) {
            if (lastSeenStreak >= 5 && cur == 0 && streakLossStartMs <= 0L) {
                triggerStreakLossCutscene(pt.lastPayer);
            }
            lastSeenStreak = cur;
        }

        // Play 5+ streak loss cutscene (firebox comes back automatically after 5.2s)
        long lossElapsed = nowMs - streakLossStartMs;
        if (streakLossStartMs > 0L && lossElapsed >= 0L && lossElapsed < STREAK_LOSS_MS) {
            float lp = lossElapsed / (float) STREAK_LOSS_MS;
            drawStreakLossCutscene(g, mc, th, lp, streakLossPlayer, now);
            g.pose().popMatrix();
            return;
        } else if (streakLossStartMs > 0L && lossElapsed >= STREAK_LOSS_MS) {
            streakLossStartMs = 0L;
        }

        long elapsed = nowMs - streakGainAtMs;
        float gp = (streakGainAtMs > 0L && elapsed >= 0L && elapsed < STREAK_GAIN_MS)
                ? (elapsed / (float) STREAK_GAIN_MS)
                : -1f;
        boolean gaining = gp >= 0f;
        float gFade = gaining ? (1f - gp) : 0f;
        float gFlash = gaining ? (gFade * gFade) : 0f;
        int kickY = gaining ? (int) -Math.round(Math.sin(gp * Math.PI) * 2.0) : 0;

        float pulse = 0.5f + 0.5f * (float) Math.sin(now * (isApex ? 6.0 : 3.2));

        int accent = cur == 0
                ? th.border
                : (isNewBest ? Theme.mix(th.accent, Theme.AMBER_GOLD, 0.45f + 0.35f * pulse) : th.accent);
        if (gaining) {
            accent = Theme.mix(accent, streakGainWasBest ? 0xFFFFF3B0 : 0xFFFFFFFF, gFlash * 0.65f);
        }
        int barCol = cur == 0 ? th.muted : (isApex ? Theme.AMBER_GOLD : (isHot ? Theme.mix(th.accent, Theme.AMBER_GOLD, 0.55f) : th.accent));

        if (kickY != 0) {
            g.pose().translate(0, kickY);
        }

        // Expanding shockwave border ring on +1
        if (gaining) {
            int pad = 1 + Math.round(gp * 6f);
            int ringCol = Theme.withAlpha(streakGainWasBest ? Theme.AMBER_GOLD : th.accentSoft, gFade * 0.72f);
            g.fill(-pad, -pad, STREAK_W + pad, -pad + 1, ringCol);
            g.fill(-pad, STREAK_H + pad - 1, STREAK_W + pad, STREAK_H + pad, ringCol);
            g.fill(-pad, -pad, -pad + 1, STREAK_H + pad, ringCol);
            g.fill(STREAK_W + pad - 1, -pad, STREAK_W + pad, STREAK_H + pad, ringCol);
        }

        // Drop shadow + base paddock frame
        g.fill(2, 2, STREAK_W + 2, STREAK_H + 2, 0x66000000);
        g.fill(0, 0, STREAK_W, STREAK_H, th.bg);

        // Quick inner highlight flash on +1
        if (gaining) {
            int flashCol = Theme.withAlpha(streakGainWasBest ? Theme.AMBER_GOLD : 0xFFFFFFFF, gFlash * 0.28f);
            g.fill(1, 1, STREAK_W - 1, STREAK_H - 1, flashCol);
        }

        // Subtle recessed inner highlight + corner ambient tint
        g.fill(4, 1, STREAK_W - 1, 13, Theme.mix(th.bg, accent, cur == 0 ? 0.06f : 0.11f));

        // Per-theme ambient artwork behind text
        drawStreakThemeFx(g, th, now, cur);

        // Outer border + thick left electric bar
        g.fill(0, 0, STREAK_W, 1, accent);
        g.fill(0, STREAK_H - 1, STREAK_W, STREAK_H, accent);
        g.fill(0, 0, 1, STREAK_H, accent);
        g.fill(STREAK_W - 1, 0, STREAK_W, STREAK_H, accent);
        g.fill(0, 2, 3, STREAK_H - 2, barCol);

        // Animated shimmer sweep along top edge when streak is hot (3+)
        if (isHot) {
            int sweepX = 4 + (int) (((now * 70.0) % (STREAK_W + 24)) - 12);
            int sx1 = Math.max(4, sweepX);
            int sx2 = Math.min(STREAK_W - 1, sweepX + 16);
            if (sx2 > sx1) {
                g.fill(sx1, 0, sx2, 1, Theme.withAlpha(0xFFFFFFFF, 0.55f));
            }
        }

        // Bolted corner rivets (matching Profit HUD)
        int rivet = Theme.mix(th.bg, accent, 0.72f);
        g.fill(5, 3, 7, 5, rivet);
        g.fill(STREAK_W - 5, 3, STREAK_W - 3, 5, rivet);
        g.fill(5, STREAK_H - 5, 7, STREAK_H - 3, rivet);
        g.fill(STREAK_W - 5, STREAK_H - 5, STREAK_W - 3, STREAK_H - 3, rivet);

        // Left icon badge (22x22)
        int bx = 9, by = 7, bs = 22;
        g.fill(bx, by, bx + bs, by + bs, th.sparkBg);
        g.fill(bx, by, bx + bs, by + 1, Theme.mix(th.sparkBg, barCol, 0.7f));
        g.fill(bx, by + bs - 1, bx + bs, by + bs, Theme.mix(th.sparkBg, barCol, 0.7f));
        g.fill(bx, by, bx + 1, by + bs, Theme.mix(th.sparkBg, barCol, 0.7f));
        g.fill(bx + bs - 1, by, bx + bs, by + bs, Theme.mix(th.sparkBg, barCol, 0.7f));
        drawStreakBadgeIcon(g, bx, by, cur, barCol, th, now);

        // Content origin
        int cx = 37;

        // Top row: label + tier pill
        g.drawString(mc.font, "HUNT STREAK", cx, 5, cur == 0 ? th.muted : th.accent, false);

        String bestTxt = isNewBest ? "NEW BEST" : ("BEST " + best);
        int bestCol = isNewBest ? Theme.AMBER_GOLD : th.muted;
        int bpw = mc.font.width(bestTxt) + 8;
        int bpx = STREAK_W - bpw - 8;
        g.fill(bpx, 4, bpx + bpw, 13, Theme.mix(th.bg, bestCol, isNewBest ? 0.22f : 0.12f));
        g.fill(bpx, 4, bpx + bpw, 5, Theme.withAlpha(bestCol, isNewBest ? 0.75f : 0.35f));
        g.drawString(mc.font, bestTxt, bpx + 4, 5, bestCol, false);

        // Middle row: bold hero streak number + unit + status tag
        String numStr = String.valueOf(cur);
        int numY = 15 - (gaining && gp < 0.35f ? (int) Math.round(Math.sin((gp / 0.35f) * Math.PI) * 2.0) : 0);
        int numCol = cur == 0 ? th.muted : (isNewBest ? Theme.AMBER_GOLD : th.accentSoft);
        if (gaining && gp < 0.45f) {
            numCol = Theme.mix(numCol, 0xFFFFFFFF, (1f - gp / 0.45f) * 0.85f);
        }
        g.drawString(mc.font, ParkFont.bold(numStr), cx, numY, numCol, true);
        int nw = ParkFont.width(mc.font, numStr);
        g.drawString(mc.font, cur == 1 ? "WIN" : "WINS", cx + nw + 4, 16, Theme.mix(th.bg, Theme.CREAM_TEXT, 0.72f), false);

        String tier = cur >= 5 ? "APEX" : (cur >= 3 ? "HOT" : (cur >= 1 ? "LIVE" : "COLD"));
        int tierCol = cur >= 5 ? Theme.AMBER_GOLD : (cur >= 3 ? 0xFFFB923C : (cur >= 1 ? Theme.JUNGLE_GREEN : th.muted));
        int tpw = mc.font.width(tier) + 8;
        int tpx = STREAK_W - tpw - 8;
        g.fill(tpx, 15, tpx + tpw, 24, Theme.mix(th.bg, tierCol, 0.18f));
        g.drawString(mc.font, tier, tpx + 4, 16, tierCol, false);

        // Bottom progress bar toward best streak
        int barX = cx;
        int barY = 28;
        int barW = STREAK_W - barX - 8;
        int barH = 3;
        g.fill(barX, barY, barX + barW, barY + barH, th.sparkBg);
        float frac = best <= 0 ? 0f : Math.min(1f, cur / (float) best);
        int fillW = Math.round(barW * frac);
        if (fillW > 0) {
            int fillCol = isNewBest ? Theme.mix(Theme.AMBER_GOLD, 0xFFFFE082, 0.35f * pulse) : barCol;
            g.fill(barX, barY, barX + fillW, barY + barH, fillCol);
            // Bright leading tip pixel
            g.fill(barX + fillW - 1, barY, barX + fillW, barY + barH, 0xFFFFFFFF);
        }

        // Burst sparks from icon badge + floating "+1" pop-up on streak gain
        if (gaining) {
            int sparkCol = streakGainWasBest ? Theme.AMBER_GOLD : th.accentSoft;
            int ocx = bx + bs / 2;
            int ocy = by + bs / 2;
            double[] angles = {0.2, 1.15, 2.25, 3.35, 4.45, 5.45};
            for (int i = 0; i < angles.length; i++) {
                double dist = 8.0 + gp * (14.0 + (i % 2) * 5.0);
                int sx = ocx + (int) Math.round(Math.cos(angles[i]) * dist);
                int sy = ocy + (int) Math.round(Math.sin(angles[i]) * dist);
                int sc = Theme.withAlpha(i % 2 == 0 ? 0xFFFFFFFF : sparkCol, gFade * 0.9f);
                g.fill(sx, sy, sx + 2, sy + 2, sc);
            }

            // Fast shimmer bar racing across top edge
            int raceX = 3 + Math.round(gp * (STREAK_W + 18)) - 14;
            int rx1 = Math.max(3, raceX);
            int rx2 = Math.min(STREAK_W - 1, raceX + 20);
            if (rx2 > rx1) {
                g.fill(rx1, 0, rx2, 2, Theme.withAlpha(0xFFFFFFFF, gFade * 0.85f));
            }

            // Floating "+1" / "+1 BEST!" pop-up rising above card
            String popTxt = streakGainWasBest ? "+1 BEST!" : "+1";
            int popX = STREAK_W - ParkFont.width(mc.font, popTxt) - 8;
            int popY = -5 - Math.round(gp * 11f);
            int popCol = Theme.withAlpha(streakGainWasBest ? Theme.AMBER_GOLD : 0xFFFFFFFF, Math.min(1f, gFade * 1.45f));
            g.drawString(mc.font, ParkFont.bold(popTxt), popX, popY, popCol, true);
        }

        g.pose().popMatrix();
    }

    // Smooth cinematic ellipse helper for organic anatomical dinosaur silhouettes
    private static void fillEllipse(GuiGraphics g, float cx, float cy, float rx, float ry, int col) {
        int y0 = Math.max(1, (int) Math.floor(cy - ry));
        int y1 = Math.min(STREAK_H - 1, (int) Math.ceil(cy + ry));
        for (int y = y0; y <= y1; y++) {
            float ny = (y - cy) / Math.max(0.5f, ry);
            if (Math.abs(ny) > 1f) continue;
            float hw = rx * (float) Math.sqrt(Math.max(0f, 1f - ny * ny));
            int x0 = Math.max(1, Math.round(cx - hw));
            int x1 = Math.min(STREAK_W - 1, Math.round(cx + hw));
            if (x1 > x0) g.fill(x0, y, x1, y + 1, col);
        }
    }

    // Backlit cinematic Jurassic T-Rex silhouette (smooth curves, roaring V-jaw, piercing amber eye, rim light)
    private static void drawCinematicTRex(GuiGraphics g, float hx, float hy, float stompPhase) {
        int body = 0xFF061E11;
        int mid  = 0xFF0E3D22;
        int rim  = 0xFF4ADE80;
        float bob = (float) Math.sin(stompPhase * Math.PI * 2.0) * 1.2f;
        float legA = (float) Math.sin(stompPhase * Math.PI * 2.0) * 3.0f;
        float legB = -legA;

        // Soft emerald backlight glow halo behind predator
        fillEllipse(g, hx + 28f, hy + 12f + bob, 36f, 14f, Theme.withAlpha(0xFF4ADE80, 0.14f));

        // Sweeping thick-to-thin counterbalance tail (smooth tapered segments)
        for (int i = 0; i <= 26; i++) {
            float t = i / 26f;
            float tx = hx + 36f + t * 38f;
            float ty = hy + 12f + bob - (float) Math.sin(t * Math.PI * 0.85) * 3.5f + t * 1.5f;
            float r = (1f - t * 0.85f) * 5.2f + 0.8f;
            fillEllipse(g, tx, ty, r * 1.2f, r, body);
            if (i % 2 == 0) g.fill(Math.max(1, Math.round(tx)), Math.max(1, Math.round(ty - r)), Math.min(STREAK_W - 1, Math.round(tx) + 2), Math.max(2, Math.round(ty - r) + 1), Theme.withAlpha(rim, 0.65f));
        }

        // Muscular bent hind legs (alternating heavy stomp)
        fillEllipse(g, hx + 31f + legB * 0.5f, hy + 16f + bob, 5.5f, 6.2f, body);
        g.fill(Math.max(1, Math.round(hx + 29f + legB)), Math.round(hy + 19f + bob), Math.min(STREAK_W - 1, Math.round(hx + 33f + legB)), STREAK_H - 3, body);
        fillEllipse(g, hx + 26f + legA * 0.5f, hy + 16f + bob, 6.0f, 6.5f, mid);
        g.fill(Math.max(1, Math.round(hx + 24f + legA)), Math.round(hy + 19f + bob), Math.min(STREAK_W - 1, Math.round(hx + 28f + legA)), STREAK_H - 3, mid);
        // Grounded clawed feet
        g.fill(Math.max(1, Math.round(hx + 21f + legA)), STREAK_H - 4, Math.min(STREAK_W - 1, Math.round(hx + 30f + legA)), STREAK_H - 2, body);

        // Powerful hunched torso + S-curve neck
        fillEllipse(g, hx + 28f, hy + 11f + bob, 14f, 7.2f, mid);
        fillEllipse(g, hx + 27f, hy + 9f + bob, 13f, 5.2f, body);
        fillEllipse(g, hx + 16f, hy + 8f + bob, 7.5f, 5.0f, body);
        // Bright top emerald rim light along back & neck
        for (int i = 0; i < 26; i++) {
            float rx = hx + 12f + i;
            float ry = hy + 3.8f + bob + (float) Math.sin(i * 0.14) * 1.4f;
            if (rx >= 1 && rx < STREAK_W - 1 && ry >= 1) {
                g.fill(Math.round(rx), Math.round(ry), Math.round(rx) + 1, Math.round(ry) + 1, Theme.withAlpha(rim, 0.78f));
            }
        }

        // Menacing predator head: angled upper skull + wide roaring V-jaw + crimson maw + fangs
        fillEllipse(g, hx + 7f, hy + 5f + bob, 9.5f, 4.2f, body);
        fillEllipse(g, hx + 1f, hy + 4.5f + bob, 5.2f, 2.8f, body); // snout ridge
        // Top skull rim highlight
        g.fill(Math.max(1, Math.round(hx - 3f)), Math.max(1, Math.round(hy + 1.5f + bob)), Math.min(STREAK_W - 1, Math.round(hx + 14f)), Math.max(2, Math.round(hy + 2.5f + bob)), Theme.withAlpha(rim, 0.85f));
        // Roaring crimson inner mouth
        g.fill(Math.max(1, Math.round(hx - 3f)), Math.round(hy + 7f + bob), Math.min(STREAK_W - 1, Math.round(hx + 10f)), Math.round(hy + 11.5f + bob), 0xFF7F1D1D);
        // Lower hinged jaw snapping open
        fillEllipse(g, hx + 5f, hy + 12.2f + bob, 8.2f, 2.2f, body);
        // Razor white upper & lower fangs
        for (int f = 0; f < 4; f++) {
            int fx = Math.round(hx - 2f + f * 3.0f);
            if (fx >= 1 && fx < STREAK_W - 1) {
                g.fill(fx, Math.round(hy + 7f + bob), fx + 1, Math.round(hy + 9f + bob), 0xFFFFFFFF);
                g.fill(fx + 1, Math.round(hy + 10f + bob), fx + 2, Math.round(hy + 12f + bob), 0xFFE2E8F0);
            }
        }
        // Fierce piercing glowing amber predator eye
        int ex = Math.round(hx + 8f), ey = Math.round(hy + 4.2f + bob);
        if (ex >= 2 && ex < STREAK_W - 2) {
            g.fill(ex - 1, ey - 1, ex + 2, ey + 2, Theme.withAlpha(0xFFF59E0B, 0.45f));
            g.fill(ex, ey, ex + 2, ey + 1, 0xFFFEF08A);
        }
    }

    // Sleek hydrodynamic Jurassic Mosasaurus silhouette (smooth S-curve body, curved flippers, crescent tail fluke)
    private static void drawCinematicMosasaurus(GuiGraphics g, float hx, float hy, double now) {
        int dark  = 0xFF0B3C4B;
        int body  = 0xFF14B8A6;
        int belly = 0xFFCCFBF1;
        int rim   = 0xFF67E8F9;

        // Soft bioluminescent aura halo
        fillEllipse(g, hx + 38f, hy + 9f, 44f, 10f, Theme.withAlpha(0xFF2DD4BF, 0.16f));

        // Long undulating hydrodynamic body tapering smoothly into tail (0..64px)
        for (int i = 0; i <= 30; i++) {
            float t = i / 30f;
            float bx = hx + 10f + t * 58f;
            float wave = (float) Math.sin(now * 6.5 - t * 4.2) * (1.0f + t * 2.4f);
            float by = hy + 9f + wave;
            // Thickest at shoulders (t=0.22), tapers smoothly to thin muscular tail (t=1.0)
            float radY = (t < 0.25f) ? (4.4f + (t / 0.25f) * 2.2f) : (6.6f * (1f - (t - 0.25f) / 0.85f));
            radY = Math.max(1.2f, radY);
            // Dorsal dark slate-teal top
            fillEllipse(g, bx, by - radY * 0.25f, 2.2f, radY * 0.78f, dark);
            // Main turquoise flank
            fillEllipse(g, bx, by, 2.2f, radY * 0.68f, body);
            // Pale ice-mint counter-shaded belly
            if (t < 0.68f) {
                fillEllipse(g, bx, by + radY * 0.45f, 2.0f, Math.max(0.8f, radY * 0.30f), belly);
            }
            // Bright cyan bioluminescent dorsal rim line
            if (i % 2 == 0) {
                int rx = Math.round(bx), ry = Math.round(by - radY * 0.90f);
                if (rx >= 1 && rx < STREAK_W - 1 && ry >= 1) {
                    g.fill(rx, ry, rx + 2, ry + 1, Theme.withAlpha(rim, 0.80f));
                }
            }
        }

        // Tall sweeping crescent shark-like tail fluke at rear
        float tailX = hx + 69f;
        float tailY = hy + 9f + (float) Math.sin(now * 6.5 - 4.2) * 3.4f;
        for (int k = -8; k <= 8; k++) {
            float kn = Math.abs(k) / 8f;
            int fx = Math.round(tailX + kn * 6.5f);
            int fy = Math.round(tailY + k);
            int w = Math.max(1, Math.round((1f - kn * 0.6f) * 3.0f));
            if (fx >= 1 && fx + w < STREAK_W - 1 && fy >= 1 && fy < STREAK_H - 1) {
                g.fill(fx, fy, fx + w, fy + 1, kn > 0.65f ? rim : dark);
            }
        }

        // Swept-back curved hydrofoil front & rear paddle flippers
        for (int f = 0; f < 2; f++) {
            float fx0 = hx + (f == 0 ? 22f : 44f);
            float fy0 = hy + 13f + (float) Math.sin(now * 6.5 - (f == 0 ? 0.9 : 2.3)) * 1.4f;
            float len = f == 0 ? 9f : 6.5f;
            for (int s = 0; s <= (int) len; s++) {
                float u = s / len;
                int px = Math.round(fx0 + u * 6.5f);
                int py = Math.round(fy0 + u * 5.2f);
                int w = Math.max(1, Math.round((1f - u * 0.55f) * 3.2f));
                if (px >= 1 && px + w < STREAK_W - 1 && py >= 1 && py < STREAK_H - 1) {
                    g.fill(px, py, px + w, py + 1, u > 0.72f ? body : dark);
                }
            }
        }

        // Fierce streamlined Mosasaurus skull + snapping jaw + gleaming teeth + yellow eye
        float sy = hy + 9f + (float) Math.sin(now * 6.5) * 1.0f;
        fillEllipse(g, hx + 6f, sy - 1.5f, 8.8f, 3.0f, dark);
        fillEllipse(g, hx + 1f, sy - 1.2f, 5.0f, 1.8f, dark); // tapered snout
        fillEllipse(g, hx + 6f, sy + 2.8f, 7.6f, 1.5f, belly); // lower jaw
        for (int f = 0; f < 4; f++) {
            int fx = Math.round(hx - 2f + f * 2.8f);
            if (fx >= 1 && fx < STREAK_W - 1) {
                g.fill(fx, Math.round(sy + 0.5f), fx + 1, Math.round(sy + 2.0f), 0xFFFFFFFF);
            }
        }
        // Glowing golden predator eye
        int ex = Math.round(hx + 7f), ey = Math.round(sy - 2.2f);
        if (ex >= 2 && ex < STREAK_W - 2) {
            g.fill(ex - 1, ey - 1, ex + 2, ey + 2, Theme.withAlpha(0xFFFBBF24, 0.40f));
            g.fill(ex, ey, ex + 2, ey + 1, 0xFFFEF08A);
        }
    }

    private static void drawStreakLossCutscene(GuiGraphics g, Minecraft mc, Theme.SquadTheme th, float p, String user, double now) {
        int shX = 0, shY = 0;
        if (th == Theme.SquadTheme.BLUE && p >= 0.34f && p <= 0.56f) {
            float amp = 1.6f * (1f - Math.min(1f, Math.abs(p - 0.40f) * 5f));
            shX = (int) Math.round(Math.sin(now * 68.0) * amp);
            shY = (int) Math.round(Math.cos(now * 58.0) * amp);
        } else if (th == Theme.SquadTheme.DELTA && p <= 0.54f) {
            // Heavy rhythmic stomp micro-shake as the T-Rex walks over!
            float stomp = (float) Math.abs(Math.sin(p * Math.PI * 6.0));
            if (stomp < 0.25f) {
                shY = 1;
                shX = (int) Math.round(Math.sin(now * 55.0) * 0.8);
            }
        } else if (th == Theme.SquadTheme.CHARLIE && p >= 0.46f && p <= 0.64f) {
            shX = (int) Math.round(Math.sin(now * 62.0) * 0.9);
            shY = (int) Math.round(Math.cos(now * 50.0) * 0.8);
        }
        g.pose().pushMatrix();
        g.pose().translate(shX, shY);

        // Dark cinematic gradient backdrop
        g.fill(2, 2, STREAK_W + 2, STREAK_H + 2, 0x99000000);
        int topCol = switch (th) {
            case BLUE -> 0xF8060B18;
            case ECHO -> 0xF8070314;
            case DELTA -> 0xF805140D;
            case CHARLIE -> 0xF8031119;
        };
        int botCol = switch (th) {
            case BLUE -> 0xF8220E10;
            case ECHO -> 0xF81B0928;
            case DELTA -> 0xF816220B;
            case CHARLIE -> 0xF8073242;
        };
        for (int row = 0; row < STREAK_H; row++) {
            float t = row / (float) Math.max(1, STREAK_H - 1);
            g.fill(0, row, STREAK_W, row + 1, Theme.mix(topCol, botCol, t));
        }

        int fxBox = 6, fyBox = 6, fSize = 24;
        int borderCol;
        int txtCol;
        String msg;
        switch (th) {
            case BLUE -> {
                // VELO: smooth plasma meteor crashing RIGHT -> LEFT directly into the firebox
                borderCol = (p >= 0.34f && p <= 0.58f) ? 0xFFFEF08A : 0xFFF97316;
                txtCol = 0xFFFEF08A;
                int targetX = fxBox + fSize / 2;
                int targetY = fyBox + fSize / 2;
                // Subtle diagonal speed-lines
                for (int i = 0; i < 6; i++) {
                    int ly = 5 + i * 5;
                    int lx = 36 + ((int) (now * 110 + i * 33) % (STREAK_W - 44));
                    g.fill(Math.max(2, lx - 14), ly, Math.min(STREAK_W - 2, lx), ly + 1, Theme.withAlpha(0xFF38BDF8, 0.25f));
                }
                if (p < 0.42f) {
                    drawMiniFirebox(g, fxBox, fyBox, fSize, now, 0xFFF97316, th.sparkBg);
                }
                float mt = Math.min(1f, p / 0.38f);
                float hx = (STREAK_W - 6) - mt * ((STREAK_W - 6) - targetX);
                float hy = 4f + mt * (targetY - 4f);
                int steps = 64;
                for (int s = steps; s >= 0; s--) {
                    float f = s / (float) steps;
                    int tx = Math.round(hx + f * 72f);
                    int ty = Math.round(hy - f * 12f);
                    if (tx >= 1 && tx < STREAK_W - 1 && ty >= 1 && ty < STREAK_H - 1) {
                        float alpha = (1f - f) * (p < 0.38f ? 1f : Math.max(0.22f, 1f - (p - 0.38f) * 1.25f));
                        int hRad = Math.max(1, Math.round((1f - f) * 3f));
                        g.fill(Math.max(1, tx - 1), Math.max(1, ty - hRad), Math.min(STREAK_W - 1, tx + 1), Math.min(STREAK_H - 1, ty + hRad + 1),
                                Theme.withAlpha(f < 0.35f ? 0xFFF97316 : 0xFF38BDF8, alpha * 0.28f));
                        g.fill(tx, ty, Math.min(STREAK_W - 1, tx + 1), Math.min(STREAK_H - 1, ty + 1),
                                Theme.withAlpha(f < 0.25f ? 0xFFFFFBEB : (f < 0.55f ? 0xFFFEF08A : 0xFFFB923C), alpha * 0.96f));
                    }
                }
                if (p < 0.38f) {
                    int mxi = Math.round(hx), myi = Math.round(hy);
                    g.fill(Math.max(1, mxi - 4), Math.max(1, myi - 4), Math.min(STREAK_W - 1, mxi + 4), Math.min(STREAK_H - 1, myi + 4), Theme.withAlpha(0xFFF97316, 0.55f));
                    g.fill(Math.max(1, mxi - 2), Math.max(1, myi - 2), Math.min(STREAK_W - 1, mxi + 2), Math.min(STREAK_H - 1, myi + 2), 0xFFFFFBEB);
                } else {
                    float et = (p - 0.38f) / 0.62f;
                    // Twin concentric impact shockwaves
                    for (int ring = 0; ring < 2; ring++) {
                        float rt = et - ring * 0.10f;
                        if (rt > 0f && rt < 0.85f) {
                            float ra = (1f - rt / 0.85f) * (ring == 0 ? 0.92f : 0.55f);
                            float rx = rt * 112f, ry = rt * 26f;
                            for (int k = 0; k <= 34; k++) {
                                double a = Math.PI * 2.0 * k / 34.0;
                                int sx = targetX + (int) Math.round(Math.cos(a) * rx);
                                int sy = targetY + (int) Math.round(Math.sin(a) * ry);
                                if (sx >= 1 && sx < STREAK_W - 1 && sy >= 1 && sy < STREAK_H - 1) {
                                    g.fill(sx, sy, sx + 1, sy + 1, Theme.withAlpha(ring == 0 ? 0xFFFEF08A : 0xFF38BDF8, ra));
                                }
                            }
                        }
                    }
                    for (int i = 0; i < 18; i++) {
                        double a = -0.95 + (1.9 * i / 17.0);
                        int sx = Math.max(2, Math.min(STREAK_W - 2, targetX + (int) Math.round(Math.cos(a) * et * (46 + (i % 4) * 18))));
                        int sy = Math.max(2, Math.min(STREAK_H - 2, targetY + (int) Math.round(Math.sin(a) * et * 20)));
                        g.fill(sx, sy, sx + 1, sy + 1, Theme.withAlpha(i % 2 == 0 ? 0xFFFEF08A : 0xFF38BDF8, Math.max(0.15f, 1f - et * 0.82f)));
                    }
                }
                msg = user + " exterminated the winstreak.";
            }
            case ECHO -> {
                // STAR REVAMPED: Cosmic spiral vortex + supernova burst into tilted Saturn w/ payer's face!
                boolean impacted = p >= 0.68f;
                borderCol = (p >= 0.64f && p <= 0.80f) ? 0xFFFEF08A : 0xFFFB923C;
                txtCol = 0xFFFED7AA;
                int ppx = STREAK_W - 26, ppy = STREAK_H / 2;

                // Layered violet-amber cosmic nebula haze across card
                for (int dy = -16; dy <= 16; dy++) {
                    float ny = dy / 16f;
                    int hw = Math.round((float) Math.sqrt(Math.max(0f, 1f - ny * ny)) * 54f);
                    g.fill(Math.max(1, ppx - hw), ppy + dy, Math.min(STREAK_W - 1, ppx + hw), ppy + dy + 1,
                            Theme.withAlpha(0xFF581C87, (1f - Math.abs(ny)) * 0.24f));
                    int hw2 = Math.round((float) Math.sqrt(Math.max(0f, 1f - ny * ny)) * 32f);
                    g.fill(Math.max(1, ppx - hw2), ppy + dy, Math.min(STREAK_W - 1, ppx + hw2), ppy + dy + 1,
                            Theme.withAlpha(0xFFEA580C, (1f - Math.abs(ny)) * 0.20f));
                }

                // Twinkling cross-glint stars + distant dust dots
                int[][] st = {{24, 6}, {46, 28}, {68, 8}, {94, 29}, {116, 6}, {136, 27}, {154, 7}, {168, 30}};
                for (int i = 0; i < st.length; i++) {
                    float tw = 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(now * 3.8 + i * 1.5));
                    int sc = (i % 3 == 0) ? 0xFFFEF08A : 0xFFFFFFFF;
                    g.fill(st[i][0], st[i][1], st[i][0] + 1, st[i][1] + 1, Theme.withAlpha(sc, tw * 0.92f));
                    if (i % 3 == 0 && tw > 0.65f) {
                        g.fill(st[i][0] - 1, st[i][1], st[i][0] + 2, st[i][1] + 1, Theme.withAlpha(sc, tw * 0.42f));
                        g.fill(st[i][0], st[i][1] - 1, st[i][0] + 1, st[i][1] + 2, Theme.withAlpha(sc, tw * 0.42f));
                    }
                }

                // Tilted Saturn BACK ring (sweeping behind planet head)
                for (int k = 0; k <= 28; k++) {
                    double a = Math.PI + (Math.PI * k / 28.0);
                    double lx = Math.cos(a) * 19.0;
                    double ly = Math.sin(a) * 5.2;
                    int rx = ppx + (int) Math.round(lx * 0.92 - ly * 0.39);
                    int ry = ppy + (int) Math.round(lx * 0.39 + ly * 0.92);
                    g.fill(rx, ry, rx + 2, ry + 1, Theme.withAlpha(0xFFD97706, 0.72f));
                    g.fill(rx, ry - 1, rx + 1, ry, Theme.withAlpha(0xFFFEF08A, 0.55f));
                }

                // Payer's Minecraft face inside Saturn with glowing solar rim
                g.fill(ppx - 10, ppy - 10, ppx + 10, ppy + 10, Theme.withAlpha(0xFFEA580C, 0.45f));
                GiveawayManager.get().drawSkinHead(g, user, ppx - 8, ppy - 8, 2);
                g.fill(ppx - 9, ppy - 9, ppx + 9, ppy - 8, 0xFFFDBA74);
                g.fill(ppx - 9, ppy + 8, ppx + 9, ppy + 9, 0xFFEA580C);
                g.fill(ppx - 9, ppy - 8, ppx - 8, ppy + 8, 0xFFFB923C);
                g.fill(ppx + 8, ppy - 8, ppx + 9, ppy + 8, 0xFFFB923C);

                // Tilted Saturn FRONT ring crossing lower-left to upper-right across face edge
                for (int k = 0; k <= 28; k++) {
                    double a = (Math.PI * k / 28.0);
                    double lx = Math.cos(a) * 19.0;
                    double ly = Math.sin(a) * 5.2;
                    int rx = ppx + (int) Math.round(lx * 0.92 - ly * 0.39);
                    int ry = ppy + (int) Math.round(lx * 0.39 + ly * 0.92);
                    g.fill(rx, ry, rx + 2, ry + 1, Theme.withAlpha(0xFFFEF08A, 0.90f));
                    g.fill(rx, ry + 1, rx + 1, ry + 2, Theme.withAlpha(0xFFFB923C, 0.55f));
                }

                // Swirling gravity pull ribbon + comet fireball zooming into Saturn
                float ft = Math.min(1f, p / 0.68f);
                float easeIn = ft * ft * 0.65f + ft * 0.35f;
                for (int k = 0; k <= 26; k++) {
                    float u = k / 26f;
                    int ax = Math.round(16 + u * (ppx - 16));
                    int ay = (int) Math.round(18 - Math.sin(u * Math.PI * 1.15) * 9.0 * (1f - u * 0.35f));
                    int rc = (u > 0.65f) ? 0xFFA855F7 : 0xFFFDBA74;
                    g.fill(ax, ay, ax + 1, ay + 1, Theme.withAlpha(rc, 0.28f));
                }
                int fx = Math.round(16 + easeIn * (ppx - 16));
                int fy = (int) Math.round(18 - Math.sin(easeIn * Math.PI * 1.15) * 9.0 * (1f - easeIn * 0.35f));
                if (!impacted) {
                    for (int s = 1; s <= 22; s++) {
                        float bt = Math.max(0f, easeIn - s * 0.022f);
                        int tx = Math.round(16 + bt * (ppx - 16));
                        int ty = (int) Math.round(18 - Math.sin(bt * Math.PI * 1.15) * 9.0 * (1f - bt * 0.35f));
                        int col = (s < 5) ? 0xFFFFFBEB : (s < 11 ? 0xFFFEF08A : (s < 17 ? 0xFFFB923C : 0xFFA855F7));
                        float alpha = (1f - s / 23f) * 0.85f;
                        int rad = (s < 6) ? 1 : 0;
                        g.fill(tx - rad, ty - rad, tx + rad + 1, ty + rad + 1, Theme.withAlpha(col, alpha));
                    }
                    int r = Math.max(2, Math.round((1f - ft * 0.42f) * 4.5f));
                    g.fill(fx - r, fy - r, fx + r, fy + r, 0xFFEA580C);
                    g.fill(fx - r + 1, fy - r + 1, fx + r - 1, fy + r - 1, 0xFFFEF08A);
                    g.fill(fx - 1, fy - 1, fx + 1, fy + 1, 0xFFFFFFFF);
                } else {
                    // Supernova shockwave ring + flying starlight sparks!
                    float ip = Math.min(1f, (p - 0.68f) / 0.32f);
                    float ie = 1f - (1f - ip) * (1f - ip);
                    float ifd = (1f - ip);
                    int ringR = 10 + Math.round(ie * 24f);
                    for (int i = 0; i < 28; i++) {
                        double ang = (Math.PI * 2.0 * i) / 28.0;
                        int rx = ppx + (int) Math.round(Math.cos(ang) * ringR);
                        int ry = ppy + (int) Math.round(Math.sin(ang) * (ringR * 0.62));
                        if (rx >= 1 && rx < STREAK_W - 1 && ry >= 1 && ry < STREAK_H - 1) {
                            g.fill(rx, ry, rx + 1, ry + 1, Theme.withAlpha(i % 2 == 0 ? 0xFFFEF08A : 0xFFFB923C, ifd * 0.90f));
                        }
                    }
                    for (int i = 0; i < 8; i++) {
                        double ang = (Math.PI * 2.0 * i) / 8.0 + 0.35;
                        int sx = ppx + (int) Math.round(Math.cos(ang) * (12 + ie * 26f));
                        int sy = ppy + (int) Math.round(Math.sin(ang) * (8 + ie * 12f));
                        if (sx >= 2 && sx < STREAK_W - 2 && sy >= 2 && sy < STREAK_H - 2) {
                            int sc = Theme.withAlpha(i % 2 == 0 ? 0xFFFFFFFF : 0xFFFEF08A, ifd * 0.95f);
                            g.fill(sx - 1, sy, sx + 2, sy + 1, sc);
                            g.fill(sx, sy - 1, sx + 1, sy + 2, sc);
                        }
                    }
                }
                msg = "planet " + user + " absorbed the winstreak.";
            }
            case DELTA -> {
                // OGRE: fire drifts to center, becomes a campfire, then a sculpted clawed dinosaur foot stomps it out!
                boolean crushed = p >= 0.56f;
                borderCol = (p >= 0.52f && p <= 0.68f) ? 0xFFFEF08A : 0xFF4ADE80;
                txtCol = 0xFFDCFCE7;
                // Forest twilight floor & subtle distant pine silhouettes
                int[] pines = {18, 42, 62, 158, 178, 198};
                for (int px : pines) {
                    int h = (px == 42 || px == 178) ? 18 : 13;
                    for (int row = 0; row < h; row++) {
                        int hw = Math.max(1, (row * 5) / h);
                        g.fill(px - hw, STREAK_H - 3 - h + row, px + hw + 1, STREAK_H - 2 - h + row,
                                (row % 3 == 0) ? 0xFF071F14 : 0xFF0C2E1C);
                    }
                }
                // Textured forest soil ground
                g.fill(1, STREAK_H - 4, STREAK_W - 1, STREAK_H - 1, 0xFF052211);
                g.fill(1, STREAK_H - 4, STREAK_W - 1, STREAK_H - 3, 0xFF0F3D22);

                int midX = STREAK_W / 2;
                int groundY = STREAK_H - 4;
                // Phase 1: fire drifts from left badge (18,18) to center campfire (108, 28)
                float driftT = Math.min(1f, p / 0.36f);
                int fireX = Math.round(18 + driftT * (midX - 18));
                int fireY = (int) Math.round(18 + driftT * (groundY - 5 - 18) - Math.sin(driftT * Math.PI) * 5.0);

                // Warm glowing campfire light pool
                if (p >= 0.22f && !crushed) {
                    float glow = Math.min(1f, (p - 0.22f) / 0.16f);
                    for (int r = 38; r >= 6; r -= 6) {
                        g.fill(midX - r, Math.max(2, groundY - r / 2), midX + r, groundY,
                                Theme.withAlpha(0xFFEA580C, glow * (1f - r / 44f) * 0.20f));
                    }
                    // Crossed campfire logs
                    g.fill(midX - 11, groundY - 2, midX + 11, groundY + 1, 0xFF5C2E14);
                    g.fill(midX - 9, groundY - 4, midX + 9, groundY - 2, 0xFF78350F);
                    g.fill(midX - 6, groundY - 1, midX + 6, groundY + 1, 0xFF451A03);
                    g.fill(midX - 4, groundY - 3, midX + 4, groundY - 2, Theme.withAlpha(0xFFFB923C, 0.55f));
                }

                // Burning flame (drifting then sitting on campfire logs until stomped)
                if (!crushed) {
                    int bob = (int) Math.round(Math.sin(now * 11.0) * 1.0);
                    g.fill(fireX - 5, fireY - 4 + bob, fireX + 5, fireY + 5, 0xFFDC2626);
                    g.fill(fireX - 3, fireY - 7 + bob, fireX + 3, fireY + 4, 0xFFF97316);
                    g.fill(fireX - 2, fireY - 3 + bob, fireX + 2, fireY + 4, 0xFFFEF08A);
                }

                // Phase 2: menacing sculpted Jurassic foot with curved ivory talons slams down!
                if (p >= 0.44f) {
                    float slamT = Math.min(1f, (p - 0.44f) / 0.13f);
                    float eased = slamT * slamT;
                    int footBottom = Math.round(-6 + eased * (groundY + 7));
                    int footTop = Math.max(1, footBottom - 30);

                    // Ground shadow tightening as foot drops onto the campfire
                    int shW = Math.round(12 + eased * 18);
                    g.fill(midX - shW, groundY - 1, midX + shW, groundY + 2, Theme.withAlpha(0xFF020604, 0.25f + eased * 0.55f));

                    // Tapered muscular ankle & lower leg sculpted row-by-row
                    int ankleY = Math.max(footTop + 1, footBottom - 9);
                    for (int y = footTop; y < ankleY; y++) {
                        float t = (y - footTop) / (float) Math.max(1, ankleY - footTop);
                        // Wide calf at top, slight taper at ankle, flare into foot bridge
                        float halfW = 13.5f - (float) Math.sin(t * Math.PI * 0.85) * 3.8f + t * 2.5f;
                        int hw = Math.round(halfW);
                        g.fill(midX - hw, y, midX + hw, y + 1, 0xFF071F12);
                        g.fill(midX - hw + 1, y, midX + hw - 2, y + 1, 0xFF0F3D22);
                        g.fill(midX - hw + 2, y, midX + hw - 6, y + 1, 0xFF1A5E35);
                        // Emerald top-left rim light + warm fire-bounce along lower-right before crush
                        g.fill(midX - hw, y, midX - hw + 1, y + 1, 0xFF4ADE80);
                        if (!crushed && y > ankleY - 7) {
                            g.fill(midX - 5, y, midX + 5, y + 1, Theme.withAlpha(0xFFFB923C, 0.16f));
                        }
                        // Reptilian scale-ridge bands
                        if ((y - footTop) % 3 == 0) {
                            g.fill(midX - hw + 2, y, midX + hw - 2, y + 1, Theme.withAlpha(0xFF05180E, 0.55f));
                        }
                    }

                    // Broad metatarsal foot pad bridging into 3 splayed toes
                    int padTop = Math.max(1, footBottom - 10);
                    g.fill(midX - 13, padTop, midX + 13, padTop + 4, 0xFF071F12);
                    g.fill(midX - 11, padTop, midX + 11, padTop + 3, 0xFF14532D);
                    g.fill(midX - 9, padTop, midX + 7, padTop + 2, 0xFF226E40);

                    // 3 splayed, armored toes (left outer, center longest, right outer)
                    int[][] toes = {
                        {midX - 17, 8, -1}, // left toe: tip/start offset, width, direction
                        {midX - 4, 9, 0},   // center toe
                        {midX + 9, 8, 1}    // right toe
                    };
                    for (int[] toe : toes) {
                        int tx = toe[0], tw = toe[1], dir = toe[2];
                        int tTop = Math.max(1, footBottom - (dir == 0 ? 9 : 8));
                        for (int r = 0; r < footBottom - tTop; r++) {
                            float rt = r / (float) Math.max(1, footBottom - tTop);
                            int shift = dir * Math.round(rt * 3.0f);
                            int x0 = tx + shift;
                            int x1 = tx + tw + shift;
                            int y = tTop + r;
                            g.fill(x0, y, x1, y + 1, 0xFF061E11);
                            g.fill(x0 + 1, y, x1 - 1, y + 1, (r % 2 == 0) ? 0xFF1A5E35 : 0xFF124427);
                            // Raised armored scute highlight on top of each toe
                            if (r == 1 || r == 3 || r == 5) {
                                g.fill(x0 + 2, y, x1 - 2, y + 1, 0xFF2D8A52);
                            }
                            if (!crushed && r >= (footBottom - tTop) - 2) {
                                g.fill(x0 + 1, y, x1 - 1, y + 1, Theme.withAlpha(0xFFF97316, 0.35f));
                            }
                        }
                    }

                    // Sculpted curved ivory talons growing seamlessly from each toe tip
                    drawCurvedTalon(g, midX - 16, footBottom - 6, -1, footBottom + 2);
                    drawCurvedTalon(g, midX, footBottom - 6, 0, footBottom + 2);
                    drawCurvedTalon(g, midX + 16, footBottom - 6, 1, footBottom + 2);
                }

                // Impact shockwave, curling smoke puffs & dying sparks blasting sideways when crushed
                if (crushed) {
                    float et = Math.min(1f, (p - 0.56f) / 0.44f);
                    // Ground dust wave expanding outward
                    int waveOff = 18 + Math.round(et * 52);
                    int wAlpha = Math.round((1f - et) * 140);
                    g.fill(Math.max(2, midX - waveOff), groundY - 1, Math.max(2, midX - waveOff + 10), groundY + 1, (wAlpha << 24) | 0xA8A29E);
                    g.fill(Math.min(STREAK_W - 12, midX + waveOff - 10), groundY - 1, Math.min(STREAK_W - 2, midX + waveOff), groundY + 1, (wAlpha << 24) | 0xA8A29E);
                    // Glowing ember bed crushed beneath the toes
                    g.fill(midX - 20, groundY - 1, midX + 20, groundY + 1, Theme.withAlpha(0xFFF97316, (1f - et) * 0.72f));
                    for (int i = 0; i < 10; i++) {
                        int side = (i % 2 == 0) ? -1 : 1;
                        int sx = Math.max(2, Math.min(STREAK_W - 6, midX + side * (16 + Math.round(et * (14 + (i / 2) * 11)))));
                        int sy = Math.max(2, groundY - 4 - Math.round(et * (7 + (i % 3) * 5)));
                        g.fill(sx, sy, sx + 5, sy + 3, Theme.withAlpha(i % 3 == 0 ? 0xFFA8A29E : 0xFF78716C, (1f - et) * 0.55f));
                    }
                    for (int i = 0; i < 14; i++) {
                        int side = (i % 2 == 0) ? -1 : 1;
                        int sx = Math.max(2, Math.min(STREAK_W - 2, midX + side * (18 + Math.round(et * (18 + (i % 5) * 12)))));
                        int sy = Math.max(2, groundY - 3 - Math.round(et * (9 + (i % 4) * 5)));
                        g.fill(sx, sy, sx + 2, sy + 1, Theme.withAlpha(i % 2 == 0 ? 0xFFFEF08A : 0xFFF97316, (1f - et) * 0.92f));
                    }
                }
                msg = "Creature " + user + " extinguished the streak.";
            }
            default -> {
                // GRIM: cinematic deep-ocean abyss with god-rays, layered waves, fiery glow reflection & iron cage plunge!
                borderCol = (p >= 0.44f && p <= 0.66f) ? 0xFFCFFAFE : 0xFF2DD4BF;
                txtCol = 0xFFCFFAFE;
                int midX = STREAK_W / 2;
                int waterY = 19;

                // Stormy twilight sky + diagonal sea mist streaks above waterline
                for (int y = 1; y < waterY; y++) {
                    float st = y / (float) waterY;
                    int skyCol = Theme.mix(0xFF030B12, 0xFF082F3D, st);
                    g.fill(1, y, STREAK_W - 1, y + 1, skyCol);
                }
                for (int i = 0; i < 9; i++) {
                    float rt = (float) ((now * (1.8 + i * 0.2) + i * 0.13) % 1.0);
                    int rx = 12 + ((i * 27) % (STREAK_W - 24)) - Math.round(rt * 10);
                    int ry = 2 + Math.round(rt * (waterY - 4));
                    g.fill(rx, ry, rx + 1, Math.min(waterY, ry + 3), Theme.withAlpha(0xFF99F6E4, 0.18f));
                }

                // Background dark rolling storm swell (higher, steeper waves)
                for (int wx = 1; wx < STREAK_W - 1; wx += 2) {
                    int wy = waterY - 2 + (int) Math.round(Math.sin(now * 3.4 + wx * 0.13 + 1.2) * 3.0);
                    g.fill(wx, wy, Math.min(STREAK_W - 1, wx + 2), STREAK_H - 1, 0xFF031924);
                    if (wy < waterY - 3) {
                        g.fill(wx, wy, Math.min(STREAK_W - 1, wx + 2), wy + 1, Theme.withAlpha(0xFF0E7490, 0.55f));
                    }
                }

                // Stormy sailing ship riding the waves on the left side
                int shipX = 46;
                int shipY = waterY - 2 + (int) Math.round(Math.sin(now * 3.4 + shipX * 0.13 + 1.2) * 2.6);
                drawAbyssSailingShip(g, shipX, shipY, now);

                // Deep vertical abyss gradient (turquoise surface -> pelagic teal -> pitch-black trench)
                for (int y = waterY; y < STREAK_H - 1; y++) {
                    float dt = (y - waterY) / (float) Math.max(1, (STREAK_H - 1) - waterY);
                    int depthCol = dt < 0.45f
                            ? Theme.mix(0xFF0A4A60, 0xFF042230, dt / 0.45f)
                            : Theme.mix(0xFF042230, 0xFF01080E, (dt - 0.45f) / 0.55f);
                    g.fill(1, y, STREAK_W - 1, y + 1, depthCol);
                }

                // Volumetric slanting abyssal god-rays penetrating down into the trench
                int[] rayXs = {32, 74, 138, 182};
                for (int i = 0; i < rayXs.length; i++) {
                    float sway = (float) Math.sin(now * 0.9 + i * 1.4) * 5.0f;
                    for (int y = waterY + 1; y < STREAK_H - 2; y++) {
                        float dt = (y - waterY) / (float) Math.max(1, (STREAK_H - 1) - waterY);
                        int rx = rayXs[i] + Math.round(sway + dt * 10f);
                        int rw = 5 + Math.round(dt * 8f);
                        int a = Math.round((1f - dt * 0.85f) * 52);
                        g.fill(Math.max(2, rx), y, Math.min(STREAK_W - 2, rx + rw), y + 1, (a << 24) | 0x67E8F9);
                    }
                }

                // Distant bioluminescent abyssal motes drifting slowly in the dark trench
                for (int i = 0; i < 8; i++) {
                    float pulse = 0.25f + 0.55f * (0.5f + 0.5f * (float) Math.sin(now * (1.8 + i * 0.4) + i * 2.1));
                    int mx = 14 + ((i * 29) % (STREAK_W - 28)) + (int) Math.round(Math.sin(now * 0.6 + i) * 3.0);
                    int my = waterY + 4 + ((i * 7) % Math.max(2, STREAK_H - waterY - 6));
                    g.fill(mx, my, mx + 1, my + 1, Theme.withAlpha(i % 2 == 0 ? 0xFF2DD4BF : 0xFF99F6E4, pulse * 0.55f));
                }

                // Cage position: suspended above water (0..0.34), chain snaps & cage plunges into abyss (0.34..0.78)
                boolean snapped = p >= 0.34f;
                float dropT = snapped ? Math.min(1f, (p - 0.34f) / 0.44f) : 0f;
                float eased = dropT * dropT;
                int cageW = 26, cageH = 18;
                int cageX = midX - cageW / 2;
                int cageY = 3 + Math.round(eased * 34f);

                // Warm fiery reflection shimmering on the ocean surface while the cage hangs above
                if (cageY + 8 < waterY + 2) {
                    float glow = Math.max(0f, 1f - dropT * 1.4f);
                    for (int r = 24; r >= 4; r -= 5) {
                        g.fill(midX - r, waterY, midX + r, waterY + 2,
                                Theme.withAlpha(0xFFFB923C, glow * (1f - r / 28f) * 0.35f));
                    }
                }

                // Heavy linked iron chain (snaps with metallic sparks at p=0.34)
                if (!snapped) {
                    for (int cy = 1; cy < cageY; cy += 3) {
                        g.fill(midX - 1, cy, midX + 2, Math.min(cageY, cy + 2), 0xFF94A3B8);
                        g.fill(midX, cy, midX + 1, Math.min(cageY, cy + 1), 0xFF334155);
                    }
                } else if (dropT < 0.35f) {
                    g.fill(midX - 1, 1, midX + 2, 4, 0xFF94A3B8);
                    float sp = dropT / 0.35f;
                    g.fill(midX - Math.round(sp * 7), 4 + Math.round(sp * 3), midX - Math.round(sp * 7) + 2, 5 + Math.round(sp * 3),
                            Theme.withAlpha(0xFFFEF08A, 1f - sp));
                    g.fill(midX + Math.round(sp * 7), 4 + Math.round(sp * 2), midX + Math.round(sp * 7) + 2, 5 + Math.round(sp * 2),
                            Theme.withAlpha(0xFFFFFFFF, 1f - sp));
                }

                // Draw reinforced iron cage + trapped flame inside
                if (cageY < STREAK_H - 1) {
                    int cb = Math.min(STREAK_H - 1, cageY + cageH);
                    // Top shackle ring
                    g.fill(midX - 2, Math.max(1, cageY - 2), midX + 2, Math.max(2, cageY), 0xFFCBD5E1);
                    // Fire still burning inside before plunging under
                    if (cageY + 12 < waterY + 2) {
                        int fcx = midX, fcy = cageY + 11;
                        g.fill(fcx - 5, fcy - 4, fcx + 5, fcy + 4, 0xFFDC2626);
                        g.fill(fcx - 3, fcy - 6, fcx + 3, fcy + 3, 0xFFF97316);
                        g.fill(fcx - 1, fcy - 3, fcx + 2, fcy + 3, 0xFFFEF08A);
                    }
                    // Heavy riveted iron barred cage frame
                    int iron = 0xFFCBD5E1;
                    int ironDark = 0xFF475569;
                    g.fill(cageX, cageY, cageX + cageW, cageY + 2, iron);
                    g.fill(cageX + 2, cageY - 1, cageX + cageW - 2, cageY, ironDark); // arched cap
                    g.fill(cageX, Math.max(cageY, cb - 2), cageX + cageW, cb, ironDark);
                    for (int bx = cageX; bx <= cageX + cageW - 2; bx += 6) {
                        g.fill(bx, cageY, bx + 2, cb, iron);
                        g.fill(bx + 1, cageY + 1, bx + 2, cb - 1, ironDark);
                    }
                }

                // Foreground surging current waves (taller, steeper crests with foaming spray)
                for (int wx = 1; wx < STREAK_W - 1; wx += 2) {
                    int wy = waterY + (int) Math.round(Math.sin(now * 5.6 + wx * 0.17) * 2.9 + Math.sin(now * 2.7 + wx * 0.09) * 1.1);
                    wy = Math.max(waterY - 4, Math.min(STREAK_H - 5, wy));
                    g.fill(wx, wy + 2, Math.min(STREAK_W - 1, wx + 2), STREAK_H - 1, Theme.withAlpha(0xFF021622, 0.58f));
                    g.fill(wx, wy, Math.min(STREAK_W - 1, wx + 2), Math.min(STREAK_H - 1, wy + 2), Theme.withAlpha(0xFF0E7490, 0.88f));
                    g.fill(wx, wy, Math.min(STREAK_W - 1, wx + 2), Math.min(STREAK_H - 1, wy + 1), Theme.withAlpha(0xFF67E8F9, 0.94f));
                    // White foaming crest spray on high wave peaks
                    if (wy <= waterY - 2 && ((wx / 2) % 3 == 0)) {
                        g.fill(wx, wy - 1, Math.min(STREAK_W - 1, wx + 1), wy, Theme.withAlpha(0xFFCFFAFE, 0.85f));
                    }
                }

                // Cinematic twin crown splash plume, horizontal foam ring, rising steam & bubble column!
                if (p >= 0.44f) {
                    float st = Math.min(1f, (p - 0.44f) / 0.48f);
                    // Expanding white waterline ripple
                    int ripW = 14 + Math.round(st * 48);
                    g.fill(Math.max(2, midX - ripW), waterY, Math.min(STREAK_W - 2, midX + ripW), waterY + 1,
                            Theme.withAlpha(0xFFCFFAFE, (1f - st) * 0.85f));
                    // Twin V-shaped foam crown arcs + mist droplets
                    for (int i = 0; i < 18; i++) {
                        double ang = -Math.PI * (0.10 + 0.80 * (i / 17.0));
                        int dist = 18 + (i % 3) * 14;
                        int sx = Math.max(2, Math.min(STREAK_W - 2, midX + (int) Math.round(Math.cos(ang) * st * dist)));
                        int sy = Math.max(2, Math.min(waterY + 1, waterY + (int) Math.round(Math.sin(ang) * st * 26 + st * st * 11)));
                        int sz = (i % 2 == 0) ? 2 : 1;
                        g.fill(sx, sy, sx + sz, sy + sz, Theme.withAlpha(i % 2 == 0 ? 0xFFFFFFFF : 0xFF67E8F9, (1f - st * 0.78f) * 0.92f));
                    }
                    // Churning steam wisps drifting up above the splash
                    for (int i = 0; i < 5; i++) {
                        int sx = midX - 12 + i * 6 + Math.round((float) Math.sin(now * 3.0 + i) * 2f);
                        int sy = Math.max(2, waterY - 4 - Math.round(st * (10 + (i % 2) * 5)));
                        g.fill(sx, sy, sx + 4, sy + 2, Theme.withAlpha(0xFFCFFAFE, (1f - st) * 0.35f));
                    }
                    // Dense rising bubble column where the cage disappeared into the trench
                    for (int i = 0; i < 10; i++) {
                        float bt = (float) ((now * (0.75 + i * 0.11) + i * 0.13) % 1.0);
                        int bx = midX - 12 + (i * 3) + (int) Math.round(Math.sin(now * 4.0 + i) * 1.5);
                        int by = Math.max(waterY + 2, STREAK_H - 3 - Math.round(bt * (STREAK_H - waterY - 4)));
                        int bs = (i % 3 == 0) ? 2 : 1;
                        g.fill(bx, by, bx + bs, by + bs, Theme.withAlpha(0xFFCFFAFE, 0.85f * (1f - bt * 0.4f)));
                    }
                }
                msg = "Beast " + user + " has devoured the winstreak";
            }
        }

        // Sleek translucent ribbon behind the user's exact message
        float txtScale = 0.62f;
        int rawW = mc.font.width(msg);
        if (rawW * txtScale > STREAK_W - 12) {
            txtScale = Math.max(0.42f, (STREAK_W - 12f) / Math.max(1, rawW));
        }
        int ty = (STREAK_H - 9) / 2;
        g.fill(4, ty - 2, STREAK_W - 4, ty + 10, 0x7A04060A);
        g.pose().pushMatrix();
        g.pose().translate(STREAK_W / 2f, ty + 1.4f);
        g.pose().scale(txtScale, txtScale);
        g.drawString(mc.font, msg, -rawW / 2, 0, txtCol, true);
        g.pose().popMatrix();

        // Flashing outer cutscene border
        g.fill(0, 0, STREAK_W, 1, borderCol);
        g.fill(0, STREAK_H - 1, STREAK_W, STREAK_H, borderCol);
        g.fill(0, 0, 1, STREAK_H, borderCol);
        g.fill(STREAK_W - 1, 0, STREAK_W, STREAK_H, borderCol);

        // Smooth fade-out back to normal Hunt Streak card (firebox returns!)
        if (p > 0.85f) {
            float fade = (p - 0.85f) / 0.15f;
            g.fill(0, 0, STREAK_W, STREAK_H, Theme.withAlpha(topCol & 0xFFFFFF, fade * 0.85f));
        }
        g.pose().popMatrix();
    }

    /** Draws a sharp, curved, multi-tone ivory dinosaur talon digging downward from (ox, oy). */
    private static void drawCurvedTalon(GuiGraphics g, int ox, int oy, int dir, int tipBottom) {
        int h = Math.max(4, tipBottom - oy);
        for (int r = 0; r < h; r++) {
            float t = r / (float) Math.max(1, h - 1);
            // Graceful sickle curve outward then sharply downward
            int cx = ox + dir * Math.round(t * t * 5.0f);
            int y = oy + r;
            int w = Math.max(1, Math.round((1f - t * 0.82f) * 4.0f));
            int x0 = cx - w / 2;
            if (r == 0) {
                // Dark keratin bone sheath base
                g.fill(x0 - 1, y, x0 + w + 1, y + 1, 0xFF334155);
            } else {
                // Shadow side + bright ivory body + crisp white glint edge
                g.fill(x0, y, x0 + w, y + 1, 0xFF94A3B8);
                g.fill(x0, y, Math.max(x0 + 1, x0 + w - 1), y + 1, (t > 0.65f) ? 0xFFF8FAFC : 0xFFE2E8F0);
                if (w >= 2) {
                    g.fill(x0, y, x0 + 1, y + 1, 0xFFFFFFFF);
                }
            }
        }
    }

    /** Draws a moody silhouetted wooden sailing ship rocking on the stormy abyss waves. */
    private static void drawAbyssSailingShip(GuiGraphics g, int cx, int waterlineY, double now) {
        // Curved timber hull (stern left, bow pointing right)
        g.fill(cx - 12, waterlineY - 4, cx + 11, waterlineY + 2, 0xFF09161E);
        g.fill(cx - 13, waterlineY - 5, cx - 7, waterlineY - 2, 0xFF132A38); // raised stern cabin
        g.fill(cx - 11, waterlineY - 3, cx + 10, waterlineY, 0xFF1E3A4C);    // moonlit deck trim
        // Upturned bow + bowsprit pointing right
        g.fill(cx + 10, waterlineY - 4, cx + 14, waterlineY - 2, 0xFF132A38);
        g.fill(cx + 13, waterlineY - 5, cx + 17, waterlineY - 4, 0xFF334155);
        // Warm stern lantern glow
        g.fill(cx - 13, waterlineY - 4, cx - 12, waterlineY - 3, 0xFFFBBF24);
        // Mainmast (left-center) & foremast (right-center)
        int mainX = cx - 3;
        int foreX = cx + 5;
        g.fill(mainX, waterlineY - 17, mainX + 1, waterlineY - 3, 0xFF334155);
        g.fill(foreX, waterlineY - 14, foreX + 1, waterlineY - 3, 0xFF334155);
        // Fluttering storm pennant at top of mainmast
        int flutter = (int) Math.round(Math.sin(now * 8.0) * 1.0);
        g.fill(mainX + 1, waterlineY - 17, mainX + 5, waterlineY - 16, 0xFF2DD4BF);
        g.fill(mainX + 5, waterlineY - 17 + flutter, mainX + 7, waterlineY - 16 + flutter, 0xFF67E8F9);
        // Billowing curved main sail
        g.fill(mainX - 3, waterlineY - 14, mainX + 4, waterlineY - 6, 0xFF475569);
        g.fill(mainX - 1, waterlineY - 13, mainX + 5, waterlineY - 7, 0xFF94A3B8);
        g.fill(mainX + 4, waterlineY - 13, mainX + 5, waterlineY - 7, 0xFFCCFBF1); // moonlight rim
        // Billowing fore sail
        g.fill(foreX - 2, waterlineY - 12, foreX + 4, waterlineY - 6, 0xFF475569);
        g.fill(foreX, waterlineY - 11, foreX + 5, waterlineY - 7, 0xFF94A3B8);
        g.fill(foreX + 4, waterlineY - 11, foreX + 5, waterlineY - 7, 0xFFCCFBF1);
    }

    private static void drawMiniFirebox(GuiGraphics g, int bx, int by, int bs, double now, int borderCol, int bgCol) {
        g.fill(bx, by, bx + bs, by + bs, bgCol);
        g.fill(bx, by, bx + bs, by + 1, borderCol);
        g.fill(bx, by + bs - 1, bx + bs, by + bs, borderCol);
        g.fill(bx, by, bx + 1, by + bs, borderCol);
        g.fill(bx + bs - 1, by, bx + bs, by + bs, borderCol);
        int bob = (int) Math.round(Math.sin(now * 8.0) * 1.0);
        g.fill(bx + 7, by + 10 + bob, bx + 17, by + 20, 0xFFDC2626);
        g.fill(bx + 9, by + 7 + bob, bx + 15, by + 19, 0xFFF97316);
        g.fill(bx + 10, by + 11 + bob, bx + 14, by + 19, 0xFFFEF08A);
    }

    private static void drawStreakThemeFx(GuiGraphics g, Theme.SquadTheme th, double now, int streak) {
        // Subtle vertical depth gradient so the card never looks flat
        int topTint = Theme.mix(th.bg, th.accent, streak >= 5 ? 0.14f : 0.08f);
        int botTint = Theme.mix(th.bg, th.sparkBg, 0.45f);
        for (int y = 1; y < STREAK_H - 1; y += 2) {
            float t = y / (float) (STREAK_H - 2);
            g.fill(1, y, STREAK_W - 1, Math.min(STREAK_H - 1, y + 2), Theme.mix(topTint, botTint, t));
        }

        switch (th) {
            case BLUE -> {
                // Velo: distant twilight mountain ridge + 3 blazing meteors + faint claw emblem + rising embers
                for (int mx = 36; mx < STREAK_W - 2; mx += 4) {
                    int ridge = STREAK_H - 6 - (int) Math.round(Math.abs(Math.sin(mx * 0.065 + 0.8)) * 6.0);
                    g.fill(mx, ridge, Math.min(STREAK_W - 1, mx + 4), STREAK_H - 1, Theme.withAlpha(0xFF0A2438, 0.65f));
                }
                // Faint raptor triple claw marks tucked on the right
                int claw = Theme.withAlpha(th.accent, 0.18f);
                for (int i = 0; i < 3; i++) {
                    int sx = STREAK_W - 60 + i * 9;
                    g.fill(sx + 4, 4, sx + 6, 12, claw);
                    g.fill(sx + 2, 12, sx + 4, 21, claw);
                    g.fill(sx, 21, sx + 2, 29, claw);
                }
                // 3 streaking meteors with white -> amber -> cyan tapered trails
                for (int i = 0; i < 3; i++) {
                    double period = 2.6 + i * 0.9;
                    double mp = ((now + i * 1.1) % period) / period;
                    if (mp < 0.72) {
                        float t = (float) (mp / 0.72);
                        int startX = 68 + i * 38;
                        int startY = 2 + (i % 2) * 3;
                        int hx = startX + Math.round(t * 44f);
                        int hy = startY + Math.round(t * 25f);
                        for (int k = 5; k >= 1; k--) {
                            int tx = hx - k * 3;
                            int ty = hy - Math.round(k * 1.7f);
                            if (tx >= 36 && tx < STREAK_W - 2 && ty >= 2 && ty < STREAK_H - 2) {
                                float fade = (1f - k / 6f) * (1f - t * 0.3f);
                                int tc = k <= 2 ? Theme.AMBER_GOLD : (k == 3 ? 0xFFF97316 : th.accentSoft);
                                g.fill(tx, ty, Math.min(STREAK_W - 1, tx + 2), Math.min(STREAK_H - 1, ty + 2), Theme.withAlpha(tc, fade * 0.85f));
                            }
                        }
                        if (hx >= 36 && hx < STREAK_W - 3 && hy >= 2 && hy < STREAK_H - 3) {
                            g.fill(hx - 1, hy - 1, hx + 3, hy + 3, Theme.withAlpha(th.accent, 0.42f));
                            g.fill(hx, hy, hx + 2, hy + 2, 0xFFFFFBEB);
                        }
                    }
                }
                // Rising glowing embers
                int emberCount = streak >= 5 ? 6 : 4;
                for (int i = 0; i < emberCount; i++) {
                    float t = (float) ((now * (0.35 + i * 0.07) + i * 0.23) % 1.0);
                    int ex = 42 + ((i * 31) % (STREAK_W - 54)) + (int) Math.round(t * 9.0);
                    int ey = STREAK_H - 4 - (int) Math.round(t * (STREAK_H - 8));
                    int ec = i % 2 == 0 ? Theme.AMBER_GOLD : th.accentSoft;
                    g.fill(ex, ey, ex + 1, ey + 1, Theme.withAlpha(ec, (1f - t) * 0.72f));
                }
            }
            case ECHO -> {
                // Star: warm cosmic nebula + haloed ringed planet + twinkling cross-glint starfield + shooting star
                int pcx = STREAK_W - 62;
                int pcy = 18;
                // Soft nebula glow halo behind the planet
                for (int r = 20; r >= 8; r -= 4) {
                    g.fill(pcx - r, Math.max(2, pcy - r / 2), Math.min(STREAK_W - 2, pcx + r), Math.min(STREAK_H - 2, pcy + r / 2),
                            Theme.withAlpha(0xFFFB923C, (1f - r / 24f) * 0.14f));
                }
                // Back ring
                for (int rx = -13; rx <= 13; rx++) {
                    int ry = pcy - 1 + (int) Math.round(rx * -0.22);
                    if (ry >= 2 && ry < STREAK_H - 2) {
                        g.fill(pcx + rx, ry, pcx + rx + 1, ry + 1, Theme.withAlpha(0xFFFDBA74, 0.35f));
                    }
                }
                // Planet sphere body (crisp layered bands)
                for (int dy = -6; dy <= 6; dy++) {
                    int hw = (int) Math.round(Math.sqrt(Math.max(0.0, 36.0 - dy * dy)));
                    int band = (dy < -1) ? 0xFFFDBA74 : ((dy < 3) ? 0xFFEA580C : 0xFF9A3412);
                    g.fill(pcx - hw, pcy + dy, pcx + hw + 1, pcy + dy + 1, Theme.withAlpha(band, 0.55f));
                }
                // Front ring overlapping planet center
                for (int rx = -13; rx <= 13; rx++) {
                    int ry = pcy + 1 + (int) Math.round(rx * -0.22);
                    if (ry >= 2 && ry < STREAK_H - 2 && Math.abs(rx) <= 13) {
                        g.fill(pcx + rx, ry, pcx + rx + 1, ry + 1, Theme.withAlpha(0xFFFFFBEB, 0.58f));
                    }
                }
                // Twinkling starfield with cross-glints
                int[][] stars = {{44, 6}, {66, 23}, {88, 8}, {110, 22}, {126, 7}, {178, 9}, {192, 24}, {206, 12}};
                for (int i = 0; i < stars.length; i++) {
                    float tw = 0.25f + 0.60f * (0.5f + 0.5f * (float) Math.sin(now * (2.4 + i * 0.5) + i * 1.4));
                    int sx = stars[i][0], sy = stars[i][1];
                    int sc = Theme.withAlpha(i % 3 == 0 ? 0xFFFDBA74 : 0xFFFFFFFF, tw * 0.8f);
                    g.fill(sx, sy, sx + 1, sy + 1, sc);
                    if (i % 3 == 0 && tw > 0.58f) {
                        g.fill(sx - 1, sy, sx + 2, sy + 1, Theme.withAlpha(sc, 0.38f));
                        g.fill(sx, sy - 1, sx + 1, sy + 2, Theme.withAlpha(sc, 0.38f));
                    }
                }
                // Periodic shooting star streaking across upper sky
                float st = (float) ((now * 0.28) % 1.0);
                if (st < 0.38f) {
                    float p = st / 0.38f;
                    int hx = 46 + (int) Math.round(p * 148.0);
                    int hy = 4 + (int) Math.round(p * 13.0);
                    g.fill(hx - 12, hy - 1, hx, hy, Theme.withAlpha(0xFFFDBA74, (1f - p) * 0.36f));
                    g.fill(hx - 6, hy, hx, hy + 1, Theme.withAlpha(0xFFFFFFFF, (1f - p) * 0.72f));
                    g.fill(hx, hy, hx + 2, hy + 1, Theme.withAlpha(0xFFFFFFFF, (1f - p) * 0.95f));
                }
            }
            case DELTA -> {
                // Ogre: layered twilight hills + 4 pine tree silhouettes + overhanging canopy + vines + 6 fireflies
                for (int mx = 36; mx < STREAK_W - 2; mx += 4) {
                    int hill = STREAK_H - 5 - (int) Math.round(Math.sin(mx * 0.055) * 2.5 + 2.5);
                    g.fill(mx, hill, Math.min(STREAK_W - 1, mx + 4), STREAK_H - 1, Theme.withAlpha(0xFF0A2E1B, 0.70f));
                }
                // Pine tree silhouettes along bottom
                int[][] trees = {{54, 14}, {98, 11}, {162, 16}, {188, 13}};
                for (int[] tr : trees) {
                    int px = tr[0], thH = tr[1];
                    for (int row = 0; row < thH; row++) {
                        int hw = Math.max(1, (row * 5) / thH);
                        g.fill(px - hw, STREAK_H - 2 - thH + row, px + hw + 1, STREAK_H - 1 - thH + row,
                                Theme.withAlpha(row % 3 == 0 ? 0xFF072315 : 0xFF0F4026, 0.72f));
                    }
                }
                // Overhanging top-right canopy foliage
                g.fill(STREAK_W - 52, 1, STREAK_W - 2, 5, Theme.withAlpha(0xFF14532D, 0.65f));
                g.fill(STREAK_W - 36, 5, STREAK_W - 2, 9, Theme.withAlpha(0xFF22C55E, 0.34f));
                // Draped swaying vines with leaves
                int[] vineXs = {STREAK_W - 44, STREAK_W - 24, 86};
                int[] vineLens = {15, 11, 8};
                for (int i = 0; i < vineXs.length; i++) {
                    int sway = (int) Math.round(Math.sin(now * 1.9 + i) * 1.2);
                    int vx = vineXs[i] + sway;
                    g.fill(vx, 1, vx + 1, 1 + vineLens[i], Theme.withAlpha(0xFF4ADE80, 0.38f));
                    g.fill(vx - 1, 4 + i * 2, vx + 2, 6 + i * 2, Theme.withAlpha(0xFF86EFAC, 0.30f));
                }
                // 6 warm glowing fireflies drifting smoothly inside bounds
                for (int i = 0; i < 6; i++) {
                    float a = 0.30f + 0.58f * (0.5f + 0.5f * (float) Math.sin(now * (2.2 + i * 0.45) + i * 1.9));
                    double nx = 0.5 + 0.44 * Math.sin(now * (0.45 + i * 0.12) + i * 1.6);
                    double ny = 0.5 + 0.38 * Math.cos(now * (0.62 + i * 0.14) + i * 2.3);
                    int fx = Math.max(40, Math.min(STREAK_W - 5, 40 + (int) Math.round(nx * (STREAK_W - 45))));
                    int fy = Math.max(4, Math.min(STREAK_H - 5, 4 + (int) Math.round(ny * (STREAK_H - 9))));
                    g.fill(fx - 1, fy - 1, fx + 2, fy + 2, Theme.withAlpha(0xFFBEF264, a * 0.28f));
                    g.fill(fx, fy, fx + 1, fy + 1, Theme.withAlpha(0xFFFEF08A, a * 0.92f));
                }
            }
            case CHARLIE -> {
                // Grim: slanting underwater god-rays + dual layered ocean waves + 6 glossy bubbles + plankton motes
                int[] rayXs = {72, 134, 178};
                for (int i = 0; i < rayXs.length; i++) {
                    int sway = (int) Math.round(Math.sin(now * 0.9 + i * 1.5) * 4.0);
                    for (int y = 2; y < STREAK_H - 4; y += 2) {
                        float dt = y / (float) STREAK_H;
                        int rx = rayXs[i] + sway + Math.round(dt * 8f);
                        int rw = 5 + Math.round(dt * 6f);
                        g.fill(Math.max(36, rx), y, Math.min(STREAK_W - 2, rx + rw), Math.min(STREAK_H - 1, y + 2),
                                Theme.withAlpha(0xFF67E8F9, (1f - dt * 0.7f) * 0.10f));
                    }
                }
                // Back dark ocean swell
                for (int wx = 34; wx < STREAK_W - 2; wx += 3) {
                    int wy = STREAK_H - 11 + (int) Math.round(Math.sin(now * 2.4 + wx * 0.11 + 1.3) * 2.0);
                    g.fill(wx, wy, Math.min(STREAK_W - 1, wx + 3), STREAK_H - 1, Theme.withAlpha(0xFF063242, 0.55f));
                }
                // Foreground glowing current wave crest
                for (int wx = 34; wx < STREAK_W - 2; wx += 3) {
                    int wy = STREAK_H - 8 + (int) Math.round(Math.sin(now * 3.4 + wx * 0.15) * 2.2);
                    g.fill(wx, wy, Math.min(STREAK_W - 1, wx + 3), STREAK_H - 1, Theme.withAlpha(0xFF0E7490, 0.44f));
                    g.fill(wx, wy, Math.min(STREAK_W - 1, wx + 3), wy + 1, Theme.withAlpha(0xFF67E8F9, 0.52f));
                }
                // 6 rising glossy lagoon bubbles with white specular glint pixels
                for (int i = 0; i < 6; i++) {
                    float bt = (float) ((now * (0.28 + i * 0.05) + i * 0.18) % 1.0);
                    int bx = 50 + i * 27 + (int) Math.round(Math.sin(now * 2.2 + i) * 2.0);
                    int by = STREAK_H - 5 - (int) Math.round(bt * (STREAK_H - 10));
                    int bs = (i % 2 == 0) ? 3 : 2;
                    float ba = (1f - bt * 0.55f) * 0.65f;
                    g.fill(bx, by, bx + bs, by + bs, Theme.withAlpha(0xFF2DD4BF, ba * 0.35f));
                    g.fill(bx, by, bx + bs, by + 1, Theme.withAlpha(0xFF67E8F9, ba));
                    g.fill(bx, by, bx + 1, by + 1, Theme.withAlpha(0xFFFFFFFF, ba * 0.95f));
                }
                // Tiny bioluminescent plankton motes
                for (int i = 0; i < 4; i++) {
                    float a = 0.25f + 0.55f * (0.5f + 0.5f * (float) Math.sin(now * (2.0 + i * 0.4) + i * 2.1));
                    int px = 62 + i * 38;
                    int py = 8 + (i % 2) * 14;
                    g.fill(px, py, px + 1, py + 1, Theme.withAlpha(0xFF99F6E4, a * 0.72f));
                }
            }
        }
    }

    private static void drawStreakBadgeIcon(GuiGraphics g, int bx, int by, int streak, int col, Theme.SquadTheme th, double now) {
        if (streak == 0) {
            // Dormant raptor triple claw marks
            int c = Theme.mix(th.sparkBg, th.muted, 0.55f);
            for (int i = 0; i < 3; i++) {
                int ox = bx + 5 + i * 5;
                g.fill(ox + 2, by + 5, ox + 4, by + 9, c);
                g.fill(ox + 1, by + 9, ox + 3, by + 13, c);
                g.fill(ox, by + 13, ox + 2, by + 17, c);
            }
            return;
        }
        if (streak < 5) {
            // Active slash marks tinted with theme/amber
            int hi = Theme.mix(col, 0xFFFFFFFF, 0.35f);
            for (int i = 0; i < 3; i++) {
                int ox = bx + 5 + i * 5;
                g.fill(ox + 2, by + 5, ox + 4, by + 9, hi);
                g.fill(ox + 1, by + 9, ox + 3, by + 13, col);
                g.fill(ox, by + 13, ox + 2, by + 17, Theme.mix(col, th.sparkBg, 0.25f));
            }
            return;
        }
        // Apex 5+ streak: animated pixel flame inside badge
        int bob = (int) Math.round(Math.sin(now * 8.0) * 1.0);
        int outer = 0xFFEA580C;
        int mid = Theme.AMBER_GOLD;
        int core = 0xFFFFFBEB;
        g.fill(bx + 7, by + 11, bx + 15, by + 18, outer);
        g.fill(bx + 6, by + 13, bx + 16, by + 17, outer);
        g.fill(bx + 8, by + 8 + bob, bx + 14, by + 15, outer);
        g.fill(bx + 10, by + 5 + bob, bx + 13, by + 9 + bob, mid);
        g.fill(bx + 8, by + 11, bx + 14, by + 17, mid);
        g.fill(bx + 9, by + 13, bx + 13, by + 17, core);
        g.fill(bx + 10, by + 10 + bob, bx + 12, by + 13, core);
    }

    public static void drawTaxCard(GuiGraphics g, Minecraft mc, int x, int y, ProfitTracker pt, double pct, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        Theme.SquadTheme th = Theme.active();
        drawCardFrame(g, 0, 0, TAX_W, TAX_H, Theme.INGEN_RED, th);
        g.drawString(mc.font, "FENCE TAX (" + String.format("%.1f", pct) + "%)", 8, 6, Theme.INGEN_RED, false);
        g.drawString(mc.font, Money.format(pt.getTaxTotal()), 8, 19, Theme.CREAM_TEXT, false);
        g.pose().popMatrix();
    }

    public static void drawBalanceCard(GuiGraphics g, Minecraft mc, int x, int y, ProfitTracker pt, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);

        Theme.SquadTheme th = Theme.active();
        boolean hasBal = pt.hasBalance();
        int accent = hasBal ? th.accent : th.border;
        int valCol = hasBal ? th.accentSoft : th.muted;
        long nowMs = System.currentTimeMillis();
        double now = (nowMs % 86_400_000L) / 1000.0;

        // 500M+ outgoing payment cutscene ONLY on the Balance card (per-theme)
        long lossElapsed = nowMs - balanceLossStartMs;
        if (balanceLossStartMs > 0L && lossElapsed >= 0L && lossElapsed < BALANCE_LOSS_MS) {
            float p = lossElapsed / (float) BALANCE_LOSS_MS;
            drawBalanceLossCutscene(g, mc, th, p, balanceLossPlayer, now);
            g.pose().popMatrix();
            return;
        }

        // Shadow + glossy vertical depth gradient inside paddock frame
        g.fill(2, 2, BALANCE_W + 2, BALANCE_H + 2, 0x72000000);
        int bgTop = Theme.mix(th.bg, accent, hasBal ? 0.16f : 0.06f);
        int bgBot = Theme.mix(th.bg, 0xFF020408, 0.35f);
        for (int row = 0; row < BALANCE_H; row += 2) {
            float gt = row / (float) BALANCE_H;
            g.fill(0, row, BALANCE_W, Math.min(BALANCE_H, row + 2), Theme.mix(bgTop, bgBot, gt));
        }

        // Rich theme-matched miniature animated dioramas inside the Balance card (clamped cleanly)
        switch (th) {
            case BLUE -> {
                // Velo: mini volcanic ridge + erupting lava tip + unsynced meteors + occasional lightning + embers
                int vcx = BALANCE_W - 22;
                int vTop = BALANCE_H - 15;
                // Subtle orange crater glow
                float ep = 0.72f + 0.28f * (float) Math.sin(now * 4.5);
                g.fill(vcx - 9, vTop - 3, vcx + 9, vTop + 3, Theme.withAlpha(0xFFEA580C, 0.18f * ep));
                g.fill(vcx - 5, vTop - 2, vcx + 5, vTop + 2, Theme.withAlpha(0xFFFB923C, 0.24f * ep));
                // Ridge silhouette
                for (int rx = 38; rx < BALANCE_W - 1; rx += 4) {
                    int rh = 4 + (int) Math.round(Math.abs(Math.sin(rx * 0.07 + 0.6)) * 4.0);
                    g.fill(rx, BALANCE_H - rh, Math.min(BALANCE_W - 1, rx + 4), BALANCE_H - 1, Theme.withAlpha(0xFF081421, 0.78f));
                }
                // Volcano cone + lava trickle
                for (int vy = vTop; vy < BALANCE_H - 1; vy++) {
                    float vt = (vy - vTop) / 14f;
                    int hw = 2 + Math.round(vt * 12f);
                    g.fill(Math.max(36, vcx - hw), vy, Math.min(BALANCE_W - 1, vcx + hw), vy + 1, 0xFF09131F);
                    if (vy > vTop + 1 && vy < BALANCE_H - 2) {
                        int lx = vcx + (int) Math.round(Math.sin(vy * 0.6) * 1.6);
                        g.fill(lx, vy, lx + 1, vy + 1, Theme.withAlpha(0xFFF97316, 0.85f * ep));
                    }
                }
                g.fill(vcx - 2, vTop, vcx + 2, vTop + 1, 0xFFFEF08A);

                // Occasional tiny lightning flicker on right-mid sky
                double lph = (now + 0.8) % 3.4;
                if (lph < 0.13) {
                    int lx = 116;
                    int lastX = lx;
                    for (int ly = 2; ly < BALANCE_H - 6; ly += 3) {
                        int nx = lx + (int) Math.round(Math.sin(ly * 0.5 + now * 24.0) * 3.0);
                        g.fill(Math.min(lastX, nx), ly, Math.max(lastX, nx) + 1, Math.min(BALANCE_H - 2, ly + 3), 0xFFE0F2FE);
                        lastX = nx;
                    }
                }

                // 3 unsynced blazing meteors
                double[] mPer = {2.7, 3.9, 3.2};
                double[] mOff = {0.2, 1.85, 0.95};
                int[] mStart = {64, 108, 86};
                for (int i = 0; i < 3; i++) {
                    double mp = ((now + mOff[i]) % mPer[i]) / mPer[i];
                    if (mp < 0.48) {
                        float t = (float) (mp / 0.48);
                        int hx = mStart[i] + Math.round(t * 48f);
                        int hy = 2 + Math.round(t * 28f);
                        for (int s = 6; s >= 1; s--) {
                            int tx = hx - s * 3;
                            int ty = hy - Math.round(s * 1.7f);
                            if (tx >= 36 && tx < BALANCE_W - 2 && ty >= 2 && ty < BALANCE_H - 2) {
                                float fade = (1f - s / 7f) * (1f - t * 0.25f);
                                int tc = s <= 2 ? 0xFFFEF08A : (s <= 4 ? 0xFFF97316 : th.accentSoft);
                                g.fill(tx, ty, Math.min(BALANCE_W - 1, tx + 2), Math.min(BALANCE_H - 1, ty + 2), Theme.withAlpha(tc, fade * 0.85f));
                            }
                        }
                        if (hx >= 36 && hx < BALANCE_W - 3 && hy >= 2 && hy < BALANCE_H - 3) {
                            g.fill(hx - 1, hy - 1, hx + 3, hy + 3, Theme.withAlpha(th.accent, 0.42f));
                            g.fill(hx, hy, hx + 2, hy + 2, 0xFFFFFBEB);
                        }
                    }
                }
                for (int i = 0; i < 5; i++) {
                    float et = (float) ((now * (0.34 + i * 0.08) + i * 0.27) % 1.0);
                    int ex = 42 + (i * 29) % (BALANCE_W - 50);
                    int ey = BALANCE_H - 3 - Math.round(et * (BALANCE_H - 6));
                    g.fill(ex, ey, ex + 1, ey + 1, Theme.withAlpha(i % 2 == 0 ? th.accentSoft : 0xFFFB923C, (1f - et) * 0.72f));
                }
            }
            case ECHO -> {
                // Star: warm nebula halo + 9 cross-glint stars + ringed planet w/ orbiting moon + shooting star
                int ppx = 148, ppy = 20;
                for (int r = 18; r >= 8; r -= 5) {
                    g.fill(Math.max(36, ppx - r - 6), Math.max(2, ppy - r / 2), Math.min(BALANCE_W - 1, ppx + r), Math.min(BALANCE_H - 1, ppy + r / 2),
                            Theme.withAlpha(0xFFEA580C, (1f - r / 22f) * 0.14f));
                }
                int[][] stars = {{44, 6}, {68, 25}, {84, 7}, {102, 27}, {116, 10}, {126, 23}, {154, 6}, {162, 28}, {136, 5}};
                for (int i = 0; i < stars.length; i++) {
                    float tw = 0.25f + 0.70f * (0.5f + 0.5f * (float) Math.sin(now * (2.2 + i * 0.35) + i * 1.4));
                    int sx = stars[i][0], sy = stars[i][1];
                    g.fill(sx, sy, sx + 1, sy + 1, Theme.withAlpha(0xFFFFFFFF, tw * 0.88f));
                    if (i == 2 || i == 6) {
                        g.fill(sx - 1, sy, sx + 2, sy + 1, Theme.withAlpha(th.accentSoft, tw * 0.45f));
                        g.fill(sx, sy - 1, sx + 1, sy + 2, Theme.withAlpha(th.accentSoft, tw * 0.45f));
                    }
                }
                // Back ring + ringed planet
                g.fill(ppx - 14, ppy + 1, ppx - 6, ppy + 3, Theme.withAlpha(th.accentSoft, 0.55f));
                g.fill(ppx - 5, ppy - 6, ppx + 5, ppy + 6, 0xFF9A3412);
                g.fill(ppx - 6, ppy - 5, ppx + 6, ppy + 5, 0xFFEA580C);
                g.fill(ppx - 5, ppy - 4, ppx + 3, ppy + 2, th.accent);
                g.fill(ppx - 4, ppy - 4, ppx + 1, ppy - 1, th.accentSoft);
                g.fill(ppx - 5, ppy, ppx + 5, ppy + 1, Theme.withAlpha(0xFFFED7AA, 0.68f));
                g.fill(ppx + 5, ppy - 2, ppx + 14, ppy, Theme.withAlpha(0xFFFED7AA, 0.85f));
                g.fill(ppx + 1, ppy, ppx + 10, ppy + 2, Theme.withAlpha(th.accentSoft, 0.85f));
                g.fill(ppx - 4, ppy + 2, ppx + 5, ppy + 3, Theme.withAlpha(0xFFFED7AA, 0.78f));
                // Orbiting tiny moon
                int mx = ppx + (int) Math.round(Math.cos(now * 1.4) * 15.0);
                int my = ppy + (int) Math.round(Math.sin(now * 1.4) * 6.0);
                if (mx >= 36 && mx < BALANCE_W - 2 && my >= 2 && my < BALANCE_H - 2) {
                    g.fill(mx, my, mx + 2, my + 2, 0xFFE2E8F0);
                }
                // Periodic shooting star
                double sst = (now * 0.32) % 1.0;
                if (sst < 0.30) {
                    float sp = (float) (sst / 0.30);
                    int shx = 76 + Math.round(sp * 64f);
                    int shy = 3 + Math.round(sp * 16f);
                    g.fill(Math.max(36, shx - 8), shy - 2, Math.min(BALANCE_W - 1, shx), shy, Theme.withAlpha(0xFFFDBA74, (1f - sp) * 0.65f));
                    g.fill(Math.max(36, shx), shy - 1, Math.min(BALANCE_W - 1, shx + 2), shy + 1, Theme.withAlpha(0xFFFFFFFF, (1f - sp) * 0.95f));
                }
            }
            case DELTA -> {
                // Ogre: diagonal sunbeams + 3 miniature swaying tiered pines + wind streak + vines + 6 fireflies
                for (int i = 0; i < 2; i++) {
                    int bx = 88 + i * 42 + (int) Math.round(Math.sin(now * 0.7 + i) * 3.0);
                    for (int sy = 1; sy < BALANCE_H - 1; sy += 3) {
                        float dt = sy / (float) BALANCE_H;
                        int rx = bx + Math.round(dt * 12f);
                        g.fill(rx, sy, Math.min(BALANCE_W - 1, rx + 8), Math.min(BALANCE_H - 1, sy + 3),
                                Theme.withAlpha(0xFFFEF08A, (1f - dt * 0.7f) * 0.09f));
                    }
                }
                g.fill(34, BALANCE_H - 4, BALANCE_W - 1, BALANCE_H - 1, Theme.withAlpha(0xFF052E16, 0.85f));
                // 3 miniature swaying tiered pines on right side
                int[][] mPines = {{124, 18}, {142, 23}, {159, 17}};
                for (int i = 0; i < mPines.length; i++) {
                    int px = mPines[i][0], pH = mPines[i][1];
                    double wind = Math.sin(now * 1.4 + i * 0.9) * 1.8;
                    g.fill(px, BALANCE_H - 10, px + 2, BALANCE_H - 1, 0xFF281A10);
                    for (int row = 0; row < pH; row += 2) {
                        float rf = row / (float) pH;
                        int shift = (int) Math.round((1f - rf) * (1f - rf) * wind);
                        int tierW = ((row % 6 == 0) ? 2 : 0) + Math.max(1, Math.round(rf * 6.5f));
                        int ry = BALANCE_H - 3 - pH + row;
                        if (ry >= 2 && ry < BALANCE_H - 2) {
                            int pCol = (row % 6 == 0) ? 0xFF072817 : 0xFF15803D;
                            g.fill(Math.max(36, px + shift - tierW), ry, Math.min(BALANCE_W - 1, px + shift + tierW + 1), ry + 2, pCol);
                            if (row % 6 == 2 && tierW >= 3) {
                                g.fill(Math.max(36, px + shift - tierW), ry, Math.min(BALANCE_W - 1, px + shift), ry + 1, Theme.withAlpha(0xFF4ADE80, 0.45f));
                            }
                        }
                    }
                }
                // Drifting wind breeze streak
                double wp = (now * 0.35) % 1.0;
                int wx = 38 + (int) Math.round(wp * (BALANCE_W - 56));
                int wy = 11 + (int) Math.round(Math.sin(now * 2.2) * 3.0);
                float wa = (float) Math.sin(wp * Math.PI) * 0.42f;
                g.fill(Math.max(36, wx - 16), wy, Math.min(BALANCE_W - 1, wx), wy + 1, Theme.withAlpha(0xFFDCFCE7, wa));
                // 2 gentle swaying vines
                int v1 = 10 + (int) Math.round(Math.sin(now * 1.4) * 1.5);
                g.fill(116, 1, 117, Math.min(16, 1 + v1), Theme.withAlpha(0xFF22C55E, 0.60f));
                int v2 = 8 + (int) Math.round(Math.sin(now * 1.1 + 1.5) * 1.2);
                g.fill(152, 1, 153, Math.min(14, 1 + v2), Theme.withAlpha(0xFF22C55E, 0.55f));
                // 6 double-halo golden-lime fireflies
                for (int i = 0; i < 6; i++) {
                    double nx = 0.5 + 0.44 * Math.sin(now * (0.48 + i * 0.12) + i * 1.7);
                    double ny = 0.5 + 0.38 * Math.cos(now * (0.62 + i * 0.14) + i * 2.3);
                    int fx = Math.max(38, Math.min(BALANCE_W - 4, 38 + (int) Math.round(nx * (BALANCE_W - 42))));
                    int fy = Math.max(4, Math.min(BALANCE_H - 4, 4 + (int) Math.round(ny * (BALANCE_H - 8))));
                    float pulse = 0.45f + 0.55f * (0.5f + 0.5f * (float) Math.sin(now * (3.0 + i * 0.6) + i));
                    g.fill(fx - 2, fy - 2, fx + 3, fy + 3, Theme.withAlpha(0xFFBEF264, pulse * 0.18f));
                    g.fill(fx, fy, fx + 1, fy + 1, Theme.withAlpha(0xFFFEF9C3, pulse * 0.96f));
                }
            }
            case CHARLIE -> {
                // Grim: underwater god-rays + tiny Minecraft Ocean Monument + coral sprigs + schooling fish + waves + bubbles
                for (int i = 0; i < 3; i++) {
                    int rx0 = 56 + i * 42 + (int) Math.round(Math.sin(now * 0.8 + i * 1.3) * 4.0);
                    for (int ry = 1; ry < BALANCE_H - 1; ry += 3) {
                        float dt = ry / (float) BALANCE_H;
                        int rx = rx0 + Math.round(dt * 8f);
                        g.fill(Math.max(34, rx), ry, Math.min(BALANCE_W - 1, rx + 9), Math.min(BALANCE_H - 1, ry + 3),
                                Theme.withAlpha(0xFF67E8F9, (1f - dt * 0.72f) * 0.12f));
                    }
                }
                // Mini Ocean Monument silhouette on right edge
                int mcx = BALANCE_W - 24, mby = BALANCE_H - 4;
                g.fill(mcx - 14, mby - 5, mcx + 14, mby + 1, Theme.withAlpha(0xFF103F44, 0.88f));
                g.fill(mcx - 10, mby - 10, mcx + 10, mby - 5, Theme.withAlpha(0xFF1F6E6E, 0.88f));
                g.fill(mcx - 6, mby - 14, mcx + 6, mby - 10, Theme.withAlpha(0xFF399A8E, 0.85f));
                g.fill(mcx - 3, mby - 6, mcx + 3, mby + 1, 0xFF04141B); // arched entrance
                float lp = 0.75f + 0.25f * (float) Math.sin(now * 2.4);
                g.fill(mcx - 1, mby - 15, mcx + 1, mby - 13, Theme.withAlpha(0xFFD9FFF8, 0.90f * lp)); // top lantern
                g.fill(mcx - 8, mby - 8, mcx - 6, mby - 6, Theme.withAlpha(0xFFD9FFF8, 0.82f * lp));
                g.fill(mcx + 6, mby - 8, mcx + 8, mby - 6, Theme.withAlpha(0xFFD9FFF8, 0.82f * lp));
                // Tiny colorful coral sprigs on bottom left-mid
                g.fill(48, BALANCE_H - 9, 50, BALANCE_H - 3, Theme.withAlpha(0xFFF472B6, 0.82f));
                g.fill(46, BALANCE_H - 7, 52, BALANCE_H - 5, Theme.withAlpha(0xFFDB2777, 0.82f));
                g.fill(60, BALANCE_H - 7, 62, BALANCE_H - 3, Theme.withAlpha(0xFFFBBF24, 0.82f));
                // 2 tiny fish swimming across
                for (int i = 0; i < 2; i++) {
                    int fx = 38 + (int) (((now * (18.0 + i * 7.0) + i * 52.0) % (BALANCE_W - 46)));
                    int fy = 10 + i * 11 + (int) Math.round(Math.sin(now * 2.6 + i) * 2.0);
                    g.fill(fx, fy, Math.min(BALANCE_W - 1, fx + 5), fy + 2, Theme.withAlpha(0xFF2DD4BF, 0.55f));
                    g.fill(Math.max(36, fx - 2), fy, fx, fy + 2, Theme.withAlpha(0xFF0E7490, 0.55f));
                    g.fill(Math.min(BALANCE_W - 2, fx + 3), fy, Math.min(BALANCE_W - 1, fx + 4), fy + 1, 0xFFCFFAFE);
                }
                // Rolling ocean seabed crest
                for (int wx = 34; wx < BALANCE_W - 2; wx += 4) {
                    int wy = BALANCE_H - 5 + (int) Math.round(Math.sin(now * 2.8 + wx * 0.16) * 1.3);
                    g.fill(wx, wy, Math.min(BALANCE_W - 1, wx + 4), BALANCE_H - 1, Theme.withAlpha(0xFF0E7490, 0.45f));
                    g.fill(wx, wy, Math.min(BALANCE_W - 1, wx + 4), wy + 1, Theme.withAlpha(0xFF67E8F9, 0.65f));
                }
                // 6 glossy bubbles
                for (int i = 0; i < 6; i++) {
                    float bt = (float) ((now * (0.28 + (i % 3) * 0.08) + i * 0.21) % 1.0);
                    int bx = 42 + (i * 21) % (BALANCE_W - 50) + (int) Math.round(Math.sin(now * 2.0 + i) * 1.5);
                    int by = BALANCE_H - 4 - Math.round(bt * (BALANCE_H - 7));
                    int bs = (i % 2 == 0) ? 3 : 2;
                    float ba = (1f - bt * 0.5f) * 0.65f;
                    g.fill(bx, by, Math.min(BALANCE_W - 1, bx + bs), Math.min(BALANCE_H - 1, by + bs), Theme.withAlpha(0xFF2DD4BF, ba * 0.35f));
                    g.fill(bx, by, Math.min(BALANCE_W - 1, bx + 1), Math.min(BALANCE_H - 1, by + 1), Theme.withAlpha(0xFFFFFFFF, ba));
                }
            }
        }

        // Outer border + thick left theme bar
        g.fill(0, 0, BALANCE_W, 1, accent);
        g.fill(0, BALANCE_H - 1, BALANCE_W, BALANCE_H, accent);
        g.fill(0, 0, 1, BALANCE_H, accent);
        g.fill(BALANCE_W - 1, 0, BALANCE_W, BALANCE_H, accent);
        g.fill(0, 2, 3, BALANCE_H - 2, hasBal ? th.accent : th.muted);

        // Theme-matched shimmer sweep along top edge when synced
        if (hasBal) {
            int swX = 4 + (int) (((now * 44.0) % (BALANCE_W + 24)) - 12);
            int s1 = Math.max(4, swX), s2 = Math.min(BALANCE_W - 1, swX + 14);
            if (s2 > s1) g.fill(s1, 0, s2, 1, Theme.withAlpha(0xFFFFFFFF, 0.60f));
        }

        // Riveted corners
        int rivet = Theme.mix(th.bg, accent, 0.72f);
        g.fill(5, 3, 7, 5, rivet);
        g.fill(BALANCE_W - 5, 3, BALANCE_W - 3, 5, rivet);
        g.fill(5, BALANCE_H - 5, 7, BALANCE_H - 3, rivet);
        g.fill(BALANCE_W - 5, BALANCE_H - 5, BALANCE_W - 3, BALANCE_H - 3, rivet);

        // Left 26x22 badge holding exact 24x20 dinosaur head at crisp 1:1 integer pixels
        int bx = 7, by = 6, bw = 26, bh = 22;
        g.fill(bx, by, bx + bw, by + bh, th.sparkBg);
        int rb = Theme.mix(th.sparkBg, accent, 0.75f);
        g.fill(bx, by, bx + bw, by + 1, rb);
        g.fill(bx, by + bh - 1, bx + bw, by + bh, rb);
        g.fill(bx, by, bx + 1, by + bh, rb);
        g.fill(bx + bw - 1, by, bx + bw, by + bh, rb);
        SettingsScreen.drawDinoHeadCrisp(g, bx + 1, by + 1, th);

        // Clean label (no LIVE pill)
        int cx = 39;
        long dElapsed = nowMs - balanceDeltaAtMs;
        boolean showDelta = balanceDeltaAtMs > 0L && dElapsed >= 0L && dElapsed < BALANCE_DELTA_MS && balanceDeltaAmount.signum() != 0;
        g.drawString(mc.font, "BALANCE", cx, showDelta ? 4 : 6, hasBal ? th.accent : th.muted, false);

        // Balance value (shifts up 3px when the small +$/-$ popup appears underneath)
        int valY = showDelta ? 13 : 17;
        if (hasBal) {
            String balTxt = Money.format(pt.getBalance());
            g.drawString(mc.font, ParkFont.bold(balTxt), cx, valY, valCol, true);
        } else {
            g.drawString(mc.font, "Run /bal to sync", cx, valY + 1, th.muted, false);
        }

        // Small +$ / -$ popup directly UNDER the balance number (skipped for 500M+ loss cutscene)
        if (showDelta) {
            float dp = dElapsed / (float) BALANCE_DELTA_MS;
            float fade = dp < 0.72f ? 1f : Math.max(0f, (1f - dp) / 0.28f);
            boolean pos = balanceDeltaAmount.signum() > 0;
            String dTxt = (pos ? "+" : "-") + Money.format(balanceDeltaAmount.abs());
            int dCol = pos ? Theme.JUNGLE_GREEN : Theme.INGEN_RED;
            float ds = 0.72f;
            int dw = Math.round(mc.font.width(dTxt) * ds) + 6;
            int dx = cx;
            int dy = 23;
            g.fill(dx, dy, dx + dw, dy + 8, Theme.withAlpha(0xFF060A10, fade * 0.78f));
            g.fill(dx, dy, dx + 1, dy + 8, Theme.withAlpha(dCol, fade));
            g.pose().pushMatrix();
            g.pose().translate(dx + 3f, dy + 1.2f);
            g.pose().scale(ds, ds);
            g.drawString(mc.font, dTxt, 0, 0, Theme.withAlpha(dCol, fade), true);
            g.pose().popMatrix();
            if (dp < 0.25f) {
                int flashCol = Theme.withAlpha(dCol, (1f - dp / 0.25f) * 0.85f);
                g.fill(0, 0, BALANCE_W, 1, flashCol);
                g.fill(0, BALANCE_H - 1, BALANCE_W, BALANCE_H, flashCol);
            }
        }

        g.pose().popMatrix();
    }

    private static void drawBalanceLossCutscene(GuiGraphics g, Minecraft mc, Theme.SquadTheme th, float p, String user, double now) {
        // Subtle impact micro-shake strictly inside the Balance card
        int shX = 0, shY = 0;
        if ((th == Theme.SquadTheme.BLUE && p >= 0.28f && p <= 0.56f)
                || (th == Theme.SquadTheme.DELTA && p >= 0.26f && p <= 0.44f)
                || (th == Theme.SquadTheme.CHARLIE && p >= 0.08f && p <= 0.88f)) {
            float amp = (th == Theme.SquadTheme.CHARLIE) ? 0.55f : (1.6f * Math.max(0f, 1f - (p - 0.28f) * 3.5f));
            shX = (int) Math.round(Math.sin(now * 66.0) * amp);
            shY = (int) Math.round(Math.cos(now * 56.0) * amp);
        }
        g.pose().pushMatrix();
        g.pose().translate(shX, shY);

        // Deep drop shadow + smooth vertical gradient sky
        g.fill(2, 2, BALANCE_W + 2, BALANCE_H + 2, 0x99000000);
        int topCol = switch (th) {
            case BLUE -> 0xF8060A16;
            case ECHO -> 0xF805020F;
            case DELTA -> 0xF806140E;
            case CHARLIE -> 0xF8030F17;
        };
        int botCol = switch (th) {
            case BLUE -> 0xF81E0E10;
            case ECHO -> 0xF8140622;
            case DELTA -> 0xF8241008;
            case CHARLIE -> 0xF8062B38;
        };
        for (int row = 0; row < BALANCE_H; row++) {
            float t = row / (float) Math.max(1, BALANCE_H - 1);
            g.fill(0, row, BALANCE_W, row + 1, Theme.mix(topCol, botCol, t));
        }

        int borderCol;
        int accentTxt;
        String msg;
        switch (th) {
            case BLUE -> {
                // VELO: smooth continuous plasma meteor streak, rounded crater glow & fine sparks
                float flash = (p >= 0.30f && p <= 0.50f) ? (1f - Math.abs(p - 0.36f) / 0.14f) : 0f;
                borderCol = (flash > 0.25f) ? 0xFFFEF08A : 0xFFF97316;
                accentTxt = 0xFFFEF08A;
                int ix = 88, iy = 26;

                // Soft atmospheric glow ellipse around impact
                for (int dy = -12; dy <= 6; dy++) {
                    int y = iy + dy;
                    if (y < 1 || y >= BALANCE_H - 1) continue;
                    float ny = dy / 12f;
                    int hw = Math.round((float) Math.sqrt(Math.max(0f, 1f - ny * ny)) * 58f);
                    g.fill(Math.max(1, ix - hw), y, Math.min(BALANCE_W - 1, ix + hw), y + 1,
                            Theme.withAlpha(0xFF38BDF8, (1f - Math.abs(ny)) * 0.10f));
                    int hw2 = Math.round(hw * 0.55f);
                    g.fill(Math.max(1, ix - hw2), y, Math.min(BALANCE_W - 1, ix + hw2), y + 1,
                            Theme.withAlpha(0xFFF97316, (1f - Math.abs(ny)) * 0.18f));
                }

                // Smooth 1px-stepped blazing meteor tail (zero blocky squares!)
                float trailT = Math.min(1f, p / 0.34f);
                float hx = 166f - trailT * (166f - ix);
                float hy = -2f + trailT * (iy + 2f);
                int steps = p < 0.34f ? 68 : 48;
                for (int s = steps; s >= 0; s--) {
                    float f = s / (float) steps;
                    int tx = Math.round(hx + f * 66f);
                    int ty = Math.round(hy - f * 29f);
                    if (tx >= 1 && tx < BALANCE_W - 1 && ty >= 1 && ty < BALANCE_H - 1) {
                        float alpha = (1f - f) * (p < 0.34f ? 1f : Math.max(0.25f, 1f - (p - 0.34f) * 1.15f));
                        int halo = Math.max(1, Math.round((1f - f) * 3.5f));
                        g.fill(Math.max(1, tx - 1), Math.max(1, ty - halo), Math.min(BALANCE_W - 1, tx + 1), Math.min(BALANCE_H - 1, ty + halo + 1),
                                Theme.withAlpha(f < 0.35f ? 0xFFF97316 : 0xFF38BDF8, alpha * 0.28f));
                        int core = Math.max(0, Math.round((1f - f) * 1.5f));
                        g.fill(tx, Math.max(1, ty - core), Math.min(BALANCE_W - 1, tx + 1), Math.min(BALANCE_H - 1, ty + core + 1),
                                Theme.withAlpha(f < 0.22f ? 0xFFFFFBEB : (f < 0.52f ? 0xFFFEF08A : 0xFFFB923C), alpha * 0.92f));
                    }
                }

                // Smooth curved crater + concentric wave arcs + fine 1x1 sparks
                if (p >= 0.30f) {
                    float et = (p - 0.30f) / 0.70f;
                    for (int dx = -28; dx <= 28; dx++) {
                        int x = ix + dx;
                        if (x < 1 || x >= BALANCE_W - 1) continue;
                        float norm = Math.abs(dx) / 28f;
                        int h = Math.round((1f - norm * norm) * 6f);
                        if (h > 0) {
                            g.fill(x, BALANCE_H - 1 - h, x + 1, BALANCE_H - 1,
                                    norm < 0.38f ? 0xFFFEF08A : (norm < 0.70f ? 0xFFEA580C : 0xFF450A0A));
                        }
                    }
                    // Smooth elliptical shockwave arc
                    for (int ring = 0; ring < 2; ring++) {
                        float rt = et - ring * 0.10f;
                        if (rt > 0f && rt < 0.80f) {
                            float ra = (1f - rt / 0.80f) * (ring == 0 ? 0.90f : 0.55f);
                            float rx = rt * 82f;
                            float ry = rt * 22f;
                            for (int k = 0; k <= 34; k++) {
                                double a = Math.PI + (Math.PI * k / 34.0);
                                int sx = ix + (int) Math.round(Math.cos(a) * rx);
                                int sy = iy + (int) Math.round(Math.sin(a) * ry);
                                if (sx >= 1 && sx < BALANCE_W - 1 && sy >= 1 && sy < BALANCE_H - 1) {
                                    g.fill(sx, sy, sx + 1, sy + 1, Theme.withAlpha(ring == 0 ? 0xFFFEF08A : 0xFF38BDF8, ra));
                                }
                            }
                        }
                    }
                    // Fine 1x1 sparks blasting outward
                    for (int i = 0; i < 18; i++) {
                        double ang = -Math.PI * (0.06 + 0.88 * (i / 17.0));
                        float sp = 24f + (i % 5) * 14f;
                        int sx = Math.max(2, Math.min(BALANCE_W - 2, ix + (int) Math.round(Math.cos(ang) * et * sp)));
                        int sy = Math.max(2, Math.min(BALANCE_H - 2, iy + (int) Math.round(Math.sin(ang) * et * (22f + (i % 3) * 5f) + et * et * 14f)));
                        float sa = Math.max(0.18f, 1f - et * 0.80f);
                        g.fill(sx, sy, sx + 1, sy + 1, Theme.withAlpha(i % 3 == 0 ? 0xFFFFFBEB : (i % 2 == 0 ? 0xFFF59E0B : 0xFF7DD3FC), sa));
                    }
                    if (flash > 0f) {
                        g.fill(1, 1, BALANCE_W - 1, BALANCE_H - 1, Theme.withAlpha(0xFFFFF7ED, flash * 0.45f));
                    }
                } else {
                    int mxi = Math.round(hx), myi = Math.round(hy);
                    g.fill(Math.max(1, mxi - 3), Math.max(1, myi - 3), Math.min(BALANCE_W - 1, mxi + 3), Math.min(BALANCE_H - 1, myi + 3), Theme.withAlpha(0xFFF97316, 0.55f));
                    g.fill(Math.max(1, mxi - 2), Math.max(1, myi - 2), Math.min(BALANCE_W - 1, mxi + 2), Math.min(BALANCE_H - 1, myi + 2), 0xFFFFFBEB);
                }
                msg = user + " destroyed your balance";
            }
            case ECHO -> {
                // STAR: smooth Interstellar-style blackhole with continuous elliptical disk & circular void
                borderCol = 0xFFFB923C;
                accentTxt = 0xFFFED7AA;
                int cx = BALANCE_W / 2, cy = BALANCE_H / 2;
                float spin = (float) (now * 4.2);

                // Soft nebula glow behind disk
                for (int dy = -14; dy <= 14; dy++) {
                    float ny = dy / 14f;
                    int hw = Math.round((float) Math.sqrt(Math.max(0f, 1f - ny * ny)) * 66f);
                    g.fill(Math.max(1, cx - hw), cy + dy, Math.min(BALANCE_W - 1, cx + hw), cy + dy + 1,
                            Theme.withAlpha(0xFF581C87, (1f - Math.abs(ny)) * 0.22f));
                }

                // Distant subtle twinkling stars
                int[][] bgStars = {{14, 6}, {28, 26}, {46, 8}, {126, 7}, {148, 24}, {162, 10}};
                for (int i = 0; i < bgStars.length; i++) {
                    float tw = 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(now * 3.0 + i * 1.4));
                    g.fill(bgStars[i][0], bgStars[i][1], bgStars[i][0] + 1, bgStars[i][1] + 1, Theme.withAlpha(0xFFFFFFFF, tw * 0.85f));
                }

                // Continuous smooth accretion disk — BACK HALF (sin < 0)
                for (int band = 3; band >= 0; band--) {
                    float rx = 24f + band * 10f;
                    float ry = 4.2f + band * 1.6f;
                    int col = band == 0 ? 0xFFFFFBEB : (band == 1 ? 0xFFFDE68A : (band == 2 ? 0xFFFB923C : 0xFFA855F7));
                    float alpha = band == 0 ? 0.92f : (band == 1 ? 0.78f : (band == 2 ? 0.60f : 0.35f));
                    for (int k = 0; k <= 45; k++) {
                        double a = Math.PI + (Math.PI * k / 45.0);
                        int dx = (int) Math.round(Math.cos(a) * rx);
                        int dy = (int) Math.round(Math.sin(a) * ry);
                        int px = cx + dx, py = cy + dy;
                        if (px >= 1 && px < BALANCE_W - 1 && py >= 1 && py < BALANCE_H - 1) {
                            g.fill(px, py, px + 1, Math.min(BALANCE_H - 1, py + 2), Theme.withAlpha(col, alpha));
                        }
                    }
                }

                // Upper gravitational lensing arc curving over the event horizon
                for (int k = 0; k <= 28; k++) {
                    double a = Math.PI + (Math.PI * k / 28.0);
                    int px = cx + (int) Math.round(Math.cos(a) * 12.5);
                    int py = cy + (int) Math.round(Math.sin(a) * 11.5);
                    g.fill(px, Math.max(1, py), px + 1, Math.min(BALANCE_H - 1, py + 1), Theme.withAlpha(0xFFFDE68A, 0.85f));
                }

                // Two smooth circular planets spiraling inward
                for (int i = 0; i < 2; i++) {
                    float pull = Math.max(0.28f, 1f - ((p * 0.95f + i * 0.45f) % 0.80f));
                    double ang = spin * 0.45 + i * Math.PI + 0.4;
                    int px = Math.max(6, Math.min(BALANCE_W - 6, cx + (int) Math.round(Math.cos(ang) * (72 * pull))));
                    int py = Math.max(5, Math.min(BALANCE_H - 5, cy + (int) Math.round(Math.sin(ang) * (11 * pull))));
                    int r = pull > 0.55f ? 3 : 2;
                    for (int dy = -r; dy <= r; dy++) {
                        int hw = (int) Math.round(Math.sqrt(Math.max(0, r * r - dy * dy)));
                        int pcol = i == 0 ? (dy < 0 ? 0xFF7DD3FC : 0xFF0284C7) : (dy < 0 ? 0xFFFDBA74 : 0xFFEA580C);
                        g.fill(px - hw, py + dy, px + hw + 1, py + dy + 1, pcol);
                    }
                    if (i == 1) {
                        g.fill(px - r - 2, py, px + r + 3, py + 1, Theme.withAlpha(0xFFFDE68A, 0.85f));
                    }
                }

                // Circular glowing photon ring + pitch-black event horizon disc
                for (int dy = -10; dy <= 10; dy++) {
                    int hw = (int) Math.round(Math.sqrt(Math.max(0, 100 - dy * dy)));
                    g.fill(cx - hw, cy + dy, cx + hw + 1, cy + dy + 1, Theme.withAlpha(0xFFFB923C, 0.55f));
                }
                for (int dy = -9; dy <= 9; dy++) {
                    int hw = (int) Math.round(Math.sqrt(Math.max(0, 81 - dy * dy)));
                    g.fill(cx - hw, cy + dy, cx + hw + 1, cy + dy + 1, 0xFFFFFBEB);
                }
                for (int dy = -8; dy <= 8; dy++) {
                    int hw = (int) Math.round(Math.sqrt(Math.max(0, 64 - dy * dy)));
                    g.fill(cx - hw, cy + dy, cx + hw + 1, cy + dy + 1, 0xFF020108);
                }

                // Continuous smooth accretion disk — FRONT HALF (sin >= 0) wrapping across the void
                for (int band = 2; band >= 0; band--) {
                    float rx = 20f + band * 11f;
                    float ry = 3.2f + band * 1.4f;
                    int col = band == 0 ? 0xFFFFFBEB : (band == 1 ? 0xFFFEF08A : 0xFFFB923C);
                    float alpha = band == 0 ? 0.95f : (band == 1 ? 0.85f : 0.65f);
                    for (int k = 0; k <= 45; k++) {
                        double a = (Math.PI * k / 45.0);
                        int px = cx + (int) Math.round(Math.cos(a) * rx);
                        int py = cy + (int) Math.round(Math.sin(a) * ry);
                        if (px >= 1 && px < BALANCE_W - 1 && py >= 1 && py < BALANCE_H - 1) {
                            g.fill(px, py, px + 1, Math.min(BALANCE_H - 1, py + 2), Theme.withAlpha(col, alpha));
                        }
                    }
                }
                msg = "blackhole " + user + " ate your money";
            }
            case DELTA -> {
                // OGRE: moody forest silhouette, crisp falling pine tree, tapered flickering flames & curling smoke
                borderCol = (p > 0.25f) ? 0xFFF97316 : 0xFFEF4444;
                accentTxt = 0xFFFEF08A;

                // Soft warm firelight glow along forest floor
                for (int row = BALANCE_H - 16; row < BALANCE_H; row++) {
                    float t = (row - (BALANCE_H - 16)) / 16f;
                    g.fill(1, row, BALANCE_W - 1, row + 1, Theme.withAlpha(0xFFEA580C, t * t * 0.42f));
                }

                // Distant jagged forest pines across the background
                int[] pineX = {12, 28, 76, 98, 122, 144, 160};
                int[] pineH = {18, 22, 16, 20, 23, 19, 17};
                for (int i = 0; i < pineX.length; i++) {
                    int px = pineX[i], ph = pineH[i];
                    g.fill(px - 1, BALANCE_H - 6, px + 1, BALANCE_H - 1, 0xFF1A0E09);
                    for (int row = 0; row < ph; row++) {
                        int hw = Math.max(1, (row * 7) / ph + ((row % 4 == 0) ? 2 : 0));
                        int y = BALANCE_H - 5 - ph + row;
                        if (y >= 2) {
                            g.fill(Math.max(1, px - hw), y, Math.min(BALANCE_W - 1, px + hw + 1), y + 1,
                                    row < ph / 2 ? 0xFF0A2618 : 0xFF061B11);
                        }
                    }
                }

                // Falling hero pine tree pivoting from (46, BALANCE_H-3)
                float fallT = Math.min(1f, p / 0.32f);
                double ang = (fallT * fallT) * (Math.PI * 0.46);
                int baseX = 44, baseY = BALANCE_H - 3;
                for (int h = 0; h < 22; h++) {
                    int tx = baseX + (int) Math.round(Math.sin(ang) * h);
                    int ty = baseY - (int) Math.round(Math.cos(ang) * h);
                    if (tx >= 2 && tx < BALANCE_W - 2 && ty >= 2 && ty < BALANCE_H - 2) {
                        g.fill(tx, ty, tx + 2, ty + 2, 0xFF451A03);
                        if (h >= 7) {
                            int span = Math.max(1, (22 - h) / 3 + 1);
                            g.fill(Math.max(1, tx - span), ty - 1, Math.min(BALANCE_W - 1, tx + span), ty + 2,
                                    h > 15 ? 0xFF15803D : 0xFF14532D);
                        }
                    }
                }

                // Forest floor line
                g.fill(1, BALANCE_H - 3, BALANCE_W - 1, BALANCE_H - 1, 0xFF120805);

                // Tapered organic flickering flames (grouped around fallen tree & base of pines — NOT a brick wall!)
                int[] flameSpots = {48, 58, 68, 96, 120, 142};
                float fireScale = p > 0.20f ? Math.min(1f, (p - 0.20f) / 0.45f) : 0.30f;
                for (int i = 0; i < flameSpots.length; i++) {
                    int fx = flameSpots[i];
                    float flick = 0.60f + 0.40f * (float) Math.sin(now * (9.5 + i * 1.4) + i * 2.1);
                    int fh = Math.max(5, Math.round((10 + (i % 3) * 4) * fireScale * flick));
                    int baseW = 5 + (i % 2) * 2;
                    for (int row = 0; row < fh; row++) {
                        float rt = row / (float) Math.max(1, fh);
                        int hw = Math.max(1, Math.round((1f - rt) * baseW));
                        int sway = (int) Math.round(Math.sin(now * 8.0 + row * 0.45 + i) * rt * 1.6);
                        int y = BALANCE_H - 3 - row;
                        if (y < 2) break;
                        g.fill(Math.max(1, fx + sway - hw), y, Math.min(BALANCE_W - 1, fx + sway + hw + 1), y + 1,
                                rt < 0.30f ? 0xFFFEF08A : (rt < 0.68f ? 0xFFF97316 : 0xFFDC2626));
                    }
                }

                // Soft drifting smoke puffs + tiny 1x1 rising embers
                for (int i = 0; i < 6; i++) {
                    float st = (float) ((now * (0.35 + i * 0.06) + i * 0.18) % 1.0);
                    int sx = Math.max(3, Math.min(BALANCE_W - 6, 46 + i * 18 + Math.round(st * 14f)));
                    int sy = Math.max(2, BALANCE_H - 12 - Math.round(st * 18f));
                    g.fill(sx, sy, sx + 4, sy + 2, Theme.withAlpha(0xFF292524, (1f - st) * 0.45f));
                }
                for (int i = 0; i < 10; i++) {
                    float et = (float) ((now * (0.7 + (i % 3) * 0.2) + i * 0.13) % 1.0);
                    int ex = Math.max(2, Math.min(BALANCE_W - 2, (42 + i * 12 + Math.round(et * 16f)) % (BALANCE_W - 4)));
                    int ey = Math.max(2, BALANCE_H - 4 - Math.round(et * (BALANCE_H - 6)));
                    g.fill(ex, ey, ex + 1, ey + 1, Theme.withAlpha(0xFFFEF08A, (1f - et) * 0.95f));
                }
                msg = user + " started the fire..";
            }
            default -> {
                // GRIM: storm surge + rain + hazard stripes + swimming fishies + WARNING triangle
                boolean warnHi = ((int) (now * 7) % 2 == 0);
                borderCol = warnHi ? 0xFFFBBF24 : 0xFFEF4444;
                accentTxt = 0xFFFEF08A;

                // Top animated hazard warning stripes
                int shift = (int) ((now * 24.0) % 12.0);
                for (int sx = -12; sx < BALANCE_W + 12; sx += 12) {
                    g.fill(Math.max(1, sx + shift), 1, Math.min(BALANCE_W - 1, sx + shift + 6), 3, Theme.withAlpha(borderCol, 0.88f));
                }

                // Diagonal storm rain
                for (int i = 0; i < 12; i++) {
                    float rt = (float) ((now * 1.9 + i * 0.21) % 1.0);
                    int rx = (10 + i * 15) % (BALANCE_W - 6);
                    int ry = 3 + Math.round(rt * (BALANCE_H - 6));
                    g.fill(rx, ry, Math.min(BALANCE_W - 2, rx + 1), Math.min(BALANCE_H - 2, ry + 4), Theme.withAlpha(0xFFBAE6FD, 0.45f));
                }

                // Rising dual-layer translucent storm flood waves
                float floodT = Math.min(1f, p / 0.65f);
                int waterTop = BALANCE_H - 4 - Math.round(floodT * (BALANCE_H - 12));
                for (int wx = 1; wx < BALANCE_W - 1; wx += 2) {
                    int wy1 = Math.max(4, Math.min(BALANCE_H - 2, waterTop - 2 + (int) Math.round(Math.sin(now * 5.2 + wx * 0.16) * 1.8)));
                    int wy2 = Math.max(4, Math.min(BALANCE_H - 2, waterTop + 2 + (int) Math.round(Math.sin(now * 7.8 + wx * 0.24 + 1.5) * 1.6)));
                    g.fill(wx, wy1, Math.min(BALANCE_W - 1, wx + 2), BALANCE_H - 1, Theme.withAlpha(0xFF0C4A6E, 0.65f));
                    g.fill(wx, wy2, Math.min(BALANCE_W - 1, wx + 2), BALANCE_H - 1, Theme.withAlpha(0xFF0E7490, 0.78f));
                    g.fill(wx, wy2, Math.min(BALANCE_W - 1, wx + 2), Math.min(BALANCE_H - 1, wy2 + 1), Theme.withAlpha(0xFFA5F3FC, 0.92f));
                }

                // 4 cute swimming fishies inside the flood water!
                int[] fishCols = {0xFFFB923C, 0xFF38BDF8, 0xFFFDE047, 0xFFF472B6};
                int[] fishFin  = {0xFFFDBA74, 0xFFBAE6FD, 0xFFFEF9C3, 0xFFFBCFE8};
                for (int i = 0; i < 4; i++) {
                    boolean right = (i % 2 == 0);
                    float prog = (float) ((now * (0.16 + i * 0.04) + i * 0.27) % 1.0);
                    int fx = right ? (34 + Math.round(prog * (BALANCE_W - 44))) : (BALANCE_W - 12 - Math.round(prog * (BALANCE_W - 44)));
                    int fy = Math.max(waterTop + 4, Math.min(BALANCE_H - 5, BALANCE_H - 6 - (i % 3) * 5 + (int) Math.round(Math.sin(now * 4.0 + i * 1.9) * 1.2)));
                    int dir = right ? 1 : -1;
                    int wag = ((int) (now * 9.0 + i) % 2 == 0) ? 0 : 1;
                    // Body
                    g.fill(fx - 2, fy - 1, fx + 3, fy + 2, fishCols[i]);
                    g.fill(fx - 1, fy - 2, fx + 2, fy - 1, fishFin[i]);
                    // Tail
                    g.fill(fx - dir * 4, fy - 2 + wag, fx - dir * 2, fy + 1 + wag, fishFin[i]);
                    // Crisp dark eye
                    g.fill(fx + dir * 1, fy - 1, fx + dir * 1 + 1, fy, 0xFF0F172A);
                }

                // Rising bubbles
                for (int i = 0; i < 8; i++) {
                    float bt = (float) ((now * (0.75 + (i % 3) * 0.18) + i * 0.13) % 1.0);
                    int bx = 34 + (i * 17) % (BALANCE_W - 40);
                    int by = Math.max(waterTop + 2, BALANCE_H - 3 - Math.round(bt * Math.max(2, BALANCE_H - waterTop - 3)));
                    g.fill(bx, by, bx + 1, by + 1, Theme.withAlpha(0xFFCFFAFE, 0.85f));
                }

                // Glowing WARNING triangle on left
                int tx = 18, ty = 8;
                g.fill(tx - 11, ty - 2, tx + 11, ty + 20, Theme.withAlpha(borderCol, 0.18f));
                for (int row = 0; row < 18; row++) {
                    int half = row / 2 + 1;
                    g.fill(tx - half, ty + row, tx + half, ty + row + 1, (row == 0 || row >= 16) ? borderCol : 0xEE451A03);
                    if (row > 0 && row < 16) {
                        g.fill(tx - half, ty + row, tx - half + 2, ty + row + 1, borderCol);
                        g.fill(tx + half - 2, ty + row, tx + half, ty + row + 1, borderCol);
                    }
                }
                g.fill(tx - 1, ty + 5, tx + 1, ty + 11, 0xFFFFFBEB);
                g.fill(tx - 1, ty + 13, tx + 1, ty + 15, 0xFFFFFBEB);
                msg = "WARNING " + user + " is draining you!";
            }
        }

        // Sleek translucent ribbon behind message + flashy pulsing "-$amount" readout below
        float txtScale = 0.62f;
        int rawW = mc.font.width(msg);
        float maxW = (th == Theme.SquadTheme.CHARLIE) ? (BALANCE_W - 38f) : (BALANCE_W - 14f);
        if (rawW * txtScale > maxW) {
            txtScale = Math.max(0.45f, maxW / Math.max(1, rawW));
        }
        int cxTxt = (th == Theme.SquadTheme.CHARLIE) ? (BALANCE_W / 2 + 12) : (BALANCE_W / 2);
        boolean hasAmt = balanceLossAmountText != null && !balanceLossAmountText.isEmpty();
        int ribbonLeft = (th == Theme.SquadTheme.CHARLIE) ? 30 : 4;
        int textY = hasAmt ? 8 : (BALANCE_H - 9) / 2;
        g.fill(ribbonLeft, textY - 2, BALANCE_W - 4, hasAmt ? 27 : (textY + 10), 0x8204060A);
        g.pose().pushMatrix();
        g.pose().translate(cxTxt, textY + 0.8f);
        g.pose().scale(txtScale, txtScale);
        g.drawString(mc.font, msg, -rawW / 2, 0, accentTxt, true);
        g.pose().popMatrix();
        if (hasAmt) {
            // Flashy pulsing loss figure with animated underline sheen
            float pulse = 0.5f + 0.5f * (float) Math.sin(now * 10.5);
            int amtCol = Theme.mix(0xFFFF3B3B, 0xFFFEF08A, pulse * 0.55f);
            float amtScale = 0.92f + 0.05f * pulse;
            int rawAW = mc.font.width(balanceLossAmountText);
            int glowHalf = Math.min(48, Math.round(rawAW * amtScale * 0.5f) + 6);
            g.fill(cxTxt - glowHalf, 16, cxTxt + glowHalf, 25, Theme.withAlpha(0xFFEF4444, 0.22f + pulse * 0.16f));
            g.fill(cxTxt - glowHalf, 25, cxTxt + glowHalf, 26, Theme.withAlpha(amtCol, 0.85f));
            // Traveling white shine pixel across underline
            int shPx = cxTxt - glowHalf + (int) (((now * 78.0) % (glowHalf * 2)));
            g.fill(Math.max(cxTxt - glowHalf, shPx - 3), 25, Math.min(cxTxt + glowHalf, shPx + 4), 26, 0xFFFFFFFF);
            g.pose().pushMatrix();
            g.pose().translate(cxTxt, 16.5f);
            g.pose().scale(amtScale, amtScale);
            g.drawString(mc.font, ParkFont.bold(balanceLossAmountText), -rawAW / 2, 0, amtCol, true);
            g.pose().popMatrix();
        }

        // Crisp flashing outer cutscene border
        g.fill(0, 0, BALANCE_W, 1, borderCol);
        g.fill(0, BALANCE_H - 1, BALANCE_W, BALANCE_H, borderCol);
        g.fill(0, 0, 1, BALANCE_H, borderCol);
        g.fill(BALANCE_W - 1, 0, BALANCE_W, BALANCE_H, borderCol);

        // Smooth fade back to normal Balance HUD on final 15%
        if (p > 0.85f) {
            float fade = (p - 0.85f) / 0.15f;
            g.fill(0, 0, BALANCE_W, BALANCE_H, Theme.withAlpha(topCol & 0xFFFFFF, fade * 0.85f));
        }

        g.pose().popMatrix();
    }

    private static void drawCardFrame(GuiGraphics g, int x, int y, int w, int h, int accent, Theme.SquadTheme th) {
        g.fill(x, y, x + w, y + h, th.bg);
        g.fill(x, y, x + 3, y + h, accent);
        g.fill(x, y, x + w, y + 1, th.border);
        g.fill(x, y + h - 1, x + w, y + h, th.border);
        g.fill(x + w - 1, y, x + w, y + h, th.border);
    }

    private static void drawCornerTexture(GuiGraphics g, Theme.SquadTheme th, boolean isDown) {
        if (isDown) {
            int col = Theme.mix(th.bg, Theme.INGEN_RED, 0.40f);
            for (int i = 0; i < 4; i++) {
                int sx = PROFIT_W - 46 + i * 10;
                g.fill(sx, 1, sx + 5, 4, col);
            }
            return;
        }
        switch (th) {
            case BLUE -> {
                int col = Theme.mix(th.bg, th.accent, 0.16f);
                for (int i = 0; i < 3; i++) {
                    int sx = PROFIT_W - 38 + i * 9;
                    g.fill(sx, 4, sx + 2, 18, col);
                }
            }
            case ECHO -> {
                int col = Theme.mix(th.bg, th.accent, 0.16f);
                for (int i = 0; i < 4; i++) {
                    int sx = PROFIT_W - 48 + i * 12;
                    g.fill(sx, 2, sx + 6, 16, col);
                }
            }
            case DELTA -> {
                int col = Theme.mix(th.bg, th.accent, 0.18f);
                g.fill(PROFIT_W - 22, 3, PROFIT_W - 6, 5, col);
                g.fill(PROFIT_W - 14, 6, PROFIT_W - 4, 8, col);
            }
            case CHARLIE -> {
                int col = Theme.mix(th.bg, th.accent, 0.16f);
                g.fill(PROFIT_W - 36, 4, PROFIT_W - 12, 6, col);
            }
        }
    }

    private static void drawSparklineThemeBg(GuiGraphics g, int x, int y, int w, int h, Theme.SquadTheme th, double now) {
        int ix = x + 1, iy = y + 1, iw = w - 2, ih = h - 2;
        switch (th) {
            case BLUE -> {
                // Velo (Flashy Meteors): fiery twilight sky wash + blazing meteor trails + impact sparks
                g.fill(ix, iy + ih - 8, ix + iw, iy + ih, Theme.withAlpha(0xFF9A3412, 0.30f));
                g.fill(ix, iy + ih - 4, ix + iw, iy + ih, Theme.withAlpha(0xFFEA580C, 0.25f));
                for (int i = 0; i < 4; i++) {
                    float mp = (float) ((now * (0.55 + i * 0.14) + i * 0.29) % 1.0);
                    int startX = ix + 4 + (i * 19) % Math.max(12, iw - 24);
                    int hx = startX + Math.round(mp * 36f);
                    int hy = iy + 1 + Math.round(mp * (ih - 3f));
                    if (hx > ix + 1 && hx < ix + iw - 1 && hy > iy + 1 && hy < iy + ih) {
                        float fade = 1f - mp * 0.65f;
                        // Long fiery tail: orange -> amber -> white-hot core
                        g.fill(hx - 10, hy - 5, hx - 5, hy - 3, Theme.withAlpha(0xFFEA580C, fade * 0.45f));
                        g.fill(hx - 6, hy - 3, hx - 2, hy - 1, Theme.withAlpha(0xFFFB923C, fade * 0.72f));
                        g.fill(hx - 3, hy - 1, hx, hy, Theme.withAlpha(0xFFFEF08A, fade * 0.90f));
                        g.fill(hx - 1, hy - 1, hx + 2, hy + 2, Theme.withAlpha(0xFFFFFFFF, fade * 0.95f));
                    }
                    // Impact flash near bottom edge
                    if (mp > 0.85f) {
                        int fx = startX + 34;
                        float fp = 1f - (mp - 0.85f) / 0.15f;
                        if (fx > ix && fx < ix + iw - 2) {
                            g.fill(fx - 3, iy + ih - 3, fx + 4, iy + ih, Theme.withAlpha(0xFFFEF08A, fp * 0.65f));
                        }
                    }
                }
                for (int i = 0; i < 6; i++) {
                    float et = (float) ((now * (0.45 + i * 0.08) + i * 0.19) % 1.0);
                    int ex = ix + 6 + ((i * 13) % Math.max(10, iw - 10));
                    int ey = iy + ih - 2 - Math.round(et * (ih - 4));
                    g.fill(ex, ey, ex + 1, ey + 1, Theme.withAlpha(i % 2 == 0 ? 0xFFFDE047 : 0xFFFB923C, (1f - et) * 0.85f));
                }
            }
            case ECHO -> {
                // Star (Flashy Space): nebula glow bands + ringed planet + cross-glint stars + twin shooting stars
                g.fill(ix, iy, ix + iw, iy + ih, Theme.withAlpha(0xFF070416, 0.60f));
                g.fill(ix + 10, iy, ix + iw - 18, iy + 11, Theme.withAlpha(0xFF581C87, 0.28f));
                g.fill(ix + 24, iy + 8, ix + iw - 6, iy + ih - 4, Theme.withAlpha(0xFF9A3412, 0.20f));
                // Glowing ringed planet top-left
                g.fill(ix + 4, iy + 2, ix + 13, iy + 11, Theme.withAlpha(0xFFFB923C, 0.22f));
                g.fill(ix + 6, iy + 4, ix + 11, iy + 9, Theme.withAlpha(0xFFFB923C, 0.78f));
                g.fill(ix + 7, iy + 5, ix + 10, iy + 8, Theme.withAlpha(0xFFFDE68A, 0.68f));
                g.fill(ix + 3, iy + 6, ix + 14, iy + 7, Theme.withAlpha(0xFFFEF08A, 0.72f));
                g.fill(ix + 4, iy + 7, ix + 13, iy + 8, Theme.withAlpha(0xFFFB923C, 0.45f));
                // Twinkling stars + cross glints
                int[][] stars = {{22, 5}, {36, 12}, {48, 4}, {62, 10}, {72, 6}, {26, 20}, {52, 18}, {68, 21}};
                for (int i = 0; i < stars.length; i++) {
                    float tw = 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(now * (3.2 + i * 0.6) + i * 1.4));
                    int sx = ix + stars[i][0];
                    int sy = iy + stars[i][1];
                    if (sx < ix + iw - 1 && sy < iy + ih - 1) {
                        int sc = i % 2 == 0 ? 0xFFFFFFFF : 0xFFFDBA74;
                        g.fill(sx, sy, sx + 1, sy + 1, Theme.withAlpha(sc, tw * 0.92f));
                        if (i % 3 == 0 && tw > 0.55f) {
                            g.fill(sx - 1, sy, sx + 2, sy + 1, Theme.withAlpha(sc, tw * 0.45f));
                            g.fill(sx, sy - 1, sx + 1, sy + 2, Theme.withAlpha(sc, tw * 0.45f));
                        }
                    }
                }
                // Twin blazing shooting stars
                for (int k = 0; k < 2; k++) {
                    float st = (float) ((now * (0.42 + k * 0.11) + k * 0.5) % 1.0);
                    if (st < 0.42f) {
                        float sp = st / 0.42f;
                        int hx = ix + 14 + k * 12 + Math.round(sp * (iw - 22));
                        int hy = iy + 2 + k * 6 + Math.round(sp * 11f);
                        g.fill(hx - 10, hy - 2, hx - 4, hy - 1, Theme.withAlpha(0xFFFDBA74, (1f - sp) * 0.48f));
                        g.fill(hx - 5, hy - 1, hx, hy, Theme.withAlpha(0xFFFDE68A, (1f - sp) * 0.78f));
                        g.fill(hx, hy, hx + 2, hy + 1, Theme.withAlpha(0xFFFFFFFF, (1f - sp) * 0.95f));
                    }
                }
            }
            case DELTA -> {
                // Ogre (Flashy Forest): golden sunbeams + lush canopy + swaying vines + glowing fireflies
                for (int r = 0; r < 2; r++) {
                    int rx = ix + 14 + r * 30;
                    for (int dy = 0; dy < ih; dy += 2) {
                        int sx = rx + dy / 3;
                        if (sx < ix + iw - 4) {
                            g.fill(sx, iy + dy, sx + 5, Math.min(iy + ih, iy + dy + 2), Theme.withAlpha(0xFFBEF264, 0.08f));
                        }
                    }
                }
                // Multi-layer canopy silhouettes
                g.fill(ix + 1, iy + ih - 7, ix + 15, iy + ih, Theme.withAlpha(0xFF052E16, 0.72f));
                g.fill(ix + 3, iy + ih - 11, ix + 12, iy + ih - 7, Theme.withAlpha(0xFF15803D, 0.58f));
                g.fill(ix + 5, iy + ih - 13, ix + 10, iy + ih - 11, Theme.withAlpha(0xFF4ADE80, 0.35f));
                g.fill(ix + iw - 17, iy + ih - 8, ix + iw - 1, iy + ih, Theme.withAlpha(0xFF052E16, 0.72f));
                g.fill(ix + iw - 14, iy + ih - 13, ix + iw - 4, iy + ih - 8, Theme.withAlpha(0xFF15803D, 0.58f));
                g.fill(ix + iw - 11, iy + ih - 15, ix + iw - 7, iy + ih - 13, Theme.withAlpha(0xFF4ADE80, 0.38f));
                // Swaying lush vines
                int sway = (int) Math.round(Math.sin(now * 2.2) * 1.2);
                int[] vxs = {ix + 12, ix + 34, ix + iw - 18};
                int[] vls = {9, 6, 8};
                for (int i = 0; i < vxs.length; i++) {
                    int vx = vxs[i] + (i % 2 == 0 ? sway : -sway);
                    g.fill(vx, iy, vx + 1, iy + vls[i], Theme.withAlpha(0xFF4ADE80, 0.55f));
                    g.fill(vx - 1, iy + vls[i] - 3, vx + 2, iy + vls[i] - 1, Theme.withAlpha(0xFF86EFAC, 0.45f));
                }
                // Bright haloed fireflies flying smoothly around inside the graph bounds
                int minX = ix + 2, maxX = ix + iw - 3;
                int minY = iy + 2, maxY = iy + ih - 3;
                int spanX = Math.max(4, maxX - minX);
                int spanY = Math.max(4, maxY - minY);
                for (int i = 0; i < 5; i++) {
                    float a = 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(now * (2.8 + i * 0.55) + i * 1.7));
                    double nx = 0.5 + 0.44 * Math.sin(now * (0.55 + i * 0.13) + i * 1.9);
                    double ny = 0.5 + 0.42 * Math.cos(now * (0.72 + i * 0.17) + i * 2.3);
                    int fx = Math.max(minX, Math.min(maxX, minX + (int) Math.round(nx * spanX)));
                    int fy = Math.max(minY, Math.min(maxY, minY + (int) Math.round(ny * spanY)));
                    g.fill(fx - 1, fy - 1, fx + 2, fy + 2, Theme.withAlpha(0xFFBEF264, a * 0.34f));
                    g.fill(fx, fy, fx + 1, fy + 1, Theme.withAlpha(0xFFFEF08A, a * 0.95f));
                }
            }
            case CHARLIE -> {
                // Grim (Flashy Ocean): shimmering caustic rays + dual-layer glowing waves + glossy bubbles
                for (int r = 0; r < 3; r++) {
                    int rx = ix + 8 + r * 24 + (int) Math.round(Math.sin(now * 1.6 + r) * 3.0);
                    for (int dy = 0; dy < ih - 6; dy += 2) {
                        int sx = rx + dy / 4;
                        if (sx < ix + iw - 3) {
                            g.fill(sx, iy + dy, sx + 3, Math.min(iy + ih, iy + dy + 2), Theme.withAlpha(0xFF67E8F9, 0.08f));
                        }
                    }
                }
                // Back deep wave + front bright glowing crest
                for (int wx = 0; wx < iw; wx += 3) {
                    int wy1 = iy + ih - 8 + (int) Math.round(Math.sin(now * 2.8 + wx * 0.20) * 1.5);
                    int wy2 = iy + ih - 5 + (int) Math.round(Math.sin(now * 4.0 + wx * 0.26 + 1.4) * 1.4);
                    g.fill(ix + wx, wy1, Math.min(ix + iw, ix + wx + 3), iy + ih, Theme.withAlpha(0xFF0E7490, 0.45f));
                    g.fill(ix + wx, wy2, Math.min(ix + iw, ix + wx + 3), iy + ih, Theme.withAlpha(0xFF0891B2, 0.58f));
                    g.fill(ix + wx, wy2, Math.min(ix + iw, ix + wx + 3), wy2 + 1, Theme.withAlpha(0xFFA5F3FC, 0.62f));
                }
                // Larger rising glossy bubbles
                for (int i = 0; i < 6; i++) {
                    float bt = (float) ((now * (0.36 + i * 0.07) + i * 0.18) % 1.0);
                    int bx = ix + 8 + i * 12 + (int) Math.round(Math.sin(now * 2.3 + i) * 2.0);
                    int by = iy + ih - 4 - Math.round(bt * (ih - 6));
                    int bs = i % 2 == 0 ? 3 : 2;
                    float ba = (1f - bt * 0.45f) * 0.80f;
                    g.fill(bx, by, bx + bs, by + bs, Theme.withAlpha(0xFF2DD4BF, ba * 0.45f));
                    g.fill(bx, by, bx + bs, by + 1, Theme.withAlpha(0xFFA5F3FC, ba));
                    g.fill(bx, by, bx + 1, by + 1, Theme.withAlpha(0xFFFFFFFF, ba));
                }
            }
        }
    }

    private static void drawMiniSparkline(GuiGraphics g, int x, int y, int w, int h, Theme.SquadTheme th, int lineCol, boolean isDown) {
        // Recessed chart panel + subtle glowing top accent
        g.fill(x, y, x + w, y + h, th.sparkBg);
        g.fill(x + 1, y + 1, x + w - 1, y + 5, Theme.withAlpha(lineCol, 0.06f));
        int brd = Theme.mix(th.sparkBg, lineCol, 0.42f);
        g.fill(x, y, x + w, y + 1, brd);
        g.fill(x, y + h - 1, x + w, y + h, brd);
        g.fill(x, y, x + 1, y + h, brd);
        g.fill(x + w - 1, y, x + w, y + h, brd);

        // Per-theme ambient world backdrop (meteors / space / forest / ocean)
        double nowFx = System.currentTimeMillis() / 1000.0;
        drawSparklineThemeBg(g, x, y, w, h, th, nowFx);

        // Soft horizontal dashed gridlines (25%, 50%, 75%)
        for (int gi = 1; gi < 4; gi++) {
            int gy = y + (h * gi) / 4;
            for (int dx = 3; dx < w - 3; dx += 5) {
                g.fill(x + dx, gy, Math.min(x + w - 2, x + dx + 2), gy + 1, Theme.withAlpha(0xFFFFFFFF, 0.07f));
            }
        }

        List<BalanceHistory.Point> pts = BalanceHistory.get().points;
        int n = pts.size();
        int plotL = x + 3;
        int plotR = x + w - 6;
        int plotT = y + 4;
        int plotB = y + h - 3;
        int plotW = Math.max(2, plotR - plotL);
        int plotH = Math.max(4, plotB - plotT);

        double carry = ProfitTracker.get().getGraphCarryOffset().doubleValue();
        double[] vals;
        if (n >= 2) {
            int start = Math.max(0, n - 18);
            int count = n - start;
            vals = new double[count];
            for (int i = 0; i < count; i++) {
                vals[i] = pts.get(start + i).value() + carry;
            }
        } else if (carry != 0.0) {
            vals = new double[]{carry, ProfitTracker.get().getGraphProfit().doubleValue()};
        } else {
            vals = isDown ? new double[]{0.0, -1.0} : new double[]{0.0, 1.0};
        }

        double mn = Double.MAX_VALUE, mx = -Double.MAX_VALUE;
        int peakIdx = 0;
        for (int i = 0; i < vals.length; i++) {
            if (vals[i] < mn) mn = vals[i];
            if (vals[i] > mx) { mx = vals[i]; peakIdx = i; }
        }
        double range = Math.max(0.01, mx - mn);
        mn -= range * 0.10;
        mx += range * 0.10;
        range = mx - mn;

        // Subtle dashed zero baseline when 0 falls inside visible range
        if (mn < 0.0 && mx > 0.0) {
            int zy = plotB - (int) Math.round(((0.0 - mn) / range) * plotH);
            zy = Math.max(plotT, Math.min(plotB - 1, zy));
            for (int dx = 2; dx < w - 2; dx += 4) {
                g.fill(x + dx, zy, Math.min(x + w - 2, x + dx + 2), zy + 1, Theme.withAlpha(Theme.AMBER_GOLD, 0.35f));
            }
        }

        int[] xs = new int[vals.length];
        int[] ys = new int[vals.length];
        for (int i = 0; i < vals.length; i++) {
            xs[i] = plotL + Math.round((i / (float) Math.max(1, vals.length - 1)) * plotW);
            double norm = (vals[i] - mn) / range;
            ys[i] = plotB - (int) Math.round(norm * plotH);
        }

        // Seamless vertical gradient fill drawn ONCE per pixel column (zero vertical seams!)
        int bottomY = y + h - 1;
        int glowCol = Theme.withAlpha(lineCol, 0.25f);
        int softHi = Theme.mix(lineCol, 0xFFFFFFFF, 0.35f);
        for (int i = 0; i < xs.length - 1; i++) {
            int x0 = xs[i], y0 = ys[i];
            int x1 = xs[i + 1], y1 = ys[i + 1];
            int spanX = Math.max(1, x1 - x0);
            int prevY = y0;
            for (int dx = 0; dx <= spanX; dx++) {
                // Skip duplicate vertex column between segments
                if (i > 0 && dx == 0) continue;
                int px = x0 + dx;
                int py = y0 + Math.round((y1 - y0) * (dx / (float) spanX));
                int colH = bottomY - py;
                if (colH > 0) {
                    // 3-band smooth vertical fade from line down to chart floor
                    int b1 = Math.min(bottomY, py + Math.max(2, colH / 3));
                    int b2 = Math.min(bottomY, py + Math.max(4, (colH * 2) / 3));
                    g.fill(px, py, px + 1, b1, Theme.withAlpha(lineCol, 0.34f));
                    if (b2 > b1) g.fill(px, b1, px + 1, b2, Theme.withAlpha(lineCol, 0.16f));
                    if (bottomY > b2) g.fill(px, b2, px + 1, bottomY, Theme.withAlpha(lineCol, 0.05f));
                }
                // Connect steep vertical jumps cleanly with crisp 1px line + faint soft glow
                int yLo = Math.min(prevY, py);
                int yHi = Math.max(prevY, py);
                if (yLo - 1 >= y + 1) g.fill(px, yLo - 1, px + 1, yLo, glowCol);
                g.fill(px, yLo, px + 1, yHi + 1, lineCol);
                if (dx % 2 == 0) g.fill(px, py, px + 1, py + 1, softHi);
                prevY = py;
            }
        }

        // Subtle peak marker dot (only when there are 3+ points)
        if (vals.length >= 3 && peakIdx > 0 && peakIdx < vals.length - 1) {
            int pkx = xs[peakIdx], pky = ys[peakIdx];
            g.fill(pkx - 1, pky - 1, pkx + 2, pky + 2, Theme.withAlpha(Theme.AMBER_GOLD, 0.38f));
            g.fill(pkx, pky, pkx + 1, pky + 1, Theme.AMBER_GOLD);
        }

        // Animated shimmer sweep racing across sparkline top border
        double now = System.currentTimeMillis() / 1000.0;
        int sweepX = x + 1 + (int) (((now * 46.0) % (w + 18)) - 10);
        int sw1 = Math.max(x + 1, sweepX);
        int sw2 = Math.min(x + w - 1, sweepX + 12);
        if (sw2 > sw1) {
            g.fill(sw1, y, sw2, y + 1, Theme.withAlpha(0xFFFFFFFF, 0.72f));
        }

        // Live pulsing radar tip ring at the latest point
        float pulse = 0.5f + 0.5f * (float) Math.sin(now * 4.5);
        int tx = xs[xs.length - 1], ty = ys[ys.length - 1];
        int r = 2 + (int) Math.round(pulse * 1.5);
        g.fill(tx - r, ty - r, tx + r + 1, ty + r + 1, Theme.withAlpha(lineCol, 0.28f * pulse + 0.08f));
        g.fill(tx - 1, ty - 1, tx + 2, ty + 2, 0xFFFFFFFF);
    }

    /**
     * Reusable animated Raptor Squad bottom strip — used by both Profit HUD cards and SettingsScreen!
     */
    public static void drawThemeCreatureStrip(GuiGraphics g, int x, int y, int w, int h, Theme.SquadTheme th, boolean large) {
        double time = (System.currentTimeMillis() % 86_400_000L) / 1000.0;
        String spd = JurassicPayConfig.get().swimSpeed;
        double mult = switch (spd) {
            case "Slow" -> 0.5;
            case "Fast" -> 1.6;
            case "Turbo" -> 2.4;
            default -> 1.0;
        };
        long nowMs = System.currentTimeMillis();
        long hypeElapsed = nowMs - dinoHypeAtMs;
        float hp = (dinoHypeAtMs > 0L && hypeElapsed >= 0L && hypeElapsed < DINO_HYPE_MS)
                ? (hypeElapsed / (float) DINO_HYPE_MS)
                : -1f;
        boolean hyped = hp >= 0f;
        float hypeFade = hyped ? (1f - hp) : 0f;
        double hypeBoost = hyped ? (1.0 + hypeFade * (dinoHypeBig ? 1.45 : 0.9)) : 1.0;

        double t = time * mult * hypeBoost;
        int gy = y + h - 3;

        // Subtle golden/theme excitement flash along strip when payment hits
        if (hyped) {
            int wash = dinoHypeBig ? Theme.AMBER_GOLD : th.accentSoft;
            g.fill(x, y, x + w, y + h, Theme.withAlpha(wash, hypeFade * hypeFade * 0.24f));
        }

        switch (th) {
            case BLUE -> {
                // Velo: twilight sky + parallax electric fence posts + meteor streak + dust puffs + speed raptor
                g.fill(x, y, x + w, y + h, Theme.mix(th.stripBg, 0xFF0B1F36, 0.55f));
                // Scrolling electric fence posts
                int fOff = (int) ((t * 22) % 32);
                for (int fx = x - fOff; fx < x + w; fx += 32) {
                    if (fx >= x && fx < x + w - 2) {
                        g.fill(fx, y + 1, fx + 2, gy, Theme.withAlpha(0xFF1E3A5F, 0.72f));
                        g.fill(fx, y + 2, fx + 2, y + 4, Theme.withAlpha(th.accentSoft, 0.55f));
                    }
                }
                // Faint horizontal laser fence wires
                g.fill(x, y + 4, x + w, y + 5, Theme.withAlpha(th.accent, 0.22f));
                g.fill(x, y + 8, x + w, y + 9, Theme.withAlpha(th.accent, 0.14f));
                // Periodic mini meteor streaking across sky
                float mp = (float) ((t * 0.35) % 1.0);
                if (mp < 0.45f) {
                    float p = mp / 0.45f;
                    int mx = x + 16 + Math.round(p * (w - 28));
                    int my = y + 1 + Math.round(p * Math.max(4, h - 8));
                    g.fill(Math.max(x, mx - 8), my - 1, mx, my, Theme.withAlpha(0xFFFB923C, (1f - p) * 0.45f));
                    g.fill(mx, my, Math.min(x + w, mx + 2), my + 1, Theme.withAlpha(0xFFFEF08A, (1f - p) * 0.85f));
                }
                // Glowing electric track + dashed dashes
                g.fill(x, gy, x + w, gy + 1, th.accent);
                g.fill(x, gy + 1, x + w, y + h, Theme.mix(th.stripBg, 0xFF0A1626, 0.85f));
                int off = (int) ((t * 42) % 20);
                for (int dx = x - off; dx < x + w; dx += 20) {
                    int sx = Math.max(x, dx), ex = Math.min(x + w, dx + 9);
                    if (ex > sx) g.fill(sx, gy + 1, ex, gy + 2, Theme.withAlpha(th.accentSoft, 0.65f));
                }
                // Sprinting Velociraptor "Blue" w/ afterimage ghost, speed lines & dust puffs
                int span = Math.max(20, w - 34);
                int rx = x + 12 + (int) ((t * (large ? 44 : 26)) % span);
                int ry = gy - (large ? 13 : 11) + (Math.sin(t * 16) > 0 ? 0 : 1);
                int stride = (int) Math.round(Math.sin(t * 18) * 2.2);
                // Motion ghost
                if (rx - 10 > x + 6) {
                    g.fill(rx - 10, ry + 3, rx + 2, ry + 7, Theme.withAlpha(th.accent, 0.16f));
                    g.fill(rx - 4, ry + 1, rx + 4, ry + 4, Theme.withAlpha(th.accentSoft, 0.14f));
                }
                // Crisp speed streaks
                g.fill(Math.max(x, rx - 20), ry + 3, Math.max(x, rx - 4), ry + 4, Theme.withAlpha(th.accentSoft, 0.72f));
                g.fill(Math.max(x, rx - 15), ry + 6, Math.max(x, rx - 3), ry + 7, Theme.withAlpha(th.accent, 0.52f));
                // Kicked-up dust puffs behind feet
                for (int i = 0; i < 3; i++) {
                    float dt = (float) ((t * 2.6 + i * 0.33) % 1.0);
                    int px = rx - 2 - Math.round(dt * 12f);
                    int py = gy - 2 - Math.round(dt * 3f);
                    if (px >= x + 1) {
                        g.fill(px, py, px + 2, py + 2, Theme.withAlpha(th.accentSoft, (1f - dt) * 0.65f));
                    }
                }
                if (hyped) drawDinoHypeFx(g, rx + 4, ry + 4, x, y, w, h, th.accentSoft, hypeFade, dinoHypeBig, t);
                drawBlueRaptorPixel(g, rx, ry - (hyped ? Math.abs((int) Math.round(Math.sin(t * 14) * 2)) : 0), th.accent, stride);
            }
            case ECHO -> {
                // Star: space-twilight upper sky + twinkling stars + parallax amber canyon + soaring Pterodactyl
                g.fill(x, y, x + w, y + h, Theme.mix(th.stripBg, 0xFF1A0F24, 0.55f));
                g.fill(x, y + h / 2, x + w, y + h, Theme.withAlpha(0xFF9A3412, 0.32f));
                // Subtle twinkling stars
                for (int i = 0; i < 6; i++) {
                    int sx = x + ((i * 37 + 11) % Math.max(12, w - 6));
                    int sy = y + 2 + (i * 5) % Math.max(4, h / 2);
                    float tw = 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(t * (2.6 + i * 0.5) + i));
                    g.fill(sx, sy, sx + 1, sy + 1, Theme.withAlpha(i % 2 == 0 ? 0xFFFFFFFF : 0xFFFDBA74, tw * 0.85f));
                }
                // Parallax canyon ridge (back darker, front warm amber)
                int rOff = (int) (t * 8);
                for (int cx = x; cx < x + w; cx += 4) {
                    int ry1 = gy - 4 - (int) Math.round(Math.sin((cx + rOff) * 0.06) * 2 + 1);
                    g.fill(cx, ry1, Math.min(x + w, cx + 4), y + h, Theme.mix(th.stripBg, 0xFF7C2D12, 0.72f));
                    int ry2 = gy - 2 - (int) Math.round(Math.sin((cx + rOff * 2) * 0.11 + 1.2) * 1.5 + 1);
                    g.fill(cx, ry2, Math.min(x + w, cx + 4), y + h, Theme.mix(th.stripBg, 0xFFD97706, 0.55f));
                }
                // Soaring Pterodactyl w/ wind-slipstream ribbon
                int span = Math.max(20, w - 38);
                int px = x + 16 + (int) ((t * (large ? 38 : 22)) % span);
                int py = y + 3 + (int) Math.round(Math.sin(t * 4.8) * 2.5);
                int wing = Math.sin(t * 11.5) > 0 ? -3 : 2;
                // Wingtip slipstream ribbon
                for (int i = 1; i <= 4; i++) {
                    int tx = px - i * 5;
                    int ty = py + 3 + (int) Math.round(Math.sin(t * 4.8 - i * 0.45) * 2.0);
                    if (tx >= x + 1) {
                        g.fill(tx, ty, tx + 4, ty + 1, Theme.withAlpha(0xFFFDE68A, (1f - i * 0.22f) * 0.62f));
                    }
                }
                if (hyped) drawDinoHypeFx(g, px + 6, py + 3, x, y, w, h, th.accentSoft, hypeFade, dinoHypeBig, t);
                drawPterodactylPixel(g, px, py - (hyped ? (int) Math.round(Math.abs(Math.sin(t * 12)) * 2) : 0), th.accent, wing);
            }
            case DELTA -> {
                // Ogre: sunlit forest parallax + swaying ferns + warm sunbeams + stomping dino + fireflies
                g.fill(x, y, x + w, y + h, Theme.mix(th.stripBg, 0xFF062915, 0.55f));
                // Warm diagonal sunbeams
                for (int i = 0; i < 3; i++) {
                    int bx = x + 18 + (i * 68) % Math.max(20, w - 24);
                    for (int dy = 0; dy < h - 3; dy += 2) {
                        int sx = bx + dy / 2;
                        if (sx < x + w - 4) {
                            g.fill(sx, y + dy, sx + 4, y + dy + 2, Theme.withAlpha(0xFFBEF264, 0.08f));
                        }
                    }
                }
                // Parallax distant tree trunks
                int tOff = (int) ((t * 6) % 34);
                for (int tx = x - tOff; tx < x + w; tx += 34) {
                    if (tx >= x && tx < x + w - 3) {
                        g.fill(tx, y, tx + 3, gy, Theme.withAlpha(0xFF052E16, 0.72f));
                        g.fill(tx - 4, y, tx + 7, y + 3, Theme.withAlpha(0xFF15803D, 0.45f));
                    }
                }
                // Rolling mossy ground w/ bright lime rim
                g.fill(x, gy - 1, x + w, y + h, Theme.mix(th.stripBg, 0xFF166534, 0.85f));
                g.fill(x, gy - 1, x + w, gy, Theme.mix(th.stripBg, th.accent, 0.72f));
                // Bushes & swaying ferns
                int bOff = (int) ((t * 14) % 40);
                for (int bx = x + 14 - bOff; bx < x + w - 4; bx += 40) {
                    if (bx > x + 4 && bx < x + w - 6) {
                        g.fill(bx - 5, gy - 5, bx + 5, gy - 1, 0xFF14532D);
                        g.fill(bx - 3, gy - 8, bx + 3, gy - 4, 0xFF22C55E);
                        g.fill(bx - 1, gy - 9, bx + 1, gy - 7, 0xFF86EFAC);
                    }
                }
                // Strolling forest dino w/ stomp puffs
                int span = Math.max(24, w - 34);
                int dx = x + 10 + (int) ((t * (large ? 24 : 15)) % span);
                int dy = gy - 12 + (Math.sin(t * 10) > 0.7 ? -1 : 0);
                int step = (int) Math.round(Math.sin(t * 10) * 1.8);
                // Little leaf/dust puffs under stride
                float stp = (float) ((t * 1.6) % 1.0);
                if (dx - 2 > x + 1) {
                    g.fill(dx - Math.round(stp * 6f), gy - 2, dx - Math.round(stp * 6f) + 2, gy, Theme.withAlpha(0xFFBBF7D0, (1f - stp) * 0.55f));
                }
                if (hyped) drawDinoHypeFx(g, dx + 4, dy + 4, x, y, w, h, th.accentSoft, hypeFade, dinoHypeBig, t);
                drawForestDinoPixel(g, dx, dy - (hyped ? (int) Math.round(Math.abs(Math.sin(t * 14)) * 2) : 0), th.accent, step);
                // Glowing haloed fireflies flying freely inside the dinosaur strip bounds
                int fMinX = x + 2, fMaxX = x + w - 3;
                int fMinY = y + 2, fMaxY = y + h - 3;
                int fSpanX = Math.max(4, fMaxX - fMinX);
                int fSpanY = Math.max(4, fMaxY - fMinY);
                for (int i = 0; i < 5; i++) {
                    double nx = 0.5 + 0.46 * Math.sin(t * (0.52 + i * 0.14) + i * 1.9);
                    double ny = 0.5 + 0.42 * Math.cos(t * (0.85 + i * 0.18) + i * 2.2);
                    int fx = Math.max(fMinX, Math.min(fMaxX, fMinX + (int) Math.round(nx * fSpanX)));
                    int fy = Math.max(fMinY, Math.min(fMaxY, fMinY + (int) Math.round(ny * fSpanY)));
                    float a = 0.40f + 0.60f * (0.5f + 0.5f * (float) Math.sin(t * 3.8 + i));
                    g.fill(fx - 1, fy - 1, fx + 2, fy + 2, Theme.withAlpha(0xFFBEF264, a * 0.30f));
                    g.fill(fx, fy, fx + 1, fy + 1, Theme.withAlpha(0xFFFEF08A, a));
                }
            }
            case CHARLIE -> {
                // Grim: deep ocean abyss + caustic light shafts + dual glowing waves + Mosasaurus + wake & bubbles
                g.fill(x, y, x + w, y + h, Theme.mix(th.stripBg, 0xFF042F3D, 0.72f));
                // Shimmering caustic light shafts
                for (int i = 0; i < 4; i++) {
                    int rx = x + 14 + i * 48 + (int) Math.round(Math.sin(t * 1.5 + i) * 4);
                    if (rx < x + w - 4) {
                        for (int dy = 0; dy < h - 4; dy += 2) {
                            g.fill(rx + dy / 3, y + dy, Math.min(x + w, rx + dy / 3 + 4), y + dy + 2, Theme.withAlpha(0xFF67E8F9, 0.08f));
                        }
                    }
                }
                // Back deep ocean wave
                for (int wx = x; wx < x + w; wx += 4) {
                    int wave = (int) Math.round(Math.sin(wx * 0.08 + t * 2.4) * 2.0);
                    g.fill(wx, gy - 5 + wave, Math.min(x + w, wx + 4), y + h, Theme.mix(th.stripBg, 0xFF0E7490, 0.80f));
                }
                // Swimming pixel-art Mosasaurus (auto-flips cleanly left/right!)
                int span = Math.max(28, w - 44);
                double cycle = (t * 0.16) % 2.0;
                boolean right = cycle < 1.0;
                int mx = x + 10 + (int) ((right ? cycle : 2.0 - cycle) * span);
                int my = gy - 12 + (int) Math.round(Math.sin(t * 3.4) * 1.5);
                int wag = Math.sin(t * 8.5) > 0 ? -1 : 1;
                // Trailing wake foam bubbles behind tail
                for (int i = 1; i <= 4; i++) {
                    int wx = right ? (mx - i * 5) : (mx + 25 + i * 4);
                    int wy = my + 3 + (int) Math.round(Math.sin(t * 6.0 + i) * 1.5);
                    if (wx >= x + 1 && wx < x + w - 2) {
                        g.fill(wx, wy, wx + 2, wy + 2, Theme.withAlpha(0xFFA5F3FC, (1f - i * 0.22f) * 0.72f));
                    }
                }
                if (hyped) drawDinoHypeFx(g, mx + 12, my + 4, x, y, w, h, th.accentSoft, hypeFade, dinoHypeBig, t);
                drawMosasaurusPixel(g, mx, my - (hyped ? (int) Math.round(Math.abs(Math.sin(t * 10)) * 2) : 0), th.accent, right, wag);
                // Rising glossy foreground bubbles
                for (int i = 0; i < 4; i++) {
                    float bt = (float) ((t * 0.45 + i * 0.25) % 1.0);
                    int bx = x + 18 + (i * 52) % Math.max(12, w - 22);
                    int by = gy - 1 - Math.round(bt * (h - 4));
                    g.fill(bx, by, bx + 2, by + 2, Theme.withAlpha(0xFF67E8F9, (1f - bt) * 0.65f));
                    g.fill(bx, by, bx + 1, by + 1, Theme.withAlpha(0xFFFFFFFF, (1f - bt) * 0.90f));
                }
                // Front translucent wave crest w/ cyan foam glint
                for (int wx = x; wx < x + w; wx += 4) {
                    int wave = (int) Math.round(Math.cos(wx * 0.10 - t * 3.0) * 1.5);
                    g.fill(wx, gy - 2 + wave, Math.min(x + w, wx + 4), y + h, Theme.withAlpha(0xFF0891B2, 0.58f));
                    g.fill(wx, gy - 2 + wave, Math.min(x + w, wx + 4), gy - 1 + wave, Theme.withAlpha(0xFFA5F3FC, 0.65f));
                }
            }
        }
    }

    private static void drawDinoHypeFx(GuiGraphics g, int cx, int cy, int bx, int by, int bw, int bh, int col, float fade, boolean big, double t) {
        int aura = big ? Theme.AMBER_GOLD : col;
        // Soft glowing aura halo around the dinosaur
        g.fill(Math.max(bx, cx - 12), Math.max(by, cy - 6), Math.min(bx + bw, cx + 14), Math.min(by + bh, cy + 7),
                Theme.withAlpha(aura, fade * 0.28f));
        g.fill(Math.max(bx, cx - 8), Math.max(by, cy - 4), Math.min(bx + bw, cx + 10), Math.min(by + bh, cy + 5),
                Theme.withAlpha(0xFFFFFFFF, fade * 0.20f));
        // Bursting spark/coin pixels flying around the dino
        int count = big ? 7 : 4;
        for (int i = 0; i < count; i++) {
            double ang = (t * 5.0) + i * (Math.PI * 2.0 / count);
            int radX = 9 + (int) Math.round((1f - fade) * 10f);
            int radY = 4 + (int) Math.round((1f - fade) * 4f);
            int sx = cx + (int) Math.round(Math.cos(ang) * radX);
            int sy = cy + (int) Math.round(Math.sin(ang) * radY);
            if (sx >= bx + 1 && sx < bx + bw - 2 && sy >= by + 1 && sy < by + bh - 2) {
                int sc = (i % 2 == 0) ? 0xFFFDE047 : (big ? 0xFFFFFFFF : Theme.JUNGLE_GREEN);
                g.fill(sx, sy, sx + 2, sy + 2, Theme.withAlpha(sc, fade * 0.92f));
            }
        }
    }

    private static void drawMosasaurusPixel(GuiGraphics g, int x, int y, int body, boolean right, int wag) {
        int dark = 0xFF0B3B4E;
        int mid = 0xFF0E7490;
        int glow = 0xFF67E8F9;
        int belly = 0xFFCCFBF1;
        int eye = 0xFFFACC15;
        int teeth = 0xFFFFFFFF;
        int splash = 0xFFA5F3FC;
        pxFlip(g, x, y, 0, 1 + wag, 2, 3, dark, right);   // upper tail fin
        pxFlip(g, x, y, 1, 2 + wag, 2, 2, glow, right);
        pxFlip(g, x, y, 0, 5 + wag, 2, 3, dark, right);   // lower tail fin
        pxFlip(g, x, y, 1, 4 + wag, 2, 2, mid, right);
        pxFlip(g, x, y, 3, 3, 4, 3, mid, right);
        pxFlip(g, x, y, 5, 2, 3, 1, dark, right);
        pxFlip(g, x, y, 6, 3, 4, 3, body, right);
        pxFlip(g, x, y, 9, 2, 9, 5, body, right);         // torso
        pxFlip(g, x, y, 9, 1, 8, 1, dark, right);         // dorsal ridge
        pxFlip(g, x, y, 10, 2, 7, 1, glow, right);        // bioluminescent dorsal stripe
        pxFlip(g, x, y, 11, 0, 2, 1, dark, right);
        pxFlip(g, x, y, 14, 0, 2, 1, dark, right);
        pxFlip(g, x, y, 9, 6, 9, 2, belly, right);
        pxFlip(g, x, y, 10, 7, 3, 2, dark, right);
        pxFlip(g, x, y, 11, 9, 2, 1, mid, right);
        pxFlip(g, x, y, 15, 7, 3, 3, dark, right);
        pxFlip(g, x, y, 16, 10, 2, 1, mid, right);
        pxFlip(g, x, y, 18, 2, 3, 4, body, right);
        pxFlip(g, x, y, 18, 1, 3, 1, dark, right);
        pxFlip(g, x, y, 20, 2, 6, 2, mid, right);         // longer snout
        pxFlip(g, x, y, 21, 1, 4, 1, glow, right);
        pxFlip(g, x, y, 20, 5, 6, 1, belly, right);
        pxFlip(g, x, y, 21, 4, 1, 1, teeth, right);
        pxFlip(g, x, y, 23, 4, 1, 1, teeth, right);
        pxFlip(g, x, y, 25, 4, 1, 1, teeth, right);
        pxFlip(g, x, y, 21, 2, 1, 1, eye, right);
        pxFlip(g, x, y, 26, 0, 1, 1, splash, right);      // snout splash droplets
        pxFlip(g, x, y, 27, 2, 1, 1, splash, right);
        pxFlip(g, x, y, 4, 0, 1, 1, splash, right);
    }

    private static void pxFlip(GuiGraphics g, int x, int y, int gx, int gy, int gw, int gh, int col, boolean right) {
        int sx = right ? x + gx : x + (27 - gx - gw);
        g.fill(sx, y + gy, sx + gw, y + gy + gh, col);
    }

    private static void drawBlueRaptorPixel(GuiGraphics g, int x, int y, int stripe, int stride) {
        int slate = 0xFF3F5870;
        int dark = 0xFF1F3042;
        int belly = 0xFFBFD7EA;
        int hi = 0xFF7DD3FC;
        // Balanced tail w/ glowing Blue racing tip
        g.fill(x - 10, y + 4, x - 3, y + 5, dark);
        g.fill(x - 7, y + 5, x - 1, y + 6, slate);
        g.fill(x - 6, y + 4, x - 2, y + 5, stripe);
        g.fill(x - 1, y + 4, x + 3, y + 7, slate);
        // Torso + belly + bright racing stripe
        g.fill(x + 2, y + 3, x + 10, y + 7, slate);
        g.fill(x + 3, y + 6, x + 9, y + 8, belly);
        g.fill(x + 1, y + 4, x + 10, y + 5, stripe);
        g.fill(x + 3, y + 3, x + 8, y + 4, hi);
        // Clawed forearm
        g.fill(x + 8, y + 6, x + 11, y + 7, dark);
        g.fill(x + 11, y + 7, x + 12, y + 8, 0xFFFFFFFF);
        // Sleek raptor head, glowing eye & teeth glint
        g.fill(x + 9, y + 1, x + 12, y + 4, slate);
        g.fill(x + 10, y, x + 17, y + 3, slate);
        g.fill(x + 11, y, x + 16, y + 1, hi);
        g.fill(x + 13, y + 1, x + 14, y + 2, Theme.AMBER_GOLD);
        g.fill(x + 12, y + 3, x + 17, y + 4, dark);
        g.fill(x + 14, y + 3, x + 15, y + 4, 0xFFFFFFFF);
        // Sprinting legs w/ sickle claws
        g.fill(x + 2 + stride, y + 7, x + 4 + stride, y + 10, dark);
        g.fill(x + 2 + stride, y + 10, x + 5 + stride, y + 11, slate);
        g.fill(x + 6 - stride, y + 7, x + 8 - stride, y + 10, dark);
        g.fill(x + 6 - stride, y + 10, x + 9 - stride, y + 11, slate);
    }

    private static void drawPterodactylPixel(GuiGraphics g, int x, int y, int accent, int wing) {
        int body = 0xFF9A3412;
        int dark = 0xFF7C2D12;
        int crest = 0xFFFDE047;
        int glow = 0xFFFFFFFF;
        // Back wing wider sweep
        g.fill(x - 4, y + 2 + (wing / 2), x + 5, y + 4, dark);
        g.fill(x - 8, y + 1 + wing, x - 2, y + 3 + (wing / 2), accent);
        g.fill(x - 10, y + wing, x - 6, y + 2 + wing, crest);
        // Sleek body
        g.fill(x + 2, y + 3, x + 11, y + 6, body);
        g.fill(x + 1, y + 4, x + 3, y + 5, dark);
        // Front wing arching dynamically
        g.fill(x + 3, y + 1 - wing, x + 12, y + 3 - wing, accent);
        g.fill(x + 5, y - wing, x + 11, y + 1 - wing, crest);
        g.fill(x + 7, y - wing, x + 9, y + 1 - wing, glow);
        // Sharp head crest, bright eye & long beak
        g.fill(x + 8, y, x + 12, y + 3, dark);
        g.fill(x + 9, y, x + 11, y + 1, crest);
        g.fill(x + 11, y + 2, x + 15, y + 5, body);
        g.fill(x + 13, y + 2, x + 14, y + 3, 0xFFFFFBEB);
        g.fill(x + 15, y + 3, x + 21, y + 4, crest);
        g.fill(x + 15, y + 4, x + 19, y + 5, accent);
    }

    private static void drawForestDinoPixel(GuiGraphics g, int x, int y, int lightGreen, int step) {
        int dark = 0xFF0A3A1E;
        int mid = 0xFF15803D;
        int hi = 0xFF86EFAC;
        int belly = 0xFFDCFCE7;
        // Swaying tail
        g.fill(x - 9, y + 5, x - 2, y + 6, dark);
        g.fill(x - 6, y + 6, x, y + 7, mid);
        // Chunky body + bright dorsal spines + belly
        g.fill(x, y + 3, x + 10, y + 7, mid);
        g.fill(x + 1, y + 1, x + 3, y + 3, dark);
        g.fill(x + 4, y + 1, x + 6, y + 3, hi);
        g.fill(x + 7, y + 2, x + 9, y + 3, dark);
        g.fill(x + 1, y + 6, x + 9, y + 8, belly);
        g.fill(x + 2, y + 4, x + 8, y + 5, lightGreen);
        // Neck & head w/ rim highlight
        g.fill(x + 8, y + 1, x + 12, y + 5, mid);
        g.fill(x + 9, y, x + 16, y + 3, lightGreen);
        g.fill(x + 10, y, x + 15, y + 1, hi);
        g.fill(x + 13, y + 1, x + 14, y + 2, Theme.AMBER_GOLD);
        g.fill(x + 10, y + 3, x + 15, y + 4, dark);
        g.fill(x + 13, y + 3, x + 14, y + 4, 0xFFFFFFFF);
        // Heavy alternating stomping legs
        g.fill(x + 1 + step, y + 8, x + 4 + step, y + 11, dark);
        g.fill(x + 7 - step, y + 8, x + 10 - step, y + 11, dark);
    }

    public static void drawGiveawayCard(GuiGraphics g, Minecraft mc, int x, int y, float scale) {
        GiveawayManager gm = GiveawayManager.get();
        Theme.SquadTheme th = Theme.active();
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);

        // Dark translucent floating panel matching reference screenshot
        g.fill(0, 0, GIVEAWAY_W, GIVEAWAY_H, 0xCC12171D);
        // Header strip
        g.fill(0, 0, GIVEAWAY_W, 17, 0xCC24292E);
        String title = gm.hudTitle == null || gm.hudTitle.isBlank() ? "Jurassic Giveaways" : gm.hudTitle;
        g.drawString(mc.font, title, 7, 5, 0xFFFFFFFF, false);

        // Clock icon + live timer on right
        String timer = gm.getRemainingTimerText();
        int tx = GIVEAWAY_W - mc.font.width(timer) - 7;
        g.fill(tx - 11, 4, tx - 3, 12, Theme.AMBER_GOLD);
        g.fill(tx - 9, 6, tx - 5, 10, 0xFF1E3A8A);
        g.drawString(mc.font, timer, tx, 5, 0xFFFFFFFF, false);

        // Cyan/accent shrinking progress bar under header
        float prog = gm.getTimerProgress();
        g.fill(0, 17, GIVEAWAY_W, 19, 0x6638BDF8);
        g.fill(0, 17, Math.max(2, Math.round(GIVEAWAY_W * prog)), 19, th.accent);

        // Game icon + name (left) and gold bar + Prize (right)
        g.fill(7, 25, 14, 30, gm.selectedGame.category.color);
        g.fill(9, 23, 12, 25, Theme.AMBER_GOLD);
        g.drawString(mc.font, gm.selectedGame.title, 18, 24, Theme.CREAM_TEXT, false);

        String pz = gm.prize == null || gm.prize.isBlank() ? "50M" : gm.prize;
        if (pz.length() > 10) pz = pz.substring(0, 10);
        int px = GIVEAWAY_W - mc.font.width(pz) - 7;
        g.fill(px - 11, 25, px - 3, 30, Theme.AMBER_GOLD);
        g.fill(px - 10, 26, px - 4, 28, 0xFFFFFCE8);
        g.drawString(mc.font, pz, px, 24, Theme.AMBER_GOLD, false);

        // Green left-bar "!join <ingame name>" pill
        g.fill(7, 36, GIVEAWAY_W - 7, 50, 0x5522422B);
        g.fill(7, 36, 9, 50, Theme.JUNGLE_GREEN);
        String kw = gm.joinWord == null || gm.joinWord.isBlank() ? "!join" : gm.joinWord;
        g.drawString(mc.font, kw, 14, 40, Theme.JUNGLE_GREEN, false);
        g.drawString(mc.font, gm.joinByIgn ? " <ingame name>" : " (chat)", 14 + mc.font.width(kw), 40, 0xFFD1D5DB, false);

        // Live entrant status header
        g.fill(7, 53, GIVEAWAY_W - 7, 54, 0x33FFFFFF);
        g.fill(8, 59, 11, 62, Theme.JUNGLE_GREEN);
        String st = gm.entrants.isEmpty() ? "Be the first to join!" : ("LATEST JOINED (" + gm.entrants.size() + ")");
        g.drawString(mc.font, st, 15, 57, gm.entrants.isEmpty() ? 0xFFD1D5DB : th.accentSoft, false);

        // Latest 5 joined entrants (most recent at top)
        int total = gm.entrants.size();
        int shown = Math.min(5, total);
        int ry = 69;
        for (int i = 0; i < shown; i++) {
            String ign = gm.entrants.get(total - 1 - i);
            float fx = gm.getJoinEffectAlpha(ign);
            if (fx > 0.02f) {
                // Pulsing electric-blue glow + bright cyan sweep bar on newly joined username
                int bgAlpha = Math.min(180, Math.round(fx * 135f));
                int bgCol = (bgAlpha << 24) | 0x0EA5E9;
                g.fill(6, ry - 1, GIVEAWAY_W - 6, ry + 9, bgCol);
                g.fill(6, ry - 1, 8, ry + 9, Theme.withAlpha(0xFF38BDF8, Math.min(1f, fx + 0.2f)));
                int sweepX = 8 + (int) (((System.currentTimeMillis() / 6) % Math.max(20, GIVEAWAY_W - 24)));
                g.fill(sweepX, ry - 1, Math.min(GIVEAWAY_W - 6, sweepX + 10), ry + 9, Theme.withAlpha(0xFFBAE6FD, fx * 0.45f));
            } else if (i == 0) {
                g.fill(6, ry - 1, GIVEAWAY_W - 6, ry + 9, 0x2238BDF8);
            }
            gm.drawSkinHead(g, ign, 10, ry, 1);
            String disp = ign.length() > 16 ? ign.substring(0, 16) : ign;
            int nameCol = fx > 0.15f ? 0xFF7DD3FC : (i == 0 ? Theme.AMBER_GOLD : 0xFFE5E7EB);
            g.drawString(mc.font, disp, 21, ry, nameCol, false);
            String tag = i == 0 ? "NEW" : ("#" + (total - i));
            int tagCol = fx > 0.15f ? 0xFFFFFFFF : (i == 0 ? Theme.JUNGLE_GREEN : 0xFF94A3B8);
            g.drawString(mc.font, tag, GIVEAWAY_W - mc.font.width(tag) - 8, ry, tagCol, false);
            ry += 10;
        }

        g.pose().popMatrix();
    }

    public static void triggerCrosshairInteract() {
        crosshairInteractMs = System.currentTimeMillis();
    }

    public static void renderCustomCrosshair(GuiGraphics g, DeltaTracker tracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen != null || mc.player == null) return;

        Theme.SquadTheme th = Theme.active();
        int cx = g.guiWidth() / 2;
        int cy = g.guiHeight() / 2;
        long nowMs = System.currentTimeMillis();
        long elapsed = nowMs - crosshairInteractMs;
        float ip = (crosshairInteractMs > 0L && elapsed >= 0L && elapsed < CROSSHAIR_INTERACT_MS)
                ? (elapsed / (float) CROSSHAIR_INTERACT_MS)
                : -1f;

        // Sleek smooth shockwave ring + theme-matched particle burst when interacting with levers, buttons, etc.
        if (ip >= 0f) {
            float ease = 1f - (1f - ip) * (1f - ip) * (1f - ip);
            float fade = (1f - ip) * (1f - ip * 0.35f);
            int ringR = 8 + Math.round(ease * 10f);
            int innerR = Math.max(4, ringR - 1);
            int rimCol = Theme.withAlpha(th.accentSoft, fade * 0.85f);
            int haloCol = Theme.withAlpha(th.accent, fade * 0.34f);

            // Smooth 32-point 1px shockwave ring (NO chunky 3x3 blocks!)
            for (int i = 0; i < 32; i++) {
                double ang = (Math.PI * 2.0 * i) / 32.0;
                int px = cx + (int) Math.round(Math.cos(ang) * ringR);
                int py = cy + (int) Math.round(Math.sin(ang) * ringR);
                int hx = cx + (int) Math.round(Math.cos(ang) * innerR);
                int hy = cy + (int) Math.round(Math.sin(ang) * innerR);
                g.fill(hx, hy, hx + 1, hy + 1, haloCol);
                g.fill(px, py, px + 1, py + 1, rimCol);
            }

            // Theme-matched radial burst particles
            int spBase = 9 + Math.round(ease * 11f);
            switch (th) {
                case BLUE -> {
                    // Velo: fiery cyan & amber sparks shooting outward
                    for (int i = 0; i < 6; i++) {
                        double ang = (Math.PI * 2.0 * i) / 6.0 + 0.3;
                        int sx = cx + (int) Math.round(Math.cos(ang) * (spBase + (i % 2) * 2));
                        int sy = cy + (int) Math.round(Math.sin(ang) * (spBase + (i % 2) * 2));
                        int sc = (i % 2 == 0) ? 0xFFF97316 : 0xFFE0F2FE;
                        g.fill(sx, sy, sx + 1, sy + 1, Theme.withAlpha(sc, fade * 0.95f));
                    }
                }
                case ECHO -> {
                    // Star: 4 crisp twinkling golden starlight crosses
                    for (int i = 0; i < 4; i++) {
                        double ang = (Math.PI * 0.5 * i) + Math.PI * 0.25;
                        int sx = cx + (int) Math.round(Math.cos(ang) * (spBase + 1));
                        int sy = cy + (int) Math.round(Math.sin(ang) * (spBase + 1));
                        int sc = Theme.withAlpha(0xFFFEF08A, fade * 0.92f);
                        g.fill(sx - 1, sy, sx + 2, sy + 1, sc);
                        g.fill(sx, sy - 1, sx + 1, sy + 2, sc);
                        g.fill(sx, sy, sx + 1, sy + 1, Theme.withAlpha(0xFFFFFFFF, fade));
                    }
                }
                case DELTA -> {
                    // Ogre: tiny glowing lime firefly spores & emerald leaves lifting softly
                    for (int i = 0; i < 6; i++) {
                        double ang = (Math.PI * 2.0 * i) / 6.0 - 0.2;
                        int sx = cx + (int) Math.round(Math.cos(ang) * spBase);
                        int sy = cy + (int) Math.round(Math.sin(ang) * spBase - ease * 3f);
                        int sc = (i % 2 == 0) ? 0xFFBEF264 : 0xFF4ADE80;
                        g.fill(sx, sy, sx + 1, sy + 1, Theme.withAlpha(sc, fade * 0.95f));
                    }
                }
                case CHARLIE -> {
                    // Grim: tiny glossy popped bubbles drifting outward & slightly upward
                    for (int i = 0; i < 4; i++) {
                        double ang = (Math.PI * 0.5 * i) + 0.5;
                        int sx = cx + (int) Math.round(Math.cos(ang) * (spBase + 1));
                        int sy = cy + (int) Math.round(Math.sin(ang) * spBase - ease * 2.5f);
                        g.fill(sx, sy, sx + 2, sy + 2, Theme.withAlpha(0xFF67E8F9, fade * 0.72f));
                        g.fill(sx, sy, sx + 1, sy + 1, Theme.withAlpha(0xFFFFFFFF, fade * 0.96f));
                    }
                }
            }
        }

        // Subtle brief pop when interacting
        float popScale = (ip >= 0f) ? (1.0f + (1f - ip) * 0.28f) : 1.0f;
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(popScale, popScale);

        // Two-pass draw: 1px dark shadow behind crisp theme icon for high visibility on bright skies
        for (int pass = 0; pass < 2; pass++) {
            boolean sh = (pass == 0);
            int ox = sh ? 1 : 0;
            int oy = sh ? 1 : 0;
            int sd = 0xAA04060A;
            switch (th) {
                case BLUE -> {
                    // VELO: Compact 11x11 crosshair pointing at a tiny crisp mini meteor
                    int tickCol = sh ? sd : 0xFF38BDF8;
                    int tipCol = sh ? sd : 0xFFE0F2FE;
                    // 4 tight 2px targeting ticks framing the mini meteor
                    g.fill(-5 + ox, oy, -4 + ox, 1 + oy, tickCol);
                    g.fill(-4 + ox, oy, -3 + ox, 1 + oy, tipCol);
                    g.fill(4 + ox, oy, 5 + ox, 1 + oy, tipCol);
                    g.fill(5 + ox, oy, 6 + ox, 1 + oy, tickCol);
                    g.fill(ox, -5 + oy, 1 + ox, -4 + oy, tickCol);
                    g.fill(ox, -4 + oy, 1 + ox, -3 + oy, tipCol);
                    g.fill(ox, 4 + oy, 1 + ox, 5 + oy, tipCol);
                    g.fill(ox, 5 + oy, 1 + ox, 6 + oy, tickCol);
                    // Short tapered meteor tail streaking from top-left
                    g.fill(-3 + ox, -3 + oy, -2 + ox, -2 + oy, sh ? sd : 0xCCDC2626);
                    g.fill(-2 + ox, -2 + oy, -1 + ox, -1 + oy, sh ? sd : 0xFFF97316);
                    // Compact 3x3 diamond meteor head with white-hot core
                    g.fill(-1 + ox, -1 + oy, ox, oy, sh ? sd : 0xFFFDE047);
                    g.fill(ox, -1 + oy, 1 + ox, oy, sh ? sd : 0xFFF97316);
                    g.fill(ox, 1 + oy, 1 + ox, 2 + oy, sh ? sd : 0xFFEA580C);
                    g.fill(-1 + ox, oy, ox, 1 + oy, sh ? sd : 0xFFF97316);
                    g.fill(1 + ox, oy, 2 + ox, 1 + oy, sh ? sd : 0xFFEA580C);
                    g.fill(ox, oy, 1 + ox, 1 + oy, sh ? sd : 0xFFFFFFFF);
                }
                case ECHO -> {
                    // STAR: Sculpted pixel-art Saturn w/ diagonal golden ring + shaded sphere + twinkling star pip!
                    int rBack = sh ? sd : 0xFFD97706;
                    int rGold = sh ? sd : 0xFFFEF08A;
                    int rSoft = sh ? sd : 0xFFFDBA74;
                    // Back ring sweeping top-right behind planet
                    g.fill(2 + ox, -3 + oy, 5 + ox, -2 + oy, rBack);
                    g.fill(4 + ox, -4 + oy, 7 + ox, -3 + oy, rSoft);
                    g.fill(6 + ox, -3 + oy, 8 + ox, -2 + oy, rGold);
                    // Planet sphere (smooth shaded 7x7 round body)
                    g.fill(-2 + ox, -3 + oy, 3 + ox, 4 + oy, sh ? sd : 0xFF9A3412);
                    g.fill(-3 + ox, -2 + oy, 4 + ox, 3 + oy, sh ? sd : 0xFFEA580C);
                    g.fill(-2 + ox, -2 + oy, 2 + ox, 2 + oy, sh ? sd : 0xFFFB923C);
                    g.fill(-2 + ox, -2 + oy, 1 + ox, oy, sh ? sd : 0xFFFDBA74);
                    // Subtle cream cloud stripe
                    g.fill(-3 + ox, -1 + oy, 3 + ox, oy, sh ? sd : 0xFFFED7AA);
                    // Front tilted golden ring crossing smoothly from bottom-left to right
                    g.fill(-7 + ox, 3 + oy, -4 + ox, 4 + oy, rSoft);
                    g.fill(-5 + ox, 2 + oy, -1 + ox, 3 + oy, rGold);
                    g.fill(-2 + ox, 1 + oy, 3 + ox, 2 + oy, rGold);
                    g.fill(2 + ox, oy, 6 + ox, 1 + oy, rSoft);
                    g.fill(5 + ox, -1 + oy, 7 + ox, oy, rGold);
                    // Tiny orbiting star glint top-left
                    g.fill(-6 + ox, -5 + oy, -5 + ox, -4 + oy, sh ? sd : 0xFFFFFFFF);
                    // Crisp white center aim pip
                    g.fill(ox, oy, 1 + ox, 1 + oy, sh ? sd : 0xFFFFFFFF);
                }
                case DELTA -> {
                    // OGRE: Sculpted tiered emerald pine tree w/ bark trunk, drooping boughs & firefly pips!
                    int darkP = sh ? sd : 0xFF064E3B;
                    int midP = sh ? sd : 0xFF15803D;
                    int hiP = sh ? sd : 0xFF4ADE80;
                    int topP = sh ? sd : 0xFF86EFAC;
                    // Shaded tapered bark trunk
                    g.fill(-1 + ox, 4 + oy, 2 + ox, 7 + oy, sh ? sd : 0xFF451A03);
                    g.fill(ox, 4 + oy, 1 + ox, 7 + oy, sh ? sd : 0xFF92400E);
                    // Bottom drooping bough tier
                    g.fill(-5 + ox, 3 + oy, 6 + ox, 4 + oy, darkP);
                    g.fill(-4 + ox, 1 + oy, 5 + ox, 3 + oy, midP);
                    g.fill(-5 + ox, 3 + oy, -3 + ox, 5 + oy, darkP);
                    g.fill(4 + ox, 3 + oy, 6 + ox, 5 + oy, darkP);
                    g.fill(-4 + ox, 1 + oy, ox, 2 + oy, hiP);
                    // Middle sculpted tier
                    g.fill(-4 + ox, oy, 5 + ox, 1 + oy, darkP);
                    g.fill(-3 + ox, -2 + oy, 4 + ox, oy, midP);
                    g.fill(-3 + ox, -2 + oy, ox, -1 + oy, hiP);
                    // Top crown + glowing spire
                    g.fill(-2 + ox, -4 + oy, 3 + ox, -2 + oy, midP);
                    g.fill(-1 + ox, -6 + oy, 2 + ox, -4 + oy, hiP);
                    g.fill(ox, -7 + oy, 1 + ox, -5 + oy, topP);
                    g.fill(ox, -8 + oy, 1 + ox, -7 + oy, sh ? sd : 0xFFFEF08A);
                    // Flanking tiny golden firefly pips
                    g.fill(-7 + ox, -1 + oy, -6 + ox, oy, sh ? sd : 0xFFBEF264);
                    g.fill(7 + ox, -4 + oy, 8 + ox, -3 + oy, sh ? sd : 0xFFFEF08A);
                    // Crisp center aim pip
                    g.fill(ox, oy, 1 + ox, 1 + oy, sh ? sd : 0xFFFFFFFF);
                }
                case CHARLIE -> {
                    // GRIM: Smooth 11x11 glossy ocean bubble w/ aqua rim, double glint & micro-bubble pip!
                    if (!sh) {
                        // Soft translucent underwater tint inside bubble
                        g.fill(-4, -3, 5, 4, 0x262DD4BF);
                        g.fill(-3, -4, 4, 5, 0x262DD4BF);
                    }
                    int rimDark = sh ? sd : 0xFF0D9488;
                    int rimMid = sh ? sd : 0xFF2DD4BF;
                    int rimHi = sh ? sd : 0xFF67E8F9;
                    // Smooth 11x11 circular bubble perimeter
                    g.fill(-2 + ox, -5 + oy, 3 + ox, -4 + oy, rimHi);
                    g.fill(-2 + ox, 5 + oy, 3 + ox, 6 + oy, rimDark);
                    g.fill(-5 + ox, -2 + oy, -4 + ox, 3 + oy, rimHi);
                    g.fill(5 + ox, -2 + oy, 6 + ox, 3 + oy, rimMid);
                    g.fill(-4 + ox, -4 + oy, -2 + ox, -3 + oy, rimHi);
                    g.fill(-4 + ox, -3 + oy, -3 + ox, -2 + oy, rimHi);
                    g.fill(3 + ox, -4 + oy, 5 + ox, -3 + oy, rimMid);
                    g.fill(4 + ox, -3 + oy, 5 + ox, -2 + oy, rimMid);
                    g.fill(-4 + ox, 4 + oy, -2 + ox, 5 + oy, rimMid);
                    g.fill(-4 + ox, 3 + oy, -3 + ox, 4 + oy, rimMid);
                    g.fill(3 + ox, 4 + oy, 5 + ox, 5 + oy, rimDark);
                    g.fill(4 + ox, 3 + oy, 5 + ox, 4 + oy, rimDark);
                    // Glossy curved white specular glint arc (top-left)
                    g.fill(-3 + ox, -2 + oy, -2 + ox, oy, sh ? sd : 0xFFFFFFFF);
                    g.fill(-2 + ox, -3 + oy, ox, -2 + oy, sh ? sd : 0xFFFFFFFF);
                    g.fill(-1 + ox, -3 + oy, 1 + ox, -2 + oy, sh ? sd : 0xFFCFFAFE);
                    // Subtle mint bounce reflection (bottom-right)
                    g.fill(2 + ox, 2 + oy, 4 + ox, 3 + oy, sh ? sd : 0xFF99F6E4);
                    g.fill(3 + ox, 1 + oy, 4 + ox, 2 + oy, sh ? sd : 0xFF67E8F9);
                    // Tiny rising micro-bubble floating top-right
                    g.fill(6 + ox, -6 + oy, 8 + ox, -4 + oy, sh ? sd : 0xFF67E8F9);
                    g.fill(6 + ox, -6 + oy, 7 + ox, -5 + oy, sh ? sd : 0xFFFFFFFF);
                    // Crisp white center aim pip
                    g.fill(ox, oy, 1 + ox, 1 + oy, sh ? sd : 0xFFFFFFFF);
                }
            }
        }

        g.pose().popMatrix();
    }

}
