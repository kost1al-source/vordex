package com.politmod.client.gui;

import com.politmod.network.AdminSyncData;
import com.politmod.network.ModNetwork;
import com.politmod.network.packet.C2SAdminActionPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Админ-панель сервера (/admin) для управления циклами, множителями и лимитами.
 */
public class AdminScreen extends Screen {
    private static final int COL_PANEL_TOP = 0xFF202636;
    private static final int COL_PANEL_BOT = 0xFF171C28;
    private static final int COL_PANEL_BORDER = 0xFF394258;
    private static final int COL_CARD_BG = 0xFF171C28;
    private static final int COL_CARD_INNER = 0xFF121621;
    private static final int COL_BORDER = 0xFF2D364A;
    private static final int COL_GOLD = 0xFFE5B84B;
    private static final int COL_TEXT = 0xFFF1F5F9;
    private static final int COL_MUTED = 0xFF9AA6BA;
    private static final int COL_SUCCESS = 0xFF22C55E;
    private static final int COL_ERROR = 0xFFEF4444;

    private static final int HEADER_H = 34;
    private static final int TOAST_GAP = 7;
    private static final int TOAST_H = 22;

    private AdminSyncData data;
    @Nullable private Component feedbackMessage;
    private boolean feedbackSuccess = true;
    private long feedbackExpiresAt = 0L;

    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;

    public AdminScreen(AdminSyncData data, @Nullable Component feedback, boolean success) {
        super(Component.translatable("politmod.admin.title"));
        this.data = data;
        if (feedback != null) {
            this.feedbackMessage = feedback;
            this.feedbackSuccess = success;
            this.feedbackExpiresAt = System.currentTimeMillis() + 6000L;
        }
    }

