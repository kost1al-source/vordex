package com.politmod.network.packet;

import com.politmod.data.ActionResult;
import com.politmod.data.NationSavedData;
import com.politmod.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record C2SRequestPlacementPacket(String kind, String targetId) {
    public static void encode(C2SRequestPlacementPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.kind, 32);
        buf.writeUtf(msg.targetId, 64);
    }

    public static C2SRequestPlacementPacket decode(FriendlyByteBuf buf) {
        return new C2SRequestPlacementPacket(buf.readUtf(32), buf.readUtf(64));
    }

    public static void handle(C2SRequestPlacementPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer sender = ctx.get().getSender();
        if (sender != null) {
            NationSavedData data = NationSavedData.get(sender.getServer());
            var snapshot = data.buildPlacementSnapshot(sender, msg.kind, msg.targetId);
            if (snapshot != null) {
                ModNetwork.sendOpenPlacement(sender, snapshot);
            } else {
                ModNetwork.sendSync(sender, ActionResult.fail("politmod.msg.placement_no_claims"));
            }
        }
        ctx.get().setPacketHandled(true);
    }
}
