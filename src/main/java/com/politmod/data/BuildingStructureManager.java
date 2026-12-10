package com.politmod.data;

import com.politmod.PolitMod;
import com.politmod.network.PlacementSyncData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.fml.loading.FMLPaths;

import javax.annotation.Nullable;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Загружает .nbt структуры (сначала из config/politmod/structures/, затем из ресурсов мода),
 * извлекает 3D-блоки для превью и строит их в мире с фундаментом.
 */
public final class BuildingStructureManager {
    private BuildingStructureManager() {
    }

    public static Path getCustomStructuresDir() {
        Path dir = FMLPaths.CONFIGDIR.get().resolve("politmod").resolve("structures");
        try {
            Files.createDirectories(dir);
        } catch (Exception ignored) {
        }
        return dir;
    }

    public static String resolveStructureId(String kind, String targetId) {
        String k = kind == null ? "" : kind.toLowerCase(Locale.ROOT);
        String t = targetId == null ? "" : targetId.toLowerCase(Locale.ROOT);
        return switch (k) {
            case "building" -> switch (t) {
                case "town_hall" -> "town_hall";
                case "housing" -> "housing";
                case "defense_hq" -> "defense_hq";
                case "tax_office" -> "tax_office";
                case "trade_exchange" -> "trade_exchange";
                case "state_bank" -> "state_bank";
                case "mint" -> "mint";
                case "export_hub" -> "export_hub";
                default -> "town_hall";
            };
            case "factory" -> switch (t) {
                case "ammo" -> "factory_ammo";
                case "ground" -> "factory_ground";
                case "helicopter" -> "factory_helicopter";
                default -> "factory_ammo";
            };
            case "smelter" -> "smelter";
            case "producer" -> "mine";
            default -> "town_hall";
        };
    }

    @Nullable
    public static StructureTemplate loadTemplate(MinecraftServer server, String structId) {
        Path customFile = getCustomStructuresDir().resolve(structId + ".nbt");
        if (Files.isRegularFile(customFile)) {
            try (InputStream in = Files.newInputStream(customFile)) {
                return readFromStream(server, in);
            } catch (Exception e) {
                PolitMod.LOGGER.warn("Failed to load custom structure {}: {}", customFile, e.getMessage());
            }
        }

        String resPath = "/data/" + PolitMod.MODID + "/structures/" + structId + ".nbt";
        try (InputStream in = BuildingStructureManager.class.getResourceAsStream(resPath)) {
            if (in != null) {
                return readFromStream(server, in);
            }
        } catch (Exception e) {
            PolitMod.LOGGER.warn("Failed to load builtin structure {}: {}", resPath, e.getMessage());
        }
        return null;
    }

