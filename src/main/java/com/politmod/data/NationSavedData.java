package com.politmod.data;

import com.politmod.config.PolitConfig;
import com.politmod.integration.BuyerCatalog;
import com.politmod.integration.MilitaryCatalog;
import com.politmod.network.AdminSyncData;
import com.politmod.network.PolitHudData;
import com.politmod.network.PolitSyncData;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * World-persistent store for all nations, territory claims, pending invitations, and PolitCoins economy.
 */
public final class NationSavedData extends SavedData {
    private static final String DATA_NAME = "politmod_nations";

    private final Map<UUID, Nation> nationsById = new LinkedHashMap<>();
    private final Map<UUID, UUID> playerToNation = new HashMap<>();
    private final Map<ResourceLocation, Long2ObjectOpenHashMap<UUID>> chunkToNationByDim = new HashMap<>();
    private final Map<UUID, List<PendingInvite>> invitesByTarget = new HashMap<>();
    private final Map<UUID, Long> playerCoins = new HashMap<>();
    private int dayCycleSecondsElapsed = 0;

    public NationSavedData() {
    }

    public static NationSavedData get(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        return overworld.getDataStorage().computeIfAbsent(NationSavedData::load, NationSavedData::new, DATA_NAME);
    }

    public static NationSavedData load(CompoundTag root) {
        NationSavedData data = new NationSavedData();

        ListTag nationList = root.getList("Nations", Tag.TAG_COMPOUND);
        for (int i = 0; i < nationList.size(); i++) {
            Nation nation = Nation.fromNbt(nationList.getCompound(i));
            data.nationsById.put(nation.getId(), nation);
            for (UUID memberId : nation.getMembers().keySet()) {
                data.playerToNation.put(memberId, nation.getId());
            }
            for (ClaimKey claim : nation.getClaims()) {
                data.putChunkClaim(claim.dimension(), claim.chunkX(), claim.chunkZ(), nation.getId());
            }
        }

        ListTag inviteList = root.getList("Invites", Tag.TAG_COMPOUND);
        long now = System.currentTimeMillis();
        for (int i = 0; i < inviteList.size(); i++) {
            PendingInvite invite = PendingInvite.fromNbt(inviteList.getCompound(i));
            if (!invite.isExpired(now) && data.nationsById.containsKey(invite.nationId())) {
                data.invitesByTarget
                        .computeIfAbsent(invite.targetPlayerId(), k -> new ArrayList<>())
                        .add(invite);
            }
        }

        ListTag coinList = root.getList("PlayerCoins", Tag.TAG_COMPOUND);
        for (int i = 0; i < coinList.size(); i++) {
            CompoundTag entry = coinList.getCompound(i);
            data.playerCoins.put(entry.getUUID("PlayerId"), Math.max(0L, entry.getLong("Coins")));
        }

        data.dayCycleSecondsElapsed = Math.max(0, root.getInt("DayCycleSeconds"));
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag root) {
        ListTag nationList = new ListTag();
        for (Nation nation : nationsById.values()) {
            nationList.add(nation.toNbt());
        }
        root.put("Nations", nationList);

        pruneExpiredInvites();
        ListTag inviteList = new ListTag();
        for (List<PendingInvite> list : invitesByTarget.values()) {
            for (PendingInvite invite : list) {
                inviteList.add(invite.toNbt());
            }
        }
        root.put("Invites", inviteList);

        ListTag coinList = new ListTag();
        for (Map.Entry<UUID, Long> entry : playerCoins.entrySet()) {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("PlayerId", entry.getKey());
            tag.putLong("Coins", entry.getValue());
            coinList.add(tag);
        }
        root.put("PlayerCoins", coinList);
        root.putInt("DayCycleSeconds", dayCycleSecondsElapsed);
        return root;
    }

    public long getCoins(UUID playerId) {
        return playerCoins.getOrDefault(playerId, PolitConfig.STARTING_COINS.get());
    }

    public void ensureCoinAccount(UUID playerId) {
        if (!playerCoins.containsKey(playerId)) {
            playerCoins.put(playerId, PolitConfig.STARTING_COINS.get());
            setDirty();
        }
    }

    public void setCoins(UUID playerId, long amount) {
        playerCoins.put(playerId, Math.max(0L, amount));
        setDirty();
    }

    public void addCoins(UUID playerId, long delta) {
        long current = getCoins(playerId);
        playerCoins.put(playerId, Math.max(0L, current + delta));
        setDirty();
    }

    public boolean spendCoins(UUID playerId, long amount) {
        if (amount < 0L) {
            return false;
        }
        if (amount == 0L) {
            return true;
        }
        long current = getCoins(playerId);
        if (current < amount) {
            return false;
        }
        playerCoins.put(playerId, current - amount);
        setDirty();
        return true;
    }

    @Nullable
    public Nation getNationById(UUID id) {
        return nationsById.get(id);
    }

    @Nullable
    public Nation getNationByMember(UUID playerId) {
        UUID nationId = playerToNation.get(playerId);
        return nationId == null ? null : nationsById.get(nationId);
    }

    @Nullable
    public Nation getNationAt(ResourceLocation dimension, ChunkPos chunkPos) {
        return getNationAt(dimension, chunkPos.x, chunkPos.z);
    }

    @Nullable
    public Nation getNationAt(ResourceLocation dimension, int chunkX, int chunkZ) {
        Long2ObjectOpenHashMap<UUID> dimClaims = chunkToNationByDim.get(dimension);
        if (dimClaims == null) {
            return null;
        }
        UUID nationId = dimClaims.get(ChunkPos.asLong(chunkX, chunkZ));
        return nationId == null ? null : nationsById.get(nationId);
    }

    @Nullable
    private UUID getNationIdAt(ResourceLocation dimension, int chunkX, int chunkZ) {
        Long2ObjectOpenHashMap<UUID> dimClaims = chunkToNationByDim.get(dimension);
        return dimClaims == null ? null : dimClaims.get(ChunkPos.asLong(chunkX, chunkZ));
    }

    private void putChunkClaim(ResourceLocation dimension, int chunkX, int chunkZ, UUID nationId) {
        chunkToNationByDim
                .computeIfAbsent(dimension, d -> new Long2ObjectOpenHashMap<>())
                .put(ChunkPos.asLong(chunkX, chunkZ), nationId);
    }

    private void removeChunkClaim(ResourceLocation dimension, int chunkX, int chunkZ) {
        Long2ObjectOpenHashMap<UUID> dimClaims = chunkToNationByDim.get(dimension);
        if (dimClaims != null) {
            dimClaims.remove(ChunkPos.asLong(chunkX, chunkZ));
            if (dimClaims.isEmpty()) {
                chunkToNationByDim.remove(dimension);
            }
        }
    }

    @Nullable
    public Nation getNationByNameOrTag(String query) {
        if (query == null || query.isBlank()) {
            return null;
        }
        String trimmed = query.trim();
        for (Nation nation : nationsById.values()) {
            if (nation.getName().equalsIgnoreCase(trimmed) || nation.getTag().equalsIgnoreCase(trimmed)) {
                return nation;
            }
        }
        return null;
    }

    public List<Nation> getAllNations() {
        return List.copyOf(nationsById.values());
    }

    public ActionResult createNation(ServerPlayer creator, String rawName, String rawTag, int color) {
        return createNation(creator, rawName, rawTag, color, new byte[0]);
    }

