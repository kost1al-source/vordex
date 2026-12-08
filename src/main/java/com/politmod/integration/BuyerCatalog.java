package com.politmod.integration;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

/**
 * Каталог скупщика: ресурсы из ваниллы и модов, которые можно продавать за PolitCoins.
 */
public final class BuyerCatalog {
    public record BuyerEntry(ResourceLocation itemId, int basePrice, String category) {}

    public record ResolvedEntry(ResourceLocation itemId, Item item, int basePrice, String category) {}

    private static final List<BuyerEntry> ENTRIES = List.of(
            // Ванильные ресурсы
            new BuyerEntry(new ResourceLocation("minecraft", "coal"), 4, "ore"),
            new BuyerEntry(new ResourceLocation("minecraft", "raw_copper"), 5, "ore"),
            new BuyerEntry(new ResourceLocation("minecraft", "copper_ingot"), 7, "ingot"),
            new BuyerEntry(new ResourceLocation("minecraft", "raw_iron"), 8, "ore"),
            new BuyerEntry(new ResourceLocation("minecraft", "iron_ingot"), 12, "ingot"),
            new BuyerEntry(new ResourceLocation("minecraft", "redstone"), 6, "dust"),
            new BuyerEntry(new ResourceLocation("minecraft", "lapis_lazuli"), 8, "gem"),
            new BuyerEntry(new ResourceLocation("minecraft", "raw_gold"), 14, "ore"),
            new BuyerEntry(new ResourceLocation("minecraft", "gold_ingot"), 20, "ingot"),
            new BuyerEntry(new ResourceLocation("minecraft", "quartz"), 9, "gem"),
            new BuyerEntry(new ResourceLocation("minecraft", "gunpowder"), 10, "resource"),
            new BuyerEntry(new ResourceLocation("minecraft", "diamond"), 65, "gem"),
            new BuyerEntry(new ResourceLocation("minecraft", "emerald"), 55, "gem"),
            new BuyerEntry(new ResourceLocation("minecraft", "netherite_scrap"), 140, "rare"),

            // Create / Create Nuclear / New Age
            new BuyerEntry(new ResourceLocation("create", "raw_zinc"), 9, "ore"),
            new BuyerEntry(new ResourceLocation("create", "zinc_ingot"), 14, "ingot"),
            new BuyerEntry(new ResourceLocation("create", "brass_ingot"), 24, "ingot"),
            new BuyerEntry(new ResourceLocation("createnuclear", "raw_uranium"), 45, "nuclear"),
            new BuyerEntry(new ResourceLocation("createnuclear", "uranium_rod"), 90, "nuclear"),
            new BuyerEntry(new ResourceLocation("create_new_age", "thorium"), 40, "nuclear"),

            // Superb Warfare
            new BuyerEntry(new ResourceLocation("superbwarfare", "raw_silver"), 16, "ore"),
            new BuyerEntry(new ResourceLocation("superbwarfare", "silver_ingot"), 24, "ingot"),
            new BuyerEntry(new ResourceLocation("superbwarfare", "galena"), 14, "ore"),
            new BuyerEntry(new ResourceLocation("superbwarfare", "lead_ingot"), 20, "ingot"),
            new BuyerEntry(new ResourceLocation("superbwarfare", "scheelite"), 22, "ore"),
            new BuyerEntry(new ResourceLocation("superbwarfare", "tungsten_ingot"), 34, "ingot"),
            new BuyerEntry(new ResourceLocation("superbwarfare", "steel_ingot"), 28, "ingot")
    );

    private BuyerCatalog() {
    }

    public static List<ResolvedEntry> getAvailableEntries() {
        List<ResolvedEntry> resolved = new ArrayList<>();
        for (BuyerEntry entry : ENTRIES) {
            Item item = ForgeRegistries.ITEMS.getValue(entry.itemId());
            if (item != null && item != Items.AIR) {
                resolved.add(new ResolvedEntry(entry.itemId(), item, entry.basePrice(), entry.category()));
            }
        }
        return resolved;
    }

    public static ResolvedEntry findAvailableEntry(ResourceLocation itemId) {
        if (itemId == null) {
            return null;
        }
        for (ResolvedEntry entry : getAvailableEntries()) {
            if (entry.itemId().equals(itemId)) {
                return entry;
            }
        }
        return null;
    }

    public static int getDailyBonusIndex(long worldDay) {
        List<ResolvedEntry> available = getAvailableEntries();
        if (available.isEmpty()) {
            return -1;
        }
        return (int) Math.floorMod(worldDay, available.size());
    }

    public static int computeUnitPrice(int basePrice, boolean isBonus) {
        return isBonus ? Math.max(1, (int) Math.round(basePrice * 1.5)) : basePrice;
    }
}
