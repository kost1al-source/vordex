package com.politmod.network.packet;

import com.politmod.data.ActionResult;
import com.politmod.data.NationSavedData;
import com.politmod.network.ModNetwork;
import com.politmod.network.PolitSyncData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client-to-server request to claim or unclaim a nearby chunk on the territory grid.
 */
public record C2SChunkActionPacket(int chunkX, int chunkZ, boolean claim) {
    public static void encode(C2SChunkActionPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.chunkX);
        buf.writeInt(msg.chunkZ);
        buf.writeBoolean(msg.claim);
    }

    public static C2SChunkActionPacket decode(FriendlyByteBuf buf) {
        return new C2SChunkActionPacket(buf.readInt(), buf.readInt(), buf.readBoolean());
    }

    public static void handle(C2SChunkActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer sender = ctx.get().getSender();
        if (sender != null) {
            ChunkPos playerChunk = sender.chunkPosition();
            ActionResult result;
            // Validate distance on server so clients cannot spoof claims outside local grid.
            if (Math.abs(msg.chunkX - playerChunk.x) > PolitSyncData.GRID_RADIUS
                    || Math.abs(msg.chunkZ - playerChunk.z) > PolitSyncData.GRID_RADIUS) {
                result = ActionResult.fail("politmod.msg.chunk_too_far");
            } else {
                NationSavedData data = NationSavedData.get(sender.getServer());
                ChunkPos target = new ChunkPos(msg.chunkX, msg.chunkZ);
                result = msg.claim
                        ? data.claimChunk(sender, sender.serverLevel().dimension().location(), target)
                        : data.unclaimChunk(sender, sender.serverLevel().dimension().location(), target);
            }
            ModNetwork.sendSync(sender, result);
        }
        ctx.get().setPacketHandled(true);
    }
}
