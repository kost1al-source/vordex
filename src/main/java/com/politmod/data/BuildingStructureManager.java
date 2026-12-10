package com.politmod.data;

import com.politmod.PolitMod;
import com.politmod.network.PlacementSyncData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraftforge.fml.loading.FMLPaths;

import javax.annotation.Nullable;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Загружает .nbt структуры (из config/politmod/structures/ или ресурсов мода),
 * извлекает блоки для 3D-превью и строит их в мире с послойной анимацией, частицами и звуком.
 */
public final class BuildingStructureManager {
    public record PlacedBlockStep(BlockPos pos, BlockState state, boolean withEffect) {}

    public static final class AnimatedBuildTask {
        private final ServerLevel level;
        private final List<PlacedBlockStep> steps;
        private final int blocksPerTick;
        private int cursor = 0;

        public AnimatedBuildTask(ServerLevel level, List<PlacedBlockStep> steps) {
            this.level = level;
            this.steps = steps;
            this.blocksPerTick = Math.max(4, (int) Math.ceil(steps.size() / 45.0D)); // ~2.2 сек на всю стройку
        }

        public boolean tick() {
            int end = Math.min(steps.size(), cursor + blocksPerTick);
            boolean playedSound = false;
            for (; cursor < end; cursor++) {
                PlacedBlockStep step = steps.get(cursor);
                level.setBlock(step.pos(), step.state(), 3);
                if (step.withEffect() && !step.state().isAir()) {
                    if ((cursor & 1) == 0) {
                        level.sendParticles(
                                new BlockParticleOption(ParticleTypes.BLOCK, step.state()),
                                step.pos().getX() + 0.5D,
                                step.pos().getY() + 0.5D,
                                step.pos().getZ() + 0.5D,
                                4, 0.25D, 0.25D, 0.25D, 0.05D
                        );
                    }
                    if (!playedSound) {
                        playedSound = true;
                        var sound = step.state().getSoundType(level, step.pos(), null).getPlaceSound();
                        level.playSound(null, step.pos(), sound, SoundSource.BLOCKS, 0.55F, 0.9F + level.random.nextFloat() * 0.25F);
                    }
                }
            }
            return cursor >= steps.size();
        }
    }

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
        try {
            CompoundTag nbt = loadRawNbt(structId);
            if (nbt == null) return null;
            StructureTemplate tpl = new StructureTemplate();
            tpl.load(server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK), nbt);
            return tpl;
        } catch (Exception e) {
            PolitMod.LOGGER.warn("Failed to load structure {}: {}", structId, e.getMessage());
            return null;
        }
    }

    @Nullable
    public static CompoundTag loadRawNbt(String structId) throws Exception {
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

    public static int registerPaletteBlock(Block blk, List<String> palette, Map<String, Integer> indexMap) {
        ResourceLocation key = BuiltInRegistries.BLOCK.getKey(blk);
        String id = key != null ? key.toString() : "minecraft:stone";
        return indexMap.computeIfAbsent(id, k -> {
            int idx = palette.size();
            palette.add(k);
            return idx;
        });
    }

    public static List<PlacementSyncData.PreviewBlock> extractPreviewBlocksFromNbt(
            String structId,
            List<String> palette,
            Map<String, Integer> indexMap
    ) {
        List<PlacementSyncData.PreviewBlock> out = new ArrayList<>();
        try {
            CompoundTag nbt = loadRawNbt(structId);
            if (nbt == null) return out;
            var palList = nbt.getList("palette", 10);
            int[] palMapped = new int[palList.size()];
            boolean[] isAir = new boolean[palList.size()];
            for (int i = 0; i < palList.size(); i++) {
                String bName = palList.getCompound(i).getString("Name");
                if (bName.equals("minecraft:air") || bName.equals("minecraft:cave_air") || bName.equals("minecraft:void_air")) {
                    isAir[i] = true;
                } else {
                    Block blk = BuiltInRegistries.BLOCK.get(ResourceLocation.tryParse(bName));
                    palMapped[i] = registerPaletteBlock(blk, palette, indexMap);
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
                            palMapped[state]
                    ));
                    if (out.size() >= 2500) break;
                }
            }
        } catch (Exception e) {
            PolitMod.LOGGER.warn("Preview extraction error for {}: {}", structId, e.getMessage());
        }
        return out;
    }

    /**
     * Формирует послойную анимацию строительства здания (сначала фундамент, потом блоки снизу вверх).
     */
    public static AnimatedBuildTask createAnimatedBuild(ServerLevel level, String structId, StructureTemplate tpl, BlockPos origin, Rotation rotation) {
        List<PlacedBlockStep> foundationSteps = new ArrayList<>();
        List<PlacedBlockStep> structureSteps = new ArrayList<>();

        Vec3i rawSize = tpl.getSize();
        Vec3i rotSize = tpl.getSize(rotation);

        // 1. Фундамент вниз (до 10 блоков до твёрдого грунта) и расчистка воздуха
        for (int rx = 0; rx < rotSize.getX(); rx++) {
            for (int rz = 0; rz < rotSize.getZ(); rz++) {
                BlockPos colBase = origin.offset(rx, 0, rz);
                for (int depth = 10; depth >= 1; depth--) {
                    BlockPos fPos = colBase.below(depth);
                    if (!level.getBlockState(fPos).isSolidRender(level, fPos)) {
                        foundationSteps.add(new PlacedBlockStep(fPos, Blocks.STONE_BRICKS.defaultBlockState(), depth <= 3));
                    }
                }
                for (int ry = 0; ry < rotSize.getY(); ry++) {
                    BlockPos airPos = colBase.above(ry);
                    if (!level.getBlockState(airPos).isAir()) {
                        foundationSteps.add(new PlacedBlockStep(airPos, Blocks.AIR.defaultBlockState(), false));
                    }
                }
            }
        }

        // 2. Блоки самой структуры из NBT, отсортированные снизу вверх по Y
        try {
            CompoundTag nbt = loadRawNbt(structId);
            if (nbt != null) {
                var palList = nbt.getList("palette", 10);
                var lookup = level.getServer().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK);
                BlockState[] states = new BlockState[palList.size()];
                for (int i = 0; i < palList.size(); i++) {
                    states[i] = NbtUtils.readBlockState(lookup, palList.getCompound(i)).rotate(rotation);
                }

                // Смещение при повороте, чтобы структура осталась в (origin .. origin + rotSize)
                int minTx = Integer.MAX_VALUE;
                int minTz = Integer.MAX_VALUE;
                for (int dx = 0; dx < rawSize.getX(); dx++) {
                    for (int dz = 0; dz < rawSize.getZ(); dz++) {
                        BlockPos tp = StructureTemplate.transform(new BlockPos(dx, 0, dz), Mirror.NONE, rotation, BlockPos.ZERO);
                        minTx = Math.min(minTx, tp.getX());
                        minTz = Math.min(minTz, tp.getZ());
                    }
                }

                var blkList = nbt.getList("blocks", 10);
                for (int i = 0; i < blkList.size(); i++) {
                    CompoundTag bTag = blkList.getCompound(i);
                    int stIdx = bTag.getInt("state");
                    if (stIdx < 0 || stIdx >= states.length || states[stIdx].isAir()) continue;
                    var posList = bTag.getList("pos", 3);
                    if (posList.size() < 3) continue;
                    BlockPos rawPos = new BlockPos(posList.getInt(0), posList.getInt(1), posList.getInt(2));
                    BlockPos rotPos = StructureTemplate.transform(rawPos, Mirror.NONE, rotation, BlockPos.ZERO);
                    BlockPos worldPos = origin.offset(rotPos.getX() - minTx, rotPos.getY(), rotPos.getZ() - minTz);
                    structureSteps.add(new PlacedBlockStep(worldPos, states[stIdx], true));
                }
            }
        } catch (Exception e) {
            PolitMod.LOGGER.warn("Animated build parse error for {}: {}", structId, e.getMessage());
        }

        structureSteps.sort(Comparator.comparingInt((PlacedBlockStep s) -> s.pos().getY())
                .thenComparingInt(s -> s.pos().getX())
                .thenComparingInt(s -> s.pos().getZ()));

        List<PlacedBlockStep> all = new ArrayList<>(foundationSteps.size() + structureSteps.size());
        all.addAll(foundationSteps);
        all.addAll(structureSteps);
        return new AnimatedBuildTask(level, all);
    }
}