    public ActionResult createNation(ServerPlayer creator, String rawName, String rawTag, int color, byte[] flagPng) {
        if (playerToNation.containsKey(creator.getUUID())) {
            return ActionResult.fail("politmod.msg.already_in_nation");
        }

        String name = rawName == null ? "" : rawName.trim();
        if (name.length() < 2 || name.length() > 24) {
            return ActionResult.fail("politmod.msg.invalid_name");
        }

        String tag = normalizeTag(rawTag, name);
        if (tag.length() < 2 || tag.length() > 5) {
            return ActionResult.fail("politmod.msg.invalid_tag");
        }

        for (Nation existing : nationsById.values()) {
            if (existing.getName().equalsIgnoreCase(name)) {
                return ActionResult.fail("politmod.msg.name_taken", name);
            }
            if (existing.getTag().equalsIgnoreCase(tag)) {
                return ActionResult.fail("politmod.msg.tag_taken", tag);
            }
        }

        long cost = PolitConfig.NATION_CREATE_COST.get();
        if (!spendCoins(creator.getUUID(), cost)) {
            return ActionResult.fail("politmod.msg.not_enough_coins", cost);
        }

        UUID nationId = UUID.randomUUID();
        Nation nation = new Nation(
                nationId,
                name,
                tag,
                color,
                creator.getUUID(),
                creator.getGameProfile().getName(),
                System.currentTimeMillis()
        );
        nation.setFlagPng(flagPng);

        nationsById.put(nationId, nation);
        playerToNation.put(creator.getUUID(), nationId);
        invitesByTarget.remove(creator.getUUID());

        ResourceLocation dim = creator.serverLevel().dimension().location();
        ChunkPos pos = creator.chunkPosition();
        if (getNationIdAt(dim, pos.x, pos.z) == null) {
            nation.addClaim(ClaimKey.of(dim, pos));
            putChunkClaim(dim, pos.x, pos.z, nationId);
        }

        setDirty();
        return ActionResult.ok("politmod.msg.nation_created", name, tag);
    }

    public ActionResult disbandNation(ServerPlayer actor) {
        Nation nation = getNationByMember(actor.getUUID());
        if (nation == null) {
            return ActionResult.fail("politmod.msg.not_in_nation");
        }
        if (!nation.getLeaderId().equals(actor.getUUID())) {
            return ActionResult.fail("politmod.msg.only_leader");
        }

        // Return remaining treasury to leader on disband so coins are not lost
        if (nation.getTreasury() > 0L) {
            addCoins(actor.getUUID(), nation.getTreasury());
        }

        String name = nation.getName();
        for (UUID memberId : nation.getMembers().keySet()) {
            playerToNation.remove(memberId);
        }
        for (ClaimKey claim : nation.getClaims()) {
            removeChunkClaim(claim.dimension(), claim.chunkX(), claim.chunkZ());
        }
        nationsById.remove(nation.getId());
        for (List<PendingInvite> list : invitesByTarget.values()) {
            list.removeIf(inv -> inv.nationId().equals(nation.getId()));
        }

        setDirty();
        return ActionResult.ok("politmod.msg.nation_disbanded", name);
    }

    public ActionResult invitePlayer(ServerPlayer actor, ServerPlayer target) {
        Nation nation = getNationByMember(actor.getUUID());
        if (nation == null) {
            return ActionResult.fail("politmod.msg.not_in_nation");
        }
        NationRole role = nation.getRole(actor.getUUID());
        if (role == null || !role.canInvite()) {
            return ActionResult.fail("politmod.msg.no_permission");
        }
        if (actor.getUUID().equals(target.getUUID())) {
            return ActionResult.fail("politmod.msg.cannot_invite_self");
        }
        if (playerToNation.containsKey(target.getUUID())) {
            return ActionResult.fail("politmod.msg.target_already_in_nation", target.getGameProfile().getName());
        }

        pruneExpiredInvites();
        List<PendingInvite> list = invitesByTarget.computeIfAbsent(target.getUUID(), k -> new ArrayList<>());
        list.removeIf(inv -> inv.nationId().equals(nation.getId()));

        long timeoutMillis = PolitConfig.INVITE_TIMEOUT_SECONDS.get() * 1000L;
        list.add(new PendingInvite(
                nation.getId(),
                target.getUUID(),
                actor.getUUID(),
                actor.getGameProfile().getName(),
                System.currentTimeMillis() + timeoutMillis
        ));
        setDirty();

        target.sendSystemMessage(Component.translatable(
                "politmod.msg.invite_received",
                nation.getName(),
                nation.getTag(),
                actor.getGameProfile().getName()
        ));

        return ActionResult.ok("politmod.msg.invite_sent", target.getGameProfile().getName());
    }

    public ActionResult acceptInvite(ServerPlayer player, UUID nationId) {
        if (playerToNation.containsKey(player.getUUID())) {
            return ActionResult.fail("politmod.msg.already_in_nation");
        }
        pruneExpiredInvites();
        List<PendingInvite> list = invitesByTarget.get(player.getUUID());
        if (list == null) {
            return ActionResult.fail("politmod.msg.invite_not_found");
        }

        PendingInvite matched = null;
        for (PendingInvite inv : list) {
            if (inv.nationId().equals(nationId)) {
                matched = inv;
                break;
            }
        }
        if (matched == null) {
            return ActionResult.fail("politmod.msg.invite_not_found");
        }

        Nation nation = nationsById.get(nationId);
        if (nation == null) {
            list.remove(matched);
            setDirty();
            return ActionResult.fail("politmod.msg.nation_not_found");
        }

        nation.addMember(player.getUUID(), player.getGameProfile().getName(), NationRole.CITIZEN);
        playerToNation.put(player.getUUID(), nation.getId());
        invitesByTarget.remove(player.getUUID());
        setDirty();

        return ActionResult.ok("politmod.msg.joined_nation", nation.getName());
    }

    public ActionResult declineInvite(ServerPlayer player, UUID nationId) {
        pruneExpiredInvites();
        List<PendingInvite> list = invitesByTarget.get(player.getUUID());
        if (list == null || !list.removeIf(inv -> inv.nationId().equals(nationId))) {
            return ActionResult.fail("politmod.msg.invite_not_found");
        }
        if (list.isEmpty()) {
            invitesByTarget.remove(player.getUUID());
        }
        setDirty();
        return ActionResult.ok("politmod.msg.invite_declined");
    }

    public ActionResult leaveNation(ServerPlayer player) {
        Nation nation = getNationByMember(player.getUUID());
        if (nation == null) {
            return ActionResult.fail("politmod.msg.not_in_nation");
        }
        if (nation.getLeaderId().equals(player.getUUID())) {
            return ActionResult.fail("politmod.msg.leader_must_disband");
        }

        nation.removeMember(player.getUUID());
        playerToNation.remove(player.getUUID());
        setDirty();
        return ActionResult.ok("politmod.msg.left_nation", nation.getName());
    }

    public ActionResult kickMember(ServerPlayer actor, UUID targetId) {
        Nation nation = getNationByMember(actor.getUUID());
        if (nation == null) {
            return ActionResult.fail("politmod.msg.not_in_nation");
        }
        NationRole actorRole = nation.getRole(actor.getUUID());
        NationRole targetRole = nation.getRole(targetId);
        if (targetRole == null) {
            return ActionResult.fail("politmod.msg.member_not_found");
        }
        if (actor.getUUID().equals(targetId) || actorRole == null || !actorRole.canKick(targetRole)) {
            return ActionResult.fail("politmod.msg.no_permission");
        }

        String targetName = nation.getMemberName(targetId);
        nation.removeMember(targetId);
        playerToNation.remove(targetId);
        setDirty();
        return ActionResult.ok("politmod.msg.member_kicked", targetName);
    }

