package com.politmod.network;

import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

/**
 * Снимок поблочного 16x16 рельефа заприваченных чанков и настоящих блоков здания из .nbt.
 */
public record PlacementSyncData(
        String kind,
        String targetId,
        String title,
        long coinCost,
        int initialBlockX,
        int initialBlockZ,
        int sizeX,
        int sizeY,
        int sizeZ,
        List<String> blockPalette,
        List<ChunkTerrain> chunks,
        List<PreviewBlock> blocks
) {
    public record ChunkTerrain(int chunkX, int chunkZ, boolean claimed, int[] heights, int[] blockIndices) {
        public void write(FriendlyByteBuf buf) {
            buf.writeInt(chunkX);
            buf.writeInt(chunkZ);
            buf.writeBoolean(claimed);
            buf.writeVarIntArray(heights);
            buf.writeVarIntArray(blockIndices);
        }

        public static ChunkTerrain read(FriendlyByteBuf buf) {
            int cx = buf.readInt();
            int cz = buf.readInt();
            boolean claimed = buf.readBoolean();
            int[] h = buf.readVarIntArray(256);
            int[] b = buf.readVarIntArray(256);
            return new ChunkTerrain(cx, cz, claimed, h, b);
        }
    }

    public record PreviewBlock(int dx, int dy, int dz, int paletteIdx) {
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(dx);
            buf.writeVarInt(dy);
            buf.writeVarInt(dz);
            buf.writeVarInt(paletteIdx);
        }

        public static PreviewBlock read(FriendlyByteBuf buf) {
            return new PreviewBlock(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
        }
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeUtf(kind, 32);
        buf.writeUtf(targetId, 64);
        buf.writeUtf(title, 128);
        buf.writeVarLong(coinCost);
        buf.writeInt(initialBlockX);
        buf.writeInt(initialBlockZ);
        buf.writeVarInt(sizeX);
        buf.writeVarInt(sizeY);
        buf.writeVarInt(sizeZ);

        buf.writeVarInt(blockPalette.size());
        for (String id : blockPalette) {
            buf.writeUtf(id, 128);
        }

        buf.writeVarInt(chunks.size());
        for (ChunkTerrain c : chunks) c.write(buf);

        buf.writeVarInt(blocks.size());
        for (PreviewBlock b : blocks) b.write(buf);
    }

    public static PlacementSyncData read(FriendlyByteBuf buf) {
        String kind = buf.readUtf(32);
        String targetId = buf.readUtf(64);
        String title = buf.readUtf(128);
        long cost = buf.readVarLong();
        int ix = buf.readInt();
        int iz = buf.readInt();
        int sx = buf.readVarInt();
        int sy = buf.readVarInt();
        int sz = buf.readVarInt();

        int pCount = buf.readVarInt();
        List<String> palette = new ArrayList<>(pCount);
        for (int i = 0; i < pCount; i++) palette.add(buf.readUtf(128));

        int cCount = buf.readVarInt();
        List<ChunkTerrain> chunks = new ArrayList<>(cCount);
        for (int i = 0; i < cCount; i++) chunks.add(ChunkTerrain.read(buf));

        int bCount = buf.readVarInt();
        List<PreviewBlock> blocks = new ArrayList<>(bCount);
        for (int i = 0; i < bCount; i++) blocks.add(PreviewBlock.read(buf));

        return new PlacementSyncData(kind, targetId, title, cost, ix, iz, sx, sy, sz, palette, chunks, blocks);
    }
}