    public void applySync(AdminSyncData newData, @Nullable Component feedback, boolean success) {
        this.data = newData;
        if (feedback != null) {
            this.feedbackMessage = feedback;
            this.feedbackSuccess = success;
            this.feedbackExpiresAt = System.currentTimeMillis() + 6000L;
        }
        this.rebuildWidgets();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        super.init();
        this.panelW = Math.min(468, this.width - 16);
        this.panelH = Math.min(282, this.height - 18 - TOAST_GAP - TOAST_H);
        int totalH = this.panelH + TOAST_GAP + TOAST_H;
        this.panelX = (this.width - this.panelW) / 2;
        this.panelY = Math.max(6, (this.height - totalH) / 2);

        // Кнопка закрытия
        addRenderableWidget(new AdminButton(
                panelX + panelW - 26, panelY + 8, 18, 18,
                Component.literal("✕"), ButtonStyle.SLATE,
                b -> onClose()
        ));

        int pad = 10;
        int bodyY = panelY + HEADER_H + 8;
        int colGap = 8;
        int colW = (panelW - pad * 2 - colGap) / 2;
        int leftX = panelX + pad;
        int rightX = leftX + colW + colGap;

        // === Левая колонка: Циклы и заводы ===
        int lx = leftX + 8;
        int lw = colW - 16;

        // 1. Дневной цикл (шахты/плавильни)
        int y1 = bodyY + 33;
        addRenderableWidget(new AdminButton(lx, y1, 56, 15,
                Component.translatable("politmod.admin.btn.run_now"), ButtonStyle.GREEN,
                b -> send("trigger_day", 0, 0)));
        addRenderableWidget(new AdminButton(lx + 59, y1, 32, 15,
                Component.literal("÷2"), ButtonStyle.GOLD,
                b -> send("set_day_cycle", Math.max(15, data.dayCycleSeconds() / 2), 0)));
        addRenderableWidget(new AdminButton(lx + 94, y1, 32, 15,
                Component.literal("×2"), ButtonStyle.SLATE,
                b -> send("set_day_cycle", Math.min(86400, data.dayCycleSeconds() * 2), 0)));
        addRenderableWidget(new AdminButton(lx + 129, y1, lw - 129, 15,
                Component.literal("1200s"), ButtonStyle.SLATE,
                b -> send("set_day_cycle", 1200, 0)));

        // 2. Экономический цикл
        int y2 = bodyY + 76;
        addRenderableWidget(new AdminButton(lx, y2, 56, 15,
                Component.translatable("politmod.admin.btn.run_now"), ButtonStyle.GREEN,
                b -> send("trigger_eco", 0, 0)));
        addRenderableWidget(new AdminButton(lx + 59, y2, 32, 15,
                Component.literal("÷2"), ButtonStyle.GOLD,
                b -> send("set_eco_interval", Math.max(10, data.economyIntervalSeconds() / 2), 0)));
        addRenderableWidget(new AdminButton(lx + 94, y2, 32, 15,
                Component.literal("×2"), ButtonStyle.SLATE,
                b -> send("set_eco_interval", Math.min(3600, data.economyIntervalSeconds() * 2), 0)));
        addRenderableWidget(new AdminButton(lx + 129, y2, lw - 129, 15,
                Component.literal("60s"), ButtonStyle.SLATE,
                b -> send("set_eco_interval", 60, 0)));

        // 3. Время заводов
        int y3 = bodyY + 119;
        addRenderableWidget(new AdminButton(lx, y3, 38, 15,
                Component.literal("0.0"), ButtonStyle.GOLD,
                b -> send("set_factory_time", 0, 0.0D)));
        addRenderableWidget(new AdminButton(lx + 41, y3, 30, 15,
                Component.literal("÷2"), ButtonStyle.SLATE,
                b -> send("set_factory_time", 0, data.factoryTimeMultiplier() > 0 ? data.factoryTimeMultiplier() / 2.0D : 0.25D)));
        addRenderableWidget(new AdminButton(lx + 74, y3, 30, 15,
                Component.literal("1.0"), ButtonStyle.SLATE,
                b -> send("set_factory_time", 0, 1.0D)));
        addRenderableWidget(new AdminButton(lx + 107, y3, lw - 107, 15,
                Component.translatable("politmod.admin.btn.finish_all"), ButtonStyle.GREEN,
                b -> send("finish_factories", 0, 0)));

        // 4. Цена заводов
        int y4 = bodyY + 162;
        addRenderableWidget(new AdminButton(lx, y4, 38, 15,
                Component.literal("0.0"), ButtonStyle.GOLD,
                b -> send("set_factory_price", 0, 0.0D)));
        addRenderableWidget(new AdminButton(lx + 41, y4, 36, 15,
                Component.literal("-0.25"), ButtonStyle.SLATE,
                b -> send("set_factory_price", 0, Math.max(0.0D, data.factoryPriceMultiplier() - 0.25D))));
        addRenderableWidget(new AdminButton(lx + 80, y4, 36, 15,
                Component.literal("+0.25"), ButtonStyle.SLATE,
                b -> send("set_factory_price", 0, Math.min(50.0D, data.factoryPriceMultiplier() + 0.25D))));
        addRenderableWidget(new AdminButton(lx + 119, y4, lw - 119, 15,
                Component.literal("1.0"), ButtonStyle.SLATE,
                b -> send("set_factory_price", 0, 1.0D)));

        // === Правая колонка: Лимиты, цены и валюта ===
        int rx = rightX + 8;
        int rw = colW - 16;

        // 1. Базовый лимит чанков
        addRenderableWidget(new AdminButton(rx, y1, 46, 15,
                Component.literal("-25"), ButtonStyle.SLATE,
                b -> send("set_base_claims", Math.max(1, data.baseClaimLimit() - 25), 0)));
        addRenderableWidget(new AdminButton(rx + 49, y1, 46, 15,
                Component.literal("+25"), ButtonStyle.SLATE,
                b -> send("set_base_claims", Math.min(5000, data.baseClaimLimit() + 25), 0)));
        addRenderableWidget(new AdminButton(rx + 98, y1, rw - 98, 15,
                Component.literal("100"), ButtonStyle.GOLD,
                b -> send("set_base_claims", 100, 0)));

        // 2. Чанков за участника
        addRenderableWidget(new AdminButton(rx, y2, 46, 15,
                Component.literal("-50"), ButtonStyle.SLATE,
                b -> send("set_member_claims", Math.max(0, data.claimsPerMember() - 50), 0)));
        addRenderableWidget(new AdminButton(rx + 49, y2, 46, 15,
                Component.literal("+50"), ButtonStyle.SLATE,
                b -> send("set_member_claims", Math.min(5000, data.claimsPerMember() + 50), 0)));
        addRenderableWidget(new AdminButton(rx + 98, y2, rw - 98, 15,
                Component.literal("250"), ButtonStyle.GOLD,
                b -> send("set_member_claims", 250, 0)));

        // 3. Цены нации / чанка
        addRenderableWidget(new AdminButton(rx, y3, 45, 15,
                Component.literal("Нац-25"), ButtonStyle.SLATE,
                b -> send("set_create_cost", (int) Math.max(0, data.nationCreateCost() - 25), 0)));
        addRenderableWidget(new AdminButton(rx + 48, y3, 45, 15,
                Component.literal("Нац+25"), ButtonStyle.SLATE,
                b -> send("set_create_cost", (int) Math.min(1_000_000_000L, data.nationCreateCost() + 25), 0)));
        addRenderableWidget(new AdminButton(rx + 96, y3, 45, 15,
                Component.literal("Чнк-5"), ButtonStyle.SLATE,
                b -> send("set_claim_cost", (int) Math.max(0, data.chunkClaimCost() - 5), 0)));
        addRenderableWidget(new AdminButton(rx + 144, y3, rw - 144, 15,
                Component.literal("Чнк+5"), ButtonStyle.SLATE,
                b -> send("set_claim_cost", (int) Math.min(1_000_000_000L, data.chunkClaimCost() + 5), 0)));

        // 4. Несмежные чанки и выдача монет
        addRenderableWidget(new AdminButton(rx, y4, 62, 15,
                Component.translatable(data.allowNonAdjacentClaims() ? "politmod.admin.btn.adj_on" : "politmod.admin.btn.adj_off"),
                data.allowNonAdjacentClaims() ? ButtonStyle.GREEN : ButtonStyle.RED,
                b -> send("toggle_non_adjacent", 0, 0)));
        addRenderableWidget(new AdminButton(rx + 65, y4, 66, 15,
                Component.translatable("politmod.admin.btn.give_coins"), ButtonStyle.GOLD,
                b -> send("give_coins", 1000, 0)));
        addRenderableWidget(new AdminButton(rx + 134, y4, rw - 134, 15,
                Component.translatable("politmod.admin.btn.give_treasury"),
                data.hasNation() ? ButtonStyle.GOLD : ButtonStyle.SLATE,
                b -> send("give_treasury", 1000, 0)));

        // Полоса управления войнами внизу панели
        int wy = panelY + panelH - 27;
        addRenderableWidget(new AdminButton(panelX + panelW - 196, wy, 56, 16,
                Component.translatable("politmod.admin.btn.war_start"), ButtonStyle.GREEN,
                b -> send("war_start_latest", 0, 0)));
        addRenderableWidget(new AdminButton(panelX + panelW - 137, wy, 36, 16,
                Component.literal("-1ч"), ButtonStyle.SLATE,
                b -> send("war_shift_latest", -1, 0)));
        addRenderableWidget(new AdminButton(panelX + panelW - 98, wy, 36, 16,
                Component.literal("+1ч"), ButtonStyle.SLATE,
                b -> send("war_shift_latest", 1, 0)));
        addRenderableWidget(new AdminButton(panelX + panelW - 59, wy, 48, 16,
                Component.translatable("politmod.admin.btn.war_stop"), ButtonStyle.RED,
                b -> send("war_finish_latest", 0, 0)));
    }

