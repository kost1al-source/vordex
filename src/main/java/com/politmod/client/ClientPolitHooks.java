package com.politmod.client;

import com.politmod.client.gui.AdminScreen;
import com.politmod.client.gui.BuildingPlacementScreen;
import com.politmod.client.gui.FactoryScreen;
import com.politmod.client.gui.PolitScreen;
import com.politmod.network.AdminSyncData;
import com.politmod.network.PlacementSyncData;
import com.politmod.network.PolitHudData;
import com.politmod.network.PolitSyncData;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;

/**
 * Client-only entrypoints invoked from DistExecutor-guarded network packet handlers.
 */
public final class ClientPolitHooks {
    private ClientPolitHooks() {
    }

    public static void openPolitScreen(PolitSyncData data) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new PolitScreen(data));
    }

    public static void updatePolitScreen(PolitSyncData data, @Nullable Component feedback, boolean success) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof PolitScreen screen) {
            screen.applySync(data, feedback, success);
        } else if (mc.screen instanceof FactoryScreen factoryScreen) {
            factoryScreen.applySync(data, feedback, success);
        }
    }

    public static void updateHud(PolitHudData hudData) {
        PolitHudOverlay.update(hudData);
    }

    public static void openOrUpdateAdminScreen(AdminSyncData data, @Nullable Component feedback, boolean success) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof AdminScreen adminScreen) {
            adminScreen.applySync(data, feedback, success);
        } else {
            mc.setScreen(new AdminScreen(data, feedback, success));
        }
    }

    public static void openPlacementScreen(PlacementSyncData data) {
        Minecraft.getInstance().setScreen(new BuildingPlacementScreen(data));
    }
}
