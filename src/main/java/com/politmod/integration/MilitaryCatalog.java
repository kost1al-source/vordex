package com.politmod.integration;

import com.politmod.PolitMod;
import com.politmod.config.PolitConfig;
import com.politmod.data.FactoryKind;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;

/**
 * Runtime integration bridge for Superb Warfare and its vehicle/ammo packs (fcp, vvp, mvp).
 * Uses Forge registries and reflection so PolitMod compiles standalone without hard JAR coupling.
 */
public final class MilitaryCatalog {
    public static final String SBW_MODID = "superbwarfare";
    private static final Set<String> MILITARY_MODIDS = Set.of("superbwarfare", "fcp", "vvp", "mvp");
    private static final Set<String> EXCLUDED_AMMO_PATHS = Set.of(
            "creative_ammo_box",
            "ammo_perk_data_chip",
            "missile_engine",
            "mortar_barrel",
            "mortar_base_plate",
            "mortar_bipod",
            "mortar_deployer",
            "rpg_base",
            "rpg_blueprint",
            "rpg_icon",
            "shell_122mm_casing",
            "spray",
            "camo_net"
    );
    private static final Set<String> EXCLUDED_VEHICLE_PATHS = Set.of(
            "vehicle_assembling_table",
            "wheel_chair",
            "happiest_ghast",
            "turret_wreck",
            "combine",
            "john_deere",
            "cultivator",
            "seeder",
            "air_sheep",
            "kirov",
            "drone"
    );

    public record CatalogEntry(
            FactoryKind factory,
            ResourceLocation id,
            String namespace,
            String subCategory,
            Component displayName,
            int batchCount,
            long baseCost,
            int baseSeconds,
            float maxHealth,
            int maxEnergy,
            int seats,
            boolean isVehicle
    ) {
        public String idString() {
            return id.toString();
        }

        public String modBadge() {
            return switch (namespace) {
                case "superbwarfare" -> "SBW";
                case "fcp" -> "FCP";
                case "vvp" -> "VVP";
                case "mvp" -> "MVP";
                default -> namespace.toUpperCase(Locale.ROOT);
            };
        }
    }

    private static volatile Map<FactoryKind, List<CatalogEntry>> cachedCatalog = null;
    private static volatile Map<String, CatalogEntry> cachedById = null;

    private static boolean sbwReflectionInit = false;
    @Nullable private static Method mVehicleDataGetDefault;
    @Nullable private static Method mDefaultDataGetType;
    @Nullable private static Method mDefaultDataGetMaxHealth;
    @Nullable private static Method mDefaultDataGetMaxEnergy;
    @Nullable private static Method mDefaultDataSeats;
    @Nullable private static Field fIsDefaultData;
    @Nullable private static Method mContainerCreateInstance;
    @Nullable private static Method mMarkGuiRenderTimestamp;
    @Nullable private static Class<?> cAmmoSupplierItem;
    @Nullable private static Class<?> cAmmoBoxItem;

    private MilitaryCatalog() {
    }

    public static boolean isSuperbWarfareLoaded() {
        return ModList.get().isLoaded(SBW_MODID);
    }

    public static void invalidateCache() {
        cachedCatalog = null;
        cachedById = null;
    }

    public static List<CatalogEntry> getEntries(FactoryKind kind) {
        ensureLoaded();
        List<CatalogEntry> list = cachedCatalog.get(kind);
        return list == null ? List.of() : list;
    }

    @Nullable
    public static CatalogEntry findEntry(FactoryKind kind, String idStr) {
        ensureLoaded();
        CatalogEntry entry = cachedById.get(kind.name() + "|" + idStr);
        if (entry != null) {
            return entry;
        }
        return cachedById.get(idStr);
    }

    public static long getEffectiveCost(CatalogEntry entry, int multiplier) {
        return getEffectiveCost(entry, multiplier, 1.0D);
    }

    public static long getEffectiveCost(CatalogEntry entry, int multiplier, double nationCostMul) {
        double mul = Math.max(0.0D, PolitConfig.FACTORY_PRICE_MULTIPLIER.get()) * Math.max(0.1D, nationCostMul);
        long single = Math.max(0L, Math.round(entry.baseCost() * mul));
        return single * Math.max(1, multiplier);
    }

