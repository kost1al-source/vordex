package com.politmod.network;

import com.politmod.data.CityResource;
import com.politmod.data.FactoryKind;
import com.politmod.data.Nation;
import com.politmod.data.NationBuilding;
import com.politmod.data.NationRole;
import com.politmod.data.ResourceProducer;
import net.minecraft.network.FriendlyByteBuf;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Serializable snapshot of political state sent from server to a player's GUI.
 */
public final class PolitSyncData {
    public static final int GRID_RADIUS = 4;
    public static final int GRID_SIZE = GRID_RADIUS * 2 + 1; // 9x9

    public record MemberView(UUID playerId, String name, NationRole role, boolean online) {
        public void write(FriendlyByteBuf buf) {
            buf.writeUUID(playerId);
            buf.writeUtf(name, 64);
            buf.writeEnum(role);
            buf.writeBoolean(online);
        }

        public static MemberView read(FriendlyByteBuf buf) {
            return new MemberView(
                    buf.readUUID(),
                    buf.readUtf(64),
                    buf.readEnum(NationRole.class),
                    buf.readBoolean()
            );
        }
    }

    public record InviteView(UUID nationId, String nationName, String nationTag, int color, String inviterName) {
        public void write(FriendlyByteBuf buf) {
            buf.writeUUID(nationId);
            buf.writeUtf(nationName, 64);
            buf.writeUtf(nationTag, 16);
            buf.writeInt(color);
            buf.writeUtf(inviterName, 64);
        }

        public static InviteView read(FriendlyByteBuf buf) {
            return new InviteView(
                    buf.readUUID(),
                    buf.readUtf(64),
                    buf.readUtf(16),
                    buf.readInt(),
                    buf.readUtf(64)
            );
        }
    }

    public record OnlinePlayerView(UUID playerId, String name) {
        public void write(FriendlyByteBuf buf) {
            buf.writeUUID(playerId);
            buf.writeUtf(name, 64);
        }

        public static OnlinePlayerView read(FriendlyByteBuf buf) {
            return new OnlinePlayerView(buf.readUUID(), buf.readUtf(64));
        }
    }

    public record ChunkCellView(
            int chunkX,
            int chunkZ,
            boolean claimed,
            boolean ownNation,
            String nationName,
            String nationTag,
            int color
    ) {
        public void write(FriendlyByteBuf buf) {
            buf.writeInt(chunkX);
            buf.writeInt(chunkZ);
            buf.writeBoolean(claimed);
            buf.writeBoolean(ownNation);
            buf.writeUtf(nationName, 64);
            buf.writeUtf(nationTag, 16);
            buf.writeInt(color);
        }

        public static ChunkCellView read(FriendlyByteBuf buf) {
            return new ChunkCellView(
                    buf.readInt(),
                    buf.readInt(),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readUtf(64),
                    buf.readUtf(16),
                    buf.readInt()
            );
        }
    }

