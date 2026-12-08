package com.politmod.network.packet;

import com.politmod.data.ActionResult;
import com.politmod.data.Nation;
import com.politmod.data.NationSavedData;
import com.politmod.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client-to-server request to found a new nation.
 */
public record C2SCreateNationPacket(String name, String tag, int color, byte[] flagPng) {
    public static void encode(C2SCreateNationPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.name, 64);
        buf.writeUtf(msg.tag, 16);
        buf.writeInt(msg.color);
        byte[] flag = msg.flagPng != null ? msg.flagPng : new byte[0];
        if (flag.length > Nation.MAX_FLAG_BYTES) {
            flag = new byte[0];
        }
        buf.writeByteArray(flag);
    }

    public static C2SCreateNationPacket decode(FriendlyByteBuf buf) {
        return new C2SCreateNationPacket(
                buf.readUtf(64),
                buf.readUtf(16),
                buf.readInt(),
                buf.readByteArray(Nation.MAX_FLAG_BYTES)
        );
    }

    public static void handle(C2SCreateNationPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer sender = ctx.get().getSender();
        if (sender != null) {
            ActionResult result = NationSavedData.get(sender.getServer())
                    .createNation(sender, msg.name, msg.tag, msg.color, msg.flagPng);
            ModNetwork.sendSync(sender, result);
        }
        ctx.get().setPacketHandled(true);
    }
}