    private void send(String action, int intArg, double doubleArg) {
        ModNetwork.CHANNEL.sendToServer(new C2SAdminActionPacket(action, intArg, doubleArg));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);

        GuiPrimitives.fillRoundedRect(g, panelX - 2, panelY - 1, panelW + 4, panelH + 4, 5, 0x8806080D);
        GuiPrimitives.fillRoundedGradient(g, panelX, panelY, panelW, panelH, 4, COL_PANEL_TOP, COL_PANEL_BOT);
        GuiPrimitives.drawRoundedOutline(g, panelX, panelY, panelW, panelH, 4, COL_PANEL_BORDER);
        g.fill(panelX + 1, panelY + HEADER_H, panelX + panelW - 1, panelY + HEADER_H + 1, COL_BORDER);

        // Заголовок
        g.drawString(this.font, Component.translatable("politmod.admin.title"), panelX + 12, panelY + 8, COL_GOLD, true);
        Component stats = Component.translatable("politmod.admin.stats", data.nationCount(), data.totalClaims(), data.myCoins());
        g.drawString(this.font, stats, panelX + 12, panelY + 20, COL_MUTED, false);

        int pad = 10;
        int bodyY = panelY + HEADER_H + 8;
        int bodyH = panelH - HEADER_H - 42;
        int colGap = 8;
        int colW = (panelW - pad * 2 - colGap) / 2;
        int leftX = panelX + pad;
        int rightX = leftX + colW + colGap;

