package com.politmod.network.packet;

import com.politmod.client.ClientPolitHooks;
import com.politmod.network.PlacementSyncData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record S2COpenPlacementPacket(PlacementSyncData data) {
    public static void encode(S2COpenPlacementPacket msg, FriendlyByteBuf buf) {
        msg.data.write(buf);
    }

    public static S2COpenPlacementPacket decode(FriendlyByteBuf buf) {
        return new S2COpenPlacementPacket(PlacementSyncData.read(buf));
    }

    public static void handle(S2COpenPlacementPacket msg, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPolitHooks.openPlacementScreen(msg.data));
        ctx.get().setPacketHandled(true);
    }
}
