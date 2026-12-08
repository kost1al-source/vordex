package com.politmod.network.packet;

import com.politmod.data.ActionResult;
import com.politmod.data.NationSavedData;
import com.politmod.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client-to-server request to invite an online player by username.
 */
public record C2SInvitePlayerPacket(String targetName) {
    public static void encode(C2SInvitePlayerPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.targetName, 64);
    }

    public static C2SInvitePlayerPacket decode(FriendlyByteBuf buf) {
        return new C2SInvitePlayerPacket(buf.readUtf(64));
    }

    public static void handle(C2SInvitePlayerPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer sender = ctx.get().getSender();
        if (sender != null) {
            String trimmed = msg.targetName.trim();
            ServerPlayer target = sender.getServer().getPlayerList().getPlayerByName(trimmed);
            ActionResult result;
            if (target == null) {
                result = ActionResult.fail("politmod.msg.player_offline", trimmed);
            } else {
                result = NationSavedData.get(sender.getServer()).invitePlayer(sender, target);
            }
            ModNetwork.sendSync(sender, result);
        }
        ctx.get().setPacketHandled(true);
    }
}
