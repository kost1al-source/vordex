package com.politmod.client;

import com.politmod.PolitMod;
import com.politmod.client.gui.GuiPrimitives;
import com.politmod.network.PolitHudData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * Right-side scoreboard-style HUD sidebar showing player PolitCoins, nation, and region stats.
 */
public final class PolitHudOverlay {
    private static final int COL_BG_TOP = 0xCC1B2130;
    private static final int COL_BG_BOT = 0xCC121621;
    private static final int COL_BORDER = 0xCC354056;
    private static final int COL_GOLD = 0xFFE5B84B;
    private static final int COL_LABEL = 0xFF9AA6BA;
    private static final int COL_VALUE = 0xFFF1F5F9;
    private static final int COL_MUTED = 0xFF7B879B;

    private static PolitHudData hudData = PolitHudData.EMPTY;
    private static boolean hasData = false;
    private static boolean visible = true;

    private record StatRow(String label, String value, int valueColor) {
    }

    private PolitHudOverlay() {
    }

    public static void update(PolitHudData data) {
        hudData = data;
        hasData = true;
    }

    public static boolean isVisible() {
        return visible;
    }

    public static void toggleVisible() {
        visible = !visible;
    }

    public static void render(ForgeGui gui, GuiGraphics g, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (!visible || !hasData || mc.player == null || mc.level == null) {
            return;
        }
        if (mc.options.hideGui || mc.options.renderDebug) {
            return;
        }

        Font font = mc.font;
        String title = Component.translatable("politmod.hud.title").getString();
        String unit = Component.translatable("politmod.hud.coin_unit").getString();

        List<StatRow> rows = new ArrayList<>(6);
        rows.add(new StatRow(
                Component.translatable("politmod.hud.balance").getString(),
                hudData.playerCoins() + " " + unit,
                0xFFF2C452
        ));

        if (hudData.hasNation()) {
            rows.add(new StatRow(
                    Component.translatable("politmod.hud.nation").getString(),
                    "[" + hudData.nationTag() + "] " + hudData.nationName(),
                    0xFF000000 | (hudData.nationColor() & 0xFFFFFF)
            ));
            rows.add(new StatRow(
                    Component.translatable("politmod.hud.role").getString(),
                    Component.translatable(hudData.role().getTranslationKey()).getString(),
                    COL_VALUE
            ));
            rows.add(new StatRow(
                    Component.translatable("politmod.hud.treasury").getString(),
                    hudData.treasury() + " " + unit,
                    0xFF4ADE80
            ));
            rows.add(new StatRow(
                    Component.translatable("politmod.hud.claims").getString(),
                    hudData.claimCount() + " / " + hudData.maxClaims(),
                    COL_VALUE
            ));
        } else {
            rows.add(new StatRow(
                    Component.translatable("politmod.hud.nation").getString(),
                    Component.translatable("politmod.hud.no_nation").getString(),
                    COL_MUTED
            ));
        }

        if (hudData.inClaimedTerritory()) {
            rows.add(new StatRow(
                    Component.translatable("politmod.hud.region").getString(),
                    "[" + hudData.territoryTag() + "] " + hudData.territoryName(),
                    0xFF000000 | (hudData.territoryColor() & 0xFFFFFF)
            ));
        } else {
            rows.add(new StatRow(
                    Component.translatable("politmod.hud.region").getString(),
                    Component.translatable("politmod.hud.wilderness").getString(),
                    COL_MUTED
            ));
        }

        int maxContentW = font.width(title) + 12;
        for (StatRow row : rows) {
            int rowW = font.width(row.label()) + 12 + font.width(row.value());
            if (rowW > maxContentW) {
                maxContentW = rowW;
            }
        }

        int boxW = Math.min(screenWidth / 2, Math.max(126, maxContentW + 16));
        int headerH = 19;
        int rowH = 12;
        int boxH = headerH + 5 + rows.size() * rowH + 4;

        int boxX = screenWidth - boxW - 6;
        int boxY = Math.max(8, (screenHeight - boxH) / 2);

        GuiPrimitives.fillRoundedGradient(g, boxX, boxY, boxW, boxH, 3, COL_BG_TOP, COL_BG_BOT);
        GuiPrimitives.drawRoundedOutline(g, boxX, boxY, boxW, boxH, 3, COL_BORDER);

        // Left accent stripe using player's nation color (or gold if solo)
        int accent = hudData.hasNation() ? (0xFF000000 | (hudData.nationColor() & 0xFFFFFF)) : COL_GOLD;
        g.fill(boxX + 1, boxY + 4, boxX + 3, boxY + 14, accent);

        g.drawString(font, title, boxX + 8, boxY + 5, COL_GOLD, true);
        GuiPrimitives.drawGoldDivider(g, boxX + 6, boxY + 16, boxW - 12);

        int y = boxY + headerH + 2;
        for (StatRow row : rows) {
            g.drawString(font, row.label(), boxX + 7, y, COL_LABEL, true);
            int valW = font.width(row.value());
            g.drawString(font, row.value(), boxX + boxW - 7 - valW, y, row.valueColor(), true);
            y += rowH;
        }
    }

    @Mod.EventBusSubscriber(modid = PolitMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBusEvents {
        @SubscribeEvent
        public static void onRegisterGuiOverlays(RegisterGuiOverlaysEvent event) {
            event.registerAbove(VanillaGuiOverlay.SCOREBOARD.id(), "polit_stats_hud", PolitHudOverlay::render);
        }
    }

    @Mod.EventBusSubscriber(modid = PolitMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ForgeBusEvents {
        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            hudData = PolitHudData.EMPTY;
            hasData = false;
        }
    }
}