    public ActionResult setMemberRole(ServerPlayer actor, UUID targetId, NationRole newRole) {
        Nation nation = getNationByMember(actor.getUUID());
        if (nation == null) {
            return ActionResult.fail("politmod.msg.not_in_nation");
        }
        NationRole actorRole = nation.getRole(actor.getUUID());
        if (actorRole == null || !actorRole.canManageRoles()) {
            return ActionResult.fail("politmod.msg.only_leader");
        }
        if (!nation.isMember(targetId) || targetId.equals(nation.getLeaderId()) || newRole == NationRole.LEADER) {
            return ActionResult.fail("politmod.msg.invalid_role_change");
        }

        nation.setRole(targetId, newRole);
        setDirty();
        return ActionResult.ok("politmod.msg.role_updated", nation.getMemberName(targetId), Component.translatable(newRole.getTranslationKey()));
    }

    public ActionResult claimChunk(ServerPlayer actor, ResourceLocation dimension, ChunkPos chunkPos) {
        Nation nation = getNationByMember(actor.getUUID());
        if (nation == null) {
            return ActionResult.fail("politmod.msg.not_in_nation");
        }
        NationRole role = nation.getRole(actor.getUUID());
        if (role == null || !role.canClaim()) {
            return ActionResult.fail("politmod.msg.no_permission");
        }

        ClaimKey key = ClaimKey.of(dimension, chunkPos);
        UUID ownerId = getNationIdAt(dimension, chunkPos.x, chunkPos.z);
        if (ownerId != null) {
            if (ownerId.equals(nation.getId())) {
                return ActionResult.fail("politmod.msg.chunk_already_yours");
            }
            Nation owner = nationsById.get(ownerId);
            String ownerName = owner == null ? "?" : owner.getName();
            return ActionResult.fail("politmod.msg.chunk_claimed_by_other", ownerName);
        }

        if (nation.getClaims().size() >= nation.getMaxClaims()) {
            return ActionResult.fail("politmod.msg.claim_limit_reached", nation.getMaxClaims());
        }

        if (!PolitConfig.ALLOW_NON_ADJACENT_CLAIMS.get() && !nation.getClaims().isEmpty() && !nation.hasAdjacentClaim(key)) {
            return ActionResult.fail("politmod.msg.claim_must_be_adjacent");
        }

        long cost = nation.getEffectiveClaimCost();
        if (cost > 0L) {
            if (!nation.spendTreasury(cost) && !spendCoins(actor.getUUID(), cost)) {
                return ActionResult.fail("politmod.msg.not_enough_coins", cost);
            }
        }

        nation.addClaim(key);
        putChunkClaim(dimension, chunkPos.x, chunkPos.z, nation.getId());
        setDirty();
        return ActionResult.ok("politmod.msg.chunk_claimed", chunkPos.x, chunkPos.z);
    }

    public ActionResult unclaimChunk(ServerPlayer actor, ResourceLocation dimension, ChunkPos chunkPos) {
        Nation nation = getNationByMember(actor.getUUID());
        if (nation == null) {
            return ActionResult.fail("politmod.msg.not_in_nation");
        }
        NationRole role = nation.getRole(actor.getUUID());
        if (role == null || !role.canClaim()) {
            return ActionResult.fail("politmod.msg.no_permission");
        }

        ClaimKey key = ClaimKey.of(dimension, chunkPos);
        UUID ownerId = getNationIdAt(dimension, chunkPos.x, chunkPos.z);
        if (ownerId == null || !ownerId.equals(nation.getId())) {
            return ActionResult.fail("politmod.msg.chunk_not_yours");
        }

        nation.removeClaim(key);
        removeChunkClaim(dimension, chunkPos.x, chunkPos.z);
        setDirty();
        return ActionResult.ok("politmod.msg.chunk_unclaimed", chunkPos.x, chunkPos.z);
    }

    public ActionResult depositToNation(ServerPlayer actor, long amount) {
        Nation nation = getNationByMember(actor.getUUID());
        if (nation == null) {
            return ActionResult.fail("politmod.msg.not_in_nation");
        }
        if (amount <= 0L) {
            return ActionResult.fail("politmod.msg.invalid_amount");
        }
        if (!spendCoins(actor.getUUID(), amount)) {
            return ActionResult.fail("politmod.msg.not_enough_coins", amount);
        }
        nation.addTreasury(amount);
        setDirty();
        return ActionResult.ok("politmod.msg.treasury_deposited", amount, nation.getTreasury());
    }

    public ActionResult withdrawFromNation(ServerPlayer actor, long amount) {
        Nation nation = getNationByMember(actor.getUUID());
        if (nation == null) {
            return ActionResult.fail("politmod.msg.not_in_nation");
        }
        NationRole role = nation.getRole(actor.getUUID());
        if (role == null || !role.canClaim()) {
            return ActionResult.fail("politmod.msg.no_permission");
        }
        if (amount <= 0L) {
            return ActionResult.fail("politmod.msg.invalid_amount");
        }
        if (!nation.spendTreasury(amount)) {
            return ActionResult.fail("politmod.msg.treasury_insufficient", nation.getTreasury());
        }
        addCoins(actor.getUUID(), amount);
        setDirty();
        return ActionResult.ok("politmod.msg.treasury_withdrawn", amount, nation.getTreasury());
    }

    public ActionResult payPlayer(ServerPlayer sender, ServerPlayer target, long amount) {
        if (sender.getUUID().equals(target.getUUID())) {
            return ActionResult.fail("politmod.msg.cannot_pay_self");
        }
        if (amount <= 0L) {
            return ActionResult.fail("politmod.msg.invalid_amount");
        }
        if (!spendCoins(sender.getUUID(), amount)) {
            return ActionResult.fail("politmod.msg.not_enough_coins", amount);
        }
        addCoins(target.getUUID(), amount);
        target.sendSystemMessage(Component.translatable(
                "politmod.msg.coins_received",
                amount,
                sender.getGameProfile().getName()
        ));
        return ActionResult.ok("politmod.msg.coins_sent", amount, target.getGameProfile().getName());
    }

    public ActionResult buildFactory(ServerPlayer actor, FactoryKind factory) {
        Nation nation = getNationByMember(actor.getUUID());
        if (nation == null) {
            return ActionResult.fail("politmod.msg.not_in_nation");
        }
        NationRole role = nation.getRole(actor.getUUID());
        if (role == null || !role.canClaim()) {
            return ActionResult.fail("politmod.msg.no_permission");
        }
        if (nation.hasFactory(factory)) {
            return ActionResult.fail("politmod.msg.factory_already_built");
        }

        long cost = factory.getBuildCost();
        Map<CityResource, Integer> resCost = factory.getResourceCost();
        ActionResult payErr = checkAndPayBuildCost(nation, actor, cost, resCost);
        if (payErr != null) {
            return payErr;
        }
        nation.buildFactory(factory);
        setDirty();
        return ActionResult.ok("politmod.msg.factory_built", Component.translatable(factory.getTranslationKey()));
    }

