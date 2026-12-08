package com.politmod.network.packet;

import com.politmod.data.ActionResult;
import com.politmod.data.NationSavedData;
import com.politmod.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Client-to-server request to accept or decline a pending nation invitation.
 */
public record C2SRespondInvitePacket(UUID nationId, boolean accept) {
    public static void encode(C2SRespondInvitePacket msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.nationId);
        buf.writeBoolean(msg.accept);
    }

    public static C2SRespondInvitePacket decode(FriendlyByteBuf buf) {
        return new C2SRespondInvitePacket(buf.readUUID(), buf.readBoolean());
    }

    public static void handle(C2SRespondInvitePacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer sender = ctx.get().getSender();
        if (sender != null) {
            NationSavedData data = NationSavedData.get(sender.getServer());
            ActionResult result = msg.accept
                    ? data.acceptInvite(sender, msg.nationId)
                    : data.declineInvite(sender, msg.nationId);
            ModNetwork.sendSync(sender, result);
        }
        ctx.get().setPacketHandled(true);
    }
}
