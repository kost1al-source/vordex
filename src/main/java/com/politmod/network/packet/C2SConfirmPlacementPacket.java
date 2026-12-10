package com.politmod.network.packet;

import com.politmod.data.ActionResult;
import com.politmod.data.NationSavedData;
import com.politmod.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record C2SConfirmPlacementPacket(String kind, String targetId, int blockX, int blockZ, int rotationSteps) {
    public static void encode(C2SConfirmPlacementPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.kind, 32);
        buf.writeUtf(msg.targetId, 64);
        buf.writeInt(msg.blockX);
        buf.writeInt(msg.blockZ);
        buf.writeVarInt(msg.rotationSteps);
    }

    public static C2SConfirmPlacementPacket decode(FriendlyByteBuf buf) {
        return new C2SConfirmPlacementPacket(
                buf.readUtf(32),
                buf.readUtf(64),
                buf.readInt(),
                buf.readInt(),
                buf.readVarInt()
        );
    }

    public static void handle(C2SConfirmPlacementPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer sender = ctx.get().getSender();
        if (sender != null) {
            ActionResult res = NationSavedData.get(sender.getServer())
                    .confirmBuildingPlacement(sender, msg.kind, msg.targetId, msg.blockX, msg.blockZ, msg.rotationSteps);
            ModNetwork.sendOpenMenuWithFeedback(sender, res);
        }
        ctx.get().setPacketHandled(true);
    }
}
