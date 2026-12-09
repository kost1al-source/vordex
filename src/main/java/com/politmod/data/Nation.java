package com.politmod.data;

import com.politmod.config.PolitConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Represents a player-created nation with members, roles, claimed chunks, and military factories.
 */
public final class Nation {
    public static final class ProductionOrder {
        private final UUID orderId;
        private final FactoryKind factory;
        private final String entryId;
        private final String displayName;
        private final int outputCount;
        private final long coinCost;
        private final boolean paidFromTreasury;
        private final UUID orderedBy;
        private final String orderedByName;
        private final int totalTicks;
        private int progressTicks;
        private final boolean isVehicle;

        public ProductionOrder(
                UUID orderId,
                FactoryKind factory,
                String entryId,
                String displayName,
                int outputCount,
                long coinCost,
                boolean paidFromTreasury,
                UUID orderedBy,
                String orderedByName,
                int totalTicks,
                int progressTicks,
                boolean isVehicle
        ) {
            this.orderId = orderId;
            this.factory = factory;
            this.entryId = entryId;
            this.displayName = displayName;
            this.outputCount = outputCount;
            this.coinCost = coinCost;
            this.paidFromTreasury = paidFromTreasury;
            this.orderedBy = orderedBy;
            this.orderedByName = orderedByName;
            this.totalTicks = Math.max(20, totalTicks);
            this.progressTicks = Math.max(0, progressTicks);
            this.isVehicle = isVehicle;
        }

        public UUID getOrderId() { return orderId; }
        public FactoryKind getFactory() { return factory; }
        public String getEntryId() { return entryId; }
        public String getDisplayName() { return displayName; }
        public int getOutputCount() { return outputCount; }
        public long getCoinCost() { return coinCost; }
        public boolean isPaidFromTreasury() { return paidFromTreasury; }
        public UUID getOrderedBy() { return orderedBy; }
        public String getOrderedByName() { return orderedByName; }
        public int getTotalTicks() { return totalTicks; }
        public int getProgressTicks() { return progressTicks; }
        public boolean isVehicle() { return isVehicle; }

        public void advance(int ticks) {
            this.progressTicks = Math.min(this.totalTicks, this.progressTicks + ticks);
        }

        public boolean isDone() {
            return this.progressTicks >= this.totalTicks;
        }

        public CompoundTag toNbt() {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("OrderId", orderId);
            tag.putString("Factory", factory.name());
            tag.putString("EntryId", entryId);
            tag.putString("DisplayName", displayName);
            tag.putInt("OutputCount", outputCount);
            tag.putLong("CoinCost", coinCost);
            tag.putBoolean("PaidFromTreasury", paidFromTreasury);
            tag.putUUID("OrderedBy", orderedBy);
            tag.putString("OrderedByName", orderedByName);
            tag.putInt("TotalTicks", totalTicks);
            tag.putInt("ProgressTicks", progressTicks);
            tag.putBoolean("IsVehicle", isVehicle);
            return tag;
        }

        public static ProductionOrder fromNbt(CompoundTag tag) {
            return new ProductionOrder(
                    tag.getUUID("OrderId"),
                    FactoryKind.fromName(tag.getString("Factory")),
                    tag.getString("EntryId"),
                    tag.getString("DisplayName"),
                    Math.max(1, tag.getInt("OutputCount")),
                    Math.max(0L, tag.getLong("CoinCost")),
                    tag.getBoolean("PaidFromTreasury"),
                    tag.getUUID("OrderedBy"),
                    tag.getString("OrderedByName"),
                    Math.max(20, tag.getInt("TotalTicks")),
                    Math.max(0, tag.getInt("ProgressTicks")),
                    tag.getBoolean("IsVehicle")
            );
        }
    }

    public static final class FactoryStorageEntry {
        private final FactoryKind factory;
        private final String entryId;
        private final String displayName;
        private final boolean isVehicle;
        private int count;

        public FactoryStorageEntry(FactoryKind factory, String entryId, String displayName, boolean isVehicle, int count) {
            this.factory = factory;
            this.entryId = entryId;
            this.displayName = displayName;
            this.isVehicle = isVehicle;
            this.count = Math.max(0, count);
        }

        public FactoryKind getFactory() { return factory; }
        public String getEntryId() { return entryId; }
        public String getDisplayName() { return displayName; }
        public boolean isVehicle() { return isVehicle; }
        public int getCount() { return count; }
        public void setCount(int count) { this.count = Math.max(0, count); }

