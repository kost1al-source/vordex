package com.politmod.client.gui;

import com.mojang.blaze3d.platform.NativeImage;
import com.politmod.PolitMod;
import com.politmod.network.PolitSyncData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

import javax.annotation.Nullable;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bakes a 1:1 satellite-style minimap (144x144) using real top-face block textures,
 * biome tinting, translucent water depth, and NW-to-SE relief cast shadows.
 */
public final class TerrainMapRenderer {
    public static final int CHUNK_PIXELS = 16;
    public static final int TEX_SIZE = PolitSyncData.GRID_SIZE * CHUNK_PIXELS; // 144x144

    private record TopSpriteInfo(TextureAtlasSprite sprite, int tintIndex, int avgRgb) {
    }

    @Nullable
    private DynamicTexture texture;
    @Nullable
    private ResourceLocation textureLocation;

    public void rebuild(PolitSyncData data) {
        ensureTexture();
        if (texture == null || texture.getPixels() == null) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        NativeImage image = texture.getPixels();

        int gridSize = PolitSyncData.GRID_SIZE;
        int[][] heights = new int[TEX_SIZE][TEX_SIZE];
        int[][] baseColors = new int[TEX_SIZE][TEX_SIZE];
        boolean[][] loadedMask = new boolean[TEX_SIZE][TEX_SIZE];

        if (level != null) {
            BlockRenderDispatcher blockRenderer = mc.getBlockRenderer();
            BlockColors blockColors = mc.getBlockColors();
            Map<BlockState, TopSpriteInfo> spriteCache = new IdentityHashMap<>();
            RandomSource random = RandomSource.create(42L);
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            BlockPos.MutableBlockPos floorPos = new BlockPos.MutableBlockPos();
            int minY = level.getMinBuildHeight();

            for (int dz = 0; dz < gridSize; dz++) {
                for (int dx = 0; dx < gridSize; dx++) {
                    int cx = data.centerChunkX + (dx - PolitSyncData.GRID_RADIUS);
                    int cz = data.centerChunkZ + (dz - PolitSyncData.GRID_RADIUS);
                    LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, false);
                    if (chunk == null) {
                        continue;
                    }

                    int basePx = dx * CHUNK_PIXELS;
                    int basePz = dz * CHUNK_PIXELS;
                    int worldBaseX = cx << 4;
                    int worldBaseZ = cz << 4;

                    for (int lz = 0; lz < CHUNK_PIXELS; lz++) {
                        int wz = worldBaseZ + lz;
                        int pz = basePz + lz;
                        for (int lx = 0; lx < CHUNK_PIXELS; lx++) {
                            int wx = worldBaseX + lx;
                            int px = basePx + lx;
                            loadedMask[pz][px] = true;

                            int surfaceY = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, lx, lz);
                            int y = Math.max(minY, surfaceY);
                            pos.set(wx, y, wz);
                            BlockState state = chunk.getBlockState(pos);

                            while (y > minY && state.isAir()) {
                                y--;
                                pos.set(wx, y, wz);
                                state = chunk.getBlockState(pos);
                            }

                            heights[pz][px] = y;
                            baseColors[pz][px] = sampleSatelliteRgb(
                                    level, chunk, state, pos, floorPos,
                                    wx, wz, lx, lz, y, minY,
                                    blockRenderer, blockColors, spriteCache, random
                            );
                        }
                    }
                }
            }
        }

        // Apply satellite relief shading + cast shadows + political borders
        for (int dz = 0; dz < gridSize; dz++) {
            for (int dx = 0; dx < gridSize; dx++) {
                PolitSyncData.ChunkCellView cell = getCell(data.chunkGrid, gridSize, dx, dz);
                PolitSyncData.ChunkCellView north = getCell(data.chunkGrid, gridSize, dx, dz - 1);
                PolitSyncData.ChunkCellView south = getCell(data.chunkGrid, gridSize, dx, dz + 1);
                PolitSyncData.ChunkCellView west = getCell(data.chunkGrid, gridSize, dx - 1, dz);
                PolitSyncData.ChunkCellView east = getCell(data.chunkGrid, gridSize, dx + 1, dz);

                boolean borderN = cell != null && cell.claimed() && !sameOwner(cell, north);
                boolean borderS = cell != null && cell.claimed() && !sameOwner(cell, south);
                boolean borderW = cell != null && cell.claimed() && !sameOwner(cell, west);
                boolean borderE = cell != null && cell.claimed() && !sameOwner(cell, east);

                int basePx = dx * CHUNK_PIXELS;
                int basePz = dz * CHUNK_PIXELS;

                for (int lz = 0; lz < CHUNK_PIXELS; lz++) {
                    int pz = basePz + lz;
                    for (int lx = 0; lx < CHUNK_PIXELS; lx++) {
                        int px = basePx + lx;
                        int rgb;

                        if (loadedMask[pz][px]) {
                            int h = heights[pz][px];
                            int hN = (pz > 0 && loadedMask[pz - 1][px]) ? heights[pz - 1][px] : h;
                            int hW = (px > 0 && loadedMask[pz][px - 1]) ? heights[pz][px - 1] : h;
                            int hNW = (px > 0 && pz > 0 && loadedMask[pz - 1][px - 1]) ? heights[pz - 1][px - 1] : h;

                            int slope = Math.max(-6, Math.min(6, (h - hN) + (h - hW)));
                            float shade = 1.0f + slope * 0.045f;

                            // Soft directional cast shadow to SE of tall trees, cliffs, and roofs
                            int drop = Math.max(hNW - h, Math.max(hN - h, hW - h));
                            if (drop >= 2) {
                                shade -= Math.min(0.28f, drop * 0.035f);
                            }

                            shade = Math.max(0.66f, Math.min(1.22f, shade));
                            rgb = scaleRgb(baseColors[pz][px], shade);
                        } else {
                            rgb = ((lx + lz) & 1) == 0 ? 0x161B26 : 0x1A202D;
                        }

                        // Very subtle chunk grid lines
                        if (lx == 0 || lz == 0) {
                            rgb = lerpRgb(rgb, 0x0A0D12, 0.16f);
                        }

                        // Translucent territory tint + crisp merged national border
                        if (cell != null && cell.claimed()) {
                            int nationCol = cell.color() & 0xFFFFFF;
                            rgb = lerpRgb(rgb, nationCol, 0.20f);

                            boolean onOuter1 = (borderN && lz == 0)
                                    || (borderS && lz == CHUNK_PIXELS - 1)
                                    || (borderW && lx == 0)
                                    || (borderE && lx == CHUNK_PIXELS - 1);
                            boolean onOuter2 = (borderN && lz == 1)
                                    || (borderS && lz == CHUNK_PIXELS - 2)
                                    || (borderW && lx == 1)
                                    || (borderE && lx == CHUNK_PIXELS - 2);

                            if (onOuter1) {
                                rgb = lerpRgb(nationCol, 0xFFFFFF, 0.30f);
                            } else if (onOuter2) {
                                rgb = nationCol;
                            }
                        }

                        image.setPixelRGBA(px, pz, toAbgr(rgb));
                    }
                }
            }
        }

        texture.upload();
    }

    public void render(GuiGraphics g, int mapX, int mapY, int mapTotal, PolitSyncData data) {
        if (textureLocation != null) {
            g.blit(textureLocation, mapX, mapY, mapTotal, mapTotal, 0, 0, TEX_SIZE, TEX_SIZE, TEX_SIZE, TEX_SIZE);
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            double worldStartX = (data.centerChunkX - PolitSyncData.GRID_RADIUS) << 4;
            double worldStartZ = (data.centerChunkZ - PolitSyncData.GRID_RADIUS) << 4;
            double relX = Math.max(0.0, Math.min(1.0, (mc.player.getX() - worldStartX) / TEX_SIZE));
            double relZ = Math.max(0.0, Math.min(1.0, (mc.player.getZ() - worldStartZ) / TEX_SIZE));
            int markerX = mapX + (int) Math.round(relX * mapTotal);
            int markerZ = mapY + (int) Math.round(relZ * mapTotal);
            renderPlayerMarker(g, markerX, markerZ, mc.player.getYRot());
        } else {
            renderPlayerMarker(g, mapX + mapTotal / 2, mapY + mapTotal / 2, 180f);
        }
    }

    public void dispose() {
        if (textureLocation != null) {
            Minecraft.getInstance().getTextureManager().release(textureLocation);
            textureLocation = null;
        }
        if (texture != null) {
            texture.close();
            texture = null;
        }
    }

    private void ensureTexture() {
        if (texture == null) {
            texture = new DynamicTexture(TEX_SIZE, TEX_SIZE, false);
            textureLocation = Minecraft.getInstance().getTextureManager()
                    .register(PolitMod.MODID + "_minimap", texture);
        }
    }

    private static int sampleSatelliteRgb(
            ClientLevel level,
            LevelChunk chunk,
            BlockState state,
            BlockPos pos,
            BlockPos.MutableBlockPos floorPos,
            int wx,
            int wz,
            int lx,
            int lz,
            int surfaceY,
            int minY,
            BlockRenderDispatcher blockRenderer,
            BlockColors blockColors,
            Map<BlockState, TopSpriteInfo> spriteCache,
            RandomSource random
    ) {
        if (state.getFluidState().is(FluidTags.WATER)) {
            int floorY = Math.max(minY, chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, lx, lz));
            int depth = Math.max(1, surfaceY - floorY);
            floorPos.set(wx, floorY, wz);
            BlockState floorState = chunk.getBlockState(floorPos);
            int bedRgb = sampleBlockTextureRgb(level, floorState, floorPos, wx, wz, blockRenderer, blockColors, spriteCache, random);

            int biomeWater = BiomeColors.getAverageWaterColor(level, pos) & 0xFFFFFF;
            int waterTint = lerpRgb(0x2B63B8, biomeWater, 0.55f);
            float waterOpacity = Math.min(0.88f, 0.42f + depth * 0.08f);
            int rgb = lerpRgb(bedRgb, waterTint, waterOpacity);
            if (depth > 4) {
                rgb = scaleRgb(rgb, Math.max(0.68f, 1.0f - (depth - 4) * 0.035f));
            }
            return rgb;
        }

        return sampleBlockTextureRgb(level, state, pos, wx, wz, blockRenderer, blockColors, spriteCache, random);
    }

    private static int sampleBlockTextureRgb(
            ClientLevel level,
            BlockState state,
            BlockPos pos,
            int wx,
            int wz,
            BlockRenderDispatcher blockRenderer,
            BlockColors blockColors,
            Map<BlockState, TopSpriteInfo> spriteCache,
            RandomSource random
    ) {
        TopSpriteInfo info = spriteCache.get(state);
        if (info == null) {
            info = resolveTopSprite(state, blockRenderer, random);
            spriteCache.put(state, info);
        }

        int texRgb = info.avgRgb();
        TextureAtlasSprite sprite = info.sprite();
        if (sprite != null) {
            int w = Math.max(1, sprite.contents().width());
            int h = Math.max(1, sprite.contents().height());
            // Deterministic per-block sample from the block's top texture for realistic aerial grain
            int u = Math.floorMod(wx * 5 + wz * 3, w);
            int v = Math.floorMod(wz * 7 + wx * 2, h);
            int abgr = sprite.getPixelRGBA(0, u, v);
            int alpha = (abgr >>> 24) & 0xFF;
            if (alpha >= 128) {
                int pixelRgb = abgrToRgb(abgr);
                texRgb = lerpRgb(info.avgRgb(), pixelRgb, 0.65f);
            }
        }

        if (info.tintIndex() >= 0) {
            int tint = blockColors.getColor(state, level, pos, info.tintIndex());
            if (tint != -1) {
                texRgb = multiplyRgb(texRgb, tint & 0xFFFFFF);
            }
        }

        return texRgb;
    }

    private static TopSpriteInfo resolveTopSprite(
            BlockState state,
            BlockRenderDispatcher blockRenderer,
            RandomSource random
    ) {
        try {
            BakedModel model = blockRenderer.getBlockModel(state);
            random.setSeed(42L);
            List<BakedQuad> quads = model.getQuads(state, Direction.UP, random);
            if (quads.isEmpty()) {
                random.setSeed(42L);
                quads = model.getQuads(state, null, random);
            }

            if (!quads.isEmpty()) {
                BakedQuad quad = quads.get(0);
                TextureAtlasSprite sprite = quad.getSprite();
                int tintIndex = quad.isTinted() ? quad.getTintIndex() : -1;
                return new TopSpriteInfo(sprite, tintIndex, computeAverageSpriteRgb(sprite, state));
            }

            TextureAtlasSprite particle = model.getParticleIcon();
            return new TopSpriteInfo(particle, -1, computeAverageSpriteRgb(particle, state));
        } catch (Exception e) {
            MapColor mc = state.getMapColor(null, BlockPos.ZERO);
            return new TopSpriteInfo(null, -1, mc.col & 0xFFFFFF);
        }
    }

    private static int computeAverageSpriteRgb(@Nullable TextureAtlasSprite sprite, BlockState fallbackState) {
        if (sprite == null) {
            return fallbackState.getMapColor(null, BlockPos.ZERO).col & 0xFFFFFF;
        }
        int w = sprite.contents().width();
        int h = sprite.contents().height();
        if (w <= 0 || h <= 0) {
            return 0x7F7F7F;
        }

        long sumR = 0;
        long sumG = 0;
        long sumB = 0;
        int count = 0;
        int stepX = Math.max(1, w / 8);
        int stepY = Math.max(1, h / 8);

        for (int y = 0; y < h; y += stepY) {
            for (int x = 0; x < w; x += stepX) {
                int abgr = sprite.getPixelRGBA(0, x, y);
                int a = (abgr >>> 24) & 0xFF;
                if (a >= 128) {
                    sumR += abgr & 0xFF;
                    sumG += (abgr >>> 8) & 0xFF;
                    sumB += (abgr >>> 16) & 0xFF;
                    count++;
                }
            }
        }

        if (count == 0) {
            return fallbackState.getMapColor(null, BlockPos.ZERO).col & 0xFFFFFF;
        }
        int r = (int) (sumR / count);
        int g = (int) (sumG / count);
        int b = (int) (sumB / count);
        return (r << 16) | (g << 8) | b;
    }

    private static void renderPlayerMarker(GuiGraphics g, int cx, int cy, float yawDeg) {
        g.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xCC0A0D14);
        g.fill(cx - 1, cy - 2, cx + 2, cy + 3, 0xFFF8FAFC);
        g.fill(cx - 2, cy - 1, cx + 3, cy + 2, 0xFFF8FAFC);
        g.fill(cx, cy, cx + 1, cy + 1, 0xFFE5B84B);

        double rad = Math.toRadians(yawDeg);
        int tipX = cx + (int) Math.round(-Math.sin(rad) * 4.0);
        int tipZ = cy + (int) Math.round(Math.cos(rad) * 4.0);
        g.fill(tipX - 1, tipZ - 1, tipX + 2, tipZ + 2, 0xFF0A0D14);
        g.fill(tipX, tipZ, tipX + 1, tipZ + 1, 0xFFE5B84B);
    }

    @Nullable
    private static PolitSyncData.ChunkCellView getCell(List<PolitSyncData.ChunkCellView> grid, int gridSize, int dx, int dz) {
        if (dx < 0 || dz < 0 || dx >= gridSize || dz >= gridSize) {
            return null;
        }
        int idx = dz * gridSize + dx;
        return idx < grid.size() ? grid.get(idx) : null;
    }

    private static boolean sameOwner(PolitSyncData.ChunkCellView a, @Nullable PolitSyncData.ChunkCellView b) {
        if (b == null || !b.claimed()) {
            return false;
        }
        return a.color() == b.color() && a.nationTag().equals(b.nationTag());
    }

    private static int multiplyRgb(int baseRgb, int tintRgb) {
        int r = (((baseRgb >> 16) & 0xFF) * ((tintRgb >> 16) & 0xFF)) / 255;
        int g = (((baseRgb >> 8) & 0xFF) * ((tintRgb >> 8) & 0xFF)) / 255;
        int b = ((baseRgb & 0xFF) * (tintRgb & 0xFF)) / 255;
        return (r << 16) | (g << 8) | b;
    }

    private static int scaleRgb(int rgb, float factor) {
        int r = Math.min(255, Math.max(0, Math.round(((rgb >> 16) & 0xFF) * factor)));
        int g = Math.min(255, Math.max(0, Math.round(((rgb >> 8) & 0xFF) * factor)));
        int b = Math.min(255, Math.max(0, Math.round((rgb & 0xFF) * factor)));
        return (r << 16) | (g << 8) | b;
    }

    private static int lerpRgb(int c1, int c2, float t) {
        int r1 = (c1 >> 16) & 0xFF;
        int g1 = (c1 >> 8) & 0xFF;
        int b1 = c1 & 0xFF;

        int r2 = (c2 >> 16) & 0xFF;
        int g2 = (c2 >> 8) & 0xFF;
        int b2 = c2 & 0xFF;

        int r = Math.round(r1 + (r2 - r1) * t);
        int g = Math.round(g1 + (g2 - g1) * t);
        int b = Math.round(b1 + (b2 - b1) * t);
        return (r << 16) | (g << 8) | b;
    }

    private static int abgrToRgb(int abgr) {
        int r = abgr & 0xFF;
        int g = (abgr >>> 8) & 0xFF;
        int b = (abgr >>> 16) & 0xFF;
        return (r << 16) | (g << 8) | b;
    }

    private static int toAbgr(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        return 0xFF000000 | (b << 16) | (g << 8) | r;
    }
}
