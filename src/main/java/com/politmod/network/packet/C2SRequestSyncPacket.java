package com.politmod.network.packet;

import com.politmod.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Requests either opening the PolitMod menu (keybind) or refreshing synced data.
 */
public record C2SRequestSyncPacket(boolean openScreen) {
    public static void encode(C2SRequestSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.openScreen);
    }

    public static C2SRequestSyncPacket decode(FriendlyByteBuf buf) {
        return new C2SRequestSyncPacket(buf.readBoolean());
    }

    public static void handle(C2SRequestSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer sender = ctx.get().getSender();
        if (sender != null) {
            if (msg.openScreen) {
                ModNetwork.sendOpenMenu(sender);
            } else {
                ModNetwork.sendSync(sender, null);
            }
        }
        ctx.get().setPacketHandled(true);
    }
}
