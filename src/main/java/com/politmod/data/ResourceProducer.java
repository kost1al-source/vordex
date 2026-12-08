package com.politmod.data;

import com.politmod.config.PolitConfig;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Resource mines and basic industrial factories operating once per configured day cycle,
 * depositing output directly into the City Warehouse.
 */
public enum ResourceProducer {
    IRON_MINE(CityResource.RAW_IRON, "iron_mine", "politmod.gui.prod.iron_mine", 90L, 24, 0xFFD8AF93),
    COPPER_MINE(CityResource.RAW_COPPER, "copper_mine", "politmod.gui.prod.copper_mine", 80L, 32, 0xFFE07C53),
    COAL_MINE(CityResource.COAL, "coal_mine", "politmod.gui.prod.coal_mine", 70L, 32, 0xFF64748B),
    GOLD_MINE(CityResource.RAW_GOLD, "gold_mine", "politmod.gui.prod.gold_mine", 140L, 12, 0xFFFACC15),
    GUNPOWDER_PLANT(CityResource.GUNPOWDER, "gunpowder_plant", "politmod.gui.prod.gunpowder_plant", 120L, 24, 0xFF9CA3AF),
    REDSTONE_MINE(CityResource.REDSTONE, "redstone_mine", "politmod.gui.prod.redstone_mine", 110L, 20, 0xFFEF4444),
    SILVER_MINE(CityResource.RAW_SILVER, "silver_mine", "politmod.gui.prod.silver_mine", 130L, 16, 0xFFE5E7EB),
    GALENA_MINE(CityResource.GALENA, "galena_mine", "politmod.gui.prod.galena_mine", 130L, 20, 0xFF94A3B8),
    SCHEELITE_MINE(CityResource.SCHEELITE, "scheelite_mine", "politmod.gui.prod.scheelite_mine", 180L, 10, 0xFF38BDF8),
    STEEL_MILL(CityResource.STEEL_INGOT, "steel_mill", "politmod.gui.prod.steel_mill", 170L, 14, 0xFFCBD5E1);

    public static final int MAX_LEVEL = 3;

    private final CityResource output;
    private final String id;
    private final String titleKey;
    private final long baseCoinCost;
    private final int baseDailyAmount;
    private final int accentColor;

    ResourceProducer(CityResource output, String id, String titleKey, long baseCoinCost, int baseDailyAmount, int accentColor) {
        this.output = output;
        this.id = id;
        this.titleKey = titleKey;
        this.baseCoinCost = baseCoinCost;
        this.baseDailyAmount = baseDailyAmount;
        this.accentColor = accentColor;
    }

    public CityResource getOutput() {
        return output;
    }

    public String getId() {
        return id;
    }

    public String getTitleKey() {
        return titleKey;
    }

    public int getAccentColor() {
        return accentColor;
    }

    public boolean isAvailable() {
        return output.isAvailable();
    }

    public int getDailyAmount(int level) {
        if (level <= 0) {
            return 0;
        }
        return switch (level) {
            case 1 -> baseDailyAmount;
            case 2 -> baseDailyAmount * 2;
            default -> baseDailyAmount * 4;
        };
    }

    public long getCoinCostForNextLevel(int currentLevel) {
        int next = currentLevel + 1;
        if (next > MAX_LEVEL) {
            return 0L;
        }
        double mult = switch (next) {
            case 1 -> 1.0D;
            case 2 -> 2.0D;
            default -> 3.5D;
        };
        double cfgMul = Math.max(0.1D, PolitConfig.PRODUCER_COST_MULTIPLIER.get());
        return Math.round(baseCoinCost * mult * cfgMul);
    }

    public Map<CityResource, Integer> getResourceCostForNextLevel(int currentLevel) {
        int next = currentLevel + 1;
        if (next > MAX_LEVEL) {
            return Collections.emptyMap();
        }
        int scale = switch (next) {
            case 1 -> 1;
            case 2 -> 2;
            default -> 4;
        };
        Map<CityResource, Integer> req = new LinkedHashMap<>();
        switch (this) {
            case COAL_MINE -> req.put(CityResource.IRON_INGOT, 4 * scale);
            case COPPER_MINE -> {
                req.put(CityResource.IRON_INGOT, 4 * scale);
                req.put(CityResource.COAL, 6 * scale);
            }
            case IRON_MINE -> {
                req.put(CityResource.COPPER_INGOT, 6 * scale);
                req.put(CityResource.COAL, 8 * scale);
            }
            case GOLD_MINE -> {
                req.put(CityResource.IRON_INGOT, 10 * scale);
                req.put(CityResource.COAL, 10 * scale);
            }
            case GUNPOWDER_PLANT -> {
                req.put(CityResource.COAL, 12 * scale);
                req.put(CityResource.COPPER_INGOT, 8 * scale);
            }
            case REDSTONE_MINE -> {
                req.put(CityResource.IRON_INGOT, 8 * scale);
                req.put(CityResource.COPPER_INGOT, 8 * scale);
            }
            case SILVER_MINE, GALENA_MINE -> {
                req.put(CityResource.IRON_INGOT, 10 * scale);
                req.put(CityResource.COAL, 12 * scale);
            }
            case SCHEELITE_MINE -> {
                req.put(CityResource.IRON_INGOT, 14 * scale);
                req.put(CityResource.GOLD_INGOT, 6 * scale);
            }
            case STEEL_MILL -> {
                req.put(CityResource.IRON_INGOT, 16 * scale);
                req.put(CityResource.COAL, 16 * scale);
            }
        }
        return filterAvailable(req);
    }

    public static Map<CityResource, Integer> filterAvailable(Map<CityResource, Integer> raw) {
        Map<CityResource, Integer> clean = new LinkedHashMap<>();
        for (Map.Entry<CityResource, Integer> e : raw.entrySet()) {
            if (e.getKey().isAvailable() && e.getValue() > 0) {
                clean.put(e.getKey(), e.getValue());
            }
        }
        return clean;
    }

    public static ResourceProducer fromName(String raw) {
        if (raw == null) {
            return IRON_MINE;
        }
        for (ResourceProducer p : values()) {
            if (p.name().equalsIgnoreCase(raw) || p.id.equalsIgnoreCase(raw)) {
                return p;
            }
        }
        return IRON_MINE;
    }
}
