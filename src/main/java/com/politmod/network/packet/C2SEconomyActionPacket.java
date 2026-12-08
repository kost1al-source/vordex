package com.politmod.network.packet;

import com.politmod.data.ActionResult;
import com.politmod.data.NationSavedData;
import com.politmod.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client-to-server PolitCoins economy operations (treasury deposit/withdraw or player transfer).
 */
public record C2SEconomyActionPacket(Action action, long amount, String targetPlayer) {
    public enum Action {
        DEPOSIT,
        WITHDRAW,
        PAY
    }

    public static void encode(C2SEconomyActionPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.action);
        buf.writeVarLong(msg.amount);
        buf.writeUtf(msg.targetPlayer, 64);
    }

    public static C2SEconomyActionPacket decode(FriendlyByteBuf buf) {
        return new C2SEconomyActionPacket(buf.readEnum(Action.class), buf.readVarLong(), buf.readUtf(64));
    }

    public static void handle(C2SEconomyActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer sender = ctx.get().getSender();
        if (sender != null) {
            NationSavedData data = NationSavedData.get(sender.getServer());
            ActionResult result;
            if (msg.action == Action.DEPOSIT) {
                result = data.depositToNation(sender, msg.amount);
            } else if (msg.action == Action.WITHDRAW) {
                result = data.withdrawFromNation(sender, msg.amount);
            } else {
                String trimmed = msg.targetPlayer.trim();
                ServerPlayer target = sender.getServer().getPlayerList().getPlayerByName(trimmed);
                if (target == null) {
                    result = ActionResult.fail("politmod.msg.player_offline", trimmed);
                } else {
                    result = data.payPlayer(sender, target, msg.amount);
                    if (result.success()) {
                        ModNetwork.sendHud(target);
                    }
                }
            }
            ModNetwork.sendSync(sender, result);
        }
        ctx.get().setPacketHandled(true);
    }
}