    public record ProductionOrderView(
            UUID orderId,
            FactoryKind factory,
            String entryId,
            String displayName,
            int outputCount,
            long coinCost,
            int progressTicks,
            int totalTicks,
            boolean isVehicle,
            String orderedByName,
            boolean active
    ) {
        public void write(FriendlyByteBuf buf) {
            buf.writeUUID(orderId);
            buf.writeEnum(factory);
            buf.writeUtf(entryId, 160);
            buf.writeUtf(displayName, 160);
            buf.writeVarInt(outputCount);
            buf.writeVarLong(coinCost);
            buf.writeVarInt(progressTicks);
            buf.writeVarInt(totalTicks);
            buf.writeBoolean(isVehicle);
            buf.writeUtf(orderedByName, 64);
            buf.writeBoolean(active);
        }

        public static ProductionOrderView read(FriendlyByteBuf buf) {
            return new ProductionOrderView(
                    buf.readUUID(),
                    buf.readEnum(FactoryKind.class),
                    buf.readUtf(160),
                    buf.readUtf(160),
                    buf.readVarInt(),
                    buf.readVarLong(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readBoolean(),
                    buf.readUtf(64),
                    buf.readBoolean()
            );
        }
    }

    public record StorageItemView(
            FactoryKind factory,
            String entryId,
            String displayName,
            boolean isVehicle,
            int count
    ) {
        public void write(FriendlyByteBuf buf) {
            buf.writeEnum(factory);
            buf.writeUtf(entryId, 160);
            buf.writeUtf(displayName, 160);
            buf.writeBoolean(isVehicle);
            buf.writeVarInt(count);
        }

        public static StorageItemView read(FriendlyByteBuf buf) {
            return new StorageItemView(
                    buf.readEnum(FactoryKind.class),
                    buf.readUtf(160),
                    buf.readUtf(160),
                    buf.readBoolean(),
                    buf.readVarInt()
            );
        }
    }

    public record NationView(
            UUID id,
            String name,
            String tag,
            int color,
            NationRole myRole,
            long treasury,
            int claimCount,
            int maxClaims,
            List<MemberView> members,
            Set<FactoryKind> builtFactories,
            List<ProductionOrderView> orders,
            List<StorageItemView> storage,
            Map<NationBuilding, Integer> buildingLevels,
            double factorySpeedMul,
            double factoryCostMul,
            long economyIncomePerCycle,
            int economyIntervalSeconds,
            Map<CityResource, Integer> cityWarehouse,
            Map<ResourceProducer, Integer> producerLevels,
            List<Integer> smelterLevels,
            int dayCycleRemainingSeconds,
            int dayCycleTotalSeconds,
            double sellBonusMul,
            byte[] flagPng
    ) {
        public boolean hasFactory(FactoryKind kind) {
            return builtFactories.contains(kind);
        }

        public int getBuildingLevel(NationBuilding building) {
            return buildingLevels.getOrDefault(building, 0);
        }

        public int getResourceAmount(CityResource r) {
            return cityWarehouse.getOrDefault(r, 0);
        }

        public int getProducerLevel(ResourceProducer p) {
            return producerLevels.getOrDefault(p, 0);
        }

        public int getSmelterLevel(int slotIndex) {
            return (slotIndex >= 0 && slotIndex < smelterLevels.size()) ? smelterLevels.get(slotIndex) : 0;
        }

        public int getSmeltingPerMinute() {
            int per4s = 0;
            for (int lvl : smelterLevels) {
                per4s += switch (lvl) {
                    case 1 -> 2;
                    case 2 -> 5;
                    default -> 10;
                };
            }
            return per4s * 15;
        }

        public List<ProductionOrderView> ordersFor(FactoryKind kind) {
            List<ProductionOrderView> out = new ArrayList<>();
            for (ProductionOrderView o : orders) {
                if (o.factory() == kind) {
                    out.add(o);
                }
            }
            return out;
        }

        public List<StorageItemView> storageFor(FactoryKind kind) {
            List<StorageItemView> out = new ArrayList<>();
            for (StorageItemView s : storage) {
                if (s.factory() == kind) {
                    out.add(s);
                }
            }
            return out;
        }

        public void write(FriendlyByteBuf buf) {
            buf.writeUUID(id);
            buf.writeUtf(name, 64);
            buf.writeUtf(tag, 16);
            buf.writeInt(color);
            buf.writeEnum(myRole);
            buf.writeVarLong(treasury);
            buf.writeVarInt(claimCount);
            buf.writeVarInt(maxClaims);
            buf.writeVarInt(members.size());
            for (MemberView member : members) {
                member.write(buf);
            }
            buf.writeVarInt(builtFactories.size());
            for (FactoryKind fk : builtFactories) {
                buf.writeEnum(fk);
            }
            buf.writeVarInt(orders.size());
            for (ProductionOrderView o : orders) {
                o.write(buf);
            }
            buf.writeVarInt(storage.size());
            for (StorageItemView s : storage) {
                s.write(buf);
            }
            buf.writeVarInt(buildingLevels.size());
            for (Map.Entry<NationBuilding, Integer> e : buildingLevels.entrySet()) {
                buf.writeEnum(e.getKey());
                buf.writeVarInt(e.getValue());
            }
            buf.writeDouble(factorySpeedMul);
            buf.writeDouble(factoryCostMul);
            buf.writeVarLong(economyIncomePerCycle);
            buf.writeVarInt(economyIntervalSeconds);

            buf.writeVarInt(cityWarehouse.size());
            for (Map.Entry<CityResource, Integer> e : cityWarehouse.entrySet()) {
                buf.writeEnum(e.getKey());
                buf.writeVarInt(e.getValue());
            }
            buf.writeVarInt(producerLevels.size());
            for (Map.Entry<ResourceProducer, Integer> e : producerLevels.entrySet()) {
                buf.writeEnum(e.getKey());
                buf.writeVarInt(e.getValue());
            }
            buf.writeVarInt(smelterLevels.size());
            for (int lvl : smelterLevels) {
                buf.writeVarInt(lvl);
            }
            buf.writeVarInt(dayCycleRemainingSeconds);
            buf.writeVarInt(dayCycleTotalSeconds);
            buf.writeDouble(sellBonusMul);
            byte[] safeFlag = flagPng != null ? flagPng : new byte[0];
            if (safeFlag.length > Nation.MAX_FLAG_BYTES) {
                safeFlag = new byte[0];
            }
            buf.writeByteArray(safeFlag);
        }

        public static NationView read(FriendlyByteBuf buf) {
            UUID id = buf.readUUID();
            String name = buf.readUtf(64);
            String tag = buf.readUtf(16);
            int color = buf.readInt();
            NationRole myRole = buf.readEnum(NationRole.class);
            long treasury = buf.readVarLong();
            int claimCount = buf.readVarInt();
            int maxClaims = buf.readVarInt();
            int count = buf.readVarInt();
            List<MemberView> members = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                members.add(MemberView.read(buf));
            }
            int fCount = buf.readVarInt();
            EnumSet<FactoryKind> built = EnumSet.noneOf(FactoryKind.class);
            for (int i = 0; i < fCount; i++) {
                built.add(buf.readEnum(FactoryKind.class));
            }
            int oCount = buf.readVarInt();
            List<ProductionOrderView> orders = new ArrayList<>(oCount);
            for (int i = 0; i < oCount; i++) {
                orders.add(ProductionOrderView.read(buf));
            }
            int sCount = buf.readVarInt();
            List<StorageItemView> storage = new ArrayList<>(sCount);
            for (int i = 0; i < sCount; i++) {
                storage.add(StorageItemView.read(buf));
            }
            int bCount = buf.readVarInt();
            EnumMap<NationBuilding, Integer> bLevels = new EnumMap<>(NationBuilding.class);
            for (int i = 0; i < bCount; i++) {
                bLevels.put(buf.readEnum(NationBuilding.class), buf.readVarInt());
            }
            double speedMul = buf.readDouble();
            double costMul = buf.readDouble();
            long income = buf.readVarLong();
            int interval = buf.readVarInt();

            int wCount = buf.readVarInt();
            EnumMap<CityResource, Integer> warehouse = new EnumMap<>(CityResource.class);
            for (int i = 0; i < wCount; i++) {
                warehouse.put(buf.readEnum(CityResource.class), buf.readVarInt());
            }
            int pCount = buf.readVarInt();
            EnumMap<ResourceProducer, Integer> producers = new EnumMap<>(ResourceProducer.class);
            for (int i = 0; i < pCount; i++) {
                producers.put(buf.readEnum(ResourceProducer.class), buf.readVarInt());
            }
            int smCount = buf.readVarInt();
            List<Integer> smelters = new ArrayList<>(smCount);
            for (int i = 0; i < smCount; i++) {
                smelters.add(buf.readVarInt());
            }
            int dayRem = buf.readVarInt();
            int dayTotal = buf.readVarInt();
            double sellBonus = buf.readDouble();
            byte[] flagPng = buf.readByteArray(Nation.MAX_FLAG_BYTES);
            return new NationView(id, name, tag, color, myRole, treasury, claimCount, maxClaims, members,
                    built, orders, storage, bLevels, speedMul, costMul, income, interval,
                    warehouse, producers, smelters, dayRem, dayTotal, sellBonus, flagPng);
        }
    }