    public static int getEffectiveTicks(CatalogEntry entry, int multiplier) {
        return getEffectiveTicks(entry, multiplier, 1.0D);
    }

    public static int getEffectiveTicks(CatalogEntry entry, int multiplier, double nationSpeedMul) {
        double mul = Math.max(0.0D, PolitConfig.FACTORY_TIME_MULTIPLIER.get());
        if (mul <= 0.0D) {
            return 20; // 1 second minimum when set to instant
        }
        double speed = Math.max(0.1D, nationSpeedMul);
        long ticks = Math.round((entry.baseSeconds() * 20.0D * mul) / speed) * Math.max(1, multiplier);
        return (int) Math.max(20L, Math.min(Integer.MAX_VALUE, ticks));
    }

    public static int getMaxBatchMultiplier(FactoryKind kind) {
        return kind == FactoryKind.AMMO ? 16 : 1;
    }

    /**
     * Creates real in-game ItemStacks for completed factory goods.
     * Vehicles are packed into superbwarfare:container with EntityType NBT.
     */
    public static List<ItemStack> createOutputStacks(String entryId, boolean isVehicle, int count) {
        List<ItemStack> result = new ArrayList<>();
        if (count <= 0) {
            return result;
        }
        ResourceLocation rl = ResourceLocation.tryParse(entryId);
        if (rl == null) {
            return result;
        }

        if (!isVehicle) {
            Item item = ForgeRegistries.ITEMS.getValue(rl);
            if (item == null || item == Items.AIR) {
                return result;
            }
            int remaining = count;
            int maxStack = Math.max(1, item.getMaxStackSize());
            while (remaining > 0) {
                int take = Math.min(maxStack, remaining);
                result.add(new ItemStack(item, take));
                remaining -= take;
            }
            return result;
        }

        EntityType<?> entityType = ForgeRegistries.ENTITY_TYPES.getValue(rl);
        if (entityType == null) {
            return result;
        }
        for (int i = 0; i < count; i++) {
            ItemStack container = createVehicleContainer(entityType, rl);
            if (!container.isEmpty()) {
                result.add(container);
            }
        }
        return result;
    }

    public static ItemStack createDisplayStack(CatalogEntry entry) {
        if (entry.isVehicle()) {
            EntityType<?> entityType = ForgeRegistries.ENTITY_TYPES.getValue(entry.id());
            if (entityType != null) {
                ItemStack stack = createVehicleContainer(entityType, entry.id());
                if (!stack.isEmpty()) {
                    return stack;
                }
            }
            return ItemStack.EMPTY;
        }
        Item item = ForgeRegistries.ITEMS.getValue(entry.id());
        if (item == null || item == Items.AIR) {
            return ItemStack.EMPTY;
        }
        return new ItemStack(item, 1);
    }

    @Nullable
    public static Entity createPreviewEntity(ResourceLocation entityId, Level level) {
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(entityId);
        if (type == null || level == null) {
            return null;
        }
        try {
            return type.create(level);
        } catch (Throwable t) {
            PolitMod.LOGGER.debug("Could not instantiate preview entity {}: {}", entityId, t.toString());
            return null;
        }
    }

    public static void markGuiRenderTimestamp() {
        initReflection();
        if (mMarkGuiRenderTimestamp != null) {
            try {
                mMarkGuiRenderTimestamp.invoke(null);
            } catch (Throwable ignored) {
            }
        }
    }

