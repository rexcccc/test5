package com.jurassicpay;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;

public class JurassicPayConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("jurassicpay.json");
    private static JurassicPayConfig INSTANCE;

    // General / Settings
    public boolean chatColors = true;
    public boolean trackSells = true;
    public boolean trackBuys = true;
    public boolean soundEffects = true;
    public boolean saveDataOnExit = true;
    public int hudScalePercent = 100; // 50% to 150%, step 10%
    public int popupOpacityPercent = 90; // 30% to 100%, step 10%
    public int buttonOpacityPercent = 85; // 0% to 100%, step 10%
    public String theme = "COMET"; // COMET, STAR, OGRE, GRIM

    // Safety / High-Voltage /pay
    public boolean confirmPayEnabled = true;
    public boolean maxSingleCapEnabled = true;
    public boolean duplicatePayGuard = true;
    public boolean confirmCooldown = true;
    public String confirmPayThreshold = "1B";
    public String hardCapLimit = "25B";

    // Order Arrows (Ely Arrow & Drag Head Arrow)
    public boolean orderArrowsEnabled = true;
    public String elyArrowPrices = "";
    public String elyArrowItemPrice = "";
    public String dragHeadArrowPrices = "";
    public String dragHeadArrowItemPrice = "";
    public String elyOrderBuyPrice = "";
    public String dragHeadOrderBuyPrice = "";

    // Animations & Overlays
    public boolean showBottomCreatureStrip = true;
    public boolean payAnimationEnabled = true;
    public double animationIntensity = 0.65; // 0.0 = 10M (weak), 1.0 = 1B+ (max)
    public String swimSpeed = "Normal"; // Slow, Normal, Fast, Turbo
    public String popupStyle = "Slide Down"; // Slide Down, Roar Zoom, Amber Flash, Minimal
    public String bigAnimPreset = "500M"; // 300M, 400M, 500M, 600M, 750M, 1B+

    // Alerts
    public boolean popupEnabled = true;
    public boolean toastNotices = true;
    public boolean streakAlerts = true;
    public String minApexPopupThreshold = "0";
    public String bigPopupThreshold = "500M";
    public String alertSoundStyle = "Amber Chime"; // Amber Chime, T-Rex Roar, Electric Fence, Muted

    // HUD layout & modes
    public double taxPercent = 5.0;
    public boolean showProfitHud = true;
    public boolean compactProfitHud = false;
    public int profitHudX = 12;
    public int profitHudY = 12;

    public boolean showStreakHud = true;
    public int streakHudX = 12;
    public int streakHudY = 108;

    public boolean showTaxHud = true;
    public int taxHudX = 12;
    public int taxHudY = 148;

    public boolean showGiveawayHud = true;
    public int giveawayHudX = 12;
    public int giveawayHudY = 190;

    // Per-card HUD scale (50% to 200%) & Profit HUD display mode
    public int profitHudScale = 100;
    public int streakHudScale = 100;
    public int taxHudScale = 100;
    public int giveawayHudScale = 100;
    public String profitHudMode = "Both"; // Both, Graph Only, Money Only

    // Dedicated live Balance HUD card
    public boolean showBalanceHud = true;
    public boolean customCrosshair = true;
    public int balanceHudX = 236;
    public int balanceHudY = 12;
    public int balanceHudScale = 100;

    public static JurassicPayConfig get() {
        if (INSTANCE == null) {
            INSTANCE = load();
        }
        return INSTANCE;
    }

    public Theme.SquadTheme getSquadTheme() {
        return Theme.SquadTheme.fromName(theme);
    }

    public float getHudScale() {
        return Math.max(50, Math.min(150, hudScalePercent)) / 100.0f;
    }

    public float getProfitHudScale() {
        return getHudScale() * (Math.max(50, Math.min(200, profitHudScale)) / 100.0f);
    }

    public float getStreakHudScale() {
        return getHudScale() * (Math.max(50, Math.min(200, streakHudScale)) / 100.0f);
    }

    public float getTaxHudScale() {
        return getHudScale() * (Math.max(50, Math.min(200, taxHudScale)) / 100.0f);
    }

    public float getGiveawayHudScale() {
        return getHudScale() * (Math.max(50, Math.min(200, giveawayHudScale)) / 100.0f);
    }

    public float getBalanceHudScale() {
        return getHudScale() * (Math.max(50, Math.min(200, balanceHudScale)) / 100.0f);
    }

    public float getPopupOpacity() {
        return Math.max(30, Math.min(100, popupOpacityPercent)) / 100.0f;
    }

    public float getButtonOpacity() {
        return Math.max(0, Math.min(100, buttonOpacityPercent)) / 100.0f;
    }

    public BigDecimal getMinApexPopupThresholdValue() {
        BigDecimal v = Money.parseCompact(minApexPopupThreshold);
        if (v == null || v.signum() < 0) return BigDecimal.ZERO;
        return v;
    }

    public BigDecimal getBigPopupThresholdValue() {
        BigDecimal v = Money.parseCompact(bigPopupThreshold);
        if (v == null || v.signum() <= 0) return BigDecimal.valueOf(500_000_000L);
        return v;
    }

    public BigDecimal getConfirmPayThresholdValue() {
        BigDecimal v = Money.parseCompact(confirmPayThreshold);
        return v != null ? v : BigDecimal.valueOf(1_000_000_000L);
    }

    public BigDecimal getArrowWinCost(String type, String status, BigDecimal fallbackPaid) {
        boolean isEly = type != null && type.contains("Ely");
        if ("ORDERED".equalsIgnoreCase(status)) {
            return getOrder2xCost(type, fallbackPaid);
        }
        String itemRaw = isEly ? elyArrowItemPrice : dragHeadArrowItemPrice;
        if (itemRaw != null && !itemRaw.isBlank()) {
            BigDecimal parsed = Money.parseCompact(itemRaw.trim().replace("$", "").replace(",", ""));
            if (parsed != null && parsed.signum() > 0) {
                return parsed;
            }
        }
        return fallbackPaid.multiply(BigDecimal.valueOf(2));
    }

    public BigDecimal getOrder2xCost(String type, BigDecimal fallbackPaid) {
        String raw = (type != null && type.contains("Ely")) ? elyOrderBuyPrice : dragHeadOrderBuyPrice;
        if (raw != null && !raw.isBlank()) {
            BigDecimal parsed = Money.parseCompact(raw.trim().replace("$", "").replace(",", ""));
            if (parsed != null && parsed.signum() > 0) {
                return parsed.multiply(BigDecimal.valueOf(2));
            }
        }
        return fallbackPaid.multiply(BigDecimal.valueOf(2));
    }

    public String[] matchOrderArrow(BigDecimal amount) {
        if (!orderArrowsEnabled || amount == null || amount.signum() <= 0) return null;
        if (matchesPriceList(elyArrowPrices, amount)) return new String[]{"Ely Arrow", "PAID"};
        if (matchesPriceList(dragHeadArrowPrices, amount)) return new String[]{"Dragon Head", "PAID"};
        if (matchesPriceList(elyOrderBuyPrice, amount) || matchesPriceList2x(elyOrderBuyPrice, amount)) return new String[]{"Ely Arrow", "ORDERED"};
        if (matchesPriceList(dragHeadOrderBuyPrice, amount) || matchesPriceList2x(dragHeadOrderBuyPrice, amount)) return new String[]{"Dragon Head", "ORDERED"};
        return null;
    }

    public String matchOrderArrowType(BigDecimal amount) {
        String[] m = matchOrderArrow(amount);
        return m != null ? m[0] : null;
    }

    private static boolean matchesPriceList(String list, BigDecimal amount) {
        if (list == null || list.isBlank()) return false;
        for (String part : list.split("[,;]")) {
            String clean = part.trim().replace("$", "").replace(",", "");
            if (clean.isEmpty()) continue;
            BigDecimal parsed = Money.parseCompact(clean);
            if (parsed != null && parsed.signum() > 0 && parsed.compareTo(amount) == 0) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesPriceList2x(String list, BigDecimal amount) {
        if (list == null || list.isBlank()) return false;
        for (String part : list.split("[,;]")) {
            String clean = part.trim().replace("$", "").replace(",", "");
            if (clean.isEmpty()) continue;
            BigDecimal parsed = Money.parseCompact(clean);
            if (parsed != null && parsed.signum() > 0 && parsed.multiply(BigDecimal.valueOf(2)).compareTo(amount) == 0) {
                return true;
            }
        }
        return false;
    }

    public void resetDefaults() {
        chatColors = true;
        trackSells = true;
        trackBuys = true;
        soundEffects = true;
        saveDataOnExit = true;
        hudScalePercent = 100;
        popupOpacityPercent = 90;
        buttonOpacityPercent = 85;
        theme = "COMET";
        confirmPayEnabled = true;
        maxSingleCapEnabled = true;
        duplicatePayGuard = true;
        confirmCooldown = true;
        confirmPayThreshold = "1B";
        hardCapLimit = "25B";
        orderArrowsEnabled = true;
        elyArrowPrices = "";
        elyArrowItemPrice = "";
        dragHeadArrowPrices = "";
        dragHeadArrowItemPrice = "";
        elyOrderBuyPrice = "";
        dragHeadOrderBuyPrice = "";
        showBottomCreatureStrip = true;
        payAnimationEnabled = true;
        animationIntensity = 0.65;
        swimSpeed = "Normal";
        popupStyle = "Slide Down";
        bigAnimPreset = "500M";
        popupEnabled = true;
        toastNotices = true;
        streakAlerts = true;
        minApexPopupThreshold = "0";
        bigPopupThreshold = "500M";
        alertSoundStyle = "Amber Chime";
        showProfitHud = true;
        compactProfitHud = false;
        profitHudScale = 100;
        streakHudScale = 100;
        taxHudScale = 100;
        giveawayHudScale = 100;
        profitHudMode = "Both";
        showBalanceHud = true;
        customCrosshair = true;
        balanceHudScale = 100;
        save();
    }

    public void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(this));
        } catch (IOException ignored) {}
    }

    private static JurassicPayConfig load() {
        try {
            if (Files.exists(FILE)) {
                JurassicPayConfig cfg = GSON.fromJson(Files.readString(FILE), JurassicPayConfig.class);
                if (cfg != null) {
                    if (cfg.theme == null || cfg.theme.isBlank()) cfg.theme = "COMET";
                    if (cfg.hudScalePercent < 50 || cfg.hudScalePercent > 150) cfg.hudScalePercent = 100;
                    if (cfg.popupOpacityPercent < 30 || cfg.popupOpacityPercent > 100) cfg.popupOpacityPercent = 90;
                    if (cfg.buttonOpacityPercent < 0 || cfg.buttonOpacityPercent > 100) cfg.buttonOpacityPercent = 85;
                    if (cfg.minApexPopupThreshold == null || cfg.minApexPopupThreshold.isBlank()) cfg.minApexPopupThreshold = "0";
                    if (cfg.bigPopupThreshold == null || cfg.bigPopupThreshold.isBlank()) cfg.bigPopupThreshold = "500M";
                    if (cfg.profitHudScale < 50 || cfg.profitHudScale > 200) cfg.profitHudScale = 100;
                    if (cfg.streakHudScale < 50 || cfg.streakHudScale > 200) cfg.streakHudScale = 100;
                    if (cfg.taxHudScale < 50 || cfg.taxHudScale > 200) cfg.taxHudScale = 100;
                    if (cfg.giveawayHudScale < 50 || cfg.giveawayHudScale > 200) cfg.giveawayHudScale = 100;
                    if (cfg.profitHudMode == null || cfg.profitHudMode.isBlank()) cfg.profitHudMode = "Both";
                    if (cfg.balanceHudScale < 50 || cfg.balanceHudScale > 200) cfg.balanceHudScale = 100;
                    if (cfg.elyArrowPrices == null) cfg.elyArrowPrices = "";
                    if (cfg.elyArrowItemPrice == null) cfg.elyArrowItemPrice = "";
                    if (cfg.dragHeadArrowPrices == null) cfg.dragHeadArrowPrices = "";
                    if (cfg.dragHeadArrowItemPrice == null) cfg.dragHeadArrowItemPrice = "";
                    if (cfg.elyOrderBuyPrice == null) cfg.elyOrderBuyPrice = "";
                    if (cfg.dragHeadOrderBuyPrice == null) cfg.dragHeadOrderBuyPrice = "";
                    return cfg;
                }
            }
        } catch (Exception ignored) {}
        JurassicPayConfig def = new JurassicPayConfig();
        def.save();
        return def;
    }
}