        // Левая карточка
        GuiPrimitives.fillRoundedRect(g, leftX, bodyY, colW, bodyH, 3, COL_CARD_BG);
        GuiPrimitives.drawRoundedOutline(g, leftX, bodyY, colW, bodyH, 3, COL_BORDER);
        g.drawString(this.font, Component.translatable("politmod.admin.sec.cycles"), leftX + 8, bodyY + 6, COL_GOLD, false);
        GuiPrimitives.drawGoldDivider(g, leftX + 8, bodyY + 16, colW - 16);

        int lx = leftX + 8;
        g.drawString(this.font, Component.translatable("politmod.admin.day_cycle", data.dayCycleSeconds(), data.dayCycleRemainingSeconds()), lx, bodyY + 22, COL_TEXT, false);
        g.drawString(this.font, Component.translatable("politmod.admin.eco_cycle", data.economyIntervalSeconds()), lx, bodyY + 65, COL_TEXT, false);
        g.drawString(this.font, Component.translatable("politmod.admin.factory_time", String.format(Locale.ROOT, "%.2f", data.factoryTimeMultiplier())), lx, bodyY + 108, COL_TEXT, false);
        g.drawString(this.font, Component.translatable("politmod.admin.factory_price", String.format(Locale.ROOT, "%.2f", data.factoryPriceMultiplier())), lx, bodyY + 151, COL_TEXT, false);

        // Правая карточка
        GuiPrimitives.fillRoundedRect(g, rightX, bodyY, colW, bodyH, 3, COL_CARD_BG);
        GuiPrimitives.drawRoundedOutline(g, rightX, bodyY, colW, bodyH, 3, COL_BORDER);
        g.drawString(this.font, Component.translatable("politmod.admin.sec.limits"), rightX + 8, bodyY + 6, COL_GOLD, false);
        GuiPrimitives.drawGoldDivider(g, rightX + 8, bodyY + 16, colW - 16);

