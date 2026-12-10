package com.politmod.network;

import com.politmod.PolitMod;
import com.politmod.data.ActionResult;
import com.politmod.data.Nation;
import com.politmod.data.NationSavedData;
import com.politmod.network.packet.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * SimpleChannel network registration and server-to-client sync helpers.
 */
public final class ModNetwork {
    private static final String PROTOCOL_VERSION = "1";
    private static final Map<UUID, Long> ACTIVE_UI_VIEWERS = new ConcurrentHashMap<>();

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.tryBuild(PolitMod.MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private ModNetwork() {
    }

    public static void register() {
        int id = 0;
        CHANNEL.messageBuilder(S2COpenPolitMenuPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2COpenPolitMenuPacket::encode)
                .decoder(S2COpenPolitMenuPacket::decode)
                .consumerMainThread(S2COpenPolitMenuPacket::handle)
                .add();

        CHANNEL.messageBuilder(S2CSyncPolitDataPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CSyncPolitDataPacket::encode)
                .decoder(S2CSyncPolitDataPacket::decode)
                .consumerMainThread(S2CSyncPolitDataPacket::handle)
                .add();

        CHANNEL.messageBuilder(S2CHudStatsPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CHudStatsPacket::encode)
                .decoder(S2CHudStatsPacket::decode)
                .consumerMainThread(S2CHudStatsPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SRequestSyncPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SRequestSyncPacket::encode)
                .decoder(C2SRequestSyncPacket::decode)
                .consumerMainThread(C2SRequestSyncPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SCreateNationPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SCreateNationPacket::encode)
                .decoder(C2SCreateNationPacket::decode)
                .consumerMainThread(C2SCreateNationPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SInvitePlayerPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SInvitePlayerPacket::encode)
                .decoder(C2SInvitePlayerPacket::decode)
                .consumerMainThread(C2SInvitePlayerPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SRespondInvitePacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SRespondInvitePacket::encode)
                .decoder(C2SRespondInvitePacket::decode)
                .consumerMainThread(C2SRespondInvitePacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SChunkActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SChunkActionPacket::encode)
                .decoder(C2SChunkActionPacket::decode)
                .consumerMainThread(C2SChunkActionPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SMemberActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SMemberActionPacket::encode)
                .decoder(C2SMemberActionPacket::decode)
                .consumerMainThread(C2SMemberActionPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SLeaveOrDisbandPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SLeaveOrDisbandPacket::encode)
                .decoder(C2SLeaveOrDisbandPacket::decode)
                .consumerMainThread(C2SLeaveOrDisbandPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SEconomyActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SEconomyActionPacket::encode)
                .decoder(C2SEconomyActionPacket::decode)
                .consumerMainThread(C2SEconomyActionPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SFactoryActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SFactoryActionPacket::encode)
                .decoder(C2SFactoryActionPacket::decode)
                .consumerMainThread(C2SFactoryActionPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SBuildingActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SBuildingActionPacket::encode)
                .decoder(C2SBuildingActionPacket::decode)
                .consumerMainThread(C2SBuildingActionPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SIndustryActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SIndustryActionPacket::encode)
                .decoder(C2SIndustryActionPacket::decode)
                .consumerMainThread(C2SIndustryActionPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SBuyerActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SBuyerActionPacket::encode)
                .decoder(C2SBuyerActionPacket::decode)
                .consumerMainThread(C2SBuyerActionPacket::handle)
                .add();

        CHANNEL.messageBuilder(S2COpenAdminMenuPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2COpenAdminMenuPacket::encode)
                .decoder(S2COpenAdminMenuPacket::decode)
                .consumerMainThread(S2COpenAdminMenuPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SAdminActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SAdminActionPacket::encode)
                .decoder(C2SAdminActionPacket::decode)
                .consumerMainThread(C2SAdminActionPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SRequestPlacementPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SRequestPlacementPacket::encode)
                .decoder(C2SRequestPlacementPacket::decode)
                .consumerMainThread(C2SRequestPlacementPacket::handle)
                .add();

        CHANNEL.messageBuilder(S2COpenPlacementPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2COpenPlacementPacket::encode)
                .decoder(S2COpenPlacementPacket::decode)
                .consumerMainThread(S2COpenPlacementPacket::handle)
                .add();

        CHANNEL.messageBuilder(C2SConfirmPlacementPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SConfirmPlacementPacket::encode)
                .decoder(C2SConfirmPlacementPacket::decode)
                .consumerMainThread(C2SConfirmPlacementPacket::handle)
                .add();
    }

    public static void markUiActive(UUID playerId) {
        ACTIVE_UI_VIEWERS.put(playerId, System.currentTimeMillis() + 30_000L);
    }

    public static void clearUiActive(UUID playerId) {
        ACTIVE_UI_VIEWERS.remove(playerId);
    }

    public static void sendOpenMenu(ServerPlayer player) {
        markUiActive(player.getUUID());
        NationSavedData data = NationSavedData.get(player.getServer());
        PolitSyncData snapshot = data.buildSyncSnapshot(player, player.getServer());
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new S2COpenPolitMenuPacket(snapshot));
        sendHud(player);
    }

