package com.politmod;

import com.mojang.logging.LogUtils;
import com.politmod.config.PolitConfig;
import com.politmod.item.ModItems;
import com.politmod.network.ModNetwork;
import net.minecraftforge.common.world.ForgeChunkManager;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * Main entrypoint for PolitMod (Minecraft Forge 1.20.1).
 */
@Mod(PolitMod.MODID)
public class PolitMod {
    public static final String MODID = "politmod";
    public static final Logger LOGGER = LogUtils.getLogger();

    public PolitMod(FMLJavaModLoadingContext context) {
        ModItems.register(context.getModEventBus());
        context.getModEventBus().addListener(this::commonSetup);
        context.registerConfig(ModConfig.Type.COMMON, PolitConfig.SPEC);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            ModNetwork.register();
            ForgeChunkManager.setForcedChunkLoadingCallback(MODID, (level, ticketHelper) -> {
                ticketHelper.getEntityTickets().keySet().forEach(ticketHelper::removeAllTickets);
                ticketHelper.getBlockTickets().keySet().forEach(ticketHelper::removeAllTickets);
            });
            LOGGER.info("PolitMod network channel initialized.");
        });
    }
}