    private static ItemStack createVehicleContainer(EntityType<?> entityType, ResourceLocation rl) {
        initReflection();
        if (mContainerCreateInstance != null) {
            try {
                Object res = mContainerCreateInstance.invoke(null, entityType);
                if (res instanceof ItemStack stack && !stack.isEmpty()) {
                    return stack;
                }
            } catch (Throwable t) {
                PolitMod.LOGGER.warn("ContainerBlockItem.createInstance failed for {}: {}", rl, t.toString());
            }
        }
        Item containerItem = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryBuild(SBW_MODID, "container"));
        if (containerItem != null && containerItem != Items.AIR) {
            ItemStack stack = new ItemStack(containerItem);
            CompoundTag beTag = new CompoundTag();
            beTag.putString("id", SBW_MODID + ":container");
            beTag.putString("EntityType", rl.toString());
            stack.getOrCreateTag().put("BlockEntityTag", beTag);
            return stack;
        }
        return ItemStack.EMPTY;
    }

    private static synchronized void ensureLoaded() {
        if (cachedCatalog != null && cachedById != null) {
            return;
        }
        initReflection();

        EnumMap<FactoryKind, List<CatalogEntry>> map = new EnumMap<>(FactoryKind.class);
        for (FactoryKind k : FactoryKind.values()) {
            map.put(k, new ArrayList<>());
        }
        Map<String, CatalogEntry> byId = new HashMap<>();

        if (isSuperbWarfareLoaded()) {
            scanAmmoItems(map.get(FactoryKind.AMMO));
            scanVehicles(map.get(FactoryKind.GROUND_VEHICLE), map.get(FactoryKind.HELICOPTER));
        }

        Comparator<CatalogEntry> comparator = Comparator
                .comparing(CatalogEntry::subCategory)
                .thenComparingInt(e -> modOrder(e.namespace()))
                .thenComparing(e -> e.displayName().getString(), String.CASE_INSENSITIVE_ORDER);

        for (FactoryKind k : FactoryKind.values()) {
            List<CatalogEntry> list = map.get(k);
            list.sort(comparator);
            map.put(k, Collections.unmodifiableList(list));
            for (CatalogEntry entry : list) {
                byId.put(k.name() + "|" + entry.idString(), entry);
                byId.putIfAbsent(entry.idString(), entry);
            }
        }

        cachedCatalog = map;
        cachedById = byId;
        PolitMod.LOGGER.info(
                "Loaded Superb Warfare military catalog: {} ammo, {} ground vehicles, {} helicopters.",
                map.get(FactoryKind.AMMO).size(),
                map.get(FactoryKind.GROUND_VEHICLE).size(),
                map.get(FactoryKind.HELICOPTER).size()
        );
    }

    private static void scanAmmoItems(List<CatalogEntry> out) {
        for (Map.Entry<net.minecraft.resources.ResourceKey<Item>, Item> entry : ForgeRegistries.ITEMS.getEntries()) {
            ResourceLocation id = entry.getKey().location();
            if (!MILITARY_MODIDS.contains(id.getNamespace())) {
                continue;
            }
            Item item = entry.getValue();
            if (item == Items.AIR) {
                continue;
            }
            String path = id.getPath().toLowerCase(Locale.ROOT);
            if (!isAmmoItem(item, path)) {
                continue;
            }

            String sub = classifyAmmo(path);
            int batch = determineAmmoBatch(path, sub);
            long cost = determineAmmoCost(path, sub);
            int seconds = determineAmmoSeconds(sub);
            Component name = new ItemStack(item).getHoverName();

            out.add(new CatalogEntry(
                    FactoryKind.AMMO,
                    id,
                    id.getNamespace(),
                    sub,
                    name,
                    batch,
                    cost,
                    seconds,
                    0f,
                    0,
                    0,
                    false
            ));
        }
    }

    private static boolean isAmmoItem(Item item, String path) {
        if (EXCLUDED_AMMO_PATHS.contains(path) || path.endsWith("_icon") || path.endsWith("_blueprint") || path.endsWith("_casing")) {
            return false;
        }
        if (cAmmoSupplierItem != null && cAmmoSupplierItem.isInstance(item)) {
            return true;
        }
        if (cAmmoBoxItem != null && cAmmoBoxItem.isInstance(item)) {
            return true;
        }
        return path.contains("ammo")
                || path.contains("shell")
                || path.contains("missile")
                || path.contains("rocket")
                || path.contains("grenade")
                || path.equals("c4_bomb")
                || path.startsWith("gmlrs")
                || path.contains("mine")
                || path.equals("item_30mm")
                || path.equals("item_7_62mm")
                || path.equals("item_12_7mm")
                || path.equals("item_40_mm")
                || path.equals("agm")
                || path.equals("aam");
    }

    private static String classifyAmmo(String path) {
        if (path.contains("grenade") || path.contains("c4") || path.contains("mine") || path.contains("flare") || path.contains("smoke")) {
            return "EXPLOSIVES";
        }
        if (path.contains("missile") || path.contains("rocket") || path.startsWith("gmlrs") || path.equals("agm") || path.equals("aam")) {
            return "MISSILES";
        }
        if (path.contains("shell") || path.equals("item_30mm") || path.equals("item_40_mm")) {
            return "SHELLS";
        }
        return "BULLETS";
    }

    private static int determineAmmoBatch(String path, String sub) {
        if (path.contains("ammo_box")) {
            return 1;
        }
        return switch (sub) {
            case "BULLETS" -> 16;
            case "SHELLS" -> 4;
            case "MISSILES" -> 2;
            case "EXPLOSIVES" -> 4;
            default -> 8;
        };
    }

    private static long determineAmmoCost(String path, String sub) {
        if (path.equals("ammo_box")) {
            return 28L;
        }
        if (path.contains("ammo_box")) {
            return 18L;
        }
        if (path.contains("extra_large")) {
            return 45L;
        }
        if (path.contains("large_") || path.contains("javelin") || path.startsWith("gmlrs")) {
            return 32L;
        }
        return switch (sub) {
            case "BULLETS" -> 6L;
            case "SHELLS" -> 16L;
            case "MISSILES" -> 24L;
            case "EXPLOSIVES" -> 14L;
            default -> 10L;
        };
    }

    private static int determineAmmoSeconds(String sub) {
        return switch (sub) {
            case "BULLETS" -> 4;
            case "SHELLS" -> 8;
            case "MISSILES" -> 12;
            case "EXPLOSIVES" -> 6;
            default -> 5;
        };
    }

    private static void scanVehicles(List<CatalogEntry> groundOut, List<CatalogEntry> heliOut) {
        if (mVehicleDataGetDefault == null || mDefaultDataGetType == null) {
            return;
        }
        for (Map.Entry<net.minecraft.resources.ResourceKey<EntityType<?>>, EntityType<?>> entry : ForgeRegistries.ENTITY_TYPES.getEntries()) {
            ResourceLocation id = entry.getKey().location();
            String path = id.getPath().toLowerCase(Locale.ROOT);
            if (EXCLUDED_VEHICLE_PATHS.contains(path)) {
                continue;
            }
            EntityType<?> entityType = entry.getValue();
            try {
                Object defaultData = mVehicleDataGetDefault.invoke(null, entityType);
                if (defaultData == null) {
                    continue;
                }
                if (fIsDefaultData != null && fIsDefaultData.getBoolean(defaultData)) {
                    continue;
                }
                Object typeObj = mDefaultDataGetType.invoke(defaultData);
                if (typeObj == null) {
                    continue;
                }
                String vType = typeObj.toString().toUpperCase(Locale.ROOT);

                float maxHp = mDefaultDataGetMaxHealth != null ? ((Number) mDefaultDataGetMaxHealth.invoke(defaultData)).floatValue() : 100f;
                int maxEnergy = mDefaultDataGetMaxEnergy != null ? ((Number) mDefaultDataGetMaxEnergy.invoke(defaultData)).intValue() : 0;
                int seats = 1;
                if (mDefaultDataSeats != null) {
                    Object seatList = mDefaultDataSeats.invoke(defaultData);
                    if (seatList instanceof Collection<?> col && !col.isEmpty()) {
                        seats = col.size();
                    }
                }
                Component displayName = entityType.getDescription();

                if ("HELICOPTER".equals(vType)) {
                    long cost = Math.max(450L, Math.round(700L + maxHp * 0.8D));
                    int seconds = Math.max(60, Math.min(240, 90 + Math.round(maxHp / 10f)));
                    heliOut.add(new CatalogEntry(
                            FactoryKind.HELICOPTER,
                            id,
                            id.getNamespace(),
                            "HELICOPTER",
                            displayName,
                            1,
                            cost,
                            seconds,
                            maxHp,
                            maxEnergy,
                            seats,
                            true
                    ));
                } else if (isGroundCombatType(vType)) {
                    long cost = determineGroundCost(vType, maxHp);
                    int seconds = determineGroundSeconds(vType, maxHp);
                    groundOut.add(new CatalogEntry(
                            FactoryKind.GROUND_VEHICLE,
                            id,
                            id.getNamespace(),
                            vType,
                            displayName,
                            1,
                            cost,
                            seconds,
                            maxHp,
                            maxEnergy,
                            seats,
                            true
                    ));
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static boolean isGroundCombatType(String vType) {
        return switch (vType) {
            case "TANK", "APC", "AA", "CAR", "ARTILLERY", "DEFENSE" -> true;
            default -> false; // Explicitly excludes AIRPLANE, AIRSHIP, BOAT, DRONE, SPECIAL, EMPTY
        };
    }

    private static long determineGroundCost(String vType, float maxHp) {
        long base = switch (vType) {
            case "CAR" -> 110L;
            case "DEFENSE" -> 140L;
            case "AA" -> 300L;
            case "APC" -> 320L;
            case "ARTILLERY" -> 420L;
            case "TANK" -> 550L;
            default -> 250L;
        };
        return base + Math.round(Math.min(400f, maxHp * 0.25f));
    }

    private static int determineGroundSeconds(String vType, float maxHp) {
        int base = switch (vType) {
            case "CAR" -> 25;
            case "DEFENSE" -> 30;
            case "AA" -> 55;
            case "APC" -> 65;
            case "ARTILLERY" -> 80;
            case "TANK" -> 105;
            default -> 45;
        };
        return Math.max(15, Math.min(200, base + Math.round(maxHp / 25f)));
    }

    private static int modOrder(String ns) {
        return switch (ns) {
            case "superbwarfare" -> 0;
            case "fcp" -> 1;
            case "vvp" -> 2;
            case "mvp" -> 3;
            default -> 4;
        };
    }

    private static void initReflection() {
        if (sbwReflectionInit) {
            return;
        }
        sbwReflectionInit = true;
        if (!isSuperbWarfareLoaded()) {
            return;
        }
        try {
            Class<?> cVehicleData = Class.forName("com.atsuishio.superbwarfare.data.vehicle.VehicleData");
            mVehicleDataGetDefault = cVehicleData.getMethod("getDefault", EntityType.class);

            Class<?> cDefaultVehicleData = Class.forName("com.atsuishio.superbwarfare.data.vehicle.DefaultVehicleData");
            mDefaultDataGetType = cDefaultVehicleData.getMethod("getType");
            mDefaultDataGetMaxHealth = cDefaultVehicleData.getMethod("getMaxHealth");
            mDefaultDataGetMaxEnergy = cDefaultVehicleData.getMethod("getMaxEnergy");
            mDefaultDataSeats = cDefaultVehicleData.getMethod("seats");
            fIsDefaultData = cDefaultVehicleData.getField("isDefaultData");

            Class<?> cContainerBlockItem = Class.forName("com.atsuishio.superbwarfare.item.container.ContainerBlockItem");
            mContainerCreateInstance = cContainerBlockItem.getMethod("createInstance", EntityType.class);

            cAmmoSupplierItem = Class.forName("com.atsuishio.superbwarfare.item.ammo.AmmoSupplierItem");
            cAmmoBoxItem = Class.forName("com.atsuishio.superbwarfare.item.ammo.AmmoBoxItem");

            try {
                Class<?> cRenderDistanceHelper = Class.forName("com.atsuishio.superbwarfare.tools.RenderDistanceHelper");
                mMarkGuiRenderTimestamp = cRenderDistanceHelper.getMethod("markGuiRenderTimestamp");
            } catch (Throwable ignored) {
            }
        } catch (Throwable t) {
            PolitMod.LOGGER.error("Failed to initialize Superb Warfare reflection hooks: {}", t.toString());
        }
    }
}
