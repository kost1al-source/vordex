package com.politmod.data;

import com.politmod.config.PolitConfig;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Upgradeable civilian and economy nation buildings managed in the Buildings tab.
 */
public enum NationBuilding {
    // Civilian branch (category 1)
    TOWN_HALL(
            Category.CIVILIAN,
            "town_hall",
            "politmod.gui.building.town_hall",
            "politmod.gui.building.town_hall.desc",
            0xFF3B82F6,
            3
    ),
    HOUSING(
            Category.CIVILIAN,
            "housing",
            "politmod.gui.building.housing",
            "politmod.gui.building.housing.desc",
            0xFF60A5FA,
            3
    ),
    DEFENSE_HQ(
            Category.CIVILIAN,
            "defense_hq",
            "politmod.gui.building.defense_hq",
            "politmod.gui.building.defense_hq.desc",
            0xFF38BDF8,
            3
    ),

    // Economy branch (category 2)
    TAX_OFFICE(
            Category.ECONOMY,
            "tax_office",
            "politmod.gui.building.tax_office",
            "politmod.gui.building.tax_office.desc",
            0xFFE5B84B,
            3
    ),
    TRADE_EXCHANGE(
            Category.ECONOMY,
            "trade_exchange",
            "politmod.gui.building.trade_exchange",
            "politmod.gui.building.trade_exchange.desc",
            0xFFF59E0B,
            3
    ),
    STATE_BANK(
            Category.ECONOMY,
            "state_bank",
            "politmod.gui.building.state_bank",
            "politmod.gui.building.state_bank.desc",
            0xFF22C55E,
            3
    ),
    MINT(
            Category.ECONOMY,
            "mint",
            "politmod.gui.building.mint",
            "politmod.gui.building.mint.desc",
            0xFFFACC15,
            3
    ),
    EXPORT_HUB(
            Category.ECONOMY,
            "export_hub",
            "politmod.gui.building.export_hub",
            "politmod.gui.building.export_hub.desc",
            0xFF10B981,
            3
    );

    public enum Category {
        CIVILIAN,
        ECONOMY
    }

    private final Category category;
    private final String id;
    private final String titleKey;
    private final String descKey;
    private final int accentColor;
    private final int maxLevel;

    NationBuilding(Category category, String id, String titleKey, String descKey, int accentColor, int maxLevel) {
        this.category = category;
        this.id = id;
        this.titleKey = titleKey;
        this.descKey = descKey;
        this.accentColor = accentColor;
        this.maxLevel = maxLevel;
    }

    public Category getCategory() {
        return category;
    }

    public String getId() {
        return id;
    }

    public String getTitleKey() {
        return titleKey;
    }

    public String getDescKey() {
        return descKey;
    }

    public int getAccentColor() {
        return accentColor;
    }

    public int getMaxLevel() {
        return maxLevel;
    }

    public long getCostForNextLevel(int currentLevel) {
        int next = currentLevel + 1;
        if (next > maxLevel) {
            return 0L;
        }
        long base = switch (this) {
            case TOWN_HALL -> PolitConfig.CIV_TOWN_HALL_BASE_COST.get();
            case HOUSING -> PolitConfig.CIV_HOUSING_BASE_COST.get();
            case DEFENSE_HQ -> PolitConfig.CIV_DEFENSE_HQ_BASE_COST.get();
            case TAX_OFFICE -> PolitConfig.ECO_TAX_OFFICE_BASE_COST.get();
            case TRADE_EXCHANGE -> PolitConfig.ECO_TRADE_EXCHANGE_BASE_COST.get();
            case STATE_BANK -> PolitConfig.ECO_STATE_BANK_BASE_COST.get();
            case MINT -> PolitConfig.ECO_MINT_BASE_COST.get();
            case EXPORT_HUB -> PolitConfig.ECO_EXPORT_HUB_BASE_COST.get();
        };
        // Level 1 = 1x, Level 2 = 2x, Level 3 = 3.5x
        return switch (next) {
            case 1 -> base;
            case 2 -> Math.round(base * 2.0D);
            default -> Math.round(base * 3.5D);
        };
    }

    public Map<CityResource, Integer> getResourceCostForNextLevel(int currentLevel) {
        int next = currentLevel + 1;
        if (next > maxLevel) {
            return Collections.emptyMap();
        }
        int scale = switch (next) {
            case 1 -> 1;
            case 2 -> 2;
            default -> 4;
        };
        Map<CityResource, Integer> raw = new LinkedHashMap<>();
        switch (this) {
            case TOWN_HALL -> {
                raw.put(CityResource.IRON_INGOT, 10 * scale);
                raw.put(CityResource.COAL, 12 * scale);
            }
            case HOUSING -> {
                raw.put(CityResource.COPPER_INGOT, 10 * scale);
                raw.put(CityResource.IRON_INGOT, 6 * scale);
            }
            case DEFENSE_HQ -> {
                raw.put(CityResource.IRON_INGOT, 12 * scale);
                raw.put(CityResource.REDSTONE, 8 * scale);
                raw.put(CityResource.LEAD_INGOT, 6 * scale);
            }
            case TAX_OFFICE -> {
                raw.put(CityResource.GOLD_INGOT, 4 * scale);
                raw.put(CityResource.IRON_INGOT, 8 * scale);
            }
            case TRADE_EXCHANGE -> {
                raw.put(CityResource.COPPER_INGOT, 12 * scale);
                raw.put(CityResource.GOLD_INGOT, 5 * scale);
            }
            case STATE_BANK -> {
                raw.put(CityResource.GOLD_INGOT, 8 * scale);
                raw.put(CityResource.REDSTONE, 8 * scale);
                raw.put(CityResource.SILVER_INGOT, 6 * scale);
            }
            case MINT -> {
                raw.put(CityResource.GOLD_INGOT, 6 * scale);
                raw.put(CityResource.COPPER_INGOT, 10 * scale);
            }
            case EXPORT_HUB -> {
                raw.put(CityResource.IRON_INGOT, 12 * scale);
                raw.put(CityResource.GOLD_INGOT, 6 * scale);
                raw.put(CityResource.REDSTONE, 6 * scale);
            }
        }
        return ResourceProducer.filterAvailable(raw);
    }

    public static NationBuilding[] forCategory(Category category) {
        if (category == Category.CIVILIAN) {
            return new NationBuilding[]{TOWN_HALL, HOUSING, DEFENSE_HQ};
        }
        return new NationBuilding[]{MINT, TAX_OFFICE, TRADE_EXCHANGE, STATE_BANK, EXPORT_HUB};
    }

    public static NationBuilding fromName(String raw) {
        if (raw == null) {
            return TOWN_HALL;
        }
        for (NationBuilding b : values()) {
            if (b.name().equalsIgnoreCase(raw) || b.id.equalsIgnoreCase(raw)) {
                return b;
            }
        }
        return TOWN_HALL;
    }
}