    public ActionResult queueProduction(ServerPlayer actor, FactoryKind factory, String entryId, int batchMultiplier, boolean useTreasury) {
        Nation nation = getNationByMember(actor.getUUID());
        if (nation == null) {
            return ActionResult.fail("politmod.msg.not_in_nation");
        }
        if (!nation.hasFactory(factory)) {
            return ActionResult.fail("politmod.msg.factory_not_built");
        }
        if (!MilitaryCatalog.isSuperbWarfareLoaded()) {
            return ActionResult.fail("politmod.msg.sbw_missing");
        }

        MilitaryCatalog.CatalogEntry catalogEntry = MilitaryCatalog.findEntry(factory, entryId);
        if (catalogEntry == null) {
            return ActionResult.fail("politmod.msg.factory_item_not_found");
        }

        int maxPerFactory = PolitConfig.MAX_QUEUE_PER_FACTORY.get();
        if (nation.countOrdersForFactory(factory) >= maxPerFactory) {
            return ActionResult.fail("politmod.msg.factory_queue_full", maxPerFactory);
        }

        int mult = Math.max(1, Math.min(MilitaryCatalog.getMaxBatchMultiplier(factory), batchMultiplier));
        long cost = MilitaryCatalog.getEffectiveCost(catalogEntry, mult, nation.getFactoryCostMultiplier());
        int totalTicks = MilitaryCatalog.getEffectiveTicks(catalogEntry, mult, nation.getFactorySpeedMultiplier());
        int outputCount = catalogEntry.batchCount() * mult;

        NationRole role = nation.getRole(actor.getUUID());
        boolean payTreasury = useTreasury && role != null && role.canClaim();
        if (cost > 0L) {
            if (payTreasury) {
                if (!nation.spendTreasury(cost)) {
                    return ActionResult.fail("politmod.msg.treasury_insufficient", nation.getTreasury());
                }
            } else if (!spendCoins(actor.getUUID(), cost)) {
                return ActionResult.fail("politmod.msg.not_enough_coins", cost);
            }
        }

        String displayName = catalogEntry.displayName().getString();
        nation.getProductionOrders().add(new Nation.ProductionOrder(
                UUID.randomUUID(),
                factory,
                catalogEntry.idString(),
                displayName,
                outputCount,
                cost,
                payTreasury,
                actor.getUUID(),
                actor.getGameProfile().getName(),
                totalTicks,
                0,
                catalogEntry.isVehicle()
        ));
        setDirty();
        return ActionResult.ok("politmod.msg.factory_order_queued", displayName, outputCount);
    }

    public ActionResult cancelProduction(ServerPlayer actor, UUID orderId) {
        Nation nation = getNationByMember(actor.getUUID());
        if (nation == null) {
            return ActionResult.fail("politmod.msg.not_in_nation");
        }
        NationRole role = nation.getRole(actor.getUUID());
        boolean isOfficer = role != null && role.canClaim();

        Iterator<Nation.ProductionOrder> it = nation.getProductionOrders().iterator();
        while (it.hasNext()) {
            Nation.ProductionOrder order = it.next();
            if (order.getOrderId().equals(orderId)) {
                if (!isOfficer && !actor.getUUID().equals(order.getOrderedBy())) {
                    return ActionResult.fail("politmod.msg.no_permission");
                }
                it.remove();
                if (order.getCoinCost() > 0L) {
                    if (order.isPaidFromTreasury()) {
                        nation.addTreasury(order.getCoinCost());
                    } else {
                        addCoins(order.getOrderedBy(), order.getCoinCost());
                    }
                }
                setDirty();
                return ActionResult.ok("politmod.msg.factory_order_cancelled", order.getDisplayName());
            }
        }
        return ActionResult.fail("politmod.msg.factory_order_not_found");
    }

    public ActionResult claimFactoryOutput(ServerPlayer actor, FactoryKind factory, String entryId, int requestedAmount) {
        Nation nation = getNationByMember(actor.getUUID());
        if (nation == null) {
            return ActionResult.fail("politmod.msg.not_in_nation");
        }
        if (requestedAmount <= 0) {
            return ActionResult.fail("politmod.msg.invalid_amount");
        }

        Nation.FactoryStorageEntry matched = null;
        for (Nation.FactoryStorageEntry entry : nation.getFactoryStorage()) {
            if (entry.getFactory() == factory && entry.getEntryId().equals(entryId)) {
                matched = entry;
                break;
            }
        }
        if (matched == null || matched.getCount() <= 0) {
            return ActionResult.fail("politmod.msg.factory_storage_empty");
        }

        int take = Math.min(requestedAmount, matched.getCount());
        List<ItemStack> stacks = MilitaryCatalog.createOutputStacks(matched.getEntryId(), matched.isVehicle(), take);
        if (stacks.isEmpty()) {
            return ActionResult.fail("politmod.msg.sbw_missing");
        }

        String displayName = matched.getDisplayName();
        nation.takeFactoryStorage(factory, entryId, take);
        for (ItemStack stack : stacks) {
            if (!actor.getInventory().add(stack)) {
                actor.drop(stack, false);
            }
        }
        setDirty();
        return ActionResult.ok("politmod.msg.factory_claimed", displayName, take);
    }

    /**
     * Advances the head production order of each built factory across all nations by 20 ticks (1 second).
     * Returns nation IDs that currently have active orders (or just completed one) for live UI refresh.
     */
    public Set<UUID> tickFactories(MinecraftServer server) {
        Set<UUID> activeNations = new HashSet<>();
        boolean dirty = false;

        for (Nation nation : nationsById.values()) {
            List<Nation.ProductionOrder> orders = nation.getProductionOrders();
            if (orders.isEmpty()) {
                continue;
            }
            activeNations.add(nation.getId());

            EnumMap<FactoryKind, Nation.ProductionOrder> heads = new EnumMap<>(FactoryKind.class);
            for (Nation.ProductionOrder order : orders) {
                heads.putIfAbsent(order.getFactory(), order);
            }

            int stepTicks = Math.max(20, (int) Math.round(20.0D * nation.getFactorySpeedMultiplier()));
            List<Nation.ProductionOrder> completed = null;
            for (Nation.ProductionOrder head : heads.values()) {
                head.advance(stepTicks);
                dirty = true;
                if (head.isDone()) {
                    if (completed == null) {
                        completed = new ArrayList<>();
                    }
                    completed.add(head);
                }
            }

            if (completed != null) {
                for (Nation.ProductionOrder done : completed) {
                    orders.remove(done);
                    nation.addFactoryStorage(
                            done.getFactory(),
                            done.getEntryId(),
                            done.getDisplayName(),
                            done.isVehicle(),
                            done.getOutputCount()
                    );
                    Component notify = Component.translatable(
                            "politmod.msg.factory_completed",
                            done.getDisplayName(),
                            done.getOutputCount()
                    );
                    for (UUID memberId : nation.getMembers().keySet()) {
                        ServerPlayer member = server.getPlayerList().getPlayer(memberId);
                        if (member != null) {
                            member.displayClientMessage(notify, true);
                        }
                    }
                }
            }
        }

        if (dirty) {
            setDirty();
        }
        return activeNations;
    }

    public ActionResult upgradeBuilding(ServerPlayer actor, NationBuilding building) {
        Nation nation = getNationByMember(actor.getUUID());
        if (nation == null) {
            return ActionResult.fail("politmod.msg.not_in_nation");
        }
        NationRole role = nation.getRole(actor.getUUID());
        if (role == null || !role.canClaim()) {
            return ActionResult.fail("politmod.msg.no_permission");
        }
        int curLevel = nation.getBuildingLevel(building);
        if (curLevel >= building.getMaxLevel()) {
            return ActionResult.fail("politmod.msg.building_max_level");
        }

        long cost = building.getCostForNextLevel(curLevel);
        Map<CityResource, Integer> resCost = building.getResourceCostForNextLevel(curLevel);
        ActionResult payErr = checkAndPayBuildCost(nation, actor, cost, resCost);
        if (payErr != null) {
            return payErr;
        }
        int nextLevel = curLevel + 1;
        nation.setBuildingLevel(building, nextLevel);
        setDirty();
        return ActionResult.ok("politmod.msg.building_upgraded", Component.translatable(building.getTitleKey()), nextLevel);
    }

