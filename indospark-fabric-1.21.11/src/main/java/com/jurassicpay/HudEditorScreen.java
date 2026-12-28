package com.jurassicpay;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Drag-and-drop & per-card resize editor for Indo'sPark HUD cards (MC 1.21.11).
 * Drag any card body to move it; drag its bottom-right amber grip or use - / + buttons to resize.
 */
public class HudEditorScreen extends Screen {
    private final Screen parent;
    private int dragging = -1; // 0=profit, 1=streak, 2=tax, 3=giveaway, 4=balance
    private int resizing = -1; // 0=profit, 1=streak, 2=tax, 3=giveaway, 4=balance
    private int selected = 0;
    private int dragOffX, dragOffY;
    private double resizeStartX;
    private int resizeStartPct;

    public HudEditorScreen(Screen parent) {
        super(Component.literal("Indo'sPark HUD Editor"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int bx = width / 2;
        int by = height - 30;
        addRenderableWidget(Button.builder(Component.literal("-"), b -> adjustSelected(-10))
                .bounds(bx - 118, by, 24, 20).build());
        addRenderableWidget(Button.builder(Component.literal("100%"), b -> setSelected(100))
                .bounds(bx - 92, by, 44, 20).build());
        addRenderableWidget(Button.builder(Component.literal("+"), b -> adjustSelected(10))
                .bounds(bx - 46, by, 24, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> {
            JurassicPayConfig.get().save();
            minecraft.setScreen(parent);
        }).bounds(bx - 12, by, 80, 20).build());
    }

    private int getCardPct(JurassicPayConfig cfg, int idx) {
        return switch (idx) {
            case 0 -> cfg.profitHudScale;
            case 1 -> cfg.streakHudScale;
            case 2 -> cfg.taxHudScale;
            case 3 -> cfg.giveawayHudScale;
            default -> cfg.balanceHudScale;
        };
    }

    private void setCardPct(JurassicPayConfig cfg, int idx, int pct) {
        int clamped = Math.max(50, Math.min(200, pct));
        switch (idx) {
            case 0 -> cfg.profitHudScale = clamped;
            case 1 -> cfg.streakHudScale = clamped;
            case 2 -> cfg.taxHudScale = clamped;
            case 3 -> cfg.giveawayHudScale = clamped;
            default -> cfg.balanceHudScale = clamped;
        }
    }

    private void adjustSelected(int delta) {
        JurassicPayConfig cfg = JurassicPayConfig.get();
        setCardPct(cfg, selected, getCardPct(cfg, selected) + delta);
        cfg.save();
    }

    private void setSelected(int pct) {
        JurassicPayConfig cfg = JurassicPayConfig.get();
        setCardPct(cfg, selected, pct);
        cfg.save();
    }

    private int[] cardBounds(JurassicPayConfig cfg, int idx) {
        return switch (idx) {
            case 0 -> {
                float s = cfg.getProfitHudScale();
                int w = Math.round((cfg.compactProfitHud ? JurassicHud.COMPACT_W : JurassicHud.PROFIT_W) * s);
                int h = Math.round((cfg.compactProfitHud ? JurassicHud.COMPACT_H : JurassicHud.PROFIT_H) * s);
                yield new int[]{cfg.profitHudX, cfg.profitHudY, w, h};
            }
            case 1 -> {
                float s = cfg.getStreakHudScale();
                yield new int[]{cfg.streakHudX, cfg.streakHudY, Math.round(JurassicHud.STREAK_W * s), Math.round(JurassicHud.STREAK_H * s)};
            }
            case 2 -> {
                float s = cfg.getTaxHudScale();
                yield new int[]{cfg.taxHudX, cfg.taxHudY, Math.round(JurassicHud.TAX_W * s), Math.round(JurassicHud.TAX_H * s)};
            }
            case 3 -> {
                float s = cfg.getGiveawayHudScale();
                yield new int[]{cfg.giveawayHudX, cfg.giveawayHudY, Math.round(JurassicHud.GIVEAWAY_W * s), Math.round(JurassicHud.GIVEAWAY_H * s)};
            }
            default -> {
                float s = cfg.getBalanceHudScale();
                yield new int[]{cfg.balanceHudX, cfg.balanceHudY, Math.round(JurassicHud.BALANCE_W * s), Math.round(JurassicHud.BALANCE_H * s)};
            }
        };
    }

    private String cardName(int idx) {
        return switch (idx) {
            case 0 -> "Profit";
            case 1 -> "Streak";
            case 2 -> "Tax";
            case 3 -> "Giveaway";
            default -> "Balance";
        };
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        double mx = event.x();
        double my = event.y();
        JurassicPayConfig cfg = JurassicPayConfig.get();

        // Check corner resize handles first (bottom-right 12x12 zone)
        for (int i = 0; i < 5; i++) {
            int[] b = cardBounds(cfg, i);
            int hx = b[0] + b[2] - 10;
            int hy = b[1] + b[3] - 10;
            if (mx >= hx && mx <= b[0] + b[2] + 4 && my >= hy && my <= b[1] + b[3] + 4) {
                selected = i;
                resizing = i;
                resizeStartX = mx;
                resizeStartPct = getCardPct(cfg, i);
                return true;
            }
        }
        // Check card body drag
        for (int i = 0; i < 5; i++) {
            int[] b = cardBounds(cfg, i);
            if (hit(mx, my, b[0], b[1], b[2], b[3])) {
                selected = i;
                dragging = i;
                dragOffX = (int) mx - b[0];
                dragOffY = (int) my - b[1];
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        JurassicPayConfig cfg = JurassicPayConfig.get();
        if (resizing != -1) {
            int deltaPct = (int) Math.round((event.x() - resizeStartX) * 0.75);
            setCardPct(cfg, resizing, resizeStartPct + deltaPct);
            return true;
        }
        if (dragging == -1) return super.mouseDragged(event, dx, dy);
        int nx = Math.max(0, Math.min(width - 40, (int) event.x() - dragOffX));
        int ny = Math.max(0, Math.min(height - 20, (int) event.y() - dragOffY));
        switch (dragging) {
            case 0 -> { cfg.profitHudX = nx; cfg.profitHudY = ny; }
            case 1 -> { cfg.streakHudX = nx; cfg.streakHudY = ny; }
            case 2 -> { cfg.taxHudX = nx; cfg.taxHudY = ny; }
            case 3 -> { cfg.giveawayHudX = nx; cfg.giveawayHudY = ny; }
            case 4 -> { cfg.balanceHudX = nx; cfg.balanceHudY = ny; }
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = -1;
        resizing = -1;
        return super.mouseReleased(event);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0x66000000);
        Theme.SquadTheme th = Theme.active();
        JurassicPayConfig cfg = JurassicPayConfig.get();
        ProfitTracker pt = ProfitTracker.get();

        String topHint = "Drag card to move  •  Drag amber corner or use - / + to resize  •  Selected: "
                + cardName(selected) + " (" + getCardPct(cfg, selected) + "%)";
        g.drawCenteredString(font, topHint, width / 2, 12, th.accent);

        if (cfg.compactProfitHud) {
            JurassicHud.drawCompactProfitBar(g, minecraft, cfg.profitHudX, cfg.profitHudY, pt, cfg.taxPercent, cfg.getProfitHudScale());
        } else {
            JurassicHud.drawProfitCard(g, minecraft, cfg.profitHudX, cfg.profitHudY, pt, cfg.getProfitHudScale());
        }
        JurassicHud.drawStreakCard(g, minecraft, cfg.streakHudX, cfg.streakHudY, pt, cfg.getStreakHudScale());
        JurassicHud.drawTaxCard(g, minecraft, cfg.taxHudX, cfg.taxHudY, pt, cfg.taxPercent, cfg.getTaxHudScale());
        JurassicHud.drawGiveawayCard(g, minecraft, cfg.giveawayHudX, cfg.giveawayHudY, cfg.getGiveawayHudScale());
        JurassicHud.drawBalanceCard(g, minecraft, cfg.balanceHudX, cfg.balanceHudY, pt, cfg.getBalanceHudScale());

        // Selection outlines + bottom-right resize handles
        for (int i = 0; i < 5; i++) {
            int[] b = cardBounds(cfg, i);
            boolean isSel = (i == selected);
            int brd = isSel ? Theme.AMBER_GOLD : Theme.withAlpha(th.accentSoft, 0.45f);
            g.fill(b[0] - 1, b[1] - 1, b[0] + b[2] + 1, b[1], brd);
            g.fill(b[0] - 1, b[1] + b[3], b[0] + b[2] + 1, b[1] + b[3] + 1, brd);
            g.fill(b[0] - 1, b[1], b[0], b[1] + b[3], brd);
            g.fill(b[0] + b[2], b[1], b[0] + b[2] + 1, b[1] + b[3], brd);

            // Bottom-right resize grip notch
            int gx = b[0] + b[2] - 6;
            int gy = b[1] + b[3] - 6;
            g.fill(gx, gy, gx + 7, gy + 7, isSel ? Theme.AMBER_GOLD : th.accent);
            g.fill(gx + 2, gy + 2, gx + 6, gy + 6, 0xFF0A1016);
            g.fill(gx + 4, gy + 4, gx + 6, gy + 6, isSel ? Theme.AMBER_GOLD : th.accentSoft);

            // Compact % tag on selected card
            if (isSel) {
                String tag = cardName(i) + " " + getCardPct(cfg, i) + "%";
                int tw = font.width(tag) + 6;
                int ty = Math.max(24, b[1] - 12);
                g.fill(b[0], ty, b[0] + tw, ty + 11, 0xDD0A1016);
                g.drawString(font, tag, b[0] + 3, ty + 2, Theme.AMBER_GOLD, false);
            }
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    private boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