    @Nullable
    public final NationView nation;
    public final long myCoins;
    public final long createCost;
    public final long claimCost;
    public final List<InviteView> invites;
    public final List<OnlinePlayerView> invitablePlayers;
    public final List<OnlinePlayerView> allOtherOnlinePlayers;
    public final int centerChunkX;
    public final int centerChunkZ;
    public final String dimensionName;
    public final List<ChunkCellView> chunkGrid;
    public final int buyerBonusIndex;

    public PolitSyncData(
            @Nullable NationView nation,
            long myCoins,
            long createCost,
            long claimCost,
            List<InviteView> invites,
            List<OnlinePlayerView> invitablePlayers,
            List<OnlinePlayerView> allOtherOnlinePlayers,
            int centerChunkX,
            int centerChunkZ,
            String dimensionName,
            List<ChunkCellView> chunkGrid,
            int buyerBonusIndex
    ) {
        this.nation = nation;
        this.myCoins = myCoins;
        this.createCost = createCost;
        this.claimCost = claimCost;
        this.invites = invites;
        this.invitablePlayers = invitablePlayers;
        this.allOtherOnlinePlayers = allOtherOnlinePlayers;
        this.centerChunkX = centerChunkX;
        this.centerChunkZ = centerChunkZ;
        this.dimensionName = dimensionName;
        this.chunkGrid = chunkGrid;
        this.buyerBonusIndex = buyerBonusIndex;
    }

