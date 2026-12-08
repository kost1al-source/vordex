package com.politmod.network.packet;

import com.politmod.client.ClientPolitHooks;
import com.politmod.network.PolitHudData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Pushes updated right-side HUD sidebar statistics from server to client.
 */
public record S2CHudStatsPacket(PolitHudData hudData) {
    public static void encode(S2CHudStatsPacket msg, FriendlyByteBuf buf) {
        msg.hudData.write(buf);
    }

    public static S2CHudStatsPacket decode(FriendlyByteBuf buf) {
        return new S2CHudStatsPacket(PolitHudData.read(buf));
    }

    public static void handle(S2CHudStatsPacket msg, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPolitHooks.updateHud(msg.hudData));
        ctx.get().setPacketHandled(true);
    }
}