    public static void sendSync(ServerPlayer player, @Nullable ActionResult result) {
        markUiActive(player.getUUID());
        NationSavedData data = NationSavedData.get(player.getServer());
        PolitSyncData snapshot = data.buildSyncSnapshot(player, player.getServer());
        if (result == null) {
            CHANNEL.send(
                    PacketDistributor.PLAYER.with(() -> player),
                    new S2CSyncPolitDataPacket(snapshot, false, Component.empty(), true)
            );
        } else {
            CHANNEL.send(
                    PacketDistributor.PLAYER.with(() -> player),
                    new S2CSyncPolitDataPacket(snapshot, true, result.message(), result.success())
            );
        }
        sendHud(player);
    }

    public static void syncActiveUiViewers(MinecraftServer server, NationSavedData data, Set<UUID> activeNations) {
        if (activeNations.isEmpty() || ACTIVE_UI_VIEWERS.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        ACTIVE_UI_VIEWERS.entrySet().removeIf(entry -> entry.getValue() < now);
        for (UUID viewerId : ACTIVE_UI_VIEWERS.keySet()) {
            ServerPlayer player = server.getPlayerList().getPlayer(viewerId);
            if (player == null) {
                continue;
            }
            Nation own = data.getNationByMember(viewerId);
            if (own != null && activeNations.contains(own.getId())) {
                PolitSyncData snapshot = data.buildSyncSnapshot(player, server);
                CHANNEL.send(
                        PacketDistributor.PLAYER.with(() -> player),
                        new S2CSyncPolitDataPacket(snapshot, false, Component.empty(), true)
                );
            }
        }
    }

    public static void sendHud(ServerPlayer player) {
        PolitHudData hudData = NationSavedData.get(player.getServer()).buildHudData(player);
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new S2CHudStatsPacket(hudData));
    }

    public static void sendOpenAdminMenu(ServerPlayer player) {
        sendAdminSync(player, null);
    }

    public static void sendOpenPlacement(ServerPlayer player, PlacementSyncData data) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new S2COpenPlacementPacket(data));
    }

    public static void sendOpenMenuWithFeedback(ServerPlayer player, @Nullable ActionResult result) {
        markUiActive(player.getUUID());
        NationSavedData data = NationSavedData.get(player.getServer());
        PolitSyncData snapshot = data.buildSyncSnapshot(player, player.getServer());
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new S2COpenPolitMenuPacket(snapshot));
        if (result != null) {
            CHANNEL.send(
                    PacketDistributor.PLAYER.with(() -> player),
                    new S2CSyncPolitDataPacket(snapshot, true, result.message(), result.success())
            );
        }
        sendHud(player);
    }

    public static void sendAdminSync(ServerPlayer player, @Nullable ActionResult result) {
        AdminSyncData snapshot = NationSavedData.get(player.getServer()).buildAdminSnapshot(player);
        Component msg = result != null ? result.message() : null;
        boolean ok = result == null || result.success();
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new S2COpenAdminMenuPacket(snapshot, msg, ok));
        sendHud(player);
    }
}
