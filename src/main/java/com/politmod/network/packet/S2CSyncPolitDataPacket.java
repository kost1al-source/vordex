package com.politmod.network.packet;

import com.politmod.client.ClientPolitHooks;
import com.politmod.network.PolitSyncData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Updates an open PolitMod menu screen with fresh state and optional action feedback.
 */
public record S2CSyncPolitDataPacket(
        PolitSyncData data,
        boolean hasFeedback,
        Component feedbackMessage,
        boolean feedbackSuccess
) {
    public static void encode(S2CSyncPolitDataPacket msg, FriendlyByteBuf buf) {
        msg.data.write(buf);
        buf.writeBoolean(msg.hasFeedback);
        if (msg.hasFeedback) {
            buf.writeComponent(msg.feedbackMessage);
            buf.writeBoolean(msg.feedbackSuccess);
        }
    }

    public static S2CSyncPolitDataPacket decode(FriendlyByteBuf buf) {
        PolitSyncData data = PolitSyncData.read(buf);
        boolean hasFeedback = buf.readBoolean();
        Component msg = hasFeedback ? buf.readComponent() : Component.empty();
        boolean success = !hasFeedback || buf.readBoolean();
        return new S2CSyncPolitDataPacket(data, hasFeedback, msg, success);
    }

    public static void handle(S2CSyncPolitDataPacket msg, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientPolitHooks.updatePolitScreen(msg.data, msg.hasFeedback ? msg.feedbackMessage : null, msg.feedbackSuccess)
        );
        ctx.get().setPacketHandled(true);
    }
}
