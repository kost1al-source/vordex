package com.politmod.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;

import java.util.Objects;

/**
 * Dimension-scoped chunk identifier used as a territory claim key.
 */
public final class ClaimKey {
    private final ResourceLocation dimension;
    private final int chunkX;
    private final int chunkZ;

    public ClaimKey(ResourceLocation dimension, int chunkX, int chunkZ) {
        this.dimension = Objects.requireNonNull(dimension, "dimension");
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
    }

    public static ClaimKey of(ResourceLocation dimension, ChunkPos pos) {
        return new ClaimKey(dimension, pos.x, pos.z);
    }

    public ResourceLocation dimension() {
        return dimension;
    }

    public int chunkX() {
        return chunkX;
    }

    public int chunkZ() {
        return chunkZ;
    }

    public ClaimKey offset(int dx, int dz) {
        return new ClaimKey(dimension, chunkX + dx, chunkZ + dz);
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Dimension", dimension.toString());
        tag.putInt("ChunkX", chunkX);
        tag.putInt("ChunkZ", chunkZ);
        return tag;
    }

    public static ClaimKey fromNbt(CompoundTag tag) {
        ResourceLocation dim = ResourceLocation.tryParse(tag.getString("Dimension"));
        if (dim == null) {
            dim = ResourceLocation.tryBuild("minecraft", "overworld");
        }
        return new ClaimKey(dim, tag.getInt("ChunkX"), tag.getInt("ChunkZ"));
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ClaimKey other)) return false;
        return chunkX == other.chunkX && chunkZ == other.chunkZ && dimension.equals(other.dimension);
    }

    @Override
    public int hashCode() {
        return Objects.hash(dimension, chunkX, chunkZ);
    }

    @Override
    public String toString() {
        return dimension + "[" + chunkX + ", " + chunkZ + "]";
    }
}