        public CompoundTag toNbt() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Factory", factory.name());
            tag.putString("EntryId", entryId);
            tag.putString("DisplayName", displayName);
            tag.putBoolean("IsVehicle", isVehicle);
            tag.putInt("Count", count);
            return tag;
        }

        public static FactoryStorageEntry fromNbt(CompoundTag tag) {
            return new FactoryStorageEntry(
                    FactoryKind.fromName(tag.getString("Factory")),
                    tag.getString("EntryId"),
                    tag.getString("DisplayName"),
                    tag.getBoolean("IsVehicle"),
                    tag.getInt("Count")
            );
        }
    }

    public static final int MAX_FLAG_BYTES = 8192;

    private final UUID id;
    private String name;
    private String tag;
    private int color;
    private byte[] flagPng = new byte[0];
    private UUID leaderId;

    public ClaimKey getCapitalKey() {
        return capitalKey;
    }

    public void setCapitalKey(ClaimKey capitalKey) {
        this.capitalKey = capitalKey;
    }
    private long treasury;
    private final Map<UUID, NationRole> members = new LinkedHashMap<>();
    private final Map<UUID, String> memberNames = new LinkedHashMap<>();
    private final Set<ClaimKey> claims = new LinkedHashSet<>();
    private ClaimKey capitalKey;
    private final EnumSet<FactoryKind> builtFactories = EnumSet.noneOf(FactoryKind.class);
    private final EnumMap<NationBuilding, Integer> buildingLevels = new EnumMap<>(NationBuilding.class);
    private final EnumMap<CityResource, Integer> cityWarehouse = new EnumMap<>(CityResource.class);
    private final EnumMap<ResourceProducer, Integer> producerLevels = new EnumMap<>(ResourceProducer.class);
    private final List<Integer> smelterLevels = new ArrayList<>();
    private final List<ProductionOrder> productionOrders = new ArrayList<>();
    private final List<FactoryStorageEntry> factoryStorage = new ArrayList<>();
    private final long createdAtMillis;

    public Nation(UUID id, String name, String tag, int color, UUID leaderId, String leaderName, long createdAtMillis) {
        this.id = id;
        this.name = name;
        this.tag = tag;
        this.color = NationPalette.sanitize(color);
        this.leaderId = leaderId;
        this.createdAtMillis = createdAtMillis;
        this.members.put(leaderId, NationRole.LEADER);
        this.memberNames.put(leaderId, leaderName);
    }

    private Nation(UUID id, String name, String tag, int color, UUID leaderId, long createdAtMillis) {
        this.id = id;
        this.name = name;
        this.tag = tag;
        this.color = NationPalette.sanitize(color);
        this.leaderId = leaderId;
        this.createdAtMillis = createdAtMillis;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getTag() {
        return tag;
    }

    public void setTag(String tag) {
        this.tag = tag;
    }

    public int getColor() {
        return color;
    }

    public void setColor(int color) {
        this.color = NationPalette.sanitize(color);
    }

    public byte[] getFlagPng() {
        return flagPng;
    }

    public void setFlagPng(byte[] raw) {
        this.flagPng = sanitizeFlagPng(raw);
    }

    public static byte[] sanitizeFlagPng(byte[] raw) {
        if (raw == null || raw.length < 8 || raw.length > MAX_FLAG_BYTES) {
            return new byte[0];
        }
        // Verify PNG magic bytes: 89 50 4E 47 0D 0A 1A 0A
        if ((raw[0] & 0xFF) != 0x89 || raw[1] != 0x50 || raw[2] != 0x4E || raw[3] != 0x47
                || raw[4] != 0x0D || raw[5] != 0x0A || raw[6] != 0x1A || raw[7] != 0x0A) {
            return new byte[0];
        }
        return raw.clone();
    }

    public UUID getLeaderId() {
        return leaderId;
    }

    public long getCreatedAtMillis() {
        return createdAtMillis;
    }

    public long getTreasury() {
        return treasury;
    }

    public void setTreasury(long treasury) {
        this.treasury = Math.max(0L, treasury);
    }

    public void addTreasury(long amount) {
        if (amount > 0L) {
            this.treasury = Math.max(0L, this.treasury + amount);
        }
    }

    public boolean spendTreasury(long amount) {
        if (amount < 0L || this.treasury < amount) {
            return false;
        }
        this.treasury -= amount;
        return true;
    }

    public Map<UUID, NationRole> getMembers() {
        return Collections.unmodifiableMap(members);
    }

    public String getMemberName(UUID playerId) {
        return memberNames.getOrDefault(playerId, playerId.toString().substring(0, 8));
    }

    public void updateMemberName(UUID playerId, String name) {
        if (members.containsKey(playerId) && name != null && !name.isBlank()) {
            memberNames.put(playerId, name);
        }
    }

    public NationRole getRole(UUID playerId) {
        return members.get(playerId);
    }

    public boolean isMember(UUID playerId) {
        return members.containsKey(playerId);
    }

    public void addMember(UUID playerId, String playerName, NationRole role) {
        members.put(playerId, role);
        memberNames.put(playerId, playerName);
    }

    public void setRole(UUID playerId, NationRole role) {
        if (members.containsKey(playerId)) {
            members.put(playerId, role);
        }
    }

    public void removeMember(UUID playerId) {
        members.remove(playerId);
        memberNames.remove(playerId);
    }

    public Set<ClaimKey> getClaims() {
        return Collections.unmodifiableSet(claims);
    }

    public void addClaim(ClaimKey key) {
        claims.add(key);
    }

    public void removeClaim(ClaimKey key) {
        claims.remove(key);
    }

    public boolean hasAdjacentClaim(ClaimKey key) {
        return claims.contains(key.offset(1, 0))
                || claims.contains(key.offset(-1, 0))
                || claims.contains(key.offset(0, 1))
                || claims.contains(key.offset(0, -1));
    }

    public int getMaxClaims() {
        int townHallLvl = getBuildingLevel(NationBuilding.TOWN_HALL);
        int townHallBonus = switch (townHallLvl) {
            case 1 -> 10;
            case 2 -> 20;
            case 3 -> 35;
            default -> 0;
        };
        int housingLvl = getBuildingLevel(NationBuilding.HOUSING);
        int perMemberBonus = switch (housingLvl) {
            case 1 -> 2;
            case 2 -> 4;
            case 3 -> 7;
            default -> 0;
        };
        return PolitConfig.BASE_CLAIM_LIMIT.get()
                + townHallBonus
                + members.size() * (PolitConfig.CLAIMS_PER_MEMBER.get() + perMemberBonus);
    }

    public long getEffectiveClaimCost() {
        int lvl = getBuildingLevel(NationBuilding.TOWN_HALL);
        double mul = switch (lvl) {
            case 1 -> 0.85D;
            case 2 -> 0.70D;
            case 3 -> 0.50D;
            default -> 1.0D;
        };
        return Math.max(0L, Math.round(PolitConfig.CHUNK_CLAIM_COST.get() * mul));
    }

    public int getBuildingLevel(NationBuilding building) {
        return buildingLevels.getOrDefault(building, 0);
    }

    public void setBuildingLevel(NationBuilding building, int level) {
        int clamped = Math.max(0, Math.min(building.getMaxLevel(), level));
        if (clamped == 0) {
            buildingLevels.remove(building);
        } else {
            buildingLevels.put(building, clamped);
        }
    }

    public Map<NationBuilding, Integer> getBuildingLevels() {
        return Collections.unmodifiableMap(buildingLevels);
    }

    public double getFactorySpeedMultiplier() {
        return switch (getBuildingLevel(NationBuilding.DEFENSE_HQ)) {
            case 1 -> 1.15D;
            case 2 -> 1.30D;
            case 3 -> 1.50D;
            default -> 1.0D;
        };
    }

    public double getFactoryCostMultiplier() {
        return switch (getBuildingLevel(NationBuilding.TRADE_EXCHANGE)) {
            case 1 -> 0.92D;
            case 2 -> 0.84D;
            case 3 -> 0.75D;
            default -> 1.0D;
        };
    }

    public long computeCycleIncome(int onlineMembers) {
        long total = 0L;

        int taxLvl = getBuildingLevel(NationBuilding.TAX_OFFICE);
        if (taxLvl > 0) {
            long base = switch (taxLvl) {
                case 1 -> 15L;
                case 2 -> 35L;
                default -> 65L;
            };
            long claimBonus = Math.min(taxLvl * 40L, (long) claims.size() * taxLvl);
            total += base + claimBonus;
        }

        int tradeLvl = getBuildingLevel(NationBuilding.TRADE_EXCHANGE);
        if (tradeLvl > 0) {
            long perOnline = switch (tradeLvl) {
                case 1 -> 10L;
                case 2 -> 22L;
                default -> 40L;
            };
            total += Math.max(1, onlineMembers) * perOnline;
        }

        int bankLvl = getBuildingLevel(NationBuilding.STATE_BANK);
        if (bankLvl > 0) {
            double rate = switch (bankLvl) {
                case 1 -> 0.01D;
                case 2 -> 0.02D;
                default -> 0.03D;
            };
            long cap = switch (bankLvl) {
                case 1 -> 100L;
                case 2 -> 250L;
                default -> 500L;
            };
            long interest = Math.min(cap, Math.round(treasury * rate));
            total += Math.max(5L * bankLvl, interest);
        }

        int mintLvl = getBuildingLevel(NationBuilding.MINT);
        if (mintLvl > 0) {
            total += switch (mintLvl) {
                case 1 -> 35L;
                case 2 -> 80L;
                default -> 150L;
            };
        }

        int exportLvl = getBuildingLevel(NationBuilding.EXPORT_HUB);
        if (exportLvl > 0) {
            total += switch (exportLvl) {
                case 1 -> 25L;
                case 2 -> 55L;
                default -> 100L;
            };
        }

        return total;
    }

    public double getSellBonusMultiplier() {
        return switch (getBuildingLevel(NationBuilding.EXPORT_HUB)) {
            case 1 -> 1.25D;
            case 2 -> 1.50D;
            case 3 -> 1.80D;
            default -> 1.0D;
        };
    }

    public int getResourceAmount(CityResource resource) {
        return cityWarehouse.getOrDefault(resource, 0);
    }

    public void addResource(CityResource resource, int amount) {
        if (amount <= 0) {
            return;
        }
        long sum = (long) getResourceAmount(resource) + amount;
        cityWarehouse.put(resource, (int) Math.min(Integer.MAX_VALUE, sum));
    }

    public int takeResource(CityResource resource, int amount) {
        if (amount <= 0) {
            return 0;
        }
        int cur = getResourceAmount(resource);
        int taken = Math.min(cur, amount);
        int rem = cur - taken;
        if (rem <= 0) {
            cityWarehouse.remove(resource);
        } else {
            cityWarehouse.put(resource, rem);
        }
        return taken;
    }

    public Map<CityResource, Integer> getCityWarehouse() {
        return Collections.unmodifiableMap(cityWarehouse);
    }

    public int getProducerLevel(ResourceProducer producer) {
        return producerLevels.getOrDefault(producer, 0);
    }

    public void setProducerLevel(ResourceProducer producer, int level) {
        int clamped = Math.max(0, Math.min(ResourceProducer.MAX_LEVEL, level));
        if (clamped == 0) {
            producerLevels.remove(producer);
        } else {
            producerLevels.put(producer, clamped);
        }
    }

    public Map<ResourceProducer, Integer> getProducerLevels() {
        return Collections.unmodifiableMap(producerLevels);
    }

    public List<Integer> getSmelterLevels() {
        return Collections.unmodifiableList(smelterLevels);
    }

    public int getSmelterLevel(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= smelterLevels.size()) {
            return 0;
        }
        return smelterLevels.get(slotIndex);
    }

    public void setSmelterLevel(int slotIndex, int level) {
        int clamped = Math.max(1, Math.min(3, level));
        if (slotIndex >= smelterLevels.size()) {
            smelterLevels.add(clamped);
        } else {
            smelterLevels.set(slotIndex, clamped);
        }
    }

    public int getSmeltingBatchPerTick() {
        int total = 0;
        for (int lvl : smelterLevels) {
            total += switch (lvl) {
                case 1 -> 2;
                case 2 -> 5;
                default -> 10;
            };
        }
        return total;
    }

    public static long getSmelterCoinCost(int slotIndex, int currentLevel) {
        long base = PolitConfig.SMELTER_BASE_COST.get();
        double slotMult = slotIndex == 0 ? 1.0D : (slotIndex == 1 ? 1.6D : 2.4D);
        int targetLvl = currentLevel + 1;
        double lvlMult = targetLvl == 1 ? 1.0D : (targetLvl == 2 ? 2.0D : 3.5D);
        return Math.round(base * slotMult * lvlMult);
    }

    public static Map<CityResource, Integer> getSmelterResourceCost(int slotIndex, int currentLevel) {
        int targetLvl = currentLevel + 1;
        int mult = (slotIndex + 1) * targetLvl;
        Map<CityResource, Integer> req = new LinkedHashMap<>();
        req.put(CityResource.IRON_INGOT, 8 * mult);
        req.put(CityResource.COPPER_INGOT, 4 * mult);
        req.put(CityResource.COAL, 6 * mult);
        return ResourceProducer.filterAvailable(req);
    }

    public boolean hasFactory(FactoryKind factory) {
        return builtFactories.contains(factory);
    }

    public void buildFactory(FactoryKind factory) {
        builtFactories.add(factory);
    }

    public Set<FactoryKind> getBuiltFactories() {
        return Collections.unmodifiableSet(builtFactories);
    }

    public List<ProductionOrder> getProductionOrders() {
        return productionOrders;
    }

    public int countOrdersForFactory(FactoryKind factory) {
        int count = 0;
        for (ProductionOrder order : productionOrders) {
            if (order.getFactory() == factory) {
                count++;
            }
        }
        return count;
    }

    public List<FactoryStorageEntry> getFactoryStorage() {
        return factoryStorage;
    }

    public void addFactoryStorage(FactoryKind factory, String entryId, String displayName, boolean isVehicle, int count) {
        if (count <= 0) {
            return;
        }
        for (FactoryStorageEntry item : factoryStorage) {
            if (item.getFactory() == factory && item.getEntryId().equals(entryId)) {
                item.setCount(item.getCount() + count);
                return;
            }
        }
        factoryStorage.add(new FactoryStorageEntry(factory, entryId, displayName, isVehicle, count));
    }

    public int takeFactoryStorage(FactoryKind factory, String entryId, int requested) {
        if (requested <= 0) {
            return 0;
        }
        for (int i = 0; i < factoryStorage.size(); i++) {
            FactoryStorageEntry item = factoryStorage.get(i);
            if (item.getFactory() == factory && item.getEntryId().equals(entryId)) {
                int take = Math.min(requested, item.getCount());
                int rem = item.getCount() - take;
                if (rem <= 0) {
                    factoryStorage.remove(i);
                } else {
                    item.setCount(rem);
                }
                return take;
            }
        }
        return 0;
    }

    public CompoundTag toNbt() {
        CompoundTag root = new CompoundTag();
        root.putUUID("Id", id);
        root.putString("Name", name);
        root.putString("Tag", tag);
        root.putInt("Color", color);
        root.putUUID("LeaderId", leaderId);
        root.putLong("CreatedAt", createdAtMillis);
        root.putLong("Treasury", treasury);

        ListTag memberList = new ListTag();
        for (Map.Entry<UUID, NationRole> entry : members.entrySet()) {
            CompoundTag m = new CompoundTag();
            m.putUUID("PlayerId", entry.getKey());
            m.putString("Name", getMemberName(entry.getKey()));
            m.putString("Role", entry.getValue().name());
            memberList.add(m);
        }
        root.put("Members", memberList);

        ListTag claimList = new ListTag();
        for (ClaimKey claim : claims) {
            claimList.add(claim.toNbt());
        }
        root.put("Claims", claimList);

        ListTag factoryList = new ListTag();
        for (FactoryKind factory : builtFactories) {
            CompoundTag ft = new CompoundTag();
            ft.putString("Kind", factory.name());
            factoryList.add(ft);
        }
        root.put("BuiltFactories", factoryList);

        ListTag orderList = new ListTag();
        for (ProductionOrder order : productionOrders) {
            orderList.add(order.toNbt());
        }
        root.put("ProductionOrders", orderList);

        ListTag storageList = new ListTag();
        for (FactoryStorageEntry entry : factoryStorage) {
            if (entry.getCount() > 0) {
                storageList.add(entry.toNbt());
            }
        }
        root.put("FactoryStorage", storageList);

        CompoundTag bTag = new CompoundTag();
        for (Map.Entry<NationBuilding, Integer> e : buildingLevels.entrySet()) {
            if (e.getValue() > 0) {
                bTag.putInt(e.getKey().name(), e.getValue());
            }
        }
        root.put("BuildingLevels", bTag);

        CompoundTag wTag = new CompoundTag();
        for (Map.Entry<CityResource, Integer> e : cityWarehouse.entrySet()) {
            if (e.getValue() > 0) {
                wTag.putInt(e.getKey().name(), e.getValue());
            }
        }
        root.put("CityWarehouse", wTag);

        CompoundTag pTag = new CompoundTag();
        for (Map.Entry<ResourceProducer, Integer> e : producerLevels.entrySet()) {
            if (e.getValue() > 0) {
                pTag.putInt(e.getKey().name(), e.getValue());
            }
        }
        root.put("ProducerLevels", pTag);

        int[] smeltersArr = smelterLevels.stream().mapToInt(Integer::intValue).toArray();
        root.putIntArray("SmelterLevels", smeltersArr);
        if (flagPng.length > 0) {
            root.putByteArray("FlagPng", flagPng);
        }
        if (capitalKey != null) {
            root.put("Capital", capitalKey.toNbt());
        }

        return root;
    }

    public static Nation fromNbt(CompoundTag root) {
        Nation nation = new Nation(
                root.getUUID("Id"),
                root.getString("Name"),
                root.getString("Tag"),
                root.getInt("Color"),
                root.getUUID("LeaderId"),
                root.getLong("CreatedAt")
        );
        nation.setTreasury(root.getLong("Treasury"));

        ListTag memberList = root.getList("Members", Tag.TAG_COMPOUND);
        for (int i = 0; i < memberList.size(); i++) {
            CompoundTag m = memberList.getCompound(i);
            UUID pid = m.getUUID("PlayerId");
            String name = m.getString("Name");
            NationRole role = NationRole.fromName(m.getString("Role"));
            nation.members.put(pid, role);
            nation.memberNames.put(pid, name);
        }

        ListTag claimList = root.getList("Claims", Tag.TAG_COMPOUND);
        for (int i = 0; i < claimList.size(); i++) {
            nation.claims.add(ClaimKey.fromNbt(claimList.getCompound(i)));
        }
        if (root.contains("Capital", Tag.TAG_COMPOUND)) {
            nation.capitalKey = ClaimKey.fromNbt(root.getCompound("Capital"));
        } else if (!nation.claims.isEmpty()) {
            nation.capitalKey = nation.claims.iterator().next();
        }

        ListTag factoryList = root.getList("BuiltFactories", Tag.TAG_COMPOUND);
        for (int i = 0; i < factoryList.size(); i++) {
            nation.builtFactories.add(FactoryKind.fromName(factoryList.getCompound(i).getString("Kind")));
        }

        ListTag orderList = root.getList("ProductionOrders", Tag.TAG_COMPOUND);
        for (int i = 0; i < orderList.size(); i++) {
            nation.productionOrders.add(ProductionOrder.fromNbt(orderList.getCompound(i)));
        }

        ListTag storageList = root.getList("FactoryStorage", Tag.TAG_COMPOUND);
        for (int i = 0; i < storageList.size(); i++) {
            FactoryStorageEntry entry = FactoryStorageEntry.fromNbt(storageList.getCompound(i));
            if (entry.getCount() > 0) {
                nation.factoryStorage.add(entry);
            }
        }

        if (root.contains("BuildingLevels", Tag.TAG_COMPOUND)) {
            CompoundTag bTag = root.getCompound("BuildingLevels");
            for (NationBuilding b : NationBuilding.values()) {
                if (bTag.contains(b.name())) {
                    nation.setBuildingLevel(b, bTag.getInt(b.name()));
                }
            }
        }

        if (root.contains("CityWarehouse", Tag.TAG_COMPOUND)) {
            CompoundTag wTag = root.getCompound("CityWarehouse");
            for (CityResource r : CityResource.values()) {
                int amt = wTag.getInt(r.name());
                if (amt > 0) {
                    nation.cityWarehouse.put(r, amt);
                }
            }
        }

        if (root.contains("ProducerLevels", Tag.TAG_COMPOUND)) {
            CompoundTag pTag = root.getCompound("ProducerLevels");
            for (ResourceProducer p : ResourceProducer.values()) {
                if (pTag.contains(p.name())) {
                    nation.setProducerLevel(p, pTag.getInt(p.name()));
                }
            }
        }

        if (root.contains("SmelterLevels", Tag.TAG_INT_ARRAY)) {
            for (int lvl : root.getIntArray("SmelterLevels")) {
                nation.smelterLevels.add(Math.max(1, Math.min(3, lvl)));
            }
        }

        if (root.contains("FlagPng", Tag.TAG_BYTE_ARRAY)) {
            nation.setFlagPng(root.getByteArray("FlagPng"));
        }

        return nation;
    }
}
