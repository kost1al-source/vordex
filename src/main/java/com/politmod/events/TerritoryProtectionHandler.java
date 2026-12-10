package com.politmod.events;

import com.politmod.PolitMod;
import com.politmod.config.PolitConfig;
import com.politmod.data.Nation;
import com.politmod.data.NationBuilding;
import com.politmod.data.NationSavedData;
import com.politmod.integration.MilitaryCatalog;
import com.politmod.integration.WarBotBridge;
import com.politmod.network.ModNetwork;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Enforces claimed-chunk protection and displays territory border notifications.
 */
@Mod.EventBusSubscriber(modid = PolitMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TerritoryProtectionHandler {
    private static final long NO_CHUNK = Long.MIN_VALUE;
    private static final Object2LongOpenHashMap<UUID> LAST_CHUNK = new Object2LongOpenHashMap<>();
    private static final Map<UUID, UUID> LAST_TERRITORY_OWNER = new HashMap<>();
    private static final Object2LongOpenHashMap<UUID> LAST_DENY_WARNING = new Object2LongOpenHashMap<>();
    private static int serverSecondTicker = 0;
    private static int economyCycleTicker = 0;
    private static int smelterCycleTicker = 0;
    private static int warBotPollTicker = 0;

    static {
        LAST_CHUNK.defaultReturnValue(NO_CHUNK);
        LAST_DENY_WARNING.defaultReturnValue(0L);
    }

    private TerritoryProtectionHandler() {
    }

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        Player player = event.getPlayer();
        Nation owner = getClaimOwner(serverLevel, event.getPos());
        if (owner != null && !isAllowed(player, owner)) {
            event.setCanceled(true);
            notifyDenied(player, owner);
        }
    }

    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (event.getEntity() instanceof Player player) {
            Nation owner = getClaimOwner(serverLevel, event.getPos());
            if (owner != null && !isAllowed(player, owner)) {
                event.setCanceled(true);
                notifyDenied(player, owner);
            }
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        Player player = event.getEntity();
        Nation owner = getClaimOwner(serverLevel, event.getPos());
        if (owner != null && !isAllowed(player, owner)) {
            event.setUseBlock(Event.Result.DENY);
            notifyDenied(player, owner);
        }
    }

    @SubscribeEvent
    public static void onFarmlandTrample(BlockEvent.FarmlandTrampleEvent event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        Nation owner = getClaimOwner(serverLevel, event.getPos());
        if (owner == null) {
            return;
        }
        if (event.getEntity() instanceof Player player) {
            if (!isAllowed(player, owner)) {
                event.setCanceled(true);
            }
        } else {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
        if (!PolitConfig.PROTECT_EXPLOSIONS.get()) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        NationSavedData data = NationSavedData.get(serverLevel.getServer());
        ResourceLocation dim = serverLevel.dimension().location();
        event.getAffectedBlocks().removeIf(pos -> {
            Nation owner = data.getNationAt(dim, pos.getX() >> 4, pos.getZ() >> 4);
            return owner != null && !data.isNationInActiveBattle(owner.getId());
        });
    }

    @SubscribeEvent
    public static void onLivingAttack(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim)) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer attacker) || attacker == victim) {
            return;
        }
        ServerLevel level = victim.serverLevel();
        NationSavedData data = NationSavedData.get(level.getServer());
        Nation territoryOwner = data.getNationAt(level.dimension().location(), victim.getBlockX() >> 4, victim.getBlockZ() >> 4);
        if (territoryOwner == null) {
            return; // Вне приватов PvP свободно
        }
        Nation attNation = data.getNationByMember(attacker.getUUID());
        Nation vicNation = data.getNationByMember(victim.getUUID());
        if (attNation != null && vicNation != null && data.isWarBattleActiveBetween(attNation.getId(), vicNation.getId())) {
            return; // Во время активной битвы PvP разрешено
        }
        event.setCanceled(true);
        attacker.displayClientMessage(Component.translatable("politmod.msg.pvp_protected").withStyle(ChatFormatting.RED), true);
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }

        int cx = player.getBlockX() >> 4;
        int cz = player.getBlockZ() >> 4;
        NationSavedData data = NationSavedData.get(player.getServer());
        ResourceLocation dim = player.serverLevel().dimension().location();

        // Civilian building home-territory passive bonuses (checked once every 40 ticks)
        if (player.tickCount % 40 == 0) {
            Nation standing = data.getNationAt(dim, cx, cz);
            if (standing != null && standing.isMember(player.getUUID())) {
                int defenseLvl = standing.getBuildingLevel(NationBuilding.DEFENSE_HQ);
                if (defenseLvl >= 2) {
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 70, 0, true, false, false));
                }
                int housingLvl = standing.getBuildingLevel(NationBuilding.HOUSING);
                if (housingLvl > 0 && player.getHealth() < player.getMaxHealth()) {
                    int healPeriodTicks = housingLvl == 1 ? 160 : (housingLvl == 2 ? 120 : 80);
                    if (player.tickCount % healPeriodTicks == 0) {
                        player.heal(1.0F);
                    }
                }
            }
        }

        if (!PolitConfig.SHOW_TERRITORY_NOTIFICATIONS.get()) {
            return;
        }

        long packedChunk = ChunkPos.asLong(cx, cz);
        UUID playerId = player.getUUID();
        if (LAST_CHUNK.getLong(playerId) == packedChunk) {
            return;
        }
        LAST_CHUNK.put(playerId, packedChunk);

        Nation owner = data.getNationAt(dim, cx, cz);
        UUID newOwnerId = owner == null ? null : owner.getId();
        UUID oldOwnerId = LAST_TERRITORY_OWNER.get(playerId);

        if (!Objects.equals(newOwnerId, oldOwnerId)) {
            LAST_TERRITORY_OWNER.put(playerId, newOwnerId);
            ModNetwork.sendHud(player);
            if (owner != null) {
                player.displayClientMessage(
                        Component.translatable("politmod.msg.territory_enter", owner.getTag(), owner.getName())
                                .withStyle(style -> style.withColor(owner.getColor())),
                        true
                );
            } else if (oldOwnerId != null) {
                player.displayClientMessage(
                        Component.translatable("politmod.msg.territory_wilderness")
                                .withStyle(ChatFormatting.GRAY),
                        true
                );
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LAST_CHUNK.removeLong(player.getUUID());
            LAST_TERRITORY_OWNER.remove(player.getUUID());
            ModNetwork.sendHud(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LAST_CHUNK.removeLong(player.getUUID());
            ModNetwork.sendHud(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LAST_CHUNK.removeLong(player.getUUID());
            LAST_TERRITORY_OWNER.remove(player.getUUID());
            ModNetwork.sendHud(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        LAST_CHUNK.removeLong(id);
        LAST_TERRITORY_OWNER.remove(id);
        LAST_DENY_WARNING.removeLong(id);
        ModNetwork.clearUiActive(id);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        NationSavedData.get(server).tickBuildingAnimations();

        serverSecondTicker++;
        if (serverSecondTicker < 20) {
            return;
        }
        serverSecondTicker = 0;

        NationSavedData data = NationSavedData.get(server);
        Set<UUID> activeNations = data.tickFactories(server);
        if (!activeNations.isEmpty()) {
            ModNetwork.syncActiveUiViewers(server, data, activeNations);
        }

        if (data.advanceDayCycleOneSecond(server)) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                ModNetwork.sendSync(player, null);
            }
        }

        smelterCycleTicker++;
        if (smelterCycleTicker >= 4) {
            smelterCycleTicker = 0;
            Set<UUID> smeltedNations = data.tickSmelters(server);
            if (!smeltedNations.isEmpty()) {
                ModNetwork.syncActiveUiViewers(server, data, smeltedNations);
            }
        }

        economyCycleTicker++;
        int interval = Math.max(10, PolitConfig.ECONOMY_INCOME_INTERVAL_SECONDS.get());
        if (economyCycleTicker >= interval) {
            economyCycleTicker = 0;
            Set<UUID> paidNations = data.tickEconomyIncome(server);
            if (!paidNations.isEmpty()) {
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                    Nation n = data.getNationByMember(player.getUUID());
                    if (n != null && paidNations.contains(n.getId())) {
                        ModNetwork.sendHud(player);
                    }
                }
                ModNetwork.syncActiveUiViewers(server, data, paidNations);
            }
        }

        data.tickWarBattles(server);
        warBotPollTicker++;
        if (warBotPollTicker >= 15) {
            warBotPollTicker = 0;
            WarBotBridge.pollWarsAsync(server);
            WarBotBridge.syncNationsAsync(server);
        }
    }

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        MilitaryCatalog.invalidateCache();
    }

    private static boolean isAllowed(Player player, Nation owner) {
        if (owner.isMember(player.getUUID()) || (player.hasPermissions(2) && player.isCreative())) {
            return true;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            NationSavedData data = NationSavedData.get(serverPlayer.getServer());
            Nation playerNation = data.getNationByMember(player.getUUID());
            return playerNation != null && data.isWarBattleActiveBetween(playerNation.getId(), owner.getId());
        }
        return false;
    }

    @Nullable
    private static Nation getClaimOwner(ServerLevel level, BlockPos pos) {
        return NationSavedData.get(level.getServer())
                .getNationAt(level.dimension().location(), pos.getX() >> 4, pos.getZ() >> 4);
    }

    private static void notifyDenied(Player player, Nation owner) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        long now = System.currentTimeMillis();
        UUID id = serverPlayer.getUUID();
        if (now - LAST_DENY_WARNING.getLong(id) >= 1500L) {
            LAST_DENY_WARNING.put(id, now);
            serverPlayer.displayClientMessage(
                    Component.translatable("politmod.msg.territory_protected", owner.getName())
                            .withStyle(ChatFormatting.RED),
                    true
            );
        }
    }
}
