package com.politmod.data;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;

/**
 * Standardized city warehouse resources (raw ores, processed ingots, and industrial basics)
 * bridging vanilla items and Superb Warfare metallurgy.
 */
public enum CityResource {
    // Raw Ores (mined by Mines -> smelted by Smelters)
    RAW_IRON("minecraft:raw_iron", "politmod.res.raw_iron", true, "IRON_INGOT", 1L, 0xFFD8AF93),
    RAW_COPPER("minecraft:raw_copper", "politmod.res.raw_copper", true, "COPPER_INGOT", 1L, 0xFFE07C53),
    RAW_GOLD("minecraft:raw_gold", "politmod.res.raw_gold", true, "GOLD_INGOT", 2L, 0xFFFACC15),
    RAW_SILVER("superbwarfare:raw_silver", "politmod.res.raw_silver", true, "SILVER_INGOT", 2L, 0xFFD1D5DB),
    GALENA("superbwarfare:galena", "politmod.res.galena", true, "LEAD_INGOT", 2L, 0xFF64748B),
    SCHEELITE("superbwarfare:scheelite", "politmod.res.scheelite", true, "TUNGSTEN_INGOT", 3L, 0xFF38BDF8),

    // Smelted Ingots
    IRON_INGOT("minecraft:iron_ingot", "politmod.res.iron_ingot", false, null, 3L, 0xFFE2E8F0),
    COPPER_INGOT("minecraft:copper_ingot", "politmod.res.copper_ingot", false, null, 2L, 0xFFEA580C),
    GOLD_INGOT("minecraft:gold_ingot", "politmod.res.gold_ingot", false, null, 5L, 0xFFFBBF24),
    SILVER_INGOT("superbwarfare:silver_ingot", "politmod.res.silver_ingot", false, null, 4L, 0xFFE5E7EB),
    LEAD_INGOT("superbwarfare:lead_ingot", "politmod.res.lead_ingot", false, null, 4L, 0xFF94A3B8),
    TUNGSTEN_INGOT("superbwarfare:tungsten_ingot", "politmod.res.tungsten_ingot", false, null, 7L, 0xFF0EA5E9),

    // Basic Industrial Resources
    COAL("minecraft:coal", "politmod.res.coal", false, null, 1L, 0xFF475569),
    GUNPOWDER("minecraft:gunpowder", "politmod.res.gunpowder", false, null, 3L, 0xFF9CA3AF),
    REDSTONE("minecraft:redstone", "politmod.res.redstone", false, null, 3L, 0xFFEF4444),
    STEEL_INGOT("superbwarfare:steel_ingot", "politmod.res.steel_ingot", false, null, 5L, 0xFFCBD5E1);

    private final ResourceLocation itemId;
    private final String translationKey;
    private final boolean rawOre;
    @Nullable
    private final String smeltsIntoName;
    private final long sellPriceEach;
    private final int color;

    CityResource(String itemId, String translationKey, boolean rawOre, @Nullable String smeltsIntoName, long sellPriceEach, int color) {
        this.itemId = ResourceLocation.tryParse(itemId);
        this.translationKey = translationKey;
        this.rawOre = rawOre;
        this.smeltsIntoName = smeltsIntoName;
        this.sellPriceEach = sellPriceEach;
        this.color = color;
    }

    public ResourceLocation getItemId() {
        return itemId;
    }

    public String getTranslationKey() {
        return translationKey;
    }

    public Component getDisplayName() {
        Item item = getItem();
        if (item != Items.AIR) {
            return new ItemStack(item).getHoverName();
        }
        return Component.translatable(translationKey);
    }

    public boolean isRawOre() {
        return rawOre;
    }

    @Nullable
    public CityResource getSmeltsInto() {
        if (smeltsIntoName == null) {
            return null;
        }
        try {
            return CityResource.valueOf(smeltsIntoName);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public long getSellPriceEach() {
        return sellPriceEach;
    }

    public int getColor() {
        return color;
    }

    public Item getItem() {
        if (itemId == null) {
            return Items.AIR;
        }
        Item item = ForgeRegistries.ITEMS.getValue(itemId);
        return item == null ? Items.AIR : item;
    }

    public boolean isAvailable() {
        return getItem() != Items.AIR;
    }

    public static CityResource fromName(String raw) {
        if (raw == null) {
            return IRON_INGOT;
        }
        for (CityResource r : values()) {
            if (r.name().equalsIgnoreCase(raw)) {
                return r;
            }
        }
        return IRON_INGOT;
    }
}
