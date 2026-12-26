package com.jurassicpay;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.lwjgl.glfw.GLFW;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.fabricmc.loader.api.FabricLoader;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.ArrayList;
import java.util.List;

/**
 * Centered floating Indo'sPark / Jurassic Reborn popup dashboard (MC 1.21.11 API compliant).
 * 7 tabs: Main, Safety, Animations, Alerts, Logs, Hotkeys, Settings.
 * Uses custom dark-themed clickable hitboxes (zero vanilla grey buttons overlapping bottom strips).
 */
public class SettingsScreen extends Screen {
    public enum Tab {
        MAIN("Main", true),
        HISTORY("History", true),
        SAFETY("Payment Settings", false),
        ALERTS_FX("Alerts & FX", true),
        STREAM_CHAT("Stream Chat", true),
        HOTKEYS("Hotkeys", true),
        THEMES("Themes", true),
        SETTINGS("Settings", true);

        public final String label;
        public final boolean showInBar;
        Tab(String label, boolean showInBar) {
            this.label = label;
            this.showInBar = showInBar;
        }
    }

    private record HitRect(int x, int y, int w, int h, Runnable action) {
        boolean contains(double mx, double my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }
    }

    private final Screen parent;
    private Tab activeTab = Tab.MAIN;
    private KeyMapping rebindingKey = null;
    private YearMonth historyMonth = YearMonth.now();
    private LocalDate selectedHistoryDay = LocalDate.now();
    private boolean historyShowLosses = false;
    private final List<HitRect> hitboxes = new ArrayList<>();
    private int sliderX, sliderY, sliderW, sliderH;
    private boolean draggingSlider = false;
    private final float[] themeHoverAnim = new float[4];
    private long lastThemeAnimMs = System.currentTimeMillis();
    private EditBox channelBox;
    private EditBox prizeBox;
    private EditBox apexMinBox;
    private EditBox bigMinBox;

    // Floating popup bounds calculated per frame/init
    private int wx, wy, ww, wh;
    private static final int HEADER_H = 24;
    private static final int FOOTER_H = 22;

