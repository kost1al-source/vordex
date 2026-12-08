package com.politmod.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.politmod.PolitMod;
import com.politmod.network.ModNetwork;
import com.politmod.network.packet.C2SRequestSyncPacket;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * Registers keybinds to open the /polit menu and toggle the right-side stats HUD.
 */
public final class PolitKeybinds {
    public static final KeyMapping OPEN_MENU_KEY = new KeyMapping(
            "key.politmod.open_menu",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_B,
            "key.categories.politmod"
    );

    public static final KeyMapping TOGGLE_HUD_KEY = new KeyMapping(
            "key.politmod.toggle_hud",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_O,
            "key.categories.politmod"
    );

    private PolitKeybinds() {
    }

    @Mod.EventBusSubscriber(modid = PolitMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBusEvents {
        @SubscribeEvent
        public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
            event.register(OPEN_MENU_KEY);
            event.register(TOGGLE_HUD_KEY);
        }
    }

    @Mod.EventBusSubscriber(modid = PolitMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ForgeBusEvents {
        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.START) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.screen == null) {
                if (OPEN_MENU_KEY.consumeClick()) {
                    ModNetwork.CHANNEL.sendToServer(new C2SRequestSyncPacket(true));
                }
                if (TOGGLE_HUD_KEY.consumeClick()) {
                    PolitHudOverlay.toggleVisible();
                }
            }
        }
    }
}
