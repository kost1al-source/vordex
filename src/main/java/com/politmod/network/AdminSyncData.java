package com.politmod.network;

import net.minecraft.network.FriendlyByteBuf;

/**
 * Снимок админ-настроек и статистики сервера для экрана /admin.
 */
public record AdminSyncData(
        int dayCycleSeconds,
        int dayCycleRemainingSeconds,
        int economyIntervalSeconds,
        double factoryTimeMultiplier,
        double factoryPriceMultiplier,
        int baseClaimLimit,
        int claimsPerMember,
        long nationCreateCost,
        long chunkClaimCost,
        boolean allowNonAdjacentClaims,
        int nationCount,
        int totalClaims,
        long myCoins,
        long myTreasury,
        boolean hasNation,
        String activeWarSummary
) {
    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(dayCycleSeconds);
        buf.writeVarInt(dayCycleRemainingSeconds);
        buf.writeVarInt(economyIntervalSeconds);
        buf.writeDouble(factoryTimeMultiplier);
        buf.writeDouble(factoryPriceMultiplier);
        buf.writeVarInt(baseClaimLimit);
        buf.writeVarInt(claimsPerMember);
        buf.writeVarLong(nationCreateCost);
        buf.writeVarLong(chunkClaimCost);
        buf.writeBoolean(allowNonAdjacentClaims);
        buf.writeVarInt(nationCount);
        buf.writeVarInt(totalClaims);
        buf.writeVarLong(myCoins);
        buf.writeVarLong(myTreasury);
        buf.writeBoolean(hasNation);
        buf.writeUtf(activeWarSummary != null ? activeWarSummary : "", 128);
    }

    public static AdminSyncData read(FriendlyByteBuf buf) {
        return new AdminSyncData(
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarLong(),
                buf.readVarLong(),
                buf.readBoolean(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarLong(),
                buf.readVarLong(),
                buf.readBoolean(),
                buf.readUtf(128)
        );
    }
}