    public ActionResult upgradeProducer(ServerPlayer actor, ResourceProducer producer) {
        Nation nation = getNationByMember(actor.getUUID());
        if (nation == null) {
            return ActionResult.fail("politmod.msg.not_in_nation");
        }
        NationRole role = nation.getRole(actor.getUUID());
        if (role == null || !role.canClaim()) {
            return ActionResult.fail("politmod.msg.no_permission");
        }
        if (!producer.isAvailable()) {
            return ActionResult.fail("politmod.msg.sbw_missing");
        }
        int curLevel = nation.getProducerLevel(producer);
        if (curLevel >= ResourceProducer.MAX_LEVEL) {
            return ActionResult.fail("politmod.msg.building_max_level");
        }

        long cost = producer.getCoinCostForNextLevel(curLevel);
        Map<CityResource, Integer> resCost = producer.getResourceCostForNextLevel(curLevel);
        ActionResult payErr = checkAndPayBuildCost(nation, actor, cost, resCost);
        if (payErr != null) {
            return payErr;
        }
        int nextLevel = curLevel + 1;
        nation.setProducerLevel(producer, nextLevel);
        setDirty();
        return ActionResult.ok("politmod.msg.building_upgraded", Component.translatable(producer.getTitleKey()), nextLevel);
    }

    public ActionResult upgradeSmelter(ServerPlayer actor, int slotIndex) {
        Nation nation = getNationByMember(actor.getUUID());
        if (nation == null) {
            return ActionResult.fail("politmod.msg.not_in_nation");
        }
        NationRole role = nation.getRole(actor.getUUID());
        if (role == null || !role.canClaim()) {
            return ActionResult.fail("politmod.msg.no_permission");
        }
        int maxSmelters = PolitConfig.MAX_SMELTERS.get();
        if (slotIndex < 0 || slotIndex >= maxSmelters || slotIndex > nation.getSmelterLevels().size()) {
            return ActionResult.fail("politmod.msg.invalid_amount");
        }
        int curLevel = nation.getSmelterLevel(slotIndex);
        if (curLevel >= 3) {
            return ActionResult.fail("politmod.msg.building_max_level");
        }

        long cost = Nation.getSmelterCoinCost(slotIndex, curLevel);
        Map<CityResource, Integer> resCost = Nation.getSmelterResourceCost(slotIndex, curLevel);
        ActionResult payErr = checkAndPayBuildCost(nation, actor, cost, resCost);
        if (payErr != null) {
            return payErr;
        }
        int nextLevel = curLevel + 1;
        nation.setSmelterLevel(slotIndex, nextLevel);
        setDirty();
        return ActionResult.ok("politmod.msg.smelter_upgraded", slotIndex + 1, nextLevel);
    }

    public ActionResult depositResource(ServerPlayer actor, CityResource resource, int amount) {
        Nation nation = getNationByMember(actor.getUUID());
        if (nation == null) {
            return ActionResult.fail("politmod.msg.not_in_nation");
        }
        if (amount <= 0) {
            return ActionResult.fail("politmod.msg.invalid_amount");
        }
        Item item = resource.getItem();
        if (item == Items.AIR) {
            return ActionResult.fail("politmod.msg.sbw_missing");
        }
        int taken = takeFromInventory(actor, item, amount);
        if (taken <= 0) {
            return ActionResult.fail("politmod.msg.warehouse_none_in_inv", resource.getDisplayName());
        }
        nation.addResource(resource, taken);
        setDirty();
        return ActionResult.ok("politmod.msg.warehouse_deposited", resource.getDisplayName(), taken);
    }

    public ActionResult depositAllResources(ServerPlayer actor) {
        Nation nation = getNationByMember(actor.getUUID());
        if (nation == null) {
            return ActionResult.fail("politmod.msg.not_in_nation");
        }
        int totalMoved = 0;
        for (CityResource r : CityResource.values()) {
            Item item = r.getItem();
            if (item == Items.AIR) {
                continue;
            }
            int taken = takeFromInventory(actor, item, Integer.MAX_VALUE);
            if (taken > 0) {
                nation.addResource(r, taken);
                totalMoved += taken;
            }
        }
        if (totalMoved <= 0) {
            return ActionResult.fail("politmod.msg.warehouse_nothing_to_deposit");
        }
        setDirty();
        return ActionResult.ok("politmod.msg.warehouse_deposited_all", totalMoved);
    }

    public ActionResult withdrawResource(ServerPlayer actor, CityResource resource, int amount) {
        Nation nation = getNationByMember(actor.getUUID());
        if (nation == null) {
            return ActionResult.fail("politmod.msg.not_in_nation");
        }
        if (amount <= 0) {
            return ActionResult.fail("politmod.msg.invalid_amount");
        }
        Item item = resource.getItem();
        if (item == Items.AIR) {
            return ActionResult.fail("politmod.msg.sbw_missing");
        }
        int taken = nation.takeResource(resource, amount);
        if (taken <= 0) {
            return ActionResult.fail("politmod.msg.warehouse_empty_res", resource.getDisplayName());
        }
        int rem = taken;
        int maxStack = Math.max(1, item.getMaxStackSize());
        while (rem > 0) {
            int give = Math.min(maxStack, rem);
            ItemStack st = new ItemStack(item, give);
            if (!actor.getInventory().add(st)) {
                actor.drop(st, false);
            }
            rem -= give;
        }
        setDirty();
        return ActionResult.ok("politmod.msg.warehouse_withdrawn", resource.getDisplayName(), taken);
    }

    public ActionResult sellResource(ServerPlayer actor, CityResource resource, int amount) {
        Nation nation = getNationByMember(actor.getUUID());
        if (nation == null) {
            return ActionResult.fail("politmod.msg.not_in_nation");
        }
        NationRole role = nation.getRole(actor.getUUID());
        if (role == null || !role.canClaim()) {
            return ActionResult.fail("politmod.msg.no_permission");
        }
        if (amount <= 0) {
            return ActionResult.fail("politmod.msg.invalid_amount");
        }
        int taken = nation.takeResource(resource, amount);
        if (taken <= 0) {
            return ActionResult.fail("politmod.msg.warehouse_empty_res", resource.getDisplayName());
        }
        long earned = Math.max(1L, Math.round(taken * resource.getSellPriceEach() * nation.getSellBonusMultiplier()));
        nation.addTreasury(earned);
        setDirty();
        return ActionResult.ok("politmod.msg.warehouse_sold", resource.getDisplayName(), taken, earned);
    }

    /**
     * Checks both PolitCoins and required resources (City Warehouse + player inventory) before consuming any of them.
     */
    @Nullable
    private ActionResult checkAndPayBuildCost(Nation nation, ServerPlayer actor, long coinCost, Map<CityResource, Integer> resCost) {
        long treasuryAvail = nation.getTreasury();
        long walletAvail = getCoins(actor.getUUID());
        if (coinCost > 0L && treasuryAvail < coinCost && walletAvail < coinCost) {
            return ActionResult.fail("politmod.msg.not_enough_coins", coinCost);
        }

        for (Map.Entry<CityResource, Integer> entry : resCost.entrySet()) {
            CityResource r = entry.getKey();
            int needed = entry.getValue();
            if (needed <= 0 || !r.isAvailable()) {
                continue;
            }
            int have = nation.getResourceAmount(r) + countInInventory(actor, r.getItem());
            if (have < needed) {
                return ActionResult.fail("politmod.msg.not_enough_resource", r.getDisplayName(), needed, have);
            }
        }

        // Everything verified: deduct PolitCoins (treasury first, then wallet)
        if (coinCost > 0L) {
            if (!nation.spendTreasury(coinCost)) {
                spendCoins(actor.getUUID(), coinCost);
            }
        }

        // Deduct resources (City Warehouse first, remainder from player inventory)
        for (Map.Entry<CityResource, Integer> entry : resCost.entrySet()) {
            CityResource r = entry.getKey();
            int needed = entry.getValue();
            if (needed <= 0 || !r.isAvailable()) {
                continue;
            }
            int fromWarehouse = nation.takeResource(r, needed);
            int rem = needed - fromWarehouse;
            if (rem > 0) {
                takeFromInventory(actor, r.getItem(), rem);
            }
        }
        return null;
    }