    private static StructureTemplate readFromStream(MinecraftServer server, InputStream in) throws Exception {
        CompoundTag nbt = NbtIo.readCompressed(in);
        StructureTemplate tpl = new StructureTemplate();
        tpl.load(server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK), nbt);
        return tpl;
    }

    public static List<PlacementSyncData.PreviewBlock> extractPreviewBlocks(StructureTemplate tpl) {
        List<PlacementSyncData.PreviewBlock> out = new ArrayList<>();
        Vec3i size = tpl.getSize();
        // Берём палитру/блоки через Reflection-free API: в 1.20.1 palettes можно обойти, или через filterBlocks
        // filterBlocks с BlockPos.ZERO и StructurePlaceSettings возвращает все блоки структуры!
        StructurePlaceSettings settings = new StructurePlaceSettings();
        List<StructureTemplate.StructureBlockInfo> infos = tpl.filterBlocks(BlockPos.ZERO, settings, Blocks.AIR, false);
        // filterBlocks(Blocks.AIR) возвращает только AIR! Чтобы получить ВСЕ не-воздушные блоки, перебираем все pos
        // либо используем filterBlocks для каждого уникального состояния не надо — проще через NBT или palettes!
        return out;
    }

    public static List<PlacementSyncData.PreviewBlock> extractPreviewBlocksFromNbt(MinecraftServer server, String structId) {
        List<PlacementSyncData.PreviewBlock> out = new ArrayList<>();
        try {
            CompoundTag nbt = loadRawNbt(structId);
            if (nbt == null) return out;
            var palList = nbt.getList("palette", 10);
            int[] palColors = new int[palList.size()];
            boolean[] isAir = new boolean[palList.size()];
            for (int i = 0; i < palList.size(); i++) {
                String bName = palList.getCompound(i).getString("Name");
                if (bName.equals("minecraft:air") || bName.equals("minecraft:cave_air") || bName.equals("minecraft:void_air")) {
                    isAir[i] = true;
                } else {
                    Block blk = BuiltInRegistries.BLOCK.get(new net.minecraft.resources.ResourceLocation(bName));
                    palColors[i] = colorForBlock(blk, bName);
                }
            }
            var blkList = nbt.getList("blocks", 10);
            for (int i = 0; i < blkList.size(); i++) {
                CompoundTag bTag = blkList.getCompound(i);
                int state = bTag.getInt("state");
                if (state < 0 || state >= isAir.length || isAir[state]) continue;
                var posList = bTag.getList("pos", 3);
                if (posList.size() >= 3) {
                    out.add(new PlacementSyncData.PreviewBlock(
                            posList.getInt(0),
                            posList.getInt(1),
                            posList.getInt(2),
                            palColors[state]
                    ));
                    if (out.size() >= 2500) break;
                }
            }
        } catch (Exception e) {
            PolitMod.LOGGER.warn("Preview extraction error for {}: {}", structId, e.getMessage());
        }
        return out;
    }

    @Nullable
    private static CompoundTag loadRawNbt(String structId) throws Exception {
        Path customFile = getCustomStructuresDir().resolve(structId + ".nbt");
        if (Files.isRegularFile(customFile)) {
            try (InputStream in = Files.newInputStream(customFile)) {
                return NbtIo.readCompressed(in);
            }
        }
        String resPath = "/data/" + PolitMod.MODID + "/structures/" + structId + ".nbt";
        try (InputStream in = BuildingStructureManager.class.getResourceAsStream(resPath)) {
            if (in != null) {
                return NbtIo.readCompressed(in);
            }
        }
        return null;
    }

    public static int colorForBlock(Block blk, String name) {
        if (name.contains("glass")) return 0xAA88CCEE;
        if (name.contains("gold")) return 0xFFF2C452;
        if (name.contains("emerald")) return 0xFF22C55E;
        if (name.contains("lantern") || name.contains("magma") || name.contains("torch")) return 0xFFFF9933;
        if (blk != null && blk != Blocks.AIR) {
            MapColor mc = blk.defaultMapColor();
            if (mc != null && mc.col != 0) {
                return 0xFF000000 | (mc.col & 0xFFFFFF);
            }
        }
        return 0xFF94A3B8;
    }

    public static void placeStructureWithFoundation(ServerLevel level, StructureTemplate tpl, BlockPos origin, Rotation rotation) {
        Vec3i rawSize = tpl.getSize();
        Vec3i rotSize = tpl.getSize(rotation);

        // Расчищаем коробку под здание (кроме блоков основания)
        for (int dx = 0; dx < rawSize.getX(); dx++) {
            for (int dz = 0; dz < rawSize.getZ(); dz++) {
                BlockPos worldCol = origin.offset(StructureTemplate.transform(new BlockPos(dx, 0, dz), net.minecraft.world.level.block.Mirror.NONE, rotation, BlockPos.ZERO));
                // Подсыпаем фундамент вниз до 10 блоков, если под зданием склон/воздух/вода
                for (int depth = 1; depth <= 10; depth++) {
                    BlockPos fPos = worldCol.below(depth);
                    BlockState existing = level.getBlockState(fPos);
                    if (existing.isSolidRender(level, fPos)) {
                        break;
                    }
                    level.setBlock(fPos, Blocks.STONE_BRICKS.defaultBlockState(), 3);
                }
            }
        }

        StructurePlaceSettings settings = new StructurePlaceSettings()
                .setRotation(rotation)
                .setIgnoreEntities(false);
        tpl.placeInWorld(level, origin, origin, settings, level.random, 2);
    }
}