        int rx = rightX + 8;
        g.drawString(this.font, Component.translatable("politmod.admin.base_claims", data.baseClaimLimit()), rx, bodyY + 22, COL_TEXT, false);
        g.drawString(this.font, Component.translatable("politmod.admin.member_claims", data.claimsPerMember()), rx, bodyY + 65, COL_TEXT, false);
        g.drawString(this.font, Component.translatable("politmod.admin.costs", data.nationCreateCost(), data.chunkClaimCost()), rx, bodyY + 108, COL_TEXT, false);
        Component treStr = data.hasNation()
                ? Component.translatable("politmod.admin.treasury_val", data.myTreasury())
                : Component.translatable("politmod.admin.no_nation");
        g.drawString(this.font, treStr, rx, bodyY + 151, COL_MUTED, false);

        int wy = panelY + panelH - 27;
        GuiPrimitives.fillRoundedRect(g, leftX, wy - 2, panelW - pad * 2, 20, 3, COL_CARD_BG);
        GuiPrimitives.drawRoundedOutline(g, leftX, wy - 2, panelW - pad * 2, 20, 3, COL_BORDER);
        String warTxt = (data.activeWarSummary() == null || data.activeWarSummary().isBlank())
                ? Component.translatable("politmod.admin.war_none").getString()
                : Component.translatable("politmod.admin.war_label", data.activeWarSummary()).getString();
        g.drawString(this.font, warTxt, leftX + 8, wy + 4, COL_GOLD, false);

        renderToast(g);
        super.render(g, mouseX, mouseY, partialTick);
    }

    private void renderToast(GuiGraphics g) {
        if (feedbackMessage == null || System.currentTimeMillis() > feedbackExpiresAt) {
            return;
        }
        int barX = panelX;
        int barY = panelY + panelH + TOAST_GAP;
        int barW = panelW;
        int bg = feedbackSuccess ? 0xFF142A20 : 0xFF2D161A;
        int border = feedbackSuccess ? COL_SUCCESS : COL_ERROR;
        GuiPrimitives.fillRoundedRect(g, barX, barY, barW, TOAST_H, 3, bg);
        GuiPrimitives.drawRoundedOutline(g, barX, barY, barW, TOAST_H, 3, border);
        String prefix = feedbackSuccess ? "✔ " : "✕ ";
        g.drawString(this.font, prefix + feedbackMessage.getString(), barX + 10, barY + 7, COL_TEXT, false);
    }

    private enum ButtonStyle {
        GOLD, GREEN, RED, SLATE
    }

    private final class AdminButton extends AbstractButton {
        private final ButtonStyle style;
        private final java.util.function.Consumer<AdminButton> onPress;

        AdminButton(int x, int y, int w, int h, Component msg, ButtonStyle style, java.util.function.Consumer<AdminButton> onPress) {
            super(x, y, w, h, msg);
            this.style = style;
            this.onPress = onPress;
        }

        @Override
        public void onPress() {
            onPress.accept(this);
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            boolean hovered = this.isHoveredOrFocused();
            int fill;
            int border;
            int textCol = COL_TEXT;
            switch (style) {
                case GOLD -> {
                    fill = hovered ? 0xFF7A5D20 : 0xFF5A4417;
                    border = 0xFFE5B84B;
                    textCol = 0xFFFFF4D2;
                }
                case GREEN -> {
                    fill = hovered ? 0xFF1F5D40 : 0xFF16442F;
                    border = 0xFF22C55E;
                }
                case RED -> {
                    fill = hovered ? 0xFF6B2229 : 0xFF4C181D;
                    border = 0xFFEF4444;
                }
                default -> {
                    fill = hovered ? 0xFF2B3449 : COL_CARD_INNER;
                    border = hovered ? COL_GOLD : COL_BORDER;
                }
            }
            GuiPrimitives.fillRoundedRect(g, getX(), getY(), getWidth(), getHeight(), 2, fill);
            GuiPrimitives.drawRoundedOutline(g, getX(), getY(), getWidth(), getHeight(), 2, border);
            int tw = font.width(getMessage());
            g.drawString(font, getMessage(), getX() + (getWidth() - tw) / 2, getY() + (getHeight() - 8) / 2, textCol, false);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
