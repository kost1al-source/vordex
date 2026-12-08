package com.politmod.network.packet;

import com.politmod.client.ClientPolitHooks;
import com.politmod.network.AdminSyncData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.function.Supplier;

public record S2COpenAdminMenuPacket(AdminSyncData data, @Nullable Component feedback, boolean success) {
    public static void encode(S2COpenAdminMenuPacket msg, FriendlyByteBuf buf) {
        msg.data.write(buf);
        buf.writeBoolean(msg.feedback != null);
        if (msg.feedback != null) {
            buf.writeComponent(msg.feedback);
        }
        buf.writeBoolean(msg.success);
    }

    public static S2COpenAdminMenuPacket decode(FriendlyByteBuf buf) {
        AdminSyncData data = AdminSyncData.read(buf);
        Component feedback = buf.readBoolean() ? buf.readComponent() : null;
        boolean success = buf.readBoolean();
        return new S2COpenAdminMenuPacket(data, feedback, success);
    }

    public static void handle(S2COpenAdminMenuPacket msg, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPolitHooks.openOrUpdateAdminScreen(msg.data, msg.feedback, msg.success));
        ctx.get().setPacketHandled(true);
    }
}
