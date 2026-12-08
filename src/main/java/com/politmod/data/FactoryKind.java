package com.politmod.data;

import com.politmod.config.PolitConfig;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Military production factories unlocked and operated by a nation.
 */
public enum FactoryKind {
    AMMO("ammo", "politmod.gui.factory.ammo", "politmod.gui.factory.ammo.desc", 0xFFF59E0B),
    GROUND_VEHICLE("ground_vehicle", "politmod.gui.factory.ground", "politmod.gui.factory.ground.desc", 0xFFEF4444),
    HELICOPTER("helicopter", "politmod.gui.factory.helicopter", "politmod.gui.factory.helicopter.desc", 0xFF38BDF8);

    private final String id;
    private final String translationKey;
    private final String descKey;
    private final int accentColor;

    FactoryKind(String id, String translationKey, String descKey, int accentColor) {
        this.id = id;
        this.translationKey = translationKey;
        this.descKey = descKey;
        this.accentColor = accentColor;
    }

    public String getId() {
        return id;
    }

    public String getTranslationKey() {
        return translationKey;
    }

    public String getDescKey() {
        return descKey;
    }

    public int getAccentColor() {
        return accentColor;
    }

    public long getBuildCost() {
        return switch (this) {
            case AMMO -> PolitConfig.AMMO_FACTORY_BUILD_COST.get();
            case GROUND_VEHICLE -> PolitConfig.GROUND_FACTORY_BUILD_COST.get();
            case HELICOPTER -> PolitConfig.HELI_FACTORY_BUILD_COST.get();
        };
    }

    public Map<CityResource, Integer> getResourceCost() {
        Map<CityResource, Integer> raw = new LinkedHashMap<>();
        switch (this) {
            case AMMO -> {
                raw.put(CityResource.IRON_INGOT, 10);
                raw.put(CityResource.COPPER_INGOT, 12);
                raw.put(CityResource.GUNPOWDER, 8);
            }
            case GROUND_VEHICLE -> {
                raw.put(CityResource.IRON_INGOT, 24);
                raw.put(CityResource.COPPER_INGOT, 12);
                raw.put(CityResource.REDSTONE, 8);
                raw.put(CityResource.COAL, 16);
            }
            case HELICOPTER -> {
                raw.put(CityResource.IRON_INGOT, 32);
                raw.put(CityResource.COPPER_INGOT, 16);
                raw.put(CityResource.GOLD_INGOT, 10);
                raw.put(CityResource.REDSTONE, 12);
            }
        }
        return ResourceProducer.filterAvailable(raw);
    }

    public static FactoryKind fromName(String value) {
        if (value == null) {
            return AMMO;
        }
        for (FactoryKind kind : values()) {
            if (kind.name().equalsIgnoreCase(value) || kind.id.equalsIgnoreCase(value)) {
                return kind;
            }
        }
        return AMMO;
    }
}