    public boolean hasNation() {
        return nation != null;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeBoolean(nation != null);
        if (nation != null) {
            nation.write(buf);
        }
        buf.writeVarLong(myCoins);
        buf.writeVarLong(createCost);
        buf.writeVarLong(claimCost);

        buf.writeVarInt(invites.size());
        for (InviteView invite : invites) {
            invite.write(buf);
        }

        buf.writeVarInt(invitablePlayers.size());
        for (OnlinePlayerView player : invitablePlayers) {
            player.write(buf);
        }

        buf.writeVarInt(allOtherOnlinePlayers.size());
        for (OnlinePlayerView player : allOtherOnlinePlayers) {
            player.write(buf);
        }

        buf.writeInt(centerChunkX);
        buf.writeInt(centerChunkZ);
        buf.writeUtf(dimensionName, 128);

        buf.writeVarInt(chunkGrid.size());
        for (ChunkCellView cell : chunkGrid) {
            cell.write(buf);
        }
        buf.writeVarInt(buyerBonusIndex);
    }

    public static PolitSyncData read(FriendlyByteBuf buf) {
        NationView nation = buf.readBoolean() ? NationView.read(buf) : null;
        long myCoins = buf.readVarLong();
        long createCost = buf.readVarLong();
        long claimCost = buf.readVarLong();

        int inviteCount = buf.readVarInt();
        List<InviteView> invites = new ArrayList<>(inviteCount);
        for (int i = 0; i < inviteCount; i++) {
            invites.add(InviteView.read(buf));
        }

        int onlineCount = buf.readVarInt();
        List<OnlinePlayerView> invitable = new ArrayList<>(onlineCount);
        for (int i = 0; i < onlineCount; i++) {
            invitable.add(OnlinePlayerView.read(buf));
        }

        int allCount = buf.readVarInt();
        List<OnlinePlayerView> allOnline = new ArrayList<>(allCount);
        for (int i = 0; i < allCount; i++) {
            allOnline.add(OnlinePlayerView.read(buf));
        }

        int centerX = buf.readInt();
        int centerZ = buf.readInt();
        String dim = buf.readUtf(128);

        int cellCount = buf.readVarInt();
        List<ChunkCellView> cells = new ArrayList<>(cellCount);
        for (int i = 0; i < cellCount; i++) {
            cells.add(ChunkCellView.read(buf));
        }
        int buyerBonusIndex = buf.readVarInt();

        return new PolitSyncData(nation, myCoins, createCost, claimCost, invites, invitable, allOnline, centerX, centerZ, dim, cells, buyerBonusIndex);
    }
}
