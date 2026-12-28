package com.jurassicpay;

import java.math.BigDecimal;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

public class JurassicPayClient implements ClientModInitializer {
    public static final String MOD_ID = "jurassicpay";
    public static boolean allowNextPay = false;
    private static volatile long lastSellCmdMs = 0L;
    private static volatile long lastBalCmdMs = 0L;
    private static int scoreboardSyncTicks = 0;
    private static volatile long lastSellEventMs = 0L;
    private static volatile BigDecimal lastSellEventAmt = BigDecimal.ZERO;
    private static volatile long lastBuyCmdMs = 0L;
    private static volatile long lastBuyEventMs = 0L;
    private static volatile BigDecimal lastBuyEventAmt = BigDecimal.ZERO;

    public static KeyMapping openSettingsKey;
    public static KeyMapping toggleProfitKey;
    public static KeyMapping resetProfitKey;
    public static KeyMapping winStreakKey;
    public static KeyMapping loseStreakKey;
    public static KeyMapping editHudKey;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category cat = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));

        openSettingsKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jurassicpay.open_settings", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, cat));
        toggleProfitKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jurassicpay.toggle_profit", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, cat));
        resetProfitKey  = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jurassicpay.reset_profit",  InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, cat));
        winStreakKey    = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jurassicpay.win",           InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UP, cat));
        loseStreakKey   = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jurassicpay.lose",          InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_DOWN, cat));
        editHudKey      = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jurassicpay.edit_hud",      InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, cat));

        // Incoming chat tracking + persistent Jurassic formatting (ALLOW_GAME prevents reverting on open chat!)
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            if (overlay) {
                JurassicPayConfig ocfg = JurassicPayConfig.get();
                boolean recentBalCmd = (System.currentTimeMillis() - lastBalCmdMs) <= 5000L;
                BigDecimal abBal = PaymentParser.parseBalance(message.getString(), recentBalCmd);
                if (abBal != null) {
                    ProfitTracker.get().setBalance(abBal);
                    if (recentBalCmd && ocfg.toastNotices) {
                        lastBalCmdMs = 0L;
                    }
                }
                if (ocfg.trackSells) {
                    boolean recentSellCmd = (System.currentTimeMillis() - lastSellCmdMs) <= 5000L;
                    PaymentParser.MarketEvent abSell = recentSellCmd
                            ? PaymentParser.parseActionBarSell(message.getString())
                            : PaymentParser.parseMarket(message.getString());
                    if (abSell != null && abSell.isSell()) {
                        long nowMs = System.currentTimeMillis();
                        boolean dup = (nowMs - lastSellEventMs) <= 250L && abSell.amount().compareTo(lastSellEventAmt) == 0;
                        if (!dup) {
                            lastSellEventMs = nowMs;
                            lastSellEventAmt = abSell.amount();
                            ProfitTracker.get().addSell(abSell.amount());
                            BalanceHistory.get().addLog("Sell +" + Money.format(abSell.amount()), true);
                            if (ocfg.toastNotices) Notices.push("Sell +" + Money.format(abSell.amount()), Theme.JUNGLE_GREEN);
                        }
                    }
                }
                if (ocfg.trackBuys) {
                    boolean recentBuyCmd = (System.currentTimeMillis() - lastBuyCmdMs) <= 60000L;
                    PaymentParser.MarketEvent abBuy = recentBuyCmd
                            ? PaymentParser.parseActionBarBuy(message.getString())
                            : PaymentParser.parseMarket(message.getString());
                    if (abBuy != null && !abBuy.isSell()) {
                        long nowMs = System.currentTimeMillis();
                        boolean dup = (nowMs - lastBuyEventMs) <= 300L && abBuy.amount().compareTo(lastBuyEventAmt) == 0;
                        if (!dup) {
                            lastBuyEventMs = nowMs;
                            lastBuyEventAmt = abBuy.amount();
                            handleBuyEvent(abBuy.amount(), ocfg, ProfitTracker.get(), abBuy.item());
                        }
                    }
                }
                return true;
            }
            String raw = message.getString();
            JurassicPayConfig cfg = JurassicPayConfig.get();
            ProfitTracker pt = ProfitTracker.get();

            // Auto-capture server balance from /bal, Balance:, Money:, You have $..., or bare $... after /bal
            boolean recentBalCmd = (System.currentTimeMillis() - lastBalCmdMs) <= 5000L;
            BigDecimal parsedBal = PaymentParser.parseBalance(raw, recentBalCmd);
            if (parsedBal != null) {
                pt.setBalance(parsedBal);
                if (recentBalCmd && cfg.toastNotices) {
                    lastBalCmdMs = 0L;
                }
            }

            PaymentParser.Payment pay = PaymentParser.parsePayment(raw);
            if (pay != null) {
                if (pay.incoming()) {
                    pt.addReceived(pay.amount());
                    BalanceHistory.get().recordPlayerDelta(pay.player(), pay.amount());
                    String[] arrowMatch = cfg.matchOrderArrow(pay.amount());
                    if (arrowMatch != null) {
                        String arrowType = arrowMatch[0];
                        String arrowStatus = arrowMatch[1];
                        pt.queueArrowOrder(pay.player(), arrowType, pay.amount(), arrowStatus);
                        BalanceHistory.get().addLog(pay.player() + " " + arrowType.toLowerCase() + " " + arrowStatus + " (" + Money.format(pay.amount()) + ")", true);
                        if (cfg.toastNotices) Notices.push(pay.player() + " " + arrowType.toLowerCase() + " " + arrowStatus, Theme.AMBER_GOLD);
                    } else {
                        BalanceHistory.get().addLog(pay.player() + " paid you " + Money.format(pay.amount()), true);
                    }
                    JurassicHud.triggerDinoHype(pay.amount().compareTo(cfg.getBigPopupThresholdValue()) >= 0);
                } else {
                    pt.addSent(pay.amount());
                    pt.lastPayer = pay.player();
                    pt.save();
                    BalanceHistory.get().recordPlayerDelta(pay.player(), pay.amount().negate());
                    BalanceHistory.get().addLog("You paid " + pay.player() + " " + Money.format(pay.amount()), false);
                    if (pay.amount().compareTo(new BigDecimal("500000000")) >= 0) {
                        JurassicHud.triggerBalanceLossCutscene(pay.player(), pay.amount());
                    }
                }
                boolean isUnreal = pay.amount().compareTo(cfg.getBigPopupThresholdValue()) >= 0;
                boolean isApex = !isUnreal && pay.amount().compareTo(cfg.getMinApexPopupThresholdValue()) >= 0;
                if (pay.incoming() && cfg.payAnimationEnabled && (isUnreal || isApex)) {
                    PaymentPopup.trigger(true, pay.player(), pay.amount());
                    playAlertSound(isUnreal);
                }
                if (cfg.chatColors) {
                    Minecraft mc = Minecraft.getInstance();
                    var formatted = ChatFormat.formatPayment(pay);
                    mc.execute(() -> {
                        if (mc.gui != null && mc.gui.getChat() != null) {
                            mc.gui.getChat().addMessage(formatted);
                        }
                    });
                    return false; // Replace original message permanently in chat history
                }
                return true;
            }

            PaymentParser.IncomingOrder incOrd = PaymentParser.parseIncomingOrder(raw);
            if (incOrd != null && cfg.orderArrowsEnabled) {
                BigDecimal ordAmt = incOrd.amount();
                pt.queueArrowOrder(incOrd.player(), incOrd.type(), ordAmt, "ORDERED");
                String label = incOrd.player() + " " + incOrd.type().toLowerCase(java.util.Locale.ROOT) + " ORDERED"
                        + (ordAmt.signum() > 0 ? " (" + Money.format(ordAmt) + ")" : "");
                BalanceHistory.get().addLog(label, true);
                if (cfg.toastNotices) Notices.push(label, Theme.AMBER_GOLD);
                return true;
            }

            PaymentParser.MarketEvent mkt = PaymentParser.parseMarket(raw);
            if (mkt != null) {
                if (mkt.isSell() && cfg.trackSells) {
                    long nowMs = System.currentTimeMillis();
                    boolean dup = (nowMs - lastSellEventMs) <= 250L && mkt.amount().compareTo(lastSellEventAmt) == 0;
                    if (!dup) {
                        lastSellEventMs = nowMs;
                        lastSellEventAmt = mkt.amount();
                        pt.addSell(mkt.amount());
                        BalanceHistory.get().addLog("Sell +" + Money.format(mkt.amount()), true);
                        if (cfg.toastNotices) Notices.push("Sell +" + Money.format(mkt.amount()), Theme.JUNGLE_GREEN);
                    }
                } else if (!mkt.isSell() && cfg.trackBuys) {
                    long nowMs = System.currentTimeMillis();
                    boolean dup = (nowMs - lastBuyEventMs) <= 300L && mkt.amount().compareTo(lastBuyEventAmt) == 0;
                    if (!dup) {
                        lastBuyEventMs = nowMs;
                        lastBuyEventAmt = mkt.amount();
                        handleBuyEvent(mkt.amount(), cfg, pt, mkt.item());
                    }
                }
            }
            return true;
        });

        // High-voltage /pay confirmation gate
        ClientSendMessageEvents.ALLOW_COMMAND.register(command -> {
            if (PaymentParser.isBalCommand(command)) {
                lastBalCmdMs = System.currentTimeMillis();
            }
            if (PaymentParser.isSellCommand(command)) {
                lastSellCmdMs = System.currentTimeMillis();
            }
            if (PaymentParser.isBuyCommand(command)) {
                lastBuyCmdMs = System.currentTimeMillis();
            }
            PaymentParser.PayCmd earlyPc = PaymentParser.parsePayCommand(command);
            if (earlyPc != null && earlyPc.player() != null && !earlyPc.player().isBlank()) {
                ProfitTracker pt = ProfitTracker.get();
                pt.lastPayer = earlyPc.player();
                pt.save();
            }
            if (allowNextPay) {
                allowNextPay = false;
                return true;
            }
            JurassicPayConfig cfg = JurassicPayConfig.get();
            if (!cfg.confirmPayEnabled) return true;
            PaymentParser.PayCmd pc = PaymentParser.parsePayCommand(command);
            if (pc != null && pc.amount().compareTo(cfg.getConfirmPayThresholdValue()) >= 0) {
                Minecraft mc = Minecraft.getInstance();
                mc.execute(() -> mc.setScreen(new ConfirmPayScreen(mc.screen, pc.player(), pc.amount(), command)));
                return false;
            }
            return true;
        });

        // Keybind handling
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (++scoreboardSyncTicks >= 10) {
                scoreboardSyncTicks = 0;
                syncBalanceFromScoreboard(mc);
            }
            while (openSettingsKey.consumeClick()) {
                mc.setScreen(new SettingsScreen(mc.screen));
            }
            while (editHudKey.consumeClick()) {
                mc.setScreen(new HudEditorScreen(mc.screen));
            }
            while (toggleProfitKey.consumeClick()) {
                ProfitTracker.get().toggleTracking();
                Notices.push(ProfitTracker.get().tracking ? "Park profit tracking RESUMED" : "Park profit tracking PAUSED", Theme.active().accent);
            }
            while (resetProfitKey.consumeClick()) {
                ProfitTracker.get().resetDay();
                BalanceHistory.get().points.clear();
                BalanceHistory.get().save();
                Notices.push("Park profit reset to $0", Theme.active().accent);
            }
            while (winStreakKey.consumeClick()) {
                ProfitTracker.get().winStreak();
                if (JurassicPayConfig.get().streakAlerts) {
                    Notices.push("Hunt streak: " + ProfitTracker.get().streak, Theme.JUNGLE_GREEN);
                }
            }
            while (loseStreakKey.consumeClick()) {
                int prev = ProfitTracker.get().streak;
                String payer = ProfitTracker.get().lastPayer;
                ProfitTracker.get().resetStreak();
                if (prev >= 5) {
                    JurassicHud.triggerStreakLossCutscene(payer);
                }
                Notices.push("Hunt streak reset", Theme.INGEN_RED);
            }
        });

        // HUD elements (MC 1.21.11 Identifier API)
        HudElementRegistry.attachElementAfter(
                VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath(MOD_ID, "hud"),
                JurassicHud::renderAll
        );
        HudElementRegistry.attachElementAfter(
                Identifier.fromNamespaceAndPath(MOD_ID, "hud"),
                Identifier.fromNamespaceAndPath(MOD_ID, "popup"),
                PaymentPopup::render
        );

        // Theme-matched custom crosshair (toggled by cfg.customCrosshair; falls back to vanilla when OFF)
        HudElementRegistry.replaceElement(
                VanillaHudElements.CROSSHAIR,
                original -> (graphics, tracker) -> {
                    if (JurassicPayConfig.get().customCrosshair) {
                        JurassicHud.renderCustomCrosshair(graphics, tracker);
                    } else {
                        original.render(graphics, tracker);
                    }
                }
        );

        // Pulse crosshair when interacting with levers, buttons, doors, chests, etc.
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (world.isClientSide() && hand == InteractionHand.MAIN_HAND) {
                JurassicHud.triggerCrosshairInteract();
            }
            return InteractionResult.PASS;
        });
    }

    public static void playAlertSound(boolean incoming) {
        JurassicPayConfig cfg = JurassicPayConfig.get();
        if (!cfg.soundEffects || "Muted".equalsIgnoreCase(cfg.alertSoundStyle)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.playSound(
                    incoming ? SoundEvents.EXPERIENCE_ORB_PICKUP : SoundEvents.NOTE_BLOCK_BASS.value(),
                    1.0f,
                    incoming ? 1.2f : 0.7f
            );
        }
    }

    public static void resetDefaultKeys(Minecraft mc) {
        if (openSettingsKey != null) openSettingsKey.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_J));
        if (editHudKey != null)      editHudKey.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_H));
        if (toggleProfitKey != null) toggleProfitKey.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_P));
        if (resetProfitKey != null)  resetProfitKey.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_R));
        if (winStreakKey != null)    winStreakKey.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_UP));
        if (loseStreakKey != null)   loseStreakKey.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_DOWN));
        KeyMapping.resetMapping();
        if (mc != null && mc.options != null) mc.options.save();
    }

    /** Automatically reads live balance from the server scoreboard sidebar (no /bal needed). */
    private static void handleBuyEvent(BigDecimal amount, JurassicPayConfig cfg, ProfitTracker pt, String item) {
        pt.addBuy(amount);
        boolean isOrder = item != null && item.toLowerCase(java.util.Locale.ROOT).contains("order");
        String prefix = isOrder ? "Order" : "Buy";
        ProfitTracker.PendingArrowOrder pending = cfg.orderArrowsEnabled ? pt.consumeNextArrowOrder() : null;
        if (pending != null) {
            boolean isOrdered = "ORDERED".equalsIgnoreCase(pending.displayStatus());
            BigDecimal playerDown = isOrdered ? amount.multiply(BigDecimal.valueOf(2)) : amount;
            BalanceHistory.get().recordPlayerDelta(pending.player(), playerDown.negate());
            String tag = isOrdered ? " (2x -" + Money.format(playerDown) + ")" : " -" + Money.format(playerDown);
            BalanceHistory.get().addLog(pending.type() + " for " + pending.player() + tag, false);
            if (cfg.toastNotices) {
                Notices.push(pending.type() + " -> " + pending.player() + tag, Theme.INGEN_RED);
            }
        } else {
            BalanceHistory.get().addLog(prefix + " -" + Money.format(amount), false);
            if (cfg.toastNotices) Notices.push(prefix + " -" + Money.format(amount), Theme.INGEN_RED);
        }
    }

    private static void syncBalanceFromScoreboard(Minecraft mc) {
        if (mc == null || mc.level == null || mc.player == null) return;
        try {
            Scoreboard sb = mc.level.getScoreboard();
            Objective obj = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
            if (obj == null) return;
            java.util.List<PlayerScoreEntry> entries = new java.util.ArrayList<>(sb.listPlayerScores(obj));
            entries.sort((a, b) -> Integer.compare(b.value(), a.value()));
            String prevClean = "";
            for (PlayerScoreEntry entry : entries) {
                if (entry.isHidden()) continue;
                String line = entry.display() != null ? entry.display().getString() : "";
                if (line == null || line.isBlank()) {
                    String owner = entry.owner();
                    PlayerTeam team = sb.getPlayersTeam(owner);
                    line = PlayerTeam.formatNameForTeam(team, Component.literal(owner)).getString();
                }
                String clean = PaymentParser.normalizeText(line).trim();
                if (clean.isEmpty()) continue;
                BigDecimal parsed = PaymentParser.parseScoreboardBalance(clean);
                if (parsed == null && !prevClean.isEmpty()) {
                    parsed = PaymentParser.parseScoreboardBalance(prevClean + " " + clean);
                }
                prevClean = clean;
                if (parsed != null) {
                    ProfitTracker pt = ProfitTracker.get();
                    if (!pt.hasBalance() || pt.getBalance().compareTo(parsed) != 0) {
                        pt.setBalance(parsed);
                    }
                    return;
                }
            }
        } catch (Exception ignored) {
        }
    }
}
