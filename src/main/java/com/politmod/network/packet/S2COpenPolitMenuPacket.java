package com.politmod.network.packet;

import com.politmod.client.ClientPolitHooks;
import com.politmod.network.PolitSyncData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Opens the PolitMod menu screen on the client with initial synced data.
 */
public record S2COpenPolitMenuPacket(PolitSyncData data) {
    public static void encode(S2COpenPolitMenuPacket msg, FriendlyByteBuf buf) {
        msg.data.write(buf);
    }

    public static S2COpenPolitMenuPacket decode(FriendlyByteBuf buf) {
        return new S2COpenPolitMenuPacket(PolitSyncData.read(buf));
    }

    public static void handle(S2COpenPolitMenuPacket msg, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPolitHooks.openPolitScreen(msg.data));
        ctx.get().setPacketHandled(true);
    }
}
