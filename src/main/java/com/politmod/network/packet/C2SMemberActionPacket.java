package com.politmod.network.packet;

import com.politmod.data.ActionResult;
import com.politmod.data.NationRole;
import com.politmod.data.NationSavedData;
import com.politmod.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Client-to-server request to kick, promote, or demote a nation member.
 */
public record C2SMemberActionPacket(UUID targetId, Action action) {
    public enum Action {
        KICK,
        PROMOTE,
        DEMOTE
    }

    public static void encode(C2SMemberActionPacket msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.targetId);
        buf.writeEnum(msg.action);
    }

    public static C2SMemberActionPacket decode(FriendlyByteBuf buf) {
        return new C2SMemberActionPacket(buf.readUUID(), buf.readEnum(Action.class));
    }

    public static void handle(C2SMemberActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer sender = ctx.get().getSender();
        if (sender != null) {
            NationSavedData data = NationSavedData.get(sender.getServer());
            ActionResult result = switch (msg.action) {
                case KICK -> data.kickMember(sender, msg.targetId);
                case PROMOTE -> data.setMemberRole(sender, msg.targetId, NationRole.OFFICER);
                case DEMOTE -> data.setMemberRole(sender, msg.targetId, NationRole.CITIZEN);
            };
            ModNetwork.sendSync(sender, result);
        }
        ctx.get().setPacketHandled(true);
    }
}
