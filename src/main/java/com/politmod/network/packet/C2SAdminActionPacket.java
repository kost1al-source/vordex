package com.politmod.network.packet;

import com.politmod.data.ActionResult;
import com.politmod.data.NationSavedData;
import com.politmod.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record C2SAdminActionPacket(String action, int intArg, double doubleArg) {
    public C2SAdminActionPacket(String action) {
        this(action, 0, 0.0D);
    }

    public C2SAdminActionPacket(String action, int intArg) {
        this(action, intArg, 0.0D);
    }

    public C2SAdminActionPacket(String action, double doubleArg) {
        this(action, 0, doubleArg);
    }

    public static void encode(C2SAdminActionPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.action, 64);
        buf.writeVarInt(msg.intArg);
        buf.writeDouble(msg.doubleArg);
    }

    public static C2SAdminActionPacket decode(FriendlyByteBuf buf) {
        return new C2SAdminActionPacket(buf.readUtf(64), buf.readVarInt(), buf.readDouble());
    }

    public static void handle(C2SAdminActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer sender = ctx.get().getSender();
        if (sender != null) {
            if (!sender.hasPermissions(2)) {
                ModNetwork.sendAdminSync(sender, ActionResult.fail("politmod.msg.admin_no_permission"));
            } else {
                ActionResult result = NationSavedData.get(sender.getServer())
                        .handleAdminAction(sender, msg.action, msg.intArg, msg.doubleArg);
                ModNetwork.sendAdminSync(sender, result);
            }
        }
        ctx.get().setPacketHandled(true);
    }
}
