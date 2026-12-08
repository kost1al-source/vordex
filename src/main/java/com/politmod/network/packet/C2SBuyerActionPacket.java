package com.politmod.network.packet;

import com.politmod.data.ActionResult;
import com.politmod.data.NationSavedData;
import com.politmod.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record C2SBuyerActionPacket(ResourceLocation itemId, int amount) {
    public static void encode(C2SBuyerActionPacket msg, FriendlyByteBuf buf) {
        buf.writeResourceLocation(msg.itemId);
        buf.writeVarInt(msg.amount);
    }

    public static C2SBuyerActionPacket decode(FriendlyByteBuf buf) {
        return new C2SBuyerActionPacket(buf.readResourceLocation(), buf.readVarInt());
    }

    public static void handle(C2SBuyerActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer sender = ctx.get().getSender();
        if (sender != null) {
            ActionResult result = NationSavedData.get(sender.getServer())
                    .sellToBuyer(sender, msg.itemId, msg.amount);
            ModNetwork.sendSync(sender, result);
        }
        ctx.get().setPacketHandled(true);
    }
}
