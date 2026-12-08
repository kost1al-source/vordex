package com.politmod.network.packet;

import com.politmod.data.ActionResult;
import com.politmod.data.NationSavedData;
import com.politmod.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client-to-server request to leave or disband the player's current nation.
 */
public record C2SLeaveOrDisbandPacket(boolean disband) {
    public static void encode(C2SLeaveOrDisbandPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.disband);
    }

    public static C2SLeaveOrDisbandPacket decode(FriendlyByteBuf buf) {
        return new C2SLeaveOrDisbandPacket(buf.readBoolean());
    }

    public static void handle(C2SLeaveOrDisbandPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer sender = ctx.get().getSender();
        if (sender != null) {
            NationSavedData data = NationSavedData.get(sender.getServer());
            ActionResult result = msg.disband ? data.disbandNation(sender) : data.leaveNation(sender);
            ModNetwork.sendSync(sender, result);
        }
        ctx.get().setPacketHandled(true);
    }
}