    public SettingsScreen(Screen parent) {
        super(Component.literal("Jurassic Reborn"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        computeWindowBounds();
        StreamChatClient sc = StreamChatClient.get();
        GiveawayManager gm = GiveawayManager.get();

        channelBox = new EditBox(font, 0, 0, 100, 16, Component.literal("Channel"));
        channelBox.setMaxLength(32);
        channelBox.setValue(sc.channel == null ? "" : sc.channel);
        channelBox.setHint(Component.literal("channel name"));
        channelBox.setResponder(v -> {
            String clean = v == null ? "" : v.trim().toLowerCase().replaceAll("^[@#]", "");
            sc.channel = clean;
        });
        channelBox.setVisible(false);
        channelBox.active = false;
        addRenderableWidget(channelBox);

        prizeBox = new EditBox(font, 0, 0, 80, 16, Component.literal("Prize"));
        prizeBox.setMaxLength(40);
        prizeBox.setValue(gm.prize == null ? "" : gm.prize);
        prizeBox.setHint(Component.literal("e.g. $500M"));
        prizeBox.setResponder(v -> gm.prize = v == null ? "" : v);
        prizeBox.setVisible(false);
        prizeBox.active = false;
        addRenderableWidget(prizeBox);

        JurassicPayConfig cfg = JurassicPayConfig.get();
        apexMinBox = new EditBox(font, 0, 0, 56, 15, Component.literal("Apex Min"));
        apexMinBox.setMaxLength(16);
        apexMinBox.setValue(cfg.minApexPopupThreshold == null ? "0" : cfg.minApexPopupThreshold);
        apexMinBox.setHint(Component.literal("e.g. 25M"));
        apexMinBox.setResponder(v -> {
            String clean = v == null ? "" : v.trim().replace("$", "").replace(",", "");
            if (clean.isEmpty()) {
                cfg.minApexPopupThreshold = "0";
                cfg.save();
            } else {
                BigDecimal parsed = Money.parseCompact(clean);
                if (parsed != null && parsed.signum() >= 0) {
                    cfg.minApexPopupThreshold = clean;
                    cfg.save();
                }
            }
        });
        apexMinBox.setVisible(false);
        apexMinBox.active = false;
        addRenderableWidget(apexMinBox);

        bigMinBox = new EditBox(font, 0, 0, 56, 15, Component.literal("Big FX Min"));
        bigMinBox.setMaxLength(16);
        bigMinBox.setValue(cfg.bigPopupThreshold == null ? "500M" : cfg.bigPopupThreshold);
        bigMinBox.setHint(Component.literal("e.g. 250M"));
        bigMinBox.setResponder(v -> {
            String clean = v == null ? "" : v.trim().replace("$", "").replace(",", "");
            if (!clean.isEmpty()) {
                BigDecimal parsed = Money.parseCompact(clean);
                if (parsed != null && parsed.signum() > 0) {
                    cfg.bigPopupThreshold = clean;
                    cfg.save();
                }
            }
        });
        bigMinBox.setVisible(false);
        bigMinBox.active = false;
        addRenderableWidget(bigMinBox);
    }

    private void computeWindowBounds() {
        ww = Math.max(410, Math.min(650, Math.round(width * 0.88f)));
        wh = Math.max(240, Math.min(390, Math.round(height * 0.84f)));
        wx = (width - ww) / 2;
        wy = (height - wh) / 2;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();
        if (activeTab == Tab.ALERTS_FX && sliderW > 0
                && mx >= sliderX && mx <= sliderX + sliderW
                && my >= sliderY - 4 && my <= sliderY + sliderH + 6) {
            draggingSlider = true;
            updateSlider(mx);
            return true;
        }
        for (int i = hitboxes.size() - 1; i >= 0; i--) {
            HitRect hr = hitboxes.get(i);
            if (hr.contains(mx, my)) {
                hr.action().run();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (draggingSlider) {
            updateSlider(event.x());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingSlider) {
            draggingSlider = false;
            JurassicPayConfig.get().save();
            return true;
        }
        return super.mouseReleased(event);
    }

    private void updateSlider(double mx) {
        double v = Math.max(0.0, Math.min(1.0, (mx - sliderX) / (double) Math.max(1, sliderW)));
        JurassicPayConfig.get().animationIntensity = v;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (rebindingKey != null) {
            int code = event.key();
            if (code == GLFW.GLFW_KEY_ESCAPE) {
                rebindingKey = null;
                return true;
            }
            if (code == GLFW.GLFW_KEY_BACKSPACE || code == GLFW.GLFW_KEY_DELETE) {
                rebindingKey.setKey(InputConstants.UNKNOWN);
                Notices.push("Keybind cleared", Theme.AMBER_GOLD);
            } else {
                rebindingKey.setKey(InputConstants.Type.KEYSYM.getOrCreate(code));
                Notices.push("Bound to " + rebindingKey.getTranslatedKeyMessage().getString(), Theme.JUNGLE_GREEN);
            }
            KeyMapping.resetMapping();
            if (minecraft != null && minecraft.options != null) {
                minecraft.options.save();
            }
            rebindingKey = null;
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        computeWindowBounds();
        hitboxes.clear();
        sliderW = 0;

        Theme.SquadTheme th = Theme.active();
        JurassicPayConfig cfg = JurassicPayConfig.get();

        // Dim live Minecraft world behind floating popup
        long nowMs = System.currentTimeMillis();
        double animNow = (nowMs % 86_400_000L) / 1000.0;
        g.fill(0, 0, width, height, 0x88000000);
        // Soft ambient glow shadow + body
        g.fill(wx - 2, wy - 2, wx + ww + 2, wy + wh + 2, Theme.withAlpha(th.accent, 0.10f));
        g.fill(wx + 4, wy + 4, wx + ww + 4, wy + wh + 4, 0xAA000000);
        g.fill(wx, wy, wx + ww, wy + wh, Theme.withAlpha(th.bg, cfg.getPopupOpacity()));
        // Animated theme scenery rendered INSIDE the popup window (clipped strictly inside border)
        drawMenuThemeInsidePopup(g, th, animNow, wx + 1, wy + 1, wx + ww - 1, wy + wh - 1);
        drawBorder(g, wx, wy, ww, wh, Theme.mix(th.border, th.accent, 0.55f));
        // Tactical InGen corner brackets
        int brk = 10;
        int brkCol = Theme.AMBER_GOLD;
        g.fill(wx - 1, wy - 1, wx + brk, wy + 1, brkCol);
        g.fill(wx - 1, wy - 1, wx + 1, wy + brk, brkCol);
        g.fill(wx + ww - brk, wy - 1, wx + ww + 1, wy + 1, brkCol);
        g.fill(wx + ww - 1, wy - 1, wx + ww + 1, wy + brk, brkCol);
        g.fill(wx - 1, wy + wh - 1, wx + brk, wy + wh + 1, brkCol);
        g.fill(wx - 1, wy + wh - brk, wx + 1, wy + wh + 1, brkCol);
        g.fill(wx + ww - brk, wy + wh - 1, wx + ww + 1, wy + wh + 1, brkCol);
        g.fill(wx + ww - 1, wy + wh - brk, wx + ww + 1, wy + wh + 1, brkCol);

        // Header bar with animated sweeping sheen
        g.fill(wx + 1, wy + 1, wx + ww - 1, wy + HEADER_H, Theme.mix(th.bg, th.panel, 0.85f));
        g.fill(wx + 1, wy + 1, wx + ww - 1, wy + 3, Theme.withAlpha(th.accent, 0.25f));
        g.fill(wx + 1, wy + HEADER_H, wx + ww - 1, wy + HEADER_H + 1, Theme.mix(th.border, th.accent, 0.7f));
        float sweep = ((nowMs % 4200L) / 4200f);
        int sheenX = wx + 1 + Math.round(sweep * (ww - 46));
        g.fill(sheenX, wy + HEADER_H, sheenX + 44, wy + HEADER_H + 1, Theme.AMBER_GOLD);

        // Dynamic theme-matched pixel-art dino head emblem right next to Jurassic Reborn
        g.fill(wx + 8, wy + 3, wx + 26, wy + 21, th.sparkBg);
        drawBorder(g, wx + 8, wy + 3, 18, 18, th.accent);
        g.pose().pushMatrix();
        g.pose().translate(wx + 17f, wy + 12.5f);
        g.pose().scale(0.34f, 0.34f);
        drawThemeDinoHead(g, 0, 1, th);
        g.pose().popMatrix();

        g.drawString(font, ParkFont.bold("Jurassic Reborn"), wx + 31, wy + 8, Theme.AMBER_GOLD, false);

        // Top-right credit (scaled smaller using MC 1.21.11 Matrix3x2fStack) + X close button
        int closeX = wx + ww - 20;
        int closeY = wy + 4;
        boolean closeHover = mouseX >= closeX && mouseX <= closeX + 16 && mouseY >= closeY && mouseY <= closeY + 16;
        drawBtn(g, closeX, closeY, 16, 16, "X", closeHover ? Theme.INGEN_RED : th.panel, closeHover ? 0xFFFFFFFF : Theme.CREAM_TEXT, closeHover ? Theme.INGEN_RED : th.border,
                () -> minecraft.setScreen(parent));

        String credit = "Created by indominrex";
        g.pose().pushMatrix();
        float sc = 0.75f;
        g.pose().translate(closeX - 8 - font.width(credit) * sc, wy + 9);
        g.pose().scale(sc, sc);
        g.drawString(font, credit, 0, 0, th.muted, false);
        g.pose().popMatrix();

        // 7-tab pill bar (Safety moved inside Settings -> Payment Settings)
        List<Tab> visibleTabs = new ArrayList<>();
        for (Tab t : Tab.values()) {
            if (t.showInBar) visibleTabs.add(t);
        }
        int tabY = wy + HEADER_H + 6;
        int tabGap = 4;
        int tabH = 16;
        int totalW = ww - 24;
        int tabW = (totalW - (visibleTabs.size() - 1) * tabGap) / visibleTabs.size();
        int tx = wx + 12;
        for (Tab t : visibleTabs) {
            boolean active = (t == activeTab) || (t == Tab.SETTINGS && activeTab == Tab.SAFETY);
            boolean hov = mouseX >= tx && mouseX <= tx + tabW && mouseY >= tabY && mouseY <= tabY + tabH;
            int bg = active ? th.accent : (hov ? Theme.mix(th.panel, th.accent, 0.25f) : th.panel);
            int fg = active ? 0xFF0A1016 : Theme.CREAM_TEXT;
            int bd = active ? th.accent : th.border;
            drawBtn(g, tx, tabY, tabW, tabH, t.label, bg, fg, bd, () -> activeTab = t);
            tx += tabW + tabGap;
        }

        // Content area (strictly above footer strip!)
        int cx = wx + 12;
        int cy = tabY + tabH + 8;
        int cw = ww - 24;
        int ch = (wy + wh - FOOTER_H - 6) - cy;
        int sideW = 104;
        int mainW = cw - sideW - 10;

        if (channelBox != null) {
            boolean show = (activeTab == Tab.STREAM_CHAT);
            channelBox.setVisible(show);
            channelBox.active = show;
            if (!show) channelBox.setFocused(false);
        }
        if (prizeBox != null) {
            boolean show = (activeTab == Tab.STREAM_CHAT);
            prizeBox.setVisible(show);
            prizeBox.active = show;
            if (!show) prizeBox.setFocused(false);
        }
        if (apexMinBox != null) {
            boolean show = (activeTab == Tab.ALERTS_FX);
            apexMinBox.setVisible(show);
            apexMinBox.active = show;
            if (!show) apexMinBox.setFocused(false);
        }
        if (bigMinBox != null) {
            boolean show = (activeTab == Tab.ALERTS_FX);
            bigMinBox.setVisible(show);
            bigMinBox.active = show;
            if (!show) bigMinBox.setFocused(false);
        }

        switch (activeTab) {
            case MAIN -> renderMainTab(g, cx, cy, mainW, sideW, ch, mouseX, mouseY, th);
            case HISTORY -> renderHistoryTab(g, cx, cy, cw, ch, mouseX, mouseY, th);
            case SAFETY -> renderSafetyTab(g, cx, cy, mainW, sideW, ch, th, cfg);
            case ALERTS_FX -> renderAlertsFxTab(g, cx, cy, mainW, sideW, ch, th, cfg);
            case STREAM_CHAT -> renderStreamChatTab(g, cx, cy, cw, ch, th);
            case HOTKEYS -> renderHotkeysTab(g, cx, cy, cw, ch, th);
            case THEMES -> renderThemesTab(g, cx, cy, cw, ch, mouseX, mouseY, th, cfg);
            case SETTINGS -> renderSettingsTab(g, cx, cy, mainW, sideW, ch, th, cfg);
        }

        // Bottom animated Raptor Squad strip (strictly inside footer!)
        if (cfg.showBottomCreatureStrip) {
            int fy = wy + wh - FOOTER_H;
            g.fill(wx + 1, fy, wx + ww - 1, wy + wh - 1, th.stripBg);
            g.fill(wx + 1, fy, wx + ww - 1, fy + 1, Theme.mix(th.bg, th.accent, 0.45f));
            JurassicHud.drawThemeCreatureStrip(g, wx + 1, fy + 1, ww - 2, FOOTER_H - 2, th, true);
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    private void renderMainTab(GuiGraphics g, int x, int y, int mainW, int sideW, int availH, int mx, int my, Theme.SquadTheme th) {
        ProfitTracker pt = ProfitTracker.get();
        BalanceHistory bh = BalanceHistory.get();
        BigDecimal net = pt.getNetProfit();
        int netCol = net.signum() > 0 ? Theme.JUNGLE_GREEN : (net.signum() < 0 ? Theme.INGEN_RED : Theme.CREAM_TEXT);

        long nowMs = System.currentTimeMillis();
        float pulse = 0.55f + 0.45f * (float) Math.sin(nowMs * 0.005);

        // TODAY hero card with subtle accent wash & live status pill
        int sumH = 34;
        g.fill(x, y, x + mainW, y + sumH, th.panel);
        g.fill(x + 1, y + 1, x + mainW / 2, y + sumH - 1, Theme.withAlpha(th.accent, 0.07f));
        g.fill(x + 1, y + 1, x + mainW - 1, y + 2, Theme.withAlpha(th.accent, 0.35f));
        drawBorder(g, x, y, mainW, sumH, Theme.mix(th.border, th.accent, 0.45f));
        g.fill(x, y, x + 3, y + sumH, th.accent);
        g.drawString(font, "TODAY'S PROFIT", x + 10, y + 4, th.muted, false);
        g.pose().pushMatrix();
        g.pose().translate(x + 10f, y + 15f);
        g.pose().scale(1.18f, 1.18f);
        g.drawString(font, ParkFont.bold(Money.formatSigned(net)), 0, 0, netCol, false);
        g.pose().popMatrix();
        String track = pt.tracking ? "LIVE" : "PAUSED";
        int badgeCol = pt.tracking ? Theme.JUNGLE_GREEN : Theme.AMBER_GOLD;
        int pillW = font.width(track) + 18;
        int pillX = x + mainW - pillW - 8;
        int pillY = y + 9;
        drawRoundedPill(g, pillX, pillY, pillW, 15, 5, Theme.withAlpha(badgeCol, 0.14f), Theme.withAlpha(badgeCol, 0.65f));
        g.fill(pillX + 6, pillY + 6, pillX + 9, pillY + 9, Theme.withAlpha(badgeCol, pt.tracking ? pulse : 0.9f));
        g.drawString(font, track, pillX + 12, pillY + 4, badgeCol, false);

        // Connected TODAY BALANCE chart
        int chartLabelY = y + sumH + 6;
        g.drawString(font, "TODAY BALANCE", x, chartLabelY, Theme.CREAM_TEXT, false);
        String tag = "Daily graph";
        g.drawString(font, tag, x + mainW - font.width(tag), chartLabelY, th.muted, false);

        int chartY = chartLabelY + 11;
        int btnH = 18;
        int btnY = y + availH - btnH;
        int statsY = btnY - 28;
        int chartH = Math.max(52, statsY - chartY - 14);
        int chartW = mainW - 46;

        g.fill(x, chartY, x + chartW, chartY + chartH, th.sparkBg);
        drawBorder(g, x, chartY, chartW, chartH, th.border);

        // Subtle horizontal dashed gridlines
        for (int r = 1; r <= 3; r++) {
            int gy = chartY + (chartH * r) / 4;
            for (int dx = 4; dx < chartW - 4; dx += 6) {
                g.fill(x + dx, gy, x + Math.min(chartW - 2, dx + 3), gy + 1, Theme.withAlpha(0xFFFFFFFF, 0.05f));
            }
        }
        // Time gridlines
        String[] times = {"00:00", "06:00", "12:00", "18:00", "24:00"};
        for (int i = 0; i < times.length; i++) {
            int gx = x + Math.round((chartW - 1) * (i / 4f));
            g.fill(gx, chartY + 1, gx + 1, chartY + chartH - 1, Theme.mix(th.sparkBg, 0xFFFFFFFF, 0.06f));
            int lx = i == 4 ? gx - font.width(times[i]) : (i == 0 ? gx : gx - font.width(times[i]) / 2);
            g.drawString(font, times[i], lx, chartY + chartH + 2, th.muted, false);
        }

        // Build chart points anchored at $0 so line is ALWAYS connected
        List<BalanceHistory.Point> raw = bh.points;
        double minV = 0, maxV = 1, curV = net.doubleValue();
        for (BalanceHistory.Point p : raw) {
            minV = Math.min(minV, p.value());
            maxV = Math.max(maxV, p.value());
        }
        minV = Math.min(minV, curV);
        maxV = Math.max(maxV, curV);
        if (Math.abs(maxV - minV) < 1.0) { minV -= 100; maxV += 100; }
        double padV = (maxV - minV) * 0.16;
        minV -= padV;
        maxV += padV;

        int zeroY = chartY + chartH - (int) Math.round(((0 - minV) / (maxV - minV)) * (chartH - 14)) - 7;
        g.fill(x + 1, zeroY, x + chartW - 1, zeroY + 1, Theme.withAlpha(Theme.AMBER_GOLD, 0.40f));

        // Y-axis labels
        g.drawString(font, Money.format(BigDecimal.valueOf(maxV)), x + chartW + 3, chartY + 2, th.muted, false);
        g.drawString(font, Money.format(BigDecimal.valueOf(minV)), x + chartW + 3, chartY + chartH - 9, th.muted, false);

        int lastPx = x + 6;
        int lastPy = zeroY;
        int lineCol = net.signum() < 0 ? Theme.INGEN_RED : th.accent;
        int fillCol = Theme.withAlpha(lineCol, 0.20f);

        if (raw.isEmpty()) {
            // Flat baseline anchored at $0
            drawChartSegment(g, x + 6, zeroY, x + chartW - 16, zeroY, lineCol, fillCol, chartY + chartH - 1);
            lastPx = x + chartW - 16;
            lastPy = zeroY;
        } else {
            int n = raw.size();
            int prevX = x + 6, prevY = zeroY;
            for (int i = 0; i < n; i++) {
                BalanceHistory.Point p = raw.get(i);
                int px = x + 6 + (int) Math.round((i / (double) Math.max(1, n - 1)) * (chartW - 22));
                int py = chartY + chartH - (int) Math.round(((p.value() - minV) / (maxV - minV)) * (chartH - 14)) - 7;
                drawChartSegment(g, prevX, prevY, px, py, lineCol, fillCol, chartY + chartH - 1);
                if (i < n - 1) g.fill(px - 1, py - 1, px + 2, py + 2, Theme.AMBER_GOLD);
                prevX = px;
                prevY = py;
            }
            lastPx = prevX;
            lastPy = prevY;
        }

        // Current balance Y-axis pill
        int yPillY = Math.max(chartY, Math.min(chartY + chartH - 11, lastPy - 5));
        g.fill(x + chartW + 2, yPillY, x + mainW, yPillY + 11, lineCol);
        String yPillTxt = pt.hasBalance() ? Money.format(pt.getBalance()) : Money.formatSigned(net);
        g.drawString(font, yPillTxt, x + chartW + 4, yPillY + 2, 0xFF0A1016, false);

        // Subtle pulsing radar ring at live tip + dino tracker
        int tipRad = 3 + (int) Math.round(pulse * 2.0);
        g.fill(lastPx - tipRad, lastPy - tipRad, lastPx + tipRad + 1, lastPy + tipRad + 1, Theme.withAlpha(lineCol, 0.24f * pulse));
        g.fill(lastPx - 2, lastPy - 2, lastPx + 3, lastPy + 3, lineCol);
        drawDinoTracker(g, lastPx - 4, lastPy - 12, net.signum() >= 0);

        // 4 framed stat mini-cards with colored top accents
        int gap = 4;
        int cardW = (mainW - gap * 3) / 4;
        String[] sLabels = {"TOTAL NET", "BEST DAY", "WORST DAY", "AVG / DAY"};
        String[] sVals = {Money.formatSigned(net), Money.formatSigned(bh.getBestDay()), Money.formatSigned(bh.getWorstDay()), Money.formatSigned(bh.getAverageDay())};
        int[] sCols = {netCol, Theme.JUNGLE_GREEN, Theme.INGEN_RED, Theme.AMBER_GOLD};
        for (int i = 0; i < 4; i++) {
            int sx = x + i * (cardW + gap);
            g.fill(sx, statsY, sx + cardW, statsY + 23, th.panel);
            drawBorder(g, sx, statsY, cardW, 23, Theme.mix(th.border, sCols[i], 0.35f));
            g.fill(sx + 1, statsY + 1, sx + cardW - 1, statsY + 3, Theme.withAlpha(sCols[i], 0.85f));
            g.drawString(font, sLabels[i], sx + 4, statsY + 5, th.muted, false);
            g.drawString(font, sVals[i], sx + 4, statsY + 13, sCols[i], false);
        }

        // Custom dark themed action buttons lifted cleanly above footer!
        int bw = (mainW - 8) / 2;
        drawBtn(g, x, btnY, bw, btnH, pt.tracking ? "PAUSE SESSION" : "START SESSION", th.panel, Theme.CREAM_TEXT, th.accent,
                pt::toggleTracking);
        drawBtn(g, x + bw + 8, btnY, bw, btnH, "RESET TODAY", th.panel, Theme.INGEN_RED, Theme.INGEN_RED, () -> {
            pt.resetDay();
            bh.points.clear();
            bh.save();
            Notices.push("Park profit reset to $0", th.accent);
        });

        // Right-side IN-GAME BALANCE card + live 3D player skin card (stops cleanly above footer!)
        int rx = x + mainW + 10;
        drawBtn(g, rx, y, sideW, 18, "HUD Editor", th.panel, th.accentSoft, th.accent,
                () -> minecraft.setScreen(new HudEditorScreen(this)));

        // Live In-Game Balance card
        int by = y + 23;
        int balH = 36;
        g.fill(rx, by, rx + sideW, by + balH, Theme.mix(th.panel, Theme.AMBER_GOLD, 0.14f));
        drawBorder(g, rx, by, sideW, balH, Theme.AMBER_GOLD);
        g.fill(rx, by, rx + sideW, by + 2, Theme.AMBER_GOLD);
        g.fill(rx + 6, by + 7, rx + 12, by + 13, Theme.AMBER_GOLD);
        g.fill(rx + 7, by + 8, rx + 11, by + 12, 0xFFFFFCE8);
        String balLbl = pt.hasBalance() ? "BALANCE" : "NET PROFIT";
        g.drawString(font, balLbl, rx + 15, by + 6, th.muted, false);
        String balTxt = pt.hasBalance() ? Money.format(pt.getBalance()) : Money.formatSigned(pt.getNetProfit());
        if (balTxt.length() > 13) balTxt = balTxt.substring(0, 13);
        int balCol = pt.hasBalance() ? Theme.AMBER_GOLD : (pt.getNetProfit().signum() >= 0 ? Theme.JUNGLE_GREEN : Theme.INGEN_RED);
        g.drawString(font, balTxt, rx + sideW / 2 - font.width(balTxt) / 2, by + 20, balCol, false);

        int sy = by + balH + 6;
        int sh = Math.max(48, (y + availH) - sy);
        g.fill(rx, sy, rx + sideW, sy + sh, th.panel);
        g.fill(rx + 1, sy + 1, rx + sideW - 1, sy + sh / 2, Theme.withAlpha(th.accent, 0.06f));
        drawBorder(g, rx, sy, sideW, sh, Theme.mix(th.border, th.accent, 0.45f));
        g.fill(rx, sy, rx + 2, sy + sh, th.accent);
        // Subtle spotlight pedestal ring under avatar
        int podY = sy + sh - 22;
        g.fill(rx + 16, podY, rx + sideW - 16, podY + 2, Theme.withAlpha(th.accent, 0.40f));
        g.fill(rx + 26, podY - 1, rx + sideW - 26, podY + 3, Theme.withAlpha(th.accent, 0.16f));

        if (minecraft != null && minecraft.player != null) {
            int sc = Math.min(42, Math.max(24, sh / 3));
            float lockX = rx + sideW / 2f;
            float lockY = sy + (sh - 18) / 2f;
            // Locked facing forward (pass center instead of mouseX/mouseY)
            InventoryScreen.renderEntityInInventoryFollowsMouse(
                    g, rx + 4, sy + 4, rx + sideW - 4, sy + sh - 18,
                    sc, 0.0625f, lockX, lockY, minecraft.player
            );
            // Draw distinct species pixel-art Dinosaur Head per active theme
            int hx = rx + sideW / 2;
            int hy = sy + (sh - 18) / 2 - Math.round(sc * 0.62f);
            drawThemeDinoHead(g, hx, hy, th);

            String name = minecraft.player.getName().getString();
            g.drawString(font, name, rx + sideW / 2 - font.width(name) / 2, sy + sh - 13, Theme.CREAM_TEXT, false);
        }
    }

    private static final String[] HEAD_BLUE = {
            ".........OOOOOO.........",
            "........OCLLHHCO........",
            "......OOOCMMMMCOOO......",
            ".....OMMMLDDDDLMMMO.....",
            "...OOBBMMLLLLLLMMBBOO...",
            "..OBBLLBMMDDDDMMBLLBBO..",
            ".OBLBBMMOOOOOOOOOMMBBLO.",
            ".OBBBMOOGGPMMMPGGOOBBBO.",
            ".OMBBMOGWPPMMMPWGOOBMMO.",
            "..OMMMOOEEEMMMMEEOOMMO..",
            "...OMMLMMMMMMMMMMLMMO...",
            "...OMMDDDDMLLMMDDDMMO...",
            "...OMMLLDDMLLMMDDLLMO...",
            "..ODMMLLOMMDMMDMOLMMDO..",
            "..ODMMDDDDDDDDDDDDMMDO..",
            "..ODMOOWOOOWWOOOWOOMDO..",
            "..ODMORWWRRWWWRRWORMDO..",
            "...ODMOWWWRRRRWWWOMDO...",
            "....ODMMMMMMMMMMMMDO....",
            ".....OOOOOOOOOOOOOO....."
    };

    private static final String[] HEAD_ECHO = {
            "...........OO...........",
            "..........OCLO..........",
            ".........OCHLCO.........",
            "........OCHHLLCO........",
            ".......OCHHHLLLCO.......",
            "......OOCHHHLLLCOO......",
            "....OODMMHHHHLLMMDOO....",
            "...ODMMLLMMMMMMLLMMDO...",
            "..ODMOOOGGMLLMGGOOOMDO..",
            ".ODMMOGWPMMLMMMPWGOOMDO.",
            ".ODMMOGGPPMMMMMPGGOMMDO.",
            "..ODMMOOEEMMMMMEEOOMDO..",
            "...ODMMMMMLLLLMMMMMDO...",
            ".....OOBBBBHHBBBBOO.....",
            "......OBBBNHHNBBBO......",
            ".......OBBBHHBBBO.......",
            "........OBBHHBBO........",
            ".........OBHHBO.........",
            "..........OHBO..........",
            "...........OO..........."
    };

    private static final String[] HEAD_DELTA = {
            "..OOOOO..........OOOOO..",
            ".OLLMMMO..OOOO..OMMMLLO.",
            "OMLLHHMMOOMLLLMOOMMHHMO.",
            "ODMMMMMMLLMMMMLLMMMMMMDO",
            "ODMSSMMLMSSSSSSMLMSSMMDO",
            "ODMMMMMLLDDDDDDLLMMMMMDO",
            "ODMMOOOGGMMLLMMGGOOOMMDO",
            "ODMMOGGWPMMLLMMPWGOMMMDO",
            "ODMMOGGPPMMMMMMPGGOMMMDO",
            "ODMMMOOEEMMLLMMMEEOMMMDO",
            ".ODMMMMMLLMMMMLLMMMMMDO.",
            "..ODMMMLONNDDNNOLMMMDO..",
            ".ODMMMMDDDDDDDDDDMMMMDO.",
            ".ODMOOWWOOWWWWOOWWOOMDO.",
            ".ODMORWWRRRRRRRRWWRRMDO.",
            ".ODMORRRRTTRRTTRRRROMDO.",
            ".ODMORRWWRTTTTWRRWORMDO.",
            "..ODMOOWWWWOOWWWWOOMDO..",
            "...ODMMMMMMMMMMMMMMDO...",
            "....OOOOOOOOOOOOOOOO...."
    };

    private static final String[] HEAD_CHARLIE = {
            ".......OOOOOOOOOO.......",
            ".....OODMMLLLLMMDOO.....",
            "....ODMMMBBHHBBMMMDO....",
            "...ODMMLLMMMMMMLLMMDO...",
            "..ODMMMLLMBHHBMLLMMMDO..",
            "OOBBBMMMDDDDDDDDMMMBBBOO",
            "OHBGLMMOOIIMMIIMMOOLGBHO",
            "OHBGLMOIWPMMMMPWIOOLGBHO",
            "OHBGLMOIPPMMMMPPIOOLGBHO",
            "OOBGLMMOOEEMMEEMMOOLGBOO",
            ".ODDDMMMDDDDDDDDMMMDDDO.",
            "..ODMMMONNDDDDNNOMMMDO..",
            "..ODMMMMDDDDDDDDMMMMDO..",
            "..ODMOOWWOOWWOOWWOOMDO..",
            "..ODMORWWRWWRWWRRWOMDO..",
            "...ODMRRWWWRRWWWRRMDO...",
            "...ODMOWWWRRWWWWOOMDO...",
            "....ODMMMMMMMMMMMMDO....",
            ".....ODDDDDDDDDDDDO.....",
            "......OOOOOOOOOOOO......"
    };

    /** Draws the full 24x20 dino head at exact 1:1 integer pixels (top-left ox, oy) with zero scaling blur/jaggies. */
    public static void drawDinoHeadCrisp(GuiGraphics g, int ox, int oy, Theme.SquadTheme th) {
        drawThemeDinoHeadAt(g, ox, oy, 1, th);
    }

    private static void drawThemeDinoHeadAt(GuiGraphics g, int ox, int oy, int px, Theme.SquadTheme th) {
        String[] rows = switch (th) {
            case ECHO -> HEAD_ECHO;
            case DELTA -> HEAD_DELTA;
            case CHARLIE -> HEAD_CHARLIE;
            default -> HEAD_BLUE;
        };
        for (int ry = 0; ry < rows.length; ry++) {
            String row = rows[ry];
            for (int rx = 0; rx < row.length(); rx++) {
                char c = row.charAt(rx);
                if (c == '.') continue;
                int col = switch (th) {
                    case ECHO -> switch (c) { case 'O' -> 0xFF2A1205; case 'D' -> 0xFF7C2D12; case 'M' -> 0xFFC2410C; case 'L' -> 0xFFEA580C; case 'C' -> 0xFFD97706; case 'B' -> 0xFFF59E0B; case 'H' -> 0xFFFDE68A; case 'E' -> 0xFF431407; case 'G' -> 0xFFFEF08A; case 'P' -> 0xFF0F172A; case 'W' -> 0xFFFFFFFF; case 'N' -> 0xFF451A03; default -> 0; };
                    case DELTA -> switch (c) { case 'O' -> 0xFF041A0D; case 'D' -> 0xFF0A3A1E; case 'M' -> 0xFF15803D; case 'L' -> 0xFF22C55E; case 'S' -> 0xFF4ADE80; case 'H' -> 0xFF86EFAC; case 'E' -> 0xFF062915; case 'G' -> 0xFFFBBF24; case 'P' -> 0xFF0A0F14; case 'W' -> 0xFFFFFFFF; case 'N' -> 0xFF052E16; case 'R' -> 0xFF7F1D1D; case 'T' -> 0xFFDC2626; default -> 0; };
                    case CHARLIE -> switch (c) { case 'O' -> 0xFF041A24; case 'D' -> 0xFF0B3B4E; case 'M' -> 0xFF0E7490; case 'L' -> 0xFF06B6D4; case 'B' -> 0xFF2DD4BF; case 'H' -> 0xFFA5F3FC; case 'G' -> 0xFF14B8A6; case 'I' -> 0xFF67E8F9; case 'E' -> 0xFF082F49; case 'P' -> 0xFF020617; case 'W' -> 0xFFFFFFFF; case 'N' -> 0xFF052330; case 'R' -> 0xFF083344; default -> 0; };
                    default -> switch (c) { case 'O' -> 0xFF06131F; case 'D' -> 0xFF0D3A50; case 'M' -> 0xFF155E75; case 'L' -> 0xFF2289A6; case 'C' -> 0xFF0284C7; case 'B' -> 0xFF38BDF8; case 'H' -> 0xFFBAE6FD; case 'E' -> 0xFF0F2B3D; case 'G' -> 0xFFFBBF24; case 'P' -> 0xFF090D16; case 'W' -> 0xFFFFFFFF; case 'R' -> 0xFF7F1D1D; default -> 0; };
                };
                if (col != 0) {
                    g.fill(ox + rx * px, oy + ry * px, ox + (rx + 1) * px, oy + (ry + 1) * px, col);
                }
            }
        }
    }

    private static void drawThemeDinoHead(GuiGraphics g, int hx, int hy, Theme.SquadTheme th) {
        String[] rows = switch (th) {
            case ECHO -> HEAD_ECHO;
            case DELTA -> HEAD_DELTA;
            case CHARLIE -> HEAD_CHARLIE;
            default -> HEAD_BLUE;
        };
        int px = 2; // crisp 48x40 pixel-art mascot head
        int ox = hx - (rows[0].length() * px) / 2;
        int oy = hy - (rows.length * px) / 2 - 2;
        for (int ry = 0; ry < rows.length; ry++) {
            String row = rows[ry];
            for (int rx = 0; rx < row.length(); rx++) {
                char c = row.charAt(rx);
                if (c == '.') continue;
                int col = switch (th) {
                    case ECHO -> switch (c) { case 'O' -> 0xFF2A1205; case 'D' -> 0xFF7C2D12; case 'M' -> 0xFFC2410C; case 'L' -> 0xFFEA580C; case 'C' -> 0xFFD97706; case 'B' -> 0xFFF59E0B; case 'H' -> 0xFFFDE68A; case 'E' -> 0xFF431407; case 'G' -> 0xFFFEF08A; case 'P' -> 0xFF0F172A; case 'W' -> 0xFFFFFFFF; case 'N' -> 0xFF451A03; default -> 0; };
                    case DELTA -> switch (c) { case 'O' -> 0xFF041A0D; case 'D' -> 0xFF0A3A1E; case 'M' -> 0xFF15803D; case 'L' -> 0xFF22C55E; case 'S' -> 0xFF4ADE80; case 'H' -> 0xFF86EFAC; case 'E' -> 0xFF062915; case 'G' -> 0xFFFBBF24; case 'P' -> 0xFF0A0F14; case 'W' -> 0xFFFFFFFF; case 'N' -> 0xFF052E16; case 'R' -> 0xFF7F1D1D; case 'T' -> 0xFFDC2626; default -> 0; };
                    case CHARLIE -> switch (c) { case 'O' -> 0xFF041A24; case 'D' -> 0xFF0B3B4E; case 'M' -> 0xFF0E7490; case 'L' -> 0xFF06B6D4; case 'B' -> 0xFF2DD4BF; case 'H' -> 0xFFA5F3FC; case 'G' -> 0xFF14B8A6; case 'I' -> 0xFF67E8F9; case 'E' -> 0xFF082F49; case 'P' -> 0xFF020617; case 'W' -> 0xFFFFFFFF; case 'N' -> 0xFF052330; case 'R' -> 0xFF083344; default -> 0; };
                    default -> switch (c) { case 'O' -> 0xFF06131F; case 'D' -> 0xFF0D3A50; case 'M' -> 0xFF155E75; case 'L' -> 0xFF2289A6; case 'C' -> 0xFF0284C7; case 'B' -> 0xFF38BDF8; case 'H' -> 0xFFBAE6FD; case 'E' -> 0xFF0F2B3D; case 'G' -> 0xFFFBBF24; case 'P' -> 0xFF090D16; case 'W' -> 0xFFFFFFFF; case 'R' -> 0xFF7F1D1D; default -> 0; };
                };
                if (col != 0) {
                    g.fill(ox + rx * px, oy + ry * px, ox + (rx + 1) * px, oy + (ry + 1) * px, col);
                }
            }
        }
    }

    private void renderHistoryTab(GuiGraphics g, int x, int y, int cw, int ch, int mx, int my, Theme.SquadTheme th) {
        BalanceHistory bh = BalanceHistory.get();
        ProfitTracker pt = ProfitTracker.get();
        LocalDate today = LocalDate.now();

        // Split upper area: calendar+graph left, TOP 5 Profit/Loss panel right
        int statsH = 22;
        int sideGap = 5;
        int sideW = Math.min(106, Math.max(92, cw / 4 + 4));
        int mainW = cw - sideW - sideGap;
        int bodyH = ch - statsH - 4;

        // Top toolbar: [ < ]  Month  [ > ]  [ Today ]   MONTH pill
        int barH = 16;
        drawBtn(g, x, y, 16, barH, "<", th.panel, Theme.CREAM_TEXT, th.border, () -> {
            historyMonth = historyMonth.minusMonths(1);
        });
        String mTitle = historyMonth.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH));
        int titleW = Math.max(54, font.width(mTitle) + 8);
        g.drawString(font, mTitle, x + 18 + (titleW - font.width(mTitle)) / 2, y + 4, th.accentSoft, false);
        int nx = x + 20 + titleW;
        drawBtn(g, nx, y, 16, barH, ">", th.panel, Theme.CREAM_TEXT, th.border, () -> {
            historyMonth = historyMonth.plusMonths(1);
        });
        drawBtn(g, nx + 20, y, 38, barH, "Today", th.panel, Theme.CREAM_TEXT, th.accent, () -> {
            historyMonth = YearMonth.now();
            selectedHistoryDay = LocalDate.now();
        });

        long nowMs = System.currentTimeMillis();
        float pulse = 0.55f + 0.45f * (float) Math.sin(nowMs * 0.006);
        BigDecimal monthNet = bh.getMonthNet(historyMonth);
        int mCol = monthNet.signum() > 0 ? Theme.JUNGLE_GREEN : (monthNet.signum() < 0 ? Theme.INGEN_RED : th.muted);
        String mTxt = Money.formatSigned(monthNet);
        int mPillW = font.width(mTxt) + 10;
        int mPillX = x + mainW - mPillW;
        if (mPillX > nx + 60) {
            drawRoundedPill(g, mPillX, y + 1, mPillW, 14, 4, Theme.withAlpha(mCol, 0.16f), Theme.withAlpha(mCol, 0.72f));
            g.drawString(font, mTxt, mPillX + 5, y + 4, mCol, false);
        }

        // Weekday header (Mon .. Sun)
        int gridY = y + barH + 5;
        int colW = mainW / 7;
        int gapX = 1;
        int gapY = 1;
        String[] wk = {"Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"};
        for (int c = 0; c < 7; c++) {
            int cx = x + c * colW;
            g.drawString(font, wk[c], cx + (colW - font.width(wk[c])) / 2, gridY, th.muted, false);
        }
        gridY += 10;

        // Calendar grid rows
        LocalDate first = historyMonth.atDay(1);
        int firstOffset = first.getDayOfWeek().getValue() - 1;
        int daysInMonth = historyMonth.lengthOfMonth();
        int totalRows = (firstOffset + daysInMonth + 6) / 7;
        int calH = Math.min(76, Math.max(56, (bodyH * 44) / 100));
        int cellH = Math.max(10, (calH - (totalRows - 1) * gapY) / totalRows);

        double maxAbsDay = 1.0;
        for (int day = 1; day <= daysInMonth; day++) {
            BigDecimal dv = bh.getDayNet(historyMonth.atDay(day));
            if (dv != null) maxAbsDay = Math.max(maxAbsDay, dv.abs().doubleValue());
        }

        for (int day = 1; day <= daysInMonth; day++) {
            LocalDate d = historyMonth.atDay(day);
            int slot = firstOffset + (day - 1);
            int row = slot / 7;
            int col = slot % 7;
            int cellX = x + col * colW;
            int cellY = gridY + row * (cellH + gapY);
            int cellW = (col == 6) ? (x + mainW - cellX) : (colW - gapX);

            BigDecimal val = bh.getDayNet(d);
            boolean hasData = (val != null && val.signum() != 0);
            boolean isSel = d.equals(selectedHistoryDay);
            boolean isToday = d.equals(today);
            boolean hov = mx >= cellX && mx <= cellX + cellW && my >= cellY && my <= cellY + cellH;

            int bg = th.panel;
            int topBarCol = 0;
            if (hasData) {
                float heat = 0.34f + 0.42f * (float) Math.min(1.0, val.abs().doubleValue() / maxAbsDay);
                bg = val.signum() > 0 ? Theme.mix(th.bg, 0xFF16A34A, heat) : Theme.mix(th.bg, 0xFFDC2626, heat);
                topBarCol = val.signum() > 0 ? Theme.JUNGLE_GREEN : Theme.INGEN_RED;
            }
            if (hov && !isSel) {
                bg = Theme.mix(bg, th.accent, 0.24f);
            }

            g.fill(cellX, cellY, cellX + cellW, cellY + cellH, bg);
            if (topBarCol != 0) {
                g.fill(cellX + 1, cellY + 1, cellX + cellW - 1, cellY + 3, topBarCol);
            }
            if (isSel) {
                drawBorder(g, cellX, cellY, cellW, cellH, Theme.AMBER_GOLD);
                g.fill(cellX - 1, cellY - 1, cellX + 4, cellY + 1, 0xFFFFFFFF);
                g.fill(cellX + cellW - 4, cellY - 1, cellX + cellW + 1, cellY + 1, 0xFFFFFFFF);
            } else if (isToday) {
                drawBorder(g, cellX, cellY, cellW, cellH, th.accent);
            } else if (hov) {
                drawBorder(g, cellX, cellY, cellW, cellH, th.accentSoft);
            } else {
                drawBorder(g, cellX, cellY, cellW, cellH, Theme.mix(th.bg, th.border, 0.7f));
            }

            g.drawString(font, String.valueOf(day), cellX + 3, cellY + Math.max(1, (cellH - 8) / 2), isSel ? 0xFFFFFFFF : Theme.CREAM_TEXT, false);

            if (hasData) {
                String amt = Money.formatSigned(val);
                int maxAmtW = cellW - font.width(String.valueOf(day)) - 5;
                if (font.width(amt) <= maxAmtW) {
                    g.drawString(font, amt, cellX + cellW - font.width(amt) - 2, cellY + Math.max(1, (cellH - 8) / 2),
                            val.signum() > 0 ? 0xFFDCFCE7 : 0xFFFEE2E2, false);
                }
            }

            final LocalDate pick = d;
            hitboxes.add(new HitRect(cellX, cellY, cellW, cellH, () -> selectedHistoryDay = pick));
        }

        // Bottom Graph for selected day (left column)
        int graphLabelY = gridY + totalRows * (cellH + gapY) + 5;
        g.drawString(font, "GRAPH - " + selectedHistoryDay.toString(), x, graphLabelY, th.accent, false);

        int axisH = 10;
        int chartY = graphLabelY + 10;
        int chartH = Math.max(30, (y + ch - statsH - axisH) - chartY);
        int pillW = 44;
        int chartW = mainW - pillW - 3;

        g.fill(x, chartY, x + chartW, chartY + chartH, th.sparkBg);
        drawBorder(g, x, chartY, chartW, chartH, th.border);

        for (int i = 1; i < 4; i++) {
            int gy = chartY + (chartH * i) / 4;
            for (int dx = 3; dx < chartW - 3; dx += 6) {
                g.fill(x + dx, gy, x + Math.min(chartW - 2, dx + 3), gy + 1, Theme.withAlpha(0xFFFFFFFF, 0.06f));
            }
        }
        for (int i = 1; i < 4; i++) {
            int gx = x + (chartW * i) / 4;
            g.fill(gx, chartY + 1, gx + 1, chartY + chartH - 1, Theme.mix(th.sparkBg, 0xFFFFFFFF, 0.05f));
        }

        List<BalanceHistory.Point> pts = bh.getDayPoints(selectedHistoryDay);
        BigDecimal selNet = bh.getDayNet(selectedHistoryDay);
        if (selNet == null) selNet = BigDecimal.ZERO;

        double minV = 0.0, maxV = 0.0;
        for (BalanceHistory.Point p : pts) {
            if (p.value() < minV) minV = p.value();
            if (p.value() > maxV) maxV = p.value();
        }
        double span = Math.max(1.0, maxV - minV);
        minV -= span * 0.12;
        maxV += span * 0.12;
        span = maxV - minV;

        int zeroY = chartY + chartH - 3 - (int) (((0.0 - minV) / span) * (chartH - 6));
        zeroY = Math.max(chartY + 2, Math.min(chartY + chartH - 2, zeroY));
        g.fill(x + 1, zeroY, x + chartW - 1, zeroY + 1, Theme.withAlpha(Theme.AMBER_GOLD, 0.40f));

        int lineCol = selNet.signum() < 0 ? Theme.INGEN_RED : th.accent;
        int fillCol = Theme.withAlpha(lineCol, 0.16f);
        int lastPx = x + 4;
        int lastPy = zeroY;

        if (pts.isEmpty()) {
            g.fill(x + 2, zeroY, x + chartW - 2, zeroY + 1, Theme.withAlpha(lineCol, 0.45f));
            String emptyTxt = "No events on " + selectedHistoryDay.toString();
            g.drawString(font, emptyTxt, x + (chartW - font.width(emptyTxt)) / 2, chartY + (chartH - 8) / 2 - 4, th.muted, false);
            lastPx = x + chartW - 6;
            lastPy = zeroY;
        } else {
            int n = pts.size();
            int prevX = x + 2, prevY = zeroY;
            for (int i = 0; i < n; i++) {
                BalanceHistory.Point p = pts.get(i);
                int px = x + 4 + (int) ((p.minuteOfDay() / 1440.0) * (chartW - 10));
                int py = chartY + chartH - 3 - (int) (((p.value() - minV) / span) * (chartH - 6));
                py = Math.max(chartY + 2, Math.min(chartY + chartH - 2, py));
                if (i == 0) {
                    prevX = px;
                    prevY = py;
                } else {
                    drawLine(g, prevX, prevY, px, py, lineCol);
                    int loX = Math.min(prevX, px), hiX = Math.max(prevX, px);
                    for (int fx = loX; fx <= hiX; fx += 2) {
                        int topY = Math.min(prevY, py);
                        g.fill(fx, topY, fx + 1, Math.max(topY, zeroY), fillCol);
                    }
                    prevX = px;
                    prevY = py;
                }
                lastPx = px;
                lastPy = py;
            }
            int tipRad = 3 + (int) Math.round(pulse * 2.0);
            g.fill(lastPx - tipRad, lastPy - tipRad, lastPx + tipRad + 1, lastPy + tipRad + 1, Theme.withAlpha(lineCol, 0.28f * pulse));
            g.fill(lastPx - 2, lastPy - 2, lastPx + 3, lastPy + 3, 0xFFFFFFFF);
        }

        // Y-axis pill inside left column
        int pillY = Math.max(chartY, Math.min(chartY + chartH - 11, lastPy - 5));
        g.fill(x + chartW + 2, pillY, x + mainW, pillY + 11, lineCol);
        String yPill = (selectedHistoryDay.equals(today) && pt.hasBalance())
                ? Money.format(pt.getBalance())
                : Money.formatSigned(selNet);
        g.drawString(font, yPill, x + chartW + 4, pillY + 2, 0xFF0A1016, false);

        // Time axis ticks
        int axY = chartY + chartH + 2;
        String[] ticks = {"00:00", "12:00", "24:00"};
        for (int i = 0; i < ticks.length; i++) {
            int tx = x + (chartW * i) / (ticks.length - 1);
            int ox = (i == ticks.length - 1) ? (tx - font.width(ticks[i])) : (i == 0 ? tx : tx - font.width(ticks[i]) / 2);
            g.drawString(font, ticks[i], ox, axY, th.muted, false);
        }

        // Right Column: TOP 5 Players (Profit / Loss with Swap button)
        int rx = x + mainW + sideGap;
        int ry = y;
        int rh = ch - statsH - 4;
        boolean showLosses = historyShowLosses;
        int modeCol = showLosses ? Theme.INGEN_RED : Theme.JUNGLE_GREEN;

        g.fill(rx, ry, rx + sideW, ry + rh, th.panel);
        drawBorder(g, rx, ry, sideW, rh, Theme.mix(th.border, modeCol, 0.45f));
        g.fill(rx + 1, ry + 1, rx + sideW - 1, ry + 3, modeCol);

        // Panel header + compact Swap button
        String headTitle = showLosses ? "TOP LOSS" : "TOP 5";
        g.drawString(font, headTitle, rx + 4, ry + 6, modeCol, false);

        int swapW = 30;
        int swapX = rx + sideW - swapW - 3;
        int swapY = ry + 4;
        drawBtn(g, swapX, swapY, swapW, 12, "Swap", Theme.mix(th.bg, modeCol, 0.20f), modeCol, Theme.withAlpha(modeCol, 0.7f),
                () -> historyShowLosses = !historyShowLosses);

        // Selected day subtitle
        g.drawString(font, selectedHistoryDay.toString(), rx + 5, ry + 19, th.muted, false);
        g.fill(rx + 5, ry + 29, rx + sideW - 5, ry + 30, Theme.mix(th.border, modeCol, 0.30f));

        List<BalanceHistory.PlayerStat> top = bh.getTopPlayersForDay(selectedHistoryDay, !showLosses, 5);
        int listTop = ry + 34;
        int listH = Math.max(40, rh - 38);

        if (top.isEmpty()) {
            String e1 = showLosses ? "No payouts sent" : "No profit from";
            String e2 = showLosses ? "on this day." : "players yet.";
            g.drawString(font, e1, rx + (sideW - font.width(e1)) / 2, listTop + listH / 2 - 9, th.muted, false);
            g.drawString(font, e2, rx + (sideW - font.width(e2)) / 2, listTop + listH / 2 + 1, th.muted, false);
        } else {
            double maxAbs = Math.max(1.0, top.get(0).net().abs().doubleValue());
            int rowH = Math.min(21, Math.max(16, listH / 5));
            for (int i = 0; i < top.size(); i++) {
                BalanceHistory.PlayerStat ps = top.get(i);
                int py = listTop + i * rowH;
                int innerW = sideW - 10;

                // Subtle row card tint (#1 gets a brighter highlight)
                int rowBg = i == 0 ? Theme.mix(th.bg, modeCol, 0.16f) : Theme.mix(th.bg, th.panel, 0.4f);
                g.fill(rx + 4, py, rx + sideW - 4, py + rowH - 2, rowBg);
                g.fill(rx + 4, py, rx + 6, py + rowH - 2, i == 0 ? modeCol : Theme.withAlpha(modeCol, 0.55f));

                String rank = "#" + (i + 1);
                int rankCol = i == 0 ? Theme.AMBER_GOLD : th.muted;
                g.drawString(font, rank, rx + 8, py + 3, rankCol, false);

                String amtStr = Money.formatSigned(ps.net());
                int amtW = font.width(amtStr);
                g.drawString(font, amtStr, rx + sideW - amtW - 7, py + 3, modeCol, false);

                int maxNameW = innerW - font.width(rank) - amtW - 12;
                String name = ps.player();
                if (font.width(name) > maxNameW && maxNameW > 12) {
                    while (name.length() > 1 && font.width(name + "..") > maxNameW) {
                        name = name.substring(0, name.length() - 1);
                    }
                    name = name + "..";
                }
                g.drawString(font, name, rx + 8 + font.width(rank) + 3, py + 3, Theme.CREAM_TEXT, false);

                // Proportional bar along bottom of row
                int barX = rx + 8;
                int barW = sideW - 15;
                int barY = py + rowH - 5;
                g.fill(barX, barY, barX + barW, barY + 2, th.sparkBg);
                float frac = (float) Math.min(1.0, ps.net().abs().doubleValue() / maxAbs);
                int fw = Math.max(2, Math.round(barW * frac));
                g.fill(barX, barY, barX + fw, barY + 2, Theme.withAlpha(modeCol, i == 0 ? 0.95f : 0.65f));
            }
        }

        // Bottom 4 framed stat mini-cards (full width)
        int sy = y + ch - statsH;
        int sGap = 4;
        int sCardW = (cw - sGap * 3) / 4;
        int netCol = selNet.signum() > 0 ? Theme.JUNGLE_GREEN : (selNet.signum() < 0 ? Theme.INGEN_RED : Theme.CREAM_TEXT);
        String balTxt = pt.hasBalance() ? Money.format(pt.getBalance()) : Money.formatSigned(pt.getNetProfit());
        String[] hLabels = {"DAY NET", "EVENTS", "BALANCE", "MONTH NET"};
        String[] hVals = {Money.formatSigned(selNet), String.valueOf(bh.getDayEvents(selectedHistoryDay)), balTxt, Money.formatSigned(monthNet)};
        int[] hCols = {netCol, th.accentSoft, Theme.AMBER_GOLD, mCol};
        for (int i = 0; i < 4; i++) {
            int scx = x + i * (sCardW + sGap);
            g.fill(scx, sy, scx + sCardW, sy + statsH, th.panel);
            drawBorder(g, scx, sy, sCardW, statsH, Theme.mix(th.border, hCols[i], 0.35f));
            g.fill(scx + 1, sy + 1, scx + sCardW - 1, sy + 3, Theme.withAlpha(hCols[i], 0.85f));
            g.drawString(font, hLabels[i], scx + 4, sy + 4, th.muted, false);
            g.drawString(font, hVals[i], scx + 4, sy + 12, hCols[i], false);
        }
    }

    private void renderSafetyTab(GuiGraphics g, int x, int y, int mainW, int sideW, int availH, Theme.SquadTheme th, JurassicPayConfig cfg) {
        g.drawString(font, "PAYMENT SETTINGS", x, y + 2, th.accent, false);
        drawBtn(g, x + mainW - 62, y - 2, 62, 14, "< Settings", th.panel, th.accentSoft, th.border, () -> activeTab = Tab.SETTINGS);
        int ry = y + 16;
        ry = toggleRow(g, x, ry, mainW, "High-Voltage /pay Confirm", cfg.confirmPayEnabled, th, () -> { cfg.confirmPayEnabled = !cfg.confirmPayEnabled; cfg.save(); });
        ry = toggleRow(g, x, ry, mainW, "Max Single /pay Cap", cfg.maxSingleCapEnabled, th, () -> { cfg.maxSingleCapEnabled = !cfg.maxSingleCapEnabled; cfg.save(); });
        ry = toggleRow(g, x, ry, mainW, "Duplicate /pay Guard (10s)", cfg.duplicatePayGuard, th, () -> { cfg.duplicatePayGuard = !cfg.duplicatePayGuard; cfg.save(); });
        ry = toggleRow(g, x, ry, mainW, "Confirm Cooldown (1.5s)", cfg.confirmCooldown, th, () -> { cfg.confirmCooldown = !cfg.confirmCooldown; cfg.save(); });

        ry += 6;
        g.drawString(font, "CONFIRM THRESHOLD", x, ry, th.muted, false);
        ry += 11;
        chipRow(g, x, ry, new String[]{"100M", "500M", "1B", "5B", "10B"}, cfg.confirmPayThreshold, th, val -> { cfg.confirmPayThreshold = val; cfg.save(); });

        ry += 24;
        g.drawString(font, "HARD CAP LIMIT", x, ry, th.muted, false);
        ry += 11;
        chipRow(g, x, ry, new String[]{"5B", "10B", "25B", "50B", "OFF"}, cfg.hardCapLimit, th, val -> { cfg.hardCapLimit = val; cfg.save(); });

        // Right-side status panel
        int rx = x + mainW + 10;
        g.fill(rx, y, rx + sideW, y + availH, th.panel);
        drawBorder(g, rx, y, sideW, availH, cfg.confirmPayEnabled ? Theme.JUNGLE_GREEN : Theme.INGEN_RED);
        g.drawCenteredString(font, cfg.confirmPayEnabled ? "FENCE ACTIVE" : "FENCE OFF", rx + sideW / 2, y + 12, cfg.confirmPayEnabled ? Theme.JUNGLE_GREEN : Theme.INGEN_RED);
        g.drawCenteredString(font, "Gate: $" + cfg.confirmPayThreshold, rx + sideW / 2, y + 30, Theme.CREAM_TEXT);
        g.drawCenteredString(font, "Cap: " + cfg.hardCapLimit, rx + sideW / 2, y + 44, th.muted);
        drawBtn(g, rx + 8, y + availH - 26, sideW - 16, 18, "Test Modal", th.bg, th.accentSoft, th.accent, () -> {
            minecraft.setScreen(new ConfirmPayScreen(this, "RexHost", Money.parseCompact("5B"), "pay RexHost 5B"));
        });
    }

    private void renderAlertsFxTab(GuiGraphics g, int x, int y, int mainW, int sideW, int availH, Theme.SquadTheme th, JurassicPayConfig cfg) {
        g.drawString(font, "ALERTS & ANIMATIONS", x, y, th.accent, false);

        // Compact 2-column toggle grid (all 6 toggles preserved!)
        int ry = y + 13;
        int colGap = 6;
        int halfW = (mainW - colGap) / 2;
        miniToggle(g, x, ry, halfW, "Pay Animation", cfg.payAnimationEnabled, th, () -> { cfg.payAnimationEnabled = !cfg.payAnimationEnabled; cfg.save(); });
        miniToggle(g, x + halfW + colGap, ry, halfW, "Big Pay Popup", cfg.popupEnabled, th, () -> { cfg.popupEnabled = !cfg.popupEnabled; cfg.save(); });
        ry += 17;
        miniToggle(g, x, ry, halfW, "Creature Strip", cfg.showBottomCreatureStrip, th, () -> { cfg.showBottomCreatureStrip = !cfg.showBottomCreatureStrip; cfg.save(); });
        miniToggle(g, x + halfW + colGap, ry, halfW, "Sound Alerts", cfg.soundEffects, th, () -> { cfg.soundEffects = !cfg.soundEffects; cfg.save(); });
        ry += 17;
        miniToggle(g, x, ry, halfW, "Toast Notices", cfg.toastNotices, th, () -> { cfg.toastNotices = !cfg.toastNotices; cfg.save(); });
        miniToggle(g, x + halfW + colGap, ry, halfW, "Streak Alert", cfg.streakAlerts, th, () -> { cfg.streakAlerts = !cfg.streakAlerts; cfg.save(); });

        // Particle density slider (36 -> 80 particles on Big FX)
        ry += 19;
        int pct = (int) Math.round(cfg.animationIntensity * 100.0);
        g.drawString(font, "BIG FX PARTICLES (" + pct + "%)", x, ry, th.muted, false);
        ry += 9;
        sliderX = x;
        sliderY = ry;
        sliderW = mainW - 6;
        sliderH = 8;
        g.fill(sliderX, sliderY, sliderX + sliderW, sliderY + sliderH, th.sparkBg);
        drawBorder(g, sliderX, sliderY, sliderW, sliderH, th.border);
        int fillW = Math.round((float) cfg.animationIntensity * (sliderW - 2));
        g.fill(sliderX + 1, sliderY + 1, sliderX + 1 + fillW, sliderY + sliderH - 1, th.accent);
        int knobX = sliderX + fillW;
        g.fill(knobX - 2, sliderY - 2, knobX + 4, sliderY + sliderH + 2, Theme.AMBER_GOLD);

        // Speed & Popup style chip rows
        ry += 13;
        g.drawString(font, "SPEED", x, ry, th.muted, false);
        ry += 9;
        chipRow(g, x, ry, new String[]{"Slow", "Normal", "Fast", "Turbo"}, cfg.swimSpeed, th, val -> { cfg.swimSpeed = val; cfg.save(); });

        ry += 18;
        g.drawString(font, "POPUP STYLE (BIG FX)", x, ry, th.muted, false);
        ry += 9;
        chipRow(g, x, ry, new String[]{"Slide Down", "Roar Zoom", "Amber Flash", "Minimal"}, cfg.popupStyle, th, val -> { cfg.popupStyle = val; cfg.save(); });

        // Apex Payout minimum: presets + editable custom amount box
        ry += 18;
        g.drawString(font, "APEX PAYOUT MIN (TYPE OR PICK)", x, ry, th.muted, false);
        ry += 9;
        String[] apexPresets = new String[]{"0", "1M", "10M", "50M"};
        chipRow(g, x, ry, apexPresets, cfg.minApexPopupThreshold, th, val -> {
            cfg.minApexPopupThreshold = val;
            cfg.save();
            if (apexMinBox != null) apexMinBox.setValue(val);
        });
        int boxW = 60;
        int boxX = x + mainW - boxW - 4;
        if (apexMinBox != null) {
            apexMinBox.setX(boxX);
            apexMinBox.setY(ry);
            apexMinBox.setWidth(boxW);
            apexMinBox.setHeight(15);
        }

        // Big FX cinematic minimum: presets + editable custom amount box
        ry += 18;
        g.drawString(font, "BIG FX MIN (TYPE OR PICK)", x, ry, th.muted, false);
        ry += 9;
        String[] bigPresets = new String[]{"100M", "500M", "1B", "5B"};
        chipRow(g, x, ry, bigPresets, cfg.bigPopupThreshold, th, val -> {
            cfg.bigPopupThreshold = val;
            cfg.save();
            if (bigMinBox != null) bigMinBox.setValue(val);
        });
        if (bigMinBox != null) {
            bigMinBox.setX(boxX);
            bigMinBox.setY(ry);
            bigMinBox.setWidth(boxW);
            bigMinBox.setHeight(15);
        }

        ry += 18;
        g.drawString(font, "SOUND STYLE", x, ry, th.muted, false);
        ry += 9;
        chipRow(g, x, ry, new String[]{"Amber Chime", "T-Rex Roar", "Electric Fence", "Muted"}, cfg.alertSoundStyle, th, val -> { cfg.alertSoundStyle = val; cfg.save(); });

        // Right-side TEST ALERTS panel (HUD OVERLAYS moved to Settings tab)
        int rx = x + mainW + 10;
        g.fill(rx, y, rx + sideW, y + availH, th.panel);
        drawBorder(g, rx, y, sideW, availH, th.border);
        g.drawCenteredString(font, "TEST ALERTS", rx + sideW / 2, y + 8, th.accent);
        int by = y + 24;
        drawBtn(g, rx + 6, by, sideW - 12, 18, "Apex Payout", th.bg, Theme.AMBER_GOLD, Theme.AMBER_GOLD, () -> {
            PaymentPopup.triggerTest(false, "RexHost", Money.parseCompact("250M"));
            minecraft.setScreen(null);
        });
        drawBtn(g, rx + 6, by + 24, sideW - 12, 18, "Unreal Payout", th.bg, Theme.INGEN_RED, Theme.INGEN_RED, () -> {
            PaymentPopup.triggerTest(true, "IndomRex", cfg.getBigPopupThresholdValue());
            minecraft.setScreen(null);
        });
        drawBtn(g, rx + 6, by + 48, sideW - 12, 18, "Toast Notice", th.bg, Theme.JUNGLE_GREEN, Theme.JUNGLE_GREEN, () -> {
            Notices.push("Test payout +$50M!", th.accent);
        });
        g.drawString(font, "HUD Overlays moved", rx + 8, y + availH - 22, th.muted, false);
        g.drawString(font, "to Settings tab.", rx + 8, y + availH - 12, th.muted, false);
    }

    private void renderThemesTab(GuiGraphics g, int x, int y, int cw, int ch, int mx, int my, Theme.SquadTheme th, JurassicPayConfig cfg) {
        g.drawString(font, "RAPTOR SQUAD THEMES", x, y, th.accent, false);
        String hint = "Click any card to equip theme & dino head";
        g.drawString(font, hint, x + cw - font.width(hint), y, th.muted, false);

        Theme.SquadTheme[] all = Theme.SquadTheme.values();
        int gap = 8;
        int cardW = (cw - gap * (all.length - 1)) / all.length;
        int cardY = y + 14;
        int cardH = Math.max(88, ch - 16);

        long nowMs = System.currentTimeMillis();
        float dt = Math.min(0.08f, Math.max(0.001f, (nowMs - lastThemeAnimMs) / 1000f));
        lastThemeAnimMs = nowMs;

        // Smooth per-card hover progress; draw hovered card last so pop-out overlaps cleanly
        int hoveredIdx = -1;
        for (int i = 0; i < all.length; i++) {
            int cx = x + i * (cardW + gap);
            boolean hov = mx >= cx && mx <= cx + cardW && my >= cardY && my <= cardY + cardH;
            if (hov) hoveredIdx = i;
            float target = hov ? 1f : 0f;
            if (i < themeHoverAnim.length) {
                themeHoverAnim[i] += (target - themeHoverAnim[i]) * Math.min(1f, dt * 13f);
                if (Math.abs(themeHoverAnim[i] - target) < 0.005f) themeHoverAnim[i] = target;
            }
        }

        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < all.length; i++) {
            if (i != hoveredIdx) order.add(i);
        }
        if (hoveredIdx >= 0) order.add(hoveredIdx);

        for (int i : order) {
            Theme.SquadTheme t = all[i];
            int cx = x + i * (cardW + gap);
            boolean sel = (t == th);
            float hp = (i < themeHoverAnim.length) ? themeHoverAnim[i] : 0f;
            float ease = 1f - (1f - hp) * (1f - hp);

            String species = switch (t) {
                case ECHO -> "Pterodactyl";
                case DELTA -> "T-Rex";
                case CHARLIE -> "Mosasaurus";
                default -> "Velociraptor";
            };
            String eventName = switch (t) {
                case ECHO -> "Exhibit 9 Malfunction";
                case DELTA -> "Gentle Giants Forest";
                case CHARLIE -> "Flooded Lagoon Abyss";
                default -> "Meteor + Volcano";
            };
            String fxName = switch (t) {
                case ECHO -> "Stars & shooting star";
                case DELTA -> "Vines, leaves & glow";
                case CHARLIE -> "Waves & bubbles";
                default -> "Lava drips & embers";
            };

            // Pop-out scale & upward lift centered on the card
            float scale = 1.0f + 0.06f * ease;
            float liftY = -5.0f * ease;
            float centerX = cx + cardW / 2f;
            float centerY = cardY + cardH / 2f;

            g.pose().pushMatrix();
            g.pose().translate(centerX, centerY + liftY);
            g.pose().scale(scale, scale);
            g.pose().translate(-centerX, -centerY);

            // Expanding drop shadow + soft theme outer glow on hover
            if (ease > 0.02f) {
                int shOff = Math.round(2 + 4 * ease);
                g.fill(cx + shOff, cardY + shOff, cx + cardW + shOff, cardY + cardH + shOff, Theme.withAlpha(0xFF000000, 0.55f * ease));
                g.fill(cx - 2, cardY - 2, cx + cardW + 2, cardY + cardH + 2, Theme.withAlpha(t.accent, 0.22f * ease));
            }

            // Card background, border & glowing left accent strip
            int cardBg = Theme.mix(t.panel, t.accent, 0.16f * ease);
            g.fill(cx, cardY, cx + cardW, cardY + cardH, cardBg);
            int borderCol = sel ? t.accent : Theme.mix(t.border, t.accentSoft, ease);
            drawBorder(g, cx, cardY, cardW, cardH, borderCol);
            g.fill(cx, cardY, cx + (sel || ease > 0.4f ? 3 : 2), cardY + cardH, (sel || ease > 0.2f) ? t.accent : Theme.withAlpha(t.accent, 0.65f));

            // Theme title & dino species
            g.drawString(font, t.id, cx + 8, cardY + 7, t.accent, false);
            g.drawString(font, species, cx + 8, cardY + 18, ease > 0.3f ? t.accentSoft : t.muted, false);

            // Active check badge in top-right when selected
            if (sel) {
                String badge = "ACTIVE";
                int bw = font.width(badge) + 6;
                g.fill(cx + cardW - bw - 5, cardY + 6, cx + cardW - 5, cardY + 16, t.accent);
                g.drawString(font, badge, cx + cardW - bw - 2, cardY + 7, 0xFF0A1016, false);
            }

            // Theme Dino Head preview box (gentle bob when hovered)
            int midX = cx + cardW / 2;
            int boxTop = cardY + 30;
            int infoH = 44;
            int boxH = Math.max(40, cardH - 30 - infoH - 24);
            g.fill(cx + 6, boxTop, cx + cardW - 6, boxTop + boxH, t.sparkBg);
            drawBorder(g, cx + 6, boxTop, cardW - 12, boxH, t.border);
            int bob = (ease > 0.05f) ? (int) Math.round(Math.sin(nowMs * 0.009 + i) * 1.8f * ease) : 0;
            int headY = boxTop + boxH / 2 + 1 + bob;
            float headScale = Math.min(1.0f, (boxH - 6) / 42.0f);
            g.pose().pushMatrix();
            g.pose().translate(midX, headY);
            g.pose().scale(headScale, headScale);
            drawThemeDinoHead(g, 0, 0, t);
            g.pose().popMatrix();

            // Color swatches + Accent hex + Unreal Payout & Banner FX info
            int iy = boxTop + boxH + 4;
            int swGap = 3;
            int swW = Math.max(6, (cardW - 16 - swGap * 4) / 5);
            int[] swatches = new int[]{t.bg, t.panel, t.accent, t.accentSoft, t.border};
            for (int sIdx = 0; sIdx < swatches.length; sIdx++) {
                int sx = cx + 8 + sIdx * (swW + swGap);
                g.fill(sx, iy, sx + swW, iy + 6, swatches[sIdx] | 0xFF000000);
                drawBorder(g, sx, iy, swW, 6, Theme.withAlpha(0xFFFFFFFF, 0.22f));
            }
            iy += 9;
            float tsc = 0.72f;
            String hexStr = String.format("Accent: #%06X", t.accent & 0xFFFFFF);
            g.pose().pushMatrix(); g.pose().translate(cx + 8, iy); g.pose().scale(tsc, tsc);
            g.drawString(font, hexStr, 0, 0, t.accent, false);
            g.pose().popMatrix();
            iy += 8;
            g.pose().pushMatrix(); g.pose().translate(cx + 8, iy); g.pose().scale(tsc, tsc);
            g.drawString(font, "UNREAL PAYOUT:", 0, 0, t.muted, false);
            g.pose().popMatrix();
            iy += 7;
            g.pose().pushMatrix(); g.pose().translate(cx + 8, iy); g.pose().scale(tsc, tsc);
            g.drawString(font, eventName, 0, 0, Theme.CREAM_TEXT, false);
            g.pose().popMatrix();
            iy += 8;
            g.pose().pushMatrix(); g.pose().translate(cx + 8, iy); g.pose().scale(tsc, tsc);
            g.drawString(font, "FX: " + fxName, 0, 0, t.accentSoft, false);
            g.pose().popMatrix();

            // Bottom action pill button
            int btnY = cardY + cardH - 20;
            String btnTxt = sel ? "EQUIPPED" : "SELECT";
            int bBg = sel ? t.accent : Theme.mix(t.bg, t.accent, 0.28f * ease);
            int bFg = sel ? 0xFF0A1016 : Theme.CREAM_TEXT;
            g.fill(cx + 8, btnY, cx + cardW - 8, btnY + 14, bBg);
            drawBorder(g, cx + 8, btnY, cardW - 16, 14, t.accent);
            g.drawString(font, btnTxt, midX - font.width(btnTxt) / 2, btnY + 3, bFg, false);

            g.pose().popMatrix();

            // Entire card is clickable (keep original hit region so hover never flickers)
            final Theme.SquadTheme picked = t;
            hitboxes.add(new HitRect(cx, cardY, cardW, cardH, () -> {
                cfg.theme = picked.id;
                cfg.save();
                Notices.push("Theme: " + picked.label, picked.accent);
            }));
        }
    }

    private void renderSettingsTab(GuiGraphics g, int x, int y, int mainW, int sideW, int availH, Theme.SquadTheme th, JurassicPayConfig cfg) {
        g.drawString(font, "SETTINGS", x, y, th.accent, false);
        int ry = y + 16;
        ry = toggleRow(g, x, ry, mainW, "Sound Effects", cfg.soundEffects, th, () -> { cfg.soundEffects = !cfg.soundEffects; cfg.save(); });
        ry = toggleRow(g, x, ry, mainW, "Chat Colors", cfg.chatColors, th, () -> { cfg.chatColors = !cfg.chatColors; cfg.save(); });
        ry = toggleRow(g, x, ry, mainW, "Track Sells & Buys", cfg.trackSells, th, () -> {
            boolean nv = !cfg.trackSells;
            cfg.trackSells = nv;
            cfg.trackBuys = nv;
            cfg.save();
        });
        ry = toggleRow(g, x, ry, mainW, "Save Data on Exit", cfg.saveDataOnExit, th, () -> { cfg.saveDataOnExit = !cfg.saveDataOnExit; cfg.save(); });

        // HUD SIZE stepper: [ - ] [ 100% ] [ + ]
        ry += 5;
        g.drawString(font, "HUD SIZE", x, ry + 5, th.muted, false);
        int sx = x + 94;
        drawBtn(g, sx, ry, 22, 16, "-", th.panel, Theme.CREAM_TEXT, th.border, () -> {
            cfg.hudScalePercent = Math.max(50, cfg.hudScalePercent - 10);
            cfg.save();
        });
        g.fill(sx + 26, ry, sx + 74, ry + 16, th.sparkBg);
        drawBorder(g, sx + 26, ry, 48, 16, th.accent);
        { String s = cfg.hudScalePercent + "%"; g.drawString(font, s, sx + 50 - font.width(s) / 2, ry + 5, Theme.CREAM_TEXT, false); }
        drawBtn(g, sx + 78, ry, 22, 16, "+", th.panel, Theme.CREAM_TEXT, th.border, () -> {
            cfg.hudScalePercent = Math.min(150, cfg.hudScalePercent + 10);
            cfg.save();
        });

        // POPUP OPACITY stepper right below HUD SIZE: [ - ] [ 90% ] [ + ]
        ry += 21;
        g.drawString(font, "POPUP OPACITY", x, ry + 5, th.muted, false);
        drawBtn(g, sx, ry, 22, 16, "-", th.panel, Theme.CREAM_TEXT, th.border, () -> {
            cfg.popupOpacityPercent = Math.max(30, cfg.popupOpacityPercent - 10);
            cfg.save();
        });
        g.fill(sx + 26, ry, sx + 74, ry + 16, th.sparkBg);
        drawBorder(g, sx + 26, ry, 48, 16, th.accent);
        { String s = cfg.popupOpacityPercent + "%"; g.drawString(font, s, sx + 50 - font.width(s) / 2, ry + 5, Theme.CREAM_TEXT, false); }
        drawBtn(g, sx + 78, ry, 22, 16, "+", th.panel, Theme.CREAM_TEXT, th.border, () -> {
            cfg.popupOpacityPercent = Math.min(100, cfg.popupOpacityPercent + 10);
            cfg.save();
        });

        // Profit HUD Display Mode (Both / Graph Only / Money Only)
        ry += 22;
        g.drawString(font, "PROFIT HUD DISPLAY", x, ry, th.muted, false);
        ry += 10;
        chipRow(g, x, ry, new String[]{"Both", "Graph Only", "Money Only"}, cfg.profitHudMode, th, val -> {
            cfg.profitHudMode = val;
            cfg.save();
        });

        // Sub-tab button opening Payment Settings (Safety / High-Voltage /pay)
        ry += 22;
        drawBtn(g, x, ry, mainW, 18, "Payment Settings  >", Theme.mix(th.panel, th.accent, 0.16f), th.accentSoft, th.accent,
                () -> activeTab = Tab.SAFETY);

        // Right-side stacked sidebar: HUD OVERLAYS + compact MOD INFO
        int rx = x + mainW + 10;
        int topH = Math.min(130, Math.max(110, (availH * 68) / 100));
        g.fill(rx, y, rx + sideW, y + topH, th.panel);
        drawBorder(g, rx, y, sideW, topH, th.border);
        g.drawCenteredString(font, "HUD OVERLAYS", rx + sideW / 2, y + 6, th.accent);
        int oy = y + 18;
        oy = miniToggle(g, rx + 6, oy, sideW - 12, "Profit HUD", cfg.showProfitHud, th, () -> { cfg.showProfitHud = !cfg.showProfitHud; cfg.save(); });
        oy = miniToggle(g, rx + 6, oy, sideW - 12, "Compact Bar", cfg.compactProfitHud, th, () -> { cfg.compactProfitHud = !cfg.compactProfitHud; cfg.save(); });
        oy = miniToggle(g, rx + 6, oy, sideW - 12, "Streak HUD", cfg.showStreakHud, th, () -> { cfg.showStreakHud = !cfg.showStreakHud; cfg.save(); });
        oy = miniToggle(g, rx + 6, oy, sideW - 12, "Tax HUD", cfg.showTaxHud, th, () -> { cfg.showTaxHud = !cfg.showTaxHud; cfg.save(); });
        oy = miniToggle(g, rx + 6, oy, sideW - 12, "Giveaway HUD", cfg.showGiveawayHud, th, () -> { cfg.showGiveawayHud = !cfg.showGiveawayHud; cfg.save(); });
        oy = miniToggle(g, rx + 6, oy, sideW - 12, "Show /bal", cfg.showBalanceHud, th, () -> { cfg.showBalanceHud = !cfg.showBalanceHud; cfg.save(); });
        drawBtn(g, rx + 6, y + topH - 19, sideW - 12, 15, "Drag & Resize", th.bg, th.accentSoft, th.accent,
                () -> minecraft.setScreen(new HudEditorScreen(this)));

        int my2 = y + topH + 5;
        int mh = Math.max(48, (y + availH) - my2);
        g.fill(rx, my2, rx + sideW, my2 + mh, th.panel);
        drawBorder(g, rx, my2, sideW, mh, th.border);
        g.drawString(font, "Indo'sPark v1.0  •  " + th.label, rx + 6, my2 + 6, th.accentSoft, false);
        if (mh >= 54) {
            drawBtn(g, rx + 6, my2 + 18, sideW - 12, 14, "Reset Best (" + ProfitTracker.get().bestStreak + ")", th.bg, Theme.AMBER_GOLD, Theme.AMBER_GOLD, () -> {
                ProfitTracker.get().resetBestStreak();
                Notices.push("Best streak reset to 0", Theme.AMBER_GOLD);
            });
        }
        int halfBtn = (sideW - 15) / 2;
        drawBtn(g, rx + 6, my2 + mh - 20, halfBtn, 15, "Config", th.bg, Theme.CREAM_TEXT, th.border,
                () -> Util.getPlatform().openPath(FabricLoader.getInstance().getConfigDir()));
        drawBtn(g, rx + 9 + halfBtn, my2 + mh - 20, halfBtn, 15, "Reset", th.bg, Theme.INGEN_RED, Theme.INGEN_RED, () -> {
            cfg.resetDefaults();
            Notices.push("Settings reset to defaults", Theme.AMBER_GOLD);
        });
    }

    private void renderStreamChatTab(GuiGraphics g, int x, int y, int totalW, int availH, Theme.SquadTheme th) {
        StreamChatClient sc = StreamChatClient.get();
        GiveawayManager gm = GiveawayManager.get();
        gm.isTimerExpired();

        int gap = 8;
        int rightW = Math.min(196, Math.max(166, (totalW * 38) / 100));
        int leftW = totalW - rightW - gap;

        // === LEFT: STREAM CHAT ===
        g.drawString(font, "STREAM CHAT", x, y, th.accent, false);
        int cy = y + 11;

        // Connection bar
        g.fill(x, cy, x + leftW, cy + 20, th.panel);
        drawBorder(g, x, cy, leftW, 20, th.border);
        boolean isTw = "Twitch".equalsIgnoreCase(sc.platform);
        drawBtn(g, x + 3, cy + 2, 40, 16, "Twitch", isTw ? 0xFF5C2D91 : th.sparkBg, isTw ? 0xFFFFFFFF : th.muted, isTw ? 0xFFA855F7 : th.border,
                () -> sc.platform = "Twitch");
        drawBtn(g, x + 46, cy + 2, 46, 16, "YouTube", !isTw ? 0xFF991B1B : th.sparkBg, !isTw ? 0xFFFFFFFF : th.muted, !isTw ? Theme.INGEN_RED : th.border,
                () -> sc.platform = "YouTube");

        // Channel box (click Paste to load from clipboard)
        int pasteW = 36;
        int connW = 54;
        int chBoxX = x + 96;
        int chBoxW = Math.max(40, leftW - 96 - pasteW - connW - 12);
        if (channelBox != null) {
            channelBox.setX(chBoxX);
            channelBox.setY(cy + 2);
            channelBox.setWidth(chBoxW);
        }

        drawBtn(g, chBoxX + chBoxW + 3, cy + 2, pasteW, 16, "Paste", th.sparkBg, th.accentSoft, th.border, () -> {
            String clip = minecraft != null ? minecraft.keyboardHandler.getClipboard() : "";
            if (clip != null && !clip.isBlank()) {
                String clean = clip.trim().toLowerCase().replaceAll("^[@#]", "").split("\\s+")[0];
                sc.channel = clean;
                if (channelBox != null) channelBox.setValue(clean);
            }
        });
        drawBtn(g, x + leftW - connW - 3, cy + 2, connW, 16, sc.connected ? "Leave" : "Connect",
                sc.connected ? 0xFF450A0A : Theme.mix(th.panel, Theme.JUNGLE_GREEN, 0.25f),
                sc.connected ? Theme.INGEN_RED : Theme.JUNGLE_GREEN,
                sc.connected ? Theme.INGEN_RED : Theme.JUNGLE_GREEN, () -> {
                    if (sc.connected) sc.disconnect();
                    else sc.connect(sc.channel);
                });

        // Live Chat Mirror
        int feedY = cy + 24;
        int feedH = Math.max(70, availH - 72);
        g.fill(x, feedY, x + leftW, feedY + feedH, th.sparkBg);
        drawBorder(g, x, feedY, leftW, feedH, th.border);
        g.drawString(font, sc.statusText, x + 6, feedY + 4, sc.connected ? Theme.JUNGLE_GREEN : th.accent, false);
        drawBtn(g, x + leftW - 58, feedY + 2, 54, 12, "Test !join", th.panel, Theme.AMBER_GOLD, Theme.AMBER_GOLD, sc::addTestJoin);
        g.fill(x + 4, feedY + 16, x + leftW - 4, feedY + 17, th.border);

        int maxRows = Math.max(1, (feedH - 22) / 13);
        int totalMsgs = sc.messages.size();
        int startIdx = Math.max(0, totalMsgs - maxRows);
        int my = feedY + 20;
        for (int i = startIdx; i < totalMsgs; i++) {
            final int delIdx = i;
            StreamChatClient.ChatMsg m = sc.messages.get(i);
            String line = m.user() + ": " + m.text();
            int maxChars = Math.max(16, (leftW - 32) / 5);
            if (line.length() > maxChars) line = line.substring(0, maxChars - 2) + "..";
            g.drawString(font, line, x + 6, my, m.badgeColor() == 0xFF38BDF8 ? th.accentSoft : Theme.CREAM_TEXT, false);
            drawBtn(g, x + leftW - 16, my - 1, 12, 11, "x", th.panel, Theme.INGEN_RED, th.border, () -> sc.removeMessage(delIdx));
            my += 13;
        }

        // Quick filter toggles along bottom of left column
        int togY = feedY + feedH + 6;
        int tw3 = (leftW - 8) / 3;
        drawBtn(g, x, togY, tw3, 16, "Badges: " + (sc.showBadges ? "ON" : "OFF"),
                sc.showBadges ? Theme.mix(th.panel, Theme.JUNGLE_GREEN, 0.22f) : th.panel,
                sc.showBadges ? Theme.JUNGLE_GREEN : th.muted, sc.showBadges ? Theme.JUNGLE_GREEN : th.border,
                () -> sc.showBadges = !sc.showBadges);
        drawBtn(g, x + tw3 + 4, togY, tw3, 16, "Hide !: " + (sc.hideCommands ? "ON" : "OFF"),
                sc.hideCommands ? Theme.mix(th.panel, th.accent, 0.22f) : th.panel,
                sc.hideCommands ? th.accentSoft : th.muted, sc.hideCommands ? th.accent : th.border,
                () -> sc.hideCommands = !sc.hideCommands);
        drawBtn(g, x + (tw3 + 4) * 2, togY, tw3, 16, "Drag HUD", th.panel, Theme.AMBER_GOLD, Theme.AMBER_GOLD,
                () -> minecraft.setScreen(new HudEditorScreen(this)));

        // === RIGHT: GIVEAWAY BOX ===
        int rx = x + leftW + gap;
        g.drawString(font, "GIVEAWAY", rx, y, Theme.AMBER_GOLD, false);
        int gy0 = cy;
        int gh = availH - 12;
        g.fill(rx, gy0, rx + rightW, gy0 + gh, th.panel);
        drawBorder(g, rx, gy0, rightW, gh, th.accent);
        g.fill(rx + 6, gy0, rx + rightW - 6, gy0 + 2, Theme.AMBER_GOLD);

        int pad = 6;
        int halfW = (rightW - pad * 3) / 2;
        int ry = gy0 + 6;

        // Row 1: Game: <mode> (opens 20-game GiveawayArcadeScreen!) | Join: IGN
        String gLabel = gm.selectedGame.title;
        if (gLabel.length() > 11) gLabel = gLabel.substring(0, 10) + ".";
        drawBtn(g, rx + pad, ry, halfW, 18, "Game: " + gLabel, Theme.mix(th.sparkBg, th.accent, 0.22f), th.accentSoft, th.accent,
                () -> minecraft.setScreen(new GiveawayArcadeScreen(this)));
        drawBtn(g, rx + pad * 2 + halfW, ry, halfW, 18, "Setup & Chars", Theme.mix(th.sparkBg, Theme.AMBER_GOLD, 0.22f), Theme.AMBER_GOLD, Theme.AMBER_GOLD,
                () -> minecraft.setScreen(new GiveawayConfigScreen(this)));
        ry += 22;

        // Row 2: Join word | Prize (with Paste support)
        g.fill(rx + pad, ry, rx + pad + halfW, ry + 16, th.sparkBg);
        drawBorder(g, rx + pad, ry, halfW, 16, th.border);
        g.drawString(font, gm.joinWord + (gm.joinByIgn ? " <ign>" : ""), rx + pad + 4, ry + 4, Theme.CREAM_TEXT, false);

        if (prizeBox != null) {
            prizeBox.setX(rx + pad * 2 + halfW);
            prizeBox.setY(ry);
            prizeBox.setWidth(halfW);
        }
        ry += 20;

        // Row 3: Start game | Play / Spin!
        drawBtn(g, rx + pad, ry, halfW, 18, gm.acceptingEntries ? "Stop Entry" : "Start game",
                Theme.mix(th.sparkBg, gm.acceptingEntries ? Theme.INGEN_RED : Theme.JUNGLE_GREEN, 0.24f),
                gm.acceptingEntries ? Theme.INGEN_RED : Theme.JUNGLE_GREEN,
                gm.acceptingEntries ? Theme.INGEN_RED : Theme.JUNGLE_GREEN, () -> {
                    if (gm.acceptingEntries) gm.stopGame();
                    else gm.startGame();
                });
        drawBtn(g, rx + pad * 2 + halfW, ry, halfW, 18, "Play Game",
                Theme.mix(th.sparkBg, Theme.AMBER_GOLD, 0.28f), Theme.AMBER_GOLD, Theme.AMBER_GOLD,
                () -> minecraft.setScreen(new GiveawayGameScreen(this, gm.selectedGame)));
        ry += 22;

        // Row 4: Reroll | Winners: N | Timer: Nm | Clear
        int qW = (rightW - pad * 5) / 4;
        drawBtn(g, rx + pad, ry, qW, 15, "Reroll", th.sparkBg, th.muted, th.border, () -> {
            String w = gm.pickRandomWinner();
            if (!w.isEmpty()) Notices.push("Winner: " + w, Theme.AMBER_GOLD);
        });
        drawBtn(g, rx + pad * 2 + qW, ry, qW, 15, "Win:" + gm.winnersCount, th.sparkBg, Theme.CREAM_TEXT, th.border,
                () -> gm.winnersCount = (gm.winnersCount % 5) + 1);
        drawBtn(g, rx + pad * 3 + qW * 2, ry, qW, 15, gm.getRemainingTimerText(), th.sparkBg, th.accentSoft, th.border,
                () -> gm.timerMinutes = (gm.timerMinutes >= 10) ? 0 : gm.timerMinutes + 1);
        drawBtn(g, rx + pad * 4 + qW * 3, ry, qW, 15, "Clear", th.sparkBg, Theme.INGEN_RED, th.border, gm::clearEntrants);
        ry += 20;

        // Entrants strip with live Minecraft skin heads!
        int entH = Math.max(30, (gy0 + gh - 16) - ry);
        g.fill(rx + pad, ry, rx + rightW - pad, ry + entH, th.sparkBg);
        drawBorder(g, rx + pad, ry, rightW - pad * 2, entH, th.border);
        g.drawString(font, "ENTRANTS (" + gm.entrants.size() + ")", rx + pad + 5, ry + 3, th.accent, false);
        int ex = rx + pad + 6;
        int ey = ry + 15;
        int shown = 0;
        for (String ign : gm.entrants) {
            if (ey + 18 > ry + entH - 2) break;
            gm.drawSkinHead(g, ign, ex, ey, 2);
            ex += 22;
            shown++;
            if (ex + 22 > rx + rightW - pad - 4) {
                ex = rx + pad + 6;
                ey += 20;
            }
            if (shown >= 24) break;
        }

        // Bottom status line
        String st = gm.acceptingEntries ? ("OPEN: " + gm.joinWord + " (" + gm.entrants.size() + ")")
                : (!gm.lastWinner.isEmpty() ? ("Last win: " + gm.lastWinner) : "No game running");
        g.drawString(font, st, rx + pad, gy0 + gh - 12, gm.acceptingEntries ? Theme.JUNGLE_GREEN : Theme.AMBER_GOLD, false);
    }

    private void renderHotkeysTab(GuiGraphics g, int x, int y, int w, int availH, Theme.SquadTheme th) {
        g.drawString(font, "HOTKEYS", x, y + 2, th.accent, false);
        drawBtn(g, x + w - 82, y - 2, 82, 15, "Reset Defaults", th.panel, Theme.CREAM_TEXT, th.border, () -> {
            rebindingKey = null;
            JurassicPayClient.resetDefaultKeys(minecraft);
            Notices.push("Hotkeys reset to defaults", Theme.AMBER_GOLD);
        });

        String[] labels = {
            "Open Jurassic Reborn Dashboard",
            "Open HUD Drag Editor",
            "Start / Pause Profit Tracking",
            "Reset Today's Profit",
            "Hunt Streak +1",
            "Reset Hunt Streak",
        };
        KeyMapping[] keys = {
            JurassicPayClient.openSettingsKey,
            JurassicPayClient.editHudKey,
            JurassicPayClient.toggleProfitKey,
            JurassicPayClient.resetProfitKey,
            JurassicPayClient.winStreakKey,
            JurassicPayClient.loseStreakKey,
        };

        int ry = y + 18;
        int rowH = 19;
        for (int i = 0; i < labels.length; i++) {
            KeyMapping km = keys[i];
            boolean listening = (km != null && km == rebindingKey);

            g.fill(x, ry, x + w, ry + rowH, th.panel);
            drawBorder(g, x, ry, w, rowH, listening ? Theme.AMBER_GOLD : th.border);
            g.fill(x, ry, x + 2, ry + rowH, listening ? Theme.AMBER_GOLD : th.accent);
            g.drawString(font, labels[i], x + 8, ry + 6, Theme.CREAM_TEXT, false);

            // Keybind button + small unbind X button
            int unbindW = 16;
            int btnW = 78;
            int ux = x + w - unbindW - 4;
            int bx = ux - btnW - 4;
            String keyTxt = listening ? "> Press key <" : (km != null ? km.getTranslatedKeyMessage().getString() : "None");
            int kBg = listening ? Theme.mix(th.bg, Theme.AMBER_GOLD, 0.28f) : th.sparkBg;
            int kFg = listening ? Theme.AMBER_GOLD : th.accentSoft;
            int kBd = listening ? Theme.AMBER_GOLD : th.accent;

            drawBtn(g, bx, ry + 2, btnW, rowH - 4, keyTxt, kBg, kFg, kBd, () -> {
                if (km != null) {
                    rebindingKey = (rebindingKey == km) ? null : km;
                }
            });
            drawBtn(g, ux, ry + 2, unbindW, rowH - 4, "x", th.bg, Theme.INGEN_RED, th.border, () -> {
                if (km != null) {
                    rebindingKey = null;
                    km.setKey(InputConstants.UNKNOWN);
                    KeyMapping.resetMapping();
                    if (minecraft != null && minecraft.options != null) minecraft.options.save();
                    Notices.push("Keybind cleared", Theme.AMBER_GOLD);
                }
            });
            ry += rowH + 4;
        }
        String hint = rebindingKey != null
                ? "Press any key to bind  •  ESC cancels  •  Backspace clears"
                : "Click a key button to rebind  •  Syncs with Minecraft Controls";
        g.drawString(font, hint, x, ry + 5, rebindingKey != null ? Theme.AMBER_GOLD : th.muted, false);
    }

    private int toggleRow(GuiGraphics g, int x, int y, int w, String label, boolean state, Theme.SquadTheme th, Runnable onToggle) {
        g.fill(x, y, x + w, y + 17, th.panel);
        drawBorder(g, x, y, w, 17, th.border);
        g.drawString(font, label, x + 8, y + 5, Theme.CREAM_TEXT, false);
        int bw = 38;
        drawBtn(g, x + w - bw - 3, y + 2, bw, 13, state ? "ON" : "OFF", state ? Theme.JUNGLE_GREEN : th.bg, state ? 0xFF0A1016 : Theme.INGEN_RED, state ? Theme.JUNGLE_GREEN : th.border, onToggle);
        return y + 20;
    }

    private int miniToggle(GuiGraphics g, int x, int y, int w, String label, boolean state, Theme.SquadTheme th, Runnable onToggle) {
        drawBtn(g, x, y, w, 16, label + ": " + (state ? "ON" : "OFF"), state ? Theme.mix(th.bg, th.accent, 0.25f) : th.bg, state ? th.accentSoft : th.muted, state ? th.accent : th.border, onToggle);
        return y + 19;
    }

    private void chipRow(GuiGraphics g, int x, int y, String[] opts, String active, Theme.SquadTheme th, java.util.function.Consumer<String> onSelect) {
        int cx = x;
        for (String opt : opts) {
            int cw = Math.max(36, font.width(opt) + 12);
            boolean sel = opt.equalsIgnoreCase(active);
            drawBtn(g, cx, y, cw, 16, opt, sel ? th.accent : th.panel, sel ? 0xFF0A1016 : Theme.CREAM_TEXT, sel ? th.accent : th.border, () -> onSelect.accept(opt));
            cx += cw + 4;
        }
    }

    private void drawBtn(GuiGraphics g, int x, int y, int w, int h, String text, int bg, int fg, int border, Runnable action) {
        // Rounded pill shape (smooth stair-stepped corners matching mockups)
        int r = Math.min(5, Math.min(w, h) / 2 - 1);
        drawRoundedPill(g, x, y, w, h, r, bg, border);
        // Disable Minecraft's muddy drop shadow on buttons so text stays razor-sharp!
        int tx = x + (w - font.width(text)) / 2;
        int ty = y + (h - 7) / 2;
        g.drawString(font, text, tx, ty, fg, false);
        hitboxes.add(new HitRect(x, y, w, h, action));
    }

    private void drawRoundedPill(GuiGraphics g, int x, int y, int w, int h, int r, int bg, int border) {
        // Outer border layer
        for (int row = 0; row < h; row++) {
            int inset = cornerInset(row, h, r);
            g.fill(x + inset, y + row, x + w - inset, y + row + 1, border);
        }
        // Inner fill layer (1px inside border)
        for (int row = 1; row < h - 1; row++) {
            int inset = cornerInset(row, h, r) + 1;
            int prev = cornerInset(row - 1, h, r);
            int next = cornerInset(row + 1, h, r);
            int innerInset = Math.max(inset, Math.max(prev + 1, next + 1));
            if (x + w - innerInset > x + innerInset) {
                g.fill(x + innerInset, y + row, x + w - innerInset, y + row + 1, bg);
            }
        }
    }

    private static int cornerInset(int row, int h, int r) {
        if (r <= 0) return 0;
        int dy = -1;
        if (row < r) dy = r - row;
        else if (row >= h - r) dy = row - (h - r - 1);
        if (dy <= 0) return 0;
        return r - (int) Math.floor(Math.sqrt(Math.max(0, r * r - dy * dy)));
    }

    private void drawStat(GuiGraphics g, int x, int y, String label, String value, int col, Theme.SquadTheme th) {
        g.drawString(font, label, x, y, th.muted, false);
        g.drawString(font, value, x, y + 9, col, false);
    }

    private void drawBorder(GuiGraphics g, int x, int y, int w, int h, int col) {
        g.fill(x, y, x + w, y + 1, col);
        g.fill(x, y + h - 1, x + w, y + h, col);
        g.fill(x, y, x + 1, y + h, col);
        g.fill(x + w - 1, y, x + w, y + h, col);
    }

    private void drawLine(GuiGraphics g, int x0, int y0, int x1, int y1, int col) {
        int steps = Math.max(1, Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
        for (int i = 0; i <= steps; i++) {
            int px = x0 + Math.round((x1 - x0) * (i / (float) steps));
            int py = y0 + Math.round((y1 - y0) * (i / (float) steps));
            g.fill(px, py, px + 2, py + 2, col);
        }
    }

    private void drawChartSegment(GuiGraphics g, int x0, int y0, int x1, int y1, int col, int fillCol, int bottomY) {
        int steps = Math.max(1, Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
        for (int i = 0; i <= steps; i++) {
            int px = x0 + Math.round((x1 - x0) * (i / (float) steps));
            int py = y0 + Math.round((y1 - y0) * (i / (float) steps));
            if (py < bottomY) g.fill(px, py, px + 1, bottomY, fillCol);
            g.fill(px, py, px + 2, py + 2, col);
        }
    }

    private void drawDinoTracker(GuiGraphics g, int x, int y, boolean up) {
        if (up) {
            // Detailed pixel-art T-Rex (when >= $0)
            int green = Theme.JUNGLE_GREEN, dark = 0xFF15803D, belly = 0xFFBBF7D0, teeth = 0xFFFFFFFF;
            g.fill(x - 6, y + 6, x - 1, y + 8, dark);    // tail
            g.fill(x - 2, y + 5, x + 2, y + 9, green);
            g.fill(x + 1, y + 4, x + 7, y + 9, green);   // torso
            g.fill(x + 2, y + 8, x + 6, y + 10, belly);  // belly
            g.fill(x + 2, y + 3, x + 6, y + 4, dark);    // back ridge
            g.fill(x + 7, y + 6, x + 10, y + 7, Theme.AMBER_GOLD); // tiny arm
            g.fill(x + 5, y, x + 13, y + 4, green);      // big head
            g.fill(x + 6, y, x + 12, y + 1, dark);       // brow
            g.fill(x + 9, y + 1, x + 10, y + 2, 0xFF0A1016); // eye
            g.fill(x + 6, y + 4, x + 12, y + 5, dark);   // lower jaw
            g.fill(x + 9, y + 3, x + 10, y + 4, teeth);  // teeth
            g.fill(x + 11, y + 3, x + 12, y + 4, teeth);
            g.fill(x + 1, y + 9, x + 3, y + 12, dark);   // legs
            g.fill(x + 5, y + 9, x + 7, y + 12, dark);
        } else {
            // Detailed pixel-art Triceratops (when < $0)
            int red = Theme.INGEN_RED, dark = Theme.INGEN_RED_DARK, horn = Theme.CREAM_TEXT, belly = 0xFFFECACA;
            g.fill(x - 7, y + 6, x - 3, y + 8, dark);    // tail
            g.fill(x - 4, y + 4, x + 4, y + 9, red);     // body
            g.fill(x - 3, y + 8, x + 3, y + 10, belly);  // belly
            g.fill(x + 3, y, x + 7, y + 7, dark);        // armored frill
            g.fill(x + 4, y - 1, x + 6, y + 1, Theme.AMBER_GOLD); // frill rim
            g.fill(x + 6, y + 3, x + 12, y + 8, red);    // head
            g.fill(x + 8, y + 4, x + 9, y + 5, 0xFF0A1016); // eye
            g.fill(x + 6, y + 1, x + 10, y + 2, horn);   // upper horns
            g.fill(x + 9, y + 2, x + 13, y + 3, horn);
            g.fill(x + 12, y + 5, x + 14, y + 6, horn);  // nose horn
            g.fill(x - 3, y + 9, x - 1, y + 12, dark);   // four sturdy legs
            g.fill(x + 2, y + 9, x + 4, y + 12, dark);
            g.fill(x + 7, y + 8, x + 9, y + 11, dark);
        }
    }

    /** Helper that fills a rectangle strictly clipped inside popup bounds [xMin..xMax, yMin..yMax]. */
    private static void clipFill(GuiGraphics g, int x0, int y0, int x1, int y1, int col, int xMin, int yMin, int xMax, int yMax) {
        int cx0 = Math.max(xMin, x0);
        int cy0 = Math.max(yMin, y0);
        int cx1 = Math.min(xMax, x1);
        int cy1 = Math.min(yMax, y1);
        if (cx1 > cx0 && cy1 > cy0) g.fill(cx0, cy0, cx1, cy1, col);
    }

    /** Renders animated theme scenery INSIDE the floating main menu popup window. */
    private void drawMenuThemeInsidePopup(GuiGraphics g, Theme.SquadTheme th, double now, int bx0, int by0, int bx1, int by1) {
        int pw = Math.max(1, bx1 - bx0);
        int ph = Math.max(1, by1 - by0);
        switch (th) {
            case ECHO -> {
                // STAR: cosmic glow + twinkling stars + flying ringed planets + moon + shooting stars inside the popup
                clipFill(g, bx0, by0, bx1, by1, Theme.withAlpha(0xFF1A0A04, 0.28f), bx0, by0, bx1, by1);
                for (int i = 0; i < 34; i++) {
                    int sx = bx0 + ((i * 151 + 17) % pw);
                    int sy = by0 + ((i * 89 + 13) % ph);
                    float tw = 0.25f + 0.65f * (0.5f + 0.5f * (float) Math.sin(now * (1.8 + (i % 5) * 0.45) + i * 1.7));
                    int col = Theme.withAlpha(i % 3 == 0 ? 0xFFFDBA74 : 0xFFFFFFFF, tw * 0.62f);
                    clipFill(g, sx, sy, sx + 1, sy + 1, col, bx0, by0, bx1, by1);
                    if (i % 5 == 0 && tw > 0.62f) {
                        clipFill(g, sx - 2, sy, sx + 3, sy + 1, Theme.withAlpha(col, 0.30f), bx0, by0, bx1, by1);
                        clipFill(g, sx, sy - 2, sx + 1, sy + 3, Theme.withAlpha(col, 0.30f), bx0, by0, bx1, by1);
                    }
                }
                // Ringed Saturn planet gliding inside left-top area
                int lx = bx0 + 38 + (int) Math.round(Math.sin(now * 0.48) * 14.0);
                int ly = by0 + 78 + (int) Math.round(Math.cos(now * 0.36) * 24.0);
                drawClippedPlanet(g, lx, ly, 13, 0xFFFDBA74, 0xFFEA580C, 0xFF7C2D12, true, 0xFFFEF08A, bx0, by0, bx1, by1);

                // Larger ringed planet + orbiting moon gliding inside right side
                int rx = bx1 - 44 + (int) Math.round(Math.cos(now * 0.42) * 12.0);
                int ry = by1 - 86 + (int) Math.round(Math.sin(now * 0.34) * 22.0);
                drawClippedPlanet(g, rx, ry, 16, 0xFFFED7AA, 0xFFC2410C, 0xFF431407, true, 0xFFFB923C, bx0, by0, bx1, by1);
                int mx = rx + (int) Math.round(Math.cos(now * 1.25) * 25.0);
                int my = ry + (int) Math.round(Math.sin(now * 1.25) * 9.0);
                clipFill(g, mx - 2, my - 2, mx + 2, my + 2, Theme.withAlpha(0xFFFFFFFF, 0.78f), bx0, by0, bx1, by1);

                // Small crimson planet drifting near bottom-left
                int tx = bx0 + 74 + (int) Math.round(Math.sin(now * 0.60 + 1.8) * 16.0);
                int ty = by1 - 48 + (int) Math.round(Math.cos(now * 0.46) * 10.0);
                drawClippedPlanet(g, tx, ty, 7, 0xFFFCA5A5, 0xFFB91C1C, 0xFF450A0A, false, 0, bx0, by0, bx1, by1);

                // Shooting stars streaking across popup interior
                for (int i = 0; i < 2; i++) {
                    double st = (now * (0.28 + i * 0.09) + i * 0.47) % 1.0;
                    if (st < 0.38) {
                        float p = (float) (st / 0.38);
                        int hx = bx0 + (i == 0 ? 18 : pw / 2) + (int) Math.round(p * 120.0);
                        int hy = by0 + (i == 0 ? 28 : 42) + (int) Math.round(p * 55.0);
                        clipFill(g, hx - 16, hy - 1, hx, hy, Theme.withAlpha(0xFFFDBA74, (1f - p) * 0.30f), bx0, by0, bx1, by1);
                        clipFill(g, hx - 8, hy, hx, hy + 1, Theme.withAlpha(0xFFFFFFFF, (1f - p) * 0.72f), bx0, by0, bx1, by1);
                        clipFill(g, hx, hy, hx + 2, hy + 2, Theme.withAlpha(0xFFFFFFFF, (1f - p) * 0.85f), bx0, by0, bx1, by1);
                    }
                }
            }
            case BLUE -> {
                // VELO: blazing diagonal meteors + subtle lightning + volcanic ridge + rising embers inside popup
                for (int x = bx0; x < bx1; x += 6) {
                    int h = 14 + (int) Math.round(Math.abs(Math.sin((x - bx0) * 0.03 + 0.6)) * 18.0);
                    clipFill(g, x, by1 - h, Math.min(bx1, x + 6), by1, Theme.withAlpha(0xFF061E30, 0.55f), bx0, by0, bx1, by1);
                }
                for (int i = 0; i < 4; i++) {
                    double period = 2.6 + i * 0.65;
                    double mp = ((now + i * 0.9) % period) / period;
                    if (mp < 0.72) {
                        float t = (float) (mp / 0.72);
                        int hx = bx0 + 20 + i * (pw / 4) + Math.round(t * 70f);
                        int hy = by0 + Math.round(t * (ph * 0.82f));
                        for (int k = 7; k >= 1; k--) {
                            float fade = (1f - k / 8f) * (1f - t * 0.25f) * 0.70f;
                            int tc = k <= 2 ? 0xFFFFFBEB : (k <= 4 ? 0xFFF97316 : 0xFF38BDF8);
                            clipFill(g, hx - k * 4, hy - k * 3, hx - k * 4 + 3, hy - k * 3 + 3, Theme.withAlpha(tc, fade), bx0, by0, bx1, by1);
                        }
                        clipFill(g, hx, hy, hx + 3, hy + 3, Theme.withAlpha(0xFFFFFBEB, 0.85f), bx0, by0, bx1, by1);
                    }
                }
                if ((now % 3.4) < 0.16) {
                    int lx = bx0 + pw / 4;
                    for (int y = by0; y < by1; y += 8) {
                        int jx = lx + (int) Math.round(Math.sin(y * 0.3 + now * 40.0) * 5.0);
                        clipFill(g, jx, y, jx + 2, y + 8, Theme.withAlpha(0xFF7DD3FC, 0.45f), bx0, by0, bx1, by1);
                    }
                }
                for (int i = 0; i < 16; i++) {
                    float et = (float) ((now * (0.25 + (i % 4) * 0.06) + i * 0.19) % 1.0);
                    int ex = bx0 + ((i * 47) % pw);
                    int ey = by1 - (int) Math.round(et * ph);
                    clipFill(g, ex, ey, ex + 2, ey + 2, Theme.withAlpha(i % 2 == 0 ? 0xFFFB923C : 0xFF38BDF8, (1f - et) * 0.55f), bx0, by0, bx1, by1);
                }
            }
            case DELTA -> {
                // OGRE: canopy sunbeams + swaying jungle vines + pine silhouettes + golden fireflies inside popup
                int[] beamXs = {bx0 + 18, bx1 - 80};
                for (int bxStart : beamXs) {
                    for (int y = by0; y < by1; y += 6) {
                        float dt = (y - by0) / (float) ph;
                        int bx = bxStart + Math.round(dt * 32f);
                        int bw = 16 + Math.round(dt * 14f);
                        clipFill(g, bx, y, bx + bw, y + 6, Theme.withAlpha(0xFF86EFAC, (1f - dt) * 0.08f), bx0, by0, bx1, by1);
                    }
                }
                int[] pxs = {bx0 + 22, bx0 + 52, bx1 - 52, bx1 - 22};
                for (int i = 0; i < pxs.length; i++) {
                    int pH = 40 + (i % 2) * 16;
                    for (int row = 0; row < pH; row += 2) {
                        int hw = Math.max(2, (row * 14) / pH);
                        clipFill(g, pxs[i] - hw, by1 - pH + row, pxs[i] + hw, by1 - pH + row + 2,
                                Theme.withAlpha(row % 6 == 0 ? 0xFF072315 : 0xFF0D3D23, 0.58f), bx0, by0, bx1, by1);
                    }
                }
                int[] vxs = {bx0 + 12, bx0 + 34, bx1 - 34, bx1 - 12};
                for (int i = 0; i < vxs.length; i++) {
                    int vl = ph / 2 + (i % 2) * 28;
                    for (int y = 0; y < vl; y += 4) {
                        int sway = (int) Math.round(Math.sin(now * 1.4 + i * 1.1 + y * 0.03) * (y * 0.05));
                        int vx = vxs[i] + sway;
                        clipFill(g, vx, by0 + y, vx + 2, by0 + y + 4, Theme.withAlpha(0xFF22C55E, 0.36f), bx0, by0, bx1, by1);
                        if (y % 12 == 0) {
                            clipFill(g, vx - 3, by0 + y, vx + 5, by0 + y + 3, Theme.withAlpha(0xFF4ADE80, 0.30f), bx0, by0, bx1, by1);
                        }
                    }
                }
                for (int i = 0; i < 16; i++) {
                    float a = 0.28f + 0.60f * (0.5f + 0.5f * (float) Math.sin(now * (2.0 + (i % 5) * 0.4) + i * 1.7));
                    int fx = bx0 + 12 + (int) Math.round((0.5 + 0.45 * Math.sin(now * (0.42 + (i % 3) * 0.14) + i * 1.9)) * (pw - 24));
                    int fy = by0 + 24 + (int) Math.round((0.5 + 0.45 * Math.cos(now * (0.55 + (i % 4) * 0.11) + i * 2.3)) * (ph - 40));
                    clipFill(g, fx - 2, fy - 2, fx + 3, fy + 3, Theme.withAlpha(0xFFBEF264, a * 0.22f), bx0, by0, bx1, by1);
                    clipFill(g, fx, fy, fx + 2, fy + 2, Theme.withAlpha(0xFFFEF08A, a * 0.78f), bx0, by0, bx1, by1);
                }
            }
            case CHARLIE -> {
                // GRIM: volumetric underwater god-rays + rolling waves + swaying kelp + glossy rising bubbles inside popup
                int[] rayXs = {bx0 + 16, bx0 + 78, bx1 - 92, bx1 - 36};
                for (int i = 0; i < rayXs.length; i++) {
                    int sway = (int) Math.round(Math.sin(now * 0.7 + i * 1.4) * 8.0);
                    for (int y = by0; y < by1; y += 6) {
                        float dt = (y - by0) / (float) ph;
                        int rx = rayXs[i] + sway + Math.round(dt * 22f);
                        int rw = 14 + Math.round(dt * 14f);
                        clipFill(g, rx, y, rx + rw, y + 6, Theme.withAlpha(0xFF67E8F9, (1f - dt * 0.8f) * 0.09f), bx0, by0, bx1, by1);
                    }
                }
                int[] kxs = {bx0 + 16, bx0 + 34, bx1 - 34, bx1 - 16};
                for (int i = 0; i < kxs.length; i++) {
                    int kh = 38 + (i % 2) * 14;
                    for (int y = by1; y > by1 - kh; y -= 4) {
                        int sway = (int) Math.round(Math.sin(now * 1.5 + i + (by1 - y) * 0.08) * 3.0);
                        clipFill(g, kxs[i] + sway, y - 4, kxs[i] + sway + 3, y, Theme.withAlpha(0xFF0F766E, 0.45f), bx0, by0, bx1, by1);
                    }
                }
                for (int x = bx0; x < bx1; x += 4) {
                    int wy1 = by1 - 16 + (int) Math.round(Math.sin(now * 2.2 + x * 0.04) * 4.0);
                    clipFill(g, x, wy1, x + 4, by1, Theme.withAlpha(0xFF083A4B, 0.48f), bx0, by0, bx1, by1);
                    int wy2 = by1 - 10 + (int) Math.round(Math.sin(now * 3.2 + x * 0.06 + 1.5) * 3.5);
                    clipFill(g, x, wy2, x + 4, by1, Theme.withAlpha(0xFF0E7490, 0.42f), bx0, by0, bx1, by1);
                    clipFill(g, x, wy2, x + 4, wy2 + 1, Theme.withAlpha(0xFF67E8F9, 0.55f), bx0, by0, bx1, by1);
                }
                for (int i = 0; i < 16; i++) {
                    float bt = (float) ((now * (0.18 + (i % 4) * 0.05) + i * 0.14) % 1.0);
                    int bx = bx0 + 10 + ((i * 53) % (pw - 20)) + (int) Math.round(Math.sin(now * 2.0 + i) * 3.0);
                    int by = by1 - 8 - (int) Math.round(bt * (ph - 20));
                    int bs = (i % 3 == 0) ? 4 : 3;
                    float ba = (1f - bt * 0.55f) * 0.58f;
                    clipFill(g, bx, by, bx + bs, by + bs, Theme.withAlpha(0xFF2DD4BF, ba * 0.28f), bx0, by0, bx1, by1);
                    clipFill(g, bx, by, bx + bs, by + 1, Theme.withAlpha(0xFF67E8F9, ba), bx0, by0, bx1, by1);
                    clipFill(g, bx, by, bx + 1, by + 1, Theme.withAlpha(0xFFFFFFFF, ba * 0.90f), bx0, by0, bx1, by1);
                }
            }
        }
    }

    /** Draws a smooth layered planet clipped strictly inside popup bounds. */
    private static void drawClippedPlanet(GuiGraphics g, int cx, int cy, int r, int hiCol, int midCol, int darkCol,
                                          boolean ringed, int ringCol, int xMin, int yMin, int xMax, int yMax) {
        if (ringed) {
            int rw = (int) Math.round(r * 1.9);
            for (int rx = -rw; rx <= rw; rx++) {
                int ry = cy - 2 + (int) Math.round(rx * -0.24);
                clipFill(g, cx + rx, ry, cx + rx + 1, ry + 2, Theme.withAlpha(ringCol, 0.34f), xMin, yMin, xMax, yMax);
            }
        }
        for (int dy = -r; dy <= r; dy++) {
            int hw = (int) Math.round(Math.sqrt(Math.max(0.0, r * r - dy * dy)));
            int bandCol = dy < -r / 3 ? hiCol : (dy < r / 3 ? midCol : darkCol);
            clipFill(g, cx - hw, cy + dy, cx + hw + 1, cy + dy + 1, Theme.withAlpha(bandCol, 0.58f), xMin, yMin, xMax, yMax);
        }
        if (ringed) {
            int rw = (int) Math.round(r * 1.9);
            for (int rx = -rw; rx <= rw; rx++) {
                int ry = cy + 2 + (int) Math.round(rx * -0.24);
                if (ry > cy - r / 3) {
                    clipFill(g, cx + rx, ry, cx + rx + 1, ry + 2, Theme.withAlpha(ringCol, 0.55f), xMin, yMin, xMax, yMax);
                }
            }
        }
    }
}