    private static int countInInventory(ServerPlayer player, Item item) {
        int total = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (!st.isEmpty() && st.is(item)) {
                total += st.getCount();
            }
        }
        return total;
    }

    private static int takeFromInventory(ServerPlayer player, Item item, int amount) {
        int remaining = amount;
        for (int i = 0; i < player.getInventory().getContainerSize() && remaining > 0; i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (!st.isEmpty() && st.is(item)) {
                int take = Math.min(remaining, st.getCount());
                st.shrink(take);
                remaining -= take;
            }
        }
        return amount - remaining;
    }

    public int getDayCycleRemainingSeconds() {
        int total = Math.max(15, PolitConfig.RESOURCE_DAY_CYCLE_SECONDS.get());
        return Math.max(0, total - dayCycleSecondsElapsed);
    }

    public boolean advanceDayCycleOneSecond(MinecraftServer server) {
        dayCycleSecondsElapsed++;
        int cycleSeconds = Math.max(15, PolitConfig.RESOURCE_DAY_CYCLE_SECONDS.get());
        if (dayCycleSecondsElapsed >= cycleSeconds) {
            dayCycleSecondsElapsed = 0;
            runDailyResourceProduction(server);
            return true;
        }
        return false;
    }

    public int runDailyResourceProduction(MinecraftServer server) {
        int producedNations = 0;
        for (Nation nation : nationsById.values()) {
            if (nation.getProducerLevels().isEmpty()) {
                continue;
            }
            int totalProduced = 0;
            for (Map.Entry<ResourceProducer, Integer> e : nation.getProducerLevels().entrySet()) {
                ResourceProducer p = e.getKey();
                int lvl = e.getValue();
                if (lvl > 0 && p.isAvailable()) {
                    int amt = p.getDailyAmount(lvl);
                    nation.addResource(p.getOutput(), amt);
                    totalProduced += amt;
                }
            }
            if (totalProduced > 0) {
                producedNations++;
                Component msg = Component.translatable("politmod.msg.daily_mining_done", totalProduced);
                for (UUID memberId : nation.getMembers().keySet()) {
                    ServerPlayer member = server.getPlayerList().getPlayer(memberId);
                    if (member != null) {
                        member.displayClientMessage(msg, true);
                    }
                }
            }
        }
        setDirty();
        return producedNations;
    }

    /**
     * Converts raw ores in each nation's City Warehouse into ingots according to built Smelters and their levels.
     */
    public Set<UUID> tickSmelters(MinecraftServer server) {
        Set<UUID> smeltedNations = new HashSet<>();
        boolean dirty = false;

        for (Nation nation : nationsById.values()) {
            int capacity = nation.getSmeltingBatchPerTick();
            if (capacity <= 0) {
                continue;
            }
            int remaining = capacity;
            for (CityResource rawOre : CityResource.values()) {
                if (remaining <= 0) {
                    break;
                }
                if (!rawOre.isRawOre() || !rawOre.isAvailable()) {
                    continue;
                }
                CityResource ingot = rawOre.getSmeltsInto();
                if (ingot == null || !ingot.isAvailable()) {
                    continue;
                }
                int available = nation.getResourceAmount(rawOre);
                if (available <= 0) {
                    continue;
                }
                int smelt = Math.min(remaining, available);
                nation.takeResource(rawOre, smelt);
                nation.addResource(ingot, smelt);
                remaining -= smelt;
                dirty = true;
                smeltedNations.add(nation.getId());
            }
        }

        if (dirty) {
            setDirty();
        }
        return smeltedNations;
    }

    /**
     * Pays passive PolitCoins treasury income for nations with active Economy buildings and >= 1 online member.
     */
    public Set<UUID> tickEconomyIncome(MinecraftServer server) {
        Set<UUID> paidNations = new HashSet<>();
        boolean dirty = false;

        for (Nation nation : nationsById.values()) {
            int onlineMembers = 0;
            for (UUID memberId : nation.getMembers().keySet()) {
                if (server.getPlayerList().getPlayer(memberId) != null) {
                    onlineMembers++;
                }
            }
            if (onlineMembers <= 0) {
                continue;
            }
            long income = nation.computeCycleIncome(onlineMembers);
            if (income <= 0L) {
                continue;
            }
            nation.addTreasury(income);
            dirty = true;
            paidNations.add(nation.getId());
        }

        if (dirty) {
            setDirty();
        }
        return paidNations;
    }

    public void updatePlayerName(ServerPlayer player) {
        ensureCoinAccount(player.getUUID());
        Nation nation = getNationByMember(player.getUUID());
        if (nation != null) {
            String currentName = player.getGameProfile().getName();
            if (!currentName.equals(nation.getMemberName(player.getUUID()))) {
                nation.updateMemberName(player.getUUID(), currentName);
                setDirty();
            }
        }
    }

    public List<PendingInvite> getPendingInvites(UUID playerId) {
        pruneExpiredInvites();
        return List.copyOf(invitesByTarget.getOrDefault(playerId, List.of()));
    }

    public PolitHudData buildHudData(ServerPlayer player) {
        ensureCoinAccount(player.getUUID());
        Nation own = getNationByMember(player.getUUID());
        Nation standing = getNationAt(player.serverLevel().dimension().location(), player.getBlockX() >> 4, player.getBlockZ() >> 4);

        boolean hasNation = own != null;
        String nName = hasNation ? own.getName() : "";
        String nTag = hasNation ? own.getTag() : "";
        int nColor = hasNation ? own.getColor() : 0xD4A843;
        NationRole role = hasNation ? own.getRole(player.getUUID()) : NationRole.CITIZEN;
        if (role == null) {
            role = NationRole.CITIZEN;
        }
        long treasury = hasNation ? own.getTreasury() : 0L;
        int claims = hasNation ? own.getClaims().size() : 0;
        int maxClaims = hasNation ? own.getMaxClaims() : 0;

        boolean inTerr = standing != null;
        String tTag = inTerr ? standing.getTag() : "";
        String tName = inTerr ? standing.getName() : "";
        int tColor = inTerr ? standing.getColor() : 0;

        return new PolitHudData(
                getCoins(player.getUUID()),
                hasNation,
                nName,
                nTag,
                nColor,
                role,
                treasury,
                claims,
                maxClaims,
                inTerr,
                tTag,
                tName,
                tColor
        );
    }

    public PolitSyncData buildSyncSnapshot(ServerPlayer player, MinecraftServer server) {
        updatePlayerName(player);
        pruneExpiredInvites();

        Nation ownNation = getNationByMember(player.getUUID());
        PolitSyncData.NationView nationView = null;
        if (ownNation != null) {
            List<PolitSyncData.MemberView> memberViews = new ArrayList<>();
            for (Map.Entry<UUID, NationRole> entry : ownNation.getMembers().entrySet()) {
                UUID pid = entry.getKey();
                boolean online = server.getPlayerList().getPlayer(pid) != null;
                memberViews.add(new PolitSyncData.MemberView(pid, ownNation.getMemberName(pid), entry.getValue(), online));
            }
            memberViews.sort(Comparator
                    .<PolitSyncData.MemberView>comparingInt(m -> -m.role().getRank())
                    .thenComparing(PolitSyncData.MemberView::name, String.CASE_INSENSITIVE_ORDER));

            EnumSet<FactoryKind> seenHeads = EnumSet.noneOf(FactoryKind.class);
            List<PolitSyncData.ProductionOrderView> orderViews = new ArrayList<>(ownNation.getProductionOrders().size());
            for (Nation.ProductionOrder order : ownNation.getProductionOrders()) {
                boolean isHead = seenHeads.add(order.getFactory());
                orderViews.add(new PolitSyncData.ProductionOrderView(
                        order.getOrderId(),
                        order.getFactory(),
                        order.getEntryId(),
                        order.getDisplayName(),
                        order.getOutputCount(),
                        order.getCoinCost(),
                        order.getProgressTicks(),
                        order.getTotalTicks(),
                        order.isVehicle(),
                        order.getOrderedByName(),
                        isHead
                ));
            }

            List<PolitSyncData.StorageItemView> storageViews = new ArrayList<>(ownNation.getFactoryStorage().size());
            for (Nation.FactoryStorageEntry st : ownNation.getFactoryStorage()) {
                storageViews.add(new PolitSyncData.StorageItemView(
                        st.getFactory(),
                        st.getEntryId(),
                        st.getDisplayName(),
                        st.isVehicle(),
                        st.getCount()
                ));
            }

            int onlineCount = 0;
            for (PolitSyncData.MemberView mv : memberViews) {
                if (mv.online()) {
                    onlineCount++;
                }
            }

            nationView = new PolitSyncData.NationView(
                    ownNation.getId(),
                    ownNation.getName(),
                    ownNation.getTag(),
                    ownNation.getColor(),
                    ownNation.getRole(player.getUUID()),
                    ownNation.getTreasury(),
                    ownNation.getClaims().size(),
                    ownNation.getMaxClaims(),
                    memberViews,
                    ownNation.getBuiltFactories(),
                    orderViews,
                    storageViews,
                    ownNation.getBuildingLevels(),
                    ownNation.getFactorySpeedMultiplier(),
                    ownNation.getFactoryCostMultiplier(),
                    ownNation.computeCycleIncome(onlineCount),
                    PolitConfig.ECONOMY_INCOME_INTERVAL_SECONDS.get(),
                    ownNation.getCityWarehouse(),
                    ownNation.getProducerLevels(),
                    ownNation.getSmelterLevels(),
                    getDayCycleRemainingSeconds(),
                    Math.max(15, PolitConfig.RESOURCE_DAY_CYCLE_SECONDS.get()),
                    ownNation.getSellBonusMultiplier(),
                    ownNation.getFlagPng()
            );
        }

        List<PolitSyncData.InviteView> inviteViews = new ArrayList<>();
        for (PendingInvite inv : invitesByTarget.getOrDefault(player.getUUID(), List.of())) {
            Nation targetNation = nationsById.get(inv.nationId());
            if (targetNation != null) {
                inviteViews.add(new PolitSyncData.InviteView(
                        targetNation.getId(),
                        targetNation.getName(),
                        targetNation.getTag(),
                        targetNation.getColor(),
                        inv.inviterName()
                ));
            }
        }

        List<PolitSyncData.OnlinePlayerView> invitablePlayers = new ArrayList<>();
        List<PolitSyncData.OnlinePlayerView> allOtherOnline = new ArrayList<>();
        for (ServerPlayer online : server.getPlayerList().getPlayers()) {
            if (!online.getUUID().equals(player.getUUID())) {
                PolitSyncData.OnlinePlayerView view = new PolitSyncData.OnlinePlayerView(online.getUUID(), online.getGameProfile().getName());
                allOtherOnline.add(view);
                if (!playerToNation.containsKey(online.getUUID())) {
                    invitablePlayers.add(view);
                }
            }
        }
        invitablePlayers.sort(Comparator.comparing(PolitSyncData.OnlinePlayerView::name, String.CASE_INSENSITIVE_ORDER));
        allOtherOnline.sort(Comparator.comparing(PolitSyncData.OnlinePlayerView::name, String.CASE_INSENSITIVE_ORDER));

        ResourceLocation dimension = player.serverLevel().dimension().location();
        ChunkPos center = player.chunkPosition();
        int radius = PolitSyncData.GRID_RADIUS;
        List<PolitSyncData.ChunkCellView> grid = new ArrayList<>(PolitSyncData.GRID_SIZE * PolitSyncData.GRID_SIZE);

        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) {
                int cx = center.x + dx;
                int cz = center.z + dz;
                Nation owner = getNationAt(dimension, cx, cz);
                if (owner != null) {
                    boolean isOwn = ownNation != null && owner.getId().equals(ownNation.getId());
                    grid.add(new PolitSyncData.ChunkCellView(cx, cz, true, isOwn, owner.getName(), owner.getTag(), owner.getColor()));
                } else {
                    grid.add(new PolitSyncData.ChunkCellView(cx, cz, false, false, "", "", 0));
                }
            }
        }

        long effectiveClaimCost = ownNation != null ? ownNation.getEffectiveClaimCost() : PolitConfig.CHUNK_CLAIM_COST.get();
        int buyerBonusIndex = BuyerCatalog.getDailyBonusIndex(player.serverLevel().getDayTime() / 24000L);
        return new PolitSyncData(
                nationView,
                getCoins(player.getUUID()),
                PolitConfig.NATION_CREATE_COST.get(),
                effectiveClaimCost,
                inviteViews,
                invitablePlayers,
                allOtherOnline,
                center.x,
                center.z,
                dimension.getPath(),
                grid,
                buyerBonusIndex
        );
    }

    public ActionResult sellToBuyer(ServerPlayer player, ResourceLocation itemId, int requestedAmount) {
        BuyerCatalog.ResolvedEntry entry = BuyerCatalog.findAvailableEntry(itemId);
        if (entry == null) {
            return ActionResult.fail("politmod.msg.buyer_invalid_item");
        }

        int owned = 0;
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && stack.getItem() == entry.item()) {
                owned += stack.getCount();
            }
        }
        if (owned <= 0) {
            return ActionResult.fail("politmod.msg.buyer_no_items");
        }

        int toSell = requestedAmount <= 0 ? owned : Math.min(owned, requestedAmount);
        int remaining = toSell;
        for (int i = 0; i < inv.getContainerSize() && remaining > 0; i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && stack.getItem() == entry.item()) {
                int take = Math.min(remaining, stack.getCount());
                stack.shrink(take);
                remaining -= take;
            }
        }
        inv.setChanged();
        player.inventoryMenu.broadcastChanges();

        List<BuyerCatalog.ResolvedEntry> available = BuyerCatalog.getAvailableEntries();
        int bonusIdx = BuyerCatalog.getDailyBonusIndex(player.serverLevel().getDayTime() / 24000L);
        boolean isBonus = bonusIdx >= 0 && bonusIdx < available.size()
                && available.get(bonusIdx).itemId().equals(entry.itemId());
        int unitPrice = BuyerCatalog.computeUnitPrice(entry.basePrice(), isBonus);
        long earned = (long) toSell * unitPrice;

        addCoins(player.getUUID(), earned);
        setDirty();
        return ActionResult.ok("politmod.msg.buyer_sold", toSell, entry.item().getDescription().getString(), earned);
    }

    public AdminSyncData buildAdminSnapshot(ServerPlayer player) {
        Nation own = getNationByMember(player.getUUID());
        int totalClaims = nationsById.values().stream().mapToInt(n -> n.getClaims().size()).sum();
        return new AdminSyncData(
                PolitConfig.RESOURCE_DAY_CYCLE_SECONDS.get(),
                getDayCycleRemainingSeconds(),
                PolitConfig.ECONOMY_INCOME_INTERVAL_SECONDS.get(),
                PolitConfig.FACTORY_TIME_MULTIPLIER.get(),
                PolitConfig.FACTORY_PRICE_MULTIPLIER.get(),
                PolitConfig.BASE_CLAIM_LIMIT.get(),
                PolitConfig.CLAIMS_PER_MEMBER.get(),
                PolitConfig.NATION_CREATE_COST.get(),
                PolitConfig.CHUNK_CLAIM_COST.get(),
                PolitConfig.ALLOW_NON_ADJACENT_CLAIMS.get(),
                nationsById.size(),
                totalClaims,
                getCoins(player.getUUID()),
                own != null ? own.getTreasury() : 0L,
                own != null
        );
    }

    public int finishAllFactoryOrders(MinecraftServer server) {
        int finishedCount = 0;
        for (Nation nation : nationsById.values()) {
            List<Nation.ProductionOrder> orders = nation.getProductionOrders();
            if (orders.isEmpty()) {
                continue;
            }
            for (Nation.ProductionOrder done : orders) {
                nation.addFactoryStorage(
                        done.getFactory(),
                        done.getEntryId(),
                        done.getDisplayName(),
                        done.isVehicle(),
                        done.getOutputCount()
                );
                finishedCount++;
            }
            orders.clear();
        }
        if (finishedCount > 0) {
            setDirty();
        }
        return finishedCount;
    }

    public ActionResult handleAdminAction(ServerPlayer sender, String action, int intArg, double doubleArg) {
        MinecraftServer server = sender.getServer();
        switch (action) {
            case "trigger_day" -> {
                dayCycleSecondsElapsed = 0;
                int prodNations = runDailyResourceProduction(server);
                Set<UUID> smelted = tickSmelters(server);
                setDirty();
                return ActionResult.ok("politmod.msg.admin_day_triggered", Math.max(prodNations, smelted.size()));
            }
            case "trigger_eco" -> {
                Set<UUID> paid = tickEconomyIncome(server);
                return ActionResult.ok("politmod.msg.admin_eco_triggered", paid.size());
            }
            case "finish_factories" -> {
                int count = finishAllFactoryOrders(server);
                return ActionResult.ok("politmod.msg.admin_factories_finished", count);
            }
            case "set_day_cycle" -> {
                int clamped = Math.max(15, Math.min(86400, intArg));
                PolitConfig.RESOURCE_DAY_CYCLE_SECONDS.set(clamped);
                PolitConfig.SPEC.save();
                return ActionResult.ok("politmod.msg.admin_day_cycle_set", clamped);
            }
            case "set_eco_interval" -> {
                int clamped = Math.max(10, Math.min(3600, intArg));
                PolitConfig.ECONOMY_INCOME_INTERVAL_SECONDS.set(clamped);
                PolitConfig.SPEC.save();
                return ActionResult.ok("politmod.msg.admin_eco_interval_set", clamped);
            }
            case "set_factory_time" -> {
                double clamped = Math.max(0.0D, Math.min(50.0D, Math.round(doubleArg * 100.0D) / 100.0D));
                PolitConfig.FACTORY_TIME_MULTIPLIER.set(clamped);
                PolitConfig.SPEC.save();
                return ActionResult.ok("politmod.msg.admin_factory_time_set", String.format(java.util.Locale.ROOT, "%.2f", clamped));
            }
            case "set_factory_price" -> {
                double clamped = Math.max(0.0D, Math.min(50.0D, Math.round(doubleArg * 100.0D) / 100.0D));
                PolitConfig.FACTORY_PRICE_MULTIPLIER.set(clamped);
                PolitConfig.SPEC.save();
                return ActionResult.ok("politmod.msg.admin_factory_price_set", String.format(java.util.Locale.ROOT, "%.2f", clamped));
            }
            case "set_base_claims" -> {
                int clamped = Math.max(1, Math.min(5000, intArg));
                PolitConfig.BASE_CLAIM_LIMIT.set(clamped);
                PolitConfig.SPEC.save();
                return ActionResult.ok("politmod.msg.admin_base_claims_set", clamped);
            }
            case "set_member_claims" -> {
                int clamped = Math.max(0, Math.min(5000, intArg));
                PolitConfig.CLAIMS_PER_MEMBER.set(clamped);
                PolitConfig.SPEC.save();
                return ActionResult.ok("politmod.msg.admin_member_claims_set", clamped);
            }
            case "set_create_cost" -> {
                long clamped = Math.max(0L, intArg);
                PolitConfig.NATION_CREATE_COST.set(clamped);
                PolitConfig.SPEC.save();
                return ActionResult.ok("politmod.msg.admin_create_cost_set", clamped);
            }
            case "set_claim_cost" -> {
                long clamped = Math.max(0L, intArg);
                PolitConfig.CHUNK_CLAIM_COST.set(clamped);
                PolitConfig.SPEC.save();
                return ActionResult.ok("politmod.msg.admin_claim_cost_set", clamped);
            }
            case "toggle_non_adjacent" -> {
                boolean next = !PolitConfig.ALLOW_NON_ADJACENT_CLAIMS.get();
                PolitConfig.ALLOW_NON_ADJACENT_CLAIMS.set(next);
                PolitConfig.SPEC.save();
                return ActionResult.ok("politmod.msg.admin_non_adjacent_set", next ? "ON" : "OFF");
            }
            case "give_coins" -> {
                long delta = Math.max(1L, intArg);
                addCoins(sender.getUUID(), delta);
                setDirty();
                return ActionResult.ok("politmod.msg.admin_coins_given", delta);
            }
            case "give_treasury" -> {
                Nation own = getNationByMember(sender.getUUID());
                if (own == null) {
                    return ActionResult.fail("politmod.msg.not_in_nation");
                }
                long delta = Math.max(1L, intArg);
                own.addTreasury(delta);
                setDirty();
                return ActionResult.ok("politmod.msg.admin_treasury_given", delta);
            }
            default -> {
                return ActionResult.fail("politmod.msg.admin_unknown_action");
            }
        }
    }

    private void pruneExpiredInvites() {
        if (invitesByTarget.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        boolean changed = false;
        Iterator<Map.Entry<UUID, List<PendingInvite>>> it = invitesByTarget.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, List<PendingInvite>> entry = it.next();
            boolean removed = entry.getValue().removeIf(inv -> inv.isExpired(now) || !nationsById.containsKey(inv.nationId()));
            if (removed) {
                changed = true;
            }
            if (entry.getValue().isEmpty()) {
                it.remove();
            }
        }
        if (changed) {
            setDirty();
        }
    }

    private static String normalizeTag(String rawTag, String fallbackName) {
        String source = (rawTag == null || rawTag.isBlank()) ? fallbackName : rawTag.trim();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < source.length() && sb.length() < 5; i++) {
            char c = source.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                sb.append(Character.toUpperCase(c));
            }
        }
        return sb.toString();
    }
}
