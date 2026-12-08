package com.politmod.events;

import com.politmod.PolitMod;
import com.politmod.config.PolitConfig;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.world.ForgeChunkManager;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Optimizes Superb Warfare heavy ordnance:
 * 1) Coalesces dense multi-rocket / rapid-shell salvos into a single carrier entity in flight.
 * 2) Force-loads chunks along each active carrier's trajectory with shared deduplicated tickets
 *    and lookahead so shells and missiles travel beyond player view distance and explode on target.
 */
@Mod.EventBusSubscriber(modid = PolitMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ProjectileSalvoHandler {
    private static final String SBW_MODID = "superbwarfare";
    private static final UUID TICKET_OWNER = UUID.nameUUIDFromBytes("politmod_ordnance_chunk_loader".getBytes(StandardCharsets.UTF_8));
    private static final double MAX_MERGE_DIST_SQ = 100.0D; // 10 blocks radius for multi-tube pods
    private static final double MIN_DIRECTION_DOT = 0.85D;
    private static final int MAX_CARRIER_LIFETIME_TICKS = 1200;

    private static boolean reflectionInit = false;
    @Nullable private static Class<?> cFastThrowable;
    @Nullable private static Class<?> cBounceProjectile;
    @Nullable private static Class<?> cGrapeshot;
    @Nullable private static Method mGetDamage;
    @Nullable private static Method mSetDamage;
    @Nullable private static Method mGetExplosionDamage;
    @Nullable private static Method mSetExplosionDamage;
    @Nullable private static Method mGetExplosionRadius;
    @Nullable private static Method mSetExplosionRadius;

    private record ForcedChunkKey(ResourceKey<Level> dimension, int cx, int cz) {}

    private static final class CarrierState {
        final Projectile entity;
        final EntityType<?> type;
        @Nullable final UUID ownerId;
        final float baseDamage;
        final float baseExplosionDamage;
        final float baseExplosionRadius;
        final long spawnTick;
        long lastMergeTick;
        int mergedCount = 1;

        CarrierState(
                Projectile entity,
                @Nullable UUID ownerId,
                float baseDamage,
                float baseExplosionDamage,
                float baseExplosionRadius,
                long nowTick
        ) {
            this.entity = entity;
            this.type = entity.getType();
            this.ownerId = ownerId;
            this.baseDamage = baseDamage;
            this.baseExplosionDamage = baseExplosionDamage;
            this.baseExplosionRadius = baseExplosionRadius;
            this.spawnTick = nowTick;
            this.lastMergeTick = nowTick;
        }
    }

    private static final Map<Integer, CarrierState> ACTIVE_CARRIERS = new LinkedHashMap<>();
    private static final Map<ForcedChunkKey, Long> FORCED_CHUNKS = new HashMap<>();

    private ProjectileSalvoHandler() {
    }

    private static void ensureReflection() {
        if (reflectionInit) {
            return;
        }
        reflectionInit = true;
        if (!ModList.get().isLoaded(SBW_MODID)) {
            return;
        }
        try {
            cFastThrowable = Class.forName("com.atsuishio.superbwarfare.entity.projectile.FastThrowableProjectile");
            mGetDamage = cFastThrowable.getMethod("getDamage");
            mSetDamage = cFastThrowable.getMethod("setDamage", float.class);
            mGetExplosionDamage = cFastThrowable.getMethod("getExplosionDamage");
            mSetExplosionDamage = cFastThrowable.getMethod("setExplosionDamage", float.class);
            mGetExplosionRadius = cFastThrowable.getMethod("getExplosionRadius");
            mSetExplosionRadius = cFastThrowable.getMethod("setExplosionRadius", float.class);
        } catch (Throwable t) {
            PolitMod.LOGGER.warn("PolitMod projectile salvo reflection init failed: {}", t.toString());
            cFastThrowable = null;
        }
        try {
            cBounceProjectile = Class.forName("com.atsuishio.superbwarfare.entity.projectile.BounceProjectile");
        } catch (Throwable ignored) {
            cBounceProjectile = null;
        }
        try {
            cGrapeshot = Class.forName("com.atsuishio.superbwarfare.entity.projectile.GrapeshotEntity");
        } catch (Throwable ignored) {
            cGrapeshot = null;
        }
    }

    private static boolean isEligibleOrdnance(Entity entity) {
        if (!(entity instanceof Projectile) || entity.level().isClientSide) {
            return false;
        }
        ensureReflection();
        if (cFastThrowable == null || !cFastThrowable.isInstance(entity)) {
            return false;
        }
        if (cBounceProjectile != null && cBounceProjectile.isInstance(entity)) {
            return false;
        }
        return cGrapeshot == null || !cGrapeshot.isInstance(entity);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (!PolitConfig.PROJECTILE_CHUNK_LOADING.get() && !PolitConfig.PROJECTILE_SALVO_COALESCING.get()) {
            return;
        }
        Entity incoming = event.getEntity();
        if (!isEligibleOrdnance(incoming)) {
            return;
        }

        Projectile proj = (Projectile) incoming;
        long now = level.getGameTime();
        Entity owner = proj.getOwner();
        UUID ownerId = owner != null ? owner.getUUID() : null;

        if (PolitConfig.PROJECTILE_SALVO_COALESCING.get()) {
            CarrierState carrier = findMatchingCarrier(level, proj, ownerId, now);
            if (carrier != null) {
                mergeIntoCarrier(carrier, now);
                event.setCanceled(true);
                return;
            }
        }

        float dmg = readFloat(proj, mGetDamage, 0f);
        float expDmg = readFloat(proj, mGetExplosionDamage, 0f);
        float expRad = readFloat(proj, mGetExplosionRadius, 0f);
        ACTIVE_CARRIERS.put(proj.getId(), new CarrierState(proj, ownerId, dmg, expDmg, expRad, now));
    }

    @Nullable
    private static CarrierState findMatchingCarrier(
            ServerLevel level,
            Projectile incoming,
            @Nullable UUID ownerId,
            long now
    ) {
        int windowTicks = PolitConfig.SALVO_WINDOW_TICKS.get();
        int maxStack = PolitConfig.SALVO_MAX_STACK.get();
        Vec3 inPos = incoming.position();
        Vec3 inVel = incoming.getDeltaMovement();
        double inSpeedSq = inVel.lengthSqr();
        Vec3 inDir = inSpeedSq > 1.0e-6D ? inVel.normalize() : Vec3.ZERO;

        for (CarrierState candidate : ACTIVE_CARRIERS.values()) {
            Projectile cProj = candidate.entity;
            if (!cProj.isAlive() || cProj.isRemoved() || cProj.level() != level) {
                continue;
            }
            if (candidate.type != incoming.getType() || !Objects.equals(candidate.ownerId, ownerId)) {
                continue;
            }
            if (candidate.mergedCount >= maxStack || now - candidate.lastMergeTick > windowTicks) {
                continue;
            }
            if (cProj.position().distanceToSqr(inPos) > MAX_MERGE_DIST_SQ) {
                continue;
            }
            if (inSpeedSq > 1.0e-6D) {
                Vec3 cVel = cProj.getDeltaMovement();
                double cSpeedSq = cVel.lengthSqr();
                if (cSpeedSq > 1.0e-6D && cVel.normalize().dot(inDir) < MIN_DIRECTION_DOT) {
                    continue;
                }
            }
            return candidate;
        }
        return null;
    }

    private static void mergeIntoCarrier(CarrierState carrier, long now) {
        carrier.mergedCount++;
        carrier.lastMergeTick = now;
        int n = carrier.mergedCount;
        Projectile proj = carrier.entity;

        if (carrier.baseDamage > 0f) {
            float scaledDmg = carrier.baseDamage * (1.0f + 0.65f * (n - 1));
            writeFloat(proj, mSetDamage, scaledDmg);
        }
        if (carrier.baseExplosionDamage > 0f) {
            float scaledExpDmg = carrier.baseExplosionDamage * (1.0f + 0.75f * (n - 1));
            writeFloat(proj, mSetExplosionDamage, scaledExpDmg);
        }
        if (carrier.baseExplosionRadius > 0f) {
            float cap = Math.max(carrier.baseExplosionRadius * 2.4f, carrier.baseExplosionRadius + 4.0f);
            float scaledRad = Math.min(cap, carrier.baseExplosionRadius * (1.0f + 0.14f * (n - 1)));
            writeFloat(proj, mSetExplosionRadius, scaledRad);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (server == null) {
            return;
        }

        if (ACTIVE_CARRIERS.isEmpty() && FORCED_CHUNKS.isEmpty()) {
            return;
        }

        boolean chunkLoading = PolitConfig.PROJECTILE_CHUNK_LOADING.get();
        int maxForced = PolitConfig.PROJECTILE_MAX_FORCED_CHUNKS.get();
        int maxPerTick = PolitConfig.PROJECTILE_MAX_CHUNKS_PER_TICK.get();
        int ttl = PolitConfig.PROJECTILE_CHUNK_TTL_TICKS.get();
        int loadedThisTick = 0;

        Iterator<Map.Entry<Integer, CarrierState>> it = ACTIVE_CARRIERS.entrySet().iterator();
        while (it.hasNext()) {
            CarrierState state = it.next().getValue();
            Projectile proj = state.entity;
            if (!proj.isAlive() || proj.isRemoved() || !(proj.level() instanceof ServerLevel level)) {
                it.remove();
                continue;
            }
            long now = level.getGameTime();
            if (now - state.spawnTick > MAX_CARRIER_LIFETIME_TICKS) {
                it.remove();
                continue;
            }

            if (chunkLoading) {
                long expiry = now + ttl;
                ChunkPos base = new ChunkPos(proj.blockPosition());
                loadedThisTick += touchChunk(level, base.x, base.z, expiry, maxForced, maxPerTick - loadedThisTick);

                Vec3 vel = proj.getDeltaMovement();
                double speedSq = vel.lengthSqr();
                if (speedSq > 0.04D) {
                    Vec3 p1 = proj.position().add(vel.scale(2.0D));
                    ChunkPos c1 = new ChunkPos((int) Math.floor(p1.x) >> 4, (int) Math.floor(p1.z) >> 4);
                    if (!c1.equals(base)) {
                        loadedThisTick += touchChunk(level, c1.x, c1.z, expiry, maxForced, maxPerTick - loadedThisTick);
                    }
                    Vec3 p2 = proj.position().add(vel.scale(4.0D));
                    ChunkPos c2 = new ChunkPos((int) Math.floor(p2.x) >> 4, (int) Math.floor(p2.z) >> 4);
                    if (!c2.equals(base) && !c2.equals(c1)) {
                        loadedThisTick += touchChunk(level, c2.x, c2.z, expiry, maxForced, maxPerTick - loadedThisTick);
                    }
                }
            }
        }

        // Expire stale chunk tickets cleanly
        if (!FORCED_CHUNKS.isEmpty()) {
            Iterator<Map.Entry<ForcedChunkKey, Long>> cit = FORCED_CHUNKS.entrySet().iterator();
            while (cit.hasNext()) {
                Map.Entry<ForcedChunkKey, Long> entry = cit.next();
                ForcedChunkKey key = entry.getKey();
                ServerLevel dimLevel = server.getLevel(key.dimension());
                if (dimLevel == null || !chunkLoading || dimLevel.getGameTime() >= entry.getValue()) {
                    if (dimLevel != null) {
                        ForgeChunkManager.forceChunk(dimLevel, PolitMod.MODID, TICKET_OWNER, key.cx(), key.cz(), false, true);
                    }
                    cit.remove();
                }
            }
        }
    }

    private static int touchChunk(
            ServerLevel level,
            int cx,
            int cz,
            long expiryTick,
            int maxForced,
            int remainingBudget
    ) {
        ForcedChunkKey key = new ForcedChunkKey(level.dimension(), cx, cz);
        if (FORCED_CHUNKS.containsKey(key)) {
            FORCED_CHUNKS.put(key, expiryTick);
            return 0;
        }
        if (remainingBudget <= 0 || FORCED_CHUNKS.size() >= maxForced) {
            return 0;
        }
        ForgeChunkManager.forceChunk(level, PolitMod.MODID, TICKET_OWNER, cx, cz, true, true);
        FORCED_CHUNKS.put(key, expiryTick);
        return 1;
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        MinecraftServer server = event.getServer();
        for (ForcedChunkKey key : FORCED_CHUNKS.keySet()) {
            ServerLevel dimLevel = server.getLevel(key.dimension());
            if (dimLevel != null) {
                ForgeChunkManager.forceChunk(dimLevel, PolitMod.MODID, TICKET_OWNER, key.cx(), key.cz(), false, true);
            }
        }
        FORCED_CHUNKS.clear();
        ACTIVE_CARRIERS.clear();
    }

    private static float readFloat(Object target, @Nullable Method getter, float fallback) {
        if (getter == null) {
            return fallback;
        }
        try {
            Object v = getter.invoke(target);
            return v instanceof Number n ? n.floatValue() : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static void writeFloat(Object target, @Nullable Method setter, float value) {
        if (setter == null) {
            return;
        }
        try {
            setter.invoke(target, value);
        } catch (Throwable ignored) {
        }
    }
}
